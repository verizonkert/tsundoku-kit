# TsundokuKit

`object TsundokuKit` (`com.tsundokukit.TsundokuKit`)

## Properties

- `application: Application`
- `networkHelper: NetworkHelper`
- `repoClient: RepoClient`
- `extensionLoader: ExtensionLoader`

## Methods

```kotlin
fun init(
    application: Application,
    appVersionCode: Int = 1,
    appVersionName: String = "1.0.0",
    defaultUserAgent: String = DEFAULT_USER_AGENT,
    customClientBuilder: (OkHttpClient.Builder.() -> Unit)? = null,
)

suspend fun fetchRepoIndex(
    indexUrl: String = RepoClient.DEFAULT_INDEX_URL,
): ExtensionRepoIndex

suspend fun downloadAndLoad(
    entry: ExtensionEntry,
    cacheDir: File = File(application.filesDir, "tsundoku_extensions"),
): LoadedExtension

fun loadApk(apkFile: File): LoadedExtension

fun loadInstalled(packageName: String): LoadedExtension
```
