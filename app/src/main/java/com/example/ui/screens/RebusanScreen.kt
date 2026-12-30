package com.example.ui.screens

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.SepekanPeriodEntity
import com.example.data.repository.ActiveUserSession
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.helpers.GoogleDriveUploadHelper
import com.example.ui.components.KayuTopBar
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.KayuKaranganyarTheme
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.HarianFormInput
import com.example.ui.viewmodel.PlanningChecklistTab
import com.example.ui.viewmodel.PlanningFormInput
import com.example.ui.viewmodel.REBUSAN_JENIS_PEKERJAAN_OPTIONS
import com.example.ui.viewmodel.RebusPlanningRow
import com.example.ui.viewmodel.RebusanHarianRow
import com.example.ui.viewmodel.RebusanTab
import com.example.ui.viewmodel.RebusanUiState
import com.example.ui.viewmodel.RebusanViewModel
import com.example.ui.viewmodel.currentTimeHhMmSs
import com.example.ui.viewmodel.extractTimePartPublic
import com.example.ui.viewmodel.formatDurationSeconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.Locale

/**
 * Layar Aktivitas Rebusan terhubung ke [RebusanViewModel] dengan 2 tab:
 * 1. Planning Sawmill (`SELECT a.* FROM produksi.rebus_planning a`)
 * 2. Input Harian Sawmill (`SELECT a.* FROM produksi.rebusan a`)
 */
@Composable
fun RebusanScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    initialPeriod: SepekanPeriodEntity? = null,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    vm: RebusanViewModel = viewModel()
) {
    val uiState by vm.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.initializeIfNeeded(initialPeriod)
    }

    RebusanContent(
        uiState = uiState,
        session = session,
        connectionState = connectionState,
        onSelectTab = vm::selectTab,
        onSelectPlanningTab = vm::selectPlanningTab,
        onSelectPeriod = vm::selectPeriod,
        onSearchQueryChange = vm::updateSearchQuery,
        onRefresh = vm::refreshAll,
        onSavePlanning = vm::savePlanning,
        onTogglePlanningStatus = vm::togglePlanningStatus,
        onDeletePlanning = vm::deletePlanning,
        onSaveHarian = vm::saveHarian,
        onDeleteHarian = vm::deleteHarian,
        onDismissMessage = vm::clearMessages,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick
    )
}

@Composable
fun RebusanContent(
    uiState: RebusanUiState,
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onSelectTab: (RebusanTab) -> Unit,
    onSelectPlanningTab: (PlanningChecklistTab) -> Unit = {},
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRefresh: () -> Unit,
    onSavePlanning: (PlanningFormInput) -> Unit,
    onTogglePlanningStatus: (RebusPlanningRow) -> Unit,
    onDeletePlanning: (RebusPlanningRow) -> Unit,
    onSaveHarian: (HarianFormInput) -> Unit,
    onDeleteHarian: (RebusanHarianRow) -> Unit,
    onDismissMessage: () -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    val ext = LocalKayuColors.current
    var periodMenuExpanded by remember { mutableStateOf(false) }
    var showPlanningForm by remember { mutableStateOf(false) }
    var editingPlanning by remember { mutableStateOf<RebusPlanningRow?>(null) }
    var detailPlanning by remember { mutableStateOf<RebusPlanningRow?>(null) }

    var showHarianForm by remember { mutableStateOf(false) }
    var editingHarian by remember { mutableStateOf<RebusanHarianRow?>(null) }
    var detailHarian by remember { mutableStateOf<RebusanHarianRow?>(null) }

    val monthLabel = uiState.selectedPeriod?.wulan ?: "Semua Periode"
    val planningList = uiState.filteredPlanningRows
    val harianList = uiState.filteredHarianRows

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Aktivitas Rebusan",
            subtitle = uiState.selectedTab.label,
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
            if (uiState.isLoading || uiState.isSaving) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

        val showBottomPlanningTabs = uiState.selectedTab == RebusanTab.PLANNING_SAWMILL
        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .then(if (showBottomPlanningTabs) Modifier else Modifier.navigationBarsPadding())
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            val isWide = maxWidth >= 680.dp

            Column(modifier = Modifier.fillMaxSize()) {
                // 2 Tab Utama dibagi sama rata kiri & kanan sesuai lebar layar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RebusanTab.entries.forEach { tab ->
                        val selected = uiState.selectedTab == tab
                        Surface(
                            color = if (selected) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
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
                                .clickable { onSelectTab(tab) }
                                .testTag(tab.testTag)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 8.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (tab == RebusanTab.PLANNING_SAWMILL) {
                                        Icons.Rounded.Checklist
                                    } else {
                                        Icons.Rounded.LocalFireDepartment
                                    },
                                    contentDescription = tab.label,
                                    tint = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        ext.textSecondary
                                    },
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Filter Bulan/Tahun + Cari + Refresh + Tambah
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SepekanPeriodComboBox(
                            selectedPeriod = uiState.selectedPeriod,
                            periods = uiState.periods,
                            expanded = periodMenuExpanded,
                            onExpandedChange = { periodMenuExpanded = it },
                            onSelectPeriod = onSelectPeriod,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Cari ${uiState.selectedTab.label}...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Cari") },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotBlank()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1.1f)
                                .testTag("rebusan_search_input")
                        )
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("rebusan_refresh_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data rebusan")
                        }
                        Button(
                            onClick = {
                                if (uiState.selectedTab == RebusanTab.PLANNING_SAWMILL) {
                                    editingPlanning = null
                                    showPlanningForm = true
                                } else {
                                    editingHarian = null
                                    showHarianForm = true
                                }
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("rebusan_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Data")
                            Spacer(Modifier.width(6.dp))
                            Text("Tambah", maxLines = 1)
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
                                selectedPeriod = uiState.selectedPeriod,
                                periods = uiState.periods,
                                expanded = periodMenuExpanded,
                                onExpandedChange = { periodMenuExpanded = it },
                                onSelectPeriod = onSelectPeriod,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onRefresh,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("rebusan_refresh_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang data rebusan")
                            }
                            Button(
                                onClick = {
                                    if (uiState.selectedTab == RebusanTab.PLANNING_SAWMILL) {
                                        editingPlanning = null
                                        showPlanningForm = true
                                    } else {
                                        editingHarian = null
                                        showHarianForm = true
                                    }
                                },
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("rebusan_add_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah Data")
                                Spacer(Modifier.width(4.dp))
                                Text("Tambah", maxLines = 1)
                            }
                        }
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = { Text("Cari ${uiState.selectedTab.label}...") },
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = "Cari") },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotBlank()) {
                                    IconButton(onClick = { onSearchQueryChange("") }) {
                                        Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("rebusan_search_input")
                        )
                    }
                }

                // Banner error / info jika ada
                val bannerText = uiState.errorMessage ?: uiState.statusMessage
                val isErrorBanner = uiState.errorMessage != null
                if (!bannerText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Surface(
                        color = if (isErrorBanner) ext.systemRed.copy(alpha = 0.14f) else ext.systemGreen.copy(alpha = 0.12f),
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(
                                1.dp,
                                (if (isErrorBanner) ext.systemRed else ext.systemGreen).copy(alpha = 0.45f),
                                MaterialTheme.shapes.small
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bannerText,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (isErrorBanner) ext.systemRed else MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = onDismissMessage) {
                                Icon(Icons.Rounded.Close, contentDescription = "Tutup pesan", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Summary banner seperti PenerimaanListScreen
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        Text(
                            text = "${uiState.selectedTab.label.uppercase()} BULAN ${monthLabel.uppercase()}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val summaryLine = if (uiState.selectedTab == RebusanTab.PLANNING_SAWMILL) {
                            val belumCount = uiState.belumChecklistCount
                            val doneCount = uiState.checklistCount
                            val totalDurasiText = formatDurationSeconds(uiState.totalPlanningDurasiDetik)
                            "${uiState.selectedPlanningTab.label}: ${planningList.size} Tugas • Belum $belumCount • Selesai $doneCount • Durasi $totalDurasiText"
                        } else {
                            val totalOrang = harianList.sumOf { it.orang.toIntOrNull() ?: 0 }
                            val totalCbmText = AppHelpers.formatDecimalId(uiState.totalHarianCbm, 2)
                            "${harianList.size} Aktivitas • $totalOrang Orang • Total CBM $totalCbmText"
                        }
                        Text(
                            text = summaryLine,
                            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Tabel Data Sesuai Tab Aktif
                if (uiState.selectedTab == RebusanTab.PLANNING_SAWMILL) {
                    RebusanPlanningGrid(
                        rows = planningList,
                        selectedPlanningTab = uiState.selectedPlanningTab,
                        onRowClick = { detailPlanning = it },
                        onToggleStatus = onTogglePlanningStatus,
                        modifier = Modifier.weight(1f)
                    )
                } else {
                    RebusanHarianGrid(
                        rows = harianList,
                        onRowClick = { detailHarian = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 2 Tab bawah khusus Planning Sawmill (Belum Checklist stt=0 | Checklist stt=1), dibagi dua sama rata
        if (showBottomPlanningTabs) {
            PlanningChecklistBottomBar(
                selectedTab = uiState.selectedPlanningTab,
                belumCount = uiState.belumChecklistCount,
                checklistCount = uiState.checklistCount,
                onSelectTab = onSelectPlanningTab
            )
        }
    }

    detailPlanning?.let { row ->
        PlanningDetailDialog(
            row = row,
            onToggleStatus = {
                detailPlanning = null
                onTogglePlanningStatus(row)
            },
            onEdit = {
                detailPlanning = null
                editingPlanning = row
                showPlanningForm = true
            },
            onDelete = {
                detailPlanning = null
                onDeletePlanning(row)
            },
            onDismiss = { detailPlanning = null }
        )
    }

    detailHarian?.let { row ->
        HarianDetailDialog(
            row = row,
            onEdit = {
                detailHarian = null
                editingHarian = row
                showHarianForm = true
            },
            onDelete = {
                detailHarian = null
                onDeleteHarian(row)
            },
            onDismiss = { detailHarian = null }
        )
    }

    if (showPlanningForm) {
        PlanningFormDialog(
            existing = editingPlanning,
            onSave = {
                onSavePlanning(it)
                showPlanningForm = false
                editingPlanning = null
            },
            onDismiss = {
                showPlanningForm = false
                editingPlanning = null
            }
        )
    }

    if (showHarianForm) {
        HarianFormDialog(
            existing = editingHarian,
            onSave = {
                onSaveHarian(it)
                showHarianForm = false
                editingHarian = null
            },
            onDismiss = {
                showHarianForm = false
                editingHarian = null
            }
        )
    }
}

@Composable
private fun PlanningChecklistBottomBar(
    selectedTab: PlanningChecklistTab,
    belumCount: Int,
    checklistCount: Int,
    onSelectTab: (PlanningChecklistTab) -> Unit
) {
    val ext = LocalKayuColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 4.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("rebusan_planning_bottom_tabs")
    ) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            HorizontalDivider(color = ext.hairlineDivider)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PlanningChecklistTab.entries.forEach { tab ->
                    val isSelected = selectedTab == tab
                    val count = if (tab == PlanningChecklistTab.BELUM_CHECKLIST) belumCount else checklistCount
                    val accentColor = if (tab == PlanningChecklistTab.CHECKLIST) {
                        ext.systemGreen
                    } else {
                        MaterialTheme.colorScheme.primary
                    }
                    Surface(
                        color = if (isSelected) {
                            accentColor.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp)
                            .border(
                                width = if (isSelected) 1.5.dp else 1.dp,
                                color = if (isSelected) accentColor else ext.hairlineDivider,
                                shape = MaterialTheme.shapes.small
                            )
                            .clip(MaterialTheme.shapes.small)
                            .clickable { onSelectTab(tab) }
                            .testTag(tab.testTag)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (tab == PlanningChecklistTab.CHECKLIST) {
                                        Icons.Rounded.CheckCircle
                                    } else {
                                        Icons.Rounded.RadioButtonUnchecked
                                    },
                                    contentDescription = tab.label,
                                    tint = if (isSelected) accentColor else ext.textSecondary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = tab.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSurface else ext.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "$count Tugas (stt=${tab.sttValue})",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = if (isSelected) accentColor else ext.textSecondary,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RebusanPlanningGrid(
    rows: List<RebusPlanningRow>,
    selectedPlanningTab: PlanningChecklistTab,
    onRowClick: (RebusPlanningRow) -> Unit,
    onToggleStatus: (RebusPlanningRow) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    if (rows.isEmpty()) {
        val statusLabel = selectedPlanningTab.label
        RebusanEmptyState(
            title = "Belum ada data $statusLabel pada periode ini",
            subtitle = "Tekan Muat Ulang untuk menyinkronkan dari server atau pilih tab status lainnya.",
            isPlanning = true,
            modifier = modifier
        )
        return
    }

    val grouped = remember(rows) {
        rows.groupBy { it.tanggalDisplay.ifBlank { "Tanpa Tanggal" } }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.medium)
            .testTag("rebusan_planning_grid")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header kolom ringkas pas di layar:
            // Cek | Tugas | Catatan | Durasi | Foto
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Cek",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.width(48.dp)
                )
                Text(
                    text = "Tugas",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1.3f)
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = "Catatan",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1.05f)
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = "Durasi",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier
                        .width(64.dp)
                        .padding(horizontal = 2.dp)
                )
                Text(
                    text = "Foto",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.width(40.dp)
                )
            }
            HorizontalDivider(color = ext.hairlineDivider)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                grouped.forEach { (dateLabel, groupRows) ->
                    item(key = "plan_date_$dateLabel") {
                        val groupDurasi = formatDurationSeconds(
                            groupRows.sumOf { (it.durasiDetik ?: 0L).coerceAtLeast(0L) }
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel,
                                style = TabularNumberStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${groupRows.size} Tugas • Durasi $groupDurasi",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = ext.textSecondary
                            )
                        }
                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.6f))
                    }
                    itemsIndexed(
                        items = groupRows,
                        key = { idx, item -> "plan_${item.id}_${item.namaTugas}_$idx" }
                    ) { idx, row ->
                        val bg = if (idx % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .background(bg)
                                .clickable { onRowClick(row) }
                                .padding(horizontal = 6.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(48.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                IconButton(onClick = { onToggleStatus(row) }) {
                                    if (selectedPlanningTab == PlanningChecklistTab.CHECKLIST && row.statusDone) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selesai",
                                            tint = ext.systemGreen,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "-",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.textSecondary,
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                }
                            }
                            Text(
                                text = row.namaTugas.ifBlank { "-" },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1.3f)
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = row.catatan.ifBlank { "-" },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (row.catatan.isBlank()) ext.textSecondary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1.05f)
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = row.durasiDisplay,
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = if (row.durasiDisplay == "-") ext.textSecondary else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier
                                    .width(64.dp)
                                    .padding(horizontal = 2.dp)
                            )
                            Box(
                                modifier = Modifier.width(40.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (row.hasFoto) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Ada foto",
                                        tint = ext.systemGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = "-",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RebusanHarianGrid(
    rows: List<RebusanHarianRow>,
    onRowClick: (RebusanHarianRow) -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    if (rows.isEmpty()) {
        RebusanEmptyState(
            title = "Belum ada Input Harian Sawmill pada periode ini",
            subtitle = "Tekan Muat Ulang untuk menyinkronkan dari server atau + Tambah untuk mencatat aktivitas baru.",
            isPlanning = false,
            modifier = modifier
        )
        return
    }

    val grouped = remember(rows) {
        rows.groupBy { it.tanggalDisplay.ifBlank { "Tanpa Tanggal" } }
    }

    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.medium)
            .testTag("rebusan_harian_grid")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header kolom ringkas pas di layar:
            // Foto | Tugas | Keterangan | CBM | Orang | Durasi
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f))
                    .padding(horizontal = 6.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Foto",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.width(36.dp)
                )
                Text(
                    text = "Tugas",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1.25f)
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = "Keterangan",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1.1f)
                        .padding(horizontal = 4.dp)
                )
                Text(
                    text = "CBM",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier
                        .width(48.dp)
                        .padding(horizontal = 2.dp)
                )
                Text(
                    text = "Orang",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier
                        .width(42.dp)
                        .padding(horizontal = 2.dp)
                )
                Text(
                    text = "Durasi",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    modifier = Modifier
                        .width(62.dp)
                        .padding(horizontal = 2.dp)
                )
            }
            HorizontalDivider(color = ext.hairlineDivider)

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                grouped.forEach { (dateLabel, groupRows) ->
                    item(key = "harian_date_$dateLabel") {
                        val groupCbm = AppHelpers.formatDecimalId(groupRows.sumOf { it.cbm }, 2)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f))
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel,
                                style = TabularNumberStyle.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontSize = MaterialTheme.typography.labelMedium.fontSize
                                ),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "${groupRows.size} Aktivitas • CBM $groupCbm",
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = ext.textSecondary
                            )
                        }
                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.6f))
                    }
                    itemsIndexed(
                        items = groupRows,
                        key = { idx, item -> "harian_${item.id}_${item.jenisPekerjaan}_$idx" }
                    ) { idx, row ->
                        val bg = if (idx % 2 == 1) {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .background(bg)
                                .clickable { onRowClick(row) }
                                .padding(horizontal = 6.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier.width(36.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (row.hasFoto) {
                                    Icon(
                                        imageVector = Icons.Rounded.Check,
                                        contentDescription = "Ada foto",
                                        tint = ext.systemGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                } else {
                                    Text(
                                        text = "-",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = ext.textSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                            Text(
                                text = row.jenisPekerjaan.ifBlank { "-" },
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1.25f)
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = row.keterangan.ifBlank { "-" },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (row.keterangan.isBlank()) ext.textSecondary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .weight(1.1f)
                                    .padding(horizontal = 4.dp)
                            )
                            Text(
                                text = row.cbmDisplay,
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier
                                    .width(48.dp)
                                    .padding(horizontal = 2.dp)
                            )
                            Text(
                                text = row.orang.ifBlank { "-" },
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.bodySmall.fontSize
                                ),
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                modifier = Modifier
                                    .width(42.dp)
                                    .padding(horizontal = 2.dp)
                            )
                            Text(
                                text = row.durasiDisplay,
                                style = TabularNumberStyle.copy(
                                    fontSize = MaterialTheme.typography.labelSmall.fontSize
                                ),
                                color = if (row.durasiDisplay == "-") ext.textSecondary else MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.End,
                                maxLines = 1,
                                modifier = Modifier
                                    .width(62.dp)
                                    .padding(horizontal = 2.dp)
                            )
                        }
                        HorizontalDivider(color = ext.hairlineDivider.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }
}

@Composable
private fun GridHeaderCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Start
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun GridTextCell(
    text: String,
    width: Dp,
    align: TextAlign = TextAlign.Start,
    bold: Boolean = false,
    secondary: Boolean = false,
    tabular: Boolean = false
) {
    val ext = LocalKayuColors.current
    Text(
        text = text,
        style = if (tabular) {
            TabularNumberStyle.copy(
                fontSize = MaterialTheme.typography.bodySmall.fontSize,
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
            )
        } else {
            MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
            )
        },
        color = if (secondary) ext.textSecondary else MaterialTheme.colorScheme.onSurface,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    )
}

@Composable
private fun RebusanPhotoThumb(
    source: String,
    size: Dp
) {
    val ext = LocalKayuColors.current
    val context = LocalContext.current
    val clean = source.trim()
    if (clean.isBlank()) return

    val bitmap by produceState<ImageBitmap?>(initialValue = null, clean) {
        value = withContext(Dispatchers.IO) {
            decodeRebusanImage(context, clean)
        }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, ext.hairlineDivider, RoundedCornerShape(6.dp)),
        contentAlignment = Alignment.Center
    ) {
        val loaded = bitmap
        if (loaded != null) {
            Image(
                bitmap = loaded,
                contentDescription = "Foto aktivitas",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = if (clean.startsWith("http", ignoreCase = true)) {
                    Icons.Rounded.Image
                } else {
                    Icons.Rounded.Photo
                },
                contentDescription = "Lampiran foto",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size((size.value * 0.55f).dp)
            )
        }
    }
}

private fun decodeRebusanImage(context: Context, source: String): ImageBitmap? {
    return runCatching {
        when {
            source.startsWith("content://", ignoreCase = true) || source.startsWith("file://", ignoreCase = true) -> {
                val uri = Uri.parse(source)
                val opts = BitmapFactory.Options().apply { inSampleSize = 4 }
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                }
            }
            source.startsWith("data:image", ignoreCase = true) && source.contains(",") -> {
                val b64 = source.substringAfter(",")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
            source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true) -> {
                val bytes = GoogleDriveUploadHelper.downloadImageBytes(source) ?: return@runCatching null
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 800) {
                    sample *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
            }
            else -> null
        }
    }.getOrNull()
}

@Composable
private fun RebusanEmptyState(
    title: String,
    subtitle: String,
    isPlanning: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier
            .fillMaxWidth()
            .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.medium)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = if (isPlanning) Icons.Rounded.Checklist else Icons.Rounded.LocalFireDepartment,
                contentDescription = title,
                tint = ext.textSecondary,
                modifier = Modifier.size(44.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = ext.textSecondary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PlanningDetailDialog(
    row: RebusPlanningRow,
    onToggleStatus: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .testTag("rebusan_planning_detail_dialog"),
        title = { Text("Detail Planning Sawmill", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailField("Status", if (row.statusDone) "Selesai" else "Belum Selesai")
                DetailField("Tanggal", row.tanggalDisplay.ifBlank { "-" })
                DetailField("Tugas", row.namaTugas.ifBlank { "-" })
                DetailField("Catatan", row.catatan.ifBlank { "-" })
                DetailField("Durasi", row.durasiDisplay)
                DetailField("Waktu Mulai", row.waktuMulai.ifBlank { "-" })
                DetailField("Waktu Selesai", row.waktuSelesai.ifBlank { "-" })
                DetailField("Foto", if (row.hasFoto) "Ada Foto" else "Tidak Ada Foto")
                if (row.hasFoto) {
                    DetailField("Status Upload Drive", if (row.isUploaded) "Sudah Upload (1)" else "Belum Upload (0)")
                }
                if (row.hasFoto) {
                    val context = LocalContext.current
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (row.foto1.isNotBlank() || row.gbr1.isNotBlank()) {
                            val isLink = row.foto1.startsWith("http", ignoreCase = true)
                            val thumbSource1 = if (row.gbr1.startsWith("data:image", ignoreCase = true)) {
                                row.gbr1
                            } else {
                                row.foto1.ifBlank { row.gbr1 }
                            }
                            val label1 = when {
                                row.gbr1.startsWith("data:image", ignoreCase = true) -> "Foto 1 (DB)"
                                row.gbr1.isNotBlank() -> row.gbr1
                                else -> "Foto 1"
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = isLink) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.foto1)))
                                        }
                                    }
                            ) {
                                RebusanPhotoThumb(thumbSource1, size = 96.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    label1,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLink) {
                                    Text(
                                        "Buka Drive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        if (row.foto2.isNotBlank() || row.gbr2.isNotBlank()) {
                            val isLink = row.foto2.startsWith("http", ignoreCase = true)
                            val thumbSource2 = if (row.gbr2.startsWith("data:image", ignoreCase = true)) {
                                row.gbr2
                            } else {
                                row.foto2.ifBlank { row.gbr2 }
                            }
                            val label2 = when {
                                row.gbr2.startsWith("data:image", ignoreCase = true) -> "Foto 2 (DB)"
                                row.gbr2.isNotBlank() -> row.gbr2
                                else -> "Foto 2"
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = isLink) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.foto2)))
                                        }
                                    }
                            ) {
                                RebusanPhotoThumb(thumbSource2, size = 96.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    label2,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLink) {
                                    Text(
                                        "Buka Drive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onToggleStatus) {
                    Text(if (row.statusDone) "Batal Selesai" else "Tandai Selesai")
                }
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.testTag("rebusan_detail_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = ext.systemRed, modifier = Modifier.size(16.dp))
                }
                Button(
                    onClick = onEdit,
                    modifier = Modifier.testTag("rebusan_detail_edit_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus Planning?") },
            text = { Text("Hapus tugas \"${row.namaTugas}\" dari Planning Sawmill?") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun HarianDetailDialog(
    row: RebusanHarianRow,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.92f)
            .testTag("rebusan_harian_detail_dialog"),
        title = { Text("Detail Input Harian Sawmill", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                DetailField("Foto", if (row.hasFoto) "Ada Foto" else "Tidak Ada Foto")
                if (row.hasFoto) {
                    DetailField("Status Upload Drive", if (row.isUploaded) "Sudah Upload (1)" else "Belum Upload (0)")
                }
                DetailField("Tugas", row.jenisPekerjaan.ifBlank { "-" })
                DetailField("Keterangan", row.keterangan.ifBlank { "-" })
                DetailField("CBM", row.cbmDisplay)
                DetailField("Orang", row.orang.ifBlank { "-" })
                DetailField("Durasi", row.durasiDisplay)
                DetailField("Waktu Mulai", row.waktuMulai.ifBlank { "-" })
                DetailField("Waktu Selesai", row.waktuSelesai.ifBlank { "-" })
                if (row.hasFoto) {
                    val context = LocalContext.current
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (row.foto1.isNotBlank() || row.gbr1.isNotBlank()) {
                            val isLink = row.foto1.startsWith("http", ignoreCase = true)
                            val thumbSource1 = if (row.gbr1.startsWith("data:image", ignoreCase = true)) {
                                row.gbr1
                            } else {
                                row.foto1.ifBlank { row.gbr1 }
                            }
                            val label1 = when {
                                row.gbr1.startsWith("data:image", ignoreCase = true) -> "Foto 1 (DB)"
                                row.gbr1.isNotBlank() -> row.gbr1
                                else -> "Foto 1"
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = isLink) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.foto1)))
                                        }
                                    }
                            ) {
                                RebusanPhotoThumb(thumbSource1, size = 96.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    label1,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLink) {
                                    Text(
                                        "Buka Drive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        if (row.foto2.isNotBlank() || row.gbr2.isNotBlank()) {
                            val isLink = row.foto2.startsWith("http", ignoreCase = true)
                            val thumbSource2 = if (row.gbr2.startsWith("data:image", ignoreCase = true)) {
                                row.gbr2
                            } else {
                                row.foto2.ifBlank { row.gbr2 }
                            }
                            val label2 = when {
                                row.gbr2.startsWith("data:image", ignoreCase = true) -> "Foto 2 (DB)"
                                row.gbr2.isNotBlank() -> row.gbr2
                                else -> "Foto 2"
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable(enabled = isLink) {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(row.foto2)))
                                        }
                                    }
                            ) {
                                RebusanPhotoThumb(thumbSource2, size = 96.dp)
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    label2,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (isLink) {
                                    Text(
                                        "Buka Drive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    }
                    if (row.foto1.isNotBlank()) {
                        DetailField("Link Foto 1 (photo1)", row.foto1)
                    }
                    if (row.foto2.isNotBlank()) {
                        DetailField("Link Foto 2 (photo2)", row.foto2)
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(
                    onClick = { confirmDelete = true },
                    modifier = Modifier.testTag("rebusan_harian_delete_button")
                ) {
                    Icon(Icons.Rounded.Delete, contentDescription = "Hapus", tint = ext.systemRed, modifier = Modifier.size(16.dp))
                }
                Button(
                    onClick = onEdit,
                    modifier = Modifier.testTag("rebusan_harian_edit_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = "Edit", modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Edit")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Hapus Aktivitas?") },
            text = { Text("Hapus aktivitas \"${row.jenisPekerjaan}\" dari Input Harian Sawmill?") },
            confirmButton = {
                Button(onClick = {
                    confirmDelete = false
                    onDelete()
                }) { Text("Hapus") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = false }) { Text("Batal") }
            }
        )
    }
}

@Composable
private fun DetailField(label: String, value: String) {
    val ext = LocalKayuColors.current
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun PlanningFormDialog(
    existing: RebusPlanningRow?,
    onSave: (PlanningFormInput) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current

    var tanggal by remember(existing) {
        mutableStateOf(existing?.tanggal?.ifBlank { AppHelpers.todayIsoDate() } ?: AppHelpers.todayIsoDate())
    }
    var namaTugas by remember(existing) { mutableStateOf(existing?.namaTugas.orEmpty()) }
    var catatan by remember(existing) { mutableStateOf(existing?.catatan.orEmpty()) }
    var waktuMulai by remember(existing) {
        mutableStateOf(
            if (existing != null) {
                extractTimePartPublic(existing.waktuMulai).orEmpty()
            } else {
                currentTimeHhMmSs()
            }
        )
    }
    var waktuSelesai by remember(existing) {
        mutableStateOf(
            if (existing != null) {
                extractTimePartPublic(existing.waktuSelesai).orEmpty()
            } else {
                ""
            }
        )
    }
    var foto1Url by remember(existing) { mutableStateOf(existing?.foto1.orEmpty()) }
    var foto2Url by remember(existing) { mutableStateOf(existing?.foto2.orEmpty()) }
    var gbr1Name by remember(existing) { mutableStateOf(existing?.gbr1.orEmpty()) }
    var gbr2Name by remember(existing) { mutableStateOf(existing?.gbr2.orEmpty()) }
    var foto1Uri by remember(existing) { mutableStateOf("") }
    var foto2Uri by remember(existing) { mutableStateOf("") }
    var statusDone by remember(existing) { mutableStateOf(existing?.statusDone ?: false) }

    var pendingPhotoSlot by remember { mutableStateOf<Int?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var photoNotice by remember { mutableStateOf<String?>(null) }

    val isPreview = LocalInspectionMode.current

    val takePictureLauncher = if (!isPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicture()
        ) { success ->
            val slot = pendingPhotoSlot
            val uri = pendingCameraUri
            if (success && uri != null && slot != null) {
                photoNotice = null
                if (slot == 1) {
                    foto1Uri = uri.toString()
                } else {
                    foto2Uri = uri.toString()
                }
            }
            pendingPhotoSlot = null
            pendingCameraUri = null
        }
    } else {
        null
    }

    fun startCameraForSlot(slot: Int) {
        if (isPreview || takePictureLauncher == null) return
        runCatching {
            val prefix = if (slot == 1) "planning_foto1" else "planning_foto2"
            val uri = GoogleDriveUploadHelper.createCameraPhotoUri(context, prefix)
            pendingPhotoSlot = slot
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            pendingPhotoSlot = null
            pendingCameraUri = null
            photoNotice = "Gagal membuka kamera: ${err.message ?: "tidak tersedia"}"
        }
    }

    val cameraPermissionLauncher = if (!isPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            val slot = pendingPhotoSlot
            if (granted && slot != null) {
                startCameraForSlot(slot)
            } else {
                pendingPhotoSlot = null
                photoNotice = "Izin kamera ditolak. Gunakan Galeri untuk memilih foto."
            }
        }
    } else {
        null
    }

    val pickMediaLauncher = if (!isPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            val slot = pendingPhotoSlot
            if (uri != null && slot != null) {
                photoNotice = null
                if (slot == 1) {
                    foto1Uri = uri.toString()
                } else {
                    foto2Uri = uri.toString()
                }
            }
            pendingPhotoSlot = null
        }
    } else {
        null
    }

    fun requestCameraForSlot(slot: Int) {
        if (isPreview || cameraPermissionLauncher == null) return
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            startCameraForSlot(slot)
        } else {
            pendingPhotoSlot = slot
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestGalleryForSlot(slot: Int) {
        if (isPreview || pickMediaLauncher == null) return
        pendingPhotoSlot = slot
        pickMediaLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun openTimePicker(currentValue: String, defaultSeconds: String, onPicked: (String) -> Unit) {
        val now = Calendar.getInstance()
        val parsed = extractTimePartPublic(currentValue)
        val parts = parsed?.split(":") ?: emptyList()
        val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: now.get(Calendar.HOUR_OF_DAY)
        val initMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: now.get(Calendar.MINUTE)
        val keepSeconds = parts.getOrNull(2)?.filter { it.isDigit() }?.padStart(2, '0')?.take(2)
            ?: defaultSeconds
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                onPicked(String.format(Locale.ROOT, "%02d:%02d:%s", hourOfDay, minute, keepSeconds))
            },
            initHour,
            initMinute,
            true
        ).show()
    }

    val isDriveConfigured = remember {
        !isPreview && GoogleDriveUploadHelper.isPlanningWebhookConfigured()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .testTag("rebusan_planning_form_dialog"),
        title = {
            Text(
                if (existing != null) "Edit Planning Sawmill" else "Tambah Planning Sawmill",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = tanggal,
                    onValueChange = { tanggal = it },
                    label = { Text("Tanggal (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = namaTugas,
                    onValueChange = { namaTugas = it },
                    label = { Text("Nama Tugas *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rebusan_planning_tugas_input")
                )
                OutlinedTextField(
                    value = catatan,
                    onValueChange = { catatan = it },
                    label = { Text("Catatan") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waktuMulai,
                        onValueChange = { waktuMulai = it },
                        label = { Text("Waktu Mulai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val sec = String.format(
                                        Locale.ROOT,
                                        "%02d",
                                        Calendar.getInstance().get(Calendar.SECOND)
                                    )
                                    openTimePicker(waktuMulai, sec) { waktuMulai = it }
                                },
                                modifier = Modifier.testTag("rebusan_planning_mulai_picker")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = "Pilih waktu mulai",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rebusan_planning_mulai_input")
                    )
                    OutlinedTextField(
                        value = waktuSelesai,
                        onValueChange = { waktuSelesai = it },
                        label = { Text("Waktu Selesai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    openTimePicker(waktuSelesai, "00") { waktuSelesai = it }
                                },
                                modifier = Modifier.testTag("rebusan_planning_selesai_picker")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = "Pilih waktu selesai",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rebusan_planning_selesai_input")
                    )
                }

                // Foto 1 & Foto 2 pickers (Kamera / Galeri -> Google Drive GDRIVE_PLANNING_WEBHOOK_URL + gbr1/gbr2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RebusanPhotoPickerCard(
                        label = "Foto 1",
                        previewSource = foto1Uri.ifBlank {
                            if (gbr1Name.startsWith("data:image", ignoreCase = true)) gbr1Name else foto1Url
                        },
                        fileNameHint = when {
                            foto1Uri.isNotBlank() -> {
                                val idHint = existing?.id?.takeIf { it > 0L }?.toString() ?: "ID"
                                "$idHint.FOTO 1.HHMMSS.jpg"
                            }
                            gbr1Name.startsWith("data:image", ignoreCase = true) -> "Tersimpan di DB"
                            gbr1Name.isNotBlank() -> gbr1Name
                            foto1Url.isNotBlank() -> "Foto tersimpan"
                            else -> "ID.FOTO 1.HHMMSS.jpg"
                        },
                        cardTestTag = "rebusan_planning_foto1_card",
                        cameraTestTag = "rebusan_planning_foto1_camera",
                        galleryTestTag = "rebusan_planning_foto1_gallery",
                        onCameraClick = { requestCameraForSlot(1) },
                        onGalleryClick = { requestGalleryForSlot(1) },
                        onClearClick = if (foto1Uri.isNotBlank() || foto1Url.isNotBlank() || gbr1Name.isNotBlank()) {
                            {
                                foto1Uri = ""
                                foto1Url = ""
                                gbr1Name = ""
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RebusanPhotoPickerCard(
                        label = "Foto 2",
                        previewSource = foto2Uri.ifBlank {
                            if (gbr2Name.startsWith("data:image", ignoreCase = true)) gbr2Name else foto2Url
                        },
                        fileNameHint = when {
                            foto2Uri.isNotBlank() -> {
                                val idHint = existing?.id?.takeIf { it > 0L }?.toString() ?: "ID"
                                "$idHint.FOTO 2.HHMMSS.jpg"
                            }
                            gbr2Name.startsWith("data:image", ignoreCase = true) -> "Tersimpan di DB"
                            gbr2Name.isNotBlank() -> gbr2Name
                            foto2Url.isNotBlank() -> "Foto tersimpan"
                            else -> "ID.FOTO 2.HHMMSS.jpg"
                        },
                        cardTestTag = "rebusan_planning_foto2_card",
                        cameraTestTag = "rebusan_planning_foto2_camera",
                        galleryTestTag = "rebusan_planning_foto2_gallery",
                        onCameraClick = { requestCameraForSlot(2) },
                        onGalleryClick = { requestGalleryForSlot(2) },
                        onClearClick = if (foto2Uri.isNotBlank() || foto2Url.isNotBlank() || gbr2Name.isNotBlank()) {
                            {
                                foto2Uri = ""
                                foto2Url = ""
                                gbr2Name = ""
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                val hasNewLocalPhoto = foto1Uri.isNotBlank() || foto2Uri.isNotBlank()
                val hasSavedDbPhoto = gbr1Name.startsWith("data:image", ignoreCase = true) ||
                    gbr2Name.startsWith("data:image", ignoreCase = true)
                if (photoNotice != null) {
                    Text(
                        text = photoNotice.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemRed
                    )
                } else if (!isDriveConfigured) {
                    Text(
                        text = "Upload Google Drive Planning belum aktif (GDRIVE_PLANNING_WEBHOOK_URL belum diset). Tombol Simpan tetap menyimpan foto ke database.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemRed
                    )
                } else if (existing != null && existing.isUploaded && !hasNewLocalPhoto) {
                    Text(
                        text = "Foto sudah diupload ke Google Drive (upload = 1).",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemGreen
                    )
                } else if (existing != null && !existing.isUploaded && hasSavedDbPhoto && !hasNewLocalPhoto) {
                    Text(
                        text = "Foto tersimpan di database (upload = 0). Tekan Upload untuk mengirim ke Google Drive.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Simpan: ke database dulu (upload = 0). Simpan + Upload: ke database & Google Drive (upload = 1).",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemGreen
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { statusDone = !statusDone }
                ) {
                    Checkbox(checked = statusDone, onCheckedChange = { statusDone = it })
                    Text("Tandai sudah selesai (ST)")
                }
            }
        },
        confirmButton = {
            val hasNewLocalPhoto = foto1Uri.isNotBlank() || foto2Uri.isNotBlank()
            val hasSavedDbPhoto = gbr1Name.startsWith("data:image", ignoreCase = true) ||
                gbr2Name.startsWith("data:image", ignoreCase = true)
            val isSavedNotUploaded = existing != null && !existing.isUploaded && (hasSavedDbPhoto || hasNewLocalPhoto)
            val showSecondButton = existing == null || isSavedNotUploaded || hasNewLocalPhoto
            val secondButtonLabel = if (isSavedNotUploaded) "Upload" else "Simpan + Upload"
            val isFormValid = namaTugas.isNotBlank()
            val canUpload = isFormValid && (hasNewLocalPhoto || hasSavedDbPhoto)

            fun emitSave(uploadToDrive: Boolean) {
                onSave(
                    PlanningFormInput(
                        existing = existing,
                        tanggal = tanggal,
                        statusDone = statusDone,
                        namaTugas = namaTugas,
                        catatan = catatan,
                        waktuMulai = waktuMulai,
                        waktuSelesai = waktuSelesai,
                        foto1 = foto1Url,
                        foto2 = foto2Url,
                        gbr1 = gbr1Name,
                        gbr2 = gbr2Name,
                        foto1Uri = foto1Uri,
                        foto2Uri = foto2Uri,
                        uploadToDrive = uploadToDrive
                    )
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { emitSave(uploadToDrive = false) },
                    enabled = isFormValid,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("rebusan_planning_save_button")
                ) { Text("Simpan", maxLines = 1) }

                if (showSecondButton) {
                    Button(
                        onClick = { emitSave(uploadToDrive = true) },
                        enabled = canUpload,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rebusan_planning_save_upload_button")
                    ) { Text(secondButtonLabel, maxLines = 1) }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Composable
private fun HarianFormDialog(
    existing: RebusanHarianRow?,
    onSave: (HarianFormInput) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current

    var tanggal by remember(existing) {
        mutableStateOf(existing?.tanggal?.ifBlank { AppHelpers.todayIsoDate() } ?: AppHelpers.todayIsoDate())
    }
    var jenisPekerjaan by remember(existing) { mutableStateOf(existing?.jenisPekerjaan.orEmpty()) }
    var showJenisPicker by remember { mutableStateOf(false) }

    var waktuMulai by remember(existing) {
        mutableStateOf(
            if (existing != null) {
                extractTimePartPublic(existing.waktuMulai).orEmpty()
            } else {
                currentTimeHhMmSs()
            }
        )
    }
    var waktuSelesai by remember(existing) {
        mutableStateOf(
            if (existing != null) {
                extractTimePartPublic(existing.waktuSelesai).orEmpty()
            } else {
                ""
            }
        )
    }
    var cbm by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.cbm > 0.0) existing.cbmDisplay else ""
        )
    }
    var orang by remember(existing) { mutableStateOf(existing?.orang?.ifBlank { "1" } ?: "1") }
    var keterangan by remember(existing) { mutableStateOf(existing?.keterangan.orEmpty()) }

    var foto1Url by remember(existing) { mutableStateOf(existing?.foto1.orEmpty()) }
    var foto2Url by remember(existing) { mutableStateOf(existing?.foto2.orEmpty()) }
    var gbr1Name by remember(existing) { mutableStateOf(existing?.gbr1.orEmpty()) }
    var gbr2Name by remember(existing) { mutableStateOf(existing?.gbr2.orEmpty()) }
    var foto1Uri by remember(existing) { mutableStateOf("") }
    var foto2Uri by remember(existing) { mutableStateOf("") }

    var pendingPhotoSlot by remember { mutableStateOf<Int?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var photoNotice by remember { mutableStateOf<String?>(null) }

    val isPreview = LocalInspectionMode.current

    val takePictureLauncher = if (!isPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.TakePicture()
        ) { success ->
            val slot = pendingPhotoSlot
            val uri = pendingCameraUri
            if (success && uri != null && slot != null) {
                photoNotice = null
                if (slot == 1) {
                    foto1Uri = uri.toString()
                } else {
                    foto2Uri = uri.toString()
                }
            }
            pendingPhotoSlot = null
            pendingCameraUri = null
        }
    } else {
        null
    }

    fun startCameraForSlot(slot: Int) {
        if (isPreview || takePictureLauncher == null) return
        runCatching {
            val prefix = if (slot == 1) "foto1" else "foto2"
            val uri = GoogleDriveUploadHelper.createCameraPhotoUri(context, prefix)
            pendingPhotoSlot = slot
            pendingCameraUri = uri
            takePictureLauncher.launch(uri)
        }.onFailure { err ->
            pendingPhotoSlot = null
            pendingCameraUri = null
            photoNotice = "Gagal membuka kamera: ${err.message ?: "tidak tersedia"}"
        }
    }

    val cameraPermissionLauncher = if (!isPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.RequestPermission()
        ) { granted ->
            val slot = pendingPhotoSlot
            if (granted && slot != null) {
                startCameraForSlot(slot)
            } else {
                pendingPhotoSlot = null
                photoNotice = "Izin kamera ditolak. Gunakan Galeri untuk memilih foto."
            }
        }
    } else {
        null
    }

    val pickMediaLauncher = if (!isPreview) {
        rememberLauncherForActivityResult(
            contract = ActivityResultContracts.PickVisualMedia()
        ) { uri ->
            val slot = pendingPhotoSlot
            if (uri != null && slot != null) {
                photoNotice = null
                if (slot == 1) {
                    foto1Uri = uri.toString()
                } else {
                    foto2Uri = uri.toString()
                }
            }
            pendingPhotoSlot = null
        }
    } else {
        null
    }

    fun requestCameraForSlot(slot: Int) {
        if (isPreview || cameraPermissionLauncher == null) return
        val hasPerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (hasPerm) {
            startCameraForSlot(slot)
        } else {
            pendingPhotoSlot = slot
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun requestGalleryForSlot(slot: Int) {
        if (isPreview || pickMediaLauncher == null) return
        pendingPhotoSlot = slot
        pickMediaLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    fun openTimePicker(currentValue: String, defaultSeconds: String, onPicked: (String) -> Unit) {
        val now = Calendar.getInstance()
        val parsed = extractTimePartPublic(currentValue)
        val parts = parsed?.split(":") ?: emptyList()
        val initHour = parts.getOrNull(0)?.toIntOrNull()?.coerceIn(0, 23) ?: now.get(Calendar.HOUR_OF_DAY)
        val initMinute = parts.getOrNull(1)?.toIntOrNull()?.coerceIn(0, 59) ?: now.get(Calendar.MINUTE)
        val keepSeconds = parts.getOrNull(2)?.filter { it.isDigit() }?.padStart(2, '0')?.take(2)
            ?: defaultSeconds
        TimePickerDialog(
            context,
            { _, hourOfDay, minute ->
                onPicked(String.format(Locale.ROOT, "%02d:%02d:%s", hourOfDay, minute, keepSeconds))
            },
            initHour,
            initMinute,
            true
        ).show()
    }

    val isDriveConfigured = remember { GoogleDriveUploadHelper.isConfigured() }

    AlertDialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .testTag("rebusan_harian_form_dialog"),
        title = {
            Text(
                if (existing != null) "Edit Input Harian Sawmill" else "Tambah Input Harian Sawmill",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = tanggal,
                    onValueChange = { tanggal = it },
                    label = { Text("Tanggal (YYYY-MM-DD)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Jenis Pekerjaan multi-select checkbox picker
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Jenis Pekerjaan *",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (jenisPekerjaan.isNotBlank()) MaterialTheme.colorScheme.primary else ext.textSecondary,
                        modifier = Modifier.padding(start = 4.dp)
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(
                            width = 1.dp,
                            color = if (jenisPekerjaan.isNotBlank()) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("rebusan_harian_jenis_input")
                            .clickable { showJenisPicker = true }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = jenisPekerjaan.ifBlank { "Pilih Jenis Pekerjaan" },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (jenisPekerjaan.isNotBlank()) {
                                    MaterialTheme.colorScheme.onSurface
                                } else {
                                    ext.textSecondary
                                },
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(
                                imageVector = Icons.Rounded.ArrowDropDown,
                                contentDescription = "Pilih Jenis Pekerjaan",
                                tint = ext.textSecondary,
                                modifier = Modifier.size(24.dp)
                            )
                        }
                    }
                }

                // Waktu Mulai & Waktu Selesai (time-only input, saved as datetime & time)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waktuMulai,
                        onValueChange = { waktuMulai = it },
                        label = { Text("Waktu Mulai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    val sec = String.format(
                                        Locale.ROOT,
                                        "%02d",
                                        Calendar.getInstance().get(Calendar.SECOND)
                                    )
                                    openTimePicker(waktuMulai, sec) { waktuMulai = it }
                                },
                                modifier = Modifier.testTag("rebusan_harian_mulai_picker")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = "Pilih waktu mulai",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rebusan_harian_mulai_input")
                    )
                    OutlinedTextField(
                        value = waktuSelesai,
                        onValueChange = { waktuSelesai = it },
                        label = { Text("Waktu Selesai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        trailingIcon = {
                            IconButton(
                                onClick = {
                                    openTimePicker(waktuSelesai, "00") { waktuSelesai = it }
                                },
                                modifier = Modifier.testTag("rebusan_harian_selesai_picker")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.AccessTime,
                                    contentDescription = "Pilih waktu selesai",
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("rebusan_harian_selesai_input")
                    )
                }
                Text(
                    text = "Disimpan otomatis ke jam_mulai/jam_selesai (datetime) & mulai/selesai (time).",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cbm,
                        onValueChange = { cbm = it },
                        label = { Text("CBM") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = orang,
                        onValueChange = { orang = it },
                        label = { Text("Orang") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = keterangan,
                    onValueChange = { keterangan = it },
                    label = { Text("Keterangan") },
                    modifier = Modifier.fillMaxWidth()
                )

                // Foto 1 & Foto 2 pickers (Kamera / Galeri -> Google Drive + gbr1/gbr2)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    RebusanPhotoPickerCard(
                        label = "Foto 1",
                        previewSource = foto1Uri.ifBlank {
                            if (gbr1Name.startsWith("data:image", ignoreCase = true)) gbr1Name else foto1Url
                        },
                        fileNameHint = when {
                            foto1Uri.isNotBlank() -> {
                                val idHint = existing?.id?.takeIf { it > 0L }?.toString() ?: "ID"
                                "$idHint.FOTO 1.HHMMSS.jpg"
                            }
                            gbr1Name.startsWith("data:image", ignoreCase = true) -> "Tersimpan di DB"
                            gbr1Name.isNotBlank() -> gbr1Name
                            foto1Url.isNotBlank() -> "Foto tersimpan"
                            else -> "ID.FOTO 1.HHMMSS.jpg"
                        },
                        cardTestTag = "rebusan_harian_foto1_card",
                        cameraTestTag = "rebusan_harian_foto1_camera",
                        galleryTestTag = "rebusan_harian_foto1_gallery",
                        onCameraClick = { requestCameraForSlot(1) },
                        onGalleryClick = { requestGalleryForSlot(1) },
                        onClearClick = if (foto1Uri.isNotBlank() || foto1Url.isNotBlank() || gbr1Name.isNotBlank()) {
                            {
                                foto1Uri = ""
                                foto1Url = ""
                                gbr1Name = ""
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f)
                    )
                    RebusanPhotoPickerCard(
                        label = "Foto 2",
                        previewSource = foto2Uri.ifBlank {
                            if (gbr2Name.startsWith("data:image", ignoreCase = true)) gbr2Name else foto2Url
                        },
                        fileNameHint = when {
                            foto2Uri.isNotBlank() -> {
                                val idHint = existing?.id?.takeIf { it > 0L }?.toString() ?: "ID"
                                "$idHint.FOTO 2.HHMMSS.jpg"
                            }
                            gbr2Name.startsWith("data:image", ignoreCase = true) -> "Tersimpan di DB"
                            gbr2Name.isNotBlank() -> gbr2Name
                            foto2Url.isNotBlank() -> "Foto tersimpan"
                            else -> "ID.FOTO 2.HHMMSS.jpg"
                        },
                        cardTestTag = "rebusan_harian_foto2_card",
                        cameraTestTag = "rebusan_harian_foto2_camera",
                        galleryTestTag = "rebusan_harian_foto2_gallery",
                        onCameraClick = { requestCameraForSlot(2) },
                        onGalleryClick = { requestGalleryForSlot(2) },
                        onClearClick = if (foto2Uri.isNotBlank() || foto2Url.isNotBlank() || gbr2Name.isNotBlank()) {
                            {
                                foto2Uri = ""
                                foto2Url = ""
                                gbr2Name = ""
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                val hasNewLocalPhoto = foto1Uri.isNotBlank() || foto2Uri.isNotBlank()
                val hasSavedDbPhoto = gbr1Name.startsWith("data:image", ignoreCase = true) ||
                    gbr2Name.startsWith("data:image", ignoreCase = true)
                if (photoNotice != null) {
                    Text(
                        text = photoNotice.orEmpty(),
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemRed
                    )
                } else if (!isDriveConfigured) {
                    Text(
                        text = "Upload Google Drive belum aktif (GDRIVE_UPLOAD_WEBHOOK_URL belum diset). Tombol Simpan tetap menyimpan foto ke database.",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemRed
                    )
                } else if (existing != null && existing.isUploaded && !hasNewLocalPhoto) {
                    Text(
                        text = "Foto sudah diupload ke Google Drive (upload = 1).",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemGreen
                    )
                } else if (existing != null && !existing.isUploaded && hasSavedDbPhoto && !hasNewLocalPhoto) {
                    Text(
                        text = "Foto tersimpan di database (upload = 0). Tekan Upload untuk mengirim ke Google Drive.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Text(
                        text = "Simpan: ke database dulu (upload = 0). Simpan + Upload: ke database & Google Drive (upload = 1).",
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.systemGreen
                    )
                }
            }
        },
        confirmButton = {
            val hasNewLocalPhoto = foto1Uri.isNotBlank() || foto2Uri.isNotBlank()
            val hasSavedDbPhoto = gbr1Name.startsWith("data:image", ignoreCase = true) ||
                gbr2Name.startsWith("data:image", ignoreCase = true)
            val isSavedNotUploaded = existing != null && !existing.isUploaded && (hasSavedDbPhoto || hasNewLocalPhoto)
            val showSecondButton = existing == null || isSavedNotUploaded || hasNewLocalPhoto
            val secondButtonLabel = if (isSavedNotUploaded) "Upload" else "Simpan + Upload"
            val isFormValid = jenisPekerjaan.isNotBlank()
            val canUpload = isFormValid && (hasNewLocalPhoto || hasSavedDbPhoto)

            fun emitSave(uploadToDrive: Boolean) {
                onSave(
                    HarianFormInput(
                        existing = existing,
                        tanggal = tanggal,
                        jenisPekerjaan = jenisPekerjaan,
                        waktuMulai = waktuMulai,
                        waktuSelesai = waktuSelesai,
                        cbm = cbm,
                        orang = orang,
                        keterangan = keterangan,
                        foto1 = foto1Url,
                        foto2 = foto2Url,
                        gbr1 = gbr1Name,
                        gbr2 = gbr2Name,
                        foto1Uri = foto1Uri,
                        foto2Uri = foto2Uri,
                        uploadToDrive = uploadToDrive
                    )
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { emitSave(uploadToDrive = false) },
                    enabled = isFormValid,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("rebusan_harian_save_button")
                ) { Text("Simpan", maxLines = 1) }

                if (showSecondButton) {
                    Button(
                        onClick = { emitSave(uploadToDrive = true) },
                        enabled = canUpload,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("rebusan_harian_save_upload_button")
                    ) { Text(secondButtonLabel, maxLines = 1) }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )

    if (showJenisPicker) {
        JenisPekerjaanPickerDialog(
            initialSelection = jenisPekerjaan,
            onDone = { pickedCsv ->
                jenisPekerjaan = pickedCsv
                showJenisPicker = false
            },
            onDismiss = { showJenisPicker = false }
        )
    }
}

@Composable
private fun JenisPekerjaanPickerDialog(
    initialSelection: String,
    onDone: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    val initialTokens = remember(initialSelection) {
        initialSelection
            .split(",")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
    }
    var selectedSet by remember(initialSelection) {
        mutableStateOf(
            REBUSAN_JENIS_PEKERJAAN_OPTIONS
                .filter { opt -> initialTokens.any { it.equals(opt, ignoreCase = true) } }
                .toSet()
        )
    }
    val allSelected = selectedSet.size == REBUSAN_JENIS_PEKERJAAN_OPTIONS.size

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 6.dp,
            border = BorderStroke(1.dp, ext.hairlineDivider),
            modifier = Modifier
                .fillMaxWidth(0.9f)
                .testTag("jenis_pekerjaan_picker_dialog")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "JENIS PEKERJAAN",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp)
                )
                HorizontalDivider(color = ext.hairlineDivider)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    REBUSAN_JENIS_PEKERJAAN_OPTIONS.forEach { option ->
                        val checked = option in selectedSet
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable {
                                    selectedSet = if (checked) {
                                        selectedSet - option
                                    } else {
                                        selectedSet + option
                                    }
                                }
                                .padding(horizontal = 12.dp)
                                .testTag("jenis_pekerjaan_option_${option.lowercase(Locale.ROOT).replace(' ', '_')}")
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = { isChecked ->
                                    selectedSet = if (isChecked) {
                                        selectedSet + option
                                    } else {
                                        selectedSet - option
                                    }
                                }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = option,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                HorizontalDivider(color = ext.hairlineDivider)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = {
                            selectedSet = if (allSelected) {
                                emptySet()
                            } else {
                                REBUSAN_JENIS_PEKERJAAN_OPTIONS.toSet()
                            }
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("jenis_pekerjaan_select_all")
                    ) {
                        Text(
                            text = "Select All",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    TextButton(
                        onClick = {
                            val ordered = REBUSAN_JENIS_PEKERJAAN_OPTIONS.filter { it in selectedSet }
                            onDone(ordered.joinToString(", "))
                        },
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("jenis_pekerjaan_done")
                    ) {
                        Text(
                            text = "Done",
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RebusanPhotoPickerCard(
    label: String,
    previewSource: String,
    fileNameHint: String,
    cardTestTag: String,
    cameraTestTag: String,
    galleryTestTag: String,
    onCameraClick: () -> Unit,
    onGalleryClick: () -> Unit,
    onClearClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, ext.hairlineDivider),
        modifier = modifier.testTag(cardTestTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (onClearClick != null) {
                    IconButton(
                        onClick = onClearClick,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Hapus $label",
                            tint = ext.textSecondary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(76.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (previewSource.isNotBlank()) {
                    RebusanPhotoThumb(source = previewSource, size = 76.dp)
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = Icons.Rounded.CameraAlt,
                            contentDescription = "Belum ada $label",
                            tint = ext.textSecondary,
                            modifier = Modifier.size(22.dp)
                        )
                        Text(
                            text = "Belum ada",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textSecondary
                        )
                    }
                }
            }

            Text(
                text = fileNameHint,
                style = MaterialTheme.typography.labelSmall,
                color = ext.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                OutlinedButton(
                    onClick = onCameraClick,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(cameraTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Ambil $label dari kamera",
                        modifier = Modifier.size(16.dp)
                    )
                }
                OutlinedButton(
                    onClick = onGalleryClick,
                    contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(galleryTestTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = "Pilih $label dari galeri",
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}

@Preview(name = "Rebusan - Planning Belum Checklist", showBackground = true, showSystemUi = true)
@Composable
private fun RebusanPlanningPreview() {
    KayuKaranganyarTheme {
        RebusanContent(
            uiState = RebusanUiState(
                selectedTab = RebusanTab.PLANNING_SAWMILL,
                selectedPlanningTab = PlanningChecklistTab.BELUM_CHECKLIST,
                periods = listOf(SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)),
                selectedPeriod = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0),
                planningRows = listOf(
                    RebusPlanningRow(
                        id = 1L,
                        tanggal = "2026-12-21",
                        tanggalDisplay = "21/12/2026",
                        statusDone = false,
                        stt = 0,
                        namaTugas = "Ripsaw",
                        catatan = "Menunggu shift",
                        waktuMulai = "08:00:00",
                        waktuSelesai = "09:15:00",
                        durasiDetik = 4500L,
                        fotoAdaFlag = 0
                    ),
                    RebusPlanningRow(
                        id = 2L,
                        tanggal = "2026-12-21",
                        tanggalDisplay = "21/12/2026",
                        statusDone = true,
                        stt = 1,
                        namaTugas = "Obat papan dan log",
                        catatan = "Area gudang 2",
                        waktuMulai = "10:19:46",
                        waktuSelesai = "12:19:46",
                        durasiDetik = 7200L,
                        foto1 = "foto1.jpg",
                        fotoAdaFlag = 1
                    )
                )
            ),
            session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Terhubung"
            ),
            onSelectTab = {},
            onSelectPlanningTab = {},
            onSelectPeriod = {},
            onSearchQueryChange = {},
            onRefresh = {},
            onSavePlanning = {},
            onTogglePlanningStatus = {},
            onDeletePlanning = {},
            onSaveHarian = {},
            onDeleteHarian = {},
            onDismissMessage = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

@Preview(name = "Rebusan - Planning Checklist", showBackground = true, showSystemUi = true)
@Composable
private fun RebusanPlanningChecklistPreview() {
    KayuKaranganyarTheme {
        RebusanContent(
            uiState = RebusanUiState(
                selectedTab = RebusanTab.PLANNING_SAWMILL,
                selectedPlanningTab = PlanningChecklistTab.CHECKLIST,
                periods = listOf(SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)),
                selectedPeriod = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0),
                planningRows = listOf(
                    RebusPlanningRow(
                        id = 1L,
                        tanggal = "2026-12-21",
                        tanggalDisplay = "21/12/2026",
                        statusDone = true,
                        stt = 1,
                        namaTugas = "Sawmill",
                        catatan = "Shift pagi",
                        waktuMulai = "08:00:00",
                        waktuSelesai = "10:15:30",
                        durasiDetik = 8130L,
                        fotoAdaFlag = 0
                    ),
                    RebusPlanningRow(
                        id = 2L,
                        tanggal = "2026-12-21",
                        tanggalDisplay = "21/12/2026",
                        statusDone = true,
                        stt = 1,
                        namaTugas = "Obat papan dan log",
                        catatan = "Area gudang 2",
                        waktuMulai = "10:19:46",
                        waktuSelesai = "12:19:46",
                        durasiDetik = 7200L,
                        foto1 = "foto1.jpg",
                        fotoAdaFlag = 1
                    )
                )
            ),
            session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Terhubung"
            ),
            onSelectTab = {},
            onSelectPlanningTab = {},
            onSelectPeriod = {},
            onSearchQueryChange = {},
            onRefresh = {},
            onSavePlanning = {},
            onTogglePlanningStatus = {},
            onDeletePlanning = {},
            onSaveHarian = {},
            onDeleteHarian = {},
            onDismissMessage = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

@Preview(name = "Rebusan - Input Harian Sawmill", showBackground = true, showSystemUi = true)
@Composable
private fun RebusanHarianPreview() {
    KayuKaranganyarTheme {
        RebusanContent(
            uiState = RebusanUiState(
                selectedTab = RebusanTab.INPUT_HARIAN,
                periods = listOf(SepekanPeriodEntity("Januari 2026", "2026-01-01", "2026-01-31", 0)),
                selectedPeriod = SepekanPeriodEntity("Januari 2026", "2026-01-01", "2026-01-31", 0),
                harianRows = listOf(
                    RebusanHarianRow(
                        id = 1L,
                        tanggal = "2026-01-21",
                        tanggalDisplay = "21/01/2026",
                        adaFoto = "FOTO",
                        fotoAdaFlag = 1,
                        jenisPekerjaan = "OBAT PAPAN",
                        waktuMulai = "21/01/2026 08:37:44",
                        waktuSelesai = "21/01/2026 09:43:14",
                        cbm = 2.35,
                        orang = "2",
                        keterangan = "Bayur afkir",
                        durasiDetik = 3930L,
                        foto1 = "obat1.jpg",
                        gbr1 = "1.FOTO 1.083744.jpg"
                    )
                )
            ),
            session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Terhubung"
            ),
            onSelectTab = {},
            onSelectPlanningTab = {},
            onSelectPeriod = {},
            onSearchQueryChange = {},
            onRefresh = {},
            onSavePlanning = {},
            onTogglePlanningStatus = {},
            onDeletePlanning = {},
            onSaveHarian = {},
            onDeleteHarian = {},
            onDismissMessage = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

@Preview(name = "Rebusan - Dialog Tambah Input Harian", showBackground = true, widthDp = 412, heightDp = 820)
@Composable
private fun HarianFormDialogPreview() {
    KayuKaranganyarTheme {
        HarianFormDialog(
            existing = null,
            onSave = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Rebusan - Dialog Jenis Pekerjaan", showBackground = true, widthDp = 412, heightDp = 520)
@Composable
private fun JenisPekerjaanPickerDialogPreview() {
    KayuKaranganyarTheme {
        JenisPekerjaanPickerDialog(
            initialSelection = "OBAT LOG, OBAT PAPAN",
            onDone = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Rebusan - Dialog Tambah Planning", showBackground = true, widthDp = 412, heightDp = 760)
@Composable
private fun PlanningFormDialogPreview() {
    KayuKaranganyarTheme {
        PlanningFormDialog(
            existing = null,
            onSave = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Rebusan - Dialog Detail Planning", showBackground = true, widthDp = 412, heightDp = 640)
@Composable
private fun PlanningDetailDialogPreview() {
    KayuKaranganyarTheme {
        PlanningDetailDialog(
            row = RebusPlanningRow(
                id = 2L,
                tanggal = "2026-12-21",
                tanggalDisplay = "21/12/2026",
                statusDone = true,
                stt = 1,
                namaTugas = "Obat papan dan log",
                catatan = "Area gudang 2",
                waktuMulai = "10:19:46",
                waktuSelesai = "12:19:46",
                durasiDetik = 7200L,
                foto1 = "foto1.jpg",
                fotoAdaFlag = 1
            ),
            onToggleStatus = {},
            onEdit = {},
            onDelete = {},
            onDismiss = {}
        )
    }
}

@Preview(name = "Rebusan - Dialog Detail Input Harian", showBackground = true, widthDp = 412, heightDp = 640)
@Composable
private fun HarianDetailDialogPreview() {
    KayuKaranganyarTheme {
        HarianDetailDialog(
            row = RebusanHarianRow(
                id = 1L,
                tanggal = "2026-12-29",
                tanggalDisplay = "29/12/2026",
                adaFoto = "FOTO",
                fotoAdaFlag = 1,
                jenisPekerjaan = "OBAT LOG, OBAT PAPAN",
                waktuMulai = "29/12/2026 08:37:44",
                waktuSelesai = "29/12/2026 09:43:14",
                cbm = 2.35,
                orang = "2",
                keterangan = "Area rebusan 1",
                durasiDetik = 3930L,
                gbr1 = "1.FOTO 1.083744.jpg"
            ),
            onEdit = {},
            onDelete = {},
            onDismiss = {}
        )
    }
}
