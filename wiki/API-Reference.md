# API Reference

## Public Classes (`com.tsundokukit`)

- [TsundokuKit](TsundokuKit.md) — Singleton entry point for initialization, repo fetching, and extension loading
- [ExtensionLoader](ExtensionLoader.md) — Loads `.apk` files and installed packages via `PathClassLoader`
- [RepoClient](RepoClient.md) — Fetches and parses `index.json` / `repo.json` and downloads artifacts
- [NovelSourceHandle](NovelSourceHandle.md) — Coroutine facade over `Source` / `HttpSource` / `NovelSource`
- [Extension Metadata Reference](Extension-Metadata-Reference.md) — `ExtensionMetadata` & `LoadedExtension`
- [Repository Format Reference](Repository-Format-Reference.md) — `ExtensionRepoIndex`, `ExtensionEntry`, `ContentWarning`
- [Host API Bindings](06-Host-API-Bindings.md) — `Injekt` & `AppInfo` bindings
- [Data Models Reference](10-Data-Models-and-Types.md) — `SManga`, `SChapter`, `Page`, `FilterList`
