# Details & Reader

```kotlin
// Fetch updated novel details and chapter list in one call
val update = source.getUpdate(
    novel = novel,
    existingChapters = emptyList(),
    fetchDetails = true,
    fetchChapters = true,
)

println("Author: ${update.manga.author}")
println("Description: ${update.manga.description}")
println("Chapters: ${update.chapters.size}")

// Read chapter text (joins all pages returned by getPageList + fetchPageText)
val firstChapter = update.chapters.last()
val htmlOrText = source.getChapterText(firstChapter)
```
