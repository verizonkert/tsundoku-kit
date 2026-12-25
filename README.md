# tsundoku-kit

An Android Kotlin library kit for reading, loading, and executing extensions built from [NovelSourcery/extensions-source](https://github.com/NovelSourcery/extensions-source) (and published to `NovelSourcery/extensions`), similar to `mihon-kit` for manga extensions.

## Features

- **Host Runtime (`eu.kanade.tachiyomi.*`)**: Implements the full `1.6` extension-lib contract (`AppInfo`, `NetworkHelper`, `HttpSource`, `Source`, `CatalogueSource`, `NovelSource`, `SourceFactory`, `SManga`, `SChapter`, `Page`, `MangasPage`, `FilterList`, etc.) including `KeiSource`'s required interceptors (`UncaughtExceptionInterceptor`, `UserAgentInterceptor`, `CloudflareInterceptor`) and `headers$delegate` reflection contract.
- **Repository Index Client (`com.tsundokukit.repo.RepoClient`)**: Fetches and parses `NovelSourcery/extensions` `index.json` and `repo.json`, and downloads extension APKs.
- **Dynamic Extension Loader (`com.tsundokukit.ExtensionLoader`)**: Loads downloaded `.apk` files or installed extension packages via `PathClassLoader`, parses `tachiyomi.novelextension.*` / `tachiyomi.extension.*` manifest metadata, and instantiates `Source` / `SourceFactory` instances.
- **Coroutine Novel Facade (`com.tsundokukit.NovelSourceHandle`)**: Clean suspend API for `getPopular`, `getLatest`, `search`, `getDetails`, `getChapters`, `getPageList`, `fetchPageText`, and `getChapterText`.

## Quick Start

```kotlin
// 1. Initialize once in Application.onCreate()
TsundokuKit.init(
    application = this,
    appVersionCode = BuildConfig.VERSION_CODE,
    appVersionName = BuildConfig.VERSION_NAME,
)

// 2. Fetch the NovelSourcery extension repository index
val index = TsundokuKit.fetchRepoIndex()
val entry = index.extensions.first { it.name == "Novgo" }

// 3. Download & load the extension APK dynamically
val loaded = TsundokuKit.downloadAndLoad(entry)
val source = loaded.sources.first()

// 4. Browse & read novels
val popular = source.getPopular(page = 1)
val novel = popular.mangas.first()
val details = source.getDetails(novel)
val chapters = source.getChapters(details)
val chapterText = source.getChapterText(chapters.first())
```

## Build & Test

```bash
gradle :tsundoku-kit:testDebugUnitTest :tsundoku-kit:assembleRelease
```
