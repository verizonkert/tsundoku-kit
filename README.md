# tsundoku-kit

An Android Kotlin library kit for reading, loading, and executing extensions built from [NovelSourcery/extensions-source](https://github.com/NovelSourcery/extensions-source) (and published to `NovelSourcery/extensions`), similar to `mihon-kit` for manga extensions.

## Features

- **Host Runtime (`eu.kanade.tachiyomi.*`)**: Implements the full `1.6` extension-lib contract (`AppInfo`, `NetworkHelper`, `HttpSource`, `Source`, `CatalogueSource`, `NovelSource`, `SourceFactory`, `SManga`, `SChapter`, `Page`, `MangasPage`, `FilterList`, etc.) including `KeiSource`'s required interceptors (`UncaughtExceptionInterceptor`, `UserAgentInterceptor`, `CloudflareInterceptor`), `AndroidCookieJar`, and `WebViewCloudflareSolver`.
- **Repository Index Client (`com.tsundokukit.repo.RepoClient`)**: Fetches and parses `NovelSourcery/extensions` `index.pb` (gzipped Protobuf), `index.json`, and `repo.json`, with `forceRefresh`, HTTP `HEAD` metadata (`405`/`501` fallback), `Range`/`206` download resume, automatic transient retry, `onProgress`, `maxBytes` size guard, and optional `expectedSha256` verification.
- **Dynamic Extension Loader (`com.tsundokukit.ExtensionLoader`)**: Loads downloaded `.apk` files or installed extension packages via `PathClassLoader`, parses `tachiyomi.novelextension.*` / `tachiyomi.extension.*` manifest metadata, verifies APK `signingKey` SHA-256 certificates, and instantiates `Source` / `SourceFactory` instances.
- **Extension Updates & Reversible Rollback (`com.tsundokukit.TsundokuKit`)**: Supports single- and multi-repo `checkUpdates`, `extensionLib` compatibility filtering, per-package `Mutex` locks, `updateExtension`, batch `updateExtensions` / `updateAll`, `rollbackExtension` (reversible), and `clearDownloadCache` / `clearNetworkCache`.
- **Coroutine Novel Facade (`com.tsundokukit.NovelSourceHandle`)**: Clean suspend API for `getPopular`, `getLatest`, `search`, `getDetails`, `getChapters`, `getPageList`, `fetchPageText`, and `getChapterText` with large-stack `StackOverflowError` recovery.

## Quick Start

```kotlin
// 1. Initialize once in Application.onCreate()
TsundokuKit.init(
    application = this,
    appVersionCode = BuildConfig.VERSION_CODE,
    appVersionName = BuildConfig.VERSION_NAME,
)

// 2. Fetch the NovelSourcery extension repository index (index.pb)
val index = TsundokuKit.fetchRepoIndex()
val entry = index.extensions.first { it.name == "Novgo" }

// 3. Download & load the extension APK dynamically (with optional signingKey check)
val loaded = TsundokuKit.downloadAndLoad(entry, expectedSigningKey = index.signingKey)
val source = loaded.sources.first()

// 4. Browse & read novels
val popular = source.getPopular(page = 1)
val novel = popular.mangas.first()
val details = source.getDetails(novel)
val chapters = source.getChapters(details)
val chapterText = source.getChapterText(chapters.first())

// 5. Check & apply updates (single or multi-repo)
val updates = TsundokuKit.checkUpdates(forceRefresh = true)
val results = TsundokuKit.updateExtensions(updates, verifySigningKey = true)

// 6. Reversible rollback if an update breaks at runtime
if (TsundokuKit.canRollback(entry.packageName)) {
    val restored = TsundokuKit.rollbackExtension(entry.packageName)
}
```

## Build & Test

```bash
gradle :tsundoku-kit:testDebugUnitTest :tsundoku-kit:assembleRelease
```
