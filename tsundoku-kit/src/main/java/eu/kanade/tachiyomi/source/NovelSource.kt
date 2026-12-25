package eu.kanade.tachiyomi.source

import eu.kanade.tachiyomi.source.model.Page

interface NovelSource {
    val isNovelSource: Boolean
        get() = true

    suspend fun fetchPageText(page: Page): String
}
