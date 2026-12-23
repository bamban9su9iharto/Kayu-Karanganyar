package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.KayuLogEntity
import com.example.data.local.SessionAndConfigEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.TimberKayuFilter
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.AppRepository
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.BarcodeScannerDialog
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.RequiredFieldLabel
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.TeliFormUiState
import com.example.ui.viewmodel.TeliFormViewModel
import kotlinx.coroutines.launch

/**
 * Layar Insert / Modify / Audit Teli Kayu Log (Bayur, Mahoni, Jati).
 * - Mendukung mode Insert dan Modified dengan caption adaptif
 * - Validasi field wajib (*) agar nota tak lengkap tertahan di SQLite lokal
 * - Penguncian Penuh (`SYNCED_LOCKED`) setelah Sync Online ke MySQL
 * - ComboBox Supplier lazy-scroll per 7 baris dengan auto-fill Lokasi & Asal terakhir
 * - Cetak dua versi: Struk Thermal (58mm/80mm + Bluetooth) dan Dokumen Arsip A4 (PDF)
 */
@Composable
fun TeliFormScreen(
    notaLocalId: Long,
    initialKayu: String,
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onBackToList: () -> Unit,
    teliViewModel: TeliFormViewModel? = if (LocalInspectionMode.current) null else viewModel()
) {
    BackHandler { onBackToList() }

    if (teliViewModel == null) {
        val (previewFilter, previewWood) = remember(initialKayu) {
            TimberKayuFilter.resolveInitialKayu(initialKayu)
        }
        val previewState = remember(previewFilter, previewWood, session.nama) {
            TeliFormUiState(
                kayuFilter = previewFilter,
                selectedMasterKayu = previewWood,
                defaultKayu = previewWood,
                nota = com.example.data.local.KayuMasukEntity(
                    kodeNota = "${AppHelpers.notaPrefixForKayu(previewWood)}26095-0001",
                    tgl = AppHelpers.todayIsoDate(),
                    weekNumber = 49,
                    hariLabel = "03/12 Kamis",
                    wulanLabel = "Desember 2026",
                    idSup = 2012000000091L,
                    namaSup = "Barokah (SUPA'AT) 095",
                    kodeSup3Digit = "095",
                    lokasi = "KECAPI",
                    gudang = "KARANG ANYAR",
                    asal = "Jepara",
                    adminTeli = session.nama,
                    jmlPcs = 1,
                    totalCbm = 0.118,
                    totalRp = 155000.0
                ),
                logs = listOf(
                    KayuLogEntity(
                        notaLocalId = 0L,
                        kodeLog = AppHelpers.buildKodeLog(previewWood, 1),
                        nomerBarcode = "2600000000018",
                        kayu = previewWood,
                        tipeLog = "A5",
                        panjang = 260.0,
                        diameter = 24.0,
                        cbmLog = 0.118,
                        rpBeli = 155000.0
                    )
                )
            )
        }
        TeliFormContent(
            uiState = previewState,
            session = session,
            config = config,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick,
            onOpenSupplierPicker = {},
            onSelectMasterKayu = {},
            onUpdateHeaderFields = { _, _, _, _ -> },
            onSaveLocal = {},
            onSyncOnline = {},
            onDeleteNota = {},
            onAddLogItem = { _, _, _, _, _ -> },
            onRemoveLogItem = {},
            onLookupPrice = { _, _ -> 0.0 },
            onSearchSuppliers = {},
            onLoadMoreSuppliers = {},
            onRefreshSuppliers = {},
            onSelectSupplier = {},
            onClearMessage = {}
        )
        return
    }

    val uiState by teliViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(notaLocalId, initialKayu) {
        teliViewModel.initializeForm(
            notaLocalId = notaLocalId,
            initialKayu = initialKayu,
            fallbackAdminName = session.nama.ifBlank { session.userName }
        )
    }

    LaunchedEffect(uiState.deletedSuccessfully) {
        if (uiState.deletedSuccessfully) {
            onBackToList()
        }
    }

    TeliFormContent(
        uiState = uiState,
        session = session,
        config = config,
        connectionState = connectionState,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick,
        onOpenSupplierPicker = teliViewModel::openSupplierPicker,
        onSelectMasterKayu = teliViewModel::selectMasterKayu,
        onUpdateHeaderFields = teliViewModel::updateHeaderFields,
        onUpdateAdminTeli = teliViewModel::updateAdminTeli,
        onRefreshAdminTeli = teliViewModel::refreshAdminTeliOptions,
        onSaveLocal = teliViewModel::saveToLocalSqlite,
        onSyncOnline = teliViewModel::syncOnlineAndLock,
        onDeleteNota = teliViewModel::deleteNota,
        onAddLogItem = { kayu, tipe, p, d, rp -> teliViewModel.addLogItem(kayu, tipe, p, d, rp) },
        onAddLogItemWithKode = { kayu, kodeLog, tipe, p, d, rp ->
            teliViewModel.addLogItem(kayu, tipe, p, d, rp, kodeLog)
        },
        onAddLogItemFull = { kayu, kodeLog, tipe, p, d, rpBeli, rpJual, kategori, panjangKayu ->
            teliViewModel.addLogItem(kayu, tipe, p, d, rpBeli, kodeLog, rpJual, kategori, panjangKayu)
        },
        onRemoveLogItem = teliViewModel::removeLogItem,
        onLookupPrice = { kayu, tipe -> teliViewModel.previewNextPrice(kayu, tipe) },
        onLookupHargaRate = { kayu, tipe -> teliViewModel.previewKayuHargaRate(kayu, tipe) },
        onLookupCbm = { p, d -> teliViewModel.previewKayuCbm(p, d) },
        onLookupNextKodeLog = { kayu -> teliViewModel.previewNextKodeLog(kayu) },
        onSearchSuppliers = teliViewModel::searchSuppliers,
        onLoadMoreSuppliers = teliViewModel::loadMoreSuppliers,
        onRefreshSuppliers = { teliViewModel.refreshSuppliersList(keepQuery = true) },
        onSelectSupplier = teliViewModel::selectSupplier,
        onClearMessage = teliViewModel::clearMessage
    )
}

@Composable
internal fun TeliFormContent(
    uiState: TeliFormUiState,
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onOpenSupplierPicker: () -> Unit,
    onSelectMasterKayu: (String) -> Unit,
    onUpdateHeaderFields: (tgl: String?, lokasi: String?, gudang: String?, asal: String?) -> Unit,
    onSaveLocal: () -> Unit,
    onSyncOnline: () -> Unit,
    onDeleteNota: () -> Unit,
    onAddLogItem: (kayu: String, tipe: String, p: Double, d: Double, rp: Double) -> Unit,
    onRemoveLogItem: (Int) -> Unit,
    onLookupPrice: suspend (kayu: String, tipe: String) -> Double,
    onSearchSuppliers: (String) -> Unit,
    onLoadMoreSuppliers: () -> Unit,
    onRefreshSuppliers: () -> Unit,
    onSelectSupplier: (SupplierEntity) -> Unit,
    onClearMessage: () -> Unit,
    onUpdateAdminTeli: (String) -> Unit = {},
    onRefreshAdminTeli: () -> Unit = {},
    onLookupNextKodeLog: suspend (kayu: String) -> String = { AppHelpers.buildKodeLog(it, 1) },
    onAddLogItemWithKode: ((kayu: String, kodeLog: String, tipe: String, p: Double, d: Double, rp: Double) -> Unit)? = null,
    onLookupHargaRate: suspend (kayu: String, tipe: String) -> AppRepository.KayuHargaRate = { kayu, tipe ->
        AppRepository.KayuHargaRate(hargaBeli = onLookupPrice(kayu, tipe), hargaJual = 0.0)
    },
    onLookupCbm: suspend (panjang: Double, diameter: Double) -> AppRepository.KayuCbmLookupResult = { p, d ->
        AppRepository.KayuCbmLookupResult(
            cbm = AppHelpers.calculateCbmLog(p, d),
            fromMasterTable = false
        )
    },
    onAddLogItemFull: ((kayu: String, kodeLog: String, tipe: String, p: Double, d: Double, rpBeli: Double, rpJual: Double, kategori: String, panjangKayu: Double) -> Unit)? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val ext = LocalKayuColors.current

    var showSupplierDialog by remember { mutableStateOf(false) }
    var addLogKayuTarget by remember { mutableStateOf<String?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var btStatusMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = uiState.formCaption,
            subtitle = "Teli Kayu Log • Admin: ${uiState.nota.adminTeli.ifBlank { session.nama }}",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isWide = maxWidth >= 720.dp

            if (isWide) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .weight(0.95f)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        TeliLockBannerIfAny(uiState = uiState)
                        TeliMasterCard(
                            uiState = uiState,
                            onPickSupplier = {
                                onOpenSupplierPicker()
                                showSupplierDialog = true
                            },
                            onSelectMasterKayu = onSelectMasterKayu,
                            onUpdateHeader = onUpdateHeaderFields,
                            onUpdateAdminTeli = onUpdateAdminTeli,
                            onRefreshAdminTeli = onRefreshAdminTeli
                        )
                        TeliSummaryAndActions(
                            uiState = uiState,
                            onSaveLocal = onSaveLocal,
                            onSyncOnline = onSyncOnline,
                            onPrint = { showPrintDialog = true },
                            onDelete = { showDeleteConfirm = true }
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        TeliAddSingleKayuButton(
                            selectedKayu = uiState.selectedMasterKayu,
                            isLocked = uiState.isLocked,
                            onAddClick = { addLogKayuTarget = uiState.selectedMasterKayu }
                        )
                        TeliLogListPanel(
                            selectedKayu = uiState.selectedMasterKayu,
                            logs = uiState.logs,
                            isLocked = uiState.isLocked,
                            onRemoveLog = onRemoveLogItem,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { TeliLockBannerIfAny(uiState = uiState) }
                    item {
                        TeliMasterCard(
                            uiState = uiState,
                            onPickSupplier = {
                                onOpenSupplierPicker()
                                showSupplierDialog = true
                            },
                            onSelectMasterKayu = onSelectMasterKayu,
                            onUpdateHeader = onUpdateHeaderFields,
                            onUpdateAdminTeli = onUpdateAdminTeli,
                            onRefreshAdminTeli = onRefreshAdminTeli
                        )
                    }
                    item {
                        TeliAddSingleKayuButton(
                            selectedKayu = uiState.selectedMasterKayu,
                            isLocked = uiState.isLocked,
                            onAddClick = { addLogKayuTarget = uiState.selectedMasterKayu }
                        )
                    }
                    if (uiState.logs.isEmpty()) {
                        item {
                            AppleSectionCard {
                                Text(
                                    text = "Belum ada batang log. Tekan + Tambah Kayu ${uiState.selectedMasterKayu} di atas.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.textSecondary
                                )
                            }
                        }
                    } else {
                        itemsIndexed(uiState.logs, key = { idx, item -> "${item.kodeLog}_$idx" }) { index, log ->
                            TeliLogRowCard(
                                index = index,
                                log = log,
                                isLocked = uiState.isLocked,
                                onDelete = { onRemoveLogItem(index) }
                            )
                        }
                    }
                    item {
                        TeliSummaryAndActions(
                            uiState = uiState,
                            onSaveLocal = onSaveLocal,
                            onSyncOnline = onSyncOnline,
                            onPrint = { showPrintDialog = true },
                            onDelete = { showDeleteConfirm = true }
                        )
                    }
                }
            }
        }
    }

    if (showSupplierDialog) {
        SupplierPickerDialog(
            suppliers = uiState.suppliersPage,
            query = uiState.supplierQuery,
            canLoadMore = uiState.canLoadMoreSuppliers,
            isLoading = uiState.isLoadingSuppliers,
            errorMessage = uiState.supplierLoadError,
            onQueryChange = onSearchSuppliers,
            onLoadMore = onLoadMoreSuppliers,
            onRefresh = onRefreshSuppliers,
            onSelect = {
                onSelectSupplier(it)
                showSupplierDialog = false
            },
            onDismiss = { showSupplierDialog = false }
        )
    }

    addLogKayuTarget?.let { targetKayu ->
        AddLogDialog(
            kayu = targetKayu,
            onLookupNextKodeLog = { onLookupNextKodeLog(targetKayu) },
            onLookupHargaRate = { tipe -> onLookupHargaRate(targetKayu, tipe) },
            onLookupCbm = { p, d -> onLookupCbm(p, d) },
            onConfirm = { kodeLog, tipe, p, d, rpBeli, rpJual, kategori, panjangKayu ->
                when {
                    onAddLogItemFull != null -> onAddLogItemFull(
                        targetKayu, kodeLog, tipe, p, d, rpBeli, rpJual, kategori, panjangKayu
                    )
                    onAddLogItemWithKode != null -> onAddLogItemWithKode(targetKayu, kodeLog, tipe, p, d, rpBeli)
                    else -> onAddLogItem(targetKayu, tipe, p, d, rpBeli)
                }
                addLogKayuTarget = null
            },
            onDismiss = { addLogKayuTarget = null }
        )
    }

    if (showPrintDialog) {
        val companyAddr = config.alamatPerusahaan.ifBlank { "PT Pijar Sukma — Karanganyar" }
        PrintOptionsDialog(
            uiState = uiState,
            companyAddress = companyAddr,
            btStatusMessage = btStatusMessage,
            onPrintThermal58 = {
                AppHelpers.printThermalViaSystem(context, uiState.nota, uiState.logs, companyAddr, 58)
            },
            onPrintThermal80 = {
                AppHelpers.printThermalViaSystem(context, uiState.nota, uiState.logs, companyAddr, 80)
            },
            onPrintA4 = {
                AppHelpers.printA4NotaDocument(context, uiState.nota, uiState.logs, companyAddr)
            },
            onSendBluetooth = { mac ->
                scope.launch {
                    val text = AppHelpers.buildThermalReceiptText(uiState.nota, uiState.logs, companyAddr, 32)
                    val res = AppHelpers.sendEscPosBluetooth(context, mac, text)
                    btStatusMessage = if (res.isSuccess) "Struk berhasil dikirim ke printer Bluetooth."
                    else res.exceptionOrNull()?.message
                }
            },
            onDismiss = { showPrintDialog = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Nota Lokal?") },
            text = { Text("Penghapusan akan menghapus seluruh detail log terlebih dahulu, lalu menghapus nota ${uiState.nota.kodeNota}.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteNota()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    uiState.message?.let { msg ->
        AlertDialog(
            onDismissRequest = onClearMessage,
            title = { Text("Informasi Nota") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = onClearMessage) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun TeliLockBannerIfAny(uiState: TeliFormUiState) {
    val ext = LocalKayuColors.current
    if (uiState.isLocked) {
        Surface(
            color = ext.systemGreen.copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ext.systemGreen.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Lock, contentDescription = "Terkunci", tint = ext.systemGreen)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "Nota telah tercatat di pusat data perusahaan dan TERKUNCI PENUH untuk menjaga integritas audit pabrik.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    } else if (!uiState.validation.isCompleteForServer) {
        Surface(
            color = ext.systemOrange.copy(alpha = 0.14f),
            shape = MaterialTheme.shapes.medium,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ext.systemOrange.copy(alpha = 0.4f), MaterialTheme.shapes.medium)
        ) {
            Text(
                text = "Isian bertanda (*) wajib lengkap sebelum dikirim ke pusat data: ${uiState.validation.missingFields.joinToString(", ")}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(12.dp)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TeliMasterCard(
    uiState: TeliFormUiState,
    onPickSupplier: () -> Unit,
    onSelectMasterKayu: (String) -> Unit,
    onUpdateHeader: (tgl: String?, lokasi: String?, gudang: String?, asal: String?) -> Unit,
    onUpdateAdminTeli: (String) -> Unit = {},
    onRefreshAdminTeli: () -> Unit = {}
) {
    val nota = uiState.nota
    val locked = uiState.isLocked
    val canChangeKayu = !uiState.isMasterKayuLocked
    var kayuDropdownExpanded by remember { mutableStateOf(false) }
    val kayuInteractionSource = remember { MutableInteractionSource() }
    var adminDropdownExpanded by remember { mutableStateOf(false) }
    var filterAdminByQuery by remember { mutableStateOf(false) }
    val filteredAdminOptions = remember(nota.adminTeli, uiState.adminTeliOptions, filterAdminByQuery) {
        val q = nota.adminTeli.trim()
        if (!filterAdminByQuery || q.isBlank()) uiState.adminTeliOptions
        else uiState.adminTeliOptions.filter { it.contains(q, ignoreCase = true) }
    }
    val ext = LocalKayuColors.current

    LaunchedEffect(kayuInteractionSource, canChangeKayu) {
        kayuInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release && canChangeKayu) {
                kayuDropdownExpanded = true
            }
        }
    }

    AppleSectionCard(title = "Data Master Penerimaan") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text("NO. NOTA (AUTO)", style = MaterialTheme.typography.labelSmall)
                Text(
                    text = nota.kodeNota,
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleLarge.fontSize
                    ),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("master_kode_nota_text")
                )
            }
            NotaSyncBadge(status = nota.syncStatus)
        }

        Spacer(modifier = Modifier.height(12.dp))
        RequiredFieldLabel("Supplier (Urutan Tersering)")
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = onPickSupplier,
            enabled = !locked,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("pick_supplier_button")
        ) {
            Text(
                text = nota.namaSup.ifBlank { "Pilih Supplier..." },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pilih Supplier")
        }

        Spacer(modifier = Modifier.height(10.dp))
        RequiredFieldLabel("Penerima / Gudang")
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("gudang_selector_row"),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AppHelpers.GUDANG_OPTIONS.forEach { g ->
                val isSelected = nota.gudang.equals(g, ignoreCase = true)
                val containerColor = when {
                    isSelected -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surface
                }
                val contentColor = when {
                    isSelected -> MaterialTheme.colorScheme.onPrimary
                    locked -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.45f)
                    else -> MaterialTheme.colorScheme.onSurface
                }
                val borderColor = if (isSelected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
                }
                Surface(
                    color = containerColor,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .border(1.dp, borderColor, RoundedCornerShape(8.dp))
                        .selectable(
                            selected = isSelected,
                            enabled = !locked,
                            role = Role.RadioButton,
                            onClick = { onUpdateHeader(null, null, g, null) }
                        )
                        .testTag("gudang_option_${g.lowercase().replace(" ", "_")}")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = g,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = contentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        RequiredFieldLabel("Jenis Kayu")
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = uiState.selectedMasterKayu,
                onValueChange = {},
                readOnly = true,
                enabled = canChangeKayu,
                singleLine = true,
                interactionSource = kayuInteractionSource,
                trailingIcon = {
                    IconButton(
                        onClick = { if (canChangeKayu) kayuDropdownExpanded = true },
                        enabled = canChangeKayu,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowDropDown,
                            contentDescription = "Pilih Jenis Kayu"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("master_kayu_combobox")
            )
            DropdownMenu(
                expanded = canChangeKayu && kayuDropdownExpanded,
                onDismissRequest = { kayuDropdownExpanded = false },
                modifier = Modifier.testTag("master_kayu_dropdown")
            ) {
                uiState.availableKayuOptions.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            kayuDropdownExpanded = false
                            onSelectMasterKayu(option)
                        },
                        modifier = Modifier.testTag("master_kayu_option_${option.lowercase()}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Admin Teli",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = nota.adminTeli,
                onValueChange = { value ->
                    if (!locked) {
                        onUpdateAdminTeli(value)
                        filterAdminByQuery = true
                        adminDropdownExpanded = true
                    }
                },
                enabled = !locked,
                singleLine = true,
                placeholder = { Text("Pilih riwayat atau ketik nama Admin Teli...") },
                trailingIcon = {
                    IconButton(
                        onClick = {
                            if (!locked) {
                                filterAdminByQuery = false
                                val nextExpanded = !adminDropdownExpanded
                                adminDropdownExpanded = nextExpanded
                                if (nextExpanded) {
                                    onRefreshAdminTeli()
                                }
                            }
                        },
                        enabled = !locked,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("teli_admin_dropdown_toggle")
                    ) {
                        Icon(
                            imageVector = if (adminDropdownExpanded) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                            contentDescription = "Daftar Admin Teli"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("teli_admin_input")
            )
            if (!locked && adminDropdownExpanded) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            MaterialTheme.shapes.small
                        )
                        .testTag("teli_admin_dropdown_list")
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Riwayat Admin Teli (${filteredAdminOptions.size})",
                                style = MaterialTheme.typography.labelSmall,
                                color = ext.textSecondary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = onRefreshAdminTeli,
                                    enabled = !uiState.isLoadingAdminTeli,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("refresh_admin_teli_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Muat ulang Admin Teli",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                TextButton(
                                    onClick = { adminDropdownExpanded = false }
                                ) {
                                    Text("Tutup", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        if (uiState.isLoadingAdminTeli) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
                        }
                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                        if (filteredAdminOptions.isEmpty()) {
                            Text(
                                text = "Belum ada riwayat cocok. Anda dapat mengetik manual di atas.",
                                style = MaterialTheme.typography.bodySmall,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        } else {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 170.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                filteredAdminOptions.forEachIndexed { idx, option ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                                    }
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable {
                                                onUpdateAdminTeli(option)
                                                filterAdminByQuery = false
                                                adminDropdownExpanded = false
                                            }
                                            .padding(horizontal = 12.dp, vertical = 11.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = option,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        if (nota.adminTeli.trim().equals(option.trim(), ignoreCase = true)) {
                                            Text(
                                                text = "Dipilih",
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
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                RequiredFieldLabel("Tanggal (yyyy-MM-dd)")
                OutlinedTextField(
                    value = nota.tgl,
                    onValueChange = { if (!locked) onUpdateHeader(it, null, null, null) },
                    enabled = !locked,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("teli_tgl_input")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                RequiredFieldLabel("Lokasi Penerimaan")
                OutlinedTextField(
                    value = nota.lokasi,
                    onValueChange = { if (!locked) onUpdateHeader(null, it, null, null) },
                    enabled = !locked,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("teli_lokasi_input")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        RequiredFieldLabel("Asal Kayu")
        OutlinedTextField(
            value = nota.asal,
            onValueChange = { if (!locked) onUpdateHeader(null, null, null, it) },
            enabled = !locked,
            singleLine = true,
            placeholder = { Text("Otomatis dari transaksi supplier sebelumnya") },
            modifier = Modifier
                .fillMaxWidth()
                .testTag("teli_asal_input")
        )
    }
}

@Composable
private fun TeliAddSingleKayuButton(
    selectedKayu: String,
    isLocked: Boolean,
    onAddClick: () -> Unit
) {
    Button(
        onClick = onAddClick,
        enabled = !isLocked,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .testTag("add_log_button")
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Tambah Kayu $selectedKayu",
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text("Tambah Kayu $selectedKayu", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TeliLogListPanel(
    selectedKayu: String,
    logs: List<KayuLogEntity>,
    isLocked: Boolean,
    onRemoveLog: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    AppleSectionCard(title = "Detail Batang Log (${logs.size} Pcs)", modifier = modifier) {
        if (logs.isEmpty()) {
            Text(
                text = "Belum ada detail kayu log. Tekan + Tambah Kayu $selectedKayu.",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(logs, key = { idx, item -> "${item.kodeLog}_$idx" }) { index, log ->
                    TeliLogRowCard(
                        index = index,
                        log = log,
                        isLocked = isLocked,
                        onDelete = { onRemoveLog(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun TeliLogRowCard(
    index: Int,
    log: KayuLogEntity,
    isLocked: Boolean,
    onDelete: () -> Unit
) {
    val ext = LocalKayuColors.current
    val bg = if (index % 2 == 0) ext.zebraEven else ext.zebraOdd
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val kategoriSuffix = if (log.kategori.equals("Kempleng", ignoreCase = true)) {
                    " • ${log.kategori}"
                } else {
                    ""
                }
                Text(
                    text = "${log.kodeLog} • ${log.kayu} (${log.tipeLog})$kategoriSuffix",
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.bodyMedium.fontSize
                    ),
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = "P: ${AppHelpers.formatDecimalId(log.panjang, 2)} | D: ${AppHelpers.formatDecimalId(log.diameter, 2)} | CBM: ${AppHelpers.formatCbmId(log.cbmLog)}",
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                color = MaterialTheme.colorScheme.primary
            )
            val jualSuffix = if (log.rpJual > 0.0) " • Jual: ${AppHelpers.formatRupiahId(log.rpJual)}" else ""
            Text(
                text = "BC: ${log.nomerBarcode} • ${AppHelpers.formatRupiahId(log.rpBeli)}$jualSuffix",
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = ext.textSecondary
            )
        }
        if (!isLocked) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_log_$index")
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Hapus log", tint = ext.systemRed)
            }
        }
    }
}

@Composable
private fun TeliSummaryAndActions(
    uiState: TeliFormUiState,
    onSaveLocal: () -> Unit,
    onSyncOnline: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    val nota = uiState.nota
    val ext = LocalKayuColors.current

    AppleSectionCard(title = "Ringkasan & Audit") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Total Pcs", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = "${AppHelpers.formatIntId(nota.jmlPcs)} btg",
                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.titleMedium.fontSize)
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total Volume", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = "${AppHelpers.formatCbmId(nota.totalCbm)} m³",
                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total Harga", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = AppHelpers.formatRupiahId(nota.totalRp),
                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.titleMedium.fontSize),
                    color = ext.teakAmber
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (!uiState.isLocked) {
                OutlinedButton(
                    onClick = onSaveLocal,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("save_local_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = "Simpan Sementara", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simpan", maxLines = 1)
                }

                Button(
                    onClick = onSyncOnline,
                    enabled = !uiState.isSyncing,
                    modifier = Modifier
                        .weight(1.1f)
                        .height(48.dp)
                        .testTag("sync_lock_button")
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                    } else {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = "Kirim & Kunci", modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Kirim & Kunci", maxLines = 1)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPrint,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("print_nota_button")
            ) {
                Icon(Icons.Rounded.Print, contentDescription = "Cetak Nota", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Print Thermal / A4", maxLines = 1)
            }
            if (!uiState.isLocked) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.systemRed),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("delete_nota_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus Nota")
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus")
                }
            }
        }
    }
}

@Composable
private fun SupplierPickerDialog(
    suppliers: List<SupplierEntity>,
    query: String,
    canLoadMore: Boolean,
    isLoading: Boolean,
    errorMessage: String?,
    onQueryChange: (String) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onSelect: (SupplierEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Pilih Supplier", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier.testTag("refresh_suppliers_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang daftar supplier")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text("Cari nama supplier...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(4.dp))
                Box(modifier = Modifier.fillMaxWidth().height(4.dp)) {
                    if (isLoading) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                when {
                    suppliers.isEmpty() && isLoading -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.height(8.dp))
                            Text("Memuat data supplier terakhir...", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    suppliers.isEmpty() -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = errorMessage ?: "Data supplier belum tersedia.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = onRefresh) {
                                Text("Muat Ulang Supplier")
                            }
                        }
                    }
                    else -> {
                        LazyColumn(modifier = Modifier.height(260.dp)) {
                            itemsIndexed(suppliers, key = { _, s -> s.idSup }) { _, sup ->
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { onSelect(sup) }
                                        .padding(vertical = 10.dp, horizontal = 6.dp)
                                ) {
                                    Text(
                                        text = "${sup.namaSup} (${sup.kodeSup3Digit})",
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    val metaParts = listOfNotNull(
                                        sup.lastLokasi.takeIf { it.isNotBlank() }?.let { "Lokasi: $it" },
                                        sup.lastAsal.takeIf { it.isNotBlank() }?.let { "Asal: $it" }
                                    )
                                    if (metaParts.isNotEmpty()) {
                                        Text(
                                            text = metaParts.joinToString(" • "),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = ext.textSecondary
                                        )
                                    }
                                }
                                HorizontalDivider()
                            }
                            if (canLoadMore) {
                                item {
                                    TextButton(
                                        onClick = onLoadMore,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text("Muat 7 Supplier Berikutnya...")
                                    }
                                }
                            }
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

private fun formatEditableAmount(amount: Double): String {
    if (amount <= 0.0) return "0"
    val roundedLong = kotlin.math.round(amount).toLong()
    return if (kotlin.math.abs(amount - roundedLong.toDouble()) < 0.005) {
        roundedLong.toString()
    } else {
        String.format(java.util.Locale.US, "%.2f", amount)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddLogDialog(
    kayu: String,
    onLookupNextKodeLog: suspend () -> String,
    onLookupHargaRate: suspend (String) -> AppRepository.KayuHargaRate,
    onLookupCbm: suspend (panjang: Double, diameter: Double) -> AppRepository.KayuCbmLookupResult,
    onConfirm: (kodeLog: String, tipeLog: String, p: Double, d: Double, rpBeli: Double, rpJual: Double, kategori: String, panjangKayu: Double) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var selectedTipe by remember { mutableStateOf("A3") }
    var selectedKategori by remember { mutableStateOf("-") }
    var kategoriDropdownExpanded by remember { mutableStateOf(false) }
    val kategoriInteractionSource = remember { MutableInteractionSource() }
    var panjangKayuText by remember { mutableStateOf("") }
    var kodeLogText by remember { mutableStateOf("") }
    var kodeLogEditedByUser by remember { mutableStateOf(false) }
    var panjangText by remember { mutableStateOf("200.00") }
    var diameterText by remember { mutableStateOf("35.00") }
    var unitHargaBeli by remember { mutableStateOf(0.0) }
    var unitHargaJual by remember { mutableStateOf(0.0) }
    var hargaBeliText by remember { mutableStateOf("0") }
    var hargaJualText by remember { mutableStateOf("0") }
    var manualRpBeliOverride by remember { mutableStateOf(false) }
    var manualRpJualOverride by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var showBarcodeScanner by remember { mutableStateOf(false) }
    var scannerNotice by remember { mutableStateOf<String?>(null) }

    val isKempleng = selectedKategori == "Kempleng"

    LaunchedEffect(kategoriInteractionSource) {
        kategoriInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                kategoriDropdownExpanded = true
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scannerNotice = null
            showBarcodeScanner = true
        } else {
            scannerNotice = "Izin kamera ditolak. Silakan ketik Kode Log secara manual."
        }
    }

    LaunchedEffect(kayu) {
        val suggested = runCatching { onLookupNextKodeLog() }.getOrDefault("")
        if (!kodeLogEditedByUser && kodeLogText.isBlank() && suggested.isNotBlank()) {
            kodeLogText = suggested
        }
    }

    LaunchedEffect(selectedTipe, kayu) {
        val rate = runCatching { onLookupHargaRate(selectedTipe) }
            .getOrDefault(AppRepository.KayuHargaRate())
        unitHargaBeli = rate.hargaBeli
        unitHargaJual = rate.hargaJual
        manualRpBeliOverride = false
        manualRpJualOverride = false
    }

    val pVal = panjangText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val dVal = diameterText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val panjangKayuVal = panjangKayuText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val fallbackCbm = AppHelpers.calculateCbmLog(pVal, dVal)
    var masterLookupCbm by remember(pVal, dVal) { mutableStateOf<Double?>(null) }
    var cbmFromMasterTable by remember(pVal, dVal) { mutableStateOf(false) }

    LaunchedEffect(pVal, dVal, isKempleng) {
        if (!isKempleng && pVal > 0.0 && dVal > 0.0) {
            val lookupRes = runCatching { onLookupCbm(pVal, dVal) }.getOrNull()
            if (lookupRes != null && lookupRes.cbm > 0.0) {
                masterLookupCbm = lookupRes.cbm
                cbmFromMasterTable = lookupRes.fromMasterTable
            } else {
                masterLookupCbm = null
                cbmFromMasterTable = false
            }
        } else {
            masterLookupCbm = null
            cbmFromMasterTable = false
        }
    }

    val rawPreviewCbm = if (isKempleng) {
        AppHelpers.calculateCbmLogKempleng(
            panjang = pVal,
            diameter = dVal,
            panjangKayu = panjangKayuVal
        )
    } else {
        (masterLookupCbm?.takeIf { it > 0.0 } ?: fallbackCbm).let { candidate ->
            if (pVal > 0.0 && dVal > 0.0 && candidate <= 0.0) AppHelpers.calculateCbmLog(pVal, dVal) else candidate
        }
    }
    val previewCbm = AppHelpers.roundUpCbm2(rawPreviewCbm)

    LaunchedEffect(previewCbm, unitHargaBeli, unitHargaJual, selectedTipe, kayu) {
        if (!manualRpBeliOverride) {
            hargaBeliText = formatEditableAmount(AppHelpers.calculateHargaFromCbm(previewCbm, unitHargaBeli))
        }
        if (!manualRpJualOverride) {
            hargaJualText = formatEditableAmount(AppHelpers.calculateHargaFromCbm(previewCbm, unitHargaJual))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Tambah Kayu $kayu") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 440.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                RequiredFieldLabel("Tipe Log (A2 – A10)")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppHelpers.TIPE_LOG_OPTIONS.forEach { tipe ->
                        FilterChip(
                            selected = selectedTipe == tipe,
                            onClick = {
                                selectedTipe = tipe
                                manualRpBeliOverride = false
                                manualRpJualOverride = false
                            },
                            label = { Text(tipe) }
                        )
                    }
                }
                OutlinedTextField(
                    value = kodeLogText,
                    onValueChange = {
                        kodeLogEditedByUser = true
                        kodeLogText = it
                        errorText = null
                    },
                    label = { Text("Kode Log *") },
                    placeholder = { Text("Ketik manual atau scan barcode") },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    scannerNotice = null
                                    showBarcodeScanner = true
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("scan_kode_log_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.QrCodeScanner,
                                contentDescription = "Scan Barcode Kode Log"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_log_kode_input")
                )
                if (!scannerNotice.isNullOrBlank()) {
                    Text(
                        text = scannerNotice!!,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = selectedKategori,
                        onValueChange = {},
                        readOnly = true,
                        singleLine = true,
                        label = { Text("Kategori") },
                        interactionSource = kategoriInteractionSource,
                        trailingIcon = {
                            IconButton(
                                onClick = { kategoriDropdownExpanded = true },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Pilih Kategori Kayu Log"
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_log_kategori_combobox")
                    )
                    DropdownMenu(
                        expanded = kategoriDropdownExpanded,
                        onDismissRequest = { kategoriDropdownExpanded = false },
                        modifier = Modifier.testTag("add_log_kategori_dropdown")
                    ) {
                        AppHelpers.KATEGORI_KAYU_LOG_OPTIONS.forEach { option ->
                            val optionTag = if (option == "-") {
                                "add_log_kategori_option_default"
                            } else {
                                "add_log_kategori_option_${option.lowercase()}"
                            }
                            DropdownMenuItem(
                                text = { Text(option) },
                                onClick = {
                                    kategoriDropdownExpanded = false
                                    if (selectedKategori != option) {
                                        selectedKategori = option
                                        panjangKayuText = ""
                                        manualRpBeliOverride = false
                                        manualRpJualOverride = false
                                        errorText = null
                                    }
                                },
                                modifier = Modifier.testTag(optionTag)
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = panjangText,
                    onValueChange = {
                        if (panjangText != it) {
                            panjangText = it
                            if (isKempleng && panjangKayuText.isNotEmpty()) {
                                panjangKayuText = ""
                            }
                            manualRpBeliOverride = false
                            manualRpJualOverride = false
                            errorText = null
                        }
                    },
                    label = { Text("Panjang P (2 desimal) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_log_panjang_input")
                )
                OutlinedTextField(
                    value = diameterText,
                    onValueChange = {
                        if (diameterText != it) {
                            diameterText = it
                            if (isKempleng && panjangKayuText.isNotEmpty()) {
                                panjangKayuText = ""
                            }
                            manualRpBeliOverride = false
                            manualRpJualOverride = false
                            errorText = null
                        }
                    },
                    label = { Text("Diameter D (2 desimal) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_log_diameter_input")
                )
                if (isKempleng) {
                    OutlinedTextField(
                        value = panjangKayuText,
                        onValueChange = {
                            panjangKayuText = it
                            manualRpBeliOverride = false
                            manualRpJualOverride = false
                            errorText = null
                        },
                        label = { Text("Panjang Kayu (2 desimal) *") },
                        placeholder = { Text("Isi ulang setiap P / D berubah") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_log_panjang_kayu_input")
                    )
                }
                Text(
                    text = "Estimasi CBM: ${AppHelpers.formatCbmId(previewCbm)} m³",
                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("add_log_cbm_preview")
                )
                if (isKempleng && panjangKayuVal <= 0.0) {
                    Text(
                        text = "Isi Panjang Kayu untuk menghitung CBM kategori Kempleng.",
                        style = MaterialTheme.typography.labelSmall,
                        color = LocalKayuColors.current.teakAmber,
                        modifier = Modifier.testTag("add_log_cbm_source_info")
                    )
                } else if (previewCbm > 0.0) {
                    Text(
                        text = when {
                            isKempleng ->
                                "Sumber CBM: Rumus Kempleng (D × P × Panjang Kayu / 1.000.000)"
                            cbmFromMasterTable ->
                                "Sumber CBM: Master produksi.kayu_cbm (D=${AppHelpers.formatDecimalId(dVal, 2)}, P=${AppHelpers.formatDecimalId(pVal, 2)})"
                            else ->
                                "Sumber CBM: Rumus D × D × P / 200.000"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("add_log_cbm_source_info")
                    )
                }
                if (unitHargaBeli > 0.0 || unitHargaJual > 0.0) {
                    Text(
                        text = "Master kayu_harga ($kayu • $selectedTipe): Beli ${AppHelpers.formatRupiahId(unitHargaBeli)}/m³ • Jual ${AppHelpers.formatRupiahId(unitHargaJual)}/m³",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("add_log_master_rate_info")
                    )
                }
                OutlinedTextField(
                    value = hargaBeliText,
                    onValueChange = {
                        manualRpBeliOverride = true
                        hargaBeliText = it
                    },
                    label = { Text("Harga Beli / rp_beli (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_log_harga_input")
                )
                OutlinedTextField(
                    value = hargaJualText,
                    onValueChange = {
                        manualRpJualOverride = true
                        hargaJualText = it
                    },
                    label = { Text("Harga Jual / rp_jual (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_log_harga_jual_input")
                )
                if (errorText != null) {
                    Text(errorText!!, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanKode = kodeLogText.trim()
                    val p = panjangText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val d = diameterText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val pKayu = panjangKayuText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val rpBeli = hargaBeliText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    val rpJual = hargaJualText.replace(",", ".").toDoubleOrNull() ?: 0.0
                    if (cleanKode.isBlank()) {
                        errorText = "Kode Log wajib diisi."
                    } else if (p <= 0.0 || d <= 0.0) {
                        errorText = "Panjang dan Diameter wajib bernilai positif."
                    } else if (isKempleng && pKayu <= 0.0) {
                        errorText = "Panjang Kayu wajib diisi untuk kategori Kempleng."
                    } else if (previewCbm <= 0.0) {
                        errorText = "Nilai CBM tidak valid (tidak boleh 0)."
                    } else {
                        onConfirm(
                            cleanKode,
                            selectedTipe,
                            p,
                            d,
                            rpBeli,
                            rpJual,
                            selectedKategori,
                            if (isKempleng) pKayu else 0.0
                        )
                    }
                },
                modifier = Modifier.testTag("confirm_add_log_button")
            ) {
                Text("Tambah Log")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showBarcodeScanner) {
        BarcodeScannerDialog(
            title = "Scan Barcode Kode Log",
            onBarcodeDetected = { scannedCode ->
                kodeLogEditedByUser = true
                kodeLogText = scannedCode
                scannerNotice = null
                errorText = null
                showBarcodeScanner = false
            },
            onDismiss = { showBarcodeScanner = false }
        )
    }
}

@Composable
private fun PrintOptionsDialog(
    uiState: TeliFormUiState,
    companyAddress: String,
    btStatusMessage: String?,
    onPrintThermal58: () -> Unit,
    onPrintThermal80: () -> Unit,
    onPrintA4: () -> Unit,
    onSendBluetooth: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var btMac by remember { mutableStateOf("") }
    var btPermissionGranted by remember { mutableStateOf(Build.VERSION.SDK_INT < Build.VERSION_CODES.S) }

    val btLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        btPermissionGranted = granted
        if (granted && btMac.isNotBlank()) {
            onSendBluetooth(btMac.trim())
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Cetak Dokumen Nota") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Pilih format cetak resmi atau struk thermal lapangan:",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(onClick = onPrintThermal58, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = "Struk 58mm")
                    Spacer(Modifier.width(8.dp))
                    Text("Struk Thermal 58mm (PDF/Print)")
                }
                Button(onClick = onPrintThermal80, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Rounded.ReceiptLong, contentDescription = "Struk 80mm")
                    Spacer(Modifier.width(8.dp))
                    Text("Struk Thermal 80mm (PDF/Print)")
                }
                OutlinedButton(onClick = onPrintA4, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                    Icon(Icons.Rounded.Description, contentDescription = "Arsip A4")
                    Spacer(Modifier.width(8.dp))
                    Text("Dokumen Resmi Arsip Kantor (A4)")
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
                            onSendBluetooth(btMac.trim())
                        }
                    },
                    enabled = btMac.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.Rounded.Bluetooth, contentDescription = "Kirim ESC/POS")
                    Spacer(Modifier.width(8.dp))
                    Text("Kirim Langsung ESC/POS Bluetooth")
                }
                if (!btStatusMessage.isNullOrBlank()) {
                    Text(btStatusMessage, style = MaterialTheme.typography.labelMedium)
                }
                Text(
                    text = AppHelpers.buildThermalReceiptText(uiState.nota, uiState.logs, companyAddress, 32),
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .padding(8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Teli Form Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun TeliFormScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        TeliFormScreen(
            notaLocalId = 0L,
            initialKayu = "Bayur",
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Teli",
                nik = "TL01",
                permPenerimaan = true
            ),
            config = SessionAndConfigEntity(),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Terkoneksi (LAN)"
            ),
            onHomeClick = {},
            onLogoutClick = {},
            onBackToList = {}
        )
    }
}

