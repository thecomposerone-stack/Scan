package com.example.ui.screens

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.core.ColorChannel
import com.example.core.DiscoveredHost
import com.example.core.DocumentProcessor
import com.example.core.EmfReading
import com.example.core.HotspotPoint
import com.example.core.LanCameraScanner
import com.example.core.MagnetometerMonitor
import com.example.core.NetworkInfoSummary
import com.example.core.OpticalFilter
import com.example.core.OpticalFilterProcessor
import com.example.core.OpticalFrameResult
import com.example.core.ShareHelper
import com.example.data.ChecklistItemEntity
import com.example.data.RecordType
import com.example.data.ScanRecordEntity
import com.example.data.ScanRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class DetectorTab(val labelAr: String) {
    OPTICAL("فلاتر بصرية"),
    EMF("المجال EMF"),
    NETWORK("الشبكة"),
    CHECKLIST("قائمة الفحص")
}

data class DetectorUiState(
    val activeTab: DetectorTab = DetectorTab.OPTICAL,
    // Optical filter detector
    val selectedFilter: OpticalFilter = OpticalFilter.PSEUDO_THERMAL,
    val selectedChannel: ColorChannel = ColorChannel.RED,
    val sensitivity: Float = 0.65f,
    val isTorchOn: Boolean = false,
    val useFrontCamera: Boolean = false,
    val showHotspots: Boolean = true,
    val liveHotspots: List<HotspotPoint> = emptyList(),
    val peakLuminance: Int = 0,
    val irRatioPercent: Int = 0,
    val diffRatioPercent: Int = 0,
    val hasReferenceFrame: Boolean = false,
    val isSavingSnapshot: Boolean = false,
    val statusMessage: String? = null,
    val staticSourceBitmap: Bitmap? = null,
    val staticFilteredBitmap: Bitmap? = null,
    // EMF magnetometer
    val emfReading: EmfReading = EmfReading(),
    val emfHistory: List<Float> = emptyList(),
    val emfPeakUt: Float = 0f,
    val emfBaselineUt: Float = 0f,
    val emfAlertsEnabled: Boolean = true,
    // LAN scanner
    val networkInfo: NetworkInfoSummary = NetworkInfoSummary(false, null, null),
    val isScanningNetwork: Boolean = false,
    val networkProgress: Float = 0f,
    val discoveredHosts: List<DiscoveredHost> = emptyList(),
    val hasScannedNetworkOnce: Boolean = false,
    val networkError: String? = null
) {
    val adjustedEmfUt: Float
        get() = abs(emfReading.magnitudeUt - emfBaselineUt)
}

class DetectorViewModel(
    application: Application,
    private val repository: ScanRepository
) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(
        DetectorUiState(networkInfo = LanCameraScanner.readNetworkSummary(application))
    )
    val uiState: StateFlow<DetectorUiState> = _uiState.asStateFlow()

    val checklistItems: StateFlow<List<ChecklistItemEntity>> = repository.checklistItems
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    private val magnetometer = MagnetometerMonitor(application)
    private var emfJob: Job? = null
    private var networkJob: Job? = null
    private var lastAlertTimeMs: Long = 0L

    init {
        viewModelScope.launch {
            repository.ensureChecklistSeeded()
        }
        startEmfMonitoring()
    }

    fun selectTab(tab: DetectorTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == DetectorTab.NETWORK) {
            refreshNetworkInfo()
        }
    }

    // Unified filter pipeline selection
    fun onFilterSelected(filter: OpticalFilter) {
        _uiState.update {
            it.copy(
                selectedFilter = filter,
                statusMessage = null
            )
        }
        _uiState.value.staticSourceBitmap?.let {
            reprocessStaticBitmap(it, filter, _uiState.value.sensitivity, _uiState.value.selectedChannel)
        }
    }

    fun selectOpticalFilter(filter: OpticalFilter) = onFilterSelected(filter)

    fun selectChannel(channel: ColorChannel) {
        _uiState.update { it.copy(selectedChannel = channel) }
        _uiState.value.staticSourceBitmap?.let {
            reprocessStaticBitmap(it, _uiState.value.selectedFilter, _uiState.value.sensitivity, channel)
        }
    }

    fun updateSensitivity(value: Float) {
        val clamped = value.coerceIn(0.2f, 0.95f)
        _uiState.update { it.copy(sensitivity = clamped) }
        _uiState.value.staticSourceBitmap?.let {
            reprocessStaticBitmap(it, _uiState.value.selectedFilter, clamped, _uiState.value.selectedChannel)
        }
    }

    fun toggleTorch() {
        _uiState.update { it.copy(isTorchOn = !it.isTorchOn) }
    }

    fun toggleCameraFacing() {
        _uiState.update {
            it.copy(
                useFrontCamera = !it.useFrontCamera,
                isTorchOn = if (!it.useFrontCamera) false else it.isTorchOn
            )
        }
    }

    fun toggleHotspotsOverlay() {
        _uiState.update { it.copy(showHotspots = !it.showHotspots) }
    }

    fun captureReference(bitmap: Bitmap) {
        OpticalFilterProcessor.captureReferenceFrame(bitmap)
        ShareHelper.vibratePulse(getApplication(), 40L)
        _uiState.update {
            it.copy(
                hasReferenceFrame = true,
                statusMessage = "تم تثبيت الإطار المرجعي بنجاح"
            )
        }
        _uiState.value.staticSourceBitmap?.let {
            reprocessStaticBitmap(it, _uiState.value.selectedFilter, _uiState.value.sensitivity, _uiState.value.selectedChannel)
        }
    }

    fun clearReference() {
        OpticalFilterProcessor.clearReferenceFrame()
        _uiState.update {
            it.copy(
                hasReferenceFrame = false,
                diffRatioPercent = 0,
                statusMessage = "تم مسح الإطار المرجعي"
            )
        }
        _uiState.value.staticSourceBitmap?.let {
            reprocessStaticBitmap(it, _uiState.value.selectedFilter, _uiState.value.sensitivity, _uiState.value.selectedChannel)
        }
    }

    fun onOpticalFrameStats(result: OpticalFrameResult) {
        _uiState.update {
            it.copy(
                liveHotspots = result.hotspots,
                peakLuminance = result.peakLuminance,
                irRatioPercent = result.irRatioPercent,
                diffRatioPercent = result.diffRatioPercent,
                hasReferenceFrame = OpticalFilterProcessor.hasReferenceFrame()
            )
        }
    }

    fun inspectPhotoFromGallery(uri: Uri) {
        viewModelScope.launch {
            val bmp = DocumentProcessor.loadBitmapFromUri(getApplication(), uri, maxDim = 960)
            if (bmp != null) {
                _uiState.update { it.copy(staticSourceBitmap = bmp) }
                reprocessStaticBitmap(bmp, _uiState.value.selectedFilter, _uiState.value.sensitivity, _uiState.value.selectedChannel)
            }
        }
    }

    fun clearStaticPhoto() {
        _uiState.update {
            it.copy(staticSourceBitmap = null, staticFilteredBitmap = null, liveHotspots = emptyList())
        }
    }

    fun saveFilteredSnapshot(bitmap: Bitmap?, meta: String, shareAfterSave: Boolean = false) {
        if (bitmap == null || bitmap.isRecycled) {
            _uiState.update { it.copy(statusMessage = "لا توجد لقطة جاهزة للحفظ بعد") }
            return
        }
        val state = _uiState.value
        val filterName = state.selectedFilter.labelAr
        val timestampFmt = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(Date())

        _uiState.update { it.copy(isSavingSnapshot = true) }
        viewModelScope.launch {
            val copy = runCatching { bitmap.copy(Bitmap.Config.ARGB_8888, false) }.getOrNull()
            if (copy == null) {
                _uiState.update { it.copy(isSavingSnapshot = false, statusMessage = "تعذّر حفظ اللقطة") }
                return@launch
            }
            val savedPath = DocumentProcessor.saveBitmapToPrivateStorage(
                context = getApplication(),
                bitmap = copy,
                prefix = "inspect"
            )
            copy.recycle()

            val detailLine = buildString {
                append("الفلتر: ").append(filterName)
                if (state.selectedFilter == OpticalFilter.CHANNEL_HIGH_PASS) {
                    append(" (${state.selectedChannel.shortLabel})")
                }
                append(" • الحساسية: ").append((state.sensitivity * 100).toInt()).append("%")
                if (meta.isNotBlank()) append("\n").append(meta)
            }

            repository.insertScan(
                ScanRecordEntity(
                    type = RecordType.SNAPSHOT,
                    formatLabel = filterName,
                    categoryLabel = "لقطة فحص",
                    title = "فحص $filterName • $timestampFmt",
                    content = detailLine,
                    imagePaths = savedPath,
                    pageCount = 1,
                    filterUsed = filterName
                )
            )
            ShareHelper.vibratePulse(getApplication(), 45L)
            _uiState.update {
                it.copy(
                    isSavingSnapshot = false,
                    statusMessage = "تم حفظ لقطة الفحص في السجل"
                )
            }
            if (shareAfterSave) {
                ShareHelper.shareImage(getApplication(), savedPath, "مشاركة لقطة الفحص ($filterName)")
            }
        }
    }

    fun clearStatusMessage() {
        _uiState.update { it.copy(statusMessage = null) }
    }

    private fun reprocessStaticBitmap(
        src: Bitmap,
        filter: OpticalFilter,
        sensitivity: Float,
        channel: ColorChannel
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.Default) {
                OpticalFilterProcessor.processBitmap(
                    source = src,
                    filter = filter,
                    sensitivity = sensitivity,
                    channel = channel,
                    recycleInput = false
                )
            }
            _uiState.update {
                it.copy(
                    staticFilteredBitmap = res.bitmap,
                    liveHotspots = res.hotspots,
                    peakLuminance = res.peakLuminance,
                    irRatioPercent = res.irRatioPercent,
                    diffRatioPercent = res.diffRatioPercent,
                    hasReferenceFrame = OpticalFilterProcessor.hasReferenceFrame()
                )
            }
        }
    }

    // EMF Magnetometer
    private fun startEmfMonitoring() {
        emfJob?.cancel()
        emfJob = viewModelScope.launch {
            magnetometer.observeReadings().collect { reading ->
                _uiState.update { state ->
                    val adjusted = abs(reading.magnitudeUt - state.emfBaselineUt)
                    val newHistory = (state.emfHistory + reading.magnitudeUt).takeLast(60)
                    val newPeak = maxOf(state.emfPeakUt, reading.magnitudeUt)

                    if (state.activeTab == DetectorTab.EMF &&
                        state.emfAlertsEnabled &&
                        reading.isSensorAvailable &&
                        adjusted >= 90f
                    ) {
                        val now = System.currentTimeMillis()
                        if (now - lastAlertTimeMs > 650L) {
                            lastAlertTimeMs = now
                            ShareHelper.vibratePulse(getApplication(), 45L)
                            ShareHelper.playAlertTone()
                        }
                    }

                    state.copy(
                        emfReading = reading,
                        emfHistory = newHistory,
                        emfPeakUt = newPeak
                    )
                }
            }
        }
    }

    fun calibrateEmfBaseline() {
        _uiState.update {
            it.copy(
                emfBaselineUt = it.emfReading.magnitudeUt,
                emfPeakUt = it.emfReading.magnitudeUt
            )
        }
        ShareHelper.vibratePulse(getApplication(), 35L)
    }

    fun resetEmfCalibration() {
        _uiState.update { it.copy(emfBaselineUt = 0f, emfPeakUt = it.emfReading.magnitudeUt) }
    }

    fun toggleEmfAlerts() {
        _uiState.update { it.copy(emfAlertsEnabled = !it.emfAlertsEnabled) }
    }

    // LAN Camera Port Scanner
    fun refreshNetworkInfo() {
        val info = LanCameraScanner.readNetworkSummary(getApplication())
        _uiState.update { it.copy(networkInfo = info, networkError = null) }
    }

    fun startNetworkScan() {
        val info = LanCameraScanner.readNetworkSummary(getApplication())
        _uiState.update { it.copy(networkInfo = info) }
        val prefix = info.subnetPrefix
        if (prefix == null) {
            _uiState.update {
                it.copy(
                    networkError = "اتصل بشبكة Wi-Fi محلية أولًا للتمكن من فحص الأجهزة المتصلة.",
                    isScanningNetwork = false
                )
            }
            return
        }

        networkJob?.cancel()
        _uiState.update {
            it.copy(
                isScanningNetwork = true,
                networkProgress = 0f,
                discoveredHosts = emptyList(),
                networkError = null,
                hasScannedNetworkOnce = true
            )
        }

        networkJob = viewModelScope.launch {
            val hosts = LanCameraScanner.scanSubnet(prefix, info.localIp) { progress ->
                _uiState.update { it.copy(networkProgress = progress) }
            }
            _uiState.update {
                it.copy(
                    isScanningNetwork = false,
                    networkProgress = 1f,
                    discoveredHosts = hosts
                )
            }
        }
    }

    fun stopNetworkScan() {
        networkJob?.cancel()
        _uiState.update { it.copy(isScanningNetwork = false) }
    }

    // Checklist
    fun toggleChecklistItem(item: ChecklistItemEntity) {
        viewModelScope.launch {
            repository.toggleChecklistItem(item.id, !item.isChecked)
        }
    }

    fun resetChecklist() {
        viewModelScope.launch {
            repository.resetChecklist()
        }
    }

    override fun onCleared() {
        super.onCleared()
        emfJob?.cancel()
        networkJob?.cancel()
        OpticalFilterProcessor.clearPreviousFrame()
    }

    class Factory(
        private val application: Application,
        private val repository: ScanRepository
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return DetectorViewModel(application, repository) as T
        }
    }
}
