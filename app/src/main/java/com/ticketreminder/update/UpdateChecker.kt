package com.ticketreminder.update

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** GitHub Release API response (relevant fields only). */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String = "",
    val assets: List<GitHubAsset> = emptyList(),
    @SerialName("published_at") val publishedAt: String = "",
)

@Serializable
data class GitHubAsset(
    val name: String,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
)

/** Parsed update information for display and download. */
data class UpdateInfo(
    val version: String,
    val tag: String,
    val releaseNotes: String,
    val apkUrl: String,
    val publishedAt: String,
)

/**
 * Checks GitHub Releases for a newer version than [currentVersion].
 *
 * Returns `null` when: no releases exist (404), rate-limited (403),
 * network error, malformed tag, no APK asset, or already up to date.
 */
class UpdateChecker(
    client: OkHttpClient,
    private val json: Json,
    private val repo: String,
) {
    /** Dedicated client with shorter timeout for fast-fail on launch check. */
    private val checkClient = client.newBuilder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(currentVersion: String): UpdateInfo? =
        withContext(Dispatchers.IO) {
            try {
                val request = Request.Builder()
                    .url("https://api.github.com/repos/$repo/releases/latest")
                    .header("Accept", "application/vnd.github.v3+json")
                    .build()

                checkClient.newCall(request).execute().use { response ->
                    // 404 = no releases yet, 403 = rate-limited → treat as no update
                    if (response.code == 404 || response.code == 403) return@withContext null
                    if (!response.isSuccessful) return@withContext null

                    val body = response.body?.string() ?: return@withContext null
                    val release = json.decodeFromString<GitHubRelease>(body)

                    val version = release.tagName.removePrefix("v")
                    if (!isNewer(version, currentVersion)) return@withContext null

                    val apkAsset = release.assets.find { asset ->
                        asset.name.endsWith(".apk", ignoreCase = true) &&
                            !asset.name.contains("debug", ignoreCase = true) &&
                            asset.browserDownloadUrl.toHttpUrlOrNull()?.isHttps == true
                    }
                        ?: return@withContext null

                    UpdateInfo(
                        version = version,
                        tag = release.tagName,
                        releaseNotes = release.body,
                        apkUrl = apkAsset.browserDownloadUrl,
                        publishedAt = release.publishedAt,
                    )
                }
            } catch (_: Exception) {
                null
            }
        }

    /** Numeric per-component semver comparison. Malformed input → false. */
    private fun isNewer(remote: String, local: String): Boolean {
        if (remote.any { it !in '0'..'9' && it != '.' }) return false
        val remoteParts = remote.split(".").map { it.toIntOrNull() ?: return false }
        val localParts = local.split(".").map { it.toIntOrNull() ?: return false }
        for (i in 0 until maxOf(remoteParts.size, localParts.size)) {
            val r = remoteParts.getOrNull(i) ?: 0
            val l = localParts.getOrNull(i) ?: 0
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
