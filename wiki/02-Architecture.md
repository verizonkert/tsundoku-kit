# 02. Architecture

TsundokuKit is structured into two layers:

1. **Host Runtime Layer (`eu.kanade.tachiyomi.*`)** — Implements the binary contract expected by compiled NovelSourcery extensions.
2. **Kit Facade & Loader Layer (`com.tsundokukit.*`)** — Provides repo fetching, APK downloading, `PathClassLoader` isolation, and suspend wrappers.

```mermaid
flowchart TD
    App["Android Host App"] --> Kit["TsundokuKit"]
    Kit --> Repo["RepoClient (index.json / repo.json)"]
    Kit --> Loader["ExtensionLoader (PathClassLoader)"]
    Kit --> Net["NetworkHelper + Injekt"]
    Loader --> Ext["Loaded Extension APK (keiyoushi.source.Generated)"]
    Ext --> Handle["NovelSourceHandle (suspend API)"]
    Ext --> Runtime["eu.kanade.tachiyomi.* Runtime"]
```

## Module Layout

- `tsundoku-kit/src/main/java/com/tsundokukit/` — Public API (`TsundokuKit`, `ExtensionLoader`, `NovelSourceHandle`, `ExtensionModels`, `repo/RepoClient`, `repo/RepoModels`)
- `tsundoku-kit/src/main/java/eu/kanade/tachiyomi/` — Host runtime (`AppInfo`, `NetworkHelper`, `HttpException`, `HttpSource`, `Source`, `CatalogueSource`, `NovelSource`, `SManga`, `SChapter`, `Page`, `Filter`, `FilterList`)
