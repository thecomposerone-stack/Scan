package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.core.ShareHelper
import com.example.data.RecordType
import com.example.data.ScanRecordEntity
import com.example.ui.components.LocalDrawableBanner
import com.example.ui.components.SignalBadge
import com.example.ui.theme.AmberAlert
import com.example.ui.theme.CrimsonInfrared
import com.example.ui.theme.MonoFontFamily
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@kotlin.OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VaultScreen(
    viewModel: VaultViewModel,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val records by viewModel.filteredRecords.collectAsStateWithLifecycle()
    val dateFormatter = remember { SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("ar")) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Header
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "السجل والمحفوظات",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "جميع الرموز والمستندات محفوظة محليًا على جهازك فقط",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (records.isNotEmpty()) {
                IconButton(
                    onClick = viewModel::askClearAll,
                    modifier = Modifier.testTag("vault_clear_all_button")
                ) {
                    Icon(
                        Icons.Rounded.DeleteSweep,
                        contentDescription = "مسح السجل بالكامل",
                        tint = CrimsonInfrared
                    )
                }
            }
        }

        // Search input
        OutlinedTextField(
            value = uiState.searchQuery,
            onValueChange = viewModel::updateSearchQuery,
            placeholder = { Text("ابحث في الرموز أو المستندات...") },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
            trailingIcon = {
                if (uiState.searchQuery.isNotEmpty()) {
                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                        Icon(Icons.Rounded.Close, contentDescription = "مسح البحث")
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .testTag("vault_search_input")
        )

        Spacer(Modifier.height(10.dp))

        // Filter chips
        LazyRow(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(VaultFilter.entries) { filter ->
                FilterChip(
                    selected = uiState.filter == filter,
                    onClick = { viewModel.selectFilter(filter) },
                    label = { Text(filter.labelAr) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("vault_filter_${filter.name.lowercase()}")
                )
            }
        }

        Spacer(Modifier.height(8.dp))

        if (records.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.widthIn(max = 320.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    LocalDrawableBanner(
                        drawableRes = R.drawable.img_empty_vault_1798474785710,
                        contentDescription = stringResource(R.string.cd_empty_vault),
                        aspectRatio = 4f / 3f,
                        modifier = Modifier
                            .clip(MaterialTheme.shapes.large)
                    )
                    Text(
                        text = if (uiState.searchQuery.isNotBlank()) "لا توجد نتائج مطابقة للبحث"
                        else "السجل فارغ حاليًا",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "امسح رمز QR أو باركود أو التقط مستندًا جديدًا ليُحفظ هنا تلقائيًا مع إمكانية المشاركة وتصدير PDF.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(records, key = { it.id }) { record ->
                    VaultRecordCard(
                        record = record,
                        formattedDate = dateFormatter.format(Date(record.timestamp)),
                        onClick = { viewModel.openRecord(record) },
                        onToggleFavorite = { viewModel.toggleFavorite(record) }
                    )
                }
            }
        }
    }

    // Detail modal sheet
    val selected = uiState.selectedRecord
    if (selected != null) {
        ModalBottomSheet(
            onDismissRequest = viewModel::closeRecord,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = selected.title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${selected.categoryLabel} • ${selected.formatLabel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    IconButton(onClick = { viewModel.toggleFavorite(selected) }) {
                        Icon(
                            if (selected.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                            contentDescription = stringResource(R.string.cd_favorite_toggle),
                            tint = if (selected.isFavorite) AmberAlert else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (selected.type == RecordType.SNAPSHOT && selected.pageList.isNotEmpty()) {
                    AsyncImage(
                        model = File(selected.pageList.first()),
                        contentDescription = "لقطة الفحص المحفوظة",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(260.dp)
                            .clip(MaterialTheme.shapes.large)
                            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selected.content,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                    Button(
                        onClick = { viewModel.shareSnapshotImage(selected) },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("مشاركة صورة الفحص")
                    }
                } else if (selected.type == RecordType.DOCUMENT && selected.pageList.isNotEmpty()) {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        items(selected.pageList) { path ->
                            AsyncImage(
                                model = File(path),
                                contentDescription = stringResource(R.string.cd_doc_page),
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(width = 160.dp, height = 220.dp)
                                    .clip(MaterialTheme.shapes.medium)
                            )
                        }
                    }
                    if (selected.filterUsed.isNotBlank()) {
                        Text(
                            text = "الفلاتر المستخدمة: ${selected.filterUsed}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = { viewModel.shareDocumentPdf(selected) },
                        modifier = Modifier.fillMaxWidth().height(50.dp),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Icon(Icons.Rounded.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("مشاركة كملف PDF")
                    }
                } else {
                    if (uiState.selectedQrBitmap != null && selected.type == RecordType.QR) {
                        Box(
                            modifier = Modifier.fillMaxWidth(),
                            contentAlignment = Alignment.Center
                        ) {
                            Surface(
                                color = Color.White,
                                shape = MaterialTheme.shapes.large,
                                modifier = Modifier.size(180.dp)
                            ) {
                                Image(
                                    bitmap = uiState.selectedQrBitmap!!.asImageBitmap(),
                                    contentDescription = stringResource(R.string.cd_qr_preview),
                                    modifier = Modifier.fillMaxSize().padding(12.dp)
                                )
                            }
                        }
                    }

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        shape = MaterialTheme.shapes.medium,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = selected.content,
                            style = MaterialTheme.typography.bodyLarge.copy(fontFamily = MonoFontFamily),
                            modifier = Modifier.padding(14.dp)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { ShareHelper.copyToClipboard(context, selected.content) },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_copy))
                        }
                        FilledTonalButton(
                            onClick = { ShareHelper.shareText(context, selected.content) },
                            modifier = Modifier.weight(1f).height(50.dp),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_share))
                        }
                    }
                }

                OutlinedButton(
                    onClick = { viewModel.deleteRecord(selected) },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = CrimsonInfrared),
                    border = BorderStroke(1.dp, CrimsonInfrared.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("حذف من السجل")
                }
            }
        }
    }

    if (uiState.showClearConfirm) {
        AlertDialog(
            onDismissRequest = viewModel::dismissClearAll,
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            title = { Text("مسح السجل بالكامل؟") },
            text = { Text("سيتم حذف جميع الرموز والمستندات المحفوظة نهائيًا من جهازك.") },
            confirmButton = {
                Button(
                    onClick = viewModel::confirmClearAll,
                    colors = ButtonDefaults.buttonColors(containerColor = CrimsonInfrared)
                ) {
                    Text(stringResource(R.string.action_delete))
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissClearAll) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

@Composable
private fun VaultRecordCard(
    record: ScanRecordEntity,
    formattedDate: String,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    val icon = when (record.type) {
        RecordType.DOCUMENT -> Icons.Outlined.Description
        RecordType.SNAPSHOT -> Icons.Rounded.Security
        RecordType.BARCODE -> Icons.Rounded.QrCodeScanner
        else -> Icons.Outlined.QrCode2
    }
    val accent = when (record.type) {
        RecordType.DOCUMENT -> MaterialTheme.colorScheme.secondary
        RecordType.SNAPSHOT -> CrimsonInfrared
        RecordType.BARCODE -> AmberAlert
        else -> MaterialTheme.colorScheme.primary
    }

    Surface(
        onClick = onClick,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vault_record_${record.id}")
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val firstPage = record.pageList.firstOrNull()
            if ((record.type == RecordType.DOCUMENT || record.type == RecordType.SNAPSHOT) && firstPage != null) {
                AsyncImage(
                    model = File(firstPage),
                    contentDescription = if (record.type == RecordType.SNAPSHOT) "لقطة فحص"
                    else stringResource(R.string.cd_doc_page),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(width = 48.dp, height = 56.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(accent.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(24.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = record.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SignalBadge(
                        text = record.categoryLabel,
                        color = accent,
                        containerColor = accent.copy(alpha = 0.12f)
                    )
                    Text(
                        text = formattedDate,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onToggleFavorite) {
                Icon(
                    if (record.isFavorite) Icons.Rounded.Star else Icons.Outlined.StarBorder,
                    contentDescription = stringResource(R.string.cd_favorite_toggle),
                    tint = if (record.isFavorite) AmberAlert else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
