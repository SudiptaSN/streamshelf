package io.github.sudiptasn.streamshelf.platform

import coil3.annotation.ExperimentalCoilApi
import coil3.network.DeDupeConcurrentRequestStrategy
import coil3.network.NetworkFetcher
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import java.util.concurrent.TimeUnit
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Protocol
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

/**
 * Coil's downloads, tuned for smooth parallel poster loading: balanced per-host concurrency, HTTP/2,
 * warm connection pool, resilient timeouts, safe cache-control defaults, and a response size cap.
 */
@OptIn(ExperimentalCoilApi::class)
fun pictureFetcher(maxBytes: Long = PICTURE_MAX_BYTES): NetworkFetcher.Factory =
    OkHttpNetworkFetcherFactory(
        callFactory = {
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
                .addNetworkInterceptor(LongPosterCache)
                .addInterceptor(SizeLimit(maxBytes))
                .build()
        },
        // The backdrop stands in for every episode without a picture: asked for once, not once each.
        concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
    )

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
