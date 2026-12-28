package com.example.ui.screens

import android.app.Application
import android.graphics.Bitmap
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.DocumentProcessor
import com.example.core.QrGenerator
import com.example.core.ShareHelper
import com.example.data.RecordType
import com.example.data.ScanRecordEntity
import com.example.data.ScanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class VaultFilter(val labelAr: String) {
    ALL("الكل"),
    SNAPSHOT("لقطات الفحص"),
    QR("رموز QR"),
    BARCODE("باركود"),
    DOCUMENT("مستندات"),
    FAVORITES("المفضلة")
}

data class VaultUiState(
    val filter: VaultFilter = VaultFilter.ALL,
    val searchQuery: String = "",
    val selectedRecord: ScanRecordEntity? = null,
    val selectedQrBitmap: Bitmap? = null,
    val showClearConfirm: Boolean = false
)

class VaultViewModel(
    application: Application,
    private val repository: ScanRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(VaultUiState())
    val uiState: StateFlow<VaultUiState> = _uiState.asStateFlow()

    val filteredRecords: StateFlow<List<ScanRecordEntity>> = combine(
        repository.allRecords,
        _uiState
    ) { records, state ->
        val query = state.searchQuery.trim().lowercase()
        records.filter { rec ->
            val matchesFilter = when (state.filter) {
                VaultFilter.ALL -> true
                VaultFilter.SNAPSHOT -> rec.type == RecordType.SNAPSHOT
                VaultFilter.QR -> rec.type == RecordType.QR
                VaultFilter.BARCODE -> rec.type == RecordType.BARCODE
                VaultFilter.DOCUMENT -> rec.type == RecordType.DOCUMENT
                VaultFilter.FAVORITES -> rec.isFavorite
            }
            val matchesQuery = query.isEmpty() ||
                rec.title.lowercase().contains(query) ||
                rec.content.lowercase().contains(query) ||
                rec.categoryLabel.lowercase().contains(query)
            matchesFilter && matchesQuery
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun selectFilter(filter: VaultFilter) {
        _uiState.update { it.copy(filter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun openRecord(record: ScanRecordEntity) {
        _uiState.update { it.copy(selectedRecord = record, selectedQrBitmap = null) }
        if (record.type == RecordType.QR && record.content.isNotBlank()) {
            viewModelScope.launch {
                val bmp = withContext(Dispatchers.Default) {
                    QrGenerator.generateQrBitmap(record.content, 480)
                }
                _uiState.update { it.copy(selectedQrBitmap = bmp) }
            }
        }
    }

    fun closeRecord() {
        _uiState.update { it.copy(selectedRecord = null, selectedQrBitmap = null) }
    }

    fun toggleFavorite(record: ScanRecordEntity) {
        viewModelScope.launch {
            repository.toggleFavorite(record.id, record.isFavorite)
            if (_uiState.value.selectedRecord?.id == record.id) {
                _uiState.update {
                    it.copy(selectedRecord = record.copy(isFavorite = !record.isFavorite))
                }
            }
        }
    }

    fun deleteRecord(record: ScanRecordEntity) {
        viewModelScope.launch {
            record.pageList.forEach { path -> runCatching { File(path).delete() } }
            if (record.pdfPath.isNotBlank()) runCatching { File(record.pdfPath).delete() }
            repository.deleteRecord(record.id)
            if (_uiState.value.selectedRecord?.id == record.id) {
                closeRecord()
            }
        }
    }

    fun shareDocumentPdf(record: ScanRecordEntity) {
        viewModelScope.launch {
            val existing = record.pdfPath.takeIf { it.isNotBlank() }?.let { File(it) }
            val pdfFile = if (existing != null && existing.exists()) {
                existing
            } else {
                DocumentProcessor.exportPagesToPdf(getApplication(), record.pageList, record.title)
            }
            if (pdfFile != null) {
                ShareHelper.shareFile(getApplication(), pdfFile, "application/pdf", "مشاركة المستند")
            }
        }
    }

    fun shareSnapshotImage(record: ScanRecordEntity) {
        val firstPath = record.pageList.firstOrNull().orEmpty()
        ShareHelper.shareImage(getApplication(), firstPath, "مشاركة لقطة الفحص")
    }

    fun askClearAll() {
        _uiState.update { it.copy(showClearConfirm = true) }
    }

    fun dismissClearAll() {
        _uiState.update { it.copy(showClearConfirm = false) }
    }

    fun confirmClearAll() {
        viewModelScope.launch {
            repository.allRecords.first().forEach { rec ->
                rec.pageList.forEach { p -> runCatching { File(p).delete() } }
                if (rec.pdfPath.isNotBlank()) runCatching { File(rec.pdfPath).delete() }
            }
            repository.clearAllRecords()
            _uiState.update { it.copy(showClearConfirm = false, selectedRecord = null) }
        }
    }

    class Factory(
        private val application: Application,
        private val repository: ScanRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return VaultViewModel(application, repository) as T
        }
    }
}
