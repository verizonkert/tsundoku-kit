# Custom OkHttp & Cloudflare

You can customize the shared `OkHttpClient` (timeouts, proxy, DNS, or a WebView-backed Cloudflare solver) when calling `TsundokuKit.init`:

```kotlin
TsundokuKit.init(
    application = this,
    appVersionCode = BuildConfig.VERSION_CODE,
    appVersionName = BuildConfig.VERSION_NAME,
    defaultUserAgent = "Mozilla/5.0 ...",
) {
    callTimeout(45, TimeUnit.SECONDS)
    // Add custom interceptors here (keep UncaughtExceptionInterceptor,
    // UserAgentInterceptor, and CloudflareInterceptor intact).
}
```

> **Note**: Do not add `BrotliInterceptor` or `IgnoreGzipInterceptor` to `networkInterceptors()` — `KeiSource` explicitly asserts they are absent.
