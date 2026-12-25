# Supported Extensions

All **201** extensions (**217** sources) in `NovelSourcery/extensions` (`index.json`) were audited using `ExtensionAuditTest`:

| Metric | Count |
| --- | --- |
| **Extensions in `index.json`** | `201` |
| **Sources instantiated** | `217 / 217` (100%) |
| **`getPopular(1)` succeeded** | `181 / 217` (`162` with novels, `19` empty) |
| **Upstream / site-side failures** | `36` (`18` HTTP 403/Cloudflare, `7` timeouts, `3` HTTP 5xx, `3` offline DNS, `2` connect errors, `1` HTTP 404, `1` SSL error, `1` extension regex `StackOverflowError` in `Sunovels`) |

Zero instantiation or host-runtime errors occurred across all 217 sources.
