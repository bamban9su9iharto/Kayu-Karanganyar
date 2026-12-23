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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.NotaWithLogs
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import kotlin.math.roundToLong

/**
 * Implementasi HAS-Grid khusus modul Penerimaan Kayu Log:
 * - Level 0 Title: DAFTAR KAYU BULAN %M %Y
 * - Level 1 Group (Combine Row): WEEK %W (descending)
 * - Level 2 Group (Combine Row): HARI / TANGGAL (descending)
 * - Level 3 Card: Ringkasan master nota + total batang/CBM/Rp + rekap tipe log.
 *   Seluruh baris detail ditampilkan pada `PenerimaanKayuDetailDialog` saat kartu diketuk.
 */
@Composable
fun HasTimberGrid(
    monthTitle: String,
    notasWithLogs: List<NotaWithLogs>,
    onNotaClick: (Long) -> Unit,
    kayuTypeLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val groupedByWeek = remember(notasWithLogs) {
        notasWithLogs
            .sortedWith(compareByDescending<NotaWithLogs> { it.nota.tgl }.thenByDescending { it.nota.kodeNota })
            .groupBy { it.nota.weekNumber }
            .toSortedMap(compareByDescending { it })
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("has_timber_grid"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "grid_title") {
                val titlePrefix = when {
                    kayuTypeLabel.isNullOrBlank() -> "DAFTAR KAYU"
                    kayuTypeLabel.trim().startsWith("Kayu", ignoreCase = true) ->
                        "DAFTAR ${kayuTypeLabel.trim().uppercase()}"
                    else -> "DAFTAR KAYU ${kayuTypeLabel.trim().uppercase()}"
                }
                val totalPcs = notasWithLogs.sumOf { it.nota.jmlPcs }
                val totalCbm = AppHelpers.sumCbmRoundUp2(
                    notasWithLogs.map {
                        if (it.logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(it.logs.map { l -> l.cbmLog }) else it.nota.totalCbm
                    }
                )
                HasGridTitleBanner(
                    title = "$titlePrefix BULAN ${monthTitle.uppercase()}",
                    subtitle = "${notasWithLogs.size} Nota • ${AppHelpers.formatIntId(totalPcs)} Pcs • ${AppHelpers.formatCbmId(totalCbm)} m³"
                )
            }

            if (groupedByWeek.isEmpty()) {
                item(key = "empty_grid") {
                    HasGridEmptyCard(
                        title = "Belum ada data kayu log pada periode ini",
                        subtitle = "Tekan +Penerimaan untuk mencatat nota teli kayu baru."
                    )
                }
            } else {
                groupedByWeek.forEach { (weekNum, notasInWeek) ->
                    val weekPcs = notasInWeek.sumOf { it.nota.jmlPcs }
                    val weekCbm = AppHelpers.sumCbmRoundUp2(
                        notasInWeek.map {
                            if (it.logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(it.logs.map { l -> l.cbmLog }) else it.nota.totalCbm
                        }
                    )

                    item(key = "week_$weekNum") {
                        HasGridWeekHeader(
                            weekNumber = weekNum,
                            rightSummary = "${AppHelpers.formatIntId(weekPcs)} Pcs  |  ${AppHelpers.formatCbmId(weekCbm)} m³"
                        )
                    }

                    val byDay = notasInWeek.groupBy { it.nota.tgl to it.nota.hariLabel }
                        .toSortedMap(compareByDescending { it.first })

                    byDay.forEach { (dayKey, notasInDay) ->
                        item(key = "day_${weekNum}_${dayKey.first}") {
                            HasDayCombinedSection(
                                hariLabel = dayKey.second,
                                notasInDay = notasInDay,
                                isWide = isWide,
                                onNotaClick = onNotaClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HasDayCombinedSection(
    hariLabel: String,
    notasInDay: List<NotaWithLogs>,
    isWide: Boolean,
    onNotaClick: (Long) -> Unit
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
                        text = "${notasInDay.size} Nota",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    notasInDay.forEachIndexed { idx, item ->
                        if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                        HasNotaBlock(item = item, onClick = { onNotaClick(item.nota.localId) })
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
                        text = "${notasInDay.size} Nota",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                notasInDay.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                    HasNotaBlock(item = item, onClick = { onNotaClick(item.nota.localId) })
                }
            }
        }
    }
}

/**
 * Blok Master ringkas Penerimaan Kayu Log dalam HAS-Grid:
 * hanya menampilkan data master, total batang/CBM/Rp, dan ringkasan tipe log.
 */
@Composable
private fun HasNotaBlock(
    item: NotaWithLogs,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val nota = item.nota
    val logs = item.logs
    val displayCbm = remember(logs, nota.totalCbm) {
        if (logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog }) else AppHelpers.roundUpCbm2(nota.totalCbm)
    }
    val tipeSummary = remember(logs) { AppHelpers.buildKayuMasukTipeSummary(logs) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("nota_card_${nota.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = nota.kodeNota,
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    NotaSyncBadge(status = nota.syncStatus)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${nota.namaSup.ifBlank { "Supplier belum dipilih" }} • ${nota.gudang} • Teli: ${nota.adminTeli.ifBlank { "-" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tgl ${AppHelpers.formatDateSlashId(nota.tgl)}" +
                        (if (nota.lokasi.isNotBlank()) " • ${nota.lokasi}" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${AppHelpers.formatIntId(nota.jmlPcs)} Pcs • ${AppHelpers.formatCbmId(displayCbm)} m³",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = AppHelpers.formatRupiahId(nota.totalRp),
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontSize = MaterialTheme.typography.labelMedium.fontSize
                    ),
                    color = ext.teakAmber,
                    maxLines = 1
                )
            }
        }

        if (logs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            HorizontalDivider(color = ext.hairlineDivider)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Kayu Log: $tipeSummary",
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
                    contentDescription = "Lihat detail nota penerimaan",
                    tint = ext.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Dialog / halaman detail mandiri Penerimaan Kayu Log bergaya nota Penjualan Kayu Log:
 * - Banner hijau dengan chip gudang, judul nota, dan tombol tutup `X` (tanpa tombol logout).
 * - Metadata nota kiri + Kode Nota & tombol `Print`, `Edit`, `Hapus` kanan.
 * - `Edit` membuka `TeliFormScreen` dengan data master & detail nota yang sama.
 * - `Hapus` menghapus master `produksi.kayu_masuk` beserta detail `produksi.kayu_log` (`id_masuk`).
 * - Ringkasan `tipe_log`, info `Admin Teli`, dan tabel detail zebra 7 kolom penuh (`KODE | D | P | CBM | TIPE | KAYU | HARGA`).
 */
@Composable
fun PenerimaanKayuDetailDialog(
    bundle: NotaWithLogs,
    companyAddress: String,
    onEditClick: (Long) -> Unit,
    onConfirmDelete: (KayuMasukEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current
    val nota = bundle.nota
    val logs = bundle.logs

    var showPrintDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLockedDeleteWarning by remember { mutableStateOf(false) }
    val isLocked = nota.syncStatus == SyncStatus.SYNCED_LOCKED

    val totalCbm = remember(logs, nota.totalCbm) {
        if (logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog }) else AppHelpers.roundUpCbm2(nota.totalCbm)
    }
    val totalRp = remember(logs, nota.totalRp) {
        if (logs.isNotEmpty()) logs.sumOf { it.rpBeli } else nota.totalRp
    }
    val tipeSummary = remember(logs) { AppHelpers.buildKayuMasukTipeSummary(logs) }
    val tglNotaSlash = remember(nota.tgl) { AppHelpers.formatDateSlashId(nota.tgl) }
    val gudangChip = remember(nota.gudang) {
        "KAYU LOG - ${nota.gudang.ifBlank { "KARANG ANYAR" }.uppercase()}"
    }
    val supplierLabel = nota.namaSup.ifBlank { "Supplier belum dipilih" }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .widthIn(max = 880.dp)
                .testTag("penerimaan_kayu_detail_dialog"),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Banner Header adaptif dengan tombol X (tanpa tombol logout)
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
                                    text = gudangChip,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "PENERIMAAN KAYU LOG DARI ${supplierLabel.uppercase()} TGL $tglNotaSlash",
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
                                        text = gudangChip,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        maxLines = 1
                                    )
                                }
                                Text(
                                    text = "PENERIMAAN KAYU LOG DARI ${supplierLabel.uppercase()} TGL $tglNotaSlash",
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
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("penerimaan_detail_close_icon")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup detail penerimaan",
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
                    // Metadata kiri + Kode Nota & tombol Print / Hapus kanan
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PenerimaanDetailMetaRow(label = "Tanggal Nota", value = tglNotaSlash)
                            PenerimaanDetailMetaRow(label = "Supplier", value = supplierLabel)
                            PenerimaanDetailMetaRow(label = "Lokasi", value = nota.lokasi.ifBlank { "-" })
                            PenerimaanDetailMetaRow(label = "Asal Kayu", value = nota.asal.ifBlank { "-" })
                            PenerimaanDetailMetaRow(
                                label = "Total Log",
                                value = "${AppHelpers.formatCbmId(totalCbm)} m³  •  ${AppHelpers.formatRupiahId(totalRp)}",
                                highlight = true
                            )
                            NotaSyncBadge(status = nota.syncStatus)
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = nota.kodeNota,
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
                                    .testTag("penerimaan_detail_print_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Print,
                                    contentDescription = "Cetak Nota Penerimaan Kayu Log",
                                    tint = ext.systemGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Print", color = ext.systemGreen, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onEditClick(nota.localId) },
                                border = BorderStroke(1.dp, ext.systemBlue.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 112.dp)
                                    .testTag("penerimaan_detail_edit_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Edit Nota Penerimaan Kayu Log",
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
                                    .testTag("penerimaan_detail_delete_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus Nota Penerimaan Kayu Log",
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
                            text = "Kayu Log",
                            style = MaterialTheme.typography.labelLarge,
                            color = ext.textSecondary,
                            modifier = Modifier.width(86.dp)
                        )
                        Text(
                            text = tipeSummary,
                            style = TabularNumberStyle.copy(
                                fontWeight = FontWeight.Bold,
                                fontSize = MaterialTheme.typography.bodyMedium.fontSize
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${logs.size} Batang Log",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary
                        )
                        Text(
                            text = "Admin Teli: ${nota.adminTeli.ifBlank { "-" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary
                        )
                    }

                    if (logs.isEmpty()) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada batang kayu log pada nota ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("penerimaan_detail_table")
                        ) {
                            val isCompactTable = maxWidth < 520.dp
                            Column(modifier = Modifier.fillMaxWidth()) {
                                PenerimaanKayuDetailTableHeader(compact = isCompactTable)
                                logs.forEachIndexed { idx, log ->
                                    val rowBg = if (idx % 2 == 0) ext.zebraEven else ext.zebraOdd
                                    PenerimaanKayuDetailTableRow(log = log, rowBg = rowBg, compact = isCompactTable)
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
                            .testTag("penerimaan_detail_close_button")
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
            title = { Text("Cetak Nota ${nota.kodeNota}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih format cetak untuk nota penerimaan ini:")
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printA4NotaDocument(
                                context = context,
                                nota = nota,
                                logs = logs,
                                companyAddress = companyAddress.ifBlank { "PT Pijar Sukma — Karanganyar" }
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("penerimaan_detail_print_a4_button")
                    ) {
                        Text("Arsip A4 (PDF)")
                    }
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printThermalViaSystem(
                                context = context,
                                nota = nota,
                                logs = logs,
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
                            AppHelpers.printThermalViaSystem(
                                context = context,
                                nota = nota,
                                logs = logs,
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
            docCode = nota.kodeNota,
            docType = "nota penerimaan",
            onDismiss = { showLockedDeleteWarning = false },
            testTagPrefix = "penerimaan_locked_delete_warning"
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Nota ${nota.kodeNota}?") },
            text = {
                val deleteMessage = if (nota.serverId != null && nota.serverId > 0L) {
                    "Nota ${nota.kodeNota} di produksi.kayu_masuk dan ${logs.size} batang detail terkait di produksi.kayu_log (id_masuk = ${nota.serverId}) akan dihapus dari server dan perangkat. Lanjutkan?"
                } else {
                    "Nota lokal ${nota.kodeNota} beserta ${logs.size} batang detail kayu log akan dihapus dari perangkat. Lanjutkan?"
                }
                Text(deleteMessage)
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onConfirmDelete(nota)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.systemRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("penerimaan_delete_confirm_button")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("penerimaan_delete_cancel_button")
                ) {
                    Text("Batal")
                }
            }
        )
    }
}

@Composable
private fun PenerimaanDetailMetaRow(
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

@Composable
private fun PenerimaanKayuDetailTableHeader(compact: Boolean) {
    val bg = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val fg = MaterialTheme.colorScheme.onSurfaceVariant
    val labelStyle = MaterialTheme.typography.labelSmall
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 6.dp, vertical = if (compact) 4.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("KODE", Modifier.weight(1.25f), style = labelStyle, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        Text("D", Modifier.weight(0.65f), style = labelStyle, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = fg, maxLines = 1)
        Text("P", Modifier.weight(0.7f), style = labelStyle, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = fg, maxLines = 1)
        Text("CBM", Modifier.weight(0.75f), style = labelStyle, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = fg, maxLines = 1)
        Text(if (compact) "TIPE" else "TIPE LOG", Modifier.weight(0.85f), style = labelStyle, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = fg, maxLines = 1)
        Text(if (compact) "KAYU" else "JENIS KAYU", Modifier.weight(1.1f), style = labelStyle, fontWeight = FontWeight.Bold, color = fg, maxLines = 1)
        Text("HARGA", Modifier.weight(1.15f), style = labelStyle, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = fg, maxLines = 1)
    }
}

@Composable
private fun PenerimaanKayuDetailTableRow(
    log: KayuLogEntity,
    rowBg: androidx.compose.ui.graphics.Color,
    compact: Boolean
) {
    val ext = LocalKayuColors.current
    val textSize = if (compact) MaterialTheme.typography.labelSmall.fontSize else MaterialTheme.typography.bodySmall.fontSize
    val style = TabularNumberStyle.copy(fontSize = textSize)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(rowBg)
            .padding(horizontal = 6.dp, vertical = if (compact) 4.dp else 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = log.kodeLog.ifBlank { "-" },
            modifier = Modifier.weight(1.25f),
            style = style.copy(fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = AppHelpers.formatDecimalId(log.diameter, 0),
            modifier = Modifier.weight(0.65f),
            style = style,
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = AppHelpers.formatDecimalId(log.panjang, 0),
            modifier = Modifier.weight(0.7f),
            style = style,
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = AppHelpers.formatCbmId(log.cbmLog),
            modifier = Modifier.weight(0.75f),
            style = style.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.primary,
            maxLines = 1
        )
        Text(
            text = log.tipeLog.ifBlank { "-" },
            modifier = Modifier.weight(0.85f),
            style = style,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1
        )
        Text(
            text = log.kayu.ifBlank { "-" },
            modifier = Modifier.weight(1.1f),
            style = style,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = AppHelpers.formatIntId(log.rpBeli.roundToLong().toInt()),
            modifier = Modifier.weight(1.15f),
            style = style,
            textAlign = TextAlign.End,
            color = ext.teakAmber,
            maxLines = 1
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview HAS Penerimaan Kayu Log",
    showBackground = true
)
@Composable
private fun HasTimberGridPreview() {
    val nota = KayuMasukEntity(
        localId = 1L,
        kodeNota = "TK26095-0001",
        tgl = "2026-12-02",
        weekNumber = 49,
        hariLabel = "02/12 Rabu",
        wulanLabel = "Desember 2026",
        idSup = 2012000000091L,
        namaSup = "Barokah 095",
        kodeSup3Digit = "095",
        lokasi = "KECAPI",
        gudang = "KARANG ANYAR",
        asal = "Jepara",
        adminTeli = "Budi Teli",
        jmlPcs = 1,
        totalCbm = 0.118,
        totalRp = 155000.0,
        syncStatus = SyncStatus.READY_TO_SYNC
    )
    val log = KayuLogEntity(
        localId = 1L,
        notaLocalId = 1L,
        kodeLog = "Y0001",
        nomerBarcode = "2600000000018",
        kayu = "Bayur",
        tipeLog = "A5",
        panjang = 260.0,
        diameter = 24.0,
        cbmLog = 0.118,
        rpBeli = 155000.0
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        HasTimberGrid(
            monthTitle = "Desember 2026",
            notasWithLogs = listOf(NotaWithLogs(nota, listOf(log))),
            onNotaClick = {}
        )
    }
}
