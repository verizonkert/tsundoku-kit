package com.tsundokukit

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.os.Bundle
import eu.kanade.tachiyomi.AppInfo
import eu.kanade.tachiyomi.source.NovelSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.test.runTest
import okhttp3.Headers
import okhttp3.brotli.BrotliInterceptor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.get

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HostRuntimeTest {

    private lateinit var app: Application

    @Before
    fun setUp() {
        app = RuntimeEnvironment.getApplication()
        TsundokuKit.init(
            application = app,
            appVersionCode = 42,
            appVersionName = "2.1.0",
        )
    }

    @Test
    fun `AppInfo and Injekt bindings are configured`() {
        assertEquals(42, AppInfo.getVersionCode())
        assertEquals("2.1.0", AppInfo.getVersionName())
        assertEquals(app, Injekt.get<Application>())
    }

    @Test
    fun `NetworkHelper satisfies KeiSource interceptor assertions`() {
        val client = TsundokuKit.networkHelper.client
        val interceptorNames = client.interceptors.map { it.javaClass.simpleName }

        assertTrue("UncaughtExceptionInterceptor" in interceptorNames)
        assertTrue("UserAgentInterceptor" in interceptorNames)
        assertTrue("CloudflareInterceptor" in interceptorNames)

        val networkInterceptors = client.networkInterceptors
        assertTrue(networkInterceptors.none { it.javaClass.simpleName == "IgnoreGzipInterceptor" })
        assertTrue(networkInterceptors.none { it is BrotliInterceptor })
    }

    @Test
    fun `HttpSource and NovelSourceHandle execute novel lifecycle`() = runTest {
        val fakeSource = object : HttpSource(), NovelSource {
            override val name = "FakeNovel"
            override val lang = "en"
            override val baseUrl = "https://example.com"
            override val supportsLatest = true

            override suspend fun getPopularManga(page: Int): MangasPage {
                val novel = SManga.create().apply {
                    url = "/novel/1"
                    title = "Test Novel"
                }
                return MangasPage(listOf(novel), hasNextPage = false)
            }

            override suspend fun getLatestUpdates(page: Int) = getPopularManga(page)

            override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
                getPopularManga(page)

            override suspend fun getMangaUpdate(
                manga: SManga,
                chapters: List<SChapter>,
                fetchDetails: Boolean,
                fetchChapters: Boolean,
            ): SMangaUpdate {
                val updated = SManga.create().apply {
                    url = manga.url
                    title = manga.title
                    author = "Author"
                    initialized = true
                }
                val ch = SChapter.create().apply {
                    url = "/novel/1/ch-1"
                    name = "Chapter 1"
                    chapter_number = 1f
                }
                return SMangaUpdate(updated, listOf(ch))
            }

            override suspend fun getPageList(chapter: SChapter): List<Page> =
                listOf(Page(0, url = chapter.url), Page(1, url = chapter.url))

            override suspend fun fetchPageText(page: Page): String =
                "Paragraph ${page.index + 1}"

            override fun getMangaUrl(manga: SManga) = "$baseUrl${manga.url}"
            override fun getChapterUrl(chapter: SChapter) = "$baseUrl${chapter.url}"
        }

        // Verify KeiSource's headers$delegate reflection compatibility
        val delegateField = HttpSource::class.java.getDeclaredField("headers\$delegate")
        delegateField.isAccessible = true
        val customDelegate = object : Lazy<Headers> {
            override val value: Headers get() = Headers.headersOf("X-Test", "1")
            override fun isInitialized() = true
        }
        delegateField.set(fakeSource, customDelegate)
        assertEquals("1", fakeSource.headers["X-Test"])

        val handle = NovelSourceHandle(fakeSource)
        assertTrue(handle.isNovelSource)
        assertTrue(handle.id > 0L)
        assertEquals("FakeNovel (EN)", fakeSource.toString())

        val popular = handle.getPopular(1)
        assertEquals(1, popular.mangas.size)

        val details = handle.getDetails(popular.mangas.first())
        assertEquals("Author", details.author)

        val chapters = handle.getChapters(details)
        assertEquals(1, chapters.size)

        val text = handle.getChapterText(chapters.first())
        assertEquals("Paragraph 1\n\nParagraph 2", text)
    }

    @Test
    fun `ExtensionLoader extracts NovelSourcery manifest metadata`() {
        val meta = Bundle().apply {
            putString(ExtensionLoader.META_NOVEL_EXTENSION_CLASS, "keiyoushi.source.Generated;.Local")
            putInt(ExtensionLoader.META_NOVEL_EXTENSION_NSFW, 1)
            putInt(ExtensionLoader.META_NOVEL_EXTENSION_NOVEL, 1)
            putString(ExtensionLoader.META_TACHIYOMIX_NAME, "Novgo")
            putString(ExtensionLoader.META_TACHIYOMIX_EXTENSION_LIB, "1.6")
        }
        val pkgInfo = PackageInfo().apply {
            packageName = "eu.kanade.tachiyomi.novelextension.en.allnovelfull"
            versionName = "1.6.1"
            @Suppress("DEPRECATION")
            versionCode = 106001
            applicationInfo = ApplicationInfo().apply {
                metaData = meta
            }
        }

        val parsed = TsundokuKit.extensionLoader.extractMetadata(pkgInfo)
        assertEquals("Novgo", parsed.name)
        assertTrue(parsed.isNovel)
        assertTrue(parsed.isNsfw)
        assertEquals("1.6", parsed.extensionLib)
        assertEquals(
            listOf(
                "keiyoushi.source.Generated",
                "eu.kanade.tachiyomi.novelextension.en.allnovelfull.Local",
            ),
            parsed.sourceClasses,
        )
    }
}
