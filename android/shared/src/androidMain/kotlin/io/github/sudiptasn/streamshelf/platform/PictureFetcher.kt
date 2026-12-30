package io.github.sudiptasn.streamshelf.platform

import coil3.annotation.ExperimentalCoilApi
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.NetworkFetcher
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.util.concurrent.TimeUnit
import okhttp3.Call
import okhttp3.Callback
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okio.Buffer
import okio.ForwardingSource
import okio.IOException
import okio.buffer

/** More than any poster or logo has. */
private const val PICTURE_MAX_BYTES = 20L * 1024 * 1024

/** A screen of posters comes from one CDN: keep concurrency smooth so visible rows load fast without throttling. */
private const val PICTURES_MAX_TOTAL = 64
private const val PICTURES_PER_HOST = 16

/** Servers close idle keep-alive sockets after a minute or two. */
private const val IDLE_NS = 60_000_000_000L
private const val MAX_WARM_HOSTS = 4
private const val HOSTS_STORE = "picture_hosts"
private const val KEY_ORIGINS = "origins"

private val pictureClient: OkHttpClient by lazy {
    OkHttpClient.Builder()
        .dispatcher(
            Dispatcher().apply {
                maxRequests = PICTURES_MAX_TOTAL
                maxRequestsPerHost = PICTURES_PER_HOST
            },
        )
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addNetworkInterceptor(LastServers)
        .addNetworkInterceptor(LongPosterCache)
        .addInterceptor(SizeLimit(PICTURE_MAX_BYTES))
        .build()
}

/**
 * Coil's downloads, tuned for smooth parallel poster loading: balanced per-host concurrency, HTTP/2,
 * warm connection pool, host pre-warming (including redirect targets), resilient timeouts, safe
 * cache-control defaults, and a response size cap.
 */
@OptIn(ExperimentalCoilApi::class)
fun pictureFetcher(maxBytes: Long = PICTURE_MAX_BYTES): NetworkFetcher.Factory {
    val client = if (maxBytes == PICTURE_MAX_BYTES) {
        pictureClient
    } else {
        pictureClient.newBuilder()
            .apply { interceptors().removeAll { it is SizeLimit } }
            .addInterceptor(SizeLimit(maxBytes))
            .build()
    }
    return OkHttpNetworkFetcherFactory(
        callFactory = { client },
        // The backdrop stands in for every episode without a picture: asked for once, not once each.
        concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
    )
}

/**
 * Tracks up to [MAX_WARM_HOSTS] recent image CDN origins — including redirect targets such as
 * `live.metahub.space` — and persists them so even cold starts pre-warm TLS + HTTP/2 immediately.
 */
private object LastServers : Interceptor {
    @Volatile
    var usedNs: Long = System.nanoTime() - IDLE_NS

    @Volatile
    private var loaded = false

    @Volatile
    var origins: List<String> = emptyList()

    fun savedOrigins(): List<String> {
        if (!loaded) {
            loaded = true
            val raw = runCatching {
                Platform.current.settings(HOSTS_STORE).getString(KEY_ORIGINS)
            }.getOrNull().orEmpty()
            val parsed = raw.lines().map { it.trim() }.filter { it.startsWith("http") }.distinct().take(MAX_WARM_HOSTS)
            if (parsed.isNotEmpty() && origins.isEmpty()) origins = parsed
        }
        return origins
    }

    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        usedNs = System.nanoTime()
        val seen = listOfNotNull(
            response.request.url.resolve("/")?.toString(),
            chain.request().url.resolve("/")?.toString(),
        ).distinct()
        val cur = savedOrigins()
        if (seen.isNotEmpty() && !cur.containsAll(seen)) {
            val next = (seen + cur).distinct().take(MAX_WARM_HOSTS)
            origins = next
            runCatching {
                Platform.current.settings(HOSTS_STORE).putString(KEY_ORIGINS, next.joinToString("\n"))
            }
        }
        return response
    }
}

/**
 * Evicts stale keep-alive sockets after [IDLE_NS] and fires non-blocking `HEAD` requests to
 * pre-warm TLS/HTTP2 on recent CDN hosts (or [addresses]). Safe to call from a background thread.
 */
fun connectForPictures(addresses: List<String> = emptyList(), force: Boolean = false) {
    val idle = System.nanoTime() - LastServers.usedNs >= IDLE_NS
    if (!force && !idle) return
    if (idle) runCatching { pictureClient.connectionPool.evictAll() }
    val targets = addresses
        .mapNotNull { it.toHttpUrlOrNull()?.resolve("/") }
        .distinct()
        .take(MAX_WARM_HOSTS)
        .ifEmpty { LastServers.savedOrigins().mapNotNull { it.toHttpUrlOrNull() } }
    if (targets.isEmpty()) return
    LastServers.usedNs = System.nanoTime()
    targets.forEach { origin ->
        pictureClient.newCall(Request.Builder().url(origin).head().build()).enqueue(Forgotten)
    }
}

private object Forgotten : Callback {
    override fun onFailure(call: Call, e: IOException) = Unit
    override fun onResponse(call: Call, response: Response) = response.close()
}

/**
 * Supplies a sensible disk-cache lifetime only when a CDN omits `Cache-Control` altogether.
 * Explicit `no-store` / `no-cache` / `must-revalidate` headers are respected so transient error
 * images returned with HTTP 200 are never pinned in cache.
 */
private object LongPosterCache : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful) return response
        val cc = response.header("Cache-Control").orEmpty()
        return if (cc.isBlank()) {
            response.newBuilder()
                .removeHeader("Pragma")
                .header("Cache-Control", "public, max-age=604800")
                .build()
        } else {
            response
        }
    }
}

private class SizeLimit(private val maxBytes: Long) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        val body = response.body ?: return response
        if (body.contentLength() > maxBytes) {
            response.close()
            throw IOException("picture too large")
        }
        // The server does not have to say how long it is.
        val counted = object : ForwardingSource(body.source()) {
            private var read = 0L

            override fun read(sink: Buffer, byteCount: Long): Long {
                val n = super.read(sink, byteCount)
                if (n > 0) read += n
                if (read > maxBytes) throw IOException("picture too large")
                return n
            }
        }
        return response.newBuilder().body(counted.buffer().asResponseBody(body.contentType(), body.contentLength())).build()
    }
}
