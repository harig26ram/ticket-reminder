package com.ticketreminder.update

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.core.content.edit
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    private val downloader: ApkDownloader = ApkDownloader(context),
    private val installerUri: (File) -> Uri = { file ->
        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    },
) {
    private val _state = MutableStateFlow(UpdateState(
        includeTests = prefs.getBoolean(PREF_INCLUDE_TESTS, com.ticketreminder.BuildConfig.TEST_UPDATES),
    ))
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private var hasCheckedOnLaunch = false
    private var preparedUpdate: Pair<UpdateInfo, File>? = null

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
            val result = checker.checkForUpdate(currentVersion(), state.includeTests, refresh = manual)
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
        val state = _state.value
        if (state.isChecking || state.isDownloading) return
        val info = state.updateInfo ?: return
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.update { it.copy(error = INSTALL_PERMISSION_MESSAGE) }
            openInstallPermissionSettings()
            return
        }
        _state.value = state.copy(
            isDownloading = true,
            downloadProgress = 0f,
            error = null,
        )

        scope.launch {
            try {
                val file = prepareUpdate(info)
                if (file == null) {
                    _state.update { it.copy(error = "Couldn’t download or verify this update. Tap Update to retry.") }
                    return@launch
                }
                try {
                    triggerInstall(file)
                    _state.update { it.copy(showDialog = false) }
                } catch (_: RuntimeException) {
                    val error = if (context.packageManager.canRequestPackageInstalls()) {
                        "Couldn’t open the installer. Tap Update to try again."
                    } else {
                        INSTALL_PERMISSION_MESSAGE
                    }
                    _state.update { it.copy(error = error) }
                }
            } finally {
                _state.update { it.copy(isDownloading = false, downloadProgress = null) }
            }
        }
    }

    private suspend fun prepareUpdate(info: UpdateInfo): File? {
        val prepared = preparedUpdate
        if (prepared?.first == info && isUpgrade(prepared.second)) {
            _state.update { it.copy(downloadProgress = 1f) }
            return prepared.second
        }
        preparedUpdate = null
        val file = downloader.download(info.apkUrl, info.digest) { progress ->
            _state.update { it.copy(downloadProgress = progress) }
        } ?: return null
        if (!isUpgrade(file)) {
            withContext(Dispatchers.IO) { file.delete() }
            return null
        }
        preparedUpdate = info to file
        return file
    }

    private fun openInstallPermissionSettings() {
        val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", context.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            // The dialog also gives the manual settings path.
        } catch (_: SecurityException) {
            // Managed devices can restrict access to this screen.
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
        if (!file.isFile) return@withContext false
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
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(installerUri(file), "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    companion object {
        private const val PREF_INCLUDE_TESTS = "include_test_updates"
        private const val PREF_DISMISSED_VERSION = "dismissed_update_version"
        private const val INSTALL_PERMISSION_MESSAGE =
            "Allow installs from Ticket Reminder in Android settings, then return and tap Update."
    }
}
