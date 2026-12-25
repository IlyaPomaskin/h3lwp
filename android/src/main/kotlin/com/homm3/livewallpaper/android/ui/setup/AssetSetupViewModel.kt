package com.homm3.livewallpaper.android.ui.setup

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.homm3.livewallpaper.android.data.GameDataInstallCoordinator
import com.homm3.livewallpaper.android.data.GameDataRepository
import com.homm3.livewallpaper.android.data.GameDataStatus
import com.homm3.livewallpaper.android.data.InstallState
import com.homm3.livewallpaper.android.data.InstallTaskState
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

private const val STOP_TIMEOUT_MILLIS = 5_000L

data class AssetSetupUiState(
    val status: GameDataStatus,
    val base: InstallTaskState = InstallTaskState(),
    val hota: InstallTaskState = InstallTaskState(),
) {
    val isBusy: Boolean get() = base.isRunning || hota.isRunning
    val canInstallHota: Boolean get() = status.isBaseInstalled && !isBusy
    val canContinue: Boolean get() = status.isBaseInstalled && !isBusy
}

class AssetSetupViewModel(
    repository: GameDataRepository,
    private val installCoordinator: GameDataInstallCoordinator,
) : ViewModel() {

    val uiState: StateFlow<AssetSetupUiState> = combine(repository.status, installCoordinator.state, ::toUiState)
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            toUiState(repository.status.value, installCoordinator.state.value),
        )

    fun installBase(uri: Uri) = installCoordinator.installBase(uri)

    fun installBaseFromGog(uris: List<Uri>) = installCoordinator.installBaseFromGog(uris)

    fun installHota(uri: Uri) = installCoordinator.installHota(uri)

    override fun onCleared() {
        installCoordinator.clearFinishedResults()
    }

    private fun toUiState(status: GameDataStatus, installState: InstallState) = AssetSetupUiState(
        status = status,
        base = installState.base,
        hota = installState.hota,
    )
}
