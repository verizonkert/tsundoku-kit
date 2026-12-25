# 04. Extension Repository System

NovelSourcery publishes compiled extensions to [NovelSourcery/extensions](https://github.com/NovelSourcery/extensions) on the `repo` branch.

## Default Endpoints

- **Index JSON**: `https://raw.githubusercontent.com/NovelSourcery/extensions/repo/index.json`
- **Repo Descriptor**: `https://raw.githubusercontent.com/NovelSourcery/extensions/repo/repo.json`

## Fetching the Repository Index

```kotlin
val index = TsundokuKit.fetchRepoIndex()
println("Repo: ${index.name} (${index.extensions.size} extensions)")

val englishExtensions = index.extensions.filter { ext ->
    ext.sources.any { it.language == "en" }
}
```

Each `ExtensionEntry` provides `packageName`, `name`, `versionName`, `versionCodeLong`, `extensionLib`, `contentWarning`, `isNsfw`, `isNovel`, `resources` (`apkUrl`, `jarUrl`, `iconUrl`), and `sources`.
