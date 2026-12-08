package com.ticketreminder.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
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
 * - [checkManual]: manual check from Settings, reports result via callback.
 * - [startDownload]: downloads APK and triggers system installer.
 * - Dismissal is persisted per-version in SharedPreferences.
 */
class UpdateCoordinator(
    private val context: Context,
    private val checker: UpdateChecker,
    private val prefs: android.content.SharedPreferences,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow(UpdateState())
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val downloader = ApkDownloader(context)
    private var hasCheckedOnLaunch = false

    /** Non-blocking launch check. Guarded against activity recreation. */
    fun checkOnLaunch() {
        if (hasCheckedOnLaunch) return
        hasCheckedOnLaunch = true

        scope.launch {
            _state.value = _state.value.copy(isChecking = true)
            val updateInfo = withContext(Dispatchers.IO) {
                checker.checkForUpdate(currentVersion())
            }
            _state.value = _state.value.copy(isChecking = false)

            if (updateInfo != null && !isDismissed(updateInfo.version)) {
                _state.value = _state.value.copy(
                    updateInfo = updateInfo,
                    showDialog = true,
                )
            }
        }
    }

    /** Manual check from Settings. Reports result via [onResult] on main thread. */
    fun checkManual(onResult: (UpdateInfo?) -> Unit) {
        scope.launch {
            _state.value = _state.value.copy(isChecking = true, error = null)
            val updateInfo = withContext(Dispatchers.IO) {
                checker.checkForUpdate(currentVersion())
            }
            _state.value = _state.value.copy(isChecking = false, updateInfo = updateInfo)

            if (updateInfo != null && !isDismissed(updateInfo.version)) {
                _state.value = _state.value.copy(showDialog = true)
            }
            onResult(updateInfo)
        }
    }

    /** Downloads the APK and triggers the system installer. */
    fun startDownload() {
        val info = _state.value.updateInfo ?: return
        _state.value = _state.value.copy(
            isDownloading = true,
            downloadProgress = 0f,
            error = null,
        )

        scope.launch {
            val file = downloader.download(info.apkUrl) { progress ->
                _state.value = _state.value.copy(downloadProgress = progress)
            }

            if (file != null) {
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadProgress = null,
                    showDialog = false,
                )
                triggerInstall(file)
            } else {
                _state.value = _state.value.copy(
                    isDownloading = false,
                    downloadProgress = null,
                    error = "Download failed. Tap Update to retry.",
                )
            }
        }
    }

    /** "Later" — dismiss and remember this version so we don't re-prompt. */
    fun dismissForVersion() {
        val version = _state.value.updateInfo?.version ?: return
        prefs.edit().putString(PREF_DISMISSED_VERSION, version).apply()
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
        private const val PREF_DISMISSED_VERSION = "dismissed_update_version"
    }
}
