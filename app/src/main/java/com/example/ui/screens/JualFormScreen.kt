package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanJenis
import com.example.data.local.PenjualanKayuLogDetailEntity
import com.example.data.local.SessionAndConfigEntity
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.AvailableKayuLogOption
import com.example.data.repository.FournisseurBuyerOption
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.RequiredFieldLabel
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.JUAL_KAYU_FILTER_OPTIONS
import com.example.ui.viewmodel.JualFormUiState
import com.example.ui.viewmodel.JualFormViewModel

/**
 * Halaman penuh Insert / Modify / Audit Penjualan Kayu Log dengan tampilan
 * selaras `TeliFormScreen` (memiliki `KayuTopBar` bawaan, banner validasi/kunci,
 * kartu master `produksi.kayu_jual`, pemilih pembeli `akses.fournisseur`,
 * combobox `admin_teli`, serta pemilih detail stok `produksi.kayu_log where id_jual = 0`).
 */
@Composable
fun JualFormScreen(
    penjualanLocalId: Long,
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onBackToList: () -> Unit,
    jualViewModel: JualFormViewModel? = if (LocalInspectionMode.current) null else viewModel()
) {
    BackHandler { onBackToList() }

    if (jualViewModel == null) {
        val previewState = remember(session.nama) {
            JualFormUiState(
                master = PenjualanEntity(
                    jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "BK-26-336",
                    tanggal = AppHelpers.todayIsoDate(),
                    tglGraji = AppHelpers.todayIsoDate(),
                    lokasiGraji = "Kecapi",
                    gudang = "KARANG ANYAR",
                    idPeng = 330L,
                    pembeli = "Edy Purwanto",
                    spesifikasi = "1 A3 0.13 m³",
                    jumlah = 0.13,
                    satuan = "m³",
                    nilaiRp = 208_000.0,
                    operatorNama = session.nama
                ),
                logs = listOf(
                    PenjualanKayuLogDetailEntity(
                        localId = 1L,
                        serverId = 9001L,
                        penjualanLocalId = 0L,
                        idJualServer = null,
                        kodeLog = "Z1940",
                        diameter = 33.0,
                        panjang = 150.0,
                        cbmLog = 0.13,
                        tipeLog = "A3",
                        kayu = "STANDART",
                        rpJual = 208_000.0
                    )
                )
            )
        }
        JualFormContent(
            uiState = previewState,
            session = session,
            config = config,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick,
            onOpenBuyerPicker = {},
            onSearchBuyers = {},
            onRefreshBuyers = {},
            onSelectBuyer = {},
            onSelectFilterKayu = {},
            onUpdateHeaderFields = { _, _, _, _, _, _ -> },
            onUpdateAdminTeli = {},
            onRefreshAdminTeli = {},
            onOpenAvailableLogPicker = {},
            onSearchAvailableLogs = {},
            onRefreshAvailableLogs = {},
            onAddLogOption = {},
            onRemoveLogItem = {},
            onSaveLocal = {},
            onSyncOnline = {},
            onDeleteNota = {},
            onClearMessage = {}
        )
        return
    }

    val uiState by jualViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(penjualanLocalId) {
        jualViewModel.initializeForm(
            penjualanLocalId = penjualanLocalId,
            fallbackAdminName = session.nama.ifBlank { session.userName }
        )
    }

    LaunchedEffect(uiState.deletedSuccessfully) {
        if (uiState.deletedSuccessfully) {
            onBackToList()
        }
    }

    JualFormContent(
        uiState = uiState,
        session = session,
        config = config,
        connectionState = connectionState,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick,
        onOpenBuyerPicker = jualViewModel::openBuyerPicker,
        onSearchBuyers = jualViewModel::searchBuyers,
        onRefreshBuyers = { jualViewModel.refreshBuyers(keepQuery = true) },
        onSelectBuyer = jualViewModel::selectBuyer,
        onSelectFilterKayu = jualViewModel::selectFilterKayu,
        onUpdateHeaderFields = { kode, tgl, tglGraji, gudang, lokasiGraji, catatan ->
            jualViewModel.updateHeaderFields(
                kodeDokumen = kode,
                tanggal = tgl,
                tglGraji = tglGraji,
                gudang = gudang,
                lokasiGraji = lokasiGraji,
                catatan = catatan
            )
        },
        onUpdateAdminTeli = jualViewModel::updateAdminTeli,
        onRefreshAdminTeli = jualViewModel::refreshAdminTeliOptions,
        onOpenAvailableLogPicker = jualViewModel::openAvailableLogPicker,
        onSearchAvailableLogs = jualViewModel::searchAvailableLogs,
        onRefreshAvailableLogs = { jualViewModel.refreshAvailableLogs(keepQuery = true) },
        onAddLogOption = jualViewModel::addLogOption,
        onRemoveLogItem = jualViewModel::removeLogItem,
        onSaveLocal = jualViewModel::saveToLocalSqlite,
        onSyncOnline = jualViewModel::syncOnlineAndLock,
        onDeleteNota = jualViewModel::deleteNota,
        onClearMessage = jualViewModel::clearMessage
    )
}

@Composable
internal fun JualFormContent(
    uiState: JualFormUiState,
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onOpenBuyerPicker: () -> Unit,
    onSearchBuyers: (String) -> Unit,
    onRefreshBuyers: () -> Unit,
    onSelectBuyer: (FournisseurBuyerOption) -> Unit,
    onUpdateHeaderFields: (
        kodeDokumen: String?,
        tanggal: String?,
        tglGraji: String?,
        gudang: String?,
        lokasiGraji: String?,
        catatan: String?
    ) -> Unit,
    onUpdateAdminTeli: (String) -> Unit,
    onRefreshAdminTeli: () -> Unit,
    onOpenAvailableLogPicker: () -> Unit,
    onSearchAvailableLogs: (String) -> Unit,
    onRefreshAvailableLogs: () -> Unit,
    onAddLogOption: (AvailableKayuLogOption) -> Unit,
    onRemoveLogItem: (Int) -> Unit,
    onSaveLocal: () -> Unit,
    onSyncOnline: () -> Unit,
    onDeleteNota: () -> Unit,
    onClearMessage: () -> Unit,
    onSelectFilterKayu: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current

    var showBuyerDialog by remember { mutableStateOf(false) }
    var showLogPickerDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("jual_form_screen")
    ) {
        KayuTopBar(
            title = uiState.formCaption,
            subtitle = "Penjualan Kayu Log • Admin: ${uiState.master.operatorNama.ifBlank { session.nama }}",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )

        if (uiState.isLoading) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }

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
                        JualLockBannerIfAny(uiState = uiState)
                        JualMasterCard(
                            uiState = uiState,
                            onPickBuyer = {
                                onOpenBuyerPicker()
                                showBuyerDialog = true
                            },
                            onSelectFilterKayu = onSelectFilterKayu,
                            onUpdateHeader = onUpdateHeaderFields,
                            onUpdateAdminTeli = onUpdateAdminTeli,
                            onRefreshAdminTeli = onRefreshAdminTeli
                        )
                        JualSummaryAndActions(
                            uiState = uiState,
                            onSaveLocal = onSaveLocal,
                            onSyncOnline = onSyncOnline,
                            onPrintA4 = {
                                val companyAddr = config.alamatPerusahaan.ifBlank { "PT Pijar Sukma — Karanganyar" }
                                AppHelpers.printA4PenjualanKayuDocument(context, uiState.master, uiState.logs, companyAddr)
                            },
                            onDelete = { showDeleteConfirm = true }
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        JualAddLogButton(
                            selectedKayu = uiState.selectedFilterKayu,
                            isLocked = uiState.isLocked,
                            onAddClick = {
                                onOpenAvailableLogPicker()
                                showLogPickerDialog = true
                            }
                        )
                        JualLogListPanel(
                            selectedKayu = uiState.selectedFilterKayu,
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
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("jual_form_scroll_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { JualLockBannerIfAny(uiState = uiState) }
                    item {
                        JualMasterCard(
                            uiState = uiState,
                            onPickBuyer = {
                                onOpenBuyerPicker()
                                showBuyerDialog = true
                            },
                            onSelectFilterKayu = onSelectFilterKayu,
                            onUpdateHeader = onUpdateHeaderFields,
                            onUpdateAdminTeli = onUpdateAdminTeli,
                            onRefreshAdminTeli = onRefreshAdminTeli
                        )
                    }
                    item {
                        JualAddLogButton(
                            selectedKayu = uiState.selectedFilterKayu,
                            isLocked = uiState.isLocked,
                            onAddClick = {
                                onOpenAvailableLogPicker()
                                showLogPickerDialog = true
                            }
                        )
                    }
                    if (uiState.logs.isEmpty()) {
                        item {
                            AppleSectionCard {
                                Text(
                                    text = "Belum ada batang kayu log dipilih. Tekan + Tambah Kayu Log (${uiState.selectedFilterKayu}) di atas untuk memilih kode_log dari stok (id_jual = 0).",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = ext.textSecondary
                                )
                            }
                        }
                    } else {
                        itemsIndexed(
                            items = uiState.logs,
                            key = { idx, item -> "${item.serverId ?: 0L}_${item.kodeLog}_$idx" }
                        ) { index, log ->
                            JualLogRowCard(
                                index = index,
                                log = log,
                                isLocked = uiState.isLocked,
                                onDelete = { onRemoveLogItem(index) }
                            )
                        }
                    }
                    item {
                        JualSummaryAndActions(
                            uiState = uiState,
                            onSaveLocal = onSaveLocal,
                            onSyncOnline = onSyncOnline,
                            onPrintA4 = {
                                val companyAddr = config.alamatPerusahaan.ifBlank { "PT Pijar Sukma — Karanganyar" }
                                AppHelpers.printA4PenjualanKayuDocument(context, uiState.master, uiState.logs, companyAddr)
                            },
                            onDelete = { showDeleteConfirm = true }
                        )
                    }
                }
            }
        }
    }

    if (showBuyerDialog) {
        FournisseurBuyerPickerDialog(
            buyers = uiState.filteredBuyers,
            query = uiState.buyerQuery,
            isLoading = uiState.isLoadingBuyers,
            errorMessage = uiState.buyerLoadError,
            selectedIdPeng = uiState.master.idPeng,
            onQueryChange = onSearchBuyers,
            onRefresh = onRefreshBuyers,
            onSelect = {
                onSelectBuyer(it)
                showBuyerDialog = false
            },
            onDismiss = { showBuyerDialog = false }
        )
    }

    if (showLogPickerDialog) {
        val selectedServerIds = remember(uiState.logs) {
            uiState.logs.mapNotNull { it.serverId }.toSet()
        }
        val selectedKodes = remember(uiState.logs) {
            uiState.logs.map { it.kodeLog.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
        }
        AvailableKayuLogPickerDialog(
            selectedKayuFilter = uiState.selectedFilterKayu,
            logs = uiState.availableLogs,
            query = uiState.availableLogQuery,
            isLoading = uiState.isLoadingAvailableLogs,
            errorMessage = uiState.availableLogError,
            selectedServerIds = selectedServerIds,
            selectedKodes = selectedKodes,
            isServerEditMode = uiState.isEditExistingServer,
            onQueryChange = onSearchAvailableLogs,
            onRefresh = onRefreshAvailableLogs,
            onSelect = { option ->
                onAddLogOption(option)
                showLogPickerDialog = false
            },
            onDismiss = { showLogPickerDialog = false }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Penjualan Kayu Log?") },
            text = {
                Text(
                    "Penghapusan akan menghapus nota ${uiState.master.kodeDokumen} dan mengembalikan kayu log terkait ke stok (id_jual = 0)."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteNota()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("jual_confirm_delete_button")
                ) {
                    Text("Hapus")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Batal") }
            }
        )
    }

    uiState.message?.let { msg ->
        AlertDialog(
            onDismissRequest = onClearMessage,
            title = { Text("Informasi Penjualan") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = onClearMessage) { Text("Tutup") }
            }
        )
    }
}

@Composable
private fun JualLockBannerIfAny(uiState: JualFormUiState) {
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
                    text = "Nota penjualan telah tersinkronisasi di pusat data perusahaan dan TERKUNCI PENUH untuk menjaga integritas audit.",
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

@Composable
private fun JualMasterCard(
    uiState: JualFormUiState,
    onPickBuyer: () -> Unit,
    onSelectFilterKayu: (String) -> Unit,
    onUpdateHeader: (
        kodeDokumen: String?,
        tanggal: String?,
        tglGraji: String?,
        gudang: String?,
        lokasiGraji: String?,
        catatan: String?
    ) -> Unit,
    onUpdateAdminTeli: (String) -> Unit,
    onRefreshAdminTeli: () -> Unit
) {
    val master = uiState.master
    val locked = uiState.isLocked
    val ext = LocalKayuColors.current

    var kayuDropdownExpanded by remember { mutableStateOf(false) }
    val kayuInteractionSource = remember { MutableInteractionSource() }
    LaunchedEffect(kayuInteractionSource, locked) {
        kayuInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release && !locked) {
                kayuDropdownExpanded = true
            }
        }
    }

    var adminDropdownExpanded by remember { mutableStateOf(false) }
    var filterAdminByQuery by remember { mutableStateOf(false) }
    val filteredAdminOptions = remember(master.operatorNama, uiState.adminTeliOptions, filterAdminByQuery) {
        val q = master.operatorNama.trim()
        if (!filterAdminByQuery || q.isBlank()) uiState.adminTeliOptions
        else uiState.adminTeliOptions.filter { it.contains(q, ignoreCase = true) }
    }

    val buyerButtonText = remember(master.idPeng, master.pembeli) {
        when {
            master.idPeng > 0L && master.pembeli.isNotBlank() -> "${master.idPeng}-${master.pembeli}"
            master.pembeli.isNotBlank() -> master.pembeli
            else -> "Pilih Pembeli (Ref-Nama)..."
        }
    }

    AppleSectionCard(title = "Data Master Penjualan Kayu Log") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("NO. NOTA (AUTO)", style = MaterialTheme.typography.labelSmall)
                OutlinedTextField(
                    value = master.kodeDokumen,
                    onValueChange = { if (!locked) onUpdateHeader(it, null, null, null, null, null) },
                    enabled = !locked,
                    singleLine = true,
                    textStyle = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, end = 10.dp)
                        .testTag("jual_kode_nota_input")
                )
            }
            NotaSyncBadge(status = master.syncStatus)
        }

        Spacer(modifier = Modifier.height(12.dp))
        RequiredFieldLabel("Pembeli / Supplier (id_peng)")
        Spacer(modifier = Modifier.height(4.dp))
        OutlinedButton(
            onClick = onPickBuyer,
            enabled = !locked,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("jual_pick_buyer_button")
        ) {
            Text(
                text = buyerButtonText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pilih Pembeli")
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Jenis Kayu (Filter Detail Log)",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Box(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = uiState.selectedFilterKayu,
                onValueChange = {},
                readOnly = true,
                enabled = !locked,
                singleLine = true,
                interactionSource = kayuInteractionSource,
                trailingIcon = {
                    IconButton(
                        onClick = { if (!locked) kayuDropdownExpanded = true },
                        enabled = !locked,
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
                    .testTag("jual_filter_kayu_combobox")
            )
            DropdownMenu(
                expanded = !locked && kayuDropdownExpanded,
                onDismissRequest = { kayuDropdownExpanded = false },
                modifier = Modifier.testTag("jual_filter_kayu_dropdown")
            ) {
                JUAL_KAYU_FILTER_OPTIONS.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(option) },
                        onClick = {
                            kayuDropdownExpanded = false
                            onSelectFilterKayu(option)
                        },
                        modifier = Modifier.testTag("jual_filter_kayu_option_${option.lowercase()}")
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Admin Teli",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.height(4.dp))
        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = master.operatorNama,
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
                                if (nextExpanded) onRefreshAdminTeli()
                            }
                        },
                        enabled = !locked,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("jual_admin_dropdown_toggle")
                    ) {
                        Icon(
                            imageVector = if (adminDropdownExpanded) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                            contentDescription = "Daftar Admin Teli"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("jual_admin_input")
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
                        .testTag("jual_admin_dropdown_list")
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
                                        .size(48.dp)
                                        .testTag("jual_refresh_admin_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Refresh,
                                        contentDescription = "Muat ulang Admin Teli",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                TextButton(onClick = { adminDropdownExpanded = false }) {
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
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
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
                                        if (master.operatorNama.trim().equals(option.trim(), ignoreCase = true)) {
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
                RequiredFieldLabel("Tanggal Nota")
                OutlinedTextField(
                    value = master.tanggal,
                    onValueChange = { if (!locked) onUpdateHeader(null, it, null, null, null, null) },
                    enabled = !locked,
                    singleLine = true,
                    placeholder = { Text("yyyy-MM-dd") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jual_tgl_input")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Tanggal Graji",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = master.tglGraji,
                    onValueChange = { if (!locked) onUpdateHeader(null, null, it, null, null, null) },
                    enabled = !locked,
                    singleLine = true,
                    placeholder = { Text("yyyy-MM-dd") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jual_tgl_graji_input")
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Lokasi Graji",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = master.lokasiGraji,
                    onValueChange = { if (!locked) onUpdateHeader(null, null, null, null, it, null) },
                    enabled = !locked,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jual_lokasi_graji_input")
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Catatan",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Medium
                )
                OutlinedTextField(
                    value = master.catatan,
                    onValueChange = { if (!locked) onUpdateHeader(null, null, null, null, null, it) },
                    enabled = !locked,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jual_catatan_input")
                )
            }
        }
    }
}

@Composable
private fun JualAddLogButton(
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
            .testTag("jual_add_log_button")
    ) {
        Icon(
            imageVector = Icons.Rounded.Add,
            contentDescription = "Tambah Kayu Log $selectedKayu",
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text("Tambah Kayu Log ($selectedKayu)", maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun JualLogListPanel(
    selectedKayu: String,
    logs: List<PenjualanKayuLogDetailEntity>,
    isLocked: Boolean,
    onRemoveLog: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    AppleSectionCard(title = "Detail Batang Kayu Log (${logs.size} Pcs)", modifier = modifier) {
        if (logs.isEmpty()) {
            Text(
                text = "Belum ada batang kayu log dipilih. Tekan + Tambah Kayu Log ($selectedKayu) untuk memilih kode_log dari stok (id_jual = 0).",
                style = MaterialTheme.typography.bodyMedium
            )
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                itemsIndexed(
                    items = logs,
                    key = { idx, item -> "${item.serverId ?: 0L}_${item.kodeLog}_$idx" }
                ) { index, log ->
                    JualLogRowCard(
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
private fun JualLogRowCard(
    index: Int,
    log: PenjualanKayuLogDetailEntity,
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
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag("jual_log_row_$index"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${log.kodeLog} • ${log.kayu.ifBlank { "-" }} (${log.tipeLog.ifBlank { "-" }})",
                style = TabularNumberStyle.copy(
                    fontWeight = FontWeight.Bold,
                    fontSize = MaterialTheme.typography.bodyMedium.fontSize
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "D: ${AppHelpers.formatDecimalId(log.diameter, 0)} | P: ${AppHelpers.formatDecimalId(log.panjang, 0)} | CBM: ${AppHelpers.formatDecimalId(log.cbmLog, 2)}",
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Harga Jual: ${AppHelpers.formatRupiahId(log.rpJual)}",
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                color = ext.teakAmber
            )
        }
        if (!isLocked) {
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("jual_delete_log_$index")
            ) {
                Icon(Icons.Rounded.Delete, contentDescription = "Hapus log dari penjualan", tint = ext.systemRed)
            }
        }
    }
}

@Composable
private fun JualSummaryAndActions(
    uiState: JualFormUiState,
    onSaveLocal: () -> Unit,
    onSyncOnline: () -> Unit,
    onPrintA4: () -> Unit,
    onDelete: () -> Unit
) {
    val ext = LocalKayuColors.current

    AppleSectionCard(title = "Ringkasan & Simpan") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Total Pcs", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = "${AppHelpers.formatIntId(uiState.totalPcs)} btg",
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                    )
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total Volume", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = "${AppHelpers.formatDecimalId(uiState.totalCbm, 2)} m³",
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total Harga Jual", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = AppHelpers.formatRupiahId(uiState.totalRp),
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                    ),
                    color = ext.teakAmber
                )
            }
        }
        if (uiState.tipeSummary.isNotBlank()) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Kayu Log: ${uiState.tipeSummary}",
                style = MaterialTheme.typography.labelSmall,
                color = ext.textSecondary
            )
        }

        Spacer(modifier = Modifier.height(14.dp))

        if (!uiState.isLocked) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onSaveLocal,
                    enabled = !uiState.isSyncing,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("jual_save_local_button")
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = "Simpan Sementara", modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Simpan", maxLines = 1)
                }

                Button(
                    onClick = onSyncOnline,
                    enabled = !uiState.isSyncing,
                    modifier = Modifier
                        .weight(1.15f)
                        .height(48.dp)
                        .testTag("jual_sync_lock_button")
                ) {
                    if (uiState.isSyncing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(Icons.Rounded.CloudUpload, contentDescription = "Kirim & Kunci", modifier = Modifier.size(18.dp))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text("Kirim & Kunci", maxLines = 1)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onPrintA4,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("jual_print_button")
            ) {
                Icon(Icons.Rounded.Print, contentDescription = "Print A4", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Print A4", maxLines = 1)
            }
            if (uiState.master.localId > 0L || uiState.isEditExistingServer) {
                OutlinedButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.systemRed),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("jual_delete_nota_button")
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
private fun FournisseurBuyerPickerDialog(
    buyers: List<FournisseurBuyerOption>,
    query: String,
    isLoading: Boolean,
    errorMessage: String?,
    selectedIdPeng: Long,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelect: (FournisseurBuyerOption) -> Unit,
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
                Text("Pilih Pembeli (id_peng)", style = MaterialTheme.typography.titleLarge)
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("jual_refresh_buyers_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang daftar pembeli")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text("Cari Ref / Nama Pembeli") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jual_buyer_search_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    !errorMessage.isNullOrBlank() && buyers.isEmpty() -> {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.systemRed,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    buyers.isEmpty() -> {
                        Text(
                            text = "Tidak ada pembeli yang cocok di daftar akses.fournisseur.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 300.dp)
                                .testTag("jual_buyer_picker_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(buyers, key = { it.idPeng }) { option ->
                                val isSelected = option.idPeng == selectedIdPeng
                                Surface(
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.primaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    border = if (isSelected) {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                                    } else null,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable { onSelect(option) }
                                        .testTag("jual_buyer_option_${option.idPeng}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 12.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = option.displayLabel,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            if (option.usageCount > 0) {
                                                Text(
                                                    text = "Pernah dipakai ${option.usageCount}x",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        if (isSelected) {
                                            Icon(
                                                Icons.Rounded.Check,
                                                contentDescription = "Terpilih",
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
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

@Composable
private fun AvailableKayuLogPickerDialog(
    selectedKayuFilter: String,
    logs: List<AvailableKayuLogOption>,
    query: String,
    isLoading: Boolean,
    errorMessage: String?,
    selectedServerIds: Set<Long>,
    selectedKodes: Set<String>,
    isServerEditMode: Boolean,
    onQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSelect: (AvailableKayuLogOption) -> Unit,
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
                Column(modifier = Modifier.weight(1f)) {
                    Text("Pilih Kayu Log ($selectedKayuFilter)", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Filter: id_jual = 0 & kayu = $selectedKayuFilter",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary
                    )
                }
                IconButton(
                    onClick = onRefresh,
                    enabled = !isLoading,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("jual_refresh_available_logs_button")
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang stok kayu log")
                }
            }
        },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    label = { Text("Cari Kode Log / Tipe") },
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("jual_log_search_input")
                )
                if (isServerEditMode) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Memilih kayu log akan langsung mengupdate id_jual di server.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                when {
                    isLoading -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                    !errorMessage.isNullOrBlank() && logs.isEmpty() -> {
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.systemRed,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    logs.isEmpty() -> {
                        Text(
                            text = "Tidak ada kayu log $selectedKayuFilter tersedia (id_jual = 0) yang cocok.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(vertical = 12.dp)
                        )
                    }
                    else -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 320.dp)
                                .testTag("jual_available_log_list"),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            items(logs, key = { it.id }) { item ->
                                val alreadyPicked = item.id in selectedServerIds ||
                                    item.kodeLog.trim().lowercase() in selectedKodes
                                Surface(
                                    color = if (alreadyPicked) {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.25f)
                                    } else {
                                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                    },
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable(enabled = !alreadyPicked) { onSelect(item) }
                                        .testTag("jual_available_log_${item.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "${item.kodeLog} • ${item.kayu.ifBlank { "-" }} (${item.tipeLog.ifBlank { "-" }})",
                                                style = TabularNumberStyle.copy(
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = MaterialTheme.typography.bodyMedium.fontSize
                                                ),
                                                color = if (alreadyPicked) ext.textSecondary else MaterialTheme.colorScheme.onSurface
                                            )
                                            Text(
                                                text = "D: ${AppHelpers.formatDecimalId(item.diameter, 0)} | P: ${AppHelpers.formatDecimalId(item.panjang, 0)} | CBM: ${AppHelpers.formatDecimalId(item.cbmLog, 2)}",
                                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                                color = if (alreadyPicked) ext.textSecondary else MaterialTheme.colorScheme.primary
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = AppHelpers.formatRupiahId(item.rpJual),
                                                style = TabularNumberStyle.copy(
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                                                ),
                                                color = if (alreadyPicked) ext.textSecondary else ext.teakAmber
                                            )
                                            if (alreadyPicked) {
                                                Text(
                                                    text = "Sudah dipilih",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.systemGreen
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
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Jual Form Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun JualFormScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        JualFormScreen(
            penjualanLocalId = 0L,
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Frendy",
                nik = "TL02",
                permPenjualan = true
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

