package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lan
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.PopupProperties
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.theme.LocalKayuColors

/**
 * Top Bar fullscreen menyatu dengan status bar perangkat (edge-to-edge).
 * Selalu menampilkan tombol Home di layar selain Dashboard & Login,
 * status koneksi LAN/WAN/Offline, dan ikon kecil Logout di pojok kanan atas saat session-on.
 */
@Composable
fun KayuTopBar(
    title: String,
    subtitle: String? = null,
    showHomeButton: Boolean,
    isLoggedIn: Boolean,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    onConnectionClick: () -> Unit = {}
) {
    val ext = LocalKayuColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (showHomeButton) {
                        IconButton(
                            onClick = onHomeClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("home_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Home,
                                contentDescription = "Kembali ke Dashboard",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = ext.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    ConnectionPill(
                        connectionState = connectionState,
                        onClick = onConnectionClick
                    )
                    if (isLoggedIn) {
                        Spacer(modifier = Modifier.width(6.dp))
                        IconButton(
                            onClick = onLogoutClick,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("logout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Logout,
                                contentDescription = "Logout sesi",
                                tint = ext.systemRed
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Pil indikator jaringan pintar (LAN Pabrik, WAN Knock 8 Jam, atau Offline SQLite).
 */
@Composable
fun ConnectionPill(
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onClick: () -> Unit
) {
    val ext = LocalKayuColors.current
    val (bg, fg, icon, label) = when (connectionState.routeMode) {
        DatabaseHelpers.NetworkRouteMode.LAN_DIRECT -> Quad(
            ext.systemGreen.copy(alpha = 0.14f),
            ext.systemGreen,
            Icons.Rounded.Lan,
            "Jaringan Kantor"
        )
        DatabaseHelpers.NetworkRouteMode.WAN_KNOCKED -> Quad(
            ext.systemBlue.copy(alpha = 0.14f),
            ext.systemBlue,
            Icons.Rounded.Public,
            "Terhubung"
        )
        DatabaseHelpers.NetworkRouteMode.OFFLINE -> Quad(
            ext.systemOrange.copy(alpha = 0.16f),
            ext.systemOrange,
            Icons.Rounded.CloudOff,
            "Offline"
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.35f), RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
            .testTag("connection_pill")
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = fg,
            modifier = Modifier.size(15.dp)
        )
        Spacer(modifier = Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            maxLines = 1
        )
    }
}

/**
 * Lencana status audit nota:
 * - SYNCED_LOCKED -> Hijau + Gembok Terkunci (tidak bisa diedit/dihapus)
 * - READY_TO_SYNC -> Biru (siap kirim ke MySQL, masih bisa diedit)
 * - LOCAL_DRAFT   -> Oranye (isian * belum lengkap, lokal SQLite saja)
 */
@Composable
fun NotaSyncBadge(status: SyncStatus, modifier: Modifier = Modifier) {
    val ext = LocalKayuColors.current
    val (bg, fg, icon, text) = when (status) {
        SyncStatus.SYNCED_LOCKED -> Quad(
            ext.systemGreen.copy(alpha = 0.15f),
            ext.systemGreen,
            Icons.Rounded.Lock,
            "Terkunci"
        )
        SyncStatus.READY_TO_SYNC -> Quad(
            ext.systemBlue.copy(alpha = 0.15f),
            ext.systemBlue,
            Icons.Rounded.CloudDone,
            "Siap Kirim"
        )
        SyncStatus.LOCAL_DRAFT -> Quad(
            ext.systemOrange.copy(alpha = 0.16f),
            ext.systemOrange,
            Icons.Rounded.LockOpen,
            "Draf"
        )
    }

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = text,
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold
        )
    }
}

/**
 * Kartu bergaya Apple macOS / iPadOS dengan sudut membulat lembut dan garis tepi tipis.
 */
@Composable
fun AppleSectionCard(
    modifier: Modifier = Modifier,
    title: String? = null,
    content: @Composable () -> Unit
) {
    val ext = LocalKayuColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        if (!title.isNullOrBlank()) {
            Text(
                text = title.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = ext.textSecondary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 6.dp, bottom = 6.dp)
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.surface,
            shape = MaterialTheme.shapes.medium,
            tonalElevation = 1.dp,
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ext.hairlineDivider.copy(alpha = 0.5f), MaterialTheme.shapes.medium)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}

/**
 * Label field dengan indikator bintang (*) merah untuk kolom wajib setor ke MySQL.
 */
@Composable
fun RequiredFieldLabel(label: String, isRequired: Boolean = true) {
    val ext = LocalKayuColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (isRequired) {
            Text(
                text = "* ",
                style = MaterialTheme.typography.labelMedium,
                color = ext.systemRed,
                fontWeight = FontWeight.Bold
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
fun StatusDot(color: Color, sizeDp: Int = 8) {
    Box(
        modifier = Modifier
            .size(sizeDp.dp)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * ComboBox filter periode Bulan + Tahun (`produksi.sepekan`) yang digunakan bersama
 * pada Daftar Penerimaan (`PenerimaanListScreen`) dan Daftar Penjualan (`PenjualanListScreen`).
 */
@Composable
fun SepekanPeriodComboBox(
    selectedPeriod: SepekanPeriodEntity?,
    periods: List<SepekanPeriodEntity>,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    onSelectPeriod: (SepekanPeriodEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val canExpand = periods.isNotEmpty()
    LaunchedEffect(canExpand, expanded) {
        if (!canExpand && expanded) {
            onExpandedChange(false)
        }
    }

    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { if (canExpand) onExpandedChange(true) },
            enabled = canExpand,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("period_combobox")
        ) {
            Text(
                text = selectedPeriod?.wulan ?: if (canExpand) "Pilih Bulan + Tahun" else "Belum ada periode",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ArrowDropDown, contentDescription = "Pilih periode")
        }
        DropdownMenu(
            expanded = expanded && canExpand,
            onDismissRequest = { onExpandedChange(false) },
            properties = PopupProperties(
                focusable = true,
                dismissOnBackPress = true,
                dismissOnClickOutside = true
            ),
            modifier = Modifier.heightIn(max = 360.dp)
        ) {
            periods.forEach { period ->
                DropdownMenuItem(
                    text = { Text("${period.wulan} (${period.tglAwal} .. ${period.tglAkhir})") },
                    onClick = {
                        onExpandedChange(false)
                        onSelectPeriod(period)
                    }
                )
            }
        }
    }
}

private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview Common UI Components",
    showBackground = true
)
@Composable
private fun CommonUiPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        Column(modifier = Modifier.padding(12.dp)) {
            KayuTopBar(
                title = "Kayu Karanganyar",
                subtitle = "Budi Teli • NIK TL01",
                showHomeButton = true,
                isLoggedIn = true,
                connectionState = DatabaseHelpers.ConnectionProbeResult(
                    routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                    detailMessage = "Jaringan Kantor"
                ),
                onHomeClick = {},
                onLogoutClick = {}
            )
            Spacer(modifier = Modifier.height(10.dp))
            AppleSectionCard(title = "Contoh Kartu") {
                RequiredFieldLabel("Supplier (*)")
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    NotaSyncBadge(status = SyncStatus.SYNCED_LOCKED)
                    NotaSyncBadge(status = SyncStatus.READY_TO_SYNC)
                    NotaSyncBadge(status = SyncStatus.LOCAL_DRAFT)
                }
            }
        }
    }
}

