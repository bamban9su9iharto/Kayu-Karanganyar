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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.ArrowDropUp
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.GalaranKayuLogOption
import com.example.data.repository.GalaranPaletWithItems
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.HasGalaranGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Layar Penerimaan Galaran dengan tampilan HAS-Grid serupa Penerimaan Kayu (`PenerimaanListScreen`),
 * terhubung ke query `produksi.papan_graji` (`kayu = 'galaran'`, `id_jual = 0`),
 * `produksi.papan_palet`, dan filter bulanan `produksi.sepekan`.
 */
@Composable
fun GalaranListScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    paletsWithItems: List<GalaranPaletWithItems>,
    nextGalaranNumber: Int = 1,
    adminOptions: List<String> = emptyList(),
    latestAdmin: String = "",
    logOptions: List<GalaranKayuLogOption> = emptyList(),
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onRefreshSupport: () -> Unit = {},
    onSyncAllReady: () -> Unit,
    onSavePalet: (GalaranPaletEntity, List<GalaranItemEntity>, Boolean) -> Unit,
    onDeletePalet: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    var periodMenuExpanded by remember { mutableStateOf(false) }
    var activeDialogEntry by remember { mutableStateOf<GalaranPaletWithItems?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }

    val localMaxGalaranNum = remember(paletsWithItems) {
        paletsWithItems.mapNotNull { AppHelpers.extractGalaranNumber(it.palet.kodePalet) }.maxOrNull() ?: 0
    }
    val resolvedNextGalaranNum = maxOf(nextGalaranNumber, localMaxGalaranNum + 1, 1)
    val mergedAdminOptions = remember(adminOptions, paletsWithItems) {
        (adminOptions + paletsWithItems.mapNotNull { it.palet.admin.trim().takeIf { a -> a.isNotBlank() } })
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }
    val resolvedLatestAdmin = remember(latestAdmin, paletsWithItems) {
        latestAdmin.trim().ifBlank {
            paletsWithItems
                .sortedWith(
                    compareByDescending<GalaranPaletWithItems> { it.palet.serverId ?: 0L }
                        .thenByDescending { it.palet.tglPalet }
                        .thenByDescending { it.palet.localId }
                )
                .firstOrNull { it.palet.admin.isNotBlank() }
                ?.palet
                ?.admin
                ?.trim()
                .orEmpty()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Penerimaan Galaran",
            subtitle = "Daftar Palet & Papan • Kayu Galaran",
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
                                .testTag("galaran_sync_all_button")
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Data")
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("galaran_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang galaran")
                        }
                        Button(
                            onClick = {
                                onRefreshSupport()
                                activeDialogEntry = null
                                showFormDialog = true
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("galaran_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan Galaran")
                            Spacer(Modifier.width(6.dp))
                            Text("Penerimaan")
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
                                    .testTag("galaran_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang galaran")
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
                                    .testTag("galaran_sync_all_button")
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim Data", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    onRefreshSupport()
                                    activeDialogEntry = null
                                    showFormDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("galaran_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan Galaran")
                                Spacer(Modifier.width(6.dp))
                                Text("Penerimaan", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HasGalaranGrid(
                    monthTitle = selectedPeriod?.wulan ?: "Periode Aktif",
                    paletsWithItems = paletsWithItems,
                    onPaletClick = { entry ->
                        if (entry.palet.syncStatus != SyncStatus.SYNCED_LOCKED) {
                            onRefreshSupport()
                        }
                        activeDialogEntry = entry
                        showFormDialog = true
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    if (showFormDialog) {
        GalaranPaletDialog(
            existingEntry = activeDialogEntry,
            nextGalaranNumber = resolvedNextGalaranNum,
            adminOptions = mergedAdminOptions,
            latestAdmin = resolvedLatestAdmin,
            logOptions = logOptions,
            onSave = { palet, items, syncNow ->
                onSavePalet(palet, items, syncNow)
                showFormDialog = false
                activeDialogEntry = null
            },
            onDelete = { localId ->
                onDeletePalet(localId)
                showFormDialog = false
                activeDialogEntry = null
            },
            onDismiss = {
                showFormDialog = false
                activeDialogEntry = null
            }
        )
    }
}

@Composable
private fun GalaranPaletDialog(
    existingEntry: GalaranPaletWithItems?,
    nextGalaranNumber: Int = 1,
    adminOptions: List<String> = emptyList(),
    latestAdmin: String = "",
    logOptions: List<GalaranKayuLogOption> = emptyList(),
    onSave: (GalaranPaletEntity, List<GalaranItemEntity>, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    val existingPalet = existingEntry?.palet
    val isLocked = existingPalet?.syncStatus == SyncStatus.SYNCED_LOCKED

    var hasEditedKodeManually by remember(existingPalet) { mutableStateOf(false) }
    val defaultKode = remember(existingPalet) {
        existingPalet?.kodePalet ?: AppHelpers.buildGalaranPaletCode(nextGalaranNumber)
    }
    var kodePalet by remember(existingPalet) { mutableStateOf(defaultKode) }
    LaunchedEffect(existingPalet, nextGalaranNumber) {
        if (existingPalet == null && !hasEditedKodeManually) {
            kodePalet = AppHelpers.buildGalaranPaletCode(nextGalaranNumber)
        }
    }
    var tglPalet by remember(existingPalet) {
        mutableStateOf(existingPalet?.tglPalet ?: AppHelpers.todayIsoDate())
    }
    var hasEditedAdminManually by remember(existingPalet) { mutableStateOf(false) }
    val initialAdmin = remember(existingPalet, latestAdmin) {
        existingPalet?.admin?.ifBlank { null } ?: latestAdmin.trim()
    }
    var admin by remember(existingPalet) { mutableStateOf(initialAdmin) }
    LaunchedEffect(existingPalet, latestAdmin) {
        if (existingPalet == null && !hasEditedAdminManually && latestAdmin.isNotBlank()) {
            admin = latestAdmin.trim()
        }
    }
    var adminExpanded by remember(existingPalet) { mutableStateOf(false) }
    var filterAdminByQuery by remember(existingPalet) { mutableStateOf(false) }
    val filteredAdminOptions = remember(admin, adminOptions, filterAdminByQuery) {
        val q = admin.trim()
        if (!filterAdminByQuery || q.isBlank()) adminOptions
        else adminOptions.filter { it.contains(q, ignoreCase = true) }
    }

    val draftItems = remember(existingEntry) {
        mutableStateListOf<GalaranItemEntity>().apply {
            existingEntry?.items?.let { addAll(it) }
        }
    }

    var newHargaRibuan by remember { mutableStateOf("0") }
    var showDetailDialog by remember { mutableStateOf(false) }
    var editingItemIndex by remember { mutableStateOf<Int?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    val latestItem = draftItems.lastOrNull()
    val latestUkuranDisplay = remember(latestItem) {
        latestItem?.ukuran?.takeIf { it.isNotBlank() } ?: "-"
    }
    val latestCbmDisplay = remember(latestItem) {
        AppHelpers.formatDecimalId(latestItem?.cbm ?: 0.0, 6)
    }

    fun buildPalet(): GalaranPaletEntity {
        val cleanDate = tglPalet.trim().ifBlank { AppHelpers.todayIsoDate() }
        val grouping = AppHelpers.deriveDateGrouping(cleanDate)
        return GalaranPaletEntity(
            localId = existingPalet?.localId ?: 0L,
            serverId = existingPalet?.serverId,
            kodePalet = kodePalet.trim().ifBlank { defaultKode },
            tglPalet = cleanDate,
            namaDisplay = existingPalet?.namaDisplay.orEmpty(),
            bulan = existingPalet?.bulan?.ifBlank { grouping.wulanLabel.uppercase() } ?: grouping.wulanLabel.uppercase(),
            wk = existingPalet?.wk ?: grouping.weekNumber,
            wik = existingPalet?.wik.orEmpty(),
            wln = existingPalet?.wln ?: cleanDate.drop(5).take(2).ifBlank { "01" },
            hariLabel = grouping.hariLabel,
            admin = admin.trim(),
            jmlPcs = draftItems.size,
            totalCbm = draftItems.sumOf { it.cbm },
            syncStatus = existingPalet?.syncStatus ?: SyncStatus.LOCAL_DRAFT
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.fillMaxWidth(0.95f),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = when {
                        isLocked -> "Detail Palet Galaran"
                        existingPalet != null -> "Ubah Palet Galaran"
                        else -> "Catat Palet Galaran"
                    },
                    modifier = Modifier.weight(1f)
                )
                if (existingPalet != null) {
                    NotaSyncBadge(status = existingPalet.syncStatus)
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
                if (isLocked) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ext.hairlineDivider.copy(alpha = 0.6f), MaterialTheme.shapes.small)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Kode Palet", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = kodePalet.ifBlank { "-" },
                                        style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Tanggal Palet", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = tglPalet.ifBlank { "-" },
                                        style = TabularNumberStyle.copy(fontWeight = FontWeight.Medium, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Admin / Teli", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = admin.ifBlank { "-" },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Total", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                    Text(
                                        text = "${draftItems.size} Pcs • ${AppHelpers.formatDecimalId(draftItems.sumOf { it.cbm }, 3)} m³",
                                        style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold, fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                        color = ext.teakAmber,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = kodePalet,
                            onValueChange = {
                                hasEditedKodeManually = true
                                kodePalet = it
                            },
                            label = { Text("Kode Palet (*)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("galaran_form_kode_input")
                        )
                        OutlinedTextField(
                            value = tglPalet,
                            onValueChange = { tglPalet = it },
                            label = { Text("Tanggal (*)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("galaran_form_tgl_input")
                        )
                    }
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = admin,
                                onValueChange = {
                                    hasEditedAdminManually = true
                                    admin = it
                                    filterAdminByQuery = true
                                    adminExpanded = true
                                },
                                label = { Text("Admin / Teli") },
                                placeholder = { Text("Ketik atau pilih admin...") },
                                singleLine = true,
                                trailingIcon = {
                                    IconButton(
                                        onClick = {
                                            filterAdminByQuery = false
                                            adminExpanded = !adminExpanded
                                        },
                                        modifier = Modifier.testTag("galaran_admin_dropdown_toggle")
                                    ) {
                                        Icon(
                                            imageVector = if (adminExpanded) Icons.Rounded.ArrowDropUp else Icons.Rounded.ArrowDropDown,
                                            contentDescription = "Daftar Admin Galaran"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .onFocusChanged { focusState ->
                                        if (focusState.isFocused) {
                                            filterAdminByQuery = admin.isNotBlank() && admin != initialAdmin
                                            adminExpanded = true
                                        }
                                    }
                                    .testTag("galaran_form_admin_input")
                            )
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
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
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
                        if (adminExpanded && filteredAdminOptions.isNotEmpty()) {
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
                                    .testTag("galaran_admin_dropdown_list")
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
                                                    hasEditedAdminManually = true
                                                    admin = option
                                                    adminExpanded = false
                                                }
                                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Detail Galaran (${draftItems.size} Pcs • ${AppHelpers.formatDecimalId(draftItems.sumOf { it.cbm }, 6)} m³)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (!isLocked) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = latestUkuranDisplay,
                            onValueChange = {},
                            enabled = false,
                            readOnly = true,
                            label = { Text("Ukuran") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.15f)
                                .testTag("galaran_form_ukuran_input")
                        )
                        OutlinedTextField(
                            value = latestCbmDisplay,
                            onValueChange = {},
                            enabled = false,
                            readOnly = true,
                            label = { Text("CBM") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.0f)
                                .testTag("galaran_form_cbm_input")
                        )
                        OutlinedTextField(
                            value = newHargaRibuan,
                            onValueChange = { newHargaRibuan = it },
                            label = { Text("Harga(rb)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(0.75f)
                                .testTag("galaran_form_harga_input")
                        )
                        IconButton(
                            onClick = {
                                editingItemIndex = null
                                showDetailDialog = true
                            },
                            modifier = Modifier.testTag("galaran_form_add_item_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah papan galaran")
                        }
                    }
                }

                // Tabel Detail Galaran rapat seperti Detail Penerimaan MDF
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.small)
                        .testTag("galaran_detail_table")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(ext.teakAmber.copy(alpha = 0.24f))
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "KODE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(0.85f)
                        )
                        Text(
                            text = "UKURAN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1.1f)
                        )
                        Text(
                            text = "CBM",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = "HARGA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.6f)
                        )
                        if (!isLocked) {
                            Spacer(modifier = Modifier.width(48.dp))
                        }
                    }
                    if (draftItems.isEmpty()) {
                        Text(
                            text = "Belum ada detail item galaran.",
                            style = MaterialTheme.typography.bodySmall,
                            color = ext.textSecondary,
                            modifier = Modifier.padding(10.dp)
                        )
                    } else {
                        draftItems.forEachIndexed { idx, item ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (idx % 2 == 0) ext.zebraEven else ext.zebraOdd)
                                    .clickable(enabled = !isLocked) {
                                        editingItemIndex = idx
                                        showDetailDialog = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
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
                                    modifier = Modifier.weight(0.85f)
                                )
                                Text(
                                    text = item.ukuran.ifBlank { "-" },
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1.1f)
                                )
                                Text(
                                    text = AppHelpers.formatDecimalId(item.cbm, 6),
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier.weight(0.95f)
                                )
                                Text(
                                    text = "${AppHelpers.formatIntId(item.hargaRibuan.toInt())}k",
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier.weight(0.6f)
                                )
                                if (!isLocked) {
                                    IconButton(
                                        onClick = { draftItems.removeAt(idx) }
                                    ) {
                                        Icon(
                                            Icons.Rounded.Delete,
                                            contentDescription = "Hapus item",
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
        },
        confirmButton = {
            if (isLocked) {
                Button(onClick = onDismiss, modifier = Modifier.testTag("galaran_form_close_button")) {
                    Text("Tutup")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSave(buildPalet(), draftItems.toList(), false) },
                        modifier = Modifier.testTag("galaran_form_save_button")
                    ) {
                        Text("Simpan")
                    }
                    Button(
                        onClick = {
                            if (kodePalet.isBlank() || tglPalet.isBlank() || draftItems.isEmpty()) {
                                validationError = "Lengkapi Kode Palet, Tanggal, dan minimal 1 item galaran."
                            } else {
                                onSave(buildPalet(), draftItems.toList(), true)
                            }
                        },
                        modifier = Modifier.testTag("galaran_form_sync_button")
                    ) {
                        Text("Kirim & Kunci")
                    }
                }
            }
        },
        dismissButton = {
            if (!isLocked) {
                Row {
                    if (existingPalet != null && existingPalet.localId > 0L) {
                        TextButton(
                            onClick = { onDelete(existingPalet.localId) },
                            modifier = Modifier.testTag("galaran_form_delete_button")
                        ) {
                            Text("Hapus", color = ext.systemRed)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("galaran_form_cancel_button")
                    ) {
                        Text("Batal")
                    }
                }
            }
        }
    )

    if (showDetailDialog) {
        val currentKodePalet = kodePalet.trim().ifBlank { defaultKode }
        val editingItem = editingItemIndex?.let { idx -> draftItems.getOrNull(idx) }
        val nextSeq = editingItem?.urutU1?.takeIf { it > 0 }
            ?: ((draftItems.maxOfOrNull { it.urutU1 } ?: draftItems.size) + 1)
        val defaultHargaRibuan = editingItem?.hargaRibuan
            ?: (newHargaRibuan.replace(",", ".").toDoubleOrNull() ?: 0.0)
        val adjustedLogOptions = remember(logOptions, draftItems.toList(), editingItemIndex) {
            val draftUsedByLogId = draftItems
                .filterIndexed { i, _ -> i != editingItemIndex }
                .filter { (it.idLogServer ?: 0L) > 0L }
                .groupBy { it.idLogServer!! }
                .mapValues { (_, list) -> list.sumOf { it.cbm } }
            val merged = logOptions.map { opt ->
                val draftExtra = draftUsedByLogId[opt.idLog] ?: 0.0
                opt.copy(usedCbm = opt.usedCbm + draftExtra)
            }.filter { opt ->
                opt.usedCbm < opt.cbmLog || opt.idLog == editingItem?.idLogServer
            }
            if (editingItem?.idLogServer != null &&
                editingItem.idLogServer > 0L &&
                merged.none { it.idLog == editingItem.idLogServer }
            ) {
                listOf(
                    GalaranKayuLogOption(
                        idLog = editingItem.idLogServer,
                        kodeLog = editingItem.kodeLog.ifBlank { "#${editingItem.idLogServer}" },
                        cbmLog = maxOf(editingItem.cbm, 0.0),
                        usedCbm = 0.0
                    )
                ) + merged
            } else {
                merged
            }
        }

        GalaranDetailInputDialog(
            tglPalet = tglPalet.trim().ifBlank { AppHelpers.todayIsoDate() },
            kodePalet = currentKodePalet,
            idPaletServer = existingPalet?.serverId,
            paletLocalId = existingPalet?.localId ?: 0L,
            urutU1 = nextSeq,
            defaultHargaRibuan = defaultHargaRibuan,
            existingItem = editingItem,
            logOptions = adjustedLogOptions,
            onConfirm = { savedItem ->
                val editIdx = editingItemIndex
                if (editIdx != null && editIdx in draftItems.indices) {
                    draftItems[editIdx] = savedItem
                } else {
                    draftItems.add(savedItem)
                }
                validationError = null
                showDetailDialog = false
                editingItemIndex = null
            },
            onDismiss = {
                showDetailDialog = false
                editingItemIndex = null
            }
        )
    }
}

@Composable
private fun GalaranDetailInputDialog(
    tglPalet: String,
    kodePalet: String,
    idPaletServer: Long?,
    paletLocalId: Long,
    urutU1: Int,
    defaultHargaRibuan: Double,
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
    var selectedLog by remember(existingItem, logOptions) {
        mutableStateOf(
            logOptions.firstOrNull { it.idLog == existingItem?.idLogServer }
                ?: if (existingItem == null) logOptions.firstOrNull() else null
        )
    }
    var logQuery by remember(selectedLog) {
        mutableStateOf(selectedLog?.kodeLog ?: existingItem?.kodeLog.orEmpty())
    }
    var logExpanded by remember { mutableStateOf(false) }
    var filterLogByQuery by remember { mutableStateOf(false) }

    val filteredLogs = remember(logOptions, logQuery, filterLogByQuery) {
        val q = logQuery.trim()
        if (!filterLogByQuery || q.isBlank()) logOptions
        else logOptions.filter { it.kodeLog.contains(q, ignoreCase = true) }
    }

    // Saat edit: default kolom P diambil dari Field T sesuai ketentuan
    val initialP = remember(existingItem) {
        when {
            existingItem == null -> ""
            existingItem.tValue > 0.0 -> formatGalaranInputNumber(existingItem.tValue)
            existingItem.pJadi > 0.0 -> formatGalaranInputNumber(existingItem.pJadi)
            else -> ""
        }
    }
    var pText by remember(existingItem) { mutableStateOf(initialP) }
    var laText by remember(existingItem) { mutableStateOf(existingItem?.la?.takeIf { it > 0.0 }?.let(::formatGalaranInputNumber).orEmpty()) }
    var lbText by remember(existingItem) { mutableStateOf(existingItem?.lb?.takeIf { it > 0.0 }?.let(::formatGalaranInputNumber).orEmpty()) }
    var taText by remember(existingItem) { mutableStateOf(existingItem?.ta?.takeIf { it > 0.0 }?.let(::formatGalaranInputNumber).orEmpty()) }
    var tbText by remember(existingItem) { mutableStateOf(existingItem?.tb?.takeIf { it > 0.0 }?.let(::formatGalaranInputNumber).orEmpty()) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val pVal = pText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val laVal = laText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val lbVal = lbText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val taVal = taText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val tbVal = tbText.replace(",", ".").toDoubleOrNull() ?: 0.0
    val metrics = remember(pVal, laVal, lbVal, taVal, tbVal) {
        AppHelpers.calculateGalaranMetrics(pVal, laVal, lbVal, taVal, tbVal)
    }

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
                    text = if (existingItem != null) "Ubah Detail Galaran" else "Tambah Detail Galaran",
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
                                    logQuery = it
                                    selectedLog = logOptions.firstOrNull { opt ->
                                        opt.kodeLog.equals(it.trim(), ignoreCase = true)
                                    }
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
                                            contentDescription = "Daftar Kode Log Galaran"
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .weight(1.1f)
                                    .onFocusChanged { focus ->
                                        if (focus.isFocused) {
                                            filterLogByQuery = false
                                            logExpanded = true
                                        }
                                    }
                                    .testTag("galaran_detail_kode_log_input")
                            )

                            OutlinedTextField(
                                value = autoKodePapan,
                                onValueChange = {},
                                enabled = false,
                                readOnly = true,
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
                                if (filteredLogs.isEmpty()) {
                                    Text(
                                        text = "Tidak ada stok Kode Log Galaran yang tersisa.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textSecondary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                } else {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 150.dp)
                                            .verticalScroll(rememberScrollState())
                                    ) {
                                        filteredLogs.forEachIndexed { idx, opt ->
                                            if (idx > 0) {
                                                HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                                            }
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        selectedLog = opt
                                                        logQuery = opt.kodeLog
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
                                    }
                                }
                            }
                        }
                    }

                    GalaranStepperField(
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

                    GalaranStepperField(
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

                    GalaranStepperField(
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

                    GalaranStepperField(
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

                    GalaranStepperField(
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
                                        text = formatGalaranInputNumber(metrics.tValue),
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
                                Text("Kayu • Harga", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                                Text(
                                    text = "Galaran • Rp ${AppHelpers.formatIntId((defaultHargaRibuan * 1000.0).toInt())}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary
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
                                ?: logOptions.firstOrNull { it.kodeLog.equals(logQuery.trim(), ignoreCase = true) }
                            when {
                                matchedLog == null && existingItem?.idLogServer == null ->
                                    errorText = "Pilih Kode Log Galaran terlebih dahulu."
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
                                            kodePapan = autoKodePapan,
                                            tValue = metrics.tValue,
                                            pJadi = metrics.pJadi,
                                            lJadi = metrics.lJadi,
                                            tJadi = metrics.tJadi,
                                            la = laVal,
                                            lb = lbVal,
                                            ta = taVal,
                                            tb = tbVal,
                                            hargaRibuan = defaultHargaRibuan,
                                            ukuran = metrics.ukuran,
                                            cbm = metrics.volum,
                                            kayu = "Galaran",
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
private fun GalaranStepperField(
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
        onValueChange(formatGalaranInputNumber(next))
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

private fun formatGalaranInputNumber(value: Double): String {
    if (!value.isFinite()) return "0"
    return java.math.BigDecimal.valueOf(value)
        .setScale(2, java.math.RoundingMode.HALF_UP)
        .stripTrailingZeros()
        .toPlainString()
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Penerimaan Galaran Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun GalaranListScreenPreview() {
    val samplePeriod = SepekanPeriodEntity(
        wulan = "November 2026",
        tglAwal = "2026-11-01",
        tglAkhir = "2026-11-30",
        sortOrder = 0
    )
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
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        GalaranListScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Galaran",
                nik = "GL01",
                permPenerimaan = true
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            paletsWithItems = listOf(GalaranPaletWithItems(palet, items)),
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onSyncAllReady = {},
            onSavePalet = { _, _, _ -> },
            onDeletePalet = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}
