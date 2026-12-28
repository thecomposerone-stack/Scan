package com.example.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.DocFilter
import com.example.core.DocumentProcessor
import com.example.core.ShareHelper
import com.example.data.RecordType
import com.example.data.ScanRecordEntity
import com.example.data.ScanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DraftPage(
    val id: Long = System.nanoTime(),
    val path: String,
    val filterLabel: String
)

data class DocumentUiState(
    val isTorchOn: Boolean = false,
    val isProcessing: Boolean = false,
    val isReviewingCapture: Boolean = false,
    val sourceBitmap: Bitmap? = null,
    val previewBitmap: Bitmap? = null,
    val selectedFilter: DocFilter = DocFilter.MAGIC_COLOR,
    val draftPages: List<DraftPage> = emptyList(),
    val documentTitle: String = "",
    val showSaveDialog: Boolean = false,
    val statusMessage: String? = null
)

class DocumentViewModel(
    application: Application,
    private val repository: ScanRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        DocumentUiState(documentTitle = defaultTitle())
    )
    val uiState: StateFlow<DocumentUiState> = _uiState.asStateFlow()

    fun toggleTorch() {
        _uiState.update { it.copy(isTorchOn = !it.isTorchOn) }
    }

    fun onPhotoCaptured(bitmap: Bitmap) {
        _uiState.update {
            it.copy(
                isProcessing = true,
                isReviewingCapture = true,
                sourceBitmap = bitmap,
                selectedFilter = DocFilter.MAGIC_COLOR
            )
        }
        applyFilterInternal(bitmap, DocFilter.MAGIC_COLOR)
    }

    fun importFromGallery(uri: Uri) {
        _uiState.update { it.copy(isProcessing = true, statusMessage = "جارٍ تحميل الصورة...") }
        viewModelScope.launch {
            val bmp = DocumentProcessor.loadBitmapFromUri(getApplication(), uri, maxDim = 1800)
            if (bmp != null) {
                onPhotoCaptured(bmp)
                _uiState.update { it.copy(statusMessage = null) }
            } else {
                _uiState.update {
                    it.copy(isProcessing = false, statusMessage = "تعذّر فتح الصورة المحددة")
                }
            }
        }
    }

    fun selectFilter(filter: DocFilter) {
        val src = _uiState.value.sourceBitmap ?: return
        _uiState.update { it.copy(selectedFilter = filter, isProcessing = true) }
        applyFilterInternal(src, filter)
    }

    private fun applyFilterInternal(src: Bitmap, filter: DocFilter) {
        viewModelScope.launch {
            val filtered = withContext(Dispatchers.Default) {
                DocumentProcessor.applyFilter(src, filter)
            }
            _uiState.update {
                it.copy(
                    previewBitmap = filtered,
                    isProcessing = false
                )
            }
        }
    }

    fun rotateCurrentPage() {
        val src = _uiState.value.sourceBitmap ?: return
        val filter = _uiState.value.selectedFilter
        _uiState.update { it.copy(isProcessing = true) }
        viewModelScope.launch {
            val rotated = withContext(Dispatchers.Default) {
                DocumentProcessor.rotateBitmap(src, 90f)
            }
            _uiState.update { it.copy(sourceBitmap = rotated) }
            applyFilterInternal(rotated, filter)
        }
    }

    fun discardCurrentCapture() {
        _uiState.update {
            it.copy(
                isReviewingCapture = false,
                sourceBitmap = null,
                previewBitmap = null,
                isProcessing = false
            )
        }
    }

    fun keepCurrentPage() {
        val bmp = _uiState.value.previewBitmap ?: _uiState.value.sourceBitmap ?: return
        val filterName = _uiState.value.selectedFilter.labelAr
        _uiState.update { it.copy(isProcessing = true) }
        viewModelScope.launch {
            val path = DocumentProcessor.saveBitmapToPrivateStorage(getApplication(), bmp, prefix = "page")
            _uiState.update {
                it.copy(
                    draftPages = it.draftPages + DraftPage(path = path, filterLabel = filterName),
                    isReviewingCapture = false,
                    sourceBitmap = null,
                    previewBitmap = null,
                    isProcessing = false,
                    statusMessage = "تمت إضافة الصفحة (${it.draftPages.size + 1})"
                )
            }
            ShareHelper.vibratePulse(getApplication(), 40L)
        }
    }

    fun removeDraftPage(pageId: Long) {
        val removed = _uiState.value.draftPages.firstOrNull { it.id == pageId }
        if (removed != null) {
            runCatching { File(removed.path).delete() }
        }
        _uiState.update { state ->
            state.copy(draftPages = state.draftPages.filterNot { it.id == pageId })
        }
    }

    fun openSaveDialog() {
        if (_uiState.value.draftPages.isEmpty()) return
        _uiState.update { it.copy(showSaveDialog = true) }
    }

    fun closeSaveDialog() {
        _uiState.update { it.copy(showSaveDialog = false) }
    }

    fun updateTitle(title: String) {
        _uiState.update { it.copy(documentTitle = title) }
    }

    fun saveDocument(exportAndSharePdf: Boolean) {
        val pages = _uiState.value.draftPages
        if (pages.isEmpty()) return
        val title = _uiState.value.documentTitle.trim().ifBlank { defaultTitle() }
        val filtersUsed = pages.map { it.filterLabel }.distinct().joinToString("، ")

        _uiState.update { it.copy(isProcessing = true, showSaveDialog = false) }
        viewModelScope.launch {
            val paths = pages.map { it.path }
            val pdfFile = DocumentProcessor.exportPagesToPdf(getApplication(), paths, title)
            repository.saveRecord(
                ScanRecordEntity(
                    type = RecordType.DOCUMENT,
                    formatLabel = "PDF",
                    categoryLabel = "${pages.size} صفحة",
                    title = title,
                    content = "مستند ممسوح ضوئيًا (${pages.size} صفحة)",
                    imagePaths = paths.joinToString(";"),
                    pdfPath = pdfFile?.absolutePath.orEmpty(),
                    pageCount = pages.size,
                    filterUsed = filtersUsed
                )
            )
            _uiState.update {
                it.copy(
                    draftPages = emptyList(),
                    documentTitle = defaultTitle(),
                    isProcessing = false,
                    statusMessage = if (exportAndSharePdf && pdfFile != null) {
                        "تم حفظ المستند وتجهيز ملف PDF"
                    } else {
                        "تم حفظ المستند في السجل"
                    }
                )
            }
            if (exportAndSharePdf && pdfFile != null) {
                ShareHelper.shareFile(getApplication(), pdfFile, "application/pdf", "مشاركة ملف PDF")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun defaultTitle(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
        return "مستند ${fmt.format(Date())}"
    }

    class Factory(
        private val application: Application,
        private val repository: ScanRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DocumentViewModel(application, repository) as T
        }
    }
}
