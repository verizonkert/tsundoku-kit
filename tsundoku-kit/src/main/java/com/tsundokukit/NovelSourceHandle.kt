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
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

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

    suspend fun getPopular(page: Int = 1): MangasPage = runSourceCall {
        source.getPopularManga(page)
    }

    suspend fun getLatest(page: Int = 1): MangasPage = runSourceCall {
        source.getLatestUpdates(page)
    }

    suspend fun search(
        page: Int = 1,
        query: String = "",
        filters: FilterList = getFilterList(),
    ): MangasPage = runSourceCall {
        source.getSearchManga(page, query, filters)
    }

    suspend fun getDetails(novel: SManga): SManga = runSourceCall {
        source.getMangaUpdate(novel, emptyList(), fetchDetails = true, fetchChapters = false).manga
    }

    suspend fun getChapters(novel: SManga): List<SChapter> = runSourceCall {
        source.getMangaUpdate(novel, emptyList(), fetchDetails = false, fetchChapters = true).chapters
    }

    suspend fun getUpdate(
        novel: SManga,
        existingChapters: List<SChapter> = emptyList(),
        fetchDetails: Boolean = true,
        fetchChapters: Boolean = true,
    ): SMangaUpdate = runSourceCall {
        source.getMangaUpdate(novel, existingChapters, fetchDetails, fetchChapters)
    }

    suspend fun getPageList(chapter: SChapter): List<Page> = runSourceCall {
        source.getPageList(chapter)
    }

    suspend fun fetchPageText(page: Page): String = runSourceCall {
        val ns = novelSource
            ?: throw UnsupportedOperationException("Source '$name' does not implement NovelSource")
        ns.fetchPageText(page)
    }

    suspend fun getChapterText(chapter: SChapter, separator: String = "\n\n"): String =
        runSourceCall {
            val pages = source.getPageList(chapter)
            val ns = novelSource
                ?: throw UnsupportedOperationException("Source '$name' does not implement NovelSource")
            pages.map { page -> ns.fetchPageText(page) }.joinToString(separator)
        }

    /**
     * Runs extension calls on [Dispatchers.IO], retrying once on an 8 MB stack thread if an
     * extension overflows the default 1 MB thread stack (e.g. recursive regexes on large HTML/RSC pages).
     */
    private suspend fun <T> runSourceCall(block: suspend () -> T): T =
        withContext(Dispatchers.IO) {
            try {
                block()
            } catch (_: StackOverflowError) {
                runOnLargeStack(block)
            }
        }

    private suspend fun <T> runOnLargeStack(block: suspend () -> T): T =
        suspendCancellableCoroutine { cont ->
            val thread = Thread(
                null,
                {
                    try {
                        val result = runBlocking { block() }
                        if (cont.isActive) cont.resume(result)
                    } catch (t: Throwable) {
                        if (cont.isActive) cont.resumeWithException(t)
                    }
                },
                "tsundoku-large-stack",
                LARGE_STACK_SIZE_BYTES,
            ).apply {
                isDaemon = true
            }
            cont.invokeOnCancellation { thread.interrupt() }
            thread.start()
        }

    private companion object {
        const val LARGE_STACK_SIZE_BYTES = 24L * 1024L * 1024L
    }
}
