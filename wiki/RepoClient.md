# RepoClient

`class RepoClient(private val client: OkHttpClient, private val json: Json = defaultJson)` (`com.tsundokukit.repo.RepoClient`)

## Constants

- `DEFAULT_INDEX_URL = "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/index.json"`
- `DEFAULT_REPO_JSON_URL = "https://raw.githubusercontent.com/NovelSourcery/extensions/repo/repo.json"`

## Methods

```kotlin
suspend fun fetchIndex(indexUrl: String = DEFAULT_INDEX_URL): ExtensionRepoIndex
suspend fun fetchRepoDescriptor(repoJsonUrl: String = DEFAULT_REPO_JSON_URL): RepoDescriptor
fun parseIndex(rawJson: String): ExtensionRepoIndex
suspend fun downloadArtifact(url: String, destination: File): File
```
