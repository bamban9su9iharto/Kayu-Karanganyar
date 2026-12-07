package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.PenerimaanDetailEntity
import com.example.data.local.PenerimaanEntity
import com.example.data.local.PenerimaanJenis
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.NotaWithLogs
import com.example.data.repository.PenerimaanWithDetails
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.HasTimberGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

const val PENERIMAAN_JENIS_KAYU_LOG = "KAYU_LOG"

/**
 * Layar terpadu untuk modul Penerimaan Kayu Log (`KAYU_LOG` via HAS-Grid)
 * serta Penerimaan MDF (`MDF_MASUK`) dan Aktivitas Rebusan (`REBUSAN` via Master + Detail + Summary Value),
 * dikontrol oleh ComboBox filter periode bulanan (`produksi.sepekan`).
 */
@Composable
fun PenerimaanListScreen(
    jenisPenerimaan: String = PENERIMAAN_JENIS_KAYU_LOG,
    moduleTitle: String = "Daftar Kayu Log",
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    notasWithLogs: List<NotaWithLogs> = emptyList(),
    items: List<PenerimaanWithDetails> = emptyList(),
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onAddPenerimaan: () -> Unit = {},
    onOpenNota: (Long) -> Unit = {},
    onSaveItem: (PenerimaanEntity, List<PenerimaanDetailEntity>) -> Unit = { _, _ -> },
    onLockItem: (PenerimaanEntity, List<PenerimaanDetailEntity>) -> Unit = { _, _ -> },
    onDeleteItem: (Long) -> Unit = {},
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    val isKayuLog = jenisPenerimaan.equals(PENERIMAAN_JENIS_KAYU_LOG, ignoreCase = true)
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var showFormDialog by remember { mutableStateOf(false) }
    var activeEditingBundle by remember { mutableStateOf<PenerimaanWithDetails?>(null) }
    val ext = LocalKayuColors.current
    val jenisMeta = remember(jenisPenerimaan) { PenerimaanJenis.fromKey(jenisPenerimaan) }

    val topTitle = if (isKayuLog) moduleTitle.ifBlank { "Daftar Kayu Log" } else moduleTitle
    val topSubtitle = if (isKayuLog) {
        "Daftar Penerimaan • Bayur, Mahoni & Jati"
    } else {
        "Penerimaan Operasional PT Pijar Sukma"
    }

    val syncAllTag = if (isKayuLog) "sync_all_button" else "penerimaan_op_sync_all_button"
    val refreshTag = if (isKayuLog) "refresh_timber_button" else "penerimaan_op_refresh_button"
    val addTag = if (isKayuLog) "add_penerimaan_button" else "penerimaan_op_add_button"

    val handleAddClick: () -> Unit = {
        if (isKayuLog) {
            onAddPenerimaan()
        } else {
            activeEditingBundle = null
            showFormDialog = true
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = topTitle,
            subtitle = topSubtitle,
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
            val isLandscape = maxWidth >= 680.dp

            Column(modifier = Modifier.fillMaxSize()) {
                PenerimaanListToolbar(
                    isLandscape = isLandscape,
                    isKayuLog = isKayuLog,
                    selectedPeriod = selectedPeriod,
                    periods = periods,
                    periodMenuExpanded = periodMenuExpanded,
                    onPeriodExpandedChange = { periodMenuExpanded = it },
                    onSelectPeriod = onSelectPeriod,
                    onSyncAllReady = onSyncAllReady,
                    onRefresh = onRefresh,
                    onAddClick = handleAddClick,
                    syncAllTag = syncAllTag,
                    refreshTag = refreshTag,
                    addTag = addTag
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (isKayuLog) {
                    HasTimberGrid(
                        monthTitle = selectedPeriod?.wulan ?: "Periode Aktif",
                        notasWithLogs = notasWithLogs,
                        onNotaClick = onOpenNota,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    val scopedItems = remember(items, jenisPenerimaan) {
                        items.filter { it.master.jenisPenerimaan == jenisPenerimaan }
                    }
                    val totalQty = remember(scopedItems) { scopedItems.sumOf { it.master.jumlah } }
                    val totalCbm = remember(scopedItems) { scopedItems.sumOf { it.master.totalCbm } }
                    val totalRp = remember(scopedItems) { scopedItems.sumOf { it.master.nilaiRp } }
                    val totalDetailItems = remember(scopedItems) {
                        scopedItems.sumOf { maxOf(it.details.size, it.master.jmlDetail) }
                    }
                    val monthLabel = selectedPeriod?.wulan ?: "Periode Aktif"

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
                                text = "${moduleTitle.uppercase()} BULAN ${monthLabel.uppercase()}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val detailSuffix = if (totalDetailItems > 0) " • $totalDetailItems Item" else ""
                            val totalQtyLabel = if (
                                jenisPenerimaan == PenerimaanJenis.MDF_MASUK.key &&
                                totalQty == totalQty.toLong().toDouble()
                            ) {
                                "${AppHelpers.formatDecimalId(totalQty, 0)} ${jenisMeta.defaultUnit}"
                            } else {
                                "${AppHelpers.formatDecimalId(totalQty, 2)} ${jenisMeta.defaultUnit}"
                            }
                            val cbmSuffix = if (totalCbm > 0.0) " • ${AppHelpers.formatDecimalId(totalCbm, 3)} m³" else ""
                            Text(
                                text = "${scopedItems.size} Dokumen$detailSuffix • $totalQtyLabel$cbmSuffix • ${AppHelpers.formatRupiahId(totalRp)}",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (scopedItems.isEmpty()) {
                        AppleSectionCard {
                            Text(
                                text = "Belum ada dokumen $moduleTitle pada periode $monthLabel. Tekan tombol Muat Ulang untuk menyinkronkan dari server atau Tambah untuk mencatat dokumen baru.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("penerimaan_op_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = scopedItems,
                                key = { index, bundle ->
                                    val m = bundle.master
                                    if (m.localId > 0L) "penerimaan_${m.localId}"
                                    else "mem_${index}_${m.jenisPenerimaan}_${m.kodeDokumen}_${m.tanggal}"
                                }
                            ) { _, bundle ->
                                PenerimaanOperasionalCard(
                                    bundle = bundle,
                                    onClick = {
                                        activeEditingBundle = bundle
                                        showFormDialog = true
                                    },
                                    onLockClick = { onLockItem(bundle.master, bundle.details) },
                                    onDeleteClick = { onDeleteItem(bundle.master.localId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (!isKayuLog && showFormDialog) {
        PenerimaanFormDialog(
            jenisPenerimaan = jenisPenerimaan,
            moduleTitle = moduleTitle,
            defaultPrefix = jenisMeta.codePrefix,
            defaultUnit = jenisMeta.defaultUnit,
            session = session,
            existingItem = activeEditingBundle?.master,
            existingDetails = activeEditingBundle?.details.orEmpty(),
            onSaveLocal = { prepared ->
                onSaveItem(prepared, activeEditingBundle?.details.orEmpty())
                showFormDialog = false
                activeEditingBundle = null
            },
            onSyncAndLock = { prepared ->
                onLockItem(prepared, activeEditingBundle?.details.orEmpty())
                showFormDialog = false
                activeEditingBundle = null
            },
            onDelete = { localId ->
                onDeleteItem(localId)
                showFormDialog = false
                activeEditingBundle = null
            },
            onDismiss = {
                showFormDialog = false
                activeEditingBundle = null
            }
        )
    }
}

@Composable
private fun PenerimaanListToolbar(
    isLandscape: Boolean,
    isKayuLog: Boolean,
    selectedPeriod: SepekanPeriodEntity?,
    periods: List<SepekanPeriodEntity>,
    periodMenuExpanded: Boolean,
    onPeriodExpandedChange: (Boolean) -> Unit,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onSyncAllReady: () -> Unit,
    onRefresh: () -> Unit,
    onAddClick: () -> Unit,
    syncAllTag: String,
    refreshTag: String,
    addTag: String
) {
    val addLabelLandscape = if (isKayuLog) "+Penerimaan" else "Tambah"
    val addLabelPortrait = if (isKayuLog) "+Penerimaan" else "+ Tambah"

    if (isLandscape) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            SepekanPeriodComboBox(
                selectedPeriod = selectedPeriod,
                periods = periods,
                expanded = periodMenuExpanded,
                onExpandedChange = onPeriodExpandedChange,
                onSelectPeriod = onSelectPeriod,
                modifier = Modifier.weight(1f)
            )
            OutlinedButton(
                onClick = onSyncAllReady,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(syncAllTag)
            ) {
                Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                Spacer(Modifier.width(6.dp))
                Text("Kirim Data")
            }
            IconButton(
                onClick = onRefresh,
                modifier = Modifier
                    .size(48.dp)
                    .testTag(refreshTag)
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data penerimaan")
            }
            Button(
                onClick = onAddClick,
                modifier = Modifier
                    .height(48.dp)
                    .testTag(addTag)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan")
                Spacer(Modifier.width(6.dp))
                Text(addLabelLandscape)
            }
        }
    } else {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SepekanPeriodComboBox(
                    selectedPeriod = selectedPeriod,
                    periods = periods,
                    expanded = periodMenuExpanded,
                    onExpandedChange = onPeriodExpandedChange,
                    onSelectPeriod = onSelectPeriod,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag(refreshTag)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data penerimaan")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSyncAllReady,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(syncAllTag)
                ) {
                    Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                    Spacer(Modifier.width(6.dp))
                    Text("Kirim Data", maxLines = 1)
                }
                Button(
                    onClick = onAddClick,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag(addTag)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan")
                    Spacer(Modifier.width(6.dp))
                    Text(addLabelPortrait, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun PenerimaanOperasionalCard(
    bundle: PenerimaanWithDetails,
    onClick: () -> Unit,
    onLockClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val item = bundle.master
    val details = bundle.details
    val ext = LocalKayuColors.current
    val detailCount = maxOf(details.size, item.jmlDetail)
    val isMdf = item.jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)
    fun formatQty(q: Double): String =
        if (isMdf && q == q.toLong().toDouble()) AppHelpers.formatDecimalId(q, 0)
        else AppHelpers.formatDecimalId(q, 2)

    AppleSectionCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("penerimaan_op_card_${item.localId}")
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = item.kodeDokumen,
                            style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(Modifier.width(8.dp))
                        NotaSyncBadge(status = item.syncStatus)
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Text(
                        text = "${item.tanggal} • ${item.supplierAtauBagian}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val qtyText = "${formatQty(item.jumlah)} ${item.satuan}"
                    val summaryLine = if (isMdf) {
                        val specPart = item.spesifikasi.takeIf { it.isNotBlank() && it != "-" }
                        if (specPart != null) "Total MDF: $qtyText • $specPart" else "Total MDF: $qtyText"
                    } else {
                        val cbmSummary = if (item.totalCbm > 0.0) {
                            " • ${AppHelpers.formatDecimalId(item.totalCbm, 3)} m³"
                        } else ""
                        val countSummary = if (detailCount > 0) " • $detailCount item" else ""
                        "${item.spesifikasi} ($qtyText$cbmSummary$countSummary)"
                    }
                    Text(
                        text = summaryLine,
                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                        color = ext.textSecondary,
                        maxLines = if (isMdf) 2 else 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (item.catatan.isNotBlank() || item.operatorNama.isNotBlank()) {
                        val metaLine = listOfNotNull(
                            item.catatan.takeIf { it.isNotBlank() },
                            item.operatorNama.takeIf { it.isNotBlank() }?.let { "Admin: $it" }
                        ).joinToString(" • ")
                        Text(
                            text = metaLine,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textSecondary,
                            maxLines = if (isMdf) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (!item.lastSyncError.isNullOrBlank() && item.syncStatus != SyncStatus.SYNCED_LOCKED) {
                        Text(
                            text = item.lastSyncError,
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.systemRed,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = AppHelpers.formatRupiahId(item.nilaiRp),
                        style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                        color = ext.teakAmber
                    )
                    if (isMdf) {
                        Text(
                            text = "${formatQty(item.jumlah)} ${item.satuan}",
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = ext.textSecondary
                        )
                    } else if (item.totalCbm > 0.0) {
                        Text(
                            text = "${AppHelpers.formatDecimalId(item.totalCbm, 3)} m³",
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                            color = ext.textSecondary
                        )
                    }
                    if (item.syncStatus != SyncStatus.SYNCED_LOCKED) {
                        Row {
                            IconButton(
                                onClick = onLockClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("penerimaan_op_sync_${item.localId}")
                            ) {
                                Icon(
                                    Icons.Rounded.CloudDone,
                                    contentDescription = "Kirim dan Kunci",
                                    tint = ext.systemBlue
                                )
                            }
                            IconButton(
                                onClick = onDeleteClick,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("penerimaan_op_delete_${item.localId}")
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus Dokumen",
                                    tint = ext.systemRed
                                )
                            }
                        }
                    }
                }
            }

            if (details.isNotEmpty()) {
                val maxPreviewDetails = if (isMdf) 5 else 3
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        details.take(maxPreviewDetails).forEach { d ->
                            val sizeLabel = d.ukuran.takeIf { it.isNotBlank() && it != "-" }?.let { " ($it)" }.orEmpty()
                            val cbmTxt = if (d.cbm > 0.0) " • ${AppHelpers.formatDecimalId(d.cbm, 3)} m³" else ""
                            val subTxt = if (d.subtotal > 0.0) " • ${AppHelpers.formatRupiahId(d.subtotal)}" else ""
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "• ${d.namaBarang}$sizeLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${formatQty(d.qty)} ${d.satuan}$cbmTxt$subTxt",
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = ext.textSecondary
                                )
                            }
                        }
                        if (details.size > maxPreviewDetails) {
                            Text(
                                text = "+${details.size - maxPreviewDetails} item detail lainnya (ketuk untuk rincian)",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PenerimaanFormDialog(
    jenisPenerimaan: String,
    moduleTitle: String,
    defaultPrefix: String,
    defaultUnit: String,
    session: ActiveUserSession,
    existingItem: PenerimaanEntity?,
    existingDetails: List<PenerimaanDetailEntity> = emptyList(),
    onSaveLocal: (PenerimaanEntity) -> Unit,
    onSyncAndLock: (PenerimaanEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val isLocked = existingItem?.syncStatus == SyncStatus.SYNCED_LOCKED
    val ext = LocalKayuColors.current

    val initialDocCode = remember(existingItem) {
        existingItem?.kodeDokumen ?: "$defaultPrefix-${System.currentTimeMillis() % 100000}"
    }
    var kodeDokumen by remember(existingItem) { mutableStateOf(initialDocCode) }
    var tanggal by remember(existingItem) {
        mutableStateOf(existingItem?.tanggal ?: AppHelpers.todayIsoDate())
    }
    var supplierAtauBagian by remember(existingItem) {
        mutableStateOf(existingItem?.supplierAtauBagian.orEmpty())
    }
    var spek by remember(existingItem) {
        mutableStateOf(existingItem?.spesifikasi.orEmpty())
    }
    var qty by remember(existingItem) {
        mutableStateOf(existingItem?.jumlah?.let { if (it > 0.0) it.toString() else "1" } ?: "1")
    }
    var satuan by remember(existingItem) {
        mutableStateOf(existingItem?.satuan?.ifBlank { defaultUnit } ?: defaultUnit)
    }
    var nilai by remember(existingItem) {
        mutableStateOf(existingItem?.nilaiRp?.let { if (it > 0.0) it.toLong().toString() else "0" } ?: "0")
    }
    var catatan by remember(existingItem) {
        mutableStateOf(existingItem?.catatan.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val partyLabel = if (jenisPenerimaan == PenerimaanJenis.REBUSAN.key) {
        "Departemen / Bagian (*)"
    } else {
        "Supplier (*)"
    }
    val specLabel = if (jenisPenerimaan == PenerimaanJenis.REBUSAN.key) {
        "Batch / Nomor Kamar Rebus"
    } else {
        "Spesifikasi / Ketebalan MDF"
    }

    fun buildPreparedItem(): PenerimaanEntity {
        val parsedQty = qty.replace(",", ".").toDoubleOrNull() ?: 0.0
        val parsedNilai = nilai.replace(",", ".").toDoubleOrNull() ?: 0.0
        return PenerimaanEntity(
            localId = existingItem?.localId ?: 0L,
            serverId = existingItem?.serverId,
            jenisPenerimaan = jenisPenerimaan,
            kodeDokumen = kodeDokumen.trim().ifBlank { initialDocCode },
            tanggal = tanggal.trim().ifBlank { AppHelpers.todayIsoDate() },
            supplierAtauBagian = supplierAtauBagian.trim(),
            spesifikasi = spek.trim().ifBlank { "-" },
            jumlah = parsedQty,
            satuan = satuan.trim().ifBlank { defaultUnit },
            nilaiRp = parsedNilai,
            totalCbm = existingItem?.totalCbm ?: 0.0,
            jmlDetail = existingItem?.jmlDetail ?: existingDetails.size,
            catatan = catatan.trim(),
            operatorNama = existingItem?.operatorNama?.ifBlank { null }
                ?: session.nama.ifBlank { session.userName.ifBlank { "Petugas" } },
            syncStatus = existingItem?.syncStatus ?: SyncStatus.LOCAL_DRAFT
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = when {
                        isLocked -> "Detail $moduleTitle"
                        existingItem != null -> "Ubah $moduleTitle"
                        else -> "Catat $moduleTitle"
                    },
                    modifier = Modifier.weight(1f)
                )
                if (existingItem != null) {
                    NotaSyncBadge(status = existingItem.syncStatus)
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (isLocked) {
                    Text(
                        text = "Dokumen penerimaan ini sudah tersinkronisasi dengan server dan TERKUNCI PENUH.",
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.systemGreen
                    )
                }
                OutlinedTextField(
                    value = kodeDokumen,
                    onValueChange = { if (!isLocked) kodeDokumen = it },
                    readOnly = isLocked,
                    label = { Text("No. Dokumen") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penerimaan_form_kode_input")
                )
                OutlinedTextField(
                    value = tanggal,
                    onValueChange = { if (!isLocked) tanggal = it },
                    readOnly = isLocked,
                    label = { Text("Tanggal (yyyy-MM-dd) (*)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penerimaan_form_tanggal_input")
                )
                OutlinedTextField(
                    value = supplierAtauBagian,
                    onValueChange = { if (!isLocked) supplierAtauBagian = it },
                    readOnly = isLocked,
                    label = { Text(partyLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penerimaan_form_supplier_input")
                )
                OutlinedTextField(
                    value = spek,
                    onValueChange = { if (!isLocked) spek = it },
                    readOnly = isLocked,
                    label = { Text(specLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penerimaan_form_spek_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = qty,
                        onValueChange = { if (!isLocked) qty = it },
                        readOnly = isLocked,
                        label = { Text("Jumlah (*)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1.2f).testTag("penerimaan_form_qty_input")
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { if (!isLocked) satuan = it },
                        readOnly = isLocked,
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("penerimaan_form_satuan_input")
                    )
                }
                OutlinedTextField(
                    value = nilai,
                    onValueChange = { if (!isLocked) nilai = it },
                    readOnly = isLocked,
                    label = { Text("Nilai Total (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penerimaan_form_nilai_input")
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { if (!isLocked) catatan = it },
                    readOnly = isLocked,
                    label = { Text("Catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penerimaan_form_catatan_input")
                )
                if (existingDetails.isNotEmpty()) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Detail Item (${existingDetails.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            existingDetails.forEach { d ->
                                val sizePart = d.ukuran.takeIf { it.isNotBlank() && it != "-" }?.let { " ($it)" }.orEmpty()
                                val cbmPart = if (d.cbm > 0.0) " • ${AppHelpers.formatDecimalId(d.cbm, 3)} m³" else ""
                                Text(
                                    text = "• ${d.namaBarang}$sizePart: ${AppHelpers.formatDecimalId(d.qty, 2)} ${d.satuan}$cbmPart • ${AppHelpers.formatRupiahId(d.subtotal)}",
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = ext.textSecondary
                                )
                            }
                        }
                    }
                }
                if (!validationError.isNullOrBlank()) {
                    Text(
                        text = validationError!!,
                        style = MaterialTheme.typography.labelMedium,
                        color = ext.systemRed
                    )
                }
            }
        },
        confirmButton = {
            if (isLocked) {
                Button(onClick = onDismiss, modifier = Modifier.testTag("penerimaan_form_close_button")) {
                    Text("Tutup")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSaveLocal(buildPreparedItem()) },
                        modifier = Modifier.testTag("penerimaan_form_save_button")
                    ) {
                        Text("Simpan")
                    }
                    Button(
                        onClick = {
                            val prepared = buildPreparedItem()
                            if (prepared.supplierAtauBagian.isBlank() || prepared.tanggal.isBlank() || prepared.jumlah <= 0.0) {
                                validationError = "Lengkapi Tanggal, Supplier / Bagian (*), dan Jumlah (> 0) untuk kirim."
                            } else {
                                onSyncAndLock(prepared)
                            }
                        },
                        modifier = Modifier.testTag("penerimaan_form_sync_button")
                    ) {
                        Text("Kirim & Kunci")
                    }
                }
            }
        },
        dismissButton = {
            if (!isLocked) {
                Row {
                    if (existingItem != null && existingItem.localId > 0L) {
                        TextButton(
                            onClick = { onDelete(existingItem.localId) },
                            modifier = Modifier.testTag("penerimaan_form_delete_button")
                        ) {
                            Text("Hapus", color = ext.systemRed)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("penerimaan_form_cancel_button")
                    ) {
                        Text("Batal")
                    }
                }
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Penerimaan Kayu Log",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun PenerimaanListKayuLogPreview() {
    val samplePeriod = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)
    val sampleNota = KayuMasukEntity(
        localId = 1L,
        serverId = 101L,
        kodeNota = "TK26095-0001",
        tgl = "2026-12-02",
        weekNumber = 49,
        hariLabel = "02/12 Rabu",
        wulanLabel = "Desember 2026",
        idSup = 2012000000091L,
        namaSup = "Barokah (SUPA'AT) 095",
        kodeSup3Digit = "095",
        lokasi = "KECAPI",
        gudang = "KARANG ANYAR",
        asal = "Jepara",
        adminTeli = "Budi Teli",
        jmlPcs = 2,
        totalCbm = 0.236,
        totalRp = 310000.0,
        syncStatus = SyncStatus.SYNCED_LOCKED
    )
    val sampleLogs = listOf(
        KayuLogEntity(1L, null, 1L, null, "Y0001", "2600000000018", "Bayur", "A5", 260.0, 24.0, 0.118, 155000.0, SyncStatus.SYNCED_LOCKED),
        KayuLogEntity(2L, null, 1L, null, "Y0002", "2600000000025", "Bayur", "A5", 260.0, 24.0, 0.118, 155000.0, SyncStatus.SYNCED_LOCKED)
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        PenerimaanListScreen(
            jenisPenerimaan = PENERIMAAN_JENIS_KAYU_LOG,
            moduleTitle = "Daftar Kayu Log",
            session = ActiveUserSession(isLoggedIn = true, nama = "Budi Teli", nik = "TL01", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            notasWithLogs = listOf(NotaWithLogs(sampleNota, sampleLogs)),
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onSyncAllReady = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Penerimaan MDF Master Detail Summary",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun PenerimaanListOperasionalPreview() {
    val samplePeriod = SepekanPeriodEntity("November 2026", "2026-11-01", "2026-11-30", 0)
    val sampleMaster = PenerimaanEntity(
        localId = 1L,
        serverId = 201L,
        jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
        kodeDokumen = "MDF26787-038",
        tanggal = "2026-11-23",
        supplierAtauBagian = "PT Panel Makmur 787",
        spesifikasi = "80 12 | 40 9",
        jumlah = 120.0,
        satuan = "Lembar",
        nilaiRp = 18500000.0,
        totalCbm = 0.0,
        jmlDetail = 2,
        catatan = "Senin, 23/11 2026 Week 47 • Truk: K 1234 AB (Supri)",
        operatorNama = "",
        syncStatus = SyncStatus.SYNCED_LOCKED
    )
    val sampleDetails = listOf(
        PenerimaanDetailEntity(
            localId = 1L,
            penerimaanLocalId = 1L,
            namaBarang = "MDF Plain 12mm",
            ukuran = "Ketebalan 12mm",
            qty = 80.0,
            satuan = "Lembar",
            cbm = 0.0,
            harga = 155000.0,
            subtotal = 12400000.0,
            syncStatus = SyncStatus.SYNCED_LOCKED
        ),
        PenerimaanDetailEntity(
            localId = 2L,
            penerimaanLocalId = 1L,
            namaBarang = "MDF Plain 9mm",
            ukuran = "Ketebalan 9mm",
            qty = 40.0,
            satuan = "Lembar",
            cbm = 0.0,
            harga = 152500.0,
            subtotal = 6100000.0,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        PenerimaanListScreen(
            jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
            moduleTitle = "Penerimaan MDF",
            session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            items = listOf(PenerimaanWithDetails(sampleMaster, sampleDetails)),
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onSyncAllReady = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}
