package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.local.SessionAndConfigEntity
import com.example.data.repository.ActiveUserSession
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.KayuTopBar
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Layar Settings Form untuk mengelola:
 * - Alamat Perusahaan PT Pijar Sukma (`alamat karanganyar`)
 * - Admin Penjualan (`admin penjualan kayu,mdf`)
 * - Admin Teli Kayu & Admin Teli Papan (`admin teli kayu papan`)
 * - Status koneksi LAN/WAN & tiket Port Knocking WAN 8 jam
 * (Tanpa input/penyimpanan username & password di form settings maupun SQLite)
 */
@Composable
fun SettingsScreen(
    session: ActiveUserSession,
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onLoadFromServer: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
    onRefreshConnection: () -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    BackHandler { onHomeClick() }

    var alamat by rememberSaveable(config.alamatPerusahaan) { mutableStateOf(config.alamatPerusahaan) }
    var adminPenjualan by rememberSaveable(config.adminPenjualan) { mutableStateOf(config.adminPenjualan) }
    var adminTeliKayu by rememberSaveable(config.adminTeliKayu) { mutableStateOf(config.adminTeliKayu) }
    var adminTeliPapan by rememberSaveable(config.adminTeliPapan) { mutableStateOf(config.adminTeliPapan) }

    LaunchedEffect(Unit) {
        onLoadFromServer()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Pengaturan Aplikasi",
            subtitle = "PT Pijar Sukma • Identitas & Petugas",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            val isWide = maxWidth >= 700.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SettingsGeneralCard(
                                alamat = alamat,
                                onAlamatChange = { alamat = it },
                                adminPenjualan = adminPenjualan,
                                onAdminPenjualanChange = { adminPenjualan = it },
                                adminTeliKayu = adminTeliKayu,
                                onAdminTeliKayuChange = { adminTeliKayu = it },
                                adminTeliPapan = adminTeliPapan,
                                onAdminTeliPapanChange = { adminTeliPapan = it }
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            SettingsNetworkAndSecurityCard(
                                config = config,
                                connectionState = connectionState,
                                onRefreshConnection = onRefreshConnection
                            )
                            SettingsActionButtons(
                                onSave = {
                                    onSave(alamat, adminPenjualan, adminTeliKayu, adminTeliPapan)
                                },
                                onCancel = onHomeClick
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 600.dp)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        SettingsGeneralCard(
                            alamat = alamat,
                            onAlamatChange = { alamat = it },
                            adminPenjualan = adminPenjualan,
                            onAdminPenjualanChange = { adminPenjualan = it },
                            adminTeliKayu = adminTeliKayu,
                            onAdminTeliKayuChange = { adminTeliKayu = it },
                            adminTeliPapan = adminTeliPapan,
                            onAdminTeliPapanChange = { adminTeliPapan = it }
                        )
                        SettingsNetworkAndSecurityCard(
                            config = config,
                            connectionState = connectionState,
                            onRefreshConnection = onRefreshConnection
                        )
                        SettingsActionButtons(
                            onSave = {
                                onSave(alamat, adminPenjualan, adminTeliKayu, adminTeliPapan)
                            },
                            onCancel = onHomeClick
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsGeneralCard(
    alamat: String,
    onAlamatChange: (String) -> Unit,
    adminPenjualan: String,
    onAdminPenjualanChange: (String) -> Unit,
    adminTeliKayu: String,
    onAdminTeliKayuChange: (String) -> Unit,
    adminTeliPapan: String,
    onAdminTeliPapanChange: (String) -> Unit
) {
    AppleSectionCard(title = "Identitas & Petugas Operasional") {
        OutlinedTextField(
            value = alamat,
            onValueChange = onAlamatChange,
            label = { Text("Alamat Perusahaan (PT Pijar Sukma)") },
            minLines = 2,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_alamat_input")
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = adminPenjualan,
            onValueChange = onAdminPenjualanChange,
            label = { Text("Admin Penjualan (Kayu, Log, MDF)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_admin_penjualan_input")
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = adminTeliKayu,
            onValueChange = onAdminTeliKayuChange,
            label = { Text("Admin Teli Kayu (Penerimaan Kayu)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_admin_teli_kayu_input")
        )
        Spacer(modifier = Modifier.height(12.dp))
        OutlinedTextField(
            value = adminTeliPapan,
            onValueChange = onAdminTeliPapanChange,
            label = { Text("Admin Teli Papan (Pencatat Kayu -> Papan)") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_admin_teli_papan_input")
        )
    }
}

@Composable
private fun SettingsNetworkAndSecurityCard(
    config: SessionAndConfigEntity,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onRefreshConnection: () -> Unit
) {
    val ext = LocalKayuColors.current
    AppleSectionCard(title = "Keamanan Akun & Koneksi") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Shield, contentDescription = "Keamanan Akun", tint = ext.systemGreen)
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Perlindungan Kata Sandi Aktif",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Data akun dan kata sandi selalu diverifikasi langsung ke server perusahaan.",
            style = MaterialTheme.typography.bodyMedium,
            color = ext.textSecondary
        )

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            text = if (config.useCustomServer) {
                "Server Terpilih: Lokal PC (${config.customServerHost}:${config.customServerPort})"
            } else {
                "Server Terpilih: Server Online (${DatabaseHelpers.ONLINE_WAN_HOST}:${DatabaseHelpers.ONLINE_WAN_PORT})"
            },
            style = MaterialTheme.typography.labelMedium,
            color = ext.textSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "Status Jaringan: ${connectionState.detailMessage}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRefreshConnection,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("refresh_connection_button")
        ) {
            Icon(Icons.Rounded.Refresh, contentDescription = "Periksa Koneksi")
            Spacer(modifier = Modifier.width(8.dp))
            Text("Periksa Koneksi")
        }
    }
}

@Composable
private fun SettingsActionButtons(
    onSave: () -> Unit,
    onCancel: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        OutlinedButton(
            onClick = onCancel,
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag("settings_cancel_button")
        ) {
            Text("Batal")
        }
        Button(
            onClick = onSave,
            modifier = Modifier
                .weight(1.4f)
                .height(48.dp)
                .testTag("settings_save_button")
        ) {
            Icon(Icons.Rounded.Save, contentDescription = "Simpan")
            Spacer(modifier = Modifier.width(8.dp))
            Text("Simpan")
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Settings Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun SettingsScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        SettingsScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Santoso",
                nik = "12345",
                permAdmin = true
            ),
            config = SessionAndConfigEntity(
                alamatPerusahaan = "Jl. Raya Karanganyar No. 88, Jawa Tengah",
                adminPenjualan = "Rina",
                adminTeliKayu = "Budi Teli",
                adminTeliPapan = "Agus"
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            onLoadFromServer = {},
            onSave = { _, _, _, _ -> },
            onRefreshConnection = {},
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

