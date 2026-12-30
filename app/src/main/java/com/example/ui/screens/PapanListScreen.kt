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
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.PapanPaletWithItems
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.HasPapanGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.PapanPaletDetailDialog
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Layar baru Penerimaan Papan terpisah dengan tampilan HAS-Grid setara Penerimaan Kayu,
 * dilengkapi 2 filter utama:
 * 1. Filter Tipe Papan (`Papan Basah`, `Papan Kering`, `Papan Siap Pakai`)
 * 2. Filter Bulan (`produksi.sepekan`)
 */
@Composable
fun PapanListScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    selectedPapanType: PapanSubType,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    paletsWithItems: List<PapanPaletWithItems>,
    companyAddress: String = "PT Pijar Sukma — Karanganyar",
    isRefreshing: Boolean,
    onSelectPapanType: (PapanSubType) -> Unit,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onAddPalet: (() -> Unit)? = null,
    onOpenPaletForm: ((Long) -> Unit)? = null,
    onSavePalet: (PapanPaletEntity, List<PapanItemEntity>, Boolean) -> Unit,
    onDeletePalet: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    var periodMenuExpanded by remember { mutableStateOf(false) }
    var activeDetailEntry by remember { mutableStateOf<PapanPaletWithItems?>(null) }
    var activeDialogEntry by remember { mutableStateOf<PapanPaletWithItems?>(null) }
    var showFormDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Penerimaan Papan",
            subtitle = "Daftar Papan • ${selectedPapanType.label}",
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
            val ext = LocalKayuColors.current

            Column(modifier = Modifier.fillMaxSize()) {
                // Filter 1: 3 Tab Tipe Papan simetris sama lebar & adaptif dengan ikon (gaya Aktivitas Rebusan)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PapanSubType.entries.forEach { subType ->
                        val selected = selectedPapanType == subType
                        val tag = when (subType) {
                            PapanSubType.BASAH -> "papan_filter_basah"
                            PapanSubType.KERING -> "papan_filter_kering"
                            PapanSubType.SIAP_PAKAI -> "papan_filter_siap_pakai"
                        }
                        val icon = when (subType) {
                            PapanSubType.BASAH -> Icons.Rounded.WaterDrop
                            PapanSubType.KERING -> Icons.Rounded.WbSunny
                            PapanSubType.SIAP_PAKAI -> Icons.Rounded.Inventory2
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
                                .clickable { onSelectPapanType(subType) }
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
                                        contentDescription = subType.label,
                                        tint = contentTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = subType.label,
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
                                        contentDescription = subType.label,
                                        tint = contentTint,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.height(3.dp))
                                    Text(
                                        text = subType.label,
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

                // Filter 2: Bulan (produksi.sepekan) + Tombol Kirim Data, Refresh, +Penerimaan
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
                                .testTag("papan_sync_all_button")
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Data")
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("papan_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang papan")
                        }
                        Button(
                            onClick = {
                                if (onAddPalet != null) {
                                    onAddPalet()
                                } else {
                                    activeDialogEntry = null
                                    showFormDialog = true
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("papan_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan Papan")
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
                                    .testTag("papan_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang papan")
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
                                    .testTag("papan_sync_all_button")
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim Data", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    if (onAddPalet != null) {
                                        onAddPalet()
                                    } else {
                                        activeDialogEntry = null
                                        showFormDialog = true
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("papan_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan Papan")
                                Spacer(Modifier.width(6.dp))
                                Text("Penerimaan", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HasPapanGrid(
                    papanType = selectedPapanType,
                    monthTitle = selectedPeriod?.wulan ?: "Periode Aktif",
                    paletsWithItems = paletsWithItems,
                    onPaletClick = { entry ->
                        activeDetailEntry = entry
                    },
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }

    activeDetailEntry?.let { selectedEntry ->
        val latestEntry = paletsWithItems.firstOrNull {
            selectedEntry.palet.localId > 0L && it.palet.localId == selectedEntry.palet.localId
        } ?: selectedEntry
        PapanPaletDetailDialog(
            papanType = selectedPapanType,
            entry = latestEntry,
            companyAddress = companyAddress,
            onEditClick = { entryToEdit ->
                activeDetailEntry = null
                if (onOpenPaletForm != null) {
                    onOpenPaletForm(entryToEdit.palet.localId)
                } else {
                    activeDialogEntry = entryToEdit
                    showFormDialog = true
                }
            },
            onConfirmDelete = { localId ->
                activeDetailEntry = null
                onDeletePalet(localId)
            },
            onDismiss = { activeDetailEntry = null }
        )
    }

    if (showFormDialog) {
        PapanPaletDialog(
            papanType = selectedPapanType,
            session = session,
            existingEntry = activeDialogEntry,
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
private fun PapanPaletDialog(
    papanType: PapanSubType,
    session: ActiveUserSession,
    existingEntry: PapanPaletWithItems?,
    onSave: (PapanPaletEntity, List<PapanItemEntity>, Boolean) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    val existingPalet = existingEntry?.palet
    val isLocked = existingPalet?.syncStatus == SyncStatus.SYNCED_LOCKED

    val defaultKode = remember(existingPalet, papanType) {
        existingPalet?.kode ?: "PP${AppHelpers.currentTwoDigitYear()}-${System.currentTimeMillis() % 10000}"
    }
    var kode by remember(existingPalet) { mutableStateOf(defaultKode) }
    var tglDisplay by remember(existingPalet) {
        mutableStateOf(existingPalet?.tglDisplay ?: AppHelpers.todayIsoDate())
    }
    var admin by remember(existingPalet) {
        mutableStateOf(existingPalet?.admin?.ifBlank { null } ?: session.nama.ifBlank { session.userName })
    }

    val draftItems = remember(existingEntry) {
        mutableStateListOf<PapanItemEntity>().apply {
            existingEntry?.items?.let { addAll(it) }
        }
    }

    var newKayu by remember { mutableStateOf("Bayur") }
    var newUkuran by remember { mutableStateOf("200×20×2.5") }
    var newCbm by remember { mutableStateOf("0.048") }
    var newHargaRibuan by remember { mutableStateOf("3200") }
    var validationError by remember { mutableStateOf<String?>(null) }

    fun buildPalet(): PapanPaletEntity {
        val cleanDate = tglDisplay.trim().ifBlank { AppHelpers.todayIsoDate() }
        val grouping = AppHelpers.deriveDateGrouping(cleanDate)
        return PapanPaletEntity(
            localId = existingPalet?.localId ?: 0L,
            serverId = existingPalet?.serverId,
            papanType = existingPalet?.papanType ?: papanType.key,
            kode = kode.trim().ifBlank { defaultKode },
            tglFilter = existingPalet?.tglFilter?.ifBlank { cleanDate } ?: cleanDate,
            tglDisplay = cleanDate,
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
                        isLocked -> "Detail ${papanType.label}"
                        existingPalet != null -> "Ubah ${papanType.label}"
                        else -> "Catat ${papanType.label}"
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
                                    Text(
                                        text = if (papanType == PapanSubType.KERING) "Nama Oven" else "Kode Palet",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textSecondary
                                    )
                                    Text(
                                        text = kode.ifBlank { "-" },
                                        style = TabularNumberStyle.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize
                                        ),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (papanType == PapanSubType.KERING) "Tanggal Keluar" else "Tanggal Palet",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textSecondary
                                    )
                                    Text(
                                        text = tglDisplay.ifBlank { "-" },
                                        style = TabularNumberStyle.copy(
                                            fontWeight = FontWeight.Medium,
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize
                                        ),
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
                                    Text(
                                        text = "Admin / Teli",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textSecondary
                                    )
                                    Text(
                                        text = admin.ifBlank { "-" },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Total (${papanType.label})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.textSecondary
                                    )
                                    Text(
                                        text = "${draftItems.size} Pcs • ${AppHelpers.formatDecimalId(draftItems.sumOf { it.cbm }, 3)} m³",
                                        style = TabularNumberStyle.copy(
                                            fontWeight = FontWeight.Bold,
                                            fontSize = MaterialTheme.typography.bodySmall.fontSize
                                        ),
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
                            value = kode,
                            onValueChange = { kode = it },
                            label = { Text(if (papanType == PapanSubType.KERING) "Nama Oven (*)" else "Kode Palet (*)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("papan_form_kode_input")
                        )
                        OutlinedTextField(
                            value = tglDisplay,
                            onValueChange = { tglDisplay = it },
                            label = { Text(if (papanType == PapanSubType.KERING) "Tgl Keluar (*)" else "Tanggal (*)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("papan_form_tgl_input")
                        )
                    }
                    OutlinedTextField(
                        value = admin,
                        onValueChange = { admin = it },
                        label = { Text("Admin / Teli") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("papan_form_admin_input")
                    )
                }

                Text(
                    text = "Detail ${papanType.label} (${draftItems.size} Pcs • ${AppHelpers.formatDecimalId(draftItems.sumOf { it.cbm }, 3)} m³)",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )

                if (!isLocked) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newKayu,
                                onValueChange = { newKayu = it },
                                label = { Text("Jenis Kayu") },
                                singleLine = true,
                                modifier = Modifier.weight(0.95f)
                            )
                            OutlinedTextField(
                                value = newUkuran,
                                onValueChange = { newUkuran = it },
                                label = { Text("Ukuran") },
                                singleLine = true,
                                modifier = Modifier.weight(1.15f)
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newCbm,
                                onValueChange = { newCbm = it },
                                label = { Text("CBM") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = newHargaRibuan,
                                onValueChange = { newHargaRibuan = it },
                                label = { Text("Harga(rb)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = {
                                    val nextIdx = draftItems.size + 1
                                    val parsedCbm = newCbm.replace(",", ".").toDoubleOrNull() ?: 0.0
                                    val parsedHarga = newHargaRibuan.replace(",", ".").toDoubleOrNull() ?: 0.0
                                    if (parsedCbm > 0.0) {
                                        draftItems.add(
                                            PapanItemEntity(
                                                paletLocalId = existingPalet?.localId ?: 0L,
                                                kodePapan = "${nextIdx}${kode.trim().ifBlank { defaultKode }}",
                                                ukuran = newUkuran.trim().ifBlank { "-" },
                                                cbm = parsedCbm,
                                                hargaRibuan = parsedHarga,
                                                kayu = newKayu.trim().ifBlank { "Bayur" },
                                                urutU1 = nextIdx
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.size(48.dp).testTag("papan_form_add_item_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah papan")
                            }
                        }
                    }
                }

                // Tabel Detail Papan rapat seperti Detail Penerimaan MDF & Galaran
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.small)
                        .testTag("papan_detail_table")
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
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            text = "KAYU",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(0.75f)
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
                            modifier = Modifier.weight(0.7f)
                        )
                        Text(
                            text = "HARGA",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.7f)
                        )
                        if (!isLocked) {
                            Spacer(modifier = Modifier.width(32.dp))
                        }
                    }
                    if (draftItems.isEmpty()) {
                        Text(
                            text = "Belum ada detail item papan.",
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
                                    modifier = Modifier.weight(0.9f)
                                )
                                Text(
                                    text = item.kayu.ifBlank { "-" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(0.75f)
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
                                    modifier = Modifier.weight(0.7f)
                                )
                                Text(
                                    text = "${AppHelpers.formatIntId(item.hargaRibuan.toInt())}k",
                                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.bodySmall.fontSize),
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier.weight(0.7f)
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
                Button(onClick = onDismiss, modifier = Modifier.testTag("papan_form_close_button")) {
                    Text("Tutup")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { onSave(buildPalet(), draftItems.toList(), false) },
                        modifier = Modifier.testTag("papan_form_save_button")
                    ) {
                        Text("Simpan")
                    }
                    Button(
                        onClick = {
                            if (kode.isBlank() || tglDisplay.isBlank() || draftItems.isEmpty()) {
                                validationError = "Lengkapi Kode Palet, Tanggal, dan minimal 1 item papan."
                            } else {
                                onSave(buildPalet(), draftItems.toList(), true)
                            }
                        },
                        modifier = Modifier.testTag("papan_form_sync_button")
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
                            modifier = Modifier.testTag("papan_form_delete_button")
                        ) {
                            Text("Hapus", color = ext.systemRed)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("papan_form_cancel_button")
                    ) {
                        Text("Batal")
                    }
                }
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Penerimaan Papan Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun PapanListScreenPreview() {
    val samplePeriod = SepekanPeriodEntity(
        wulan = "November 2026",
        tglAwal = "2026-11-01",
        tglAkhir = "2026-11-30",
        sortOrder = 0
    )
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
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        PapanListScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Papan",
                nik = "PP01",
                permPenerimaan = true
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            selectedPapanType = PapanSubType.BASAH,
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            paletsWithItems = listOf(PapanPaletWithItems(palet, items)),
            isRefreshing = false,
            onSelectPapanType = {},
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
