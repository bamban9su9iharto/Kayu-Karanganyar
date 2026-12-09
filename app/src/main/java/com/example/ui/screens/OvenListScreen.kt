package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.OvenDetailEntity
import com.example.data.local.OvenMasterEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.OvenWithDetails
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.KayuTopBar
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Layar Daftar Oven Kayu (`produksi.papan_oven` + `produksi.papan_graji`):
 * Menggunakan tampilan HAS-Grid setara `PenerimaanListScreen` dengan filter periode `Sepekan`,
 * tanpa filter tab di bagian atas, serta dialog rincian padat saat kartu oven diketuk.
 */
@Composable
fun OvenListScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    ovenItems: List<OvenWithDetails>,
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    val ext = LocalKayuColors.current
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var activeDetailBundle by remember { mutableStateOf<OvenWithDetails?>(null) }

    val monthLabel = selectedPeriod?.wulan ?: "Periode Aktif"

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Oven Kayu",
            subtitle = "Daftar Papan Oven • PT Pijar Sukma",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick,
            onConnectionClick = onRefresh
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
        ) {
            if (isRefreshing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val isWide = maxWidth >= 680.dp

            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SepekanPeriodComboBox(
                        selectedPeriod = selectedPeriod,
                        periods = periods,
                        expanded = periodMenuExpanded,
                        onExpandedChange = { periodMenuExpanded = it },
                        onSelectPeriod = onSelectPeriod,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("oven_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data oven kayu")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HasOvenGrid(
                    monthTitle = monthLabel,
                    ovenItems = ovenItems,
                    isWide = isWide,
                    onOvenClick = { activeDetailBundle = it },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    activeDetailBundle?.let { bundle ->
        OvenDetailDialog(
            bundle = bundle,
            onDismiss = { activeDetailBundle = null }
        )
    }
}

private fun resolvedOvenPcs(bundle: OvenWithDetails): Int {
    val distinctPalets = bundle.details.map { it.idPalet }.filter { it > 0L }.distinct().size
    return when {
        distinctPalets > 1 -> bundle.details.size
        bundle.master.jml > 0.0 -> bundle.master.jml.toInt()
        else -> bundle.details.size
    }
}

private fun resolvedOvenCbm(bundle: OvenWithDetails): Double {
    val distinctPalets = bundle.details.map { it.idPalet }.filter { it > 0L }.distinct().size
    val detailSum = bundle.details.sumOf { it.volum }
    return when {
        distinctPalets > 1 && detailSum > 0.0 -> detailSum
        bundle.master.cbm > 0.0 -> bundle.master.cbm
        else -> detailSum
    }
}

private fun resolvedOvenHarga(bundle: OvenWithDetails): Double {
    return if (bundle.master.hargaTotal > 0.0) {
        bundle.master.hargaTotal
    } else {
        bundle.details.sumOf { it.harga }
    }
}

@Composable
private fun HasOvenGrid(
    monthTitle: String,
    ovenItems: List<OvenWithDetails>,
    isWide: Boolean,
    onOvenClick: (OvenWithDetails) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current

    val groupedByWeek = remember(ovenItems) {
        ovenItems
            .sortedWith(
                compareByDescending<OvenWithDetails> { it.master.tgl }
                    .thenByDescending { it.master.uNota }
                    .thenBy { it.master.uItem }
            )
            .groupBy { it.master.weekNumber }
            .toSortedMap(compareByDescending { it })
    }

    val totalPcsAll = remember(ovenItems) { ovenItems.sumOf { resolvedOvenPcs(it) } }
    val totalCbmAll = remember(ovenItems) { ovenItems.sumOf { resolvedOvenCbm(it) } }
    val totalHargaAll = remember(ovenItems) { ovenItems.sumOf { resolvedOvenHarga(it) } }

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .testTag("has_oven_grid"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "oven_grid_title") {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "DAFTAR OVEN KAYU BULAN ${monthTitle.uppercase()}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${ovenItems.size} Oven • ${AppHelpers.formatIntId(totalPcsAll)} Pcs • ${AppHelpers.formatDecimalId(totalCbmAll, 3)} m³ • ${AppHelpers.formatRupiahId(totalHargaAll)}",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                        color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                    )
                }
            }
        }

        if (groupedByWeek.isEmpty()) {
            item(key = "empty_oven_grid") {
                AppleSectionCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Belum ada data oven kayu pada periode ini",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "Tekan Muat Ulang untuk menyinkronkan data dari server.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary
                        )
                    }
                }
            }
        } else {
            groupedByWeek.forEach { (weekNum, ovensInWeek) ->
                val weekPcs = ovensInWeek.sumOf { resolvedOvenPcs(it) }
                val weekCbm = ovensInWeek.sumOf { resolvedOvenCbm(it) }

                item(key = "oven_week_$weekNum") {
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

                val byDay = ovensInWeek.groupBy {
                    val label = it.master.hariLabel.ifBlank {
                        AppHelpers.deriveDateGrouping(it.master.tgl).hariLabel
                    }
                    it.master.tgl to label
                }.toSortedMap(compareByDescending { it.first })

                byDay.forEach { (dayKey, ovensInDay) ->
                    item(key = "oven_day_${weekNum}_${dayKey.first}") {
                        HasOvenDayCombinedSection(
                            hariLabel = dayKey.second,
                            ovensInDay = ovensInDay,
                            isWide = isWide,
                            onOvenClick = onOvenClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HasOvenDayCombinedSection(
    hariLabel: String,
    ovensInDay: List<OvenWithDetails>,
    isWide: Boolean,
    onOvenClick: (OvenWithDetails) -> Unit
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
                        .width(136.dp)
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
                        text = "${ovensInDay.size} Oven",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    ovensInDay.forEachIndexed { idx, entry ->
                        if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                        HasOvenMasterBlock(
                            entry = entry,
                            isWide = true,
                            onClick = { onOvenClick(entry) }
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
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "${ovensInDay.size} Oven",
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                        color = ext.textSecondary
                    )
                }
                ovensInDay.forEachIndexed { idx, entry ->
                    if (idx > 0) HorizontalDivider(color = ext.hairlineDivider)
                    HasOvenMasterBlock(
                        entry = entry,
                        isWide = false,
                        onClick = { onOvenClick(entry) }
                    )
                }
            }
        }
    }
}

@Composable
private fun HasOvenMasterBlock(
    entry: OvenWithDetails,
    isWide: Boolean,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val master = entry.master
    val pcsCount = resolvedOvenPcs(entry)
    val cbmTotal = resolvedOvenCbm(entry)
    val hargaTotal = resolvedOvenHarga(entry)
    val maxInlineRows = 12
    val visibleDetails = remember(entry.details) { entry.details.take(maxInlineRows) }
    val groupedByPaletAndKayu = remember(visibleDetails) {
        visibleDetails.groupBy { detail ->
            val paletLabel = detail.detailNota.ifBlank { master.detailNota }
            val kayuLabel = detail.kayu.ifBlank { "Papan" }
            paletLabel to kayuLabel
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(12.dp)
            .testTag("oven_card_${master.idOven}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = master.nota,
                        style = TabularNumberStyle.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = MaterialTheme.typography.titleMedium.fontSize
                        ),
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = master.uNota,
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.SemiBold
                            ),
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = master.ket.ifBlank { "OVEN ${master.nota} ${master.admin}".trim() },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (master.detailNota.isNotBlank()) {
                    Text(
                        text = master.detailNota,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${AppHelpers.formatIntId(pcsCount)} Pcs • ${AppHelpers.formatDecimalId(cbmTotal, 3)} m³",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (hargaTotal > 0.0) {
                    Text(
                        text = AppHelpers.formatRupiahId(hargaTotal),
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                        color = ext.teakAmber
                    )
                }
            }
        }

        if (visibleDetails.isNotEmpty()) {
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
                if (isWide) {
                    Text("LA/LB", Modifier.weight(0.75f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("TA/TB", Modifier.weight(0.75f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text("CBM", Modifier.weight(0.7f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("HARGA", Modifier.weight(0.95f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            var rowIdx = 0
            groupedByPaletAndKayu.forEach { (groupKey, groupRows) ->
                val (paletLabel, kayuLabel) = groupKey
                val subHeaderText = buildString {
                    append(kayuLabel.uppercase())
                    if (paletLabel.isNotBlank()) {
                        append(" • ")
                        append(paletLabel)
                    }
                }
                Text(
                    text = subHeaderText,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 8.dp, top = 5.dp, bottom = 2.dp)
                )
                groupRows.forEach { detail ->
                    val bg = if (rowIdx % 2 == 0) ext.zebraEven else ext.zebraOdd
                    rowIdx++
                    OvenZebraRow(detail = detail, bg = bg, isWide = isWide)
                }
            }

            if (entry.details.size > maxInlineRows) {
                Text(
                    text = "+${entry.details.size - maxInlineRows} baris detail lainnya (ketuk untuk rincian lengkap)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.padding(start = 8.dp, top = 6.dp)
                )
            }
        }
    }
}

@Composable
private fun OvenZebraRow(
    detail: OvenDetailEntity,
    bg: androidx.compose.ui.graphics.Color,
    isWide: Boolean
) {
    val ext = LocalKayuColors.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = detail.kodePapan.ifBlank { detail.kode.ifBlank { "-" } },
            modifier = Modifier.weight(1.1f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = detail.ukuran.ifBlank { "-" },
            modifier = Modifier.weight(1.3f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (isWide) {
            Text(
                text = "${AppHelpers.formatDecimalId(detail.la, 0)}/${AppHelpers.formatDecimalId(detail.lb, 0)}",
                modifier = Modifier.weight(0.75f),
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                textAlign = TextAlign.End
            )
            Text(
                text = "${AppHelpers.formatDecimalId(detail.ta, 1)}/${AppHelpers.formatDecimalId(detail.tb, 1)}",
                modifier = Modifier.weight(0.75f),
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                textAlign = TextAlign.End
            )
        }
        Text(
            text = AppHelpers.formatDecimalId(detail.volum, 3),
            modifier = Modifier.weight(0.7f),
            style = TabularNumberStyle.copy(
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = FontWeight.SemiBold
            ),
            textAlign = TextAlign.End,
            color = ext.systemGreen
        )
        Text(
            text = if (detail.harga > 0.0) AppHelpers.formatRupiahId(detail.harga) else "-",
            modifier = Modifier.weight(0.95f),
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
            textAlign = TextAlign.End,
            color = ext.teakAmber,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun OvenDetailDialog(
    bundle: OvenWithDetails,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    val master = bundle.master
    val pcsCount = resolvedOvenPcs(bundle)
    val cbmTotal = resolvedOvenCbm(bundle)
    val hargaTotal = resolvedOvenHarga(bundle)

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = MaterialTheme.colorScheme.primary,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                        Text(
                            text = "${master.uNota} • ${master.tgl}",
                            style = TabularNumberStyle.copy(
                                fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                        )
                        Text(
                            text = master.ket.ifBlank { "OVEN ${master.nota}" },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Nota: ${master.nota}",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Admin: ${master.admin.ifBlank { "-" }}",
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.textSecondary
                            )
                        }
                        Text(
                            text = master.hariLabel.ifBlank { master.tgl },
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textSecondary
                        )
                        if (master.detailNota.isNotBlank()) {
                            Text(
                                text = master.detailNota,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.6f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${AppHelpers.formatIntId(pcsCount)} Pcs • ${AppHelpers.formatDecimalId(cbmTotal, 3)} m³",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ext.systemGreen
                            )
                            Text(
                                text = AppHelpers.formatRupiahId(hargaTotal),
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelLarge.fontSize,
                                    fontWeight = FontWeight.Bold
                                ),
                                color = ext.teakAmber
                            )
                        }
                    }
                }

                Text(
                    text = "Detail Papan Oven (${bundle.details.size} Pcs)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = ext.systemGreen
                )

                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f))
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("KODE", Modifier.weight(1.0f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("KAYU", Modifier.weight(0.75f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("UKURAN", Modifier.weight(1.25f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            Text("CBM", Modifier.weight(0.65f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                            Text("HARGA", Modifier.weight(0.95f), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End)
                        }
                        if (bundle.details.isEmpty()) {
                            Text(
                                text = "Belum ada detail item papan.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(10.dp)
                            )
                        } else {
                            bundle.details.forEachIndexed { idx, d ->
                                val bg = if (idx % 2 == 0) ext.zebraEven else ext.zebraOdd
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(bg)
                                        .padding(horizontal = 6.dp, vertical = 3.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = d.kodePapan.ifBlank { d.kode.ifBlank { "-" } },
                                        modifier = Modifier.weight(1.0f),
                                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = d.kayu.ifBlank { "-" },
                                        modifier = Modifier.weight(0.75f),
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = d.ukuran.ifBlank { "-" },
                                        modifier = Modifier.weight(1.25f),
                                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = AppHelpers.formatDecimalId(d.volum, 3),
                                        modifier = Modifier.weight(0.65f),
                                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        textAlign = TextAlign.End,
                                        color = ext.systemGreen
                                    )
                                    Text(
                                        text = if (d.harga > 0.0) AppHelpers.formatRupiahId(d.harga) else "-",
                                        modifier = Modifier.weight(0.95f),
                                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                        textAlign = TextAlign.End,
                                        color = ext.teakAmber,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier
                    .height(48.dp)
                    .testTag("oven_detail_close_button")
            ) {
                Text("Tutup")
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Oven Kayu Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun OvenListScreenPreview() {
    val samplePeriod = SepekanPeriodEntity(
        wulan = "November 2026",
        tglAwal = "2026-11-01",
        tglAkhir = "2026-11-30",
        sortOrder = 0
    )
    val sampleBundle = OvenWithDetails(
        master = OvenMasterEntity(
            localId = 1L,
            idOven = 412L,
            tgl = "2026-11-26",
            hariRaw = "Kamis, 26/11\r 2026 Week 48",
            hariLabel = "26/11 Kamis • Week 48",
            weekNumber = 48,
            nota = "OV-2611-08",
            admin = "Budi Oven",
            ket = "OVEN OV-2611-08 Budi Oven",
            uNota = "OVEN0000000412",
            detailNota = "⬇️ Kode Palet PP2611-01 2Pcs 0.096 m3",
            uItem = 2.5,
            jml = 2.0,
            cbm = 0.096,
            aKey = "412Bayur",
            tbsh = 4,
            hargaTotal = 640000.0
        ),
        details = listOf(
            OvenDetailEntity(
                localId = 1L,
                ovenLocalId = 1L,
                idOven = 412L,
                idPalet = 801L,
                kode = "PP2611-01",
                kodePapan = "PP2611-011",
                detailNota = "⬇️ Kode Palet PP2611-01 2Pcs 0.096 m3",
                aKey = "1Bayur",
                tValue = 2.5,
                la = 20.0,
                lb = 20.0,
                ta = 2.5,
                tb = 2.5,
                volum = 0.048,
                sttp = "OVEN",
                kayu = "Bayur",
                harga = 320000.0,
                ukuran = "200×20×2.5"
            ),
            OvenDetailEntity(
                localId = 2L,
                ovenLocalId = 1L,
                idOven = 412L,
                idPalet = 801L,
                kode = "PP2611-01",
                kodePapan = "PP2611-012",
                detailNota = "⬇️ Kode Palet PP2611-01 2Pcs 0.096 m3",
                aKey = "2Bayur",
                tValue = 2.5,
                la = 20.0,
                lb = 20.0,
                ta = 2.5,
                tb = 2.5,
                volum = 0.048,
                sttp = "OVEN",
                kayu = "Bayur",
                harga = 320000.0,
                ukuran = "200×20×2.5"
            )
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        OvenListScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Oven",
                nik = "OV01",
                permPenerimaan = true
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            ovenItems = listOf(sampleBundle),
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Dialog Detail Oven",
    showBackground = true
)
@Composable
private fun OvenDetailDialogPreview() {
    val sampleBundle = OvenWithDetails(
        master = OvenMasterEntity(
            localId = 1L,
            idOven = 412L,
            tgl = "2026-11-26",
            hariLabel = "26/11 Kamis • Week 48",
            weekNumber = 48,
            nota = "OV-2611-08",
            admin = "Budi Oven",
            ket = "OVEN OV-2611-08 Budi Oven",
            uNota = "OVEN0000000412",
            detailNota = "⬇️ Kode Palet PP2611-01 2Pcs 0.096 m3",
            jml = 2.0,
            cbm = 0.096,
            hargaTotal = 640000.0
        ),
        details = listOf(
            OvenDetailEntity(
                localId = 1L,
                ovenLocalId = 1L,
                idOven = 412L,
                idPalet = 801L,
                kode = "PP2611-01",
                kodePapan = "PP2611-011",
                volum = 0.048,
                kayu = "Bayur",
                harga = 320000.0,
                ukuran = "200×20×2.5"
            )
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        OvenDetailDialog(
            bundle = sampleBundle,
            onDismiss = {}
        )
    }
}

