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
import com.example.data.local.ModuleNoteEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.KayuTopBar
import com.example.ui.components.NotaSyncBadge
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Layar operasional untuk modul Penerimaan MDF, Aktivitas Rebusan,
 * serta Penjualan/Pemakaian Kayu, Papan, dan MDF dengan filter per bulan (`produksi.sepekan`),
 * sinkronisasi MySQL online, penyimpanan SQLite lokal, dan penguncian audit.
 */
@Composable
fun OperationalModuleScreen(
    moduleType: String,
    moduleTitle: String,
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    notes: List<ModuleNoteEntity>,
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onSaveNote: (ModuleNoteEntity) -> Unit,
    onLockNote: (ModuleNoteEntity) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    OperationalModuleContent(
        moduleType = moduleType,
        moduleTitle = moduleTitle,
        session = session,
        connectionState = connectionState,
        periods = periods,
        selectedPeriod = selectedPeriod,
        notes = notes,
        isRefreshing = isRefreshing,
        onSelectPeriod = onSelectPeriod,
        onRefresh = onRefresh,
        onSyncAllReady = onSyncAllReady,
        onSaveNote = onSaveNote,
        onLockNote = onLockNote,
        onDeleteNote = onDeleteNote,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick
    )
}

@Composable
private fun OperationalModuleContent(
    moduleType: String,
    moduleTitle: String,
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    notes: List<ModuleNoteEntity>,
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onSaveNote: (ModuleNoteEntity) -> Unit,
    onLockNote: (ModuleNoteEntity) -> Unit,
    onDeleteNote: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var showFormDialog by remember { mutableStateOf(false) }
    var activeEditingNote by remember { mutableStateOf<ModuleNoteEntity?>(null) }
    val ext = LocalKayuColors.current

    val defaultUnit = when (moduleType) {
        "MDF_MASUK" -> "Palet"
        "PENJUALAN_MDF" -> "Lembar"
        "REBUSAN" -> "Batch"
        else -> "m³"
    }

    val defaultPrefix = when (moduleType) {
        "MDF_MASUK" -> "MDF"
        "REBUSAN" -> "RBS"
        "PENJUALAN_KAYU" -> "JLK"
        "PENJUALAN_PAPAN" -> "JLP"
        "PENJUALAN_MDF" -> "JLM"
        else -> moduleType.take(3).uppercase()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = moduleTitle,
            subtitle = "Operasional PT Pijar Sukma",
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
                                .testTag("module_sync_all_button")
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Data")
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("module_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data modul")
                        }
                        Button(
                            onClick = {
                                activeEditingNote = null
                                showFormDialog = true
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("module_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Catatan")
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
                                    .testTag("module_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data modul")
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
                                    .testTag("module_sync_all_button")
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim Data", maxLines = 1)
                            }
                            Button(
                                onClick = {
                                    activeEditingNote = null
                                    showFormDialog = true
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("module_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah Catatan")
                                Spacer(Modifier.width(6.dp))
                                Text("+ Tambah", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                val scopedNotes = remember(notes, moduleType) {
                    notes.filter { it.moduleType == moduleType }
                }

                // Ringkasan Bulanan
                val totalQty = remember(scopedNotes) { scopedNotes.sumOf { it.jumlah } }
                val totalRp = remember(scopedNotes) { scopedNotes.sumOf { it.nilaiRp } }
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
                        Text(
                            text = "${scopedNotes.size} Catatan • ${AppHelpers.formatDecimalId(totalQty, 2)} $defaultUnit • ${AppHelpers.formatRupiahId(totalRp)}",
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                if (scopedNotes.isEmpty()) {
                    AppleSectionCard {
                        Text(
                            text = "Belum ada catatan $moduleTitle pada periode $monthLabel. Tekan tombol Muat Ulang untuk menyinkronkan dari server atau Tambah untuk membuat catatan baru.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = ext.textSecondary
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .testTag("module_notes_list"),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        itemsIndexed(
                            items = scopedNotes,
                            key = { index, note ->
                                if (note.localId > 0L) "local_${note.localId}"
                                else "mem_${index}_${note.moduleType}_${note.kodeDokumen}_${note.tanggal}"
                            }
                        ) { _, note ->
                            ModuleNoteCard(
                                note = note,
                                onClick = {
                                    activeEditingNote = note
                                    showFormDialog = true
                                },
                                onLockClick = { onLockNote(note) },
                                onDeleteClick = { onDeleteNote(note.localId) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFormDialog) {
        ModuleNoteFormDialog(
            moduleType = moduleType,
            moduleTitle = moduleTitle,
            defaultPrefix = defaultPrefix,
            defaultUnit = defaultUnit,
            session = session,
            existingNote = activeEditingNote,
            onSaveLocal = { prepared ->
                onSaveNote(prepared)
                showFormDialog = false
                activeEditingNote = null
            },
            onSyncAndLock = { prepared ->
                onLockNote(prepared)
                showFormDialog = false
                activeEditingNote = null
            },
            onDelete = { localId ->
                onDeleteNote(localId)
                showFormDialog = false
                activeEditingNote = null
            },
            onDismiss = {
                showFormDialog = false
                activeEditingNote = null
            }
        )
    }
}

@Composable
private fun ModuleNoteCard(
    note: ModuleNoteEntity,
    onClick: () -> Unit,
    onLockClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    AppleSectionCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("module_note_card_${note.localId}")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = note.kodeDokumen,
                        style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(8.dp))
                    NotaSyncBadge(status = note.syncStatus)
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${note.tanggal} • ${note.pihakTerkait}",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${note.spesifikasi} (${AppHelpers.formatDecimalId(note.jumlah, 2)} ${note.satuan})",
                    style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (note.catatan.isNotBlank()) {
                    Text(
                        text = note.catatan,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (!note.lastSyncError.isNullOrBlank() && note.syncStatus != SyncStatus.SYNCED_LOCKED) {
                    Text(
                        text = note.lastSyncError,
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemRed,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = AppHelpers.formatRupiahId(note.nilaiRp),
                    style = TabularNumberStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = ext.teakAmber
                )
                if (note.syncStatus != SyncStatus.SYNCED_LOCKED) {
                    Row {
                        IconButton(
                            onClick = onLockClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("module_note_sync_${note.localId}")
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
                                .testTag("module_note_delete_${note.localId}")
                        ) {
                            Icon(
                                Icons.Rounded.Delete,
                                contentDescription = "Hapus Catatan",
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
private fun ModuleNoteFormDialog(
    moduleType: String,
    moduleTitle: String,
    defaultPrefix: String,
    defaultUnit: String,
    session: ActiveUserSession,
    existingNote: ModuleNoteEntity?,
    onSaveLocal: (ModuleNoteEntity) -> Unit,
    onSyncAndLock: (ModuleNoteEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val isLocked = existingNote?.syncStatus == SyncStatus.SYNCED_LOCKED
    val ext = LocalKayuColors.current

    val initialDocCode = remember(existingNote) {
        existingNote?.kodeDokumen ?: "$defaultPrefix-${System.currentTimeMillis() % 100000}"
    }
    var kodeDokumen by remember(existingNote) { mutableStateOf(initialDocCode) }
    var tanggal by remember(existingNote) {
        mutableStateOf(existingNote?.tanggal ?: AppHelpers.todayIsoDate())
    }
    var pihak by remember(existingNote) {
        mutableStateOf(existingNote?.pihakTerkait.orEmpty())
    }
    var spek by remember(existingNote) {
        mutableStateOf(existingNote?.spesifikasi.orEmpty())
    }
    var qty by remember(existingNote) {
        mutableStateOf(existingNote?.jumlah?.let { if (it > 0.0) it.toString() else "1" } ?: "1")
    }
    var satuan by remember(existingNote) {
        mutableStateOf(existingNote?.satuan?.ifBlank { defaultUnit } ?: defaultUnit)
    }
    var nilai by remember(existingNote) {
        mutableStateOf(existingNote?.nilaiRp?.let { if (it > 0.0) it.toLong().toString() else "0" } ?: "0")
    }
    var catatan by remember(existingNote) {
        mutableStateOf(existingNote?.catatan.orEmpty())
    }
    var validationError by remember { mutableStateOf<String?>(null) }

    val partyLabel = when {
        moduleType.startsWith("PENJUALAN_") -> "Pembeli / Tujuan (*)"
        moduleType == "REBUSAN" -> "Departemen / Bagian (*)"
        else -> "Supplier (*)"
    }
    val specLabel = when (moduleType) {
        "PENJUALAN_KAYU" -> "Jenis Kayu / Grade"
        "REBUSAN" -> "Batch / Nomor Kamar Rebus"
        else -> "Spesifikasi / Ukuran"
    }

    fun buildPreparedNote(): ModuleNoteEntity {
        val parsedQty = qty.replace(",", ".").toDoubleOrNull() ?: 0.0
        val parsedNilai = nilai.replace(",", ".").toDoubleOrNull() ?: 0.0
        return ModuleNoteEntity(
            localId = existingNote?.localId ?: 0L,
            serverId = existingNote?.serverId,
            moduleType = moduleType,
            kodeDokumen = kodeDokumen.trim().ifBlank { initialDocCode },
            tanggal = tanggal.trim().ifBlank { AppHelpers.todayIsoDate() },
            pihakTerkait = pihak.trim(),
            spesifikasi = spek.trim().ifBlank { "-" },
            jumlah = parsedQty,
            satuan = satuan.trim().ifBlank { defaultUnit },
            nilaiRp = parsedNilai,
            catatan = catatan.trim(),
            operatorNama = existingNote?.operatorNama?.ifBlank { null }
                ?: session.nama.ifBlank { session.userName.ifBlank { "Petugas" } },
            syncStatus = existingNote?.syncStatus ?: SyncStatus.LOCAL_DRAFT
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
                        existingNote != null -> "Ubah $moduleTitle"
                        else -> "Catat $moduleTitle"
                    },
                    modifier = Modifier.weight(1f)
                )
                if (existingNote != null) {
                    NotaSyncBadge(status = existingNote.syncStatus)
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
                        text = "Dokumen ini sudah tersinkronisasi dengan server dan TERKUNCI PENUH.",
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
                    modifier = Modifier.fillMaxWidth().testTag("module_form_kode_input")
                )
                OutlinedTextField(
                    value = tanggal,
                    onValueChange = { if (!isLocked) tanggal = it },
                    readOnly = isLocked,
                    label = { Text("Tanggal (yyyy-MM-dd) (*)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("module_form_tanggal_input")
                )
                OutlinedTextField(
                    value = pihak,
                    onValueChange = { if (!isLocked) pihak = it },
                    readOnly = isLocked,
                    label = { Text(partyLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("module_form_pihak_input")
                )
                OutlinedTextField(
                    value = spek,
                    onValueChange = { if (!isLocked) spek = it },
                    readOnly = isLocked,
                    label = { Text(specLabel) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("module_form_spek_input")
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
                        modifier = Modifier.weight(1.2f).testTag("module_form_qty_input")
                    )
                    OutlinedTextField(
                        value = satuan,
                        onValueChange = { if (!isLocked) satuan = it },
                        readOnly = isLocked,
                        label = { Text("Satuan") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("module_form_satuan_input")
                    )
                }
                OutlinedTextField(
                    value = nilai,
                    onValueChange = { if (!isLocked) nilai = it },
                    readOnly = isLocked,
                    label = { Text("Nilai Total (Rp)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("module_form_nilai_input")
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { if (!isLocked) catatan = it },
                    readOnly = isLocked,
                    label = { Text("Catatan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("module_form_catatan_input")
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
                Button(onClick = onDismiss, modifier = Modifier.testTag("module_form_close_button")) {
                    Text("Tutup")
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            onSaveLocal(buildPreparedNote())
                        },
                        modifier = Modifier.testTag("module_form_save_button")
                    ) {
                        Text("Simpan")
                    }
                    Button(
                        onClick = {
                            val prepared = buildPreparedNote()
                            if (prepared.pihakTerkait.isBlank() || prepared.tanggal.isBlank() || prepared.jumlah <= 0.0) {
                                validationError = "Lengkapi Tanggal, Pihak Terkait (*), dan Jumlah (> 0) untuk kirim."
                            } else {
                                onSyncAndLock(prepared)
                            }
                        },
                        modifier = Modifier.testTag("module_form_sync_button")
                    ) {
                        Text("Kirim & Kunci")
                    }
                }
            }
        },
        dismissButton = {
            if (!isLocked) {
                Row {
                    if (existingNote != null && existingNote.localId > 0L) {
                        TextButton(
                            onClick = { onDelete(existingNote.localId) },
                            modifier = Modifier.testTag("module_form_delete_button")
                        ) {
                            Text("Hapus", color = ext.systemRed)
                        }
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("module_form_cancel_button")
                    ) {
                        Text("Batal")
                    }
                }
            }
        }
    )
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Operational Module Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun OperationalModuleScreenPreview() {
    val samplePeriod = SepekanPeriodEntity(
        wulan = "Desember 2026",
        tglAwal = "2026-12-01",
        tglAkhir = "2026-12-31",
        sortOrder = 0
    )
    val sampleNotes = listOf(
        ModuleNoteEntity(
            localId = 1L,
            serverId = 501L,
            moduleType = "PENJUALAN_KAYU",
            kodeDokumen = "JLK-1024",
            tanggal = "2026-12-02",
            pihakTerkait = "PT Mebel Nusantara",
            spesifikasi = "Bayur A5 Grade Export",
            jumlah = 12.5,
            satuan = "m³",
            nilaiRp = 28500000.0,
            catatan = "Muat armada 1",
            operatorNama = "Budi Penjualan",
            syncStatus = SyncStatus.SYNCED_LOCKED
        ),
        ModuleNoteEntity(
            localId = 2L,
            moduleType = "PENJUALAN_KAYU",
            kodeDokumen = "JLK-1025",
            tanggal = "2026-12-02",
            pihakTerkait = "CV Jati Mulya",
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
        OperationalModuleScreen(
            moduleType = "PENJUALAN_KAYU",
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
            notes = sampleNotes,
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onSyncAllReady = {},
            onSaveNote = {},
            onLockNote = {},
            onDeleteNote = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}
