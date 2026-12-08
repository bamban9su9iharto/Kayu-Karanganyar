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
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Refresh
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
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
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
                            Text("+Penerimaan")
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
                                Text("+Penerimaan", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HasGalaranGrid(
                    monthTitle = selectedPeriod?.wulan ?: "Periode Aktif",
                    paletsWithItems = paletsWithItems,
                    onPaletClick = { entry ->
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
            session = session,
            existingEntry = activeDialogEntry,
            nextGalaranNumber = resolvedNextGalaranNum,
            adminOptions = mergedAdminOptions,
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
    session: ActiveUserSession,
    existingEntry: GalaranPaletWithItems?,
    nextGalaranNumber: Int = 1,
    adminOptions: List<String> = emptyList(),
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
    val initialAdmin = remember(existingPalet, session) {
        existingPalet?.admin?.ifBlank { null } ?: session.nama.ifBlank { session.userName }
    }
    var admin by remember(existingPalet) { mutableStateOf(initialAdmin) }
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

    var newUkuran by remember { mutableStateOf("120×12×2") }
    var newCbm by remember { mutableStateOf("0.042") }
    var newHargaRibuan by remember { mutableStateOf("2500") }
    var validationError by remember { mutableStateOf<String?>(null) }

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
                    text = "Detail Galaran (${draftItems.size} Pcs • ${AppHelpers.formatDecimalId(draftItems.sumOf { it.cbm }, 3)} m³)",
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
                            value = newUkuran,
                            onValueChange = { newUkuran = it },
                            label = { Text("Ukuran") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = newCbm,
                            onValueChange = { newCbm = it },
                            label = { Text("CBM") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        OutlinedTextField(
                            value = newHargaRibuan,
                            onValueChange = { newHargaRibuan = it },
                            label = { Text("Harga(rb)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                        IconButton(
                            onClick = {
                                val nextIdx = draftItems.size + 1
                                val parsedCbm = newCbm.replace(",", ".").toDoubleOrNull() ?: 0.0
                                val parsedHarga = newHargaRibuan.replace(",", ".").toDoubleOrNull() ?: 0.0
                                if (parsedCbm > 0.0) {
                                    draftItems.add(
                                        GalaranItemEntity(
                                            paletLocalId = existingPalet?.localId ?: 0L,
                                            kodePapan = "${nextIdx}${kodePalet.trim().ifBlank { defaultKode }}",
                                            ukuran = newUkuran.trim().ifBlank { "-" },
                                            cbm = parsedCbm,
                                            hargaRibuan = parsedHarga,
                                            kayu = "Galaran",
                                            urutU1 = nextIdx
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.size(48.dp).testTag("galaran_form_add_item_button")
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
                            modifier = Modifier.weight(0.95f)
                        )
                        Text(
                            text = "UKURAN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1.15f)
                        )
                        Text(
                            text = "CBM",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.75f)
                        )
                        Text(
                            text = "HARGA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.75f)
                        )
                        if (!isLocked) {
                            Spacer(modifier = Modifier.width(32.dp))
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
                                    modifier = Modifier.weight(1.15f)
                                )
                                Text(
                                    text = AppHelpers.formatDecimalId(item.cbm, 3),
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier.weight(0.75f)
                                )
                                Text(
                                    text = "${AppHelpers.formatIntId(item.hargaRibuan.toInt())}k",
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier.weight(0.75f)
                                )
                                if (!isLocked) {
                                    IconButton(
                                        onClick = { draftItems.removeAt(idx) },
                                        modifier = Modifier.size(32.dp)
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
