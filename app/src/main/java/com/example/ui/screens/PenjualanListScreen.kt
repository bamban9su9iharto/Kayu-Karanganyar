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
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanJenis
import com.example.data.local.PenjualanKayuLogDetailEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.PenjualanWithKayuLogs
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.HasPenjualanKayuGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.PenjualanKayuDetailDialog
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Layar khusus modul Penjualan / Pemakaian Kayu Log, Papan, dan MDF
 * menggunakan entitas `PenjualanEntity` dan query MySQL terpisah serta filter bulanan (`produksi.sepekan`).
 */
@Composable
fun PenjualanListScreen(
    jenisPenjualan: String,
    moduleTitle: String,
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    items: List<PenjualanEntity>,
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onSaveItem: (PenjualanEntity) -> Unit,
    onLockItem: (PenjualanEntity) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    kayuDetailBundles: List<PenjualanWithKayuLogs> = emptyList(),
    onLoadKayuDetails: suspend (PenjualanEntity) -> List<PenjualanKayuLogDetailEntity> = { emptyList() },
    onDeleteKayuJual: (PenjualanEntity) -> Unit = { onDeleteItem(it.localId) },
    onAddKayuJual: () -> Unit = {},
    onOpenKayuJualForm: (Long) -> Unit = {},
    companyAddress: String = "PT Pijar Sukma — Karanganyar"
) {
    BackHandler { onHomeClick() }

    PenjualanListContent(
        jenisPenjualan = jenisPenjualan,
        moduleTitle = moduleTitle,
        session = session,
        connectionState = connectionState,
        periods = periods,
        selectedPeriod = selectedPeriod,
        items = items,
        isRefreshing = isRefreshing,
        onSelectPeriod = onSelectPeriod,
        onRefresh = onRefresh,
        onSyncAllReady = onSyncAllReady,
        onSaveItem = onSaveItem,
        onLockItem = onLockItem,
        onDeleteItem = onDeleteItem,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick,
        kayuDetailBundles = kayuDetailBundles,
        onLoadKayuDetails = onLoadKayuDetails,
        onDeleteKayuJual = onDeleteKayuJual,
        onAddKayuJual = onAddKayuJual,
        onOpenKayuJualForm = onOpenKayuJualForm,
        companyAddress = companyAddress
    )
}

@Composable
private fun PenjualanListContent(
    jenisPenjualan: String,
    moduleTitle: String,
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    items: List<PenjualanEntity>,
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onSaveItem: (PenjualanEntity) -> Unit,
    onLockItem: (PenjualanEntity) -> Unit,
    onDeleteItem: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    kayuDetailBundles: List<PenjualanWithKayuLogs>,
    onLoadKayuDetails: suspend (PenjualanEntity) -> List<PenjualanKayuLogDetailEntity>,
    onDeleteKayuJual: (PenjualanEntity) -> Unit,
    onAddKayuJual: () -> Unit,
    onOpenKayuJualForm: (Long) -> Unit,
    companyAddress: String
) {
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var showFormDialog by remember { mutableStateOf(false) }
    var activeEditingItem by remember { mutableStateOf<PenjualanEntity?>(null) }
    var activeKayuDetailBundle by remember { mutableStateOf<PenjualanWithKayuLogs?>(null) }
    val ext = LocalKayuColors.current
    val jenisMeta = remember(jenisPenjualan) { PenjualanJenis.fromKey(jenisPenjualan) }
    val isKayuModule = jenisPenjualan == PenjualanJenis.KAYU.key

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = moduleTitle,
            subtitle = "Penjualan PT Pijar Sukma",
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
                            onExpandedChange = { periodMenuExpanded = it },
                            onSelectPeriod = onSelectPeriod,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedButton(
                            onClick = onSyncAllReady,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("penjualan_sync_all_button")
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data Penjualan")
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Data")
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("penjualan_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data penjualan")
                        }
                        Button(
                            onClick = {
                                if (isKayuModule) {
                                    onAddKayuJual()
                                } else {
                                    activeEditingItem = null
                                    showFormDialog = true
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("penjualan_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Penjualan")
                            Spacer(Modifier.width(6.dp))
                            Text("Tambah")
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
                                onExpandedChange = { periodMenuExpanded = it },
                                onSelectPeriod = onSelectPeriod,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("penjualan_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data penjualan")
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
                                    .testTag("penjualan_sync_all_button")
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data Penjualan")
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim Data", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    if (isKayuModule) {
                                        onAddKayuJual()
                                    } else {
                                        activeEditingItem = null
                                        showFormDialog = true
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("penjualan_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah Penjualan")
                                Spacer(Modifier.width(6.dp))
                                Text("Tambah", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val scopedItems = remember(items, jenisPenjualan) {
                    items.filter { it.jenisPenjualan == jenisPenjualan }
                }
                val scopedKayuBundles = remember(kayuDetailBundles, scopedItems, isKayuModule) {
                    if (!isKayuModule) {
                        emptyList()
                    } else if (kayuDetailBundles.isNotEmpty()) {
                        kayuDetailBundles.filter { it.master.jenisPenjualan == jenisPenjualan }
                    } else {
                        scopedItems.map { PenjualanWithKayuLogs(master = it, logs = emptyList()) }
                    }
                }

                val totalQty = remember(scopedItems, scopedKayuBundles, isKayuModule) {
                    if (isKayuModule && scopedKayuBundles.isNotEmpty()) {
                        scopedKayuBundles.sumOf { b ->
                            if (b.logs.isNotEmpty()) b.logs.sumOf { it.cbmLog } else b.master.jumlah
                        }
                    } else {
                        scopedItems.sumOf { it.jumlah }
                    }
                }
                val totalRp = remember(scopedItems, scopedKayuBundles, isKayuModule) {
                    if (isKayuModule && scopedKayuBundles.isNotEmpty()) {
                        scopedKayuBundles.sumOf { b ->
                            if (b.logs.isNotEmpty()) b.logs.sumOf { it.rpJual } else b.master.nilaiRp
                        }
                    } else {
                        scopedItems.sumOf { it.nilaiRp }
                    }
                }
                val monthLabel = selectedPeriod?.wulan ?: "Periode Aktif"

                if (isKayuModule) {
                    HasPenjualanKayuGrid(
                        monthTitle = monthLabel,
                        moduleTitle = moduleTitle,
                        bundles = scopedKayuBundles,
                        onBundleClick = { bundle ->
                            if (bundle.master.syncStatus != SyncStatus.SYNCED_LOCKED) {
                                onOpenKayuJualForm(bundle.master.localId)
                            } else {
                                activeKayuDetailBundle = bundle
                            }
                        },
                        modifier = Modifier.weight(1f)
                    )
                } else {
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
                            Text(
                                text = "${scopedItems.size} Nota • ${AppHelpers.formatDecimalId(totalQty, 2)} ${jenisMeta.defaultUnit} • ${AppHelpers.formatRupiahId(totalRp)}",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    if (scopedItems.isEmpty()) {
                        AppleSectionCard {
                            Text(
                                text = "Belum ada catatan $moduleTitle pada periode $monthLabel. Tekan tombol Muat Ulang untuk menyinkronkan dari server atau Tambah untuk membuat catatan penjualan baru.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .testTag("penjualan_list"),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(
                                items = scopedItems,
                                key = { index, item ->
                                    if (item.localId > 0L) "penjualan_${item.localId}"
                                    else "mem_${index}_${item.jenisPenjualan}_${item.kodeDokumen}_${item.tanggal}"
                                }
                            ) { _, item ->
                                PenjualanCard(
                                    item = item,
                                    onClick = {
                                        activeEditingItem = item
                                        showFormDialog = true
                                    },
                                    onLockClick = { onLockItem(item) },
                                    onDeleteClick = { onDeleteItem(item.localId) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    activeKayuDetailBundle?.let { selectedBundle ->
        PenjualanKayuDetailDialog(
            initialBundle = selectedBundle,
            companyAddress = companyAddress,
            onLoadDetails = onLoadKayuDetails,
            onConfirmDelete = { master ->
                onDeleteKayuJual(master)
                activeKayuDetailBundle = null
            },
            onDismiss = { activeKayuDetailBundle = null }
        )
    }

    if (showFormDialog && !isKayuModule) {
        PenjualanFormDialog(
            jenisPenjualan = jenisPenjualan,
            moduleTitle = moduleTitle,
            defaultPrefix = jenisMeta.codePrefix,
            defaultUnit = jenisMeta.defaultUnit,
            session = session,
            existingItem = activeEditingItem,
            onSaveLocal = { prepared ->
                onSaveItem(prepared)
                showFormDialog = false
                activeEditingItem = null
            },
            onSyncAndLock = { prepared ->
                onLockItem(prepared)
                showFormDialog = false
                activeEditingItem = null
            },
            onDelete = { localId ->
                onDeleteItem(localId)
                showFormDialog = false
                activeEditingItem = null
            },
            onDismiss = {
                showFormDialog = false
                activeEditingItem = null
            }
        )
    }
}

@Composable
private fun PenjualanCard(
    item: PenjualanEntity,
    onClick: () -> Unit,
    onLockClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    AppleSectionCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("penjualan_card_${item.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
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
                    text = "${item.tanggal} • ${item.pembeli}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.spesifikasi} (${AppHelpers.formatDecimalId(item.jumlah, 2)} ${item.satuan})",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (item.catatan.isNotBlank()) {
                    Text(
                        text = item.catatan,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary,
                        maxLines = 1,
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
                    style = TabularNumberStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = ext.teakAmber
                )
                if (item.syncStatus != SyncStatus.SYNCED_LOCKED) {
                    Row {
                        IconButton(
                            onClick = onLockClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("penjualan_sync_${item.localId}")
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
                                .testTag("penjualan_delete_${item.localId}")
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Hapus Penjualan",
                                tint = ext.systemRed
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PenjualanFormDialog(
    jenisPenjualan: String,
    moduleTitle: String,
    defaultPrefix: String,
    defaultUnit: String,
    session: ActiveUserSession,
    existingItem: PenjualanEntity?,
    onSaveLocal: (PenjualanEntity) -> Unit,
    onSyncAndLock: (PenjualanEntity) -> Unit,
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
    var pembeli by remember(existingItem) {
        mutableStateOf(existingItem?.pembeli.orEmpty())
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

    val specLabel = when (jenisPenjualan) {
        PenjualanJenis.KAYU.key -> "Jenis Kayu / Grade"
        PenjualanJenis.PAPAN.key -> "Ukuran / Jenis Papan"
        else -> "Ukuran / Ketebalan MDF"
    }

    fun buildPreparedItem(): PenjualanEntity {
        val parsedQty = qty.replace(",", ".").toDoubleOrNull() ?: 0.0
        val parsedNilai = nilai.replace(",", ".").toDoubleOrNull() ?: 0.0
        return PenjualanEntity(
            localId = existingItem?.localId ?: 0L,
            serverId = existingItem?.serverId,
            jenisPenjualan = jenisPenjualan,
            kodeDokumen = kodeDokumen.trim().ifBlank { initialDocCode },
            tanggal = tanggal.trim().ifBlank { AppHelpers.todayIsoDate() },
            pembeli = pembeli.trim(),
            spesifikasi = spek.trim().ifBlank { "-" },
            jumlah = parsedQty,
            satuan = satuan.trim().ifBlank { defaultUnit },
            nilaiRp = parsedNilai,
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
                        text = "Dokumen penjualan ini sudah tersinkronisasi dengan server dan TERKUNCI PENUH.",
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
                    modifier = Modifier.fillMaxWidth().testTag("penjualan_form_kode_input")
                )
                OutlinedTextField(
                    value = tanggal,
                    onValueChange = { if (!isLocked) tanggal = it },
                    readOnly = isLocked,
                    label = { Text("Tanggal (yyyy-MM-dd) (*)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penjualan_form_tanggal_input")
                )
                OutlinedTextField(
                    value = pembeli,
                    onValueChange = { if (!isLocked) pembeli = it },
                    readOnly = isLocked,
                    label = { Text("Pembeli / Tujuan (*)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penjualan_form_pembeli_input")
                )
                OutlinedTextField(
                    value = spek,
                    onValueChange = { if (!isLocked) spek = it },
                    readOnly = isLocked,
                    label = { Text(specLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penjualan_form_spek_input")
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
                        modifier = Modifier.weight(1.2f).testTag("penjualan_form_qty_input")
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { if (!isLocked) satuan = it },
                        readOnly = isLocked,
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("penjualan_form_satuan_input")
                    )
                }
                OutlinedTextField(
                    value = nilai,
                    onValueChange = { if (!isLocked) nilai = it },
                    readOnly = isLocked,
                    label = { Text("Nilai Total (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penjualan_form_nilai_input")
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { if (!isLocked) catatan = it },
                    readOnly = isLocked,
                    label = { Text("Catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("penjualan_form_catatan_input")
                )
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
                Button(onClick = onDismiss, modifier = Modifier.testTag("penjualan_form_close_button")) {
                    Text("Tutup")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSaveLocal(buildPreparedItem()) },
                        modifier = Modifier.testTag("penjualan_form_save_button")
                    ) {
                        Text("Simpan")
                    }
                    Button(
                        onClick = {
                            val prepared = buildPreparedItem()
                            if (prepared.pembeli.isBlank() || prepared.tanggal.isBlank() || prepared.jumlah <= 0.0) {
                                validationError = "Lengkapi Tanggal, Pembeli / Tujuan (*), dan Jumlah (> 0) untuk kirim."
                            } else {
                                onSyncAndLock(prepared)
                            }
                        },
                        modifier = Modifier.testTag("penjualan_form_sync_button")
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
                            modifier = Modifier.testTag("penjualan_form_delete_button")
                        ) {
                            Text("Hapus", color = ext.systemRed)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("penjualan_form_cancel_button")
                    ) {
                        Text("Batal")
                    }
                }
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Penjualan List Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun PenjualanListScreenPreview() {
    val samplePeriod = SepekanPeriodEntity(
        wulan = "Desember 2026",
        tglAwal = "2026-12-01",
        tglAkhir = "2026-12-31",
        sortOrder = 0
    )
    val sampleItems = listOf(
        PenjualanEntity(
            localId = 1L,
            serverId = 501L,
            jenisPenjualan = PenjualanJenis.KAYU.key,
            kodeDokumen = "JLK-1024",
            tanggal = "2026-12-02",
            pembeli = "PT Mebel Nusantara",
            spesifikasi = "Bayur A5 Grade Export",
            jumlah = 12.5,
            satuan = "m³",
            nilaiRp = 28500000.0,
            catatan = "Muat armada 1",
            operatorNama = "Budi Penjualan",
            syncStatus = SyncStatus.SYNCED_LOCKED
        ),
        PenjualanEntity(
            localId = 2L,
            jenisPenjualan = PenjualanJenis.KAYU.key,
            kodeDokumen = "JLK-1025",
            tanggal = "2026-12-02",
            pembeli = "CV Jati Mulya",
            spesifikasi = "Mahoni A4",
            jumlah = 6.2,
            satuan = "m³",
            nilaiRp = 12400000.0,
            catatan = "Siap kirim",
            operatorNama = "Budi Penjualan",
            syncStatus = SyncStatus.READY_TO_SYNC
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        PenjualanListScreen(
            jenisPenjualan = PenjualanJenis.KAYU.key,
            moduleTitle = "Penjualan Kayu Log",
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Penjualan",
                nik = "PJ01",
                permPenjualan = true
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            items = sampleItems,
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onSyncAllReady = {},
            onSaveItem = {},
            onLockItem = {},
            onDeleteItem = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}
