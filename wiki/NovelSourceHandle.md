# NovelSourceHandle

`class NovelSourceHandle(val source: Source)` (`com.tsundokukit.NovelSourceHandle`)

## Properties

- `id: Long`
- `name: String`
- `lang: String`
- `baseUrl: String?`
- `supportsLatest: Boolean`
- `isNovelSource: Boolean`
- `catalogueSource: CatalogueSource?`
- `httpSource: HttpSource?`
- `novelSource: NovelSource?`
- `configurableSource: ConfigurableSource?`
- `rateLimited: RateLimited?`

## Methods

```kotlin
fun getFilterList(): FilterList
fun getNovelUrl(novel: SManga): String?
fun getChapterUrl(chapter: SChapter): String?

suspend fun getPopular(page: Int = 1): MangasPage
suspend fun getLatest(page: Int = 1): MangasPage
suspend fun search(page: Int = 1, query: String = "", filters: FilterList = getFilterList()): MangasPage
suspend fun getDetails(novel: SManga): SManga
suspend fun getChapters(novel: SManga): List<SChapter>
suspend fun getUpdate(
    novel: SManga,
    existingChapters: List<SChapter> = emptyList(),
    fetchDetails: Boolean = true,
    fetchChapters: Boolean = true,
): SMangaUpdate
suspend fun getPageList(chapter: SChapter): List<Page>
suspend fun fetchPageText(page: Page): String
suspend fun getChapterText(chapter: SChapter, separator: String = "\n\n"): String
```
