package com.closer.app.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

data class AppUpdate(
    val version: String,
    val downloadUrl: String,
    val releaseUrl: String,
)

/**
 * Lightweight, permission-free GitHub Releases update checker.
 * Resolves the `github.com/.../releases/latest` 302 redirect (avoiding GitHub's
 * 60/hr unauthenticated REST API rate limit on VPNs and mobile carrier IPs).
 * Checks at most once every 12 h automatically; opens the HTTPS APK link in
 * the user's browser so the app never needs `REQUEST_INSTALL_PACKAGES`.
 */
object UpdateChecker {

    private const val REPO_BASE = "https://github.com/Udbhav7002/Couple_Distance"
    private const val LATEST_RELEASE_URL = "$REPO_BASE/releases/latest"
    private const val PREFS_NAME = "closer_updates"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val KEY_DISMISSED_VERSION = "dismissed_version"
    private const val KEY_CACHED_VERSION = "cached_version"
    private const val KEY_CACHED_DOWNLOAD_URL = "cached_download_url"
    private const val KEY_CACHED_RELEASE_URL = "cached_release_url"
    private const val CHECK_INTERVAL_MS = 12 * 60 * 60 * 1000L

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(false)
            .followSslRedirects(false)
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    sealed class CheckResult {
        data class Available(val update: AppUpdate) : CheckResult()
        data object UpToDate : CheckResult()
        data object Failed : CheckResult()
    }

    suspend fun check(
        context: Context,
        currentVersion: String,
        force: Boolean = false,
    ): CheckResult = withContext(Dispatchers.IO) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val dismissed = prefs.getString(KEY_DISMISSED_VERSION, null)
        val now = System.currentTimeMillis()

        if (!force) {
            val cached = loadCached(prefs, currentVersion, dismissed)
            val lastCheck = prefs.getLong(KEY_LAST_CHECK_MS, 0L)
            if (now - lastCheck < CHECK_INTERVAL_MS) {
                return@withContext if (cached != null) CheckResult.Available(cached) else CheckResult.UpToDate
            }
        }

        val parsed = suspendRunCatching {
            val req = Request.Builder()
                .url(LATEST_RELEASE_URL)
                .header("User-Agent", "Closer-Android/$currentVersion")
                .head()
                .build()
            val location = client.newCall(req).execute().use { resp ->
                if (resp.code !in 300..399) throw IOException("Unexpected HTTP ${resp.code}")
                resp.header("Location") ?: throw IOException("Missing Location header")
            }
            parseRedirectLocation(location, currentVersion)
        }

        if (parsed.isFailure) {
            val cached = if (!force) loadCached(prefs, currentVersion, dismissed) else null
            return@withContext if (cached != null) CheckResult.Available(cached) else CheckResult.Failed
        }

        prefs.edit().putLong(KEY_LAST_CHECK_MS, now).apply()
        val update = parsed.getOrNull()
        if (update == null) {
            prefs.edit()
                .remove(KEY_CACHED_VERSION)
                .remove(KEY_CACHED_DOWNLOAD_URL)
                .remove(KEY_CACHED_RELEASE_URL)
                .apply()
            return@withContext CheckResult.UpToDate
        }

        prefs.edit()
            .putString(KEY_CACHED_VERSION, update.version)
            .putString(KEY_CACHED_DOWNLOAD_URL, update.downloadUrl)
            .putString(KEY_CACHED_RELEASE_URL, update.releaseUrl)
            .apply()

        if (!force && update.version == dismissed) {
            return@withContext CheckResult.UpToDate
        }
        CheckResult.Available(update)
    }

    fun dismiss(context: Context, version: String) {
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DISMISSED_VERSION, version)
            .apply()
    }

    fun openDownload(context: Context, update: AppUpdate): Boolean {
        val url = update.downloadUrl.ifBlank { update.releaseUrl }
        if (!url.startsWith("https://")) return false
        return runCatching {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }.isSuccess
    }

    internal fun parseRedirectLocation(location: String, currentVersion: String): AppUpdate? {
        val trimmed = location.trim()
        val prefix = "/releases/tag/"
        val idx = trimmed.indexOf(prefix)
        if (idx < 0) return null
        val rawTag = trimmed.substring(idx + prefix.length).substringBefore('?').substringBefore('#').trim()
        if (rawTag.isEmpty()) return null
        val cleanVersion = normalizeVersion(rawTag)
        if (cleanVersion.isEmpty() || !isNewerVersion(cleanVersion, currentVersion)) return null
        val releaseUrl = "$REPO_BASE/releases/tag/$rawTag"
        val downloadUrl = "$REPO_BASE/releases/download/$rawTag/Closer-$rawTag.apk"
        return AppUpdate(
            version = cleanVersion,
            downloadUrl = downloadUrl,
            releaseUrl = releaseUrl,
        )
    }

    internal fun parseReleaseJson(raw: String, currentVersion: String): AppUpdate? {
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (json.optBoolean("draft", false) || json.optBoolean("prerelease", false)) return null

        val rawTag = json.optString("tag_name").trim()
        val cleanVersion = normalizeVersion(rawTag)
        if (cleanVersion.isEmpty() || !isNewerVersion(cleanVersion, currentVersion)) return null

        val releaseUrl = json.optString("html_url").trim().takeIf { it.startsWith("https://") }
            ?: return null

        var apkUrl: String? = null
        val assets = json.optJSONArray("assets")
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url").trim()
                if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                    apkUrl = url
                    break
                }
            }
        }
        return AppUpdate(
            version = cleanVersion,
            downloadUrl = apkUrl ?: releaseUrl,
            releaseUrl = releaseUrl,
        )
    }

    internal fun isNewerVersion(remote: String, current: String): Boolean {
        val r = versionParts(remote)
        val c = versionParts(current)
        if (r.isEmpty()) return false
        val maxLen = maxOf(r.size, c.size)
        for (i in 0 until maxLen) {
            val rv = r.getOrElse(i) { 0 }
            val cv = c.getOrElse(i) { 0 }
            if (rv != cv) return rv > cv
        }
        return false
    }

    private fun normalizeVersion(raw: String): String =
        raw.trim().removePrefix("v").removePrefix("V").substringBefore('-').trim()

    private fun versionParts(raw: String): List<Int> =
        normalizeVersion(raw)
            .split('.')
            .mapNotNull { it.toIntOrNull() }

    private fun loadCached(
        prefs: android.content.SharedPreferences,
        currentVersion: String,
        dismissed: String?,
    ): AppUpdate? {
        val ver = prefs.getString(KEY_CACHED_VERSION, null) ?: return null
        val dl = prefs.getString(KEY_CACHED_DOWNLOAD_URL, null) ?: return null
        val rel = prefs.getString(KEY_CACHED_RELEASE_URL, null) ?: return null
        if (!isNewerVersion(ver, currentVersion)) return null
        if (ver == dismissed) return null
        return AppUpdate(ver, dl, rel)
    }
}
