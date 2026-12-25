# Browse & Search

```kotlin
// Popular novels
val popularPage = source.getPopular(page = 1)
popularPage.mangas.forEach { novel ->
    println("${novel.title} -> ${novel.url}")
}

// Latest updates (check supportsLatest first)
if (source.supportsLatest) {
    val latestPage = source.getLatest(page = 1)
}

// Search with query & default filters
val filters = source.getFilterList()
val searchResults = source.search(page = 1, query = "shadow", filters = filters)
```
