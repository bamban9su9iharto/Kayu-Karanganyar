package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.MdfTebalEntity
import com.example.data.local.PenerimaanDetailEntity
import com.example.data.local.PenerimaanEntity
import com.example.data.local.PenerimaanJenis
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TimberKayuFilter
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.NotaWithLogs
import com.example.data.repository.PenerimaanWithDetails
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.HasTimberGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.PenerimaanKayuDetailDialog
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import kotlinx.coroutines.launch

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
    selectedKayuType: TimberKayuFilter = TimberKayuFilter.BAYUR,
    notasWithLogs: List<NotaWithLogs> = emptyList(),
    items: List<PenerimaanWithDetails> = emptyList(),
    suppliers: List<SupplierEntity> = emptyList(),
    mdfTebalOptions: List<MdfTebalEntity> = emptyList(),
    nextMdfSequence: Int = 1,
    companyAddress: String = "",
    isRefreshing: Boolean,
    onSelectKayuType: (TimberKayuFilter) -> Unit = {},
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onRefreshMdfSupport: () -> Unit = {},
    onSyncAllReady: () -> Unit,
    onAddPenerimaan: () -> Unit = {},
    onOpenNota: (Long) -> Unit = {},
    onSaveItem: (PenerimaanEntity, List<PenerimaanDetailEntity>) -> Unit = { _, _ -> },
    onLockItem: (PenerimaanEntity, List<PenerimaanDetailEntity>) -> Unit = { _, _ -> },
    onDeleteItem: (Long) -> Unit = {},
    onDeleteNota: (Long) -> Unit = {},
    onDeleteKayuMasuk: (KayuMasukEntity) -> Unit = { onDeleteNota(it.localId) },
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    val isKayuLog = jenisPenerimaan.equals(PENERIMAAN_JENIS_KAYU_LOG, ignoreCase = true)
    val isMdf = jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var showFormDialog by remember { mutableStateOf(false) }
    var activeEditingBundle by remember { mutableStateOf<PenerimaanWithDetails?>(null) }
    var activeKayuNotaDetail by remember { mutableStateOf<NotaWithLogs?>(null) }
    val ext = LocalKayuColors.current
    val jenisMeta = remember(jenisPenerimaan) { PenerimaanJenis.fromKey(jenisPenerimaan) }
    val currentYy = remember { AppHelpers.currentTwoDigitYear() }
    val localMaxMdfSeq = remember(items, isMdf, currentYy) {
        if (!isMdf) 0
        else items.asSequence()
            .filter { it.master.jenisPenerimaan == PenerimaanJenis.MDF_MASUK.key }
            .mapNotNull { AppHelpers.extractMdfSequence(it.master.kodeDokumen, currentYy) }
            .maxOrNull() ?: 0
    }
    val resolvedNextMdfSeq = maxOf(nextMdfSequence, localMaxMdfSeq + 1, 1)

    val topTitle = if (isKayuLog) moduleTitle.ifBlank { "Daftar Kayu Log" } else moduleTitle
    val topSubtitle = if (isKayuLog) {
        val lbl = selectedKayuType.label.trim()
        if (lbl.startsWith("Kayu", ignoreCase = true)) "Daftar Penerimaan • $lbl"
        else "Daftar Penerimaan • Kayu $lbl"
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
            if (isMdf) {
                onRefreshMdfSupport()
            }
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
            val useInlineTabContent = maxWidth >= 520.dp

            Column(modifier = Modifier.fillMaxSize()) {
                if (isKayuLog) {
                    // Filter 1: 3 Tab Tipe Kayu simetris sama lebar & adaptif dengan ikon (gaya Penerimaan Papan)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TimberKayuFilter.entries.forEach { kayuType ->
                            val selected = selectedKayuType == kayuType
                            val tag = when (kayuType) {
                                TimberKayuFilter.BAYUR -> "kayu_filter_bayur"
                                TimberKayuFilter.JATI -> "kayu_filter_jati"
                                TimberKayuFilter.LAIN -> "kayu_filter_lain"
                            }
                            val icon = when (kayuType) {
                                TimberKayuFilter.BAYUR -> Icons.Rounded.Park
                                TimberKayuFilter.JATI -> Icons.Rounded.Forest
                                TimberKayuFilter.LAIN -> Icons.Rounded.Category
                            }
                            val contentTint = if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                ext.textSecondary
                            }
                            val textTint = if (selected) {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            }
                            Surface(
                                color = if (selected) {
                                    MaterialTheme.colorScheme.secondaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surface
                                },
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = if (useInlineTabContent) 48.dp else 56.dp)
                                    .border(
                                        width = 1.dp,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.secondary
                                        } else {
                                            ext.hairlineDivider
                                        },
                                        shape = MaterialTheme.shapes.small
                                    )
                                    .clip(MaterialTheme.shapes.small)
                                    .clickable { onSelectKayuType(kayuType) }
                                    .testTag(tag)
                            ) {
                                if (useInlineTabContent) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .padding(horizontal = 8.dp, vertical = 6.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = kayuType.label,
                                            tint = contentTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = kayuType.label,
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = textTint,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 56.dp)
                                            .padding(horizontal = 4.dp, vertical = 6.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = kayuType.label,
                                            tint = contentTint,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.height(3.dp))
                                        Text(
                                            text = kayuType.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                            color = textTint,
                                            textAlign = TextAlign.Center,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                }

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
                    val filteredNotasWithLogs = remember(notasWithLogs, selectedKayuType) {
                        notasWithLogs.mapNotNull { bundle ->
                            val matching = bundle.logs.filter { selectedKayuType.matches(it.kayu) }
                            when {
                                matching.isNotEmpty() &&
                                    matching.size == bundle.logs.size &&
                                    matching.size == bundle.nota.jmlPcs -> bundle
                                matching.isNotEmpty() -> {
                                    val nota = bundle.nota
                                    bundle.copy(
                                        nota = nota.copy(
                                            jmlPcs = matching.size,
                                            totalCbm = AppHelpers.sumCbmRoundUp2(matching.map { it.cbmLog }),
                                            totalRp = matching.sumOf { it.rpBeli }
                                        ),
                                        logs = matching
                                    )
                                }
                                bundle.logs.isEmpty() && bundle.nota.syncStatus != SyncStatus.SYNCED_LOCKED -> bundle
                                else -> null
                            }
                        }
                    }
                    HasTimberGrid(
                        monthTitle = selectedPeriod?.wulan ?: "Periode Aktif",
                        kayuTypeLabel = selectedKayuType.label,
                        notasWithLogs = filteredNotasWithLogs,
                        onNotaClick = { localId ->
                            val found = filteredNotasWithLogs.firstOrNull { it.nota.localId == localId }
                                ?: notasWithLogs.firstOrNull { it.nota.localId == localId }
                            if (found != null) {
                                activeKayuNotaDetail = found
                            } else {
                                onOpenNota(localId)
                            }
                        },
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

    if (isKayuLog) {
        activeKayuNotaDetail?.let { selectedBundle ->
            PenerimaanKayuDetailDialog(
                bundle = selectedBundle,
                companyAddress = companyAddress,
                onEditClick = { localId ->
                    activeKayuNotaDetail = null
                    onOpenNota(localId)
                },
                onConfirmDelete = { nota ->
                    activeKayuNotaDetail = null
                    onDeleteKayuMasuk(nota)
                },
                onDismiss = { activeKayuNotaDetail = null }
            )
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
            suppliers = suppliers,
            mdfTebalOptions = mdfTebalOptions,
            nextMdfSequence = resolvedNextMdfSeq,
            companyAddress = companyAddress,
            onRefreshMdfSupport = onRefreshMdfSupport,
            onSaveLocal = { prepared, preparedDetails ->
                onSaveItem(prepared, preparedDetails)
                showFormDialog = false
                activeEditingBundle = null
            },
            onSyncAndLock = { prepared, preparedDetails ->
                onLockItem(prepared, preparedDetails)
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
    val addLabelLandscape = if (isKayuLog) "Penerimaan" else "Tambah"
    val addLabelPortrait = if (isKayuLog) "Penerimaan" else "Tambah"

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
    suppliers: List<SupplierEntity> = emptyList(),
    mdfTebalOptions: List<MdfTebalEntity> = emptyList(),
    nextMdfSequence: Int = 1,
    companyAddress: String = "",
    onRefreshMdfSupport: () -> Unit = {},
    onSaveLocal: (PenerimaanEntity, List<PenerimaanDetailEntity>) -> Unit,
    onSyncAndLock: (PenerimaanEntity, List<PenerimaanDetailEntity>) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val isMdf = jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)
    val isLocked = existingItem?.syncStatus == SyncStatus.SYNCED_LOCKED
    val ext = LocalKayuColors.current
    val context = LocalContext.current
    val currentYy = remember { AppHelpers.currentTwoDigitYear() }

    var selectedSupId by remember(existingItem) {
        mutableStateOf(existingItem?.idSup)
    }
    var selectedSupCode by remember(existingItem, suppliers) {
        val codeFromCatalog = existingItem?.idSup?.let { id ->
            suppliers.firstOrNull { it.idSup == id }?.kodeSup3Digit
        }
        mutableStateOf(codeFromCatalog ?: "000")
    }
    var hasEditedKodeManually by remember(existingItem) { mutableStateOf(false) }

    val initialDocCode = remember(existingItem) {
        existingItem?.kodeDokumen ?: if (isMdf) {
            AppHelpers.buildMdfDocCode(currentYy, selectedSupCode, nextMdfSequence)
        } else {
            "$defaultPrefix-${System.currentTimeMillis() % 100000}"
        }
    }
    var kodeDokumen by remember(existingItem) { mutableStateOf(initialDocCode) }
    LaunchedEffect(isMdf, existingItem, nextMdfSequence, selectedSupCode) {
        if (isMdf && existingItem == null && !hasEditedKodeManually) {
            kodeDokumen = AppHelpers.buildMdfDocCode(currentYy, selectedSupCode, nextMdfSequence)
        }
    }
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

    // Field khusus Master produksi.mdf_masuk
    var invoiceNo by remember(existingItem) { mutableStateOf(existingItem?.invoiceNo.orEmpty()) }
    var pinvNo by remember(existingItem) { mutableStateOf(existingItem?.pinvNo.orEmpty()) }
    var shieldNo by remember(existingItem) { mutableStateOf(existingItem?.shieldNo.orEmpty()) }
    var truckNo by remember(existingItem) { mutableStateOf(existingItem?.truckNo.orEmpty()) }
    var sopirNama by remember(existingItem) { mutableStateOf(existingItem?.sopirNama.orEmpty()) }
    var merk by remember(existingItem) { mutableStateOf(existingItem?.merk.orEmpty()) }

    val draftDetails = remember(existingItem, existingDetails) {
        mutableStateListOf<PenerimaanDetailEntity>().apply { addAll(existingDetails) }
    }
    var tebalMenuExpanded by remember { mutableStateOf(false) }
    var selectedTebal by remember(mdfTebalOptions) { mutableStateOf(mdfTebalOptions.firstOrNull()) }
    var newDetailQty by remember { mutableStateOf("") }
    var showSupplierPicker by remember { mutableStateOf(false) }
    var showPrintDialog by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val mdfTotalQty = if (draftDetails.isNotEmpty()) draftDetails.sumOf { it.qty } else (existingItem?.jumlah ?: 0.0)
    val mdfTotalRp = if (draftDetails.isNotEmpty()) {
        draftDetails.sumOf { if (it.subtotal > 0.0) it.subtotal else (it.qty * it.harga) }
    } else {
        existingItem?.nilaiRp ?: 0.0
    }

    fun formatMdfQty(q: Double): String =
        if (q == q.toLong().toDouble()) AppHelpers.formatDecimalId(q, 0)
        else AppHelpers.formatDecimalId(q, 2)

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
        if (isMdf) {
            val detailsList = draftDetails.toList()
            val aggQty = if (detailsList.isNotEmpty()) detailsList.sumOf { it.qty } else (existingItem?.jumlah ?: 0.0)
            val aggRp = if (detailsList.isNotEmpty()) {
                detailsList.sumOf { if (it.subtotal > 0.0) it.subtotal else (it.qty * it.harga) }
            } else {
                existingItem?.nilaiRp ?: 0.0
            }
            val aggSpec = detailsList.joinToString(" | ") { d ->
                val q = if (d.qty == d.qty.toLong().toDouble()) d.qty.toLong().toString() else AppHelpers.formatDecimalId(d.qty, 0)
                "$q ${d.namaBarang.replace("mm", "", ignoreCase = true).trim().replace(" ", "-")}"
            }.ifBlank { spek.trim().ifBlank { "-" } }
            val noteComputed = buildList {
                if (merk.isNotBlank()) add("Merk: ${merk.trim()}")
                val armada = listOfNotNull(
                    truckNo.trim().takeIf { it.isNotBlank() },
                    sopirNama.trim().takeIf { it.isNotBlank() }?.let { "($it)" }
                ).joinToString(" ")
                if (armada.isNotBlank()) add("Truk: $armada")
                if (pinvNo.isNotBlank()) add("PINV: ${pinvNo.trim()}")
                if (invoiceNo.isNotBlank()) add("INV: ${invoiceNo.trim()}")
                if (shieldNo.isNotBlank()) add("Shield: ${shieldNo.trim()}")
            }.joinToString(" • ")

            return PenerimaanEntity(
                localId = existingItem?.localId ?: 0L,
                serverId = existingItem?.serverId,
                jenisPenerimaan = jenisPenerimaan,
                kodeDokumen = kodeDokumen.trim().ifBlank { initialDocCode },
                tanggal = tanggal.trim().ifBlank { AppHelpers.todayIsoDate() },
                supplierAtauBagian = supplierAtauBagian.trim(),
                spesifikasi = aggSpec,
                jumlah = aggQty,
                satuan = "Lembar",
                nilaiRp = aggRp,
                totalCbm = 0.0,
                jmlDetail = detailsList.size,
                catatan = noteComputed.ifBlank { existingItem?.catatan.orEmpty() },
                operatorNama = existingItem?.operatorNama.orEmpty(),
                idSup = selectedSupId,
                invoiceNo = invoiceNo.trim(),
                pinvNo = pinvNo.trim(),
                shieldNo = shieldNo.trim(),
                truckNo = truckNo.trim(),
                sopirNama = sopirNama.trim(),
                merk = merk.trim(),
                syncStatus = existingItem?.syncStatus ?: SyncStatus.LOCAL_DRAFT
            )
        }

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
        properties = DialogProperties(usePlatformDefaultWidth = !isMdf),
        modifier = if (isMdf) {
            Modifier
                .fillMaxWidth(0.95f)
        } else {
            Modifier
        },
        title = {
            if (isMdf) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
                            Text(
                                text = "⬇ MDF - KARANG ANYAR",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                            )
                            Text(
                                text = buildString {
                                    append("PENERIMAAN MDF")
                                    if (supplierAtauBagian.isNotBlank()) {
                                        append(" DARI ${supplierAtauBagian.uppercase()}")
                                    }
                                    append(" • TGL $tanggal")
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = kodeDokumen,
                                style = TabularNumberStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = MaterialTheme.typography.titleMedium.fontSize
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (existingItem != null) {
                                NotaSyncBadge(status = existingItem.syncStatus)
                            }
                        }
                        OutlinedButton(
                            onClick = { showPrintDialog = true },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("penerimaan_mdf_print_button")
                        ) {
                            Icon(
                                Icons.Rounded.Print,
                                contentDescription = "Cetak Penerimaan MDF",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Cetak")
                        }
                    }
                }
            } else {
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
            }
        },
        text = {
            if (isMdf) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 440.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (isLocked) {
                        // Tampilan Detail Terkunci sesuai layout screenshot
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                MdfInfoPairRow("Tanggal Nota", tanggal, "Suplier", supplierAtauBagian.ifBlank { "-" })
                                MdfInfoPairRow(
                                    "Invoice",
                                    invoiceNo.ifBlank { "-" },
                                    "No. Kendaraan",
                                    truckNo.ifBlank { "-" }
                                )
                                MdfInfoPairRow("PINV", pinvNo.ifBlank { "-" }, "Supir", sopirNama.ifBlank { "-" })
                                MdfInfoPairRow("Shield", shieldNo.ifBlank { "-" }, "Merk", merk.ifBlank { "-" })
                                HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.6f))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Total Jumlah",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = ext.textSecondary
                                    )
                                    Text(
                                        text = "${formatMdfQty(mdfTotalQty)} Lembar • ${AppHelpers.formatRupiahId(mdfTotalRp)}",
                                        style = TabularNumberStyle.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = MaterialTheme.typography.titleSmall.fontSize
                                        ),
                                        color = ext.teakAmber
                                    )
                                }
                            }
                        }
                    } else {
                        // Input Master produksi.mdf_masuk
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = kodeDokumen,
                                onValueChange = {
                                    hasEditedKodeManually = true
                                    kodeDokumen = it
                                },
                                label = { Text("No. Dokumen") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_form_kode_input")
                            )
                            OutlinedTextField(
                                value = tanggal,
                                onValueChange = { tanggal = it },
                                label = { Text("Tanggal (*)") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_form_tanggal_input")
                            )
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = "Suplier (*)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = ext.textSecondary
                            )
                            OutlinedButton(
                                onClick = {
                                    if (suppliers.isEmpty()) onRefreshMdfSupport()
                                    showSupplierPicker = true
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("penerimaan_mdf_pick_supplier_button")
                            ) {
                                Text(
                                    text = supplierAtauBagian.ifBlank { "Pilih Supplier MDF dari Daftar..." },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pilih Supplier")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = invoiceNo,
                                onValueChange = { invoiceNo = it },
                                label = { Text("Invoice") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_mdf_invoice_input")
                            )
                            OutlinedTextField(
                                value = truckNo,
                                onValueChange = { truckNo = it },
                                label = { Text("No. Kendaraan") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_mdf_truck_input")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = pinvNo,
                                onValueChange = { pinvNo = it },
                                label = { Text("PINV") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_mdf_pinv_input")
                            )
                            OutlinedTextField(
                                value = sopirNama,
                                onValueChange = { sopirNama = it },
                                label = { Text("Supir") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_mdf_sopir_input")
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = shieldNo,
                                onValueChange = { shieldNo = it },
                                label = { Text("Shield") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_mdf_shield_input")
                            )
                            OutlinedTextField(
                                value = merk,
                                onValueChange = { merk = it },
                                label = { Text("Merk") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("penerimaan_mdf_merk_input")
                            )
                        }

                        // Ringkasan Total Jumlah & Rupiah Live
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Total Jumlah",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = "${formatMdfQty(mdfTotalQty)} Lembar • ${AppHelpers.formatRupiahId(mdfTotalRp)}",
                                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                    color = ext.teakAmber
                                )
                            }
                        }

                        // Input Detail Ketebalan MDF (produksi.mdf_tebal -> produksi.mdf_plus)
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Pilih Ketebalan MDF (mdf_tebal)",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    IconButton(
                                        onClick = onRefreshMdfSupport,
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            Icons.Rounded.Refresh,
                                            contentDescription = "Muat Ulang Ketebalan MDF",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedButton(
                                        onClick = { tebalMenuExpanded = true },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(48.dp)
                                            .testTag("penerimaan_mdf_tebal_dropdown")
                                    ) {
                                        Text(
                                            text = selectedTebal?.let {
                                                "${it.nama} • ${AppHelpers.formatRupiahId(it.harga)}"
                                            } ?: "Pilih Ketebalan MDF...",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pilih Ketebalan")
                                    }
                                    DropdownMenu(
                                        expanded = tebalMenuExpanded,
                                        onDismissRequest = { tebalMenuExpanded = false }
                                    ) {
                                        if (mdfTebalOptions.isEmpty()) {
                                            DropdownMenuItem(
                                                text = { Text("Katalog mdf_tebal belum dimuat (ketuk Muat Ulang)") },
                                                onClick = {
                                                    tebalMenuExpanded = false
                                                    onRefreshMdfSupport()
                                                }
                                            )
                                        } else {
                                            mdfTebalOptions.forEach { opt ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Text("${opt.nama} — ${AppHelpers.formatRupiahId(opt.harga)}")
                                                    },
                                                    onClick = {
                                                        selectedTebal = opt
                                                        tebalMenuExpanded = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedTextField(
                                        value = AppHelpers.formatRupiahId(selectedTebal?.harga ?: 0.0),
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text("Harga Otomatis") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.1f)
                                    )
                                    OutlinedTextField(
                                        value = newDetailQty,
                                        onValueChange = { newDetailQty = it },
                                        label = { Text("Jumlah *") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(0.9f)
                                            .testTag("penerimaan_mdf_detail_qty_input")
                                    )
                                    Button(
                                        onClick = {
                                            val chosen = selectedTebal
                                            val parsedQty = newDetailQty.replace(",", ".").toDoubleOrNull() ?: 0.0
                                            if (chosen == null) {
                                                validationError = "Pilih ketebalan MDF dari tabel mdf_tebal terlebih dahulu."
                                            } else if (parsedQty <= 0.0) {
                                                validationError = "Masukkan jumlah lembar (> 0)."
                                            } else {
                                                val tebalStr = if (chosen.tebal == chosen.tebal.toLong().toDouble()) {
                                                    chosen.tebal.toLong().toString()
                                                } else {
                                                    AppHelpers.formatDecimalId(chosen.tebal, 2)
                                                }
                                                val ukuranLabel = if (chosen.tebal > 0.0) "Ketebalan ${tebalStr}mm" else "-"
                                                draftDetails.add(
                                                    PenerimaanDetailEntity(
                                                        serverId = chosen.id,
                                                        penerimaanLocalId = existingItem?.localId ?: 0L,
                                                        idMasterServer = existingItem?.serverId,
                                                        kodeDetail = chosen.id.toString(),
                                                        namaBarang = chosen.nama,
                                                        ukuran = ukuranLabel,
                                                        qty = parsedQty,
                                                        satuan = "Lembar",
                                                        cbm = 0.0,
                                                        harga = chosen.harga,
                                                        subtotal = parsedQty * chosen.harga,
                                                        syncStatus = SyncStatus.LOCAL_DRAFT
                                                    )
                                                )
                                                newDetailQty = ""
                                                validationError = null
                                            }
                                        },
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("penerimaan_mdf_add_detail_button")
                                    ) {
                                        Icon(Icons.Rounded.Add, contentDescription = "Tambah Item MDF")
                                    }
                                }
                            }
                        }
                    }

                    // Tabel Detail MDF: NAMA MDF | JUMLAH | HARGA
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.small)
                            .testTag("penerimaan_mdf_detail_table")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(ext.teakAmber.copy(alpha = 0.24f))
                                .padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "NAMA MDF",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1.3f)
                            )
                            Text(
                                text = "JUMLAH",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.75f)
                            )
                            Text(
                                text = "HARGA",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(0.95f)
                            )
                            if (!isLocked) {
                                Spacer(modifier = Modifier.width(36.dp))
                            }
                        }
                        if (draftDetails.isEmpty()) {
                            Text(
                                text = "Belum ada detail item ketebalan MDF.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(12.dp)
                            )
                        } else {
                            draftDetails.forEachIndexed { idx, d ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .background(if (idx % 2 == 0) ext.zebraEven else ext.zebraOdd)
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = d.namaBarang,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1.3f)
                                    )
                                    Text(
                                        text = formatMdfQty(d.qty),
                                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.75f)
                                    )
                                    Text(
                                        text = AppHelpers.formatDecimalId(d.harga, 0),
                                        style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.weight(0.95f)
                                    )
                                    if (!isLocked) {
                                        IconButton(
                                            onClick = { draftDetails.removeAt(idx) },
                                            modifier = Modifier
                                                .size(36.dp)
                                                .testTag("penerimaan_mdf_delete_detail_$idx")
                                        ) {
                                            Icon(
                                                Icons.Rounded.Delete,
                                                contentDescription = "Hapus Detail MDF",
                                                tint = ext.systemRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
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
            } else {
                // Form standar modul operasional non-MDF (misalnya Aktivitas Rebusan)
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
                        onClick = { onSaveLocal(buildPreparedItem(), draftDetails.toList()) },
                        modifier = Modifier.testTag("penerimaan_form_save_button")
                    ) {
                        Text("Simpan")
                    }
                    Button(
                        onClick = {
                            val prepared = buildPreparedItem()
                            if (isMdf) {
                                if (prepared.tanggal.isBlank() || (prepared.idSup ?: 0L) <= 0L || prepared.supplierAtauBagian.isBlank() || draftDetails.isEmpty()) {
                                    validationError = "Pilih Tanggal, Supplier (*), dan minimal 1 detail ketebalan MDF sebelum kirim."
                                } else {
                                    onSyncAndLock(prepared, draftDetails.toList())
                                }
                            } else {
                                if (prepared.supplierAtauBagian.isBlank() || prepared.tanggal.isBlank() || prepared.jumlah <= 0.0) {
                                    validationError = "Lengkapi Tanggal, Supplier / Bagian (*), dan Jumlah (> 0) untuk kirim."
                                } else {
                                    onSyncAndLock(prepared, draftDetails.toList())
                                }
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

    if (showSupplierPicker) {
        MdfSupplierPickerDialog(
            suppliers = suppliers,
            onRefresh = onRefreshMdfSupport,
            onSelect = { sup ->
                selectedSupId = sup.idSup
                selectedSupCode = sup.kodeSup3Digit
                supplierAtauBagian = "${sup.namaSup} ${sup.kodeSup3Digit}"
                if (existingItem == null) {
                    val seqToUse = if (hasEditedKodeManually) {
                        AppHelpers.extractMdfSequence(kodeDokumen, currentYy) ?: nextMdfSequence
                    } else {
                        nextMdfSequence
                    }
                    kodeDokumen = AppHelpers.buildMdfDocCode(currentYy, sup.kodeSup3Digit, seqToUse)
                }
                showSupplierPicker = false
            },
            onDismiss = { showSupplierPicker = false }
        )
    }

    if (showPrintDialog) {
        val snapshotMaster = buildPreparedItem()
        val snapshotDetails = draftDetails.toList()
        MdfPrintOptionsDialog(
            master = snapshotMaster,
            details = snapshotDetails,
            companyAddress = companyAddress,
            onPrintThermal58 = {
                AppHelpers.printMdfThermalViaSystem(context, snapshotMaster, snapshotDetails, companyAddress, 58)
            },
            onPrintThermal80 = {
                AppHelpers.printMdfThermalViaSystem(context, snapshotMaster, snapshotDetails, companyAddress, 80)
            },
            onPrintA4 = {
                AppHelpers.printMdfA4Document(context, snapshotMaster, snapshotDetails, companyAddress)
            },
            onDismiss = { showPrintDialog = false }
        )
    }
}

@Composable
private fun MdfInfoPairRow(
    leftLabel: String,
    leftValue: String,
    rightLabel: String,
    rightValue: String
) {
    val ext = LocalKayuColors.current
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(leftLabel, style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
            Text(
                text = leftValue,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(rightLabel, style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
            Text(
                text = rightValue,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun MdfSupplierPickerDialog(
    suppliers: List<SupplierEntity>,
    onRefresh: () -> Unit,
    onSelect: (SupplierEntity) -> Unit,
    onDismiss: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(suppliers, query) {
        if (query.isBlank()) suppliers
        else suppliers.filter {
            it.namaSup.contains(query, ignoreCase = true) ||
                it.kodeSup3Digit.contains(query, ignoreCase = true)
        }
    }
    val ext = LocalKayuColors.current

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pilih Supplier MDF")
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat Ulang Supplier")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Cari nama atau kode supplier...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    Text(
                        text = "Daftar supplier belum tersedia. Ketuk tombol Muat Ulang di atas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = ext.textSecondary
                    )
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 280.dp)) {
                        itemsIndexed(filtered, key = { _, s -> s.idSup }) { _, sup ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelect(sup) }
                                    .padding(vertical = 10.dp, horizontal = 4.dp)
                            ) {
                                Text(
                                    text = "${sup.namaSup} (${sup.kodeSup3Digit})",
                                    style = MaterialTheme.typography.titleSmall
                                )
                            }
                            HorizontalDivider()
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun MdfPrintOptionsDialog(
    master: PenerimaanEntity,
    details: List<PenerimaanDetailEntity>,
    companyAddress: String,
    onPrintThermal58: () -> Unit,
    onPrintThermal80: () -> Unit,
    onPrintA4: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var btMac by remember { mutableStateOf("") }
    var btStatusMessage by remember { mutableStateOf<String?>(null) }
    var btPermissionGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S) }

    val sendEscPos: (String) -> Unit = { mac ->
        scope.launch {
            val text = AppHelpers.buildMdfThermalReceiptText(master, details, companyAddress, 32)
            val res = AppHelpers.sendEscPosBluetooth(context, mac, text)
            btStatusMessage = if (res.isSuccess) {
                "Berhasil mengirim struk ke printer Bluetooth."
            } else {
                res.exceptionOrNull()?.message ?: "Gagal mengirim ke printer Bluetooth."
            }
        }
    }

    val btLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        btPermissionGranted = granted
        if (granted && btMac.isNotBlank()) {
            sendEscPos(btMac.trim())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cetak Penerimaan MDF") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(onClick = onPrintThermal58, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = "Struk 58mm")
                    Spacer(Modifier.width(8.dp))
                    Text("Struk Thermal 58mm (PDF/Print)")
                }
                Button(onClick = onPrintThermal80, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = "Struk 80mm")
                    Spacer(Modifier.width(8.dp))
                    Text("Struk Thermal 80mm (PDF/Print)")
                }
                OutlinedButton(
                    onClick = onPrintA4,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("penerimaan_mdf_print_a4_button")
                ) {
                    Icon(Icons.Rounded.Description, contentDescription = "Arsip A4")
                    Spacer(Modifier.width(8.dp))
                    Text("Dokumen Resmi Penerimaan MDF (A4)")
                }
                HorizontalDivider()
                OutlinedTextField(
                    value = btMac,
                    onValueChange = { btMac = it },
                    label = { Text("MAC Printer Bluetooth (opsional)") },
                    placeholder = { Text("Contoh: 00:11:22:33:44:55") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !btPermissionGranted) {
                            btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                        } else if (btMac.isNotBlank()) {
                            sendEscPos(btMac.trim())
                        }
                    },
                    enabled = btMac.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = "Kirim ESC/POS")
                    Spacer(Modifier.width(8.dp))
                    Text("Kirim Langsung ESC/POS Bluetooth")
                }
                if (!btStatusMessage.isNullOrBlank()) {
                    Text(btStatusMessage!!, style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = AppHelpers.buildMdfThermalReceiptText(master, details, companyAddress, 32),
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("penerimaan_mdf_print_close_button")
            ) {
                Text("Tutup")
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
