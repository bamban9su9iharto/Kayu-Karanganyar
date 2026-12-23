package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.ui.theme.LocalKayuColors
import com.example.ui.theme.TabularNumberStyle

/**
 * Komponen bersama untuk Hierarchical Adaptive Split-Grid (HAS-Grid).
 * Implementasi spesifik modul berada di file terpisah:
 * - Penerimaan Kayu Log -> `HasGridPenerimaan.kt`
 * - Penjualan Kayu Log  -> `HasGridPenjualan.kt`
 * - Penerimaan Galaran  -> `HasGalaranGrid.kt`
 * - Penerimaan Papan    -> `HasPapanGrid.kt`
 */
@Composable
fun HasGridTitleBanner(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
            )
        }
    }
}

@Composable
fun HasGridWeekHeader(
    weekNumber: Int,
    rightSummary: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ext.groupHeaderBg)
            .border(1.dp, ext.hairlineDivider, RoundedCornerShape(10.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "WEEK ${weekNumber.toString().padStart(2, '0')}",
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = rightSummary,
            style = TabularNumberStyle.copy(fontSize = MaterialTheme.typography.labelMedium.fontSize),
            color = MaterialTheme.colorScheme.primary
        )
    }
}

@Composable
fun HasGridEmptyCard(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    val ext = LocalKayuColors.current
    AppleSectionCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = ext.textSecondary
            )
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview HAS Grid Components",
    showBackground = true
)
@Composable
private fun HasGridComponentPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            HasGridTitleBanner(
                title = "DAFTAR PENERIMAAN KAYU DESEMBER 2026",
                subtitle = "12 Nota • 48 Pcs • 18,45 m³"
            )
            HasGridWeekHeader(
                weekNumber = 51,
                rightSummary = "4 Nota • 6,20 m³"
            )
            HasGridEmptyCard(
                title = "Belum Ada Data",
                subtitle = "Tekan tombol + untuk menambahkan transaksi baru."
            )
        }
    }
}

