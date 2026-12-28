package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.rounded.Adjust
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.core.DiscoveredHost
import com.example.data.ChecklistItemEntity
import com.example.ui.components.LocalDrawableBanner
import com.example.ui.components.SignalBadge
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonInfrared
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.EmeraldSafe
import com.example.ui.theme.MonoFontFamily

@Composable
fun DetectorScreen(
    viewModel: DetectorViewModel,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val checklist by viewModel.checklistItems.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Compact sleek tactical banner header
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(86.dp)
        ) {
            LocalDrawableBanner(
                drawableRes = R.drawable.img_detector_banner_1798474786707,
                contentDescription = stringResource(R.string.cd_detector_banner),
                aspectRatio = 4.2f,
                modifier = Modifier.fillMaxSize()
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(Color(0xEE0A0F14), Color(0x990A0F14), Color(0xCC0A0F14))
                        )
                    )
            )
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            Icons.Rounded.Security,
                            contentDescription = null,
                            tint = CrimsonInfrared,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "كاشف الكاميرات والتجسس",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                    }
                    Text(
                        text = "فلاتر بصرية • مستشعر EMF • فاحص الشبكة المحلية",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4-tab mode selector
        SecondaryScrollableTabRow(
            selectedTabIndex = uiState.activeTab.ordinal,
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.primary,
            edgePadding = 12.dp,
            indicator = {
                TabRowDefaults.SecondaryIndicator(
                    modifier = Modifier.tabIndicatorOffset(uiState.activeTab.ordinal),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        ) {
            DetectorTab.entries.forEach { tab ->
                Tab(
                    selected = uiState.activeTab == tab,
                    onClick = { viewModel.selectTab(tab) },
                    text = {
                        Text(
                            text = tab.labelAr,
                            style = MaterialTheme.typography.labelLarge
                        )
                    },
                    modifier = Modifier.testTag("detector_tab_${tab.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        when (uiState.activeTab) {
            DetectorTab.OPTICAL -> DetectorOpticalTab(
                uiState = uiState,
                onSelectFilter = viewModel::onFilterSelected,
                onSelectChannel = viewModel::selectChannel,
                onSensitivityChange = viewModel::updateSensitivity,
                onToggleTorch = viewModel::toggleTorch,
                onToggleCameraFacing = viewModel::toggleCameraFacing,
                onToggleHotspots = viewModel::toggleHotspotsOverlay,
                onCaptureReference = viewModel::captureReference,
                onClearReference = viewModel::clearReference,
                onSaveSnapshot = viewModel::saveFilteredSnapshot,
                onFrameResult = viewModel::onOpticalFrameStats,
                onPickPhoto = viewModel::inspectPhotoFromGallery,
                onClearStaticPhoto = viewModel::clearStaticPhoto,
                onClearStatus = viewModel::clearStatusMessage,
                modifier = Modifier.weight(1f)
            )
            DetectorTab.EMF -> EmfDetectorTab(
                uiState = uiState,
                onCalibrate = viewModel::calibrateEmfBaseline,
                onResetCalibration = viewModel::resetEmfCalibration,
                onToggleAlerts = viewModel::toggleEmfAlerts,
                modifier = Modifier.weight(1f)
            )
            DetectorTab.NETWORK -> NetworkInspectorTab(
                uiState = uiState,
                onStartScan = viewModel::startNetworkScan,
                onStopScan = viewModel::stopNetworkScan,
                onRefresh = viewModel::refreshNetworkInfo,
                modifier = Modifier.weight(1f)
            )
            DetectorTab.CHECKLIST -> RoomChecklistTab(
                items = checklist,
                onToggle = viewModel::toggleChecklistItem,
                onReset = viewModel::resetChecklist,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun EmfDetectorTab(
    uiState: DetectorUiState,
    onCalibrate: () -> Unit,
    onResetCalibration: () -> Unit,
    onToggleAlerts: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reading = uiState.emfReading
    val adjusted = uiState.adjustedEmfUt
    val targetColor by animateColorAsState(
        targetValue = when {
            !reading.isSensorAvailable -> MaterialTheme.colorScheme.onSurfaceVariant
            adjusted >= 90f -> CrimsonInfrared
            adjusted >= 45f -> AmberAlert
            else -> CyanPulse
        },
        label = "emf_color"
    )
    val statusText = when {
        !reading.isSensorAvailable -> "المستشعر المغناطيسي غير متوفر على هذا الجهاز"
        adjusted >= 90f -> "إشارة مغناطيسية مرتفعة! افحص المنطقة بدقة"
        adjusted >= 45f -> "نشاط مغناطيسي ملحوظ — اقترب ببطء للتحقق"
        else -> "المستوى ضمن المعدل الطبيعي الآمن"
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (!reading.isSensorAvailable) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        Icons.Rounded.Sensors,
                        contentDescription = null,
                        tint = AmberAlert,
                        modifier = Modifier.size(48.dp)
                    )
                    Text(
                        text = "المستشعر المغناطيسي غير موجود",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "هذا الجهاز أو المحاكي لا يحتوي على مستشعر Magnetometer فعلي. يمكنك استخدام تبويب «فلاتر بصرية» و«فحص الشبكة» و«قائمة الفحص».",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
            return@Column
        }

        // Precision Gauge Card
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.large,
            border = BorderStroke(1.dp, targetColor.copy(alpha = 0.35f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(220.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokeW = 16.dp.toPx()
                        val inset = strokeW / 2 + 8.dp.toPx()
                        val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
                        val startAngle = 140f
                        val sweepMax = 260f

                        drawArc(
                            color = Color(0xFF1F2F3E),
                            startAngle = startAngle,
                            sweepAngle = sweepMax,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                        val ratio = (adjusted / 140f).coerceIn(0f, 1f)
                        drawArc(
                            color = targetColor,
                            startAngle = startAngle,
                            sweepAngle = sweepMax * ratio,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = arcSize,
                            style = Stroke(width = strokeW, cap = StrokeCap.Round)
                        )
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = String.format("%.1f", adjusted),
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = MonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = targetColor
                        )
                        Text(
                            text = "µT (مايكروتسلا)",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                SignalBadge(
                    text = statusText,
                    color = targetColor,
                    containerColor = targetColor.copy(alpha = 0.14f)
                )

                // Live 3-Axis Telemetry
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AxisStatCard("X", reading.x, Modifier.weight(1f))
                    AxisStatCard("Y", reading.y, Modifier.weight(1f))
                    AxisStatCard("Z", reading.z, Modifier.weight(1f))
                    AxisStatCard("الذروة", uiState.emfPeakUt, Modifier.weight(1f))
                }
            }
        }

        // Live scrolling waveform sparkline
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.medium,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Text(
                    text = "المخطط الزمني المباشر للمجال المغناطيسي",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                ) {
                    val data = uiState.emfHistory
                    if (data.size < 2) return@Canvas
                    val maxVal = maxOf(100f, data.maxOrNull() ?: 100f)
                    val path = Path()
                    val stepX = size.width / (data.size - 1).coerceAtLeast(1)
                    data.forEachIndexed { idx, value ->
                        val x = idx * stepX
                        val y = size.height - ((value / maxVal).coerceIn(0f, 1f) * size.height)
                        if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    // Grid line
                    drawLine(
                        color = Color(0xFF243546),
                        start = Offset(0f, size.height * 0.5f),
                        end = Offset(size.width, size.height * 0.5f),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawPath(
                        path = path,
                        color = targetColor,
                        style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }

        // Actions
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Button(
                onClick = onCalibrate,
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .testTag("emf_calibrate_button"),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Rounded.Adjust, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.action_calibrate))
            }
            OutlinedButton(
                onClick = onResetCalibration,
                modifier = Modifier.height(50.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Icon(Icons.Rounded.RestartAlt, contentDescription = "إعادة تعيين المعايرة")
            }
            FilledTonalIconButton(
                onClick = onToggleAlerts,
                colors = IconButtonDefaults.filledTonalIconButtonColors(
                    containerColor = if (uiState.emfAlertsEnabled) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
                modifier = Modifier.size(50.dp).testTag("emf_alerts_toggle")
            ) {
                Icon(
                    if (uiState.emfAlertsEnabled) Icons.AutoMirrored.Rounded.VolumeUp
                    else Icons.AutoMirrored.Rounded.VolumeOff,
                    contentDescription = stringResource(R.string.cd_sound_toggle),
                    tint = if (uiState.emfAlertsEnabled) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Text(
            text = "توجيه: مرّر أعلى الهاتف ببطء قرب شواحن USB، ساعات المكتب، المقابس وأجهزة كشف الدخان. قد ترتفع القراءة أيضًا قرب السماعات والمغناطيس.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
        )
    }
}

@Composable
private fun AxisStatCard(label: String, value: Float, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(10.dp)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = String.format("%.0f", value),
                style = MaterialTheme.typography.labelLarge.copy(fontFamily = MonoFontFamily),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun NetworkInspectorTab(
    uiState: DetectorUiState,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Outlined.Wifi,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                            }
                            Column {
                                Text(
                                    text = if (uiState.networkInfo.isOnWifi) "متصل بشبكة محلية" else "غير متصل بـ Wi-Fi",
                                    style = MaterialTheme.typography.titleMedium
                                )
                                Text(
                                    text = uiState.networkInfo.localIp?.let { "IP: $it" } ?: "لا يوجد عنوان IPv4 محلي",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        FilledTonalIconButton(onClick = onRefresh) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "تحديث حالة الشبكة")
                        }
                    }

                    Text(
                        text = "يفحص التطبيق منافذ بث الفيديو الشائعة لكاميرات IP وأجهزة DVR (مثل 554 RTSP، 8080، 8000، 37777، 1935) على شبكتك المحلية فقط.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (uiState.isScanningNetwork) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            LinearProgressIndicator(
                                progress = { uiState.networkProgress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(50)),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "جارٍ فحص الشبكة المحلية... ${(uiState.networkProgress * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    if (uiState.networkError != null) {
                        Text(
                            text = uiState.networkError,
                            style = MaterialTheme.typography.bodySmall,
                            color = CrimsonInfrared
                        )
                    }

                    Button(
                        onClick = if (uiState.isScanningNetwork) onStopScan else onStartScan,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.isScanningNetwork) CrimsonInfrared
                            else MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("network_scan_button"),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(
                            if (uiState.isScanningNetwork) Icons.Rounded.Stop else Icons.Rounded.Router,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(if (uiState.isScanningNetwork) "إيقاف الفحص" else "بدء فحص الشبكة المحلية")
                    }
                }
            }
        }

        if (uiState.discoveredHosts.isNotEmpty()) {
            item {
                val flagged = uiState.discoveredHosts.count { it.isSuspiciousCameraPort }
                Text(
                    text = "الأجهزة المكتشفة (${uiState.discoveredHosts.size}) • منافذ كاميرا محتملة: $flagged",
                    style = MaterialTheme.typography.titleSmall,
                    color = if (flagged > 0) CrimsonInfrared else MaterialTheme.colorScheme.onSurface
                )
            }
            items(uiState.discoveredHosts, key = { it.ip }) { host ->
                HostResultCard(host)
            }
        } else if (uiState.hasScannedNetworkOnce && !uiState.isScanningNetwork && uiState.networkError == null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = EmeraldSafe,
                            modifier = Modifier.size(28.dp)
                        )
                        Column {
                            Text("لم تُرصد منافذ كاميرات مفتوحة", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "أكمل الفحص البصري باستخدام فلاتر الأشعة تحت الحمراء للتأكد من عدم وجود كاميرات غير متصلة بالشبكة.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HostResultCard(host: DiscoveredHost) {
    val accent = if (host.isSuspiciousCameraPort) CrimsonInfrared else MaterialTheme.colorScheme.primary
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    if (host.isSuspiciousCameraPort) Icons.Rounded.Videocam else Icons.Rounded.Router,
                    contentDescription = null,
                    tint = accent
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = host.ip,
                        style = MaterialTheme.typography.titleMedium.copy(fontFamily = MonoFontFamily)
                    )
                    if (host.isSuspiciousCameraPort) {
                        Icon(
                            Icons.Rounded.WarningAmber,
                            contentDescription = "منفذ كاميرا محتمل",
                            tint = CrimsonInfrared,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Text(
                    text = host.noteAr,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "المنافذ المفتوحة: ${host.openPorts.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = MonoFontFamily),
                    color = accent
                )
            }
        }
    }
}

@Composable
private fun RoomChecklistTab(
    items: List<ChecklistItemEntity>,
    onToggle: (ChecklistItemEntity) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    val checkedCount = items.count { it.isChecked }
    val progress = if (items.isEmpty()) 0f else checkedCount.toFloat() / items.size.toFloat()

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "تقدّم فحص الغرفة: $checkedCount / ${items.size}",
                            style = MaterialTheme.typography.titleMedium
                        )
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(50)),
                            color = if (checkedCount == items.size && items.isNotEmpty()) EmeraldSafe
                            else MaterialTheme.colorScheme.primary
                        )
                    }
                    FilledTonalButton(
                        onClick = onReset,
                        modifier = Modifier.height(48.dp).testTag("checklist_reset_button")
                    ) {
                        Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("إعادة")
                    }
                }
            }
        }

        items(items, key = { it.id }) { item ->
            Surface(
                onClick = { onToggle(item) },
                color = if (item.isChecked) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                else MaterialTheme.colorScheme.surfaceContainer,
                shape = MaterialTheme.shapes.medium,
                border = BorderStroke(
                    1.dp,
                    if (item.isChecked) MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                    else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("checklist_item_${item.id}")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.Top
                ) {
                    Checkbox(
                        checked = item.isChecked,
                        onCheckedChange = { onToggle(item) },
                        colors = CheckboxDefaults.colors(
                            checkedColor = MaterialTheme.colorScheme.primary
                        )
                    )
                    Column(
                        modifier = Modifier.weight(1f).padding(top = 8.dp, end = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        SignalBadge(
                            text = item.zone,
                            color = MaterialTheme.colorScheme.primary,
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        )
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = item.tip,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}
