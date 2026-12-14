package com.example.viewmodel

import android.app.Application
import android.net.Uri
import android.os.Bundle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.DocumentInspector
import com.example.data.SmartPrinterPreferences
import com.example.model.PreparedDocument
import com.example.model.PrintColorMode
import com.example.model.PrintConfig
import com.example.model.PrintEstimate
import com.example.model.PrintSidesMode
import com.example.model.PaperSize
import com.example.model.RecentKiosk
import com.example.model.SmartPrinterLogic
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SmartPrinterUiState(
    val activePortalUrl: String = SmartPrinterLogic.BASE_URL,
    val portalLoadTrigger: Int = 0,
    val preparedDocument: PreparedDocument? = null,
    val isInspectingDocument: Boolean = false,
    val documentError: String? = null,
    val printConfig: PrintConfig = PrintConfig(),
    val printEstimate: PrintEstimate = SmartPrinterLogic.calculateEstimate(1, PrintConfig()),
    val readyForPortalUpload: Boolean = false,
    val scannedKioskUrl: String? = null,
    val scannedKioskRaw: String? = null
)

class SmartPrinterViewModel(application: Application) : AndroidViewModel(application) {

    private val preferences = SmartPrinterPreferences(application.applicationContext)

    private val _uiState = MutableStateFlow(SmartPrinterUiState())
    val uiState: StateFlow<SmartPrinterUiState> = _uiState.asStateFlow()

    val recentKiosks: StateFlow<List<RecentKiosk>> = preferences.recentKiosksFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    var savedWebViewState: Bundle? = null

    init {
        viewModelScope.launch {
            val savedConfig = preferences.defaultPrintConfigFlow.first()
            _uiState.update { state ->
                val pageCount = state.preparedDocument?.pageCount ?: 1
                state.copy(
                    printConfig = savedConfig,
                    printEstimate = SmartPrinterLogic.calculateEstimate(pageCount, savedConfig)
                )
            }
        }
    }

    fun openPortalUrl(url: String, kioskLabel: String? = null) {
        val resolved = SmartPrinterLogic.resolveKioskUrl(url) ?: SmartPrinterLogic.BASE_URL
        savedWebViewState = null
        _uiState.update {
            it.copy(
                activePortalUrl = resolved,
                portalLoadTrigger = it.portalLoadTrigger + 1
            )
        }
        if (kioskLabel != null) {
            viewModelScope.launch {
                preferences.saveRecentKiosk(RecentKiosk(label = kioskLabel, url = resolved))
            }
        }
    }

    fun resetPortalHome() {
        openPortalUrl(SmartPrinterLogic.BASE_URL)
    }

    fun inspectDocument(uri: Uri) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isInspectingDocument = true,
                    documentError = null
                )
            }
            runCatching {
                DocumentInspector.inspect(getApplication(), uri)
            }.onSuccess { doc ->
                _uiState.update { state ->
                    state.copy(
                        preparedDocument = doc,
                        isInspectingDocument = false,
                        readyForPortalUpload = true,
                        printEstimate = SmartPrinterLogic.calculateEstimate(
                            pageCount = doc.pageCount,
                            config = state.printConfig
                        )
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isInspectingDocument = false,
                        documentError = err.localizedMessage ?: "Unable to read the selected file."
                    )
                }
            }
        }
    }

    fun updateColorMode(mode: PrintColorMode) {
        updateConfig { it.copy(colorMode = mode) }
    }

    fun updateSidesMode(mode: PrintSidesMode) {
        updateConfig { it.copy(sidesMode = mode) }
    }

    fun updatePaperSize(size: PaperSize) {
        updateConfig { it.copy(paperSize = size) }
    }

    fun updateCopies(copies: Int) {
        val clamped = copies.coerceIn(1, 99)
        updateConfig { it.copy(copies = clamped) }
    }

    private fun updateConfig(transform: (PrintConfig) -> PrintConfig) {
        _uiState.update { state ->
            val updatedConfig = transform(state.printConfig)
            val pages = state.preparedDocument?.pageCount ?: 1
            viewModelScope.launch {
                preferences.saveDefaultPrintConfig(updatedConfig)
            }
            state.copy(
                printConfig = updatedConfig,
                printEstimate = SmartPrinterLogic.calculateEstimate(pages, updatedConfig)
            )
        }
    }

    fun markReadyForPortalUpload(ready: Boolean) {
        _uiState.update { it.copy(readyForPortalUpload = ready) }
    }

    fun clearPreparedDocument() {
        _uiState.update { state ->
            state.copy(
                preparedDocument = null,
                readyForPortalUpload = false,
                documentError = null,
                printEstimate = SmartPrinterLogic.calculateEstimate(1, state.printConfig)
            )
        }
    }

    fun onQrDetected(rawValue: String) {
        val resolved = SmartPrinterLogic.resolveKioskUrl(rawValue)
        _uiState.update {
            it.copy(
                scannedKioskRaw = rawValue,
                scannedKioskUrl = resolved
            )
        }
    }

    fun clearScannedQr() {
        _uiState.update {
            it.copy(
                scannedKioskRaw = null,
                scannedKioskUrl = null
            )
        }
    }
}
