package com.example.ui.components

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KayuLogEntity
import com.example.data.repository.NotaWithLogs
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Implementasi metode Hierarchical Adaptive Split-Grid (HAS-Grid):
 * - Level 0 Title: DAFTAR KAYU BULAN %M %Y
 * - Level 1 Group (Combine Row): WEEK %W (descending)
 * - Level 2 Group (Combine Row): HARI / TANGGAL (descending)
 * - Level 3 Group: Nota & Sub-group JENIS KAYU (Bayur / Mahoni / Jati)
 * - Level 4 Rows: Zebra-striped detail batang log dengan angka tabular JetBrains Mono
 *   serta adaptasi ergonomis antara layar Portrait (padat & ringkas) dan Landscape (split-table lebar).
 */
@Composable
fun HasTimberGrid(
    monthTitle: String,
    notasWithLogs: List<NotaWithLogs>,
    onNotaClick: (Long) -> Unit,
    kayuTypeLabel: String? = null,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current

    // Grouping murni di level UI grid (urutan descending dari week -> tgl -> nota)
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
            // Level 0 Title
            item(key = "grid_title") {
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
                            val titlePrefix = when {
                                kayuTypeLabel.isNullOrBlank() -> "DAFTAR KAYU"
                                kayuTypeLabel.trim().startsWith("Kayu", ignoreCase = true) ->
                                    "DAFTAR ${kayuTypeLabel.trim().uppercase()}"
                                else -> "DAFTAR KAYU ${kayuTypeLabel.trim().uppercase()}"
                            }
                            Text(
                                text = "$titlePrefix BULAN ${monthTitle.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            val totalPcs = notasWithLogs.sumOf { it.nota.jmlPcs }
                            val totalCbm = notasWithLogs.sumOf { it.nota.totalCbm }
                            Text(
                                text = "${notasWithLogs.size} Nota • ${AppHelpers.formatIntId(totalPcs)} Pcs • ${AppHelpers.formatDecimalId(totalCbm, 3)} m³",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }
                }
            }

            if (groupedByWeek.isEmpty()) {
                item(key = "empty_grid") {
                    AppleSectionCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Belum ada data kayu log pada periode ini",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Tekan +Penerimaan untuk mencatat nota teli kayu baru.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary
                            )
                        }
                    }
                }
            } else {
                groupedByWeek.forEach { (weekNum, notasInWeek) ->
                    val weekPcs = notasInWeek.sumOf { it.nota.jmlPcs }
                    val weekCbm = notasInWeek.sumOf { it.nota.totalCbm }

                    // Level 1: Combined WEEK Group Header
                    item(key = "week_$weekNum") {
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

                    // Level 2: Combined HARI / TANGGAL Group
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
            // Mode Landscape / Tablet: Combine kolom Hari di sisi kiri + daftar nota & log di kanan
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
                        HasNotaBlock(item = item, isWide = true, onClick = { onNotaClick(item.nota.localId) })
                    }
                }
            }
        } else {
            // Mode Portrait: Header Hari tergabung di atas kartu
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
                    HasNotaBlock(item = item, isWide = false, onClick = { onNotaClick(item.nota.localId) })
                }
            }
        }
    }
}

@Composable
private fun HasNotaBlock(
    item: NotaWithLogs,
    isWide: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val nota = item.nota
    val logsByKayu = remember(item.logs) { item.logs.groupBy { it.kayu.ifBlank { "Bayur" } } }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("nota_card_${nota.localId}")
    ) {
        // Header Nota Master
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = nota.kodeNota,
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    NotaSyncBadge(status = nota.syncStatus)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${nota.namaSup.ifBlank { "Supplier belum dipilih" }} • ${nota.gudang} • Teli: ${nota.adminTeli.ifBlank { "-" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${AppHelpers.formatIntId(nota.jmlPcs)} Pcs • ${AppHelpers.formatDecimalId(nota.totalCbm, 3)} m³",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = AppHelpers.formatRupiahId(nota.totalRp),
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                    color = ext.teakAmber
                )
            }
        }

        if (item.logs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            // Header Kolom Detail
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("KAYU / KODE", Modifier.weight(1.4f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("TIPE", Modifier.weight(0.6f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("P", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("D", Modifier.weight(0.8f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("CBM", Modifier.weight(0.8f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isWide) {
                    Text("HARGA", Modifier.weight(1.1f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Level 3 Sub-group Jenis Kayu + Level 4 Zebra Rows
            var rowIdx = 0
            logsByKayu.forEach { (jenisKayu, logs) ->
                Text(
                    text = jenisKayu.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 2.dp)
                )
                logs.forEach { log ->
                    val bg = if (rowIdx % 2 == 0) ext.zebraEven else ext.zebraOdd
                    rowIdx++
                    HasLogZebraRow(log = log, bg = bg, showPriceColumn = isWide)
                }
            }
        }
    }
}

@Composable
private fun HasLogZebraRow(
    log: KayuLogEntity,
    bg: androidx.compose.ui.graphics.Color,
    showPriceColumn: Boolean
) {
    val ext = LocalKayuColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = log.kodeLog,
            modifier = Modifier.weight(1.4f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = log.tipeLog,
            modifier = Modifier.weight(0.6f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = AppHelpers.formatDecimalId(log.panjang, 2),
            modifier = Modifier.weight(0.7f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = AppHelpers.formatDecimalId(log.diameter, 2),
            modifier = Modifier.weight(0.8f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = AppHelpers.formatDecimalId(log.cbmLog, 3),
            modifier = Modifier.weight(0.8f),
            style = TabularNumberStyle.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = MaterialTheme.typography.bodyMedium.fontSize
            ),
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.primary
        )
        if (showPriceColumn) {
            Text(
                text = AppHelpers.formatRupiahId(log.rpBeli),
                modifier = Modifier.weight(1.1f),
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                textAlign = TextAlign.End,
                color = ext.teakAmber
            )
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview HAS Timber Grid",
    showBackground = true
)
@Composable
private fun HasTimberGridPreview() {
    val nota = com.example.data.local.KayuMasukEntity(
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
        syncStatus = com.example.data.local.SyncStatus.READY_TO_SYNC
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

