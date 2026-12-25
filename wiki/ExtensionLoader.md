# ExtensionLoader

`class ExtensionLoader(private val context: Context)` (`com.tsundokukit.ExtensionLoader`)

## Methods

```kotlin
fun loadFromApk(apkFile: File): LoadedExtension
fun loadFromInstalledPackage(packageName: String): LoadedExtension
fun loadFromClass(apkFile: File, vararg classNames: String): List<NovelSourceHandle>
```

## Metadata Constants

- `META_NOVEL_EXTENSION_CLASS = "tachiyomi.novelextension.class"`
- `META_NOVEL_EXTENSION_NSFW = "tachiyomi.novelextension.nsfw"`
- `META_NOVEL_EXTENSION_NOVEL = "tachiyomi.novelextension.novel"`
- `META_EXTENSION_CLASS = "tachiyomi.extension.class"`
- `META_EXTENSION_NSFW = "tachiyomi.extension.nsfw"`
- `META_TACHIYOMIX_NAME = "tachiyomix.name"`
- `META_TACHIYOMIX_EXTENSION_LIB = "tachiyomix.extensionLib"`
