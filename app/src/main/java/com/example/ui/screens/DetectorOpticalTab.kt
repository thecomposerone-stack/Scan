package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.core.ColorChannel
import com.example.core.HotspotPoint
import com.example.core.OpticalFilter
import com.example.core.OpticalFilterProcessor
import com.example.core.OpticalFrameResult
import com.example.core.ShareHelper
import com.example.ui.components.CameraPermissionCard
import com.example.ui.components.SignalBadge
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonInfrared
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MonoFontFamily
import java.util.concurrent.Executors

@Composable
fun DetectorOpticalTab(
    uiState: DetectorUiState,
    onSelectFilter: (OpticalFilter) -> Unit,
    onSelectChannel: (ColorChannel) -> Unit,
    onSensitivityChange: (Float) -> Unit,
    onToggleTorch: () -> Unit,
    onToggleCameraFacing: () -> Unit,
    onToggleHotspots: () -> Unit,
    onCaptureReference: (Bitmap) -> Unit,
    onClearReference: () -> Unit,
    onSaveSnapshot: (Bitmap?, String, Boolean) -> Unit,
    onFrameResult: (OpticalFrameResult) -> Unit,
    onPickPhoto: (android.net.Uri) -> Unit,
    onClearStaticPhoto: () -> Unit,
    onClearStatus: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPermission = granted }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) onPickPhoto(uri) }

    var liveBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var latestRawBitmap by remember { mutableStateOf<Bitmap?>(null) }

    val activeSnapshotBitmap = uiState.staticFilteredBitmap ?: liveBitmap
    val activeReferenceCandidate = uiState.staticSourceBitmap ?: latestRawBitmap

    fun snapshotMeta(): String = buildString {
        append("بقع الانعكاس: ").append(uiState.liveHotspots.size)
        append(" • ذروة السطوع: ").append(uiState.peakLuminance)
        append(" • نسبة IR: ").append(uiState.irRatioPercent).append("%")
        if (uiState.selectedFilter == OpticalFilter.REFERENCE_DIFF && uiState.hasReferenceFrame) {
            append(" • نسبة الاختلاف: ").append(uiState.diffRatioPercent).append("%")
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // Real-time filtered camera viewport (or static picked photo inspection)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLowest)
        ) {
            when {
                uiState.staticFilteredBitmap != null -> {
                    Image(
                        bitmap = uiState.staticFilteredBitmap.asImageBitmap(),
                        contentDescription = "معاينة الصورة بفلتر كشف الكاميرات",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                    if (uiState.showHotspots) {
                        HotspotOverlayCanvas(
                            hotspots = uiState.liveHotspots,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    IconButton(
                        onClick = onClearStaticPhoto,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                            .background(Color(0xAA0A0F14), RoundedCornerShape(50))
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.action_close),
                            tint = Color.White
                        )
                    }
                }
                hasCameraPermission -> {
                    FilteredCameraAnalyzerView(
                        filter = uiState.selectedFilter,
                        sensitivity = uiState.sensitivity,
                        channel = uiState.selectedChannel,
                        isTorchOn = uiState.isTorchOn,
                        useFrontCamera = uiState.useFrontCamera,
                        onFrameReady = { res ->
                            liveBitmap = res.bitmap
                            if (res.rawFrameBitmap != null) {
                                latestRawBitmap = res.rawFrameBitmap
                            }
                            onFrameResult(res)
                        }
                    )
                    liveBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "عرض الكاميرا المباشر مع فلتر الفحص",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                    if (uiState.showHotspots) {
                        HotspotOverlayCanvas(
                            hotspots = uiState.liveHotspots,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                else -> {
                    CameraPermissionCard(
                        onRequestPermission = { permissionLauncher.launch(Manifest.permission.CAMERA) },
                        onOpenSettings = { ShareHelper.openAppSettings(context) },
                        onPickFromGallery = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        title = "تفعيل كاشف الفلاتر البصرية",
                        description = "امنح إذن الكاميرا لفحص الغرفة مباشرًا بفلاتر الكشف المتقدمة، أو اختر صورة لفحصها."
                    )
                }
            }

            // Live telemetry HUD pills
            if (hasCameraPermission || uiState.staticFilteredBitmap != null) {
                Column(
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        val spots = uiState.liveHotspots.size
                        SignalBadge(
                            text = if (spots > 0) "بقع لامعة: $spots" else "لا توجد ومضات",
                            color = if (spots > 0) CrimsonInfrared else MaterialTheme.colorScheme.primary,
                            containerColor = Color(0xCC0A0F14)
                        )
                        if (uiState.selectedFilter == OpticalFilter.REFERENCE_DIFF && uiState.hasReferenceFrame) {
                            SignalBadge(
                                text = "فرق: ${uiState.diffRatioPercent}%",
                                color = if (uiState.diffRatioPercent >= 8) AmberAlert else CyanPulse,
                                containerColor = Color(0xCC0A0F14)
                            )
                        } else {
                            SignalBadge(
                                text = "IR ${uiState.irRatioPercent}%",
                                color = if (uiState.irRatioPercent >= 2) AmberAlert else MaterialTheme.colorScheme.onSurfaceVariant,
                                containerColor = Color(0xCC0A0F14)
                            )
                        }
                    }

                    if (uiState.selectedFilter == OpticalFilter.PSEUDO_THERMAL) {
                        Surface(
                            color = Color(0xDD3A2906),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, AmberAlert.copy(alpha = 0.65f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(
                                    Icons.Rounded.WarningAmber,
                                    contentDescription = null,
                                    tint = AmberAlert,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "محاكاة بصرية وليست حرارة حقيقية",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFFFFDE99)
                                )
                            }
                        }
                    }
                }

                // Side quick controls (Save Snapshot, Share, Torch, Hotspots, Switch Camera, Gallery)
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilledTonalIconButton(
                        onClick = { onSaveSnapshot(activeSnapshotBitmap, snapshotMeta(), false) },
                        enabled = !uiState.isSavingSnapshot && activeSnapshotBitmap != null,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xCC063732)
                        ),
                        modifier = Modifier.testTag("detector_save_snapshot_button")
                    ) {
                        Icon(
                            Icons.Rounded.SaveAlt,
                            contentDescription = "حفظ لقطة الفحص في السجل",
                            tint = CyanPulse
                        )
                    }
                    FilledTonalIconButton(
                        onClick = { onSaveSnapshot(activeSnapshotBitmap, snapshotMeta(), true) },
                        enabled = !uiState.isSavingSnapshot && activeSnapshotBitmap != null,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xBB0E151D)
                        ),
                        modifier = Modifier.testTag("detector_share_snapshot_button")
                    ) {
                        Icon(
                            Icons.Rounded.Share,
                            contentDescription = "حفظ ومشاركة لقطة الفحص",
                            tint = Color.White
                        )
                    }
                    if (uiState.staticFilteredBitmap == null && !uiState.useFrontCamera) {
                        FilledTonalIconButton(
                            onClick = onToggleTorch,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = if (uiState.isTorchOn) MaterialTheme.colorScheme.errorContainer
                                else Color(0xBB0E151D)
                            ),
                            modifier = Modifier.testTag("detector_torch_button")
                        ) {
                            Icon(
                                if (uiState.isTorchOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                                contentDescription = stringResource(R.string.cd_torch_toggle),
                                tint = if (uiState.isTorchOn) CrimsonInfrared else Color.White
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = onToggleHotspots,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = if (uiState.showHotspots) MaterialTheme.colorScheme.primaryContainer
                            else Color(0xBB0E151D)
                        ),
                        modifier = Modifier.testTag("detector_hotspots_toggle")
                    ) {
                        Icon(
                            Icons.Rounded.CenterFocusStrong,
                            contentDescription = "إظهار أو إخفاء مؤشرات الانعكاس",
                            tint = if (uiState.showHotspots) MaterialTheme.colorScheme.primary else Color.White
                        )
                    }
                    if (uiState.staticFilteredBitmap == null) {
                        FilledTonalIconButton(
                            onClick = onToggleCameraFacing,
                            colors = IconButtonDefaults.filledTonalIconButtonColors(
                                containerColor = Color(0xBB0E151D)
                            ),
                            modifier = Modifier.testTag("detector_switch_camera_button")
                        ) {
                            Icon(
                                Icons.Rounded.Cameraswitch,
                                contentDescription = stringResource(R.string.cd_switch_camera),
                                tint = Color.White
                            )
                        }
                    }
                    FilledTonalIconButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = Color(0xBB0E151D)
                        ),
                        modifier = Modifier.testTag("detector_gallery_button")
                    ) {
                        Icon(
                            Icons.Outlined.PhotoLibrary,
                            contentDescription = stringResource(R.string.cd_pick_image),
                            tint = Color.White
                        )
                    }
                }
            }

            // Transient confirmation toast inside viewport
            androidx.compose.animation.AnimatedVisibility(
                visible = uiState.statusMessage != null,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp, start = 12.dp, end = 64.dp)
            ) {
                uiState.statusMessage?.let { msg ->
                    Surface(
                        color = Color(0xEE15202B),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, CyanPulse.copy(alpha = 0.6f)),
                        onClick = onClearStatus
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // Contextual controls for Channel Isolation (R/G/B) or Reference Frame Diff
        AnimatedVisibility(visible = uiState.selectedFilter == OpticalFilter.CHANNEL_HIGH_PASS) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "القناة المعزولة:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                ColorChannel.entries.forEach { channel ->
                    val selected = channel == uiState.selectedChannel
                    val cColor = when (channel) {
                        ColorChannel.RED -> CrimsonInfrared
                        ColorChannel.GREEN -> Color(0xFF22E58B)
                        ColorChannel.BLUE -> Color(0xFF56A8FF)
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectChannel(channel) },
                        label = { Text("${channel.labelAr} (${channel.shortLabel})") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cColor.copy(alpha = 0.22f),
                            selectedLabelColor = cColor
                        ),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("channel_chip_${channel.shortLabel.lowercase()}")
                    )
                }
            }
        }

        AnimatedVisibility(visible = uiState.selectedFilter == OpticalFilter.REFERENCE_DIFF) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val candidate = activeReferenceCandidate ?: activeSnapshotBitmap
                        if (candidate != null && !candidate.isRecycled) {
                            onCaptureReference(candidate)
                        }
                    },
                    enabled = (activeReferenceCandidate ?: activeSnapshotBitmap) != null,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("reference_capture_button"),
                    shape = MaterialTheme.shapes.medium,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.hasReferenceFrame) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.primary,
                        contentColor = if (uiState.hasReferenceFrame) CyanPulse
                        else MaterialTheme.colorScheme.onPrimary
                    )
                ) {
                    Icon(
                        if (uiState.hasReferenceFrame) Icons.Rounded.Lock else Icons.Rounded.BookmarkAdd,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(if (uiState.hasReferenceFrame) "تحديث المرجع" else "تثبيت مرجع")
                }

                if (uiState.hasReferenceFrame) {
                    OutlinedButton(
                        onClick = onClearReference,
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("reference_clear_button"),
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, CrimsonInfrared.copy(alpha = 0.55f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonInfrared)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("مسح المرجع")
                    }
                }
            }
        }

        // Optical filter selector pills
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(OpticalFilter.entries) { filter ->
                val selected = filter == uiState.selectedFilter
                FilterChip(
                    selected = selected,
                    onClick = { onSelectFilter(filter) },
                    label = { Text(filter.labelAr) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = when (filter) {
                            OpticalFilter.IR_DETECT, OpticalFilter.RED_GLINT, OpticalFilter.LENS_GLINT ->
                                MaterialTheme.colorScheme.errorContainer
                            OpticalFilter.PSEUDO_THERMAL -> MaterialTheme.colorScheme.tertiaryContainer
                            OpticalFilter.UV_BLUE, OpticalFilter.EDGE_BOOST ->
                                MaterialTheme.colorScheme.secondaryContainer
                            else -> MaterialTheme.colorScheme.primaryContainer
                        },
                        selectedLabelColor = when (filter) {
                            OpticalFilter.IR_DETECT, OpticalFilter.RED_GLINT, OpticalFilter.LENS_GLINT ->
                                CrimsonInfrared
                            OpticalFilter.PSEUDO_THERMAL -> AmberAlert
                            OpticalFilter.UV_BLUE, OpticalFilter.EDGE_BOOST ->
                                MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        }
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("filter_chip_${filter.name.lowercase()}")
                )
            }
        }

        // Sensitivity slider & honest filter explanation
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Outlined.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = when (uiState.selectedFilter) {
                                OpticalFilter.EDGE_BOOST -> "شدة إبراز الحواف"
                                OpticalFilter.LENS_GLINT -> "حساسية وميض العدسات"
                                else -> "حساسية رصد اللمعان والـ IR"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    Text(
                        text = "${(uiState.sensitivity * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = MonoFontFamily),
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = uiState.sensitivity,
                    onValueChange = onSensitivityChange,
                    valueRange = 0.2f..0.95f,
                    colors = SliderDefaults.colors(
                        thumbColor = MaterialTheme.colorScheme.primary,
                        activeTrackColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier.fillMaxWidth().testTag("detector_sensitivity_slider")
                )

                Text(
                    text = uiState.selectedFilter.descriptionAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun HotspotOverlayCanvas(
    hotspots: List<HotspotPoint>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        hotspots.forEach { spot ->
            val cx = spot.normalizedX * size.width
            val cy = spot.normalizedY * size.height
            val r = (14.dp.toPx() + spot.intensity * 10.dp.toPx())
            val color = if (spot.intensity > 0.7f) CrimsonInfrared else AmberAlert

            drawCircle(
                color = color.copy(alpha = 0.22f),
                radius = r * 1.35f,
                center = Offset(cx, cy)
            )
            drawCircle(
                color = color,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = 2.dp.toPx())
            )
            val tick = r * 0.55f
            drawLine(color, Offset(cx - r - tick * 0.5f, cy), Offset(cx - r + tick * 0.3f, cy), 1.6.dp.toPx())
            drawLine(color, Offset(cx + r - tick * 0.3f, cy), Offset(cx + r + tick * 0.5f, cy), 1.6.dp.toPx())
            drawLine(color, Offset(cx, cy - r - tick * 0.5f), Offset(cx, cy - r + tick * 0.3f), 1.6.dp.toPx())
            drawLine(color, Offset(cx, cy + r - tick * 0.3f), Offset(cx, cy + r + tick * 0.5f), 1.6.dp.toPx())
            drawCircle(color = color, radius = 2.5.dp.toPx(), center = Offset(cx, cy))
        }
    }
}

@Composable
private fun FilteredCameraAnalyzerView(
    filter: OpticalFilter,
    sensitivity: Float,
    channel: ColorChannel,
    isTorchOn: Boolean,
    useFrontCamera: Boolean,
    onFrameReady: (OpticalFrameResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var cameraRef by remember { mutableStateOf<Camera?>(null) }

    val filterState = remember { mutableStateOf(filter) }
    filterState.value = filter
    val sensState = remember { mutableStateOf(sensitivity) }
    sensState.value = sensitivity
    val channelState = remember { mutableStateOf(channel) }
    channelState.value = channel

    LaunchedEffect(cameraRef, isTorchOn) {
        runCatching { cameraRef?.cameraControl?.enableTorch(isTorchOn) }
    }

    DisposableEffect(lifecycleOwner, useFrontCamera) {
        val executor = Executors.newSingleThreadExecutor()
        val providerFuture = ProcessCameraProvider.getInstance(context)

        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                val analysis = ImageAnalysis.Builder()
                    .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                    .also { ia ->
                        ia.setAnalyzer(executor) { imageProxy ->
                            val result = OpticalFilterProcessor.processImageProxy(
                                imageProxy = imageProxy,
                                filter = filterState.value,
                                sensitivity = sensState.value,
                                channel = channelState.value
                            )
                            imageProxy.close()
                            if (result != null) {
                                ContextCompat.getMainExecutor(context).execute {
                                    onFrameReady(result)
                                }
                            }
                        }
                    }

                val selector = if (useFrontCamera) {
                    CameraSelector.DEFAULT_FRONT_CAMERA
                } else {
                    CameraSelector.DEFAULT_BACK_CAMERA
                }

                provider.unbindAll()
                cameraRef = provider.bindToLifecycle(lifecycleOwner, selector, analysis)
            }
        }, ContextCompat.getMainExecutor(context))

        onDispose {
            runCatching { providerFuture.get().unbindAll() }
            executor.shutdown()
        }
    }
}
