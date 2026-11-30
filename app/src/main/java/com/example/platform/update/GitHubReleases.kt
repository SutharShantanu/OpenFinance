package com.example.platform.update

import java.util.concurrent.TimeUnit
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray

data class Release(val tag: String, val name: String, val notes: String, val publishedAt: String, val pageUrl: String, val apkUrl: String?) {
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
            val arr = JSONArray(r.body?.string().orEmpty())
            return (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                val assets = o.optJSONArray("assets") ?: JSONArray()
                val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                    .firstOrNull { it.optString("name").endsWith(".apk") }?.optString("browser_download_url")
                Release(
                    tag = o.optString("tag_name"),
                    name = o.optString("name").ifBlank { o.optString("tag_name") },
                    notes = o.optString("body"),
                    publishedAt = o.optString("published_at").take(10),
                    pageUrl = o.optString("html_url"),
                    apkUrl = apk
                )
            }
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
