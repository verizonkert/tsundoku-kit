package com.tsundokukit

import eu.kanade.tachiyomi.source.CatalogueSource
import eu.kanade.tachiyomi.source.ConfigurableSource
import eu.kanade.tachiyomi.source.NovelSource
import eu.kanade.tachiyomi.source.RateLimited
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Coroutine-friendly wrapper around a dynamically loaded [Source] / [NovelSource].
 */
class NovelSourceHandle(val source: Source) {

    val id: Long get() = source.id
    val name: String get() = source.name
    val supportsLatest: Boolean get() = source.supportsLatest

    val catalogueSource: CatalogueSource? get() = source as? CatalogueSource
    val httpSource: HttpSource? get() = source as? HttpSource
    val novelSource: NovelSource? get() = source as? NovelSource
    val configurableSource: ConfigurableSource? get() = source as? ConfigurableSource
    val rateLimited: RateLimited? get() = source as? RateLimited

    val lang: String get() = catalogueSource?.lang ?: "all"
    val baseUrl: String? get() = httpSource?.baseUrl
    val isNovelSource: Boolean get() = novelSource?.isNovelSource == true

    fun getFilterList(): FilterList = source.getFilterList()

    fun getNovelUrl(novel: SManga): String? = httpSource?.getMangaUrl(novel)

    fun getChapterUrl(chapter: SChapter): String? = httpSource?.getChapterUrl(chapter)

    suspend fun getPopular(page: Int = 1): MangasPage = withContext(Dispatchers.IO) {
        source.getPopularManga(page)
    }

    suspend fun getLatest(page: Int = 1): MangasPage = withContext(Dispatchers.IO) {
        source.getLatestUpdates(page)
    }

    suspend fun search(
        page: Int = 1,
        query: String = "",
        filters: FilterList = getFilterList(),
    ): MangasPage = withContext(Dispatchers.IO) {
        source.getSearchManga(page, query, filters)
    }

    suspend fun getDetails(novel: SManga): SManga = withContext(Dispatchers.IO) {
        source.getMangaUpdate(novel, emptyList(), fetchDetails = true, fetchChapters = false).manga
    }

    suspend fun getChapters(novel: SManga): List<SChapter> = withContext(Dispatchers.IO) {
        source.getMangaUpdate(novel, emptyList(), fetchDetails = false, fetchChapters = true).chapters
    }

    suspend fun getUpdate(
        novel: SManga,
        existingChapters: List<SChapter> = emptyList(),
        fetchDetails: Boolean = true,
        fetchChapters: Boolean = true,
    ): SMangaUpdate = withContext(Dispatchers.IO) {
        source.getMangaUpdate(novel, existingChapters, fetchDetails, fetchChapters)
    }

    suspend fun getPageList(chapter: SChapter): List<Page> = withContext(Dispatchers.IO) {
        source.getPageList(chapter)
    }

    suspend fun fetchPageText(page: Page): String = withContext(Dispatchers.IO) {
        val ns = novelSource
            ?: throw UnsupportedOperationException("Source '$name' does not implement NovelSource")
        ns.fetchPageText(page)
    }

    suspend fun getChapterText(chapter: SChapter, separator: String = "\n\n"): String =
        withContext(Dispatchers.IO) {
            val pages = getPageList(chapter)
            pages.map { page -> fetchPageText(page) }.joinToString(separator)
        }
}
