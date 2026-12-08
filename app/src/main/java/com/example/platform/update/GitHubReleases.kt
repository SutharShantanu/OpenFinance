package com.example.platform.update

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

data class Release(
    val tag: String,
    val name: String,
    val notes: String,
    val publishedAt: String,
    val pageUrl: String,
    val apkUrl: String?,
    val checksumUrl: String? = null
) {
    /** The "What's new" list from the notes (CI writes it from commit subjects), without download/install sections. */
    val changes: String get() {
        val lines = notes.lines()
        val start = lines.indexOfFirst { it.trim().equals("### What's new", true) }
        val body = if (start >= 0) lines.drop(start + 1).takeWhile { !it.trimStart().startsWith("### ") && !it.startsWith("**Full Changelog") }
        else lines.filter { it.trimStart().startsWith("- ") || it.trimStart().startsWith("* ") }
        return body.joinToString("\n").trim()
    }
}

/** Reads release notes and the newest version from the project's GitHub releases (public API, no token). */
object GitHubReleases {
    const val REPO = "SutharShantanu/OpenFinance"
    const val REPO_URL = "https://github.com/$REPO"
    private val http = OkHttpClient.Builder().connectTimeout(10, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()

    /** Blocking. Newest first; empty when there are no releases; throws when the repo can't be read (e.g. private). */
    fun fetch(limit: Int = 5): List<Release> {
        http.newCall(
            Request.Builder().url("https://api.github.com/repos/$REPO/releases?per_page=$limit")
                .header("Accept", "application/vnd.github+json").build()
        ).execute().use { r ->
            check(r.code != 404) { "Releases aren't public (the repository is private)" }
            check(r.isSuccessful) { "GitHub returned ${r.code}" }
            return parseReleasesJson(r.body?.string().orEmpty())
        }
    }

    internal fun parseReleasesJson(rawJson: String): List<Release> {
        if (rawJson.isBlank()) return emptyList()
        val arr = JSONArray(rawJson)
        return (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            val tag = o.optString("tag_name")
            val assets = o.optJSONArray("assets") ?: JSONArray()
            val assetList = (0 until assets.length()).map { assets.getJSONObject(it) }
            val apkAsset = assetList.firstOrNull { it.optString("name") == "OpenFinance-$tag.apk" }
                ?: assetList.firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }
            val checksumAsset = assetList.firstOrNull {
                it.optString("name").equals("checksums.txt", ignoreCase = true)
            }
            Release(
                tag = tag,
                name = o.optString("name").ifBlank { tag },
                notes = o.optString("body"),
                publishedAt = o.optString("published_at").take(10),
                pageUrl = o.optString("html_url"),
                apkUrl = apkAsset?.optString("browser_download_url")?.takeIf { it.isNotBlank() },
                checksumUrl = checksumAsset?.optString("browser_download_url")?.takeIf { it.isNotBlank() }
            )
        }
    }

    /** "v1.2.0" > "1.1" style comparison on numeric parts. */
    fun isNewer(tag: String, current: String): Boolean {
        fun parts(v: String) = v.trimStart('v', 'V').split('.', '-').mapNotNull { it.toIntOrNull() }
        val a = parts(tag); val b = parts(current)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}
