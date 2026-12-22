package com.ignis.app.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.ignis.app.domain.scan.ScanError
import com.ignis.app.domain.scan.ScanException
import com.ignis.app.domain.usecase.AcceptScanConsentUseCase
import com.ignis.app.domain.usecase.GetScanConsentUseCase
import com.ignis.app.domain.usecase.RevokeScanConsentUseCase
import com.ignis.app.feature.athlete.nutrition.scan.ScanMessages
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScanSettingsUiState(
    /** null = not known yet (loading or offline). */
    val enabled: Boolean? = null,
    val isBusy: Boolean = false,
    /** Turning it on shows the same consent text as the scanner. */
    val showConsent: Boolean = false,
    val error: String? = null,
)

/** Settings -> "AI food scanning": off = revoke_scan_consent(); on = the consent text, then accept_scan_consent(1). */
@HiltViewModel
class ScanSettingsViewModel @Inject constructor(
    private val getConsent: GetScanConsentUseCase,
    private val acceptConsent: AcceptScanConsentUseCase,
    private val revokeConsent: RevokeScanConsentUseCase,
) : ViewModel() {
    private val _uiState = MutableStateFlow(ScanSettingsUiState())
    val uiState: StateFlow<ScanSettingsUiState> = _uiState.asStateFlow()

    fun load() {
        viewModelScope.launch {
            getConsent().fold(
                onSuccess = { on -> _uiState.update { it.copy(enabled = on, error = null) } },
                onFailure = { e -> _uiState.update { it.copy(error = message(e)) } },
            )
        }
    }

    fun onToggle(on: Boolean) {
        if (_uiState.value.isBusy) return
        if (on) {
            _uiState.update { it.copy(showConsent = true, error = null) }
            return
        }
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            revokeConsent().fold(
                onSuccess = { _uiState.update { it.copy(isBusy = false, enabled = false) } },
                onFailure = { e -> _uiState.update { it.copy(isBusy = false, error = message(e)) } },
            )
        }
    }

    fun onAcceptConsent() {
        _uiState.update { it.copy(isBusy = true, error = null) }
        viewModelScope.launch {
            acceptConsent().fold(
                onSuccess = { _uiState.update { it.copy(isBusy = false, enabled = true, showConsent = false) } },
                onFailure = { e -> _uiState.update { it.copy(isBusy = false, showConsent = false, error = message(e)) } },
            )
        }
    }

    fun onDismissConsent() = _uiState.update { it.copy(showConsent = false) }

    private fun message(e: Throwable): String = ScanMessages.of((e as? ScanException)?.error ?: ScanError.UNKNOWN)
}
