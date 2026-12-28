package be.npmiddenkust.athena

import android.content.Context
import okhttp3.Cache
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Android-specifieke OkHttpClient met schijfcache voor uitsluitend Android-only componenten
 * ([AppUpdateManager] en [OfflineMapCacheManager]). Gedeelde KMP-services gebruiken [AthenaHttpClient] (Ktor).
 */
internal object AndroidOkHttpClient {
    private const val CACHE_DIR_NAME = "http_cache"
    private const val CACHE_SIZE_BYTES = 10L * 1024L * 1024L
    private const val DEFAULT_CONNECT_TIMEOUT_SECONDS = 15L
    private const val DEFAULT_READ_TIMEOUT_SECONDS = 20L
    private const val DEFAULT_WRITE_TIMEOUT_SECONDS = 15L
    private const val DEFAULT_CALL_TIMEOUT_SECONDS = 30L

    private val lock = Any()

    @Volatile
    private var baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(DEFAULT_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(DEFAULT_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .writeTimeout(DEFAULT_WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .callTimeout(DEFAULT_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var cacheInitialized = false

    fun shared(context: Context? = null): OkHttpClient {
        if (context != null && !cacheInitialized) {
            ensureCache(context)
        }
        return baseClient
    }

    fun clientFor(
        context: Context? = null,
        readTimeoutSeconds: Long = DEFAULT_READ_TIMEOUT_SECONDS,
        callTimeoutSeconds: Long = DEFAULT_CALL_TIMEOUT_SECONDS,
        connectTimeoutSeconds: Long = DEFAULT_CONNECT_TIMEOUT_SECONDS,
        writeTimeoutSeconds: Long = DEFAULT_WRITE_TIMEOUT_SECONDS
    ): OkHttpClient {
        val parent = shared(context)
        if (readTimeoutSeconds == DEFAULT_READ_TIMEOUT_SECONDS &&
            callTimeoutSeconds == DEFAULT_CALL_TIMEOUT_SECONDS &&
            connectTimeoutSeconds == DEFAULT_CONNECT_TIMEOUT_SECONDS &&
            writeTimeoutSeconds == DEFAULT_WRITE_TIMEOUT_SECONDS
        ) {
            return parent
        }
        return parent.newBuilder()
            .connectTimeout(connectTimeoutSeconds, TimeUnit.SECONDS)
            .readTimeout(readTimeoutSeconds, TimeUnit.SECONDS)
            .writeTimeout(writeTimeoutSeconds, TimeUnit.SECONDS)
            .callTimeout(callTimeoutSeconds, TimeUnit.SECONDS)
            .build()
    }

    private fun ensureCache(context: Context) {
        synchronized(lock) {
            if (cacheInitialized) return
            val appContext = context.applicationContext ?: return
            val cacheDir = File(appContext.cacheDir, CACHE_DIR_NAME)
            val cache = runCatching { Cache(cacheDir, CACHE_SIZE_BYTES) }.getOrNull()
            if (cache != null) {
                baseClient = baseClient.newBuilder()
                    .cache(cache)
                    .build()
                cacheInitialized = true
            }
        }
    }
}
