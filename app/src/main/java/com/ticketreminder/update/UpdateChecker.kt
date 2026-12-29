package com.ticketreminder.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** GitHub Release API response (relevant fields only). */
@Serializable
data class GitHubRelease(
    @SerialName("tag_name") val tagName: String,
    val body: String? = null,
    val draft: Boolean = false,
    val prerelease: Boolean = false,
    val assets: List<GitHubAsset> = emptyList(),
    @SerialName("published_at") val publishedAt: String? = null,
)

@Serializable
data class GitHubAsset(
    val name: String,
    val state: String = "uploaded",
    val digest: String? = null,
    @SerialName("browser_download_url") val browserDownloadUrl: String,
)

/** Parsed update information for display and download. */
data class UpdateInfo(
    val version: String,
    val tag: String,
    val releaseNotes: String,
    val apkUrl: String,
    val publishedAt: String,
    val digest: String? = null,
)

data class UpdateCheckResult(val update: UpdateInfo? = null, val error: String? = null)

/** GitHub's latest endpoint excludes prereleases. Check both channels in one request. */
class UpdateChecker(
    client: OkHttpClient,
    private val json: Json,
    private val repo: String,
    cache: Cache? = null,
) {
    /** Dedicated client with shorter timeout for fast-fail on launch check. */
    private val checkClient = client.newBuilder()
        .cache(cache)
        .followSslRedirects(false)
        .callTimeout(15, TimeUnit.SECONDS)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    suspend fun checkForUpdate(
        currentVersion: String,
        includeTests: Boolean,
        refresh: Boolean = false,
    ): UpdateCheckResult =
        withContext(Dispatchers.IO) {
            val request = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases")
                .header("Accept", "application/vnd.github+json")
                .apply { if (refresh) cacheControl(REVALIDATE) }
                .build()
            try {
                checkClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) {
                        val message = when (response.code) {
                            403, 429 -> "GitHub limited update checks. Please try again later."
                            else -> "Couldn’t check GitHub for updates (HTTP ${response.code}). Try again later."
                        }
                        return@withContext UpdateCheckResult(error = message)
                    }
                    val body = response.body?.string().orEmpty()
                    select(json.decodeFromString<List<GitHubRelease>>(body), currentVersion, includeTests)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: java.io.IOException) {
                UpdateCheckResult(error = "Couldn’t reach GitHub. Check your connection and try again.")
            } catch (_: kotlinx.serialization.SerializationException) {
                UpdateCheckResult(error = "Couldn’t read the GitHub release list. Try again later.")
            }
        }

    private fun select(
        releases: List<GitHubRelease>,
        current: String,
        includeTests: Boolean,
    ): UpdateCheckResult {
        var best: UpdateInfo? = null
        var foundChannel = false
        var missingApk = false
        for (release in releases) {
            if (release.draft) continue
            val tag = release.tagName
            val version = when {
                release.prerelease && includeTests && tag.startsWith("test-") -> tag.removePrefix("test-")
                !release.prerelease -> tag.removePrefix("v")
                else -> continue
            }
            if (!version.matches(VERSION)) continue
            foundChannel = true
            if (!isNewer(version, best?.version ?: current)) continue
            val asset = release.assets.firstOrNull { asset ->
                val url = asset.browserDownloadUrl.toHttpUrlOrNull()
                asset.state == "uploaded" && asset.name.endsWith(".apk", ignoreCase = true) &&
                    !asset.name.contains("debug", ignoreCase = true) &&
                    !asset.name.contains("androidTest", ignoreCase = true) &&
                    !asset.name.contains("unsigned", ignoreCase = true) &&
                    url?.isHttps == true && url.toString() == "https://github.com/$repo/releases/download/$tag/${asset.name}"
            }
            if (asset == null) {
                missingApk = true
                continue
            }
            best = UpdateInfo(version, tag, release.body.orEmpty(), asset.browserDownloadUrl,
                release.publishedAt.orEmpty(), asset.digest)
        }
        return when {
            best != null -> UpdateCheckResult(update = best)
            missingApk -> UpdateCheckResult(error = "A newer version has no installable APK yet. Check again later.")
            !foundChannel -> UpdateCheckResult(error = if (includeTests) "No releases published yet."
                else "No stable releases yet. Enable test releases to check previews.")
            else -> UpdateCheckResult()
        }
    }

    /** Numeric per-component semver comparison. Malformed input → false. */
    private fun isNewer(remote: String, local: String): Boolean {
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
    private companion object {
        val VERSION = Regex("""[0-9]{1,9}(?:\.[0-9]{1,9})*""")
        // Keep cached validators available for a conditional manual request.
        val REVALIDATE = CacheControl.Builder().maxAge(0, TimeUnit.SECONDS).build()
    }
}
