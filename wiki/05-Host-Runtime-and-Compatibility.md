# 05. Host Runtime & Compatibility

Extensions in `NovelSourcery/extensions-source` are built against `extensionLib = "1.6"` and `keiyoushi.core` (`KeiSource`). TsundokuKit satisfies every runtime invariant required by those extensions:

1. **`kotlinx.serialization` `1.7.3`**: Pinned to `1.7.3` to avoid `NoClassDefFoundError` on `GeneratedSerializer$-CC` default-method dispatchers in pre-1.8 compiled extension DTOs.
2. **`KeiSource` Interceptor Checks**: `NetworkHelper.client` includes interceptors named `UncaughtExceptionInterceptor`, `UserAgentInterceptor`, and `CloudflareInterceptor`, and omits `IgnoreGzipInterceptor` and `BrotliInterceptor` from `networkInterceptors()`.
3. **`HttpSource.headers$delegate`**: `HttpSource.headers` is declared `by lazy` so `KeiSource`'s reflection on `headers$delegate` succeeds.
4. **`OkHttp.initialize(application)`**: Called automatically in `TsundokuKit.init(...)` for `okhttp-android:5.4.0`.
5. **`Injekt` Singletons**: `Application`, `NetworkHelper`, and `kotlinx.serialization.json.Json` are registered automatically during `TsundokuKit.init(...)`.
