package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.GalaranPaletWithItems
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.GalaranPaletDetailDialog
import com.example.ui.components.HasGalaranGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.SepekanPeriodComboBox

/**
 * Layar Daftar Penerimaan Galaran dengan tampilan HAS-Grid ringkas serupa Penerimaan & Penjualan Kayu.
 * Form tambah/edit papan galaran sudah dipisahkan ke `InputPapanScreen` & `InputPapanViewModel`.
 */
@Composable
fun GalaranListScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    paletsWithItems: List<GalaranPaletWithItems>,
    companyAddress: String = "PT Pijar Sukma — Karanganyar",
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onAddPalet: () -> Unit = {},
    onOpenPaletForm: (Long) -> Unit = {},
    onDeletePalet: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    var periodMenuExpanded by remember { mutableStateOf(false) }
    var activeDetailEntry by remember { mutableStateOf<GalaranPaletWithItems?>(null) }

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
                            onClick = onAddPalet,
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
                                onClick = onAddPalet,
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
        GalaranPaletDetailDialog(
            entry = latestEntry,
            companyAddress = companyAddress,
            onEditClick = { entryToEdit ->
                activeDetailEntry = null
                onOpenPaletForm(entryToEdit.palet.localId)
            },
            onConfirmDelete = { localId ->
                activeDetailEntry = null
                onDeletePalet(localId)
            },
            onDismiss = { activeDetailEntry = null }
        )
    }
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
            kayu = "Galaran",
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
            onAddPalet = {},
            onOpenPaletForm = {},
            onDeletePalet = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}
