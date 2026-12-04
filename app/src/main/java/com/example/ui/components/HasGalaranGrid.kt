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
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.GalaranPaletWithItems
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Implementasi HAS-Grid untuk modul Penerimaan Galaran (`produksi.papan_graji` + `papan_palet` + `sepekan`):
 * - Level 0 Title: DAFTAR GALARAN BULAN <PERIODE>
 * - Level 1 Group: WEEK <wk> (descending)
 * - Level 2 Group: HARI / TANGGAL PALET (descending)
 * - Level 3 Group: Palet (`kodePalet`, `admin`, `jmlPcs`, `totalCbm`)
 * - Level 4 Rows: Detail galaran zebra-striped (`kode_papan`, `ukuran`, `LA/LB`, `TA/TB`, `cbm`, `harga`)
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
                            isWide = true,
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
                        isWide = false,
                        onClick = { onPaletClick(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HasGalaranPaletBlock(
    entry: GalaranPaletWithItems,
    isWide: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val palet = entry.palet
    val totalHargaRp = remember(entry.items) {
        entry.items.sumOf { it.hargaRibuan * 1000.0 }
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = palet.kodePalet,
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    NotaSyncBadge(status = palet.syncStatus)
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Admin: ${palet.admin.ifBlank { "-" }} • ${palet.tglPalet} • ${palet.bulan.ifBlank { "GALARAN" }}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${AppHelpers.formatIntId(palet.jmlPcs)} Pcs • ${AppHelpers.formatDecimalId(palet.totalCbm, 3)} m³",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (totalHargaRp > 0.0) {
                    Text(
                        text = AppHelpers.formatRupiahId(totalHargaRp),
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                        color = ext.teakAmber
                    )
                }
            }
        }

        if (entry.items.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("KODE", Modifier.weight(1.1f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("UKURAN", Modifier.weight(1.3f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("LA/LB", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("TA/TB", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("CBM", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isWide) {
                    Text("HARGA", Modifier.weight(0.8f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            entry.items.forEachIndexed { rowIdx, item ->
                val bg = if (rowIdx % 2 == 0) ext.zebraEven else ext.zebraOdd
                HasGalaranZebraRow(item = item, bg = bg, showPriceColumn = isWide)
            }
        }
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
            .padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = item.kodePapan,
            modifier = Modifier.weight(1.1f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = item.ukuran.ifBlank { "-" },
            modifier = Modifier.weight(1.3f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = "${formatDimCompact(item.la)}/${formatDimCompact(item.lb)}",
            modifier = Modifier.weight(0.7f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.textSecondary
        )
        Text(
            text = "${formatDimCompact(item.ta)}/${formatDimCompact(item.tb)}",
            modifier = Modifier.weight(0.7f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.textSecondary
        )
        Text(
            text = AppHelpers.formatDecimalId(item.cbm, 3),
            modifier = Modifier.weight(0.7f),
            style = TabularNumberStyle.copy(
                fontWeight = FontWeight.SemiBold,
                fontSize = MaterialTheme.typography.bodyMedium.fontSize
            ),
            textAlign = TextAlign.End,
            color = MaterialTheme.colorScheme.primary
        )
        if (showPriceColumn) {
            Text(
                text = "${AppHelpers.formatIntId(item.hargaRibuan.toInt())}k",
                modifier = Modifier.weight(0.8f),
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodyMedium.fontSize),
                textAlign = TextAlign.End,
                color = ext.teakAmber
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
