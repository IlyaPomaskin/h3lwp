package com.homm3.livewallpaper.android.data

import android.net.Uri
import android.util.Log
import com.homm3.livewallpaper.core.install.InstallProgress
import com.homm3.livewallpaper.core.install.InstallResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val LOG_TAG = "GameDataInstall"

enum class InstallTarget { BASE, HOTA }

data class InstallTaskState(
    val isRunning: Boolean = false,
    val message: String? = null,
    val isFailure: Boolean = false,
)

data class InstallState(
    val base: InstallTaskState = InstallTaskState(),
    val hota: InstallTaskState = InstallTaskState(),
) {
    val isBusy: Boolean get() = base.isRunning || hota.isRunning

    fun withTask(target: InstallTarget, task: InstallTaskState): InstallState = when (target) {
        InstallTarget.BASE -> copy(base = task)
        InstallTarget.HOTA -> copy(hota = task)
    }

    fun withStartedTask(target: InstallTarget): InstallState {
        if (isBusy) return this
        return withTask(target, InstallTaskState(isRunning = true))
    }

    fun withoutFinishedResults(): InstallState = InstallState(
        base = base.takeIf { it.isRunning } ?: InstallTaskState(),
        hota = hota.takeIf { it.isRunning } ?: InstallTaskState(),
    )
}

class GameDataInstallCoordinator(
    private val repository: GameDataRepository,
    private val scope: CoroutineScope,
) {
    private val mutableState = MutableStateFlow(InstallState())
    val state: StateFlow<InstallState> = mutableState.asStateFlow()

    fun installBase(uri: Uri) = launchInstall(InstallTarget.BASE) { progress ->
        repository.installBase(uri, progress)
    }

    fun installBaseFromGog(uris: List<Uri>) = launchInstall(InstallTarget.BASE) { progress ->
        repository.installBaseFromGog(uris, progress)
    }

    fun installHota(uri: Uri) = launchInstall(InstallTarget.HOTA) { progress ->
        repository.installHota(uri, progress)
    }

    fun clearFinishedResults() = mutableState.update { it.withoutFinishedResults() }

    private fun launchInstall(target: InstallTarget, install: suspend (InstallProgress) -> InstallResult) {
        val previousState = mutableState.getAndUpdate { it.withStartedTask(target) }
        if (previousState.isBusy) return

        scope.launch {
            val result = runInstall(target, install)
            val isFailure = result is InstallResult.Failure
            mutableState.update { it.withTask(target, InstallTaskState(message = result.message, isFailure = isFailure)) }
        }
    }

    private suspend fun runInstall(
        target: InstallTarget,
        install: suspend (InstallProgress) -> InstallResult,
    ): InstallResult = try {
        install { message ->
            mutableState.update { it.withTask(target, InstallTaskState(isRunning = true, message = message)) }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        Log.e(LOG_TAG, "install failed", e)
        InstallResult.Failure("Error: ${e.message ?: e.javaClass.simpleName}")
    }
}
