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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanKayuLogDetailEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.PenjualanWithKayuLogs
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import kotlin.math.roundToLong

/**
 * Implementasi HAS-Grid khusus modul Penjualan Kayu Log (`produksi.kayu_jual` + `produksi.kayu_log`):
 * - Level 0 Title: PENJUALAN KAYU LOG BULAN <PERIODE>
 * - Level 1 Group: WEEK %W (descending)
 * - Level 2 Group: HARI / TANGGAL (descending)
 * - Level 3 Card: Ringkasan master nota + total batang/CBM/Rp + rekap tipe log.
 *   Seluruh baris detail ditampilkan dalam `PenjualanKayuDetailDialog` saat kartu diketuk.
 */
@Composable
fun HasPenjualanKayuGrid(
    monthTitle: String,
    moduleTitle: String,
    bundles: List<PenjualanWithKayuLogs>,
    onBundleClick: (PenjualanWithKayuLogs) -> Unit,
    modifier: Modifier = Modifier
) {
    val groupedByWeek = remember(bundles) {
        bundles
            .sortedWith(
                compareByDescending<PenjualanWithKayuLogs> { it.master.tanggal }
                    .thenByDescending { it.master.kodeDokumen }
            )
            .groupBy { AppHelpers.deriveDateGrouping(it.master.tanggal).weekNumber }
            .toSortedMap(compareByDescending { it })
    }

    val totalCbm = remember(bundles) {
        AppHelpers.sumCbmRoundUp2(
            bundles.map { b ->
                if (b.logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(b.logs.map { it.cbmLog }) else b.master.jumlah
            }
        )
    }
    val totalRp = remember(bundles) {
        bundles.sumOf { b ->
            if (b.logs.isNotEmpty()) b.logs.sumOf { it.rpJual } else b.master.nilaiRp
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val isWide = maxWidth >= 680.dp

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("penjualan_list"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item(key = "penjualan_grid_title") {
                HasGridTitleBanner(
                    title = "${moduleTitle.uppercase()} BULAN ${monthTitle.uppercase()}",
                    subtitle = "${bundles.size} Nota • ${AppHelpers.formatCbmId(totalCbm)} m³ • ${AppHelpers.formatRupiahId(totalRp)}"
                )
            }

            if (groupedByWeek.isEmpty()) {
                item(key = "empty_penjualan_grid") {
                    HasGridEmptyCard(
                        title = "Belum ada catatan $moduleTitle",
                        subtitle = "Tekan Muat Ulang untuk menyinkronkan dari server atau Tambah untuk membuat catatan baru."
                    )
                }
            } else {
                groupedByWeek.forEach { (weekNum, bundlesInWeek) ->
                    val weekPcs = bundlesInWeek.sumOf { it.logs.size }
                    val weekCbm = AppHelpers.sumCbmRoundUp2(
                        bundlesInWeek.map { b ->
                            if (b.logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(b.logs.map { it.cbmLog }) else b.master.jumlah
                        }
                    )
                    item(key = "penjualan_week_$weekNum") {
                        HasGridWeekHeader(
                            weekNumber = weekNum,
                            rightSummary = "${AppHelpers.formatIntId(weekPcs)} Pcs  |  ${AppHelpers.formatCbmId(weekCbm)} m³"
                        )
                    }

                    val byDay = bundlesInWeek
                        .groupBy {
                            val info = AppHelpers.deriveDateGrouping(it.master.tanggal)
                            it.master.tanggal to info.hariLabel
                        }
                        .toSortedMap(compareByDescending { it.first })

                    byDay.forEach { (dayKey, bundlesInDay) ->
                        item(key = "penjualan_day_${weekNum}_${dayKey.first}") {
                            HasPenjualanDayCombinedSection(
                                hariLabel = dayKey.second,
                                bundlesInDay = bundlesInDay,
                                isWide = isWide,
                                onBundleClick = onBundleClick
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HasPenjualanDayCombinedSection(
    hariLabel: String,
    bundlesInDay: List<PenjualanWithKayuLogs>,
    isWide: Boolean,
    onBundleClick: (PenjualanWithKayuLogs) -> Unit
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
                        text = "${bundlesInDay.size} Nota",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    bundlesInDay.forEachIndexed { idx, bundle ->
                        if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                        PenjualanKayuMasterCard(
                            bundle = bundle,
                            onClick = { onBundleClick(bundle) }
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
                        text = "${bundlesInDay.size} Nota",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                bundlesInDay.forEachIndexed { idx, bundle ->
                    if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                    PenjualanKayuMasterCard(
                        bundle = bundle,
                        onClick = { onBundleClick(bundle) }
                    )
                }
            }
        }
    }
}

/**
 * Blok Master ringkas Penjualan Kayu Log dalam HAS-Grid:
 * hanya menampilkan data master, total batang/CBM/Rp, dan ringkasan tipe log.
 */
@Composable
fun PenjualanKayuMasterCard(
    bundle: PenjualanWithKayuLogs,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    val master = bundle.master
    val logs = bundle.logs
    val totalCbm = remember(logs, master.jumlah) {
        if (logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog }) else AppHelpers.roundUpCbm2(master.jumlah)
    }
    val totalRp = remember(logs, master.nilaiRp) {
        if (logs.isNotEmpty()) logs.sumOf { it.rpJual } else master.nilaiRp
    }
    val tipeSummary = remember(logs) { AppHelpers.buildPenjualanKayuTipeSummary(logs) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("penjualan_kayu_card_${master.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = master.kodeDokumen,
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    NotaSyncBadge(status = master.syncStatus)
                }
                Spacer(modifier = Modifier.height(3.dp))
                val gudangPart = if (master.gudang.isNotBlank()) " • ${master.gudang}" else ""
                val adminPart = if (master.operatorNama.isNotBlank()) " • Teli: ${master.operatorNama}" else ""
                Text(
                    text = "${master.pembeli}$gudangPart$adminPart",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Tgl ${AppHelpers.formatDateSlashId(master.tanggal)}" +
                        (if (master.lokasiGraji.isNotBlank()) " • Graji: ${master.lokasiGraji}" else ""),
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${AppHelpers.formatIntId(logs.size)} Pcs • ${AppHelpers.formatCbmId(totalCbm)} m³",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = AppHelpers.formatRupiahId(totalRp),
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
                    contentDescription = "Lihat detail nota",
                    tint = ext.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Dialog Master + Detail Penjualan Kayu Log saat pengguna mengetuk nota di `HasPenjualanKayuGrid`,
 * lengkap dengan header adaptif, ringkasan tipe log, tabel detail zebra penuh,
 * tombol `Print` (A4 PDF), dan tombol `Hapus` (`produksi.kayu_jual` + reset `id_jual = 0`).
 */
@Composable
fun PenjualanKayuDetailDialog(
    initialBundle: PenjualanWithKayuLogs,
    companyAddress: String,
    onLoadDetails: suspend (PenjualanEntity) -> List<PenjualanKayuLogDetailEntity>,
    onEditClick: (Long) -> Unit = {},
    onConfirmDelete: (PenjualanEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current
    val master = initialBundle.master
    val isLocked = master.syncStatus == SyncStatus.SYNCED_LOCKED

    var loadedLogs by remember(master.localId, master.serverId, initialBundle.logs) {
        mutableStateOf(initialBundle.logs)
    }
    var isLoadingDetails by remember(master.localId, master.serverId) { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLockedDeleteWarning by remember { mutableStateOf(false) }

    LaunchedEffect(master.localId, master.serverId) {
        if (master.serverId != null && master.serverId > 0L) {
            isLoadingDetails = true
            val fetched = runCatching { onLoadDetails(master) }.getOrDefault(emptyList())
            if (fetched.isNotEmpty()) {
                loadedLogs = fetched
            }
            isLoadingDetails = false
        }
    }

    val totalCbm = remember(loadedLogs, master.jumlah) {
        if (loadedLogs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(loadedLogs.map { it.cbmLog }) else AppHelpers.roundUpCbm2(master.jumlah)
    }
    val totalRp = remember(loadedLogs, master.nilaiRp) {
        if (loadedLogs.isNotEmpty()) loadedLogs.sumOf { it.rpJual } else master.nilaiRp
    }
    val tipeSummary = remember(loadedLogs) { AppHelpers.buildPenjualanKayuTipeSummary(loadedLogs) }
    val tglNotaSlash = remember(master.tanggal) { AppHelpers.formatDateSlashId(master.tanggal) }
    val tglGrajiSlash = remember(master.tglGraji) {
        if (master.tglGraji.isNotBlank()) AppHelpers.formatDateSlashId(master.tglGraji) else "-"
    }
    val gudangChip = remember(master.gudang) {
        "KAYU LOG - ${master.gudang.ifBlank { "KARANG ANYAR" }.uppercase()}"
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 18.dp)
                .widthIn(max = 880.dp)
                .testTag("penjualan_kayu_detail_dialog"),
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
                                    text = gudangChip,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    maxLines = 1
                                )
                            }
                            Text(
                                text = "PENJUALAN KAYU LOG KEPADA ${master.pembeli.uppercase()} TGL $tglNotaSlash",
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
                                    text = "PENJUALAN KAYU LOG KEPADA ${master.pembeli.uppercase()} TGL $tglNotaSlash",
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
                                .testTag("penjualan_detail_close_icon")
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = "Tutup detail penjualan",
                                tint = MaterialTheme.colorScheme.onPrimary
                            )
                        }
                    }
                }

                if (isLoadingDetails) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                            PenjualanDetailMetaRow(label = "Tanggal Nota", value = tglNotaSlash)
                            PenjualanDetailMetaRow(label = "Tanggal Graji", value = tglGrajiSlash)
                            PenjualanDetailMetaRow(label = "Lokasi Graji", value = master.lokasiGraji.ifBlank { "-" })
                            PenjualanDetailMetaRow(label = "Pembeli", value = master.pembeli.ifBlank { "-" })
                            PenjualanDetailMetaRow(
                                label = "Total Log",
                                value = "${AppHelpers.formatCbmId(totalCbm)} m³  •  ${AppHelpers.formatRupiahId(totalRp)}",
                                highlight = true
                            )
                        }

                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = master.kodeDokumen,
                                style = TabularNumberStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = MaterialTheme.typography.titleLarge.fontSize
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1
                            )
                            OutlinedButton(
                                onClick = {
                                    AppHelpers.printA4PenjualanKayuDocument(
                                        context = context,
                                        master = master,
                                        logs = loadedLogs,
                                        companyAddress = companyAddress
                                    )
                                },
                                border = BorderStroke(1.dp, ext.systemGreen.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 112.dp)
                                    .testTag("penjualan_detail_print_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Print,
                                    contentDescription = "Cetak Nota Penjualan Kayu Log",
                                    tint = ext.systemGreen,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Print", color = ext.systemGreen, fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = { onEditClick(master.localId) },
                                border = BorderStroke(1.dp, ext.systemBlue.copy(alpha = 0.6f)),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .widthIn(min = 112.dp)
                                    .testTag("penjualan_detail_edit_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Edit,
                                    contentDescription = "Edit Nota Penjualan Kayu Log",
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
                                    .testTag("penjualan_detail_delete_button")
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus Nota Penjualan Kayu Log",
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
                            text = "${loadedLogs.size} Batang Log",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary
                        )
                        Text(
                            text = "Admin Teli: ${master.operatorNama.ifBlank { "-" }}",
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.textSecondary
                        )
                    }

                    if (loadedLogs.isEmpty() && !isLoadingDetails) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Belum ada detail batang kayu log terkait (id_jual = ${master.serverId ?: 0}).",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    } else {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("penjualan_detail_table")
                        ) {
                            val isCompactTable = maxWidth < 520.dp
                            Column(modifier = Modifier.fillMaxWidth()) {
                                PenjualanKayuDetailTableHeader(compact = isCompactTable)
                                loadedLogs.forEachIndexed { idx, log ->
                                    val rowBg = if (idx % 2 == 0) ext.zebraEven else ext.zebraOdd
                                    PenjualanKayuDetailTableRow(log = log, rowBg = rowBg, compact = isCompactTable)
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
                            .testTag("penjualan_detail_close_button")
                    ) {
                        Text("Tutup")
                    }
                }
            }
        }
    }

    if (showLockedDeleteWarning) {
        LockedDocumentDeleteWarningDialog(
            docCode = master.kodeDokumen,
            docType = "nota penjualan",
            onDismiss = { showLockedDeleteWarning = false },
            testTagPrefix = "penjualan_locked_delete_warning"
        )
    }

    if (showDeleteConfirm) {
        PenjualanKayuDeleteConfirmDialog(
            master = master,
            logCount = loadedLogs.size,
            onConfirm = {
                showDeleteConfirm = false
                onConfirmDelete(master)
            },
            onDismiss = { showDeleteConfirm = false }
        )
    }
}

@Composable
private fun PenjualanDetailMetaRow(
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
private fun PenjualanKayuDetailTableHeader(compact: Boolean) {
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
private fun PenjualanKayuDetailTableRow(
    log: PenjualanKayuLogDetailEntity,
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
            text = AppHelpers.formatIntId(log.rpJual.roundToLong().toInt()),
            modifier = Modifier.weight(1.15f),
            style = style,
            textAlign = TextAlign.End,
            color = ext.teakAmber,
            maxLines = 1
        )
    }
}

@Composable
fun PenjualanKayuDeleteConfirmDialog(
    master: PenjualanEntity,
    logCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text("Hapus Nota ${master.kodeDokumen}?")
        },
        text = {
            Text(
                "Data master penjualan di produksi.kayu_jual akan dihapus dan $logCount kayu log terkait di produksi.kayu_log akan dikembalikan (id_jual = 0). Lanjutkan?"
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = ext.systemRed),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("penjualan_delete_confirm_button")
            ) {
                Text("Ya, Hapus")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("penjualan_delete_cancel_button")
            ) {
                Text("Batal")
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview HAS Penjualan Kayu Log",
    showBackground = true
)
@Composable
private fun HasPenjualanKayuGridPreview() {
    val master = PenjualanEntity(
        localId = 1L,
        serverId = null,
        jenisPenjualan = "PENJUALAN_KAYU",
        kodeDokumen = "BK-26-336",
        tanggal = "2026-12-10",
        pembeli = "Edy Purwanto 330",
        spesifikasi = "2 A3 0.30 m³ | 1 A4 0.34 m³",
        jumlah = 0.64,
        satuan = "m³",
        nilaiRp = 1_058_000.0,
        operatorNama = "Frendy",
        tglGraji = "2026-12-10",
        lokasiGraji = "Kecapi",
        gudang = "KARANG ANYAR",
        idPeng = 330L
    )
    val logs = listOf(
        PenjualanKayuLogDetailEntity(
            localId = 1L,
            penjualanLocalId = 1L,
            kodeLog = "Z1940",
            diameter = 33.0,
            panjang = 150.0,
            cbmLog = 0.13,
            tipeLog = "A3",
            kayu = "STANDART",
            rpJual = 208_000.0
        ),
        PenjualanKayuLogDetailEntity(
            localId = 2L,
            penjualanLocalId = 1L,
            kodeLog = "Z1941",
            diameter = 31.0,
            panjang = 200.0,
            cbmLog = 0.17,
            tipeLog = "A3",
            kayu = "STANDART",
            rpJual = 272_000.0
        ),
        PenjualanKayuLogDetailEntity(
            localId = 3L,
            penjualanLocalId = 1L,
            kodeLog = "Z2063",
            diameter = 45.0,
            panjang = 200.0,
            cbmLog = 0.34,
            tipeLog = "A4",
            kayu = "STANDART",
            rpJual = 578_000.0
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        HasPenjualanKayuGrid(
            monthTitle = "Desember 2026",
            moduleTitle = "Penjualan Kayu Log",
            bundles = listOf(PenjualanWithKayuLogs(master = master, logs = logs)),
            onBundleClick = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Detail Penjualan Kayu Log",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun PenjualanKayuDetailDialogPreview() {
    val master = PenjualanEntity(
        localId = 1L,
        serverId = null,
        jenisPenjualan = "PENJUALAN_KAYU",
        kodeDokumen = "BK-26-336",
        tanggal = "2026-12-10",
        pembeli = "Edy Purwanto 330",
        spesifikasi = "2 A3 0.30 m³ | 1 A4 0.34 m³",
        jumlah = 0.64,
        satuan = "m³",
        nilaiRp = 1_058_000.0,
        operatorNama = "Frendy",
        tglGraji = "2026-12-10",
        lokasiGraji = "Kecapi",
        gudang = "KARANG ANYAR",
        idPeng = 330L
    )
    val logs = listOf(
        PenjualanKayuLogDetailEntity(
            localId = 1L,
            penjualanLocalId = 1L,
            kodeLog = "Z1940",
            diameter = 33.0,
            panjang = 150.0,
            cbmLog = 0.13,
            tipeLog = "A3",
            kayu = "STANDART",
            rpJual = 208_000.0
        ),
        PenjualanKayuLogDetailEntity(
            localId = 2L,
            penjualanLocalId = 1L,
            kodeLog = "Z2063",
            diameter = 45.0,
            panjang = 200.0,
            cbmLog = 0.34,
            tipeLog = "A4",
            kayu = "STANDART",
            rpJual = 578_000.0
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        PenjualanKayuDetailDialog(
            initialBundle = PenjualanWithKayuLogs(master = master, logs = logs),
            companyAddress = "Jl. Karanganyar, Jepara",
            onLoadDetails = { logs },
            onConfirmDelete = {},
            onDismiss = {}
        )
    }
}

