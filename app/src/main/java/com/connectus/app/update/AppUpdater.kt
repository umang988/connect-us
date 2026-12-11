package com.connectus.app.update

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File

/** Where looking for, and fetching, a new version of the app has got to. */
sealed interface UpdateState {
    data object Checking : UpdateState

    /** This is the newest version, or nothing is published yet. */
    data object UpToDate : UpdateState

    data class Available(val release: Release) : UpdateState

    /** [progress] runs from 0 to 1, or is null until the size is known. */
    data class Downloading(val release: Release, val progress: Float?) : UpdateState

    /** Fetched and handed to Android's installer. */
    data class Downloaded(val release: Release, val apk: File) : UpdateState

    /** [release] is set when the check worked but the download did not, so trying again downloads. */
    data class Failed(val message: String, val release: Release? = null) : UpdateState
}

/**
 * Settings › About › updates: looks for a newer version each time Settings opens, and fetches it when the user
 * taps the update row. One per process ([com.connectus.app.Graph.updates]), so a download carries on after the user leaves
 * Settings, and AppRoot hands the APK to Android's installer as soon as it is in.
 */
class AppUpdater(
    private val releases: Releases,
    private val currentVersion: String,
    private val scope: CoroutineScope,
) {
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Checking)
    val state: StateFlow<UpdateState> = _state

    private val _install = MutableStateFlow<File?>(null)
    /** A downloaded APK for the screen to hand to the installer, which then calls [installerOpened]. */
    val install: StateFlow<File?> = _install

    private var job: Job? = null

    /** Settings opened: look again, unless a download is under way or waiting to be installed. */
    fun refresh() {
        if (_state.value is UpdateState.Downloaded) return
        check()
    }

    /** Tapping the update row: check again, download, or reopen the installer. */
    fun onTap() {
        when (val now = _state.value) {
            UpdateState.UpToDate -> check()
            is UpdateState.Available -> download(now.release)
            is UpdateState.Downloaded -> _install.value = now.apk
            is UpdateState.Failed -> if (now.release != null) download(now.release) else check()
            UpdateState.Checking, is UpdateState.Downloading -> Unit
        }
    }

    fun installerOpened() {
        _install.value = null
    }

    private fun check() {
        if (job?.isActive == true) return
        _state.value = UpdateState.Checking
        job = scope.launch {
            _state.value = try {
                val latest = releases.latest()
                if (latest != null && isNewer(latest.version, currentVersion)) {
                    UpdateState.Available(latest)
                } else {
                    // The APK an earlier update was installed from.
                    releases.clear()
                    UpdateState.UpToDate
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed("Couldn't reach GitHub to look for a new version. Check the internet, then tap to try again.")
            }
        }
    }

    private fun download(release: Release) {
        if (job?.isActive == true) return
        _state.value = UpdateState.Downloading(release, null)
        job = scope.launch {
            _state.value = try {
                val apk = releases.download(release) { progress -> _state.value = UpdateState.Downloading(release, progress) }
                _install.value = apk
                UpdateState.Downloaded(release, apk)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                UpdateState.Failed("The download didn't finish. Check the internet, then tap to try again.", release)
            }
        }
    }
}
