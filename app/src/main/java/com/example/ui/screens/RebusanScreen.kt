package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Checklist
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Photo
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.local.SepekanPeriodEntity
import com.example.data.repository.ActiveUserSession
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.KayuTopBar
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.theme.KayuKaranganyarTheme
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.HarianFormInput
import com.example.ui.viewmodel.PlanningChecklistTab
import com.example.ui.viewmodel.PlanningFormInput
import com.example.ui.viewmodel.RebusPlanningRow
import com.example.ui.viewmodel.RebusanHarianRow
import com.example.ui.viewmodel.RebusanTab
import com.example.ui.viewmodel.RebusanUiState
import com.example.ui.viewmodel.RebusanViewModel
import com.example.ui.viewmodel.formatDurationSeconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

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
    val clean = source.trim()
    if (clean.isBlank()) return

    val bitmap by produceState<ImageBitmap?>(initialValue = null, clean) {
        value = withContext(Dispatchers.IO) {
            decodeRebusanImage(clean)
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

private fun decodeRebusanImage(source: String): ImageBitmap? {
    return runCatching {
        when {
            source.startsWith("data:image", ignoreCase = true) && source.contains(",") -> {
                val b64 = source.substringAfter(",")
                val bytes = Base64.decode(b64, Base64.DEFAULT)
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
            source.startsWith("http://", ignoreCase = true) || source.startsWith("https://", ignoreCase = true) -> {
                val conn = (URL(source).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 3000
                    readTimeout = 4000
                    doInput = true
                }
                try {
                    conn.inputStream.use { stream ->
                        val opts = BitmapFactory.Options().apply { inSampleSize = 2 }
                        BitmapFactory.decodeStream(stream, null, opts)?.asImageBitmap()
                    }
                } finally {
                    conn.disconnect()
                }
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
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (row.foto1.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RebusanPhotoThumb(row.foto1, size = 84.dp)
                                Text("Foto 1", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                            }
                        }
                        if (row.foto2.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RebusanPhotoThumb(row.foto2, size = 84.dp)
                                Text("Foto 2", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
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
                DetailField("Tugas", row.jenisPekerjaan.ifBlank { "-" })
                DetailField("Keterangan", row.keterangan.ifBlank { "-" })
                DetailField("CBM", row.cbmDisplay)
                DetailField("Orang", row.orang.ifBlank { "-" })
                DetailField("Durasi", row.durasiDisplay)
                DetailField("Waktu Mulai", row.waktuMulai.ifBlank { "-" })
                DetailField("Waktu Selesai", row.waktuSelesai.ifBlank { "-" })
                if (row.hasFoto) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (row.foto1.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RebusanPhotoThumb(row.foto1, size = 84.dp)
                                Text("Foto 1", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                            }
                        }
                        if (row.foto2.isNotBlank()) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                RebusanPhotoThumb(row.foto2, size = 84.dp)
                                Text("Foto 2", style = MaterialTheme.typography.labelSmall, color = ext.textSecondary)
                            }
                        }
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
    var tanggal by remember(existing) { mutableStateOf(existing?.tanggal?.ifBlank { AppHelpers.todayIsoDate() } ?: AppHelpers.todayIsoDate()) }
    var namaTugas by remember(existing) { mutableStateOf(existing?.namaTugas.orEmpty()) }
    var catatan by remember(existing) { mutableStateOf(existing?.catatan.orEmpty()) }
    var waktuMulai by remember(existing) { mutableStateOf(existing?.waktuMulai.orEmpty()) }
    var waktuSelesai by remember(existing) { mutableStateOf(existing?.waktuSelesai.orEmpty()) }
    var foto1 by remember(existing) { mutableStateOf(existing?.foto1.orEmpty()) }
    var foto2 by remember(existing) { mutableStateOf(existing?.foto2.orEmpty()) }
    var adaFoto by remember(existing) { mutableStateOf(existing?.adaFoto.orEmpty()) }
    var statusDone by remember(existing) { mutableStateOf(existing?.statusDone ?: false) }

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
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = waktuSelesai,
                        onValueChange = { waktuSelesai = it },
                        label = { Text("Waktu Selesai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = foto1,
                        onValueChange = { foto1 = it },
                        label = { Text("Foto 1 (URL/Path)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = foto2,
                        onValueChange = { foto2 = it },
                        label = { Text("Foto 2 (URL/Path)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = adaFoto,
                    onValueChange = { adaFoto = it },
                    label = { Text("Ada Foto") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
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
            Button(
                onClick = {
                    onSave(
                        PlanningFormInput(
                            existing = existing,
                            tanggal = tanggal,
                            statusDone = statusDone,
                            namaTugas = namaTugas,
                            catatan = catatan,
                            waktuMulai = waktuMulai,
                            waktuSelesai = waktuSelesai,
                            foto1 = foto1,
                            foto2 = foto2,
                            adaFoto = adaFoto
                        )
                    )
                },
                enabled = namaTugas.isNotBlank(),
                modifier = Modifier.testTag("rebusan_planning_save_button")
            ) { Text("Simpan") }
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
    var tanggal by remember(existing) { mutableStateOf(existing?.tanggal?.ifBlank { AppHelpers.todayIsoDate() } ?: AppHelpers.todayIsoDate()) }
    var adaFoto by remember(existing) { mutableStateOf(existing?.adaFoto?.ifBlank { "FOTO" } ?: "FOTO") }
    var jenisPekerjaan by remember(existing) { mutableStateOf(existing?.jenisPekerjaan.orEmpty()) }
    var waktuMulai by remember(existing) { mutableStateOf(existing?.waktuMulai.orEmpty()) }
    var waktuSelesai by remember(existing) { mutableStateOf(existing?.waktuSelesai.orEmpty()) }
    var cbm by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.cbm > 0.0) existing.cbmDisplay else ""
        )
    }
    var orang by remember(existing) { mutableStateOf(existing?.orang?.ifBlank { "1" } ?: "1") }
    var keterangan by remember(existing) { mutableStateOf(existing?.keterangan.orEmpty()) }
    var foto1 by remember(existing) { mutableStateOf(existing?.foto1.orEmpty()) }
    var foto2 by remember(existing) { mutableStateOf(existing?.foto2.orEmpty()) }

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
                OutlinedTextField(
                    value = adaFoto,
                    onValueChange = { adaFoto = it },
                    label = { Text("Ada Foto / Kategori") },
                    placeholder = { Text("FOTO / KEGIATAN LAINNYA") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = jenisPekerjaan,
                    onValueChange = { jenisPekerjaan = it },
                    label = { Text("Jenis Pekerjaan *") },
                    placeholder = { Text("OBAT PAPAN / OBAT LOG") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("rebusan_harian_jenis_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = waktuMulai,
                        onValueChange = { waktuMulai = it },
                        label = { Text("Waktu Mulai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = waktuSelesai,
                        onValueChange = { waktuSelesai = it },
                        label = { Text("Waktu Selesai") },
                        placeholder = { Text("HH:MM:SS") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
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
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = foto1,
                        onValueChange = { foto1 = it },
                        label = { Text("Foto 1 (URL/Path)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = foto2,
                        onValueChange = { foto2 = it },
                        label = { Text("Foto 2 (URL/Path)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        HarianFormInput(
                            existing = existing,
                            tanggal = tanggal,
                            adaFoto = adaFoto,
                            jenisPekerjaan = jenisPekerjaan,
                            waktuMulai = waktuMulai,
                            waktuSelesai = waktuSelesai,
                            cbm = cbm,
                            orang = orang,
                            keterangan = keterangan,
                            foto1 = foto1,
                            foto2 = foto2
                        )
                    )
                },
                enabled = jenisPekerjaan.isNotBlank(),
                modifier = Modifier.testTag("rebusan_harian_save_button")
            ) { Text("Simpan") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Batal") }
        }
    )
}

@Preview(name = "Rebusan - Planning Sawmill", showBackground = true, widthDp = 412, heightDp = 820)
@Composable
private fun RebusanPlanningPreview() {
    KayuKaranganyarTheme {
        RebusanContent(
            uiState = RebusanUiState(
                selectedTab = RebusanTab.PLANNING_SAWMILL,
                periods = listOf(SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)),
                selectedPeriod = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0),
                planningRows = listOf(
                    RebusPlanningRow(
                        id = 1L,
                        tanggal = "2026-12-21",
                        tanggalDisplay = "21/12/2026",
                        statusDone = true,
                        namaTugas = "Sawmill",
                        waktuMulai = "10.18.46",
                        waktuSelesai = "10.17.31"
                    ),
                    RebusPlanningRow(
                        id = 2L,
                        tanggal = "2026-12-21",
                        tanggalDisplay = "21/12/2026",
                        statusDone = true,
                        namaTugas = "Obat papan dan log",
                        catatan = "Area gudang 2",
                        waktuMulai = "10.19.46",
                        waktuSelesai = "10.17.10",
                        foto1 = "foto1.jpg",
                        foto2 = "foto2.jpg",
                        adaFoto = "ADA"
                    )
                )
            ),
            session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Terhubung"
            ),
            onSelectTab = {},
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

@Preview(name = "Rebusan - Input Harian Sawmill", showBackground = true, widthDp = 412, heightDp = 820)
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
                        jenisPekerjaan = "OBAT PAPAN",
                        waktuMulai = "21/01/2026 15.50.00",
                        waktuSelesai = "",
                        orang = "1",
                        keterangan = "Bayur afkir",
                        foto1 = "obat1.jpg"
                    )
                )
            ),
            session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Terhubung"
            ),
            onSelectTab = {},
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
