# 07. Extension System

NovelSourcery extensions are packaged as Android APKs (and JVM JARs) with generated manifest metadata pointing to `keiyoushi.source.Generated`.

## Manifest Metadata Keys

`ExtensionLoader` reads both NovelSourcery (`tachiyomi.novelextension.*` / `tachiyomix.*`) and standard Tachiyomi/Mihon (`tachiyomi.extension.*`) keys:

- `tachiyomi.novelextension.class` / `tachiyomi.extension.class`: Semicolon-separated list of `Source` or `SourceFactory` class names (relative `.ClassName` values are prefixed with `packageName`).
- `tachiyomi.novelextension.nsfw` / `tachiyomi.extension.nsfw`: `1` if NSFW/mixed.
- `tachiyomi.novelextension.novel`: `1` for novel extensions.
- `tachiyomix.name`: Extension display name.
- `tachiyomix.extensionLib`: Target extension-lib version (e.g. `"1.6"`).
