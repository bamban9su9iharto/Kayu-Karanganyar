
package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Login
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.FactCheck
import androidx.compose.material.icons.rounded.Forest
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Park
import androidx.compose.material.icons.rounded.PointOfSale
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.ViewList
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.local.SessionAndConfigEntity
import com.example.data.repository.ActiveUserSession
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.KayuTopBar
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle
import com.example.ui.viewmodel.ChangePasswordUiState
import com.example.ui.viewmodel.ConnectionTestUiState
import com.example.ui.viewmodel.LoginUiState
import com.example.ui.viewmodel.TimberProofUiState

data class DashboardMenuItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color,
    val enabled: Boolean,
    val testTag: String,
    val onClick: () -> Unit
)

/**
 * Halaman utama (Dashboard) Kayu Karanganyar — selalu menjadi tampilan pertama saat aplikasi dibuka.
 * - Saat Session-Off: tombol modul terkunci dan tombol Login ditonjolkan.
 * - Saat Session-On: tombol Login hilang, tombol Logout muncul di pojok kanan atas,
 *   dan tersedia panel Referensi User Aktif serta Ganti Password langsung ke MySQL.
 */

@Composable
fun DashboardScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    changePasswordState: ChangePasswordUiState,
    timberProofState: TimberProofUiState,
    showProofDialog: Boolean,
    onOpenLogin: () -> Unit,
    onLogout: () -> Unit,
    onRefreshConnection: () -> Unit,
    onRunProofCheck: () -> Unit,
    onDismissProofDialog: () -> Unit,
    onChangePassword: (String, String, String) -> Unit,
    onResetChangePassword: () -> Unit,
    onOpenPenerimaan: (String, String) -> Unit = { _, _ -> },
    onOpenTeli: (String) -> Unit,
    onOpenPapanList: () -> Unit = {},
    onOpenOvenList: () -> Unit = {},
    onOpenGalaranList: () -> Unit = {},
    onOpenPenjualan: (String, String) -> Unit = { _, _ -> },
    onOpenSettings: () -> Unit,
    onOpenAiChat: () -> Unit,
    onOpenAiImageStudio: () -> Unit,
    config: SessionAndConfigEntity = SessionAndConfigEntity(),
    connectionTestState: ConnectionTestUiState = ConnectionTestUiState.Idle,
    onTestServerConnection: (String, String, Boolean) -> Unit = { _, _, _ -> },
    onDiscoverLocalServer: (String, String) -> Unit = { _, _ -> },
    onConnectServer: (String, String, Boolean, () -> Unit) -> Unit = { _, _, _, _ -> },
    onResetConnectionTest: () -> Unit = {}
) {
    val ext = LocalKayuColors.current
    val isLoggedIn = session.isLoggedIn
    val canPenerimaan = isLoggedIn && (session.permAdmin || session.permPenerimaan)
    val canPenjualan = isLoggedIn && (session.permAdmin || session.permPenjualan)
    val canRebusan = isLoggedIn && (session.permAdmin || session.permPenerimaan)
    val canSettings = isLoggedIn

    var showUserRefDialog by remember { mutableStateOf(false) }
    var showChangePasswordDialog by remember { mutableStateOf(false) }
    var showConnectionDialog by remember { mutableStateOf(false) }

    val menus = listOf(
        DashboardMenuItem(
            id = "teli_kayu",
            title = "Input Teli Kayu",
            subtitle = "Catat Penerimaan Kayu Log",
            icon = Icons.Rounded.Park,
            accentColor = ext.systemGreen,
            enabled = canPenerimaan,
            testTag = "btn_teli_kayu",
            onClick = { onOpenTeli("Bayur") }
        ),
        DashboardMenuItem(
            id = "daftar_kayu",
            title = "Penerimaan Kayu",
            subtitle = "Daftar Kayu & Kirim Data",
            icon = Icons.Rounded.ViewList,
            accentColor = ext.systemBlue,
            enabled = canPenerimaan,
            testTag = "btn_daftar_kayu",
            onClick = { onOpenPenerimaan(PENERIMAAN_JENIS_KAYU_LOG, "Daftar Kayu Log") }
        ),
        DashboardMenuItem(
            id = "penerimaan_galaran",
            title = "Penerimaan Galaran",
            subtitle = "Palet galaran produksi",
            icon = Icons.Rounded.Storage,
            accentColor = ext.systemBlue,
            enabled = canPenerimaan,
            testTag = "btn_penerimaan_galaran",
            onClick = onOpenGalaranList
        ),
        DashboardMenuItem(
            id = "penerimaan_mdf",
            title = "Penerimaan MDF",
            subtitle = "Pembelian MDF per palet",
            icon = Icons.Rounded.Inventory2,
            accentColor = ext.teakAmber,
            enabled = canPenerimaan,
            testTag = "btn_penerimaan_mdf",
            onClick = { onOpenPenerimaan("MDF_MASUK", "Penerimaan MDF") }
        ),
        DashboardMenuItem(
            id = "penerimaan_papan",
            title = "Stock Papan",
            subtitle = "Papan Basah, Kering & Siap Pakai",
            icon = Icons.Rounded.Layers,
            accentColor = ext.systemTeal,
            enabled = canPenerimaan,
            testTag = "btn_penerimaan_papan",
            onClick = onOpenPapanList
        ),
        DashboardMenuItem(
            id = "oven_kayu",
            title = "Oven Kayu",
            subtitle = "Daftar Papan Oven (papan_oven)",
            icon = Icons.Rounded.Whatshot,
            accentColor = ext.systemOrange,
            enabled = canPenerimaan,
            testTag = "btn_oven_kayu",
            onClick = onOpenOvenList
        ),
        DashboardMenuItem(
            id = "rebusan",
            title = "Aktivitas Rebusan",
            subtitle = "Departemen Rebusan Kayu/Papan",
            icon = Icons.Rounded.LocalFireDepartment,
            accentColor = ext.systemRed,
            enabled = canRebusan,
            testTag = "btn_rebusan",
            onClick = { onOpenPenerimaan("REBUSAN", "Aktivitas Rebusan") }
        ),
        DashboardMenuItem(
            id = "jual_kayu",
            title = "Penjualan Kayu",
            subtitle = "Daftar Penjualan Kayu Log",
            icon = Icons.Rounded.PointOfSale,
            accentColor = ext.systemGreen,
            enabled = canPenjualan,
            testTag = "btn_penjualan_kayu",
            onClick = { onOpenPenjualan("PENJUALAN_KAYU", "Penjualan Kayu Log") }
        ),
        DashboardMenuItem(
            id = "jual_papan",
            title = "Penjualan Papan",
            subtitle = "Dijual atau Pemakaian Gudang",
            icon = Icons.Rounded.Sell,
            accentColor = ext.systemTeal,
            enabled = canPenjualan,
            testTag = "btn_penjualan_papan",
            onClick = { onOpenPenjualan("PENJUALAN_PAPAN", "Penjualan / Pemakaian Papan") }
        ),
        DashboardMenuItem(
            id = "jual_mdf",
            title = "Penjualan MDF",
            subtitle = "Pemakaian & Jual Per Lembar",
            icon = Icons.Rounded.Sell,
            accentColor = ext.systemOrange,
            enabled = canPenjualan,
            testTag = "btn_penjualan_mdf",
            onClick = { onOpenPenjualan("PENJUALAN_MDF", "Penjualan / Pemakaian MDF") }
        ),
        DashboardMenuItem(
            id = "settings",
            title = "Settings",
            subtitle = "Alamat, Admin & Koneksi",
            icon = Icons.Rounded.Settings,
            accentColor = MaterialTheme.colorScheme.primary,
            enabled = canSettings,
            testTag = "settings_button",
            onClick = onOpenSettings
        ),
        DashboardMenuItem(
            id = "ai_chat",
            title = "Asisten AI Kayu",
            subtitle = "Chatbot & Google Search",
            icon = Icons.Rounded.AutoAwesome,
            accentColor = ext.systemBlue,
            enabled = true,
            testTag = "btn_ai_chat",
            onClick = onOpenAiChat
        ),
        DashboardMenuItem(
            id = "ai_image",
            title = "Studio Visual AI",
            subtitle = "Generate gambar multi-rasio",
            icon = Icons.Rounded.Brush,
            accentColor = ext.teakAmber,
            enabled = true,
            testTag = "btn_ai_image",
            onClick = onOpenAiImageStudio
        )
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Kayu Karanganyar",
            subtitle = if (isLoggedIn) {
                if (session.nik.isNotBlank()) "${session.nama} • NIK ${session.nik}" else session.nama
            } else {
                "PT Pijar Sukma"
            },
            showHomeButton = false,
            isLoggedIn = isLoggedIn,
            connectionState = connectionState,
            onHomeClick = {},
            onLogoutClick = onLogout,
            onConnectionClick = onRefreshConnection
        )

        BoxWithConstraints(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding(), content = {
                val columns = when {
                    maxWidth >= 900.dp -> 4
                    maxWidth >= 600.dp -> 3
                    else -> 2
                }

                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(span = { GridItemSpan(columns) }) {
                        DashboardHeroCard(
                            session = session,
                            connectionState = connectionState,
                            onOpenLogin = onOpenLogin,
                            onOpenConnectionDialog = {
                                onResetConnectionTest()
                                showConnectionDialog = true
                            },
                            onOpenUserReference = { showUserRefDialog = true },
                            onRunProofCheck = onRunProofCheck
                        )
                    }

                    items(menus, key = { it.id }) { item ->
                        DashboardTile(item = item)
                    }
                }
            }
        )
    }

    // Dialog Profil & Kata Sandi
    if (showUserRefDialog && session.isLoggedIn) {
        UserReferenceDialog(
            session = session,
            connectionState = connectionState,
            onOpenChangePassword = {
                showUserRefDialog = false
                onResetChangePassword()
                showChangePasswordDialog = true
            },
            onDismiss = { showUserRefDialog = false }
        )
    }

    // Dialog Ganti Kata Sandi
    if (showChangePasswordDialog && session.isLoggedIn) {
        ChangePasswordDialog(
            accountLabel = session.userName.ifBlank { session.nama },
            state = changePasswordState,
            onSubmit = onChangePassword,
            onDismiss = {
                onResetChangePassword()
                showChangePasswordDialog = false
            }
        )
    }

    // Dialog Popup Pesan Pembuktian Live MySQL (`produksi.kayu_log`)
    if (showProofDialog && session.isLoggedIn) {
        TimberProofMessageDialog(
            session = session,
            proofState = timberProofState,
            onRetry = onRunProofCheck,
            onDismiss = onDismissProofDialog
        )
    }

    // Dialog Popup Pengaturan Koneksi Server (Lokal PC / Server Online)
    if (showConnectionDialog) {
        ConnectionConfigDialog(
            config = config,
            testState = connectionTestState,
            onResetTest = onResetConnectionTest,
            onTest = onTestServerConnection,
            onDiscoverLocal = onDiscoverLocalServer,
            onConnect = { host, portText, useCustom ->
                onConnectServer(host, portText, useCustom) {
                    onResetConnectionTest()
                    showConnectionDialog = false
                }
            },
            onDismiss = {
                onResetConnectionTest()
                showConnectionDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DashboardHeroCard(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onOpenLogin: () -> Unit,
    onOpenConnectionDialog: () -> Unit,
    onOpenUserReference: () -> Unit,
    onRunProofCheck: () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 176.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_timber_hero),
                contentDescription = "Gudang Kayu PT Pijar Sukma",
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color.Black.copy(alpha = 0.25f),
                                Color.Black.copy(alpha = 0.84f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 176.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.Bottom
            ) {
                Text(
                    text = "PT Pijar Sukma",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(0xFFD6EADF)
                )
                Text(
                    text = if (session.isLoggedIn) {
                        "Selamat bertugas, ${session.nama}"
                    } else {
                        "Silakan Masuk Terlebih Dahulu"
                    },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = connectionState.detailMessage,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.85f)
                )

                Spacer(modifier = Modifier.height(12.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!session.isLoggedIn) {
                        Button(
                            onClick = onOpenLogin,
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("login_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Login,
                                contentDescription = "Masuk"
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Masuk")
                        }
                        OutlinedButton(
                            onClick = onOpenConnectionDialog,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.75f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.35f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("connection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lan,
                                contentDescription = "Pengaturan Koneksi",
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Koneksi", color = Color.White)
                        }
                    } else {
                        Button(
                            onClick = onRunProofCheck,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF287D56),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("proof_query_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FactCheck,
                                contentDescription = "Ringkasan Stok Kayu"
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Stok Kayu Log")
                        }
                        OutlinedButton(
                            onClick = onOpenUserReference,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.35f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("user_reference_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Badge,
                                contentDescription = "Profil Pengguna",
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Profil & Sandi", color = Color.White)
                        }
                        OutlinedButton(
                            onClick = onOpenConnectionDialog,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.72f)),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Black.copy(alpha = 0.35f),
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("connection_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Lan,
                                contentDescription = "Pengaturan Koneksi",
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Koneksi", color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UserReferenceDialog(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onOpenChangePassword: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profil Pengguna") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Informasi akun Anda dari pusat data perusahaan:",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.textSecondary
                )
                HorizontalDivider()
                UserRefRow("Nama Pengguna", session.userName.ifBlank { "-" })
                UserRefRow("Nama Lengkap", session.nama)
                UserRefRow("NIK", session.nik.ifBlank { "-" })
                UserRefRow("Status Jaringan", connectionState.detailMessage)
                HorizontalDivider()
                Text("Hak Akses:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    PermissionBadge("Admin", session.permAdmin)
                    PermissionBadge("Penerimaan", session.permPenerimaan)
                    PermissionBadge("Penjualan", session.permPenjualan)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(
                    onClick = onOpenChangePassword,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("open_change_password_button")
                ) {
                    Icon(Icons.Rounded.Key, contentDescription = "Ganti Kata Sandi")
                    Spacer(Modifier.width(8.dp))
                    Text("Ganti Kata Sandi")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

@Composable
private fun UserRefRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = LocalKayuColors.current.textSecondary)
        Text(value, style = TabularNumberStyle.copy(fontWeight = FontWeight.SemiBold))
    }
}

@Composable
private fun PermissionBadge(label: String, active: Boolean) {
    val ext = LocalKayuColors.current
    val color = if (active) ext.systemGreen else ext.textSecondary
    Surface(
        color = color.copy(alpha = 0.14f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = if (active) "$label: Aktif" else "$label: Tidak",
            style = MaterialTheme.typography.labelSmall,
            color = color,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ChangePasswordDialog(
    accountLabel: String,
    state: ChangePasswordUiState,
    onSubmit: (String, String, String) -> Unit,
    onDismiss: () -> Unit
) {
    var oldPwd by remember { mutableStateOf("") }
    var newPwd by remember { mutableStateOf("") }
    var confirmPwd by remember { mutableStateOf("") }
    var showOld by remember { mutableStateOf(false) }
    var showNew by remember { mutableStateOf(false) }

    val isLoading = state is ChangePasswordUiState.Loading

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ganti Kata Sandi") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Akun: $accountLabel • Kata sandi langsung diperbarui di server perusahaan.",
                    style = MaterialTheme.typography.labelMedium,
                    color = LocalKayuColors.current.textSecondary
                )
                OutlinedTextField(
                    value = oldPwd,
                    onValueChange = { oldPwd = it },
                    label = { Text("Kata Sandi Lama") },
                    visualTransformation = if (showOld) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showOld = !showOld }) {
                            Icon(
                                if (showOld) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Lihat kata sandi lama"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("old_password_input")
                )
                OutlinedTextField(
                    value = newPwd,
                    onValueChange = { newPwd = it },
                    label = { Text("Kata Sandi Baru") },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showNew = !showNew }) {
                            Icon(
                                if (showNew) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = "Lihat kata sandi baru"
                            )
                        }
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("new_password_input")
                )
                OutlinedTextField(
                    value = confirmPwd,
                    onValueChange = { confirmPwd = it },
                    label = { Text("Konfirmasi Kata Sandi Baru") },
                    visualTransformation = if (showNew) VisualTransformation.None else PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("confirm_password_input")
                )
                when (state) {
                    is ChangePasswordUiState.Loading -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Menyimpan kata sandi baru...", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                    is ChangePasswordUiState.Error -> {
                        Text(state.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    }
                    is ChangePasswordUiState.Success -> {
                        Text(state.message, color = LocalKayuColors.current.systemGreen, style = MaterialTheme.typography.bodyMedium)
                    }
                    ChangePasswordUiState.Idle -> Unit
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSubmit(oldPwd, newPwd, confirmPwd) },
                enabled = !isLoading,
                modifier = Modifier.testTag("submit_change_password_button")
            ) {
                Text("Simpan Kata Sandi")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Tutup") }
        }
    )
}

/**
 * Dialog popup pengaturan koneksi database (Lokal PC atau Server Online)
 * dengan input No IP Server, Port Server, tombol Test (menjalankan uji SELECT 1),
 * dan tombol Connect (aktif hanya setelah uji koneksi berhasil).
 */
@Composable
private fun ConnectionConfigDialog(
    config: SessionAndConfigEntity,
    testState: ConnectionTestUiState,
    onResetTest: () -> Unit,
    onTest: (String, String, Boolean) -> Unit,
    onDiscoverLocal: (String, String) -> Unit,
    onConnect: (String, String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    var useCustomServer by remember { mutableStateOf(config.useCustomServer) }
    var hostText by remember {
        mutableStateOf(
            if (config.useCustomServer) {
                config.customServerHost.ifBlank { DatabaseHelpers.DEFAULT_LOCAL_PC_HOST }
            } else {
                DatabaseHelpers.ONLINE_WAN_HOST
            }
        )
    }
    var portText by remember {
        mutableStateOf(
            if (config.useCustomServer) {
                config.customServerPort.takeIf { it in 1..65535 }?.toString()
                    ?: DatabaseHelpers.DEFAULT_LOCAL_PC_PORT.toString()
            } else {
                DatabaseHelpers.ONLINE_WAN_PORT.toString()
            }
        )
    }

    LaunchedEffect(testState) {
        if (testState is ConnectionTestUiState.Success) {
            hostText = testState.host
            portText = testState.port.toString()
            useCustomServer = testState.useCustomServer
        }
    }

    val cleanHost = hostText.trim()
    val parsedPort = portText.trim().toIntOrNull()
    val isBusy = testState is ConnectionTestUiState.Testing ||
        testState is ConnectionTestUiState.Discovering ||
        testState is ConnectionTestUiState.Connecting
    val isTestPassed = testState is ConnectionTestUiState.Success &&
        testState.host == cleanHost &&
        testState.port == parsedPort &&
        testState.useCustomServer == useCustomServer

    AlertDialog(
        onDismissRequest = { if (!isBusy) onDismiss() },
        title = {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Lan,
                        contentDescription = "Pengaturan Koneksi",
                        tint = ext.systemGreen
                    )
                    Text("Koneksi Server")
                }
                IconButton(
                    onClick = onDismiss,
                    enabled = !isBusy,
                    modifier = Modifier.testTag("connection_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Tutup"
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Pilih tujuan server database (Server Online atau Lokal PC):",
                    style = MaterialTheme.typography.labelMedium,
                    color = ext.textSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = !useCustomServer,
                        onClick = {
                            useCustomServer = false
                            hostText = DatabaseHelpers.ONLINE_WAN_HOST
                            portText = DatabaseHelpers.ONLINE_WAN_PORT.toString()
                            onResetTest()
                        },
                        label = { Text("Server Online") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Public,
                                contentDescription = "Server Online",
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connection_mode_online")
                    )
                    FilterChip(
                        selected = useCustomServer,
                        onClick = {
                            useCustomServer = true
                            hostText = config.customServerHost.ifBlank { DatabaseHelpers.DEFAULT_LOCAL_PC_HOST }
                            portText = config.customServerPort.takeIf { it in 1..65535 }?.toString()
                                ?: DatabaseHelpers.DEFAULT_LOCAL_PC_PORT.toString()
                            onResetTest()
                        },
                        label = { Text("Lokal PC") },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.Lan,
                                contentDescription = "Server Lokal PC",
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("connection_mode_local")
                    )
                }

                OutlinedTextField(
                    value = hostText,
                    onValueChange = { input ->
                        hostText = input
                        useCustomServer = input.trim() != DatabaseHelpers.ONLINE_WAN_HOST ||
                            portText.trim() != DatabaseHelpers.ONLINE_WAN_PORT.toString()
                        onResetTest()
                    },
                    label = { Text("No IP Server") },
                    placeholder = { Text(DatabaseHelpers.DEFAULT_LOCAL_PC_HOST) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connection_ip_input")
                )

                OutlinedTextField(
                    value = portText,
                    onValueChange = { input ->
                        val digits = input.filter { it.isDigit() }
                        portText = digits
                        useCustomServer = hostText.trim() != DatabaseHelpers.ONLINE_WAN_HOST ||
                            digits != DatabaseHelpers.ONLINE_WAN_PORT.toString()
                        onResetTest()
                    },
                    label = { Text("Port Server") },
                    placeholder = { Text(DatabaseHelpers.DEFAULT_LOCAL_PC_PORT.toString()) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("connection_port_input")
                )

                when (testState) {
                    ConnectionTestUiState.Idle -> {
                        Text(
                            text = "Klik Test terlebih dahulu. Jika berhasil, tombol Connect akan aktif.",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textSecondary
                        )
                    }
                    ConnectionTestUiState.Testing -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = if (!useCustomServer) {
                                    "Menjalankan knocking 7000→8000→9000 & menguji $cleanHost:$portText..."
                                } else {
                                    "Menguji koneksi ke $cleanHost:$portText..."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    ConnectionTestUiState.Discovering -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Melacak server MySQL lokal pada LAN & emulator (10.0.2.2)...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    ConnectionTestUiState.Connecting -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.testTag("connection_syncing_status")
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Menghubungkan ke server & memperbarui database lokal...",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    is ConnectionTestUiState.Success -> {
                        Surface(
                            color = ext.systemGreen.copy(alpha = 0.14f),
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                                .testTag("connection_test_status")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Koneksi Berhasil",
                                    tint = ext.systemGreen
                                )
                                Column {
                                    Text(
                                        text = testState.message,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = ext.systemGreen
                                    )
                                    if (testState.detail.isNotBlank()) {
                                        Text(
                                            text = testState.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                    is ConnectionTestUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier
                                .fillMaxWidth()
                                .semantics(mergeDescendants = true) {}
                                .testTag("connection_test_status")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ErrorOutline,
                                    contentDescription = "Koneksi Gagal",
                                    tint = MaterialTheme.colorScheme.onErrorContainer
                                )
                                Column {
                                    Text(
                                        text = testState.message,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onErrorContainer
                                    )
                                    if (testState.detail.isNotBlank()) {
                                        Text(
                                            text = testState.detail,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                if (useCustomServer) {
                    OutlinedButton(
                        onClick = { onDiscoverLocal(cleanHost, portText.trim()) },
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("connection_discover_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = "Lacak Server Lokal",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Lacak Server Lokal / Emulator")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConnect(cleanHost, portText.trim(), useCustomServer) },
                enabled = isTestPassed && !isBusy,
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("connection_connect_button")
            ) {
                Text("Connect")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = { onTest(cleanHost, portText.trim(), useCustomServer) },
                enabled = !isBusy && cleanHost.isNotBlank() && portText.isNotBlank(),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("connection_test_button")
            ) {
                Text("Test")
            }
        }
    )
}

/**
 * Dialog popup ringkasan stok kayu log terkini langsung dari server pusat data
 * (menampilkan 3 informasi per jenis kayu: Jenis Kayu, Jumlah Batang, Total Volume m3).
 */
@Composable
private fun TimberProofMessageDialog(
    session: ActiveUserSession,
    proofState: TimberProofUiState,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val ext = LocalKayuColors.current
    val isLoading = proofState is TimberProofUiState.Loading

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.FactCheck,
                    contentDescription = "Ringkasan Kayu Log",
                    tint = ext.systemGreen
                )
                Text("Ringkasan Kayu Log")
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 120.dp, max = 380.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Petugas: ${session.nama}",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Ringkasan stok kayu terkini dari pusat data perusahaan",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.textSecondary
                        )
                    }
                }

                when (proofState) {
                    TimberProofUiState.Idle, TimberProofUiState.Loading -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text(
                                text = "Memuat ringkasan data kayu dari server...",
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    is TimberProofUiState.Error -> {
                        Surface(
                            color = MaterialTheme.colorScheme.errorContainer,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = "Gagal Memuat Data (${proofState.routeDetail})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = proofState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                        }
                    }

                    is TimberProofUiState.Success -> {
                        val report = proofState.report
                        val totalBatang = report.rows.sumOf { it.jml }
                        val totalCbm = report.rows.sumOf { it.cbm }

                        Text(
                            text = "Data terkini berhasil dimuat (${report.queriedAt}). Tercatat ${report.rows.size} jenis kayu log:",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        if (report.rows.isEmpty()) {
                            Text(
                                text = "Belum ada data kayu log yang tercatat.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary
                            )
                        } else {
                            report.rows.forEachIndexed { index, row ->
                                Surface(
                                    color = MaterialTheme.colorScheme.surface,
                                    shape = MaterialTheme.shapes.small,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .border(
                                            1.dp,
                                            ext.hairlineDivider.copy(alpha = 0.7f),
                                            MaterialTheme.shapes.small
                                        )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Text(
                                            text = "${index + 1}. Jenis Kayu: ${row.kayu}",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ext.systemGreen
                                        )
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Jumlah Batang",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ext.textSecondary
                                            )
                                            Text(
                                                text = "${AppHelpers.formatIntId(row.jml)} btg",
                                                style = TabularNumberStyle.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "Total Volume",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = ext.textSecondary
                                            )
                                            Text(
                                                text = "${AppHelpers.formatDecimalId(row.cbm, 2)} m³",
                                                style = TabularNumberStyle.copy(fontWeight = FontWeight.SemiBold)
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Total (${report.rows.size} jenis)",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${AppHelpers.formatIntId(totalBatang)} btg • ${AppHelpers.formatDecimalId(totalCbm, 2)} m³",
                                    style = TabularNumberStyle.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onRetry,
                enabled = !isLoading,
                modifier = Modifier.testTag("proof_retry_button")
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Muat Ulang", modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Muat Ulang")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("proof_close_button")
            ) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun DashboardTile(item: DashboardMenuItem) {
    val ext = LocalKayuColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.medium,
        tonalElevation = if (item.enabled) 1.dp else 0.dp,
        modifier = Modifier
            .fillMaxWidth()
            .height(114.dp)
            .alpha(if (item.enabled) 1f else 0.48f)
            .border(
                1.dp,
                ext.hairlineDivider.copy(alpha = if (item.enabled) 0.75f else 0.35f),
                MaterialTheme.shapes.medium
            )
            .clip(MaterialTheme.shapes.medium)
            .clickable(enabled = item.enabled, onClick = item.onClick)
            .testTag(item.testTag)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(item.accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.title,
                    tint = item.accentColor,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (item.enabled) item.subtitle else "Login diperlukan",
                    style = MaterialTheme.typography.labelSmall,
                    color = ext.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Dashboard Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun DashboardScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        DashboardScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Santoso",
                nik = "12345",
                permPenerimaan = true,
                permPenjualan = true,
                permAdmin = true
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                detailMessage = "Terkoneksi (LAN)"
            ),
            changePasswordState = ChangePasswordUiState.Idle,
            timberProofState = TimberProofUiState.Idle,
            showProofDialog = false,
            onOpenLogin = {},
            onLogout = {},
            onRefreshConnection = {},
            onRunProofCheck = {},
            onDismissProofDialog = {},
            onChangePassword = { _, _, _ -> },
            onResetChangePassword = {},
            onOpenPenerimaan = { _, _ -> },
            onOpenTeli = {},
            onOpenPapanList = {},
            onOpenOvenList = {},
            onOpenGalaranList = {},
            onOpenPenjualan = { _, _ -> },
            onOpenSettings = {},
            onOpenAiChat = {},
            onOpenAiImageStudio = {}
        )
    }
}

