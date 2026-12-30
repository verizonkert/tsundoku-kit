package eu.kanade.tachiyomi.network

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import okhttp3.Cache
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.Headers
import okhttp3.HttpUrl
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Response
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

internal const val DEFAULT_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

fun interface CloudflareChallengeSolver {
    /**
     * Attempts to solve a Cloudflare challenge for [url] with [headers].
     * Returns `true` if clearance cookies were updated and the request should be retried.
     */
    fun solve(url: HttpUrl, headers: Headers): Boolean
}

/**
 * Interceptor names are asserted by NovelSourcery's KeiSource at runtime:
 * UncaughtExceptionInterceptor, UserAgentInterceptor, CloudflareInterceptor.
 */
internal class UncaughtExceptionInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        return try {
            chain.proceed(chain.request())
        } catch (e: IOException) {
            throw e
        } catch (e: Throwable) {
            throw IOException(e.message ?: "Unexpected network error", e)
        }
    }
}

internal class UserAgentInterceptor(
    private val defaultUserAgent: () -> String,
) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        return if (request.header("User-Agent") == null) {
            chain.proceed(
                request.newBuilder()
                    .header("User-Agent", defaultUserAgent())
                    .build(),
            )
        } else {
            chain.proceed(request)
        }
    }
}

internal class CloudflareInterceptor(
    private val cookieJar: AndroidCookieJar,
    private val solver: CloudflareChallengeSolver,
) : Interceptor {

    private val lock = Any()

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val response = chain.proceed(request)

        if (!isCloudflareChallenge(response)) {
            return response
        }

        val url = request.url
        val previousClearance = currentClearance(url)

        val solved = synchronized(lock) {
            // Another concurrent request may have already refreshed cf_clearance while waiting.
            val latestClearance = currentClearance(url)
            if (latestClearance != null && latestClearance != previousClearance) {
                true
            } else {
                solver.solve(url, request.headers)
            }
        }

        if (!solved) {
            return response
        }

        response.close()
        return chain.proceed(request.newBuilder().build())
    }

    private fun currentClearance(url: HttpUrl): String? =
        cookieJar.loadForRequest(url).firstOrNull { it.name == "cf_clearance" }?.value

    internal companion object {
        private val CLOUDFLARE_CODES = setOf(403, 503)
        private val CLOUDFLARE_SERVERS = setOf("cloudflare", "cloudflare-nginx")
        private val CHALLENGE_MARKERS = listOf(
            "cf-browser-verification",
            "_cf_chl_opt",
            "/cdn-cgi/challenge-platform/",
            "<title>Just a moment...</title>",
        )
        private val HARD_BLOCK_MARKERS = listOf(
            "error code: 1000",
            "error code: 1020",
            "Attention Required! | Cloudflare",
        )

        fun isCloudflareChallenge(response: Response): Boolean {
            if (response.code !in CLOUDFLARE_CODES) return false
            val server = response.header("Server")?.lowercase() ?: return false
            if (server !in CLOUDFLARE_SERVERS) return false
            if (response.header("cf-mitigated") == "challenge") return true

            val bodyPreview = runCatching {
                response.peekBody(16L * 1024L).string()
            }.getOrNull().orEmpty()

            if (HARD_BLOCK_MARKERS.any { it in bodyPreview }) return false
            return CHALLENGE_MARKERS.any { it in bodyPreview }
        }
    }
}

internal class WebViewCloudflareSolver(
    private val context: Context,
    private val challengeTimeoutMillis: Long = 20_000L,
) : CloudflareChallengeSolver {

    @SuppressLint("SetJavaScriptEnabled")
    override fun solve(url: HttpUrl, headers: Headers): Boolean {
        if (isUnitTestEnvironment()) return false

        val cookieManager = runCatching {
            CookieManager.getInstance().apply { setAcceptCookie(true) }
        }.getOrNull() ?: return false

        val urlString = url.toString()
        val initialClearance = extractClearance(cookieManager.getCookie(urlString))
        val solved = AtomicBoolean(false)
        val latch = CountDownLatch(1)
        val handler = Handler(Looper.getMainLooper())
        val userAgent = headers["User-Agent"] ?: DEFAULT_USER_AGENT
        val extraHeaders = buildMap {
            for (i in 0 until headers.size) {
                val name = headers.name(i)
                if (!name.equals("Cookie", ignoreCase = true) && !name.equals("User-Agent", ignoreCase = true)) {
                    put(name, headers.value(i))
                }
            }
        }

        handler.post {
            var webView: WebView? = null
            val finished = AtomicBoolean(false)
            lateinit var pollRunnable: Runnable

            fun complete(success: Boolean) {
                if (!finished.compareAndSet(false, true)) return
                handler.removeCallbacks(pollRunnable)
                solved.set(success)
                runCatching { cookieManager.flush() }
                runCatching {
                    webView?.stopLoading()
                    webView?.destroy()
                }
                latch.countDown()
            }

            try {
                val wv = WebView(context).also { webView = it }
                cookieManager.setAcceptThirdPartyCookies(wv, true)
                wv.settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    userAgentString = userAgent
                    cacheMode = WebSettings.LOAD_DEFAULT
                }

                val deadline = System.currentTimeMillis() + challengeTimeoutMillis
                pollRunnable = object : Runnable {
                    override fun run() {
                        if (finished.get()) return
                        val latest = extractClearance(cookieManager.getCookie(urlString))
                        if (latest != null && latest != initialClearance) {
                            complete(true)
                            return
                        }
                        if (System.currentTimeMillis() >= deadline) {
                            complete(false)
                            return
                        }
                        handler.postDelayed(this, 400L)
                    }
                }

                wv.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                        val latest = extractClearance(cookieManager.getCookie(urlString))
                        if (latest != null && latest != initialClearance) {
                            complete(true)
                        }
                    }

                    override fun onReceivedError(
                        view: WebView?,
                        request: WebResourceRequest?,
                        error: WebResourceError?,
                    ) {
                        if (request?.isForMainFrame == true) {
                            val code = error?.errorCode
                            if (code != null && code < 0) {
                                // Network failure rather than HTTP 403/503 challenge
                                complete(false)
                            }
                        }
                    }
                }

                wv.loadUrl(urlString, extraHeaders)
                handler.postDelayed(pollRunnable, 400L)
            } catch (_: Throwable) {
                complete(false)
            }
        }

        latch.await(challengeTimeoutMillis + 2_000L, TimeUnit.MILLISECONDS)
        return solved.get()
    }

    private fun extractClearance(rawCookie: String?): String? {
        if (rawCookie.isNullOrBlank()) return null
        return rawCookie.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("cf_clearance=") }
            ?.substringAfter("cf_clearance=")
    }
}

internal class MemoryCookieJar : CookieJar {
    private val store = ConcurrentHashMap<String, MutableList<Cookie>>()

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val host = url.host
        val existing = store.getOrPut(host) { mutableListOf() }
        synchronized(existing) {
            val now = System.currentTimeMillis()
            existing.removeAll { it.expiresAt < now }
            for (cookie in cookies) {
                existing.removeAll { it.name == cookie.name && it.domain == cookie.domain && it.path == cookie.path }
                if (cookie.expiresAt >= now) {
                    existing.add(cookie)
                }
            }
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val existing = store[url.host] ?: return emptyList()
        val now = System.currentTimeMillis()
        synchronized(existing) {
            existing.removeAll { it.expiresAt < now }
            return existing.filter { it.matches(url) }
        }
    }
}

/**
 * Uses Android's [CookieManager] so cookies stay synchronized with WebView (`CloudflareInterceptor`,
 * `TurnstileHelper`, `runWebView`), with automatic [MemoryCookieJar] fallback in JVM/Robolectric tests.
 */
class AndroidCookieJar : CookieJar {
    private val memoryFallback = MemoryCookieJar()
    private val webCookieManager: CookieManager? by lazy {
        if (isUnitTestEnvironment()) {
            null
        } else {
            runCatching { CookieManager.getInstance().apply { setAcceptCookie(true) } }.getOrNull()
        }
    }

    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        if (cookies.isEmpty()) return
        val manager = webCookieManager
        if (manager == null) {
            memoryFallback.saveFromResponse(url, cookies)
            return
        }
        val urlString = url.toString()
        cookies.forEach { cookie ->
            manager.setCookie(urlString, cookie.toString())
        }
    }

    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val manager = webCookieManager ?: return memoryFallback.loadForRequest(url)
        val raw = manager.getCookie(url.toString()) ?: return emptyList()
        return raw.split(";")
            .mapNotNull { part -> Cookie.parse(url, part.trim()) }
    }
}

private fun isUnitTestEnvironment(): Boolean =
    "robolectric".equals(Build.FINGERPRINT, ignoreCase = true) ||
        System.getProperty("java.vm.name") != "Dalvik"

@Suppress("Unused")
class NetworkHelper(
    context: Context,
    private val defaultUserAgent: String = DEFAULT_USER_AGENT,
    cloudflareSolver: CloudflareChallengeSolver? = null,
    customClientBuilder: (OkHttpClient.Builder.() -> Unit)? = null,
) {
    val cookieJar: AndroidCookieJar = AndroidCookieJar()

    private val activeSolver: CloudflareChallengeSolver =
        cloudflareSolver ?: WebViewCloudflareSolver(context)

    val client: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookieJar)
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .cache(Cache(File(context.cacheDir, "tsundoku_network_cache"), 10L * 1024 * 1024))
        .addInterceptor(UncaughtExceptionInterceptor())
        .addInterceptor(UserAgentInterceptor { defaultUserAgent })
        .addInterceptor(CloudflareInterceptor(cookieJar, activeSolver))
        .apply { customClientBuilder?.invoke(this) }
        .build()
}
