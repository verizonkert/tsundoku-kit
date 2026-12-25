# TsundokuKit Wiki

Welcome to the **TsundokuKit** documentation. `tsundoku-kit` is an Android Kotlin library kit for discovering, loading, and executing light novel extensions built from [NovelSourcery/extensions-source](https://github.com/NovelSourcery/extensions-source) and published to [NovelSourcery/extensions](https://github.com/NovelSourcery/extensions).

## Quick Navigation

* **Getting Started**: [01. Introduction](01-Introduction.md) | [02. Architecture](02-Architecture.md) | [03. Installation & Setup](03-Installation-and-Setup.md) | [Quick Start](Quick-Start.md)
* **Core Systems**: [04. Extension Repository System](04-Extension-Repository-System.md) | [05. Host Runtime & Compatibility](05-Host-Runtime-and-Compatibility.md) | [07. Extension System](07-Extension-System.md) | [09. Source API](09-Source-API.md)
* **API Reference**: [API Reference](API-Reference.md) | [TsundokuKit](TsundokuKit.md) | [ExtensionLoader](ExtensionLoader.md) | [RepoClient](RepoClient.md) | [NovelSourceHandle](NovelSourceHandle.md)
* **Ecosystem & Status**: [Supported Extensions](Supported-Extensions.md) | [Troubleshooting](Troubleshooting.md)

## Overview

| Component | Package | Responsibility |
| --- | --- | --- |
| **Facade** | `com.tsundokukit.TsundokuKit` | Initializes host runtime, `Injekt`, `OkHttp`, `RepoClient`, and `ExtensionLoader` |
| **Repository Client** | `com.tsundokukit.repo.RepoClient` | Parses `index.json` / `repo.json` and downloads `.apk` artifacts |
| **Extension Loader** | `com.tsundokukit.ExtensionLoader` | Loads `.apk` / installed packages via `PathClassLoader` and instantiates sources |
| **Source Handle** | `com.tsundokukit.NovelSourceHandle` | Coroutine wrapper for `Source`, `CatalogueSource`, `HttpSource`, and `NovelSource` |
| **Host Runtime** | `eu.kanade.tachiyomi.*` | Binary-compatible `1.6` extension-lib runtime (`AppInfo`, `NetworkHelper`, `HttpSource`, models) |
