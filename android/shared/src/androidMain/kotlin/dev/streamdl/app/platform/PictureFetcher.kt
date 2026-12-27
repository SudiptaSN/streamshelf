package dev.streamdl.app.platform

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

/** A screen of posters comes from one CDN: raise concurrency so rows load in parallel instead of waves. */
private const val PICTURES_MAX_TOTAL = 128
private const val PICTURES_PER_HOST = 32

/**
 * Coil's downloads, tuned for fast parallel poster loading: high per-host concurrency, HTTP/2,
 * warm connection pool, tight timeouts, long cache-friendly headers, and a response size cap.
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
                .connectionPool(ConnectionPool(32, 5, TimeUnit.MINUTES))
                .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
                .connectTimeout(6, TimeUnit.SECONDS)
                .readTimeout(10, TimeUnit.SECONDS)
                .retryOnConnectionFailure(true)
                .addNetworkInterceptor(LongPosterCache)
                .addInterceptor(SizeLimit(maxBytes))
                .build()
        },
        // The backdrop stands in for every episode without a picture: asked for once, not once each.
        concurrentRequestStrategy = { DeDupeConcurrentRequestStrategy() },
    )

/**
 * Ensures valid image responses are cached aggressively in Coil's disk cache instead of forcing
 * unnecessary revalidation on proxies/CDNs that omit or shorten `Cache-Control`.
 */
private object LongPosterCache : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (!response.isSuccessful) return response
        val cc = response.header("Cache-Control").orEmpty().lowercase()
        return if (cc.isEmpty() || cc.contains("no-cache") || cc.contains("no-store") || cc.contains("max-age=0") || cc.contains("must-revalidate")) {
            response.newBuilder()
                .removeHeader("Pragma")
                .header("Cache-Control", "public, max-age=2592000")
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
