package com.tsundokukit

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.Signature
import android.os.Bundle
import com.tsundokukit.repo.ExtensionEntry
import com.tsundokukit.repo.ExtensionList
import com.tsundokukit.repo.ExtensionRepoIndex
import com.tsundokukit.repo.ExtensionResources
import eu.kanade.tachiyomi.AppInfo
import eu.kanade.tachiyomi.network.CloudflareChallengeSolver
import eu.kanade.tachiyomi.network.NetworkHelper
import eu.kanade.tachiyomi.source.NovelSource
import eu.kanade.tachiyomi.source.model.FilterList
import eu.kanade.tachiyomi.source.model.MangasPage
import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.SMangaUpdate
import eu.kanade.tachiyomi.source.online.HttpSource
import kotlinx.coroutines.test.runTest
import okhttp3.Cookie
import okhttp3.Headers
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger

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

    @Test
    fun `CloudflareInterceptor solves challenge and retries request with clearance cookie`() {
        val calls = AtomicInteger(0)
        lateinit var helper: NetworkHelper
        val solver = CloudflareChallengeSolver { url, _ ->
            helper.cookieJar.saveFromResponse(
                url,
                listOf(Cookie.Builder().domain(url.host).name("cf_clearance").value("solved_token").build()),
            )
            true
        }
        helper = NetworkHelper(
            context = app,
            cloudflareSolver = solver,
        ) {
            addInterceptor { chain ->
                val attempt = calls.incrementAndGet()
                val req = chain.request()
                if (attempt == 1) {
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(403)
                        .message("Forbidden")
                        .header("Server", "cloudflare")
                        .header("cf-mitigated", "challenge")
                        .body("<html><title>Just a moment...</title></html>".toResponseBody("text/html".toMediaType()))
                        .build()
                } else {
                    val cookies = helper.cookieJar.loadForRequest(req.url).joinToString("; ") { "${it.name}=${it.value}" }
                    Response.Builder()
                        .request(req)
                        .protocol(Protocol.HTTP_1_1)
                        .code(200)
                        .message("OK")
                        .body("ok:$cookies".toResponseBody("text/plain".toMediaType()))
                        .build()
                }
            }
        }

        val response = helper.client.newCall(
            Request.Builder().url("https://example.com/novels").build(),
        ).execute()

        assertEquals(200, response.code)
        assertEquals(2, calls.get())
        assertTrue(response.body.string().contains("cf_clearance=solved_token"))
    }

    @Test
    fun `NovelSourceHandle recovers from deep recursion on large stack`() = runTest {
        fun recurse(n: Int): Int = if (n == 0) 42 else recurse(n - 1)

        val deepSource = object : HttpSource(), NovelSource {
            override val name = "DeepRegex"
            override val lang = "en"
            override val baseUrl = "https://example.com"
            override val supportsLatest = false

            override suspend fun getPopularManga(page: Int): MangasPage {
                // ~25k frames overflows a 1 MB thread stack, succeeds on the 8 MB fallback thread.
                val value = recurse(25_000)
                return MangasPage(
                    listOf(SManga.create().apply { url = "/$value"; title = "Result $value" }),
                    hasNextPage = false,
                )
            }

            override suspend fun getLatestUpdates(page: Int) = throw UnsupportedOperationException()
            override suspend fun getSearchManga(page: Int, query: String, filters: FilterList) =
                getPopularManga(page)
            override suspend fun getMangaUpdate(
                manga: SManga,
                chapters: List<SChapter>,
                fetchDetails: Boolean,
                fetchChapters: Boolean,
            ) = SMangaUpdate(manga, chapters)
            override suspend fun getPageList(chapter: SChapter) = emptyList<Page>()
            override suspend fun fetchPageText(page: Page) = ""
            override fun getMangaUrl(manga: SManga) = baseUrl + manga.url
            override fun getChapterUrl(chapter: SChapter) = baseUrl + chapter.url
        }

        val page = NovelSourceHandle(deepSource).getPopular(1)
        assertEquals("Result 42", page.mangas.single().title)
    }

    @Test
    fun `checkUpdates detects newer versionCode and removeCachedExtension deletes read-only apks`() = runTest {
        val installed = listOf(
            ExtensionMetadata(
                packageName = "eu.kanade.tachiyomi.novelextension.en.novgo",
                name = "Novgo",
                versionName = "1.6.1",
                versionCode = 106001L,
                isNovel = true,
                isNsfw = false,
                extensionLib = "1.6",
                sourceClasses = listOf("keiyoushi.source.Generated"),
            ),
            ExtensionMetadata(
                packageName = "eu.kanade.tachiyomi.novelextension.en.royalroad",
                name = "RoyalRoad",
                versionName = "1.6.5",
                versionCode = 106005L,
                isNovel = true,
                isNsfw = false,
                extensionLib = "1.6",
                sourceClasses = listOf("keiyoushi.source.Generated"),
            ),
        )
        val index = ExtensionRepoIndex(
            name = "NovelSourcery",
            extensionList = ExtensionList(
                extensions = listOf(
                    ExtensionEntry(
                        name = "Novgo",
                        packageName = "eu.kanade.tachiyomi.novelextension.en.novgo",
                        versionCode = "106002",
                        versionName = "1.6.2",
                    ),
                    ExtensionEntry(
                        name = "RoyalRoad",
                        packageName = "eu.kanade.tachiyomi.novelextension.en.royalroad",
                        versionCode = "106005",
                        versionName = "1.6.5",
                    ),
                ),
            ),
        )

        val updates = TsundokuKit.checkUpdates(installed, index)
        assertEquals(1, updates.size)
        assertEquals("eu.kanade.tachiyomi.novelextension.en.novgo", updates.single().packageName)
        assertEquals(106001L, updates.single().currentVersionCode)
        assertEquals(106002L, updates.single().newVersionCode)

        val cacheDir = File(app.cacheDir, "test_ext_cleanup").apply {
            deleteRecursively()
            mkdirs()
        }
        val oldApk = File(cacheDir, "eu.kanade.tachiyomi.novelextension.en.novgo-v1.6.1.apk").apply {
            writeText("old")
            setReadOnly()
        }
        val removed = TsundokuKit.removeCachedExtension(
            "eu.kanade.tachiyomi.novelextension.en.novgo",
            cacheDir,
        )
        assertEquals(1, removed)
        assertTrue(!oldApk.exists())
        cacheDir.deleteRecursively()
    }

    @Test
    fun `checkUpdatesMultiRepo picks highest compatible version and filters incompatible extensionLib`() = runTest {
        val installed = listOf(
            ExtensionMetadata(
                packageName = "eu.kanade.tachiyomi.novelextension.en.novgo",
                name = "Novgo",
                versionName = "1.6.1",
                versionCode = 106001L,
                isNovel = true,
                isNsfw = false,
                extensionLib = "1.6",
                sourceClasses = listOf("keiyoushi.source.Generated"),
            ),
        )
        val repoA = ExtensionRepoIndex(
            name = "RepoA",
            extensionList = ExtensionList(
                extensions = listOf(
                    ExtensionEntry(
                        name = "Novgo",
                        packageName = "eu.kanade.tachiyomi.novelextension.en.novgo",
                        extensionLib = "1.6",
                        versionCode = "106002",
                        versionName = "1.6.2",
                    ),
                ),
            ),
        )
        val repoB = ExtensionRepoIndex(
            name = "RepoB",
            extensionList = ExtensionList(
                extensions = listOf(
                    ExtensionEntry(
                        name = "Novgo",
                        packageName = "eu.kanade.tachiyomi.novelextension.en.novgo",
                        extensionLib = "1.6",
                        versionCode = "106005",
                        versionName = "1.6.5",
                    ),
                ),
            ),
        )
        val repoFuture = ExtensionRepoIndex(
            name = "RepoFuture",
            extensionList = ExtensionList(
                extensions = listOf(
                    ExtensionEntry(
                        name = "Novgo",
                        packageName = "eu.kanade.tachiyomi.novelextension.en.novgo",
                        extensionLib = "2.0",
                        versionCode = "200001",
                        versionName = "2.0.1",
                    ),
                ),
            ),
        )

        val updates = TsundokuKit.checkUpdatesMultiRepo(
            installed = installed,
            repos = listOf(
                "https://repo-a.example/index.pb" to repoA,
                "https://repo-b.example/index.pb" to repoB,
                "https://repo-future.example/index.pb" to repoFuture,
            ),
        )

        assertEquals(1, updates.size)
        assertEquals(106005L, updates.single().newVersionCode)
        assertEquals("https://repo-b.example/index.pb", updates.single().repoUrl)

        val batch = TsundokuKit.updateExtensions(
            listOf(
                updates.single().copy(
                    available = updates.single().available.copy(
                        resources = ExtensionResources(apkUrl = null),
                    ),
                ),
            ),
        )
        assertEquals(1, batch.size)
        assertTrue(batch.single() is UpdateResult.Failure)

        val rollbackDir = File(app.cacheDir, "test_rollback").apply {
            deleteRecursively()
            mkdirs()
        }
        File(rollbackDir, "eu.kanade.tachiyomi.novelextension.en.novgo-v1.6.1.apk").writeText("v1")
        assertTrue(!TsundokuKit.canRollback("eu.kanade.tachiyomi.novelextension.en.novgo", rollbackDir))
        File(rollbackDir, "eu.kanade.tachiyomi.novelextension.en.novgo-v1.6.2.apk").writeText("v2")
        assertTrue(TsundokuKit.canRollback("eu.kanade.tachiyomi.novelextension.en.novgo", rollbackDir))
        assertEquals(null, TsundokuKit.rollbackExtension("eu.kanade.tachiyomi.novelextension.en.other", rollbackDir))
        val cleared = TsundokuKit.clearDownloadCache(rollbackDir)
        assertEquals(2, cleared)
        TsundokuKit.clearNetworkCache()
        rollbackDir.deleteRecursively()
    }

    @Test
    fun `extractSigningKeySha256 computes expected certificate fingerprint`() {
        val certBytes = "test-signing-cert-bytes".toByteArray()
        val expectedSha = MessageDigest.getInstance("SHA-256")
            .digest(certBytes)
            .joinToString("") { "%02x".format(it) }

        val pkgInfo = PackageInfo().apply {
            @Suppress("DEPRECATION")
            signatures = arrayOf(Signature(certBytes))
        }
        val actual = TsundokuKit.extensionLoader.extractSigningKeySha256(pkgInfo)
        assertTrue(expectedSha in actual)
    }
}
