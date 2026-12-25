# 06. Host API Bindings

`TsundokuKit.init(...)` registers the following host bindings into `uy.kohesive.injekt.Injekt`:

| Binding Type | Source | Purpose |
| --- | --- | --- |
| `android.app.Application` | Passed to `init()` | Used by `keiyoushi.utils.applicationContext` and `SharedPreferences` helpers |
| `eu.kanade.tachiyomi.network.NetworkHelper` | Created in `init()` | Used by `HttpSource.network` and `KeiSource.client` |
| `kotlinx.serialization.json.Json` | Created in `init()` | Used by extensions that inject `Json` (`ignoreUnknownKeys = true`, `explicitNulls = false`) |

Additionally, `eu.kanade.tachiyomi.AppInfo` is populated with `appVersionCode` and `appVersionName`.
