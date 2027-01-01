# 08. Extension Management

## Downloading & Loading from the Repo

```kotlin
val index = TsundokuKit.fetchRepoIndex()
val entry = index.extensions.first { it.packageName == "eu.kanade.tachiyomi.novelextension.en.allnovelfull" }
val loaded: LoadedExtension = TsundokuKit.downloadAndLoad(
    entry = entry,
    expectedSigningKey = index.signingKey,
    onProgress = { bytesRead, totalBytes -> /* update progress UI */ },
)
```

`downloadAndLoad` downloads the APK atomically via a `.part` temp file (with HTTP `Range`/`206` resume and automatic transient `IOException` retry) into `filesDir/tsundoku_extensions`, marks it read-only (`apkFile.setReadOnly()`) for Android 14+ compliance, verifies the APK signing certificate against `expectedSigningKey` if provided, and loads it via `PathClassLoader`.

## Checking & Applying Updates

```kotlin
// Single-repo update check (forceRefresh = true bypasses OkHttp cache)
val updates = TsundokuKit.checkUpdates(forceRefresh = true)

// Multi-repo update check (picks highest compatible versionCode per packageName)
val multiUpdates = TsundokuKit.checkUpdates(
    repoUrls = listOf(repo1Url, repo2Url),
    forceRefresh = true,
)

// Optional pre-download HEAD metadata (file size, Last-Modified, ETag)
val meta = TsundokuKit.fetchUpdateMetadata(updates.first())

// Apply all updates safely (per-package Mutex lock, keeps 1 previous APK for rollback)
val results = TsundokuKit.updateExtensions(
    updates = updates,
    verifySigningKey = true,
    onProgress = { update, bytesRead, totalBytes -> /* ... */ },
)
```

If loading or signature verification fails during `updateExtension`, the corrupt new APK is deleted automatically and the previous working version remains intact.

## Reversible Rollback & Cache Management

```kotlin
// Toggle between the latest and previous cached APK (calling again swaps forward)
if (TsundokuKit.canRollback(packageName)) {
    val restored = TsundokuKit.rollbackExtension(packageName)
}

// Remove a single cached extension or clear all download / network caches
TsundokuKit.removeCachedExtension(packageName)
TsundokuKit.clearDownloadCache()
TsundokuKit.clearNetworkCache()
```

## Loading an Existing APK or Installed Package

```kotlin
val loadedFromFile = TsundokuKit.loadApk(File("/path/to/extension.apk"))
val loadedInstalled = TsundokuKit.loadInstalled("eu.kanade.tachiyomi.novelextension.en.allnovelfull")
```
