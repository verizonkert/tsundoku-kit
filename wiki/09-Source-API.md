# 09. Source API

`NovelSourceHandle` wraps any loaded `Source` (`HttpSource`, `CatalogueSource`, `NovelSource`, `ConfigurableSource`, `RateLimited`) with coroutine-friendly `Dispatchers.IO` methods.

| Method | Description |
| --- | --- |
| `getPopular(page)` | Fetches popular novels (`MangasPage`) |
| `getLatest(page)` | Fetches latest updated novels (`MangasPage`) |
| `search(page, query, filters)` | Searches novels with optional `FilterList` |
| `getDetails(novel)` | Fetches novel metadata (`SManga`) |
| `getChapters(novel)` | Fetches chapter list (`List<SChapter>`) |
| `getUpdate(novel, existing, fetchDetails, fetchChapters)` | Combined update call (`SMangaUpdate`) |
| `getPageList(chapter)` | Fetches `List<Page>` for a chapter |
| `fetchPageText(page)` | Fetches novel text for a single `Page` via `NovelSource` |
| `getChapterText(chapter, separator)` | Convenience helper joining all pages of a chapter |
