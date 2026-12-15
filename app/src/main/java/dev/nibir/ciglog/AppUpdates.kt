package dev.nibir.ciglog

import android.app.Application
import android.content.Context
import androidx.compose.runtime.*
import androidx.core.content.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import java.io.File

internal sealed interface UpdateStatus {
    data object Idle : UpdateStatus
    data object Checking : UpdateStatus
    data object Current : UpdateStatus
    data class Available(val release: UpdateRelease) : UpdateStatus
    data class Downloading(val release: UpdateRelease) : UpdateStatus
    data class Ready(val release: UpdateRelease, val file: File) : UpdateStatus
    data class Failed(val message: String) : UpdateStatus
}

internal fun checkDue(enabled: Boolean, previous: Long, now: Long) =
    enabled && (previous == 0L || now < previous || now - previous >= 86_400_000L)

// Checks follow foreground use. No background worker or network access by default.
internal class AppUpdates(app: Application) : AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("updates", Context.MODE_PRIVATE)
    var automatic by mutableStateOf(prefs.getBoolean("automatic", false))
        private set
    var visible by mutableStateOf(false)
    var status by mutableStateOf<UpdateStatus>(UpdateStatus.Idle)
        private set
    var percent by mutableIntStateOf(0)
        private set
    var installHint by mutableStateOf<String?>(null)

    fun toggleAutomatic(enabled: Boolean) {
        automatic = enabled
        prefs.edit { putBoolean("automatic", enabled) }
        if (enabled && status == UpdateStatus.Idle) check()
    }

    fun checkIfDue() {
        if (!visible && checkDue(automatic, prefs.getLong("last_check", 0), System.currentTimeMillis())) {
            check(quiet = true)
        }
    }

    fun check(quiet: Boolean = false) {
        if (status is UpdateStatus.Downloading || status == UpdateStatus.Checking) return
        prefs.edit { putLong("last_check", System.currentTimeMillis()) }
        status = UpdateStatus.Checking
        viewModelScope.launch {
            try {
                val release = withContext(Dispatchers.IO) { latestUpdate() }
                status = if (release == null) UpdateStatus.Current else UpdateStatus.Available(release)
                if (quiet && automatic && release != null) visible = true
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                status = if (quiet && !visible) UpdateStatus.Idle else
                    UpdateStatus.Failed("Couldn’t reach the latest GitHub release. Check your connection and try again.")
            }
        }
    }

    fun download(release: UpdateRelease) {
        if (status !is UpdateStatus.Available) return
        percent = 0
        installHint = null
        status = UpdateStatus.Downloading(release)
        viewModelScope.launch {
            try {
                val file = withContext(Dispatchers.IO) {
                    downloadUpdate(getApplication(), release) {
                        ensureActive()
                        percent = it
                    }
                }
                status = UpdateStatus.Ready(release, file)
            } catch (e: CancellationException) {
                throw e
            } catch (_: InvalidUpdate) {
                status = UpdateStatus.Failed("This update didn’t pass verification. Your installed app and journal are unchanged.")
            } catch (_: Exception) {
                status = UpdateStatus.Failed("Couldn’t download the update. Check your connection and available storage.")
            }
        }
    }

    fun missingFile() {
        status = UpdateStatus.Failed("The download is no longer available on this phone. Please check again.")
    }
}
