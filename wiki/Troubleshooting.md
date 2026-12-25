# Troubleshooting

### `IllegalStateException: TsundokuKit.init(application) must be called...`
Ensure `TsundokuKit.init(this)` is called in `Application.onCreate()` before calling `fetchRepoIndex`, `downloadAndLoad`, or `loadApk`.

### `SecurityException` on Android 14+ when loading `.apk`
Android 14+ requires dynamically loaded DEX/APK files to be read-only. `ExtensionLoader.loadFromApk` calls `apkFile.setReadOnly()` automatically; ensure the file is in app-private storage (`filesDir` / `cacheDir`) where permissions can be set.

### `HTTP error 403` on Cloudflare-protected sites
Pass a custom `OkHttpClient.Builder` to `TsundokuKit.init` or integrate a WebView-based Cloudflare challenge handler.

### `UnsatisfiedLinkError: no zstd-kmp` in JVM unit tests
On Android devices, `zstd-kmp-okio` loads `libzstd-kmp.so` from the APK's `jniLibs`. For JVM/Robolectric unit tests, `:tsundoku-kit` already configures `zstd-kmp-jvm` native extraction into `build/zstd-natives/` via `java.library.path`.
