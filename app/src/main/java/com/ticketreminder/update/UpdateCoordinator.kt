package com.ticketreminder.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** UI state for the update flow. */
data class UpdateState(
    val isChecking: Boolean = false,
    val includeTests: Boolean = false,
    val checkMessage: String? = null,
    val updateInfo: UpdateInfo? = null,
    val showDialog: Boolean = false,
    val downloadProgress: Float? = null,
    val isDownloading: Boolean = false,
    val error: String? = null,
)

/**
 * Orchestrates the update flow: check → dialog → download → install.
 *
 * - [checkOnLaunch]: non-blocking check on app start (guarded against re-entry).
 * - [checkManual]: manual check from Settings, even after choosing Later.
 * - [startDownload]: downloads APK and triggers system installer.
 * - Dismissal is persisted per-version in SharedPreferences.
 */
class UpdateCoordinator(
    private val context: Context,
    private val checker: UpdateChecker,
    private val prefs: android.content.SharedPreferences,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(UpdateState(
        includeTests = prefs.getBoolean(PREF_INCLUDE_TESTS, com.ticketreminder.BuildConfig.TEST_UPDATES),
    ))
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val downloader = ApkDownloader(context)
    private var hasCheckedOnLaunch = false

    /** Non-blocking launch check. Guarded against activity recreation. */
    fun checkOnLaunch() {
        if (hasCheckedOnLaunch) return
        hasCheckedOnLaunch = true
        check(manual = false)
    }

    fun checkManual() = check(manual = true)

    fun setIncludeTests(enabled: Boolean) {
        if (_state.value.isChecking || _state.value.isDownloading) return
        prefs.edit { putBoolean(PREF_INCLUDE_TESTS, enabled) }
        _state.value = UpdateState(includeTests = enabled)
    }

    private fun check(manual: Boolean) {
        val state = _state.value
        if (state.isChecking || state.isDownloading) return
        _state.value = UpdateState(isChecking = true, includeTests = state.includeTests)
        scope.launch {
            val result = checker.checkForUpdate(currentVersion(), state.includeTests)
            val info = result.update
            val show = info != null && (manual || !isDismissed(info.version))
            _state.value = UpdateState(
                includeTests = state.includeTests,
                updateInfo = info,
                showDialog = show,
                checkMessage = when {
                    !manual -> null
                    result.error != null -> result.error
                    info != null -> "Version ${info.version} is available."
                    else -> "You're up to date."
                },
            )
        }
    }

    /** Downloads the APK and triggers the system installer. */
    fun startDownload() {
        if (_state.value.isDownloading) return
        val info = _state.value.updateInfo ?: return
        _state.value = _state.value.copy(
            isDownloading = true,
            downloadProgress = 0f,
            error = null,
        )

        scope.launch {
            val file = downloader.download(info.apkUrl, info.digest) { progress ->
                _state.value = _state.value.copy(downloadProgress = progress)
            }

            if (file != null && isUpgrade(file)) {
                try {
                    triggerInstall(file)
                } catch (_: RuntimeException) {
                    _state.value = _state.value.copy(
                        isDownloading = false, downloadProgress = null,
                        error = "Couldn’t open the installer. Allow app installs from Ticket Reminder in Android settings.",
                    )
                    return@launch
                }
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadProgress = null,
                    showDialog = false,
                )
            } else {
                file?.delete()
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadProgress = null,
                    error = "Couldn’t download or verify this update. Tap Update to retry.",
                )
            }
        }
    }

    /** "Later" — dismiss and remember this version so we don't re-prompt. */
    fun dismissForVersion() {
        val version = _state.value.updateInfo?.version ?: return
        prefs.edit { putString(PREF_DISMISSED_VERSION, version) }
        _state.value = _state.value.copy(showDialog = false, updateInfo = null)
    }

    /** "Dismiss" — close dialog only; will re-prompt on next launch. */
    fun dismissDialog() {
        _state.value = _state.value.copy(showDialog = false)
    }

    private fun isDismissed(version: String): Boolean =
        prefs.getString(PREF_DISMISSED_VERSION, null) == version

    private fun currentVersion(): String =
        com.ticketreminder.BuildConfig.VERSION_NAME

    // Compare the original signers on every supported API. Android verifies the APK again on install.
    @Suppress("DEPRECATION")
    private suspend fun isUpgrade(file: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val manager = context.packageManager
            val installed = manager.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            val apk = manager.getPackageArchiveInfo(file.path, PackageManager.GET_SIGNATURES)
            apk != null && apk.packageName == context.packageName &&
                PackageInfoCompat.getLongVersionCode(apk) > PackageInfoCompat.getLongVersionCode(installed) &&
                !installed.signatures.isNullOrEmpty() && installed.signatures?.toSet() == apk.signatures?.toSet()
        } catch (_: Exception) {
            false
        }
    }

    private fun triggerInstall(file: File) {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file,
        )
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        private const val PREF_INCLUDE_TESTS = "include_test_updates"
        private const val PREF_DISMISSED_VERSION = "dismissed_update_version"
    }
}
