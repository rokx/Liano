package com.rokx.liano

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal const val RELEASES_PAGE = "https://github.com/rokx/Liano/releases"
private const val LATEST_RELEASE = "https://api.github.com/repos/rokx/Liano/releases/latest"
private val versionPattern = Regex("""v?\d+(?:\.\d+)*""")

internal data class LianoRelease(val tag: String, val apkUrl: String?) {
    val pageUrl: String get() = "$RELEASES_PAGE/tag/$tag"
}

internal fun isNewerVersion(candidate: String, installed: String): Boolean {
    fun parts(version: String): List<Int> {
        require(versionPattern.matches(version))
        return version.removePrefix("v").split('.').map { it.toInt() }
    }

    val latest = parts(candidate)
    val current = parts(installed)
    for (index in 0 until maxOf(latest.size, current.size)) {
        val comparison = latest.getOrElse(index) { 0 }.compareTo(current.getOrElse(index) { 0 })
        if (comparison != 0) return comparison > 0
    }
    return false
}

internal fun parseLatestRelease(json: JSONObject, installed: String): LianoRelease? {
    val tag = json.getString("tag_name")
    if (!isNewerVersion(tag, installed)) return null

    // Only offer the signed artifact named by android-release.yml.
    val expectedName = "Liano-$tag.apk"
    val expectedUrl = "$RELEASES_PAGE/download/$tag/$expectedName"
    val assets = json.optJSONArray("assets")
    val available = (0 until (assets?.length() ?: 0)).any { index ->
        val asset = assets?.optJSONObject(index) ?: return@any false
        asset.optString("state") == "uploaded" &&
            asset.optString("name") == expectedName &&
            asset.optString("browser_download_url") == expectedUrl
    }
    return LianoRelease(tag, expectedUrl.takeIf { available })
}

internal fun fetchLatestRelease(installed: String): LianoRelease? {
    val connection = URL(LATEST_RELEASE).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout = 5_000
        connection.readTimeout = 8_000
        connection.useCaches = false
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        connection.setRequestProperty("User-Agent", "Liano-Android")
        check(connection.responseCode == HttpURLConnection.HTTP_OK)
        val json = connection.inputStream.bufferedReader().use { JSONObject(it.readText()) }
        return parseLatestRelease(json, installed)
    } finally {
        connection.disconnect()
    }
}
