package com.example.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Save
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
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SessionAndConfigEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.GalaranKayuLogOption
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.KayuTopBar
import com.example.ui.components.LockedDocumentDeleteWarningDialog
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.RequiredFieldLabel
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.InputPapanMode
import com.example.ui.viewmodel.InputPapanUiState
import com.example.ui.viewmodel.InputPapanViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.roundToLong
import kotlinx.coroutines.delay

private const val MAX_VISIBLE_LOG_OPTIONS = 40

private data class IndexedLogOption(
    val option: GalaranKayuLogOption,
    val kodeLower: String
)

private data class FilteredLogResult(
    val visibleItems: List<GalaranKayuLogOption>,
    val totalMatched: Int
)

private fun filterLogOptionsFast(
    indexedOptions: List<IndexedLogOption>,
    query: String,
    filterByQuery: Boolean,
    limit: Int = MAX_VISIBLE_LOG_OPTIONS
): FilteredLogResult {
    if (indexedOptions.isEmpty()) return FilteredLogResult(emptyList(), 0)
    val q = query.trim().lowercase()
    if (!filterByQuery || q.isEmpty()) {
        val count = minOf(indexedOptions.size, limit)
        val initial = ArrayList<GalaranKayuLogOption>(count)
        for (i in 0 until count) {
            initial.add(indexedOptions[i].option)
        }
        return FilteredLogResult(
            visibleItems = initial,
            totalMatched = indexedOptions.size
        )
    }
    val prefixMatches = ArrayList<GalaranKayuLogOption>(minOf(limit, 32))
    val containsMatches = ArrayList<GalaranKayuLogOption>(minOf(limit, 32))
    var totalMatched = 0
    for (entry in indexedOptions) {
        val idx = entry.kodeLower.indexOf(q)
        if (idx >= 0) {
            totalMatched++
            if (idx == 0) {
                if (prefixMatches.size < limit) prefixMatches.add(entry.option)
            } else if (prefixMatches.size + containsMatches.size < limit) {
                containsMatches.add(entry.option)
            }
        }
    }
    val combined = if (prefixMatches.size >= limit) {
        prefixMatches
    } else {
        prefixMatches + containsMatches.take(limit - prefixMatches.size)
    }
    return FilteredLogResult(visibleItems = combined, totalMatched = totalMatched)
}

/**
 * Halaman penuh Insert / Modify / Audit Penerimaan Papan Galaran
 * (`produksi.papan_palet` + `produksi.papan_graji`),
 * mengikuti desain `TeliFormScreen` dan `JualFormScreen`.
 */
@Composable
fun InputPapanScreen(
    paletLocalId: Long,
    mode: InputPapanMode = InputPapanMode.GALARAN,
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onBackToList: () -> Unit,
    inputPapanViewModel: InputPapanViewModel? = if (LocalInspectionMode.current) null else viewModel()
) {
    BackHandler { onBackToList() }

    if (inputPapanViewModel == null) {
        val previewKayu = if (mode == InputPapanMode.PAPAN_BASAH) "Bayur" else "Galaran"
        val previewKode = if (mode == InputPapanMode.PAPAN_BASAH) "R12" else "G219"
        val previewState = remember(mode) {
            InputPapanUiState(
                mode = mode,
                selectedKayu = previewKayu,
                palet = GalaranPaletEntity(
                    kodePalet = previewKode,
                    tglPalet = AppHelpers.todayIsoDate(),
                    admin = "Suyono",
                    jmlPcs = 1,
                    totalCbm = 0.036049
                ),
                items = listOf(
                    GalaranItemEntity(
                        localId = 1L,
                        paletLocalId = 0L,
                        kodePapan = "1$previewKode",
                        kodeLog = if (mode == InputPapanMode.PAPAN_BASAH) "Y1024" else "G0101",
                        tValue = 210.0,
                        pJadi = 211.0,
                        lJadi = 25.5,
                        tJadi = 6.7,
                        la = 25.0,
                        lb = 26.0,
                        ta = 6.7,
                        tb = 6.7,
                        ukuran = "211×25.5×6.7",
                        cbm = 0.036049,
                        kayu = previewKayu,
                        urutU1 = 1
                    )
                ),
                adminOptions = listOf("Khamid dan Nurul", "Suyono"),
                latestAdmin = "Suyono",
                logOptions = listOf(
                    GalaranKayuLogOption(
                        idLog = 101L,
                        kodeLog = if (mode == InputPapanMode.PAPAN_BASAH) "Y1024" else "G0101",
                        cbmLog = 0.50,
                        usedCbm = 0.10
                    )
                )
            )
        }
        InputPapanContent(
            uiState = previewState,
            session = session,
            config = config,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick,
            onRefreshSupport = {},
            onSelectKayu = {},
            onUpdateHeaderFields = { _, _, _ -> },
            onUpdateDefaultHarga = {},
            onUpsertItem = { _, _ -> },
            onRemoveItem = {},
            onSaveLocal = {},
            onSyncOnline = {},
            onDeletePalet = {},
            onClearMessage = {}
        )
        return
    }

    val uiState by inputPapanViewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(paletLocalId, mode) {
        inputPapanViewModel.initializeForm(paletLocalId, mode)
    }

    LaunchedEffect(uiState.deletedSuccessfully) {
        if (uiState.deletedSuccessfully) {
            onBackToList()
        }
    }

    InputPapanContent(
        uiState = uiState,
        session = session,
        config = config,
        connectionState = connectionState,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick,
        onRefreshSupport = { inputPapanViewModel.refreshSupportData() },
        onSelectKayu = inputPapanViewModel::selectKayu,
        onUpdateHeaderFields = inputPapanViewModel::updateHeaderFields,
        onUpdateDefaultHarga = inputPapanViewModel::updateDefaultHargaRibuan,
        onUpsertItem = inputPapanViewModel::upsertItem,
        onRemoveItem = inputPapanViewModel::removeItem,
        onSaveLocal = inputPapanViewModel::saveToLocalSqlite,
        onSyncOnline = inputPapanViewModel::syncOnlineAndLock,
        onDeletePalet = inputPapanViewModel::deletePalet,
        onClearMessage = inputPapanViewModel::clearMessage
    )
}

@Composable
internal fun InputPapanContent(
    uiState: InputPapanUiState,
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onRefreshSupport: () -> Unit,
    onSelectKayu: (String) -> Unit = {},
    onUpdateHeaderFields: (kodePalet: String?, tglPalet: String?, admin: String?) -> Unit,
    onUpdateDefaultHarga: (String) -> Unit,
    onUpsertItem: (GalaranItemEntity, Int?) -> Unit,
    onRemoveItem: (Int) -> Unit,
    onSaveLocal: () -> Unit,
    onSyncOnline: () -> Unit,
    onDeletePalet: () -> Unit,
    onClearMessage: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current
    val companyAddr = config.alamatPerusahaan.ifBlank { "PT Pijar Sukma — Karanganyar" }

    var showDetailDialog by remember { mutableStateOf(false) }
    var editingItemIndex by remember { mutableStateOf<Int?>(null) }
    var showPrintDialog by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showLockedDeleteWarning by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("input_papan_screen")
    ) {
        KayuTopBar(
            title = uiState.formCaption,
            subtitle = "Penerimaan ${uiState.kayuDisplayTitle} • Admin: ${uiState.palet.admin.ifBlank { "-" }}",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick,
            onConnectionClick = onRefreshSupport
        )

        if (uiState.isLoading || uiState.isLoadingSupport) {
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
                        InputPapanLockBannerIfAny(uiState = uiState)
                        InputPapanMasterCard(
                            uiState = uiState,
                            onSelectKayu = onSelectKayu,
                            onUpdateHeader = onUpdateHeaderFields,
                            onUpdateDefaultHarga = onUpdateDefaultHarga,
                            onRefreshSupport = onRefreshSupport
                        )
                        InputPapanSummaryAndActions(
                            uiState = uiState,
                            onSaveLocal = onSaveLocal,
                            onSyncOnline = onSyncOnline,
                            onPrintClick = { showPrintDialog = true },
                            onDeleteClick = {
                                if (uiState.isLocked) showLockedDeleteWarning = true
                                else showDeleteConfirm = true
                            }
                        )
                    }
                    Column(
                        modifier = Modifier
                            .weight(1.25f)
                            .fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        InputPapanAddButton(
                            kayuLabel = uiState.effectiveKayuLabel,
                            isLocked = uiState.isLocked,
                            onAddClick = {
                                editingItemIndex = null
                                showDetailDialog = true
                            }
                        )
                        InputPapanDetailTableCard(
                            kayuLabel = uiState.effectiveKayuLabel,
                            items = uiState.items,
                            isLocked = uiState.isLocked,
                            isWideTable = true,
                            onEditItem = { idx ->
                                editingItemIndex = idx
                                showDetailDialog = true
                            },
                            onRemoveItem = onRemoveItem,
                            modifier = Modifier
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                        .testTag("input_papan_scroll_list"),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item { InputPapanLockBannerIfAny(uiState = uiState) }
                    item {
                        InputPapanMasterCard(
                            uiState = uiState,
                            onSelectKayu = onSelectKayu,
                            onUpdateHeader = onUpdateHeaderFields,
                            onUpdateDefaultHarga = onUpdateDefaultHarga,
                            onRefreshSupport = onRefreshSupport
                        )
                    }
                    item {
                        InputPapanAddButton(
                            kayuLabel = uiState.effectiveKayuLabel,
                            isLocked = uiState.isLocked,
                            onAddClick = {
                                editingItemIndex = null
                                showDetailDialog = true
                            }
                        )
                    }
                    item {
                        InputPapanDetailTableCard(
                            kayuLabel = uiState.effectiveKayuLabel,
                            items = uiState.items,
                            isLocked = uiState.isLocked,
                            isWideTable = false,
                            onEditItem = { idx ->
                                editingItemIndex = idx
                                showDetailDialog = true
                            },
                            onRemoveItem = onRemoveItem
                        )
                    }
                    item {
                        InputPapanSummaryAndActions(
                            uiState = uiState,
                            onSaveLocal = onSaveLocal,
                            onSyncOnline = onSyncOnline,
                            onPrintClick = { showPrintDialog = true },
                            onDeleteClick = {
                                if (uiState.isLocked) showLockedDeleteWarning = true
                                else showDeleteConfirm = true
                            }
                        )
                    }
                }
            }
        }
    }

    if (showDetailDialog) {
        val editingItem = editingItemIndex?.let { idx -> uiState.items.getOrNull(idx) }
        val nextSeq = editingItem?.urutU1?.takeIf { it > 0 }
            ?: ((uiState.items.maxOfOrNull { it.urutU1 } ?: uiState.items.size) + 1)
        val defaultHargaVal = editingItem?.hargaRibuan
            ?: (uiState.defaultHargaRibuan.replace(",", ".").toDoubleOrNull() ?: 0.0)
        val adjustedLogs = remember(uiState.logOptions, uiState.items, editingItemIndex) {
            uiState.adjustedLogOptionsFor(editingItemIndex)
        }

        InputPapanDetailDialog(
            kayuLabel = uiState.effectiveKayuLabel,
            isKodePapanEditable = uiState.isKodePapanEditable,
            tglPalet = uiState.palet.tglPalet.trim().ifBlank { AppHelpers.todayIsoDate() },
            kodePalet = uiState.palet.kodePalet.trim(),
            idPaletServer = uiState.palet.serverId,
            paletLocalId = uiState.palet.localId,
            urutU1 = nextSeq,
            defaultHargaRibuan = defaultHargaVal,
            hargaRules = uiState.hargaRules,
            existingItem = editingItem,
            logOptions = adjustedLogs,
            onConfirm = { savedItem ->
                onUpsertItem(savedItem, editingItemIndex)
                showDetailDialog = false
                editingItemIndex = null
            },
            onDismiss = {
                showDetailDialog = false
                editingItemIndex = null
            }
        )
    }

    if (showPrintDialog) {
        val kayuLabel = uiState.effectiveKayuLabel
        AlertDialog(
            onDismissRequest = { showPrintDialog = false },
            title = { Text("Cetak Palet ${uiState.palet.kodePalet}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pilih format cetak untuk penerimaan ${uiState.kayuDisplayTitle.lowercase()} ini:")
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printA4GalaranDocument(
                                context = context,
                                palet = uiState.palet,
                                items = uiState.items,
                                companyAddress = companyAddr,
                                kayuLabel = kayuLabel
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("input_papan_print_a4_button")
                    ) {
                        Text("Arsip A4 (PDF)")
                    }
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printGalaranThermalViaSystem(
                                context = context,
                                palet = uiState.palet,
                                items = uiState.items,
                                companyAddress = companyAddr,
                                paperMm = 58,
                                kayuLabel = kayuLabel
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Struk Thermal 58mm")
                    }
                    OutlinedButton(
                        onClick = {
                            AppHelpers.printGalaranThermalViaSystem(
                                context = context,
                                palet = uiState.palet,
                                items = uiState.items,
                                companyAddress = companyAddr,
                                paperMm = 80,
                                kayuLabel = kayuLabel
                            )
                            showPrintDialog = false
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Text("Struk Thermal 80mm")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { showPrintDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (showLockedDeleteWarning) {
        LockedDocumentDeleteWarningDialog(
            docCode = uiState.palet.kodePalet,
            docType = "palet ${uiState.effectiveKayuLabel.lowercase()}",
            onDismiss = { showLockedDeleteWarning = false },
            testTagPrefix = "galaran_locked_delete_warning"
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Hapus Palet ${uiState.palet.kodePalet}?") },
            text = {
                Text("Palet lokal ${uiState.palet.kodePalet} beserta ${uiState.items.size} detail papan ${uiState.effectiveKayuLabel.lowercase()} akan dihapus dari perangkat. Lanjutkan?")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeletePalet()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = ext.systemRed),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("input_papan_delete_confirm_button")
                ) {
                    Text("Ya, Hapus")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showDeleteConfirm = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Batal")
                }
            }
        )
    }

    if (!uiState.message.isNullOrBlank()) {
        AlertDialog(
            onDismissRequest = onClearMessage,
            title = { Text("Informasi") },
            text = { Text(uiState.message) },
            confirmButton = {
                Button(
                    onClick = onClearMessage,
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun InputPapanLockBannerIfAny(uiState: InputPapanUiState) {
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
                    text = "Palet ${uiState.effectiveKayuLabel.lowercase()} ini telah tersinkronisasi di pusat data perusahaan dan TERKUNCI PENUH untuk menjaga integritas audit.",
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
private fun InputPapanMasterCard(
    uiState: InputPapanUiState,
    onSelectKayu: (String) -> Unit,
    onUpdateHeader: (kodePalet: String?, tglPalet: String?, admin: String?) -> Unit,
    onUpdateDefaultHarga: (String) -> Unit,
    onRefreshSupport: () -> Unit
) {
    val palet = uiState.palet
    val locked = uiState.isLocked
    val ext = LocalKayuColors.current
    val kayuLabel = uiState.effectiveKayuLabel

    var kayuExpanded by remember { mutableStateOf(false) }
    var adminExpanded by remember { mutableStateOf(false) }
    var filterAdminByQuery by remember { mutableStateOf(false) }
    val filteredAdminOptions = remember(palet.admin, uiState.adminOptions, filterAdminByQuery) {
        val q = palet.admin.trim()
        if (!filterAdminByQuery || q.isBlank()) uiState.adminOptions
        else uiState.adminOptions.filter { it.contains(q, ignoreCase = true) }
    }

    AppleSectionCard(title = "Data Master Palet $kayuLabel") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("KODE PALET (AUTO)", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                OutlinedTextField(
                    value = palet.kodePalet,
                    onValueChange = { if (!locked) onUpdateHeader(it, null, null) },
                    enabled = !locked,
                    singleLine = true,
                    textStyle = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 2.dp, end = 10.dp)
                        .testTag("input_papan_kode_input")
                )
            }
            NotaSyncBadge(status = palet.syncStatus)
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = palet.tglPalet,
                onValueChange = { if (!locked) onUpdateHeader(null, it, null) },
                enabled = !locked,
                label = { RequiredFieldLabel("Tanggal Palet", isRequired = true) },
                singleLine = true,
                trailingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.CalendarToday,
                        contentDescription = "Tanggal palet",
                        modifier = Modifier.size(18.dp)
                    )
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("input_papan_tgl_input")
            )
            if (uiState.isPapanBasah) {
                Box {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                                MaterialTheme.shapes.small
                            )
                            .heightIn(min = 48.dp)
                            .clickable(enabled = !locked) { kayuExpanded = true }
                            .testTag("input_papan_kayu_combobox")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Column(horizontalAlignment = Alignment.Start) {
                                Text(
                                    text = "Kayu",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                                )
                                Text(
                                    text = kayuLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            }
                            if (!locked) {
                                Icon(
                                    imageVector = if (kayuExpanded) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Pilih Jenis Kayu",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                    DropdownMenu(
                        expanded = kayuExpanded && !locked,
                        onDismissRequest = { kayuExpanded = false }
                    ) {
                        AppHelpers.PAPAN_BASAH_KAYU_OPTIONS.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = option,
                                        fontWeight = if (option.equals(kayuLabel, ignoreCase = true)) {
                                            FontWeight.Bold
                                        } else {
                                            FontWeight.Normal
                                        }
                                    )
                                },
                                onClick = {
                                    kayuExpanded = false
                                    onSelectKayu(option)
                                },
                                modifier = Modifier.testTag(
                                    "input_papan_kayu_option_${option.lowercase().replace(" ", "_")}"
                                )
                            )
                        }
                    }
                }
            } else {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                        MaterialTheme.shapes.small
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "Kayu",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.75f)
                        )
                        Text(
                            text = "Galaran",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Column(modifier = Modifier.fillMaxWidth()) {
            OutlinedTextField(
                value = palet.admin,
                onValueChange = {
                    if (!locked) {
                        onUpdateHeader(null, null, it)
                        filterAdminByQuery = true
                        adminExpanded = true
                    }
                },
                enabled = !locked,
                label = { Text("Admin / Teli") },
                placeholder = { Text("Ketik atau pilih admin...") },
                singleLine = true,
                trailingIcon = {
                    if (!locked) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onRefreshSupport,
                                modifier = Modifier.testTag("input_papan_refresh_support_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = "Muat ulang data admin & log",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            IconButton(
                                onClick = {
                                    filterAdminByQuery = false
                                    adminExpanded = !adminExpanded
                                },
                                modifier = Modifier.testTag("input_papan_admin_dropdown_toggle")
                            ) {
                                Icon(
                                    imageVector = if (adminExpanded) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                                    contentDescription = "Daftar Admin $kayuLabel"
                                )
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .onFocusChanged { focusState ->
                        if (!locked && focusState.isFocused) {
                            filterAdminByQuery = palet.admin.isNotBlank() && palet.admin != uiState.latestAdmin
                            adminExpanded = true
                        }
                    }
                    .testTag("input_papan_admin_input")
            )
            if (!locked && adminExpanded && filteredAdminOptions.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small,
                    shadowElevation = 3.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 3.dp)
                        .border(
                            1.dp,
                            MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                            MaterialTheme.shapes.small
                        )
                        .testTag("input_papan_admin_dropdown_list")
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 150.dp)
                            .verticalScroll(rememberScrollState())
                    ) {
                        filteredAdminOptions.forEachIndexed { idx, option ->
                            if (idx > 0) {
                                HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                            }
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onUpdateHeader(null, null, option)
                                        adminExpanded = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = uiState.latestUkuranDisplay,
                onValueChange = {},
                enabled = false,
                readOnly = true,
                label = { Text("Ukuran") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.15f)
                    .testTag("input_papan_ukuran_input")
            )
            OutlinedTextField(
                value = uiState.latestCbmDisplay,
                onValueChange = {},
                enabled = false,
                readOnly = true,
                label = { Text("CBM") },
                singleLine = true,
                modifier = Modifier
                    .weight(1.0f)
                    .testTag("input_papan_cbm_input")
            )
            OutlinedTextField(
                value = uiState.latestHargaDisplay,
                onValueChange = {},
                enabled = false,
                readOnly = true,
                label = { Text("Harga(rb)") },
                singleLine = true,
                modifier = Modifier
                    .weight(0.75f)
                    .testTag("input_papan_harga_input")
            )
        }
    }
}

@Composable
private fun InputPapanAddButton(
    kayuLabel: String,
    isLocked: Boolean,
    onAddClick: () -> Unit
) {
    if (!isLocked) {
        Button(
            onClick = onAddClick,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("input_papan_add_item_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = "Tambah Papan $kayuLabel")
            Spacer(Modifier.width(6.dp))
            Text("Tambah Papan $kayuLabel", fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun InputPapanDetailTableCard(
    kayuLabel: String,
    items: List<GalaranItemEntity>,
    isLocked: Boolean,
    isWideTable: Boolean,
    onEditItem: (Int) -> Unit,
    onRemoveItem: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    AppleSectionCard(
        title = "Detail Papan $kayuLabel (${items.size} Pcs)",
        modifier = modifier
    ) {
        if (items.isEmpty()) {
            Text(
                text = "Belum ada papan ${kayuLabel.lowercase()} dipilih. Tekan + Tambah Papan $kayuLabel di atas untuk memilih kode log dan mengisi ukuran papan.",
                style = MaterialTheme.typography.bodyMedium,
                color = ext.textSecondary
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.small)
                    .testTag("input_papan_detail_table")
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(ext.teakAmber.copy(alpha = 0.24f))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("KODE", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(0.95f))
                    Text("UKURAN", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1.2f))
                    if (isWideTable) {
                        Text("LA/LB", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                        Text("TA/TB", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.75f))
                    }
                    Text("CBM", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.95f))
                    Text("HARGA", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.weight(0.6f))
                    if (!isLocked) {
                        Spacer(modifier = Modifier.width(48.dp))
                    }
                }
                items.forEachIndexed { idx, item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (idx % 2 == 0) ext.zebraEven else ext.zebraOdd)
                            .clickable(enabled = !isLocked) { onEditItem(idx) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.kodePapan,
                            style = TabularNumberStyle.copy(
                                fontWeight = FontWeight.Medium,
                                fontSize = MaterialTheme.typography.bodySmall.fontSize
                            ),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = item.ukuran.ifBlank { "-" },
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1.2f)
                        )
                        if (isWideTable) {
                            Text(
                                text = "${formatPapanDimCompact(item.la)}/${formatPapanDimCompact(item.lb)}",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                textAlign = TextAlign.End,
                                color = ext.textSecondary,
                                modifier = Modifier.weight(0.75f)
                            )
                            Text(
                                text = "${formatPapanDimCompact(item.ta)}/${formatPapanDimCompact(item.tb)}",
                                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                textAlign = TextAlign.End,
                                color = ext.textSecondary,
                                modifier = Modifier.weight(0.75f)
                            )
                        }
                        Text(
                            text = AppHelpers.formatDecimalId(item.cbm, 6),
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = "${AppHelpers.formatIntId(item.hargaRibuan.roundToLong().toInt())}k",
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                            textAlign = TextAlign.End,
                            maxLines = 1,
                            modifier = Modifier.weight(0.6f)
                        )
                        if (!isLocked) {
                            IconButton(
                                onClick = { onRemoveItem(idx) }
                            ) {
                                Icon(
                                    Icons.Rounded.Delete,
                                    contentDescription = "Hapus papan",
                                    tint = ext.systemRed,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InputPapanSummaryAndActions(
    uiState: InputPapanUiState,
    onSaveLocal: () -> Unit,
    onSyncOnline: () -> Unit,
    onPrintClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    AppleSectionCard(title = "Ringkasan & Simpan") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text("Total Papan", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = "${uiState.totalPcs} Pcs",
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                    )
                )
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Total Volume", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = "${AppHelpers.formatDecimalId(uiState.totalCbm, 6)} m³",
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                    ),
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Total Harga", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                Text(
                    text = AppHelpers.formatRupiahId(uiState.totalHargaRp),
                    style = TabularNumberStyle.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = MaterialTheme.typography.titleMedium.fontSize
                    ),
                    color = ext.teakAmber
                )
            }
        }
        if (uiState.ukuranSummary != "-") {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "${uiState.effectiveKayuLabel}: ${uiState.ukuranSummary}",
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
                        .testTag("input_papan_save_local_button")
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
                        .testTag("input_papan_sync_lock_button")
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
                onClick = onPrintClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("input_papan_print_button")
            ) {
                Icon(Icons.Rounded.Print, contentDescription = "Print", modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Print", maxLines = 1)
            }
            if (uiState.palet.localId > 0L || uiState.isEditExistingServer) {
                OutlinedButton(
                    onClick = onDeleteClick,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = ext.systemRed),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("input_papan_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus Palet")
                    Spacer(Modifier.width(4.dp))
                    Text("Hapus")
                }
            }
        }
    }
}

@Composable
private fun InputPapanDetailDialog(
    kayuLabel: String = "Galaran",
    isKodePapanEditable: Boolean = false,
    tglPalet: String,
    kodePalet: String,
    idPaletServer: Long?,
    paletLocalId: Long,
    urutU1: Int,
    defaultHargaRibuan: Double,
    hargaRules: List<AppHelpers.PapanHargaRule> = emptyList(),
    existingItem: GalaranItemEntity?,
    logOptions: List<GalaranKayuLogOption>,
    onConfirm: (GalaranItemEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    val autoKodePapan = remember(existingItem, urutU1, kodePalet) {
        existingItem?.kodePapan?.takeIf { it.isNotBlank() }
            ?: AppHelpers.buildGalaranKodePapan(urutU1, kodePalet)
    }
    var kodePapanText by remember(autoKodePapan) {
        mutableStateOf(autoKodePapan)
    }
    val indexedLogOptions = remember(logOptions) {
        logOptions.map { IndexedLogOption(option = it, kodeLower = it.kodeLog.trim().lowercase()) }
    }
    val logByLowerKode = remember(indexedLogOptions) {
        indexedLogOptions.associate { it.kodeLower to it.option }
    }
    var selectedLog by remember(existingItem) {
        mutableStateOf(
            logOptions.firstOrNull { it.idLog == existingItem?.idLogServer }
                ?: if (existingItem == null) logOptions.firstOrNull() else null
        )
    }
    var hasTypedLogQuery by remember(existingItem) { mutableStateOf(false) }
    var logQuery by remember(existingItem) {
        mutableStateOf(selectedLog?.kodeLog ?: existingItem?.kodeLog.orEmpty())
    }
    var debouncedLogQuery by remember(existingItem) { mutableStateOf(logQuery) }
    var logExpanded by remember { mutableStateOf(false) }
    var filterLogByQuery by remember { mutableStateOf(false) }
    val logFieldInteractionSource = remember { MutableInteractionSource() }

    LaunchedEffect(logFieldInteractionSource) {
        logFieldInteractionSource.interactions.collect { interaction ->
            if (interaction is PressInteraction.Release) {
                filterLogByQuery = false
                logExpanded = true
            }
        }
    }

    LaunchedEffect(logOptions, existingItem) {
        if (hasTypedLogQuery) return@LaunchedEffect
        val resolved = logOptions.firstOrNull { it.idLog == existingItem?.idLogServer }
            ?: if (existingItem == null) logOptions.firstOrNull() else null
        if (resolved != null && selectedLog?.idLog != resolved.idLog) {
            selectedLog = resolved
            logQuery = resolved.kodeLog
            debouncedLogQuery = resolved.kodeLog
        }
    }

    LaunchedEffect(logQuery, logOptions.size) {
        if (logOptions.size > 100) {
            delay(120L)
        }
        debouncedLogQuery = logQuery
    }

    val filteredLogResult = remember(indexedLogOptions, debouncedLogQuery, filterLogByQuery) {
        filterLogOptionsFast(
            indexedOptions = indexedLogOptions,
            query = debouncedLogQuery,
            filterByQuery = filterLogByQuery,
            limit = MAX_VISIBLE_LOG_OPTIONS
        )
    }

    // Saat edit: Galaran memakai Field T sebagai default kolom P; selain Galaran memakai p_jadi
    val isGalaran = kayuLabel.trim().equals("Galaran", ignoreCase = true)
    val initialP = remember(existingItem, isGalaran) {
        when {
            existingItem == null -> ""
            isGalaran && existingItem.tValue > 0.0 -> formatPapanInputNumber(existingItem.tValue)
            existingItem.pJadi > 0.0 -> formatPapanInputNumber(existingItem.pJadi)
            isGalaran -> ""
            else -> ""
        }
    }
    var pText by remember(existingItem) { mutableStateOf(initialP) }
    var laText by remember(existingItem) { mutableStateOf(existingItem?.la?.takeIf { it > 0.0 }?.let(::formatPapanInputNumber).orEmpty()) }
    var lbText by remember(existingItem) { mutableStateOf(existingItem?.lb?.takeIf { it > 0.0 }?.let(::formatPapanInputNumber).orEmpty()) }
    var taText by remember(existingItem) { mutableStateOf(existingItem?.ta?.takeIf { it > 0.0 }?.let(::formatPapanInputNumber).orEmpty()) }
    var tbText by remember(existingItem) { mutableStateOf(existingItem?.tb?.takeIf { it > 0.0 }?.let(::formatPapanInputNumber).orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val pVal = pText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val laVal = laText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val lbVal = lbText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val taVal = taText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val tbVal = tbText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val papanTTiers = remember(kayuLabel, hargaRules) {
        AppHelpers.extractPapanTTiers(kayuLabel, hargaRules)
    }
    val metrics = remember(pVal, laVal, lbVal, taVal, tbVal, kayuLabel, papanTTiers) {
        AppHelpers.calculateGalaranMetrics(
            panjangPapan = pVal,
            la = laVal,
            lb = lbVal,
            ta = taVal,
            tb = tbVal,
            kayu = kayuLabel,
            availableTTiers = papanTTiers
        )
    }
    val hargaPerM3 = remember(kayuLabel, metrics.tValue, hargaRules) {
        AppHelpers.resolvePapanHargaPerM3(kayuLabel, metrics.tValue, hargaRules)
    }
    val resolvedHargaRibuan = remember(hargaPerM3, metrics.volum, metrics.tValue, existingItem, defaultHargaRibuan) {
        when {
            hargaPerM3 > 0.0 -> AppHelpers.calculatePapanHargaRibuan(metrics.volum, hargaPerM3)
            existingItem != null && existingItem.tValue == metrics.tValue && existingItem.cbm == metrics.volum ->
                existingItem.hargaRibuan
            hargaRules.isEmpty() -> defaultHargaRibuan
            else -> 0.0
        }
    }
    val resolvedHargaRp = resolvedHargaRibuan * 1000.0

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.large)
                .testTag("galaran_detail_input_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = if (existingItem != null) "Ubah Detail $kayuLabel" else "Tambah Detail $kayuLabel",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = AppHelpers.formatIsoToDdMmYyyy(tglPalet),
                            onValueChange = {},
                            enabled = false,
                            readOnly = true,
                            label = { Text("TANGGAL *", maxLines = 1) },
                            trailingIcon = {
                                Icon(
                                    imageVector = Icons.Rounded.CalendarToday,
                                    contentDescription = "Tanggal palet",
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("galaran_detail_tgl_input")
                        )

                        OutlinedTextField(
                            value = kodePalet,
                            onValueChange = {},
                            enabled = false,
                            readOnly = true,
                            label = { Text("KODE PALET *", maxLines = 1) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.9f)
                                .testTag("galaran_detail_kode_palet_input")
                        )
                    }

                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = logQuery,
                                onValueChange = {
                                    hasTypedLogQuery = true
                                    logQuery = it
                                    selectedLog = logByLowerKode[it.trim().lowercase()]
                                    filterLogByQuery = true
                                    logExpanded = true
                                    errorText = null
                                },
                                label = { Text("KODE LOG *", maxLines = 1) },
                                placeholder = { Text("Pilih log...") },
                                singleLine = true,
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            filterLogByQuery = false
                                            logExpanded = !logExpanded
                                        },
                                        modifier = Modifier.testTag("galaran_detail_kode_log_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (logExpanded) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Daftar Kode Log $kayuLabel"
                                        )
                                    }
                                },
                                interactionSource = logFieldInteractionSource,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .testTag("galaran_detail_kode_log_input")
                            )

                            OutlinedTextField(
                                value = kodePapanText,
                                onValueChange = {
                                    if (isKodePapanEditable) {
                                        kodePapanText = it
                                        errorText = null
                                    }
                                },
                                enabled = isKodePapanEditable,
                                readOnly = !isKodePapanEditable,
                                label = { Text("KODE PAPAN *", maxLines = 1) },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.9f)
                                    .testTag("galaran_detail_kode_papan_input")
                            )
                        }

                        if (logExpanded) {
                            Surface(
                                color = MaterialTheme.colorScheme.surface,
                                shape = MaterialTheme.shapes.small,
                                shadowElevation = 3.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 3.dp)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                                        MaterialTheme.shapes.small
                                    )
                                    .testTag("galaran_detail_kode_log_list")
                            ) {
                                if (filteredLogResult.visibleItems.isEmpty()) {
                                    Text(
                                        text = "Tidak ada stok Kode Log $kayuLabel yang cocok.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textSecondary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 160.dp)
                                    ) {
                                        itemsIndexed(
                                            items = filteredLogResult.visibleItems,
                                            key = { _, opt -> opt.idLog }
                                        ) { idx, opt ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        hasTypedLogQuery = true
                                                        selectedLog = opt
                                                        logQuery = opt.kodeLog
                                                        debouncedLogQuery = opt.kodeLog
                                                        logExpanded = false
                                                        errorText = null
                                                    }
                                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                                                    .testTag("galaran_detail_kode_log_option_${opt.idLog}"),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = opt.kodeLog,
                                                    style = TabularNumberStyle.copy(
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = MaterialTheme.typography.bodyMedium.fontSize
                                                    )
                                                )
                                                Text(
                                                    text = "Sisa ${AppHelpers.formatDecimalId(opt.sisaCbm, 3)} / ${AppHelpers.formatDecimalId(opt.cbmLog, 3)} m³",
                                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                                    color = ext.textSecondary
                                                )
                                            }
                                        }
                                        if (filteredLogResult.totalMatched > filteredLogResult.visibleItems.size) {
                                            item(key = "log_picker_more_hint") {
                                                HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                                                Text(
                                                    text = "Menampilkan ${filteredLogResult.visibleItems.size} dari ${AppHelpers.formatIntId(filteredLogResult.totalMatched)} log. Ketik kode log untuk mempersempit.",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = ext.textSecondary,
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 12.dp, vertical = 8.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    InputPapanStepperField(
                        label = "PANJANG PAPAN",
                        value = pText,
                        step = 1.0,
                        onValueChange = {
                            pText = it
                            errorText = null
                        },
                        fieldTestTag = "galaran_detail_p_input",
                        minusTestTag = "galaran_detail_p_minus",
                        plusTestTag = "galaran_detail_p_plus"
                    )

                    InputPapanStepperField(
                        label = "LEBAR SISI A",
                        value = laText,
                        step = 1.0,
                        onValueChange = {
                            laText = it
                            errorText = null
                        },
                        fieldTestTag = "galaran_detail_la_input",
                        minusTestTag = "galaran_detail_la_minus",
                        plusTestTag = "galaran_detail_la_plus"
                    )

                    InputPapanStepperField(
                        label = "LEBAR SISI B",
                        value = lbText,
                        step = 1.0,
                        onValueChange = {
                            lbText = it
                            errorText = null
                        },
                        fieldTestTag = "galaran_detail_lb_input",
                        minusTestTag = "galaran_detail_lb_minus",
                        plusTestTag = "galaran_detail_lb_plus"
                    )

                    InputPapanStepperField(
                        label = "TINGGI SISI A",
                        value = taText,
                        step = 0.1,
                        onValueChange = {
                            taText = it
                            errorText = null
                        },
                        fieldTestTag = "galaran_detail_ta_input",
                        minusTestTag = "galaran_detail_ta_minus",
                        plusTestTag = "galaran_detail_ta_plus"
                    )

                    InputPapanStepperField(
                        label = "TINGGI SISI B",
                        value = tbText,
                        step = 0.1,
                        onValueChange = {
                            tbText = it
                            errorText = null
                        },
                        fieldTestTag = "galaran_detail_tb_input",
                        minusTestTag = "galaran_detail_tb_minus",
                        plusTestTag = "galaran_detail_tb_plus"
                    )

                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(0.6f)) {
                                    Text("T", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = formatPapanInputNumber(metrics.tValue),
                                        style = TabularNumberStyle.copy(
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        modifier = Modifier.testTag("galaran_detail_t_preview")
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1.2f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text("Ukuran", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = metrics.ukuran,
                                        style = TabularNumberStyle.copy(
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.SemiBold
                                        ),
                                        modifier = Modifier.testTag("galaran_detail_ukuran_preview")
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1.2f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text("Volume / CBM", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = "${AppHelpers.formatDecimalId(metrics.volum, 6)} m³",
                                        style = TabularNumberStyle.copy(
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = ext.teakAmber,
                                        modifier = Modifier.testTag("galaran_detail_cbm_preview")
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "$kayuLabel • Harga/m³",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary
                                )
                                Text(
                                    text = if (hargaPerM3 > 0.0) {
                                        "Rp ${AppHelpers.formatIntId(hargaPerM3.roundToLong().toInt())}"
                                    } else {
                                        "Tarif belum ada"
                                    },
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
                                    color = ext.textSecondary,
                                    modifier = Modifier.testTag("galaran_detail_harga_satuan_preview")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Harga Papan",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary
                                )
                                Text(
                                    text = "Rp ${AppHelpers.formatIntId(resolvedHargaRp.roundToLong().toInt())}",
                                    style = TabularNumberStyle.copy(
                                        fontSize = MaterialTheme.typography.labelSmall.fontSize,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = ext.teakAmber,
                                    modifier = Modifier.testTag("galaran_detail_harga_preview")
                                )
                            }
                        }
                    }

                    if (!errorText.isNullOrBlank()) {
                        Text(
                            text = errorText!!,
                            style = MaterialTheme.typography.labelMedium,
                            color = ext.systemRed
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("galaran_detail_cancel_button")
                    ) {
                        Text("Batal")
                    }
                    Button(
                        onClick = {
                            val matchedLog = selectedLog
                                ?: logByLowerKode[logQuery.trim().lowercase()]
                            val cleanKodePapan = kodePapanText.trim()
                            when {
                                matchedLog == null && existingItem?.idLogServer == null ->
                                    errorText = "Pilih Kode Log $kayuLabel terlebih dahulu."
                                cleanKodePapan.isBlank() ->
                                    errorText = "Kode Papan wajib diisi."
                                pVal <= 0.0 || laVal <= 0.0 || lbVal <= 0.0 || taVal <= 0.0 || tbVal <= 0.0 ->
                                    errorText = "Lengkapi Panjang Papan, LA, LB, TA, dan TB (> 0)."
                                metrics.volum <= 0.0 ->
                                    errorText = "Volume CBM harus lebih besar dari 0."
                                else -> {
                                    onConfirm(
                                        GalaranItemEntity(
                                            localId = existingItem?.localId ?: 0L,
                                            serverId = existingItem?.serverId,
                                            paletLocalId = paletLocalId,
                                            idPaletServer = idPaletServer,
                                            idLogServer = matchedLog?.idLog ?: existingItem?.idLogServer,
                                            kodeLog = matchedLog?.kodeLog ?: existingItem?.kodeLog.orEmpty(),
                                            kodePapan = cleanKodePapan,
                                            tValue = metrics.tValue,
                                            pJadi = metrics.pJadi,
                                            lJadi = metrics.lJadi,
                                            tJadi = metrics.tJadi,
                                            la = laVal,
                                            lb = lbVal,
                                            ta = taVal,
                                            tb = tbVal,
                                            hargaRibuan = resolvedHargaRibuan,
                                            ukuran = metrics.ukuran,
                                            cbm = metrics.volum,
                                            kayu = kayuLabel,
                                            urutU1 = urutU1,
                                            syncStatus = existingItem?.syncStatus ?: SyncStatus.LOCAL_DRAFT
                                        )
                                    )
                                }
                            }
                        },
                        modifier = Modifier.testTag("galaran_detail_confirm_button")
                    ) {
                        Text(if (existingItem != null) "Simpan" else "Tambah")
                    }
                }
            }
        }
    }
}

@Composable
private fun InputPapanStepperField(
    label: String,
    value: String,
    step: Double,
    onValueChange: (String) -> Unit,
    fieldTestTag: String,
    minusTestTag: String,
    plusTestTag: String
) {
    fun adjust(delta: Double) {
        val current = value.replace(",", ".").toDoubleOrNull() ?: 0.0
        val next = (current + delta).coerceAtLeast(0.0)
        onValueChange(formatPapanInputNumber(next))
    }

    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true,
        trailingIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { adjust(-step) },
                    modifier = Modifier.testTag(minusTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Remove,
                        contentDescription = "Kurangi $label",
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = { adjust(step) },
                    modifier = Modifier.testTag(plusTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = "Tambah $label",
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        },
        modifier = Modifier
            .fillMaxWidth()
            .testTag(fieldTestTag)
    )
}

private fun formatPapanInputNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    return BigDecimal.valueOf(value)
        .setScale(2, RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
}

private fun formatPapanDimCompact(value: Double): String {
    if (value == 0.0) return "0"
    val asInt = value.toInt()
    return if (value == asInt.toDouble()) asInt.toString() else AppHelpers.formatDecimalId(value, 1)
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Input Papan Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun InputPapanScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        InputPapanScreen(
            paletLocalId = 0L,
            mode = InputPapanMode.GALARAN,
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Suyono",
                nik = "GL01",
                permPenerimaan = true
            ),
            config = SessionAndConfigEntity(
                alamatPerusahaan = "PT Pijar Sukma — Karanganyar"
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            onHomeClick = {},
            onLogoutClick = {},
            onBackToList = {}
        )
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Input Papan Basah Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun InputPapanBasahScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        InputPapanScreen(
            paletLocalId = 0L,
            mode = InputPapanMode.PAPAN_BASAH,
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Suyono",
                nik = "PB01",
                permPenerimaan = true
            ),
            config = SessionAndConfigEntity(
                alamatPerusahaan = "PT Pijar Sukma — Karanganyar"
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            onHomeClick = {},
            onLogoutClick = {},
            onBackToList = {}
        )
    }
}

