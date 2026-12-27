package com.rokx.liano

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ReleaseMetadataTest {
    private val url = "https://github.com/rokx/Liano/releases/download/v1.2.3/Liano-v1.2.3.apk"

    private fun metadata(download: String, state: String = "uploaded"): JSONObject {
        val asset = JSONObject()
            .put("name", "Liano-v1.2.3.apk")
            .put("state", state)
            .put("browser_download_url", download)
        return JSONObject().put("tag_name", "v1.2.3").put("assets", JSONArray().put(asset))
    }

    @Test
    fun offersPublishedApkOnlyForNewerVersions() {
        assertEquals(url, parseLatestRelease(metadata(url), "1.2.2")?.apkUrl)
        assertNull(parseLatestRelease(metadata(url), "1.2.3"))
    }

    @Test
    fun unexpectedOrIncompleteAssetsFallBackToReleasePage() {
        for (json in listOf(metadata("https://example.org/app.apk"), metadata(url, "starter"))) {
            val release = requireNotNull(parseLatestRelease(json, "1.2.2"))
            assertNull(release.apkUrl)
            assertEquals("https://github.com/rokx/Liano/releases/tag/v1.2.3", release.pageUrl)
        }
    }
}
