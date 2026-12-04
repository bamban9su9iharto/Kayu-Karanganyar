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
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.SyncStatus
import com.example.data.repository.PapanPaletWithItems
import com.example.helpers.AppHelpers
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Implementasi HAS-Grid untuk modul Penerimaan Papan (`Papan Basah`, `Papan Kering`, `Papan Siap Pakai`):
 * - Level 0 Title: DAFTAR <TIPE PAPAN> BULAN <PERIODE>
 * - Level 1 Group: WEEK <wk> (descending)
 * - Level 2 Group: HARI / TANGGAL (descending)
 * - Level 3 Group: Palet / Oven (`kode`, `admin`, `jmlPcs`, `totalCbm`) + sub-group jenis `kayu`
 * - Level 4 Rows: Detail papan zebra-striped (`kode_papan`, `ukuran`, `LA/LB`, `TA/TB`, `cbm`, `harga`)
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
                        text = "${paletsInDay.size} $unitNoun",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                paletsInDay.forEachIndexed { idx, item ->
                    if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                    HasPapanPaletBlock(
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
private fun HasPapanPaletBlock(
    entry: PapanPaletWithItems,
    isWide: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val palet = entry.palet
    val itemsByKayu = remember(entry.items) {
        entry.items.groupBy { it.kayu.ifBlank { "Papan" } }
    }
    val totalHargaRp = remember(entry.items) {
        entry.items.sumOf { it.hargaRibuan * 1000.0 }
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
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = palet.kode,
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
                    text = "Admin: ${palet.admin.ifBlank { "-" }} • ${palet.tglDisplay} • ${palet.bulan.ifBlank { "PAPAN" }}",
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

            var rowIdx = 0
            itemsByKayu.forEach { (jenisKayu, items) ->
                Text(
                    text = jenisKayu.uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp, bottom = 2.dp)
                )
                items.forEach { item ->
                    val bg = if (rowIdx % 2 == 0) ext.zebraEven else ext.zebraOdd
                    rowIdx++
                    HasPapanZebraRow(item = item, bg = bg, showPriceColumn = isWide)
                }
            }
        }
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
            text = "${formatPapanDimCompact(item.la)}/${formatPapanDimCompact(item.lb)}",
            modifier = Modifier.weight(0.7f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.textSecondary
        )
        Text(
            text = "${formatPapanDimCompact(item.ta)}/${formatPapanDimCompact(item.tb)}",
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
