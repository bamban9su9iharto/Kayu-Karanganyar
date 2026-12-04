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
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.SepekanPeriodEntity
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.NotaWithLogs
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.HasTimberGrid
import com.example.ui.components.KayuTopBar
import com.example.ui.components.SepekanPeriodComboBox

/**
 * Layar Daftar Kayu Log (Bayur, Mahoni, Jati) menggunakan metode HAS-Grid.
 * Dikontrol oleh ComboBox filter Bulan + Tahun (`produksi.sepekan`) dan tombol `+Penerimaan`.
 */
@Composable
fun TimberListScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    periods: List<SepekanPeriodEntity>,
    selectedPeriod: SepekanPeriodEntity?,
    notasWithLogs: List<NotaWithLogs>,
    isRefreshing: Boolean,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    onRefresh: () -> Unit,
    onSyncAllReady: () -> Unit,
    onAddPenerimaan: () -> Unit,
    onOpenNota: (Long) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    var periodMenuExpanded by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Daftar Kayu Log",
            subtitle = "Daftar Penerimaan • Bayur, Mahoni & Jati",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick,
            onConnectionClick = onRefresh
        )

        if (isRefreshing) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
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
                // Toolbar kontrol: ComboBox Bulan+Tahun + Tombol +Penerimaan + Sync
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
                                .testTag("sync_all_button")
                        ) {
                            Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                            Spacer(Modifier.width(6.dp))
                            Text("Kirim Data")
                        }
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("refresh_timber_button")
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang")
                        }
                        Button(
                            onClick = onAddPenerimaan,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("add_penerimaan_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan")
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
                                    .testTag("refresh_timber_button")
                            ) {
                                Icon(Icons.Rounded.Refresh, contentDescription = "Muat ulang")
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
                                    .testTag("sync_all_button")
                            ) {
                                Icon(Icons.Rounded.CloudSync, contentDescription = "Kirim Semua Data")
                                Spacer(Modifier.width(6.dp))
                                Text("Kirim Data", maxLines = 1)
                            }
                            Button(
                                onClick = onAddPenerimaan,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("add_penerimaan_button")
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = "Tambah Penerimaan")
                                Spacer(Modifier.width(6.dp))
                                Text("+Penerimaan", maxLines = 1)
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                HasTimberGrid(
                    monthTitle = selectedPeriod?.wulan ?: "Periode Aktif",
                    notasWithLogs = notasWithLogs,
                    onNotaClick = onOpenNota,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Timber List Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun TimberListScreenPreview() {
    val samplePeriod = SepekanPeriodEntity(
        wulan = "Desember 2026",
        tglAwal = "2026-12-01",
        tglAkhir = "2026-12-31",
        sortOrder = 0
    )
    val sampleNota = com.example.data.local.KayuMasukEntity(
        localId = 1L,
        serverId = 101L,
        kodeNota = "TK26095-0001",
        tgl = "2026-12-02",
        weekNumber = 49,
        hariLabel = "02/12 Rabu",
        wulanLabel = "Desember 2026",
        idSup = 2012000000091L,
        namaSup = "Barokah (SUPA'AT) 095",
        kodeSup3Digit = "095",
        lokasi = "KECAPI",
        gudang = "KARANG ANYAR",
        asal = "Jepara",
        adminTeli = "Budi Teli",
        jmlPcs = 2,
        totalCbm = 0.236,
        totalRp = 310000.0,
        syncStatus = com.example.data.local.SyncStatus.SYNCED_LOCKED
    )
    val sampleLogs = listOf(
        com.example.data.local.KayuLogEntity(
            localId = 1L,
            notaLocalId = 1L,
            kodeLog = "Y0001",
            nomerBarcode = "2600000000018",
            kayu = "Bayur",
            tipeLog = "A5",
            panjang = 260.0,
            diameter = 24.0,
            cbmLog = 0.118,
            rpBeli = 155000.0,
            syncStatus = com.example.data.local.SyncStatus.SYNCED_LOCKED
        ),
        com.example.data.local.KayuLogEntity(
            localId = 2L,
            notaLocalId = 1L,
            kodeLog = "Y0002",
            nomerBarcode = "2600000000025",
            kayu = "Bayur",
            tipeLog = "A5",
            panjang = 260.0,
            diameter = 24.0,
            cbmLog = 0.118,
            rpBeli = 155000.0,
            syncStatus = com.example.data.local.SyncStatus.SYNCED_LOCKED
        )
    )
    com.example.ui.theme.KayuKaranganyarTheme {
        TimberListScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Teli",
                nik = "TL01",
                permPenerimaan = true
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            periods = listOf(samplePeriod),
            selectedPeriod = samplePeriod,
            notasWithLogs = listOf(NotaWithLogs(sampleNota, sampleLogs)),
            isRefreshing = false,
            onSelectPeriod = {},
            onRefresh = {},
            onSyncAllReady = {},
            onAddPenerimaan = {},
            onOpenNota = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

