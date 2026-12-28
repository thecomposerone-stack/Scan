package com.example.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.BarcodeParser
import com.example.core.ParsedBarcode
import com.example.core.QrGenerator
import com.example.core.ShareHelper
import com.example.data.ScanRecordEntity
import com.example.data.ScanRepository
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.common.InputImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ScannerUiState(
    val isTorchOn: Boolean = false,
    val isZoomed: Boolean = false,
    val isPaused: Boolean = false,
    val activeResult: ParsedBarcode? = null,
    val activeSavedId: Long? = null,
    val statusMessage: String? = null,
    val showGeneratorSheet: Boolean = false,
    val generatorInput: String = "",
    val generatedQrBitmap: Bitmap? = null,
    val totalScansCount: Int = 0
)

class ScannerViewModel(
    application: Application,
    private val repository: ScanRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    private val barcodeScanner = BarcodeScanning.getClient()
    private var lastRawValue: String? = null
    private var lastScanTimeMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.allRecords.collect { records ->
                _uiState.update { it.copy(totalScansCount = records.size) }
            }
        }
    }

    fun toggleTorch() {
        _uiState.update { it.copy(isTorchOn = !it.isTorchOn) }
    }

    fun toggleZoom() {
        _uiState.update { it.copy(isZoomed = !it.isZoomed) }
    }

    fun onBarcodeDetected(parsed: ParsedBarcode) {
        val now = System.currentTimeMillis()
        if (_uiState.value.activeResult != null) return
        if (parsed.rawValue == lastRawValue && (now - lastScanTimeMs) < 1800L) return

        lastRawValue = parsed.rawValue
        lastScanTimeMs = now

        ShareHelper.vibratePulse(getApplication(), 60L)
        ShareHelper.playAlertTone()

        _uiState.update {
            it.copy(
                activeResult = parsed,
                isPaused = true,
                statusMessage = null
            )
        }

        viewModelScope.launch {
            val id = repository.saveRecord(
                ScanRecordEntity(
                    type = parsed.recordType,
                    formatLabel = parsed.formatLabel,
                    categoryLabel = parsed.kind.labelAr,
                    title = parsed.title,
                    content = parsed.rawValue
                )
            )
            _uiState.update { it.copy(activeSavedId = id) }
        }
    }

    fun scanFromImageUri(uri: Uri) {
        _uiState.update { it.copy(statusMessage = "جارٍ تحليل الصورة...") }
        runCatching {
            val image = InputImage.fromFilePath(getApplication(), uri)
            barcodeScanner.process(image)
                .addOnSuccessListener { barcodes ->
                    val first = barcodes.firstOrNull { !it.rawValue.isNullOrBlank() }
                    if (first != null) {
                        val parsed = BarcodeParser.parse(first)
                        lastRawValue = null // always display chosen gallery image
                        onBarcodeDetected(parsed)
                    } else {
                        _uiState.update { it.copy(statusMessage = "لم يُعثر على رمز QR أو باركود واضح في الصورة") }
                    }
                }
                .addOnFailureListener {
                    _uiState.update { it.copy(statusMessage = "تعذّر تحليل الصورة المحددة") }
                }
        }.onFailure {
            _uiState.update { it.copy(statusMessage = "تعذّرت قراءة ملف الصورة") }
        }
    }

    fun dismissResult() {
        _uiState.update {
            it.copy(
                activeResult = null,
                activeSavedId = null,
                isPaused = false
            )
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    fun openGenerator() {
        _uiState.update { it.copy(showGeneratorSheet = true, isPaused = true) }
    }

    fun closeGenerator() {
        _uiState.update { it.copy(showGeneratorSheet = false, isPaused = it.activeResult != null) }
    }

    fun updateGeneratorInput(value: String) {
        _uiState.update { it.copy(generatorInput = value) }
        viewModelScope.launch {
            val bmp = withContext(Dispatchers.Default) {
                QrGenerator.generateQrBitmap(value.trim(), 560)
            }
            _uiState.update { it.copy(generatedQrBitmap = bmp) }
        }
    }

    fun saveGeneratedQr() {
        val text = _uiState.value.generatorInput.trim()
        if (text.isBlank()) return
        val parsed = BarcodeParser.parseRaw(text, formatLabel = "QR")
        viewModelScope.launch {
            repository.saveRecord(
                ScanRecordEntity(
                    type = parsed.recordType,
                    formatLabel = "QR مُنشأ",
                    categoryLabel = parsed.kind.labelAr,
                    title = parsed.title,
                    content = parsed.rawValue
                )
            )
            _uiState.update {
                it.copy(
                    statusMessage = "تم حفظ رمز QR في السجل",
                    showGeneratorSheet = false,
                    isPaused = false
                )
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        barcodeScanner.close()
    }

    class Factory(
        private val application: Application,
        private val repository: ScanRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return ScannerViewModel(application, repository) as T
        }
    }
}
