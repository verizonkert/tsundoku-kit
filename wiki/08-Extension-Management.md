# 08. Extension Management

## Downloading & Loading from the Repo

```kotlin
val index = TsundokuKit.fetchRepoIndex()
val entry = index.extensions.first { it.packageName == "eu.kanade.tachiyomi.novelextension.en.allnovelfull" }
val loaded: LoadedExtension = TsundokuKit.downloadAndLoad(entry)
```

`downloadAndLoad` downloads the APK atomically (`.part` temp file renamed on completion) into `filesDir/tsundoku_extensions` (or a custom directory), marks it read-only (`apkFile.setReadOnly()`) for Android 14+ compliance, and loads it via `PathClassLoader`.

## Loading an Existing APK File

```kotlin
val loaded = TsundokuKit.loadApk(File("/path/to/extension.apk"))
```

## Loading an Installed Android Package

```kotlin
val loaded = TsundokuKit.loadInstalled("eu.kanade.tachiyomi.novelextension.en.allnovelfull")
```
