package com.example.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Palet warna terinspirasi Apple macOS / iPadOS / iOS (Light & Dark Mode).
 * Dirancang agar kontras teks, latar, dan garis pemisah selalu terbaca jelas
 * di semua kondisi pencahayaan dan rotasi layar.
 */
object AppleColors {
    // Aksen utama sistem Apple & identitas kayu PT Pijar Sukma
    val ForestPrimaryLight = Color(0xFF193B2A)
    val ForestPrimaryDark = Color(0xFF4CD48B)
    val SystemBlueLight = Color(0xFF007AFF)
    val SystemBlueDark = Color(0xFF0A84FF)
    val SystemGreenLight = Color(0xFF28CD41)
    val SystemGreenDark = Color(0xFF30D158)
    val SystemOrangeLight = Color(0xFFFF9500)
    val SystemOrangeDark = Color(0xFFFF9F0A)
    val SystemRedLight = Color(0xFFFF3B30)
    val SystemRedDark = Color(0xFFFF453A)
    val SystemTealLight = Color(0xFF00879E)
    val SystemTealDark = Color(0xFF40C8E0)
    val TeakAmberLight = Color(0xFFB36B1E)
    val TeakAmberDark = Color(0xFFE69D45)

    // Permukaan Light Mode (iOS / macOS Grouped Style)
    val LightBackground = Color(0xFFF2F2F7)
    val LightSurface = Color(0xFFFFFFFF)
    val LightSurfaceVariant = Color(0xFFE5E5EA)
    val LightTextPrimary = Color(0xFF1C1C1E)
    val LightTextSecondary = Color(0xFF636366)
    val LightDivider = Color(0xFFD1D1D6)
    val LightZebraEven = Color(0xFFFFFFFF)
    val LightZebraOdd = Color(0xFFF7F7FA)

    // Permukaan Dark Mode (macOS Dark Elevated Style)
    val DarkBackground = Color(0xFF000000)
    val DarkSurface = Color(0xFF1C1C1E)
    val DarkSurfaceVariant = Color(0xFF2C2C2E)
    val DarkTextPrimary = Color(0xFFF5F5F7)
    val DarkTextSecondary = Color(0xFFAEAEB2)
    val DarkDivider = Color(0xFF38383A)
    val DarkZebraEven = Color(0xFF1C1C1E)
    val DarkZebraOdd = Color(0xFF242426)
}
