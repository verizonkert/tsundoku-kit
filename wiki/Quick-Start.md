# Quick Start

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
