package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.GalaranPaletWithItems
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import kotlin.math.roundToLong

/**
 * Implementasi HAS-Grid untuk modul Penerimaan Galaran (`produksi.papan_graji` + `papan_palet` + `sepekan`):
 * - Level 0 Title: DAFTAR GALARAN BULAN <PERIODE>
 * - Level 1 Group: WEEK <wk> (descending)
 * - Level 2 Group: HARI / TANGGAL PALET (descending)
 * - Level 3 Card: Ringkasan master palet + total Pcs/CBM/Rp + rekap ukuran.
 *   Seluruh baris detail papan ditampilkan di `GalaranPaletDetailDialog` saat kartu diketuk.
 */
@Composable
fun HasGalaranGrid(
    monthTitle: String,
    paletsWithItems: List<GalaranPaletWithItems>,
    onPaletClick: (GalaranPaletWithItems) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current

    val groupedByWeek = remember(paletsWithItems) {
        paletsWithItems
            .sortedWith(
                compareByDescending<GalaranPaletWithItems> { it.palet.tglPalet }
                    .thenByDescending { it.palet.wk }
                    .thenByDescending { it.palet.kodePalet }
            )
            .groupBy { it.palet.wk }
            .toSortedMap(compareByDescending { it })
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("has_galaran_grid"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "galaran_grid_title") {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "DAFTAR GALARAN BULAN ${monthTitle.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val totalPcs = paletsWithItems.sumOf { it.palet.jmlPcs }
                            val totalCbm = paletsWithItems.sumOf { it.palet.totalCbm }
                            Text(
                                text = "${paletsWithItems.size} Palet • ${AppHelpers.formatIntId(totalPcs)} Pcs • ${AppHelpers.formatDecimalId(totalCbm, 3)} m³",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            if (groupedByWeek.isEmpty()) {
                item(key = "empty_galaran_grid") {
                    AppleSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Belum ada data penerimaan galaran pada periode ini",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tekan Muat Ulang untuk sinkron dari server atau +Penerimaan untuk palet baru.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary
                            )
                        }
                    }
                }
            } else {
                groupedByWeek.forEach { (weekNum, paletsInWeek) ->
                    val weekPcs = paletsInWeek.sumOf { it.palet.jmlPcs }
                    val weekCbm = paletsInWeek.sumOf { it.palet.totalCbm }

                    item(key = "galaran_week_$weekNum") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(ext.groupHeaderBg)
                                .border(1.dp, ext.hairlineDivider, RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "WEEK ${weekNum.toString().padStart(2, '0')}",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${AppHelpers.formatIntId(weekPcs)} Pcs  |  ${AppHelpers.formatDecimalId(weekCbm, 3)} m³",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    val byDay = paletsInWeek.groupBy {
                        val label = it.palet.hariLabel.ifBlank {
                            AppHelpers.deriveDateGrouping(it.palet.tglPalet).hariLabel
                        }
                        it.palet.tglPalet to label
                    }.toSortedMap(compareByDescending { it.first })

                    byDay.forEach { (dayKey, paletsInDay) ->
                        item(key = "galaran_day_${weekNum}_${dayKey.first}") {
                            HasGalaranDayCombinedSection(
                                hariLabel = dayKey.second,
                                paletsInDay = paletsInDay,
                                isWide = isWide,
                                onPaletClick = onPaletClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HasGalaranDayCombinedSection(
    hariLabel: String,
    paletsInDay: List<GalaranPaletWithItems>,
    isWide: Boolean,
    onPaletClick: (GalaranPaletWithItems) -> Unit
) {
    val ext = LocalKayuColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, ext.hairlineDivider.copy(alpha = 0.7f), MaterialTheme.shapes.medium)
    ) {
        if (isWide) {
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .width(124.dp)
                        .background(ext.subGroupHeaderBg)
                        .padding(12.dp)
                ) {
                    Text(
                        text = hariLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "${paletsInDay.size} Palet",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    paletsInDay.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                        HasGalaranPaletBlock(
                            entry = item,
                            onClick = { onPaletClick(item) }
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.subGroupHeaderBg)
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = hariLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${paletsInDay.size} Palet",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                paletsInDay.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                    HasGalaranPaletBlock(
                        entry = item,
                        onClick = { onPaletClick(item) }
                    )
                }
            }
        }
    }
}

/**
 * Blok Master ringkas Penerimaan Galaran dalam HAS-Grid:
 * hanya menampilkan data master palet, total Pcs/CBM/Rp, dan ringkasan ukuran.
 */
@Composable
private fun HasGalaranPaletBlock(
    entry: GalaranPaletWithItems,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val palet = entry.palet
    val totalHargaRp = remember(entry.items) {
        entry.items.sumOf { it.hargaRibuan * 1000.0 }
    }
    val ukuranSummary = remember(entry.items) {
        AppHelpers.buildGalaranUkuranSummary(entry.items)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("galaran_palet_card_${palet.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = palet.kodePalet,
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    NotaSyncBadge(status = palet.syncStatus)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "Admin: ${palet.admin.ifBlank { "-" }} • ${palet.bulan.ifBlank { "GALARAN" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tgl ${AppHelpers.formatDateSlashId(palet.tglPalet)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${AppHelpers.formatIntId(palet.jmlPcs)} Pcs • ${AppHelpers.formatDecimalId(palet.totalCbm, 3)} m³",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                if (totalHargaRp > 0.0) {
                    Text(
                        text = AppHelpers.formatRupiahId(totalHargaRp),
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontSize = MaterialTheme.typography.labelMedium.fontSize
                        ),
                        color = ext.teakAmber,
                        maxLines = 1
                    )
                }
            }
        }

        if (entry.items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = ext.hairlineDivider)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Galaran: $ukuranSummary",
                    style = TabularNumberStyle.copy(
                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = "Lihat detail palet galaran",
                    tint = ext.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Dialog Master + Detail Penerimaan Galaran saat pengguna mengetuk palet di `HasGalaranGrid`:
 * - Banner hijau dengan chip `GALARAN`, judul palet, dan tombol tutup `X`.
 * - Metadata palet kiri + Kode Palet & tombol `Print`, `Edit`, `Hapus` kanan.
 * - `Edit` membuka dialog input galaran dengan index `id_palet` yang sama.
 * - `Hapus` hanya menghapus data lokal (belum setor); jika sudah setor/terkunci akan muncul peringatan.
 */
@Composable
fun GalaranPaletDetailDialog(
    entry: GalaranPaletWithItems,
    companyAddress: String,
    onEditClick: (GalaranPaletWithItems) -> Unit,
    onConfirmDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current
    val palet = entry.palet
    val items = entry.items
    val isLocked = palet.syncStatus == SyncStatus.SYNCED_LOCKED

    var showPrintDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLockedDeleteWarning by remember { mutableStateOf(false) }

    val totalCbm = remember(items, palet.totalCbm) {
        if (items.isNotEmpty()) items.sumOf { it.cbm } else palet.totalCbm
    }
    val totalRp = remember(items) {
        items.sumOf { it.hargaRibuan * 1000.0 }
    }
    val ukuranSummary = remember(items) { AppHelpers.buildGalaranUkuranSummary(items) }
    val tglSlash = remember(palet.tglPalet) { AppHelpers.formatDateSlashId(palet.tglPalet) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .widthIn(max = 880.dp)
                .testTag("galaran_palet_detail_dialog"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary)
                        .padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp)
                ) {
                    val isWideHeader = maxWidth >= 520.dp
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (isWideHeader) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                shape = MaterialTheme.shapes.small
                            ) {
                                Text(
                                    text = "GALARAN - KARANG ANYAR",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "PENERIMAAN GALARAN PALET ${palet.kodePalet.uppercase()} TGL $tglSlash",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.weight(1f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        } else {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                                    shape = MaterialTheme.shapes.small
                                ) {
                                    Text(
                                        text = "GALARAN - KARANG ANYAR",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "PENERIMAAN GALARAN PALET ${palet.kodePalet.uppercase()} TGL $tglSlash",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("galaran_detail_close_icon")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup detail galaran",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            GalaranDetailMetaRow(label = "Tanggal Palet", value = tglSlash)
                            GalaranDetailMetaRow(label = "Admin / Teli", value = palet.admin.ifBlank { "-" })
                            GalaranDetailMetaRow(label = "Jenis Kayu", value = "Galaran")
                            GalaranDetailMetaRow(
                                label = "Total Papan",
                                value = "${AppHelpers.formatIntId(items.size)} Pcs  •  ${AppHelpers.formatDecimalId(totalCbm, 6)} m³",
                                highlight = true
                            )
                            if (totalRp > 0.0) {
                                GalaranDetailMetaRow(
                                    label = "Total Harga",
                                    value = AppHelpers.formatRupiahId(totalRp),
                                    highlight = true
                                )
                            }
                            NotaSyncBadge(status = palet.syncStatus)
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = palet.kodePalet,
                                style = TabularNumberStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            OutlinedButton(
                                onClick = { showPrintDialog = true },
                                border = BorderStroke(1.dp, ext.systemGreen.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 112.dp)
                                    .testTag("galaran_detail_print_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Print,
                                    contentDescription = "Cetak Palet Galaran",
                                    tint = ext.systemGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Print", color = ext.systemGreen, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onEditClick(entry) },
                                border = BorderStroke(1.dp, ext.systemBlue.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 112.dp)
                                    .testTag("galaran_detail_edit_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Edit Palet Galaran",
                                    tint = ext.systemBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Edit", color = ext.systemBlue, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isLocked) {
                                        showLockedDeleteWarning = true
                                    } else {
                                        showDeleteConfirm = true
                                    }
                                },
                                border = BorderStroke(1.dp, ext.systemRed.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 112.dp)
                                    .testTag("galaran_detail_delete_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus Palet Galaran",
                                    tint = ext.systemRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Hapus", color = ext.systemRed, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }

                    HorizontalDivider(color = ext.hairlineDivider)

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Rekap",
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.textSecondary,
                            modifier = Modifier.width(64.dp)
                        )
                        Text(
                            text = ukuranSummary,
                            style = TabularNumberStyle.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = MaterialTheme.typography.bodyMedium.fontSize
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (items.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada detail papan galaran pada palet ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("galaran_detail_dialog_table")
                        ) {
                            val isWideTable = maxWidth >= 520.dp
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f))
                                        .padding(horizontal = 6.dp, vertical = if (isWideTable) 6.dp else 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("KODE", Modifier.weight(1.1f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Text("UKURAN", Modifier.weight(1.35f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Text("LA/LB", Modifier.weight(0.75f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Text("TA/TB", Modifier.weight(0.75f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    Text("CBM", Modifier.weight(0.9f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    if (isWideTable) {
                                        Text("HARGA", Modifier.weight(0.8f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                                    }
                                }
                                items.forEachIndexed { rowIdx, item ->
                                    val bg = if (rowIdx % 2 == 0) ext.zebraEven else ext.zebraOdd
                                    HasGalaranZebraRow(item = item, bg = bg, showPriceColumn = isWideTable)
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = ext.hairlineDivider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("galaran_detail_close_button")
                    ) {
                        Text("Tutup")
                    }
                }
            }
        }
    }

    if (showPrintDialog) {
        AlertDialog(
            onDismissRequest = { showPrintDialog = false },
            title = { Text("Cetak Palet ${palet.kodePalet}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih format cetak untuk penerimaan galaran ini:")
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printA4GalaranDocument(
                                context = context,
                                palet = palet,
                                items = items,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" }
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("galaran_detail_print_a4_button")
                    ) {
                        Text("Arsip A4 (PDF)")
                    }
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printGalaranThermalViaSystem(
                                context = context,
                                palet = palet,
                                items = items,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" },
                                paperMm = 58
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Struk Thermal 58mm")
                    }
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printGalaranThermalViaSystem(
                                context = context,
                                palet = palet,
                                items = items,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" },
                                paperMm = 80
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Struk Thermal 80mm")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrintDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showLockedDeleteWarning) {
        LockedDocumentDeleteWarningDialog(
            docCode = palet.kodePalet,
            docType = "palet galaran",
            onDismiss = { showLockedDeleteWarning = false },
            testTagPrefix = "galaran_locked_delete_warning"
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Palet ${palet.kodePalet}?") },
            text = {
                Text("Palet lokal ${palet.kodePalet} beserta ${items.size} detail papan galaran akan dihapus dari perangkat. Lanjutkan?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onConfirmDelete(palet.localId)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.systemRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("galaran_delete_confirm_button")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("galaran_delete_cancel_button")
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

/**
 * Dialog peringatan standar ketika pengguna mencoba menghapus dokumen yang sudah setor / terkunci.
 */
@Composable
fun LockedDocumentDeleteWarningDialog(
    docCode: String,
    docType: String,
    onDismiss: () -> Unit,
    testTagPrefix: String = "locked_delete_warning"
) {
    val ext = LocalKayuColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("${testTagPrefix}_dialog"),
        title = {
            Text(
                text = "Tidak Bisa Dihapus",
                color = ext.systemRed,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                "Dokumen $docType $docCode sudah disetor ke server / status TERKUNCI sehingga tidak dapat dihapus dari perangkat."
            )
        },
        confirmButton = {
            Button(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("${testTagPrefix}_ok_button")
            ) {
                Text("Mengerti")
            }
        }
    )
}

@Composable
private fun GalaranDetailMetaRow(
    label: String,
    value: String,
    highlight: Boolean = false
) {
    val ext = LocalKayuColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = ext.textSecondary,
            modifier = Modifier.width(92.dp)
        )
        Text(
            text = value,
            style = TabularNumberStyle.copy(
                fontWeight = if (highlight) FontWeight.Bold else FontWeight.SemiBold,
                fontSize = MaterialTheme.typography.bodyMedium.fontSize
            ),
            color = if (highlight) ext.teakAmber else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

private fun formatDimCompact(value: Double): String {
    if (value == 0.0) return "0"
    val asInt = value.toInt()
    return if (value == asInt.toDouble()) asInt.toString() else AppHelpers.formatDecimalId(value, 1)
}

@Composable
private fun HasGalaranZebraRow(
    item: GalaranItemEntity,
    bg: androidx.compose.ui.graphics.Color,
    showPriceColumn: Boolean
) {
    val ext = LocalKayuColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 6.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.kodePapan,
            modifier = Modifier.weight(1.1f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.ukuran.ifBlank { "-" },
            modifier = Modifier.weight(1.35f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${formatDimCompact(item.la)}/${formatDimCompact(item.lb)}",
            modifier = Modifier.weight(0.75f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.textSecondary,
            maxLines = 1
        )
        Text(
            text = "${formatDimCompact(item.ta)}/${formatDimCompact(item.tb)}",
            modifier = Modifier.weight(0.75f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.textSecondary,
            maxLines = 1
        )
        Text(
            text = AppHelpers.formatDecimalId(item.cbm, 6),
            modifier = Modifier.weight(0.9f),
            style = TabularNumberStyle.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = MaterialTheme.typography.labelSmall.fontSize
            ),
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
        if (showPriceColumn) {
            Text(
                text = "${AppHelpers.formatIntId((item.hargaRibuan).roundToLong().toInt())}k",
                modifier = Modifier.weight(0.8f),
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                textAlign = TextAlign.End,
                color = ext.teakAmber,
                maxLines = 1
            )
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview HAS Galaran Grid",
    showBackground = true
)
@Composable
private fun HasGalaranGridPreview() {
    val palet = GalaranPaletEntity(
        localId = 1L,
        serverId = 901L,
        kodePalet = "GL2611-01",
        tglPalet = "2026-11-26",
        bulan = "NOVEMBER",
        wk = 48,
        wik = "48",
        wln = "11",
        hariLabel = "26/11 Kamis",
        admin = "Budi Galaran",
        jmlPcs = 2,
        totalCbm = 0.084,
        syncStatus = SyncStatus.SYNCED_LOCKED
    )
    val items = listOf(
        GalaranItemEntity(
            localId = 1L,
            paletLocalId = 1L,
            kodePapan = "GL2611-011",
            tValue = 2.0,
            la = 12.0,
            lb = 12.0,
            ta = 2.0,
            tb = 2.0,
            hargaRibuan = 2500.0,
            ukuran = "120×12×2",
            cbm = 0.042,
            kayu = "galaran",
            urutU1 = 1,
            syncStatus = SyncStatus.SYNCED_LOCKED
        ),
        GalaranItemEntity(
            localId = 2L,
            paletLocalId = 1L,
            kodePapan = "GL2611-012",
            tValue = 2.0,
            la = 12.0,
            lb = 12.0,
            ta = 2.0,
            tb = 2.0,
            hargaRibuan = 2500.0,
            ukuran = "120×12×2",
            cbm = 0.042,
            kayu = "galaran",
            urutU1 = 2,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        HasGalaranGrid(
            monthTitle = "November 2026",
            paletsWithItems = listOf(GalaranPaletWithItems(palet, items)),
            onPaletClick = {}
        )
    }
}
