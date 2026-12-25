package com.tsundokukit

import com.tsundokukit.repo.ContentWarning
import com.tsundokukit.repo.RepoClient
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RepoClientTest {

    private val client = RepoClient(OkHttpClient())

    @Test
    fun `parses NovelSourcery index json`() {
        val sampleJson = """
            {
              "name": "NovelSourcery",
              "badgeLabel": "NS",
              "signingKey": "4281820d4866bb71bed3dec5224aad9cf4633d44a113682cfb0c3b1cfd71702d",
              "contact": {
                "website": "https://novelsourcery.github.io",
                "discord": "https://discord.gg/JG2K2jTjd6"
              },
              "iconUrl": "https://novelsourcery.github.io/android-chrome-192x192.png",
              "extensionList": {
                "extensions": [
                  {
                    "name": "Asianfanfics",
                    "packageName": "eu.kanade.tachiyomi.novelextension.all.asianfanfics",
                    "resources": {
                      "apkUrl": "https://github.com/NovelSourcery/extensions/releases/download/838a38c/tachiyomi-all.asianfanfics-v1.6.1.apk",
                      "iconUrl": "https://cdn.jsdelivr.net/gh/novelsourcery/extensions-source@main/src/all/asianfanfics/res/mipmap-xhdpi/ic_launcher.png",
                      "jarUrl": "https://github.com/NovelSourcery/extensions/releases/download/838a38c/tachiyomi-all.asianfanfics-v1.6.1.jar"
                    },
                    "extensionLib": "1.6",
                    "versionCode": "106001",
                    "versionName": "1.6.1",
                    "contentWarning": "CONTENT_WARNING_MIXED",
                    "sources": [
                      {
                        "id": "1209875535310282845",
                        "name": "Asianfanfics",
                        "language": "all",
                        "homeUrl": "https://www.asianfanfics.com"
                      }
                    ],
                    "isNovel": true
                  }
                ]
              }
            }
        """.trimIndent()

        val index = client.parseIndex(sampleJson)
        assertEquals("NovelSourcery", index.name)
        assertEquals("NS", index.badgeLabel)
        assertEquals(1, index.extensions.size)

        val ext = index.extensions.first()
        assertEquals("Asianfanfics", ext.name)
        assertEquals("eu.kanade.tachiyomi.novelextension.all.asianfanfics", ext.packageName)
        assertEquals(106001L, ext.versionCodeLong)
        assertEquals("1.6", ext.extensionLib)
        assertEquals(ContentWarning.CONTENT_WARNING_MIXED, ext.contentWarning)
        assertTrue(ext.isNsfw)
        assertTrue(ext.isNovel)
        assertFalse(ext.resources.apkUrl.isNullOrBlank())
        assertEquals(1, ext.sources.size)
        assertEquals(1209875535310282845L, ext.sources.first().idLong)
    }
}
