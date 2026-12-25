# 01. Introduction

**TsundokuKit** provides the Android host runtime, repository index parser, and dynamic APK loader required to run [NovelSourcery/extensions-source](https://github.com/NovelSourcery/extensions-source) light novel extensions inside any Android Kotlin application—analogous to `mihon-kit` or `mangayomi-kit`.

## Why TsundokuKit?

NovelSourcery extensions are compiled against `compileOnly` stubs (`eu.kanade.tachiyomi.*`), `keiyoushi.core` (`KeiSource`), `Injekt`, `OkHttp 5.x`, `kotlinx.serialization 1.7.3`, `Jsoup`, and `QuickJS`. Without a matching host runtime, loading an extension APK fails with `NoClassDefFoundError`, `InjektionException`, or `KeiSource` interceptor/reflection checks.

TsundokuKit supplies:
- **Complete `1.6` Extension-Lib Runtime** (`eu.kanade.tachiyomi.*`)
- **Repository Index Client** (`NovelSourcery/extensions` `index.json` & `repo.json`)
- **Dynamic APK & Package Loader** (`PathClassLoader` + manifest metadata parsing)
- **Coroutine Novel Facade** (`NovelSourceHandle` for `getPopular`, `getLatest`, `search`, `getDetails`, `getChapters`, `getPageList`, `fetchPageText`, `getChapterText`)
