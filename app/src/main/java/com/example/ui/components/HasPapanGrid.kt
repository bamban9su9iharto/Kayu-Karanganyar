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
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.SyncStatus
import com.example.data.repository.PapanPaletWithItems
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import kotlin.math.roundToLong

/**
 * Implementasi HAS-Grid ringkas untuk modul Penerimaan Papan (`Papan Basah`, `Papan Kering`, `Papan Siap Pakai`):
 * - Level 0 Title: DAFTAR <TIPE PAPAN> BULAN <PERIODE>
 * - Level 1 Group: WEEK <wk> (descending)
 * - Level 2 Group: HARI / TANGGAL (descending)
 * - Level 3 Card: Ringkasan master palet/oven + total Pcs/CBM/Rp + rekap ukuran.
 *   Seluruh baris detail papan ditampilkan di `PapanPaletDetailDialog` saat kartu diketuk.
 */
@Composable
fun HasPapanGrid(
    papanType: PapanSubType,
    monthTitle: String,
    paletsWithItems: List<PapanPaletWithItems>,
    onPaletClick: (PapanPaletWithItems) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current

    val groupedByWeek = remember(paletsWithItems) {
        paletsWithItems
            .sortedWith(
                compareByDescending<PapanPaletWithItems> { it.palet.tglDisplay }
                    .thenByDescending { it.palet.wk }
                    .thenByDescending { it.palet.kode }
            )
            .groupBy { it.palet.wk }
            .toSortedMap(compareByDescending { it })
    }

    val unitNoun = if (papanType == PapanSubType.KERING) "Oven" else "Palet"

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("has_papan_grid"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "papan_grid_title") {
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
                                text = "DAFTAR ${papanType.label.uppercase()} BULAN ${monthTitle.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val totalPcs = paletsWithItems.sumOf { it.palet.jmlPcs }
                            val totalCbm = paletsWithItems.sumOf { it.palet.totalCbm }
                            Text(
                                text = "${paletsWithItems.size} $unitNoun • ${AppHelpers.formatIntId(totalPcs)} Pcs • ${AppHelpers.formatDecimalId(totalCbm, 3)} m³",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            if (groupedByWeek.isEmpty()) {
                item(key = "empty_papan_grid") {
                    AppleSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Belum ada data ${papanType.label.lowercase()} pada periode ini",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tekan Muat Ulang untuk sinkron dari server atau +Penerimaan untuk mencatat palet baru.",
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

                    item(key = "papan_week_$weekNum") {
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
                            AppHelpers.deriveDateGrouping(it.palet.tglDisplay).hariLabel
                        }
                        it.palet.tglDisplay to label
                    }.toSortedMap(compareByDescending { it.first })

                    byDay.forEach { (dayKey, paletsInDay) ->
                        item(key = "papan_day_${weekNum}_${dayKey.first}") {
                            HasPapanDayCombinedSection(
                                unitNoun = unitNoun,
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
private fun HasPapanDayCombinedSection(
    unitNoun: String,
    hariLabel: String,
    paletsInDay: List<PapanPaletWithItems>,
    isWide: Boolean,
    onPaletClick: (PapanPaletWithItems) -> Unit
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
                        text = "${paletsInDay.size} $unitNoun",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    paletsInDay.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                        HasPapanPaletBlock(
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
                        text = "${paletsInDay.size} $unitNoun",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                paletsInDay.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                    HasPapanPaletBlock(
                        entry = item,
                        onClick = { onPaletClick(item) }
                    )
                }
            }
        }
    }
}

/**
 * Blok Master ringkas Penerimaan Papan dalam HAS-Grid (serupa Galaran):
 * hanya menampilkan data master palet/oven, total Pcs/CBM/Rp, dan ringkasan ukuran.
 */
@Composable
private fun HasPapanPaletBlock(
    entry: PapanPaletWithItems,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val palet = entry.palet
    val totalHargaRp = remember(entry.items) {
        entry.items.sumOf { it.hargaRibuan * 1000.0 }
    }
    val kayuLabel = remember(entry.items) {
        entry.items
            .map { it.kayu.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .joinToString(", ")
            .ifBlank { "Papan" }
    }
    val ukuranSummary = remember(entry.items) {
        AppHelpers.buildPapanUkuranSummary(entry.items)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("papan_palet_card_${palet.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = palet.kode,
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
                    text = "Admin: ${palet.admin.ifBlank { "-" }} • ${palet.bulan.ifBlank { "PAPAN" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tgl ${AppHelpers.formatDateSlashId(palet.tglDisplay)}",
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
                    text = "$kayuLabel: $ukuranSummary",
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
                    contentDescription = "Lihat detail palet papan",
                    tint = ext.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Dialog Master + Detail Penerimaan Papan saat pengguna mengetuk palet/oven di `HasPapanGrid`:
 * - Banner hijau dengan chip tipe papan, judul palet/oven, dan tombol tutup `X`.
 * - Metadata palet kiri + Kode & tombol `Print`, `Edit`, `Hapus` kanan.
 * - Kondisi `Print`, `Edit`, dan `Hapus` sama persis dengan `GalaranPaletDetailDialog`.
 */
@Composable
fun PapanPaletDetailDialog(
    papanType: PapanSubType,
    entry: PapanPaletWithItems,
    companyAddress: String,
    onEditClick: (PapanPaletWithItems) -> Unit,
    onConfirmDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current
    val palet = entry.palet
    val items = entry.items
    val isLocked = palet.syncStatus == SyncStatus.SYNCED_LOCKED
    val isOven = papanType == PapanSubType.KERING
    val unitLabelUpper = if (isOven) "OVEN" else "PALET"
    val unitLabelLower = if (isOven) "oven" else "palet"

    var showPrintDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLockedDeleteWarning by remember { mutableStateOf(false) }

    val totalCbm = remember(items, palet.totalCbm) {
        if (items.isNotEmpty()) items.sumOf { it.cbm } else palet.totalCbm
    }
    val totalRp = remember(items) {
        items.sumOf { it.hargaRibuan * 1000.0 }
    }
    val ukuranSummary = remember(items) { AppHelpers.buildPapanUkuranSummary(items) }
    val tglSlash = remember(palet.tglDisplay) { AppHelpers.formatDateSlashId(palet.tglDisplay) }
    val kayuLabel = remember(items) {
        items
            .map { it.kayu.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .joinToString(", ")
            .ifBlank { papanType.label }
    }
    val itemsByKayu = remember(items) {
        items.groupBy { it.kayu.trim().ifBlank { "Papan" } }
    }

    val printablePalet = remember(palet) { palet.toPrintableGalaranPalet() }
    val printableItems = remember(items) { items.map { it.toPrintableGalaranItem() } }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .widthIn(max = 880.dp)
                .testTag("papan_palet_detail_dialog"),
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
                    val bannerChip = "${papanType.label.uppercase()} - KARANG ANYAR"
                    val bannerTitle = "PENERIMAAN ${papanType.label.uppercase()} $unitLabelUpper ${palet.kode.uppercase()} TGL $tglSlash"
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
                                    text = bannerChip,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = bannerTitle,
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
                                        text = bannerChip,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = bannerTitle,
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
                            modifier = Modifier.testTag("papan_detail_close_icon")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup detail papan",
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
                            PapanDetailMetaRow(
                                label = if (isOven) "Tgl Keluar" else "Tanggal Palet",
                                value = tglSlash
                            )
                            PapanDetailMetaRow(label = "Admin / Teli", value = palet.admin.ifBlank { "-" })
                            PapanDetailMetaRow(label = "Jenis Kayu", value = kayuLabel)
                            PapanDetailMetaRow(
                                label = "Total Papan",
                                value = "${AppHelpers.formatIntId(items.size)} Pcs  •  ${AppHelpers.formatDecimalId(totalCbm, 6)} m³",
                                highlight = true
                            )
                            if (totalRp > 0.0) {
                                PapanDetailMetaRow(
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
                                text = palet.kode,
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
                                    .testTag("papan_detail_print_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Print,
                                    contentDescription = "Cetak ${papanType.label}",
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
                                    .testTag("papan_detail_edit_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Edit ${papanType.label}",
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
                                    .testTag("papan_detail_delete_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus ${papanType.label}",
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
                                text = "Belum ada detail ${papanType.label.lowercase()} pada $unitLabelLower ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("papan_detail_dialog_table")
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
                                var rowIdx = 0
                                itemsByKayu.forEach { (jenisKayu, groupItems) ->
                                    Text(
                                        text = jenisKayu.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 2.dp)
                                    )
                                    groupItems.forEach { item ->
                                        val bg = if (rowIdx % 2 == 0) ext.zebraEven else ext.zebraOdd
                                        rowIdx++
                                        HasPapanZebraRow(item = item, bg = bg, showPriceColumn = isWideTable)
                                    }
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
                            .testTag("papan_detail_close_button")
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
            title = { Text("Cetak $unitLabelUpper ${palet.kode}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih format cetak untuk data ${papanType.label.lowercase()} ini:")
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printA4GalaranDocument(
                                context = context,
                                palet = printablePalet,
                                items = printableItems,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" },
                                kayuLabel = kayuLabel
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("papan_detail_print_a4_button")
                    ) {
                        Text("Arsip A4 (PDF)")
                    }
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printGalaranThermalViaSystem(
                                context = context,
                                palet = printablePalet,
                                items = printableItems,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" },
                                paperMm = 58,
                                kayuLabel = kayuLabel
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
                                palet = printablePalet,
                                items = printableItems,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" },
                                paperMm = 80,
                                kayuLabel = kayuLabel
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
            docCode = palet.kode,
            docType = "${papanType.label.lowercase()} ($unitLabelLower)",
            onDismiss = { showLockedDeleteWarning = false },
            testTagPrefix = "papan_locked_delete_warning"
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus $unitLabelUpper ${palet.kode}?") },
            text = {
                Text("Data lokal ${palet.kode} beserta ${items.size} detail ${papanType.label.lowercase()} akan dihapus dari perangkat. Lanjutkan?")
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
                        .testTag("papan_delete_confirm_button")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("papan_delete_cancel_button")
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun PapanDetailMetaRow(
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

private fun formatPapanDimCompact(value: Double): String {
    if (value == 0.0) return "0"
    val asInt = value.toInt()
    return if (value == asInt.toDouble()) asInt.toString() else AppHelpers.formatDecimalId(value, 1)
}

@Composable
private fun HasPapanZebraRow(
    item: PapanItemEntity,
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
            text = "${formatPapanDimCompact(item.la)}/${formatPapanDimCompact(item.lb)}",
            modifier = Modifier.weight(0.75f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.textSecondary,
            maxLines = 1
        )
        Text(
            text = "${formatPapanDimCompact(item.ta)}/${formatPapanDimCompact(item.tb)}",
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
                text = "${AppHelpers.formatIntId(item.hargaRibuan.roundToLong().toInt())}k",
                modifier = Modifier.weight(0.8f),
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                textAlign = TextAlign.End,
                color = ext.teakAmber,
                maxLines = 1
            )
        }
    }
}

private fun PapanPaletEntity.toPrintableGalaranPalet(): GalaranPaletEntity = GalaranPaletEntity(
    localId = localId,
    serverId = serverId,
    kodePalet = kode,
    tglPalet = tglDisplay,
    namaDisplay = namaDisplay,
    bulan = bulan,
    wk = wk,
    wik = wik,
    wln = wln,
    hariLabel = hariLabel,
    admin = admin,
    jmlPcs = jmlPcs,
    totalCbm = totalCbm,
    syncStatus = syncStatus,
    lastSyncError = lastSyncError,
    updatedAtMs = updatedAtMs
)

private fun PapanItemEntity.toPrintableGalaranItem(): GalaranItemEntity = GalaranItemEntity(
    localId = localId,
    serverId = serverId,
    paletLocalId = paletLocalId,
    idPaletServer = idDetailServer,
    kodePapan = kodePapan,
    tValue = tValue,
    la = la,
    lb = lb,
    ta = ta,
    tb = tb,
    hargaRibuan = hargaRibuan,
    ukuran = ukuran,
    cbm = cbm,
    kayu = kayu,
    urutU1 = urutU1,
    syncStatus = syncStatus
)

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview HAS Papan Grid",
    showBackground = true
)
@Composable
private fun HasPapanGridPreview() {
    val palet = PapanPaletEntity(
        localId = 1L,
        serverId = 801L,
        papanType = PapanSubType.BASAH.key,
        kode = "PP2611-01",
        tglFilter = "2026-11-26",
        tglDisplay = "2026-11-26",
        bulan = "NOVEMBER",
        wk = 48,
        wik = "48",
        wln = "11",
        hariLabel = "26/11 Kamis",
        admin = "Budi Papan",
        jmlPcs = 2,
        totalCbm = 0.096,
        syncStatus = SyncStatus.SYNCED_LOCKED
    )
    val items = listOf(
        PapanItemEntity(
            localId = 1L,
            paletLocalId = 1L,
            kodePapan = "PP2611-011",
            tValue = 2.5,
            la = 20.0,
            lb = 20.0,
            ta = 2.5,
            tb = 2.5,
            hargaRibuan = 3200.0,
            ukuran = "200×20×2.5",
            cbm = 0.048,
            kayu = "Bayur",
            urutU1 = 1,
            syncStatus = SyncStatus.SYNCED_LOCKED
        ),
        PapanItemEntity(
            localId = 2L,
            paletLocalId = 1L,
            kodePapan = "PP2611-012",
            tValue = 2.5,
            la = 20.0,
            lb = 20.0,
            ta = 2.5,
            tb = 2.5,
            hargaRibuan = 3400.0,
            ukuran = "200×20×2.5",
            cbm = 0.048,
            kayu = "Mahoni",
            urutU1 = 2,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        HasPapanGrid(
            papanType = PapanSubType.BASAH,
            monthTitle = "November 2026",
            paletsWithItems = listOf(PapanPaletWithItems(palet, items)),
            onPaletClick = {}
        )
    }
}
