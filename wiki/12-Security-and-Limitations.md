# 12. Security & Limitations

## Dynamic Code Loading

- `ExtensionLoader.loadFromApk` loads arbitrary DEX bytecode from `.apk` files via `PathClassLoader` with the host app's `ClassLoader` as parent. Only load APKs from trusted repositories or verify signing keys against `ExtensionRepoIndex.signingKey`.
- On **Android 14+ (API 34+)**, dynamically loaded APK files must be read-only; `ExtensionLoader` calls `apkFile.setReadOnly()` before creating `PathClassLoader`.

## Limitations

- **Cloudflare / Anti-Bot Sites**: The default `CloudflareInterceptor` in `NetworkHelper` is a pass-through stub. Sites returning HTTP `403` behind Cloudflare challenges require a custom WebView-backed `CloudflareInterceptor` or custom `OkHttpClient` configuration passed via `TsundokuKit.init(..., customClientBuilder = ...)`.
- **Extension-Side Bugs**: Individual extensions with site-specific parsing bugs (e.g., `Sunovels`'s recursive regex `StackOverflowError`) remain governed by the upstream extension code.
