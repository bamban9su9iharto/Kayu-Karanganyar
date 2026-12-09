package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.SupportedAspectRatio
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.AppleSectionCard
import com.example.ui.components.KayuTopBar
import com.example.ui.theme.LocalKayuColors
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.ImageGenUiState

/**
 * Layar Studio Visual AI berbasis Firebase AI Logic (`gemini-nano-banana-2.1` / `gemini-3-pro-image`)
 * dengan kontrol penuh pilihan Aspect Ratio: 1:1, 2:3, 3:2, 3:4, 4:3, 9:16, 16:9, dan 21:9.
 */
@Composable
fun AiImageStudioScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    aiViewModel: AiViewModel? = if (LocalInspectionMode.current) null else viewModel()
) {
    BackHandler { onHomeClick() }

    if (aiViewModel == null) {
        AiImageStudioContent(
            session = session,
            connectionState = connectionState,
            imageUiState = ImageGenUiState.Idle,
            selectedRatio = SupportedAspectRatio.RATIO_16_9,
            useStudioPro = false,
            onSelectRatio = {},
            onToggleStudioPro = {},
            onGenerateImage = {},
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )
        return
    }

    val imageUiState by aiViewModel.imageUiState.collectAsStateWithLifecycle()
    val selectedRatio by aiViewModel.selectedRatio.collectAsStateWithLifecycle()
    val useStudioPro by aiViewModel.useStudioPro.collectAsStateWithLifecycle()

    AiImageStudioContent(
        session = session,
        connectionState = connectionState,
        imageUiState = imageUiState,
        selectedRatio = selectedRatio,
        useStudioPro = useStudioPro,
        onSelectRatio = aiViewModel::selectAspectRatio,
        onToggleStudioPro = aiViewModel::toggleStudioPro,
        onGenerateImage = aiViewModel::generateImage,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiImageStudioContent(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    imageUiState: ImageGenUiState,
    selectedRatio: SupportedAspectRatio,
    useStudioPro: Boolean,
    onSelectRatio: (SupportedAspectRatio) -> Unit,
    onToggleStudioPro: (Boolean) -> Unit,
    onGenerateImage: (String) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    val ext = LocalKayuColors.current

    var promptText by rememberSaveable {
        mutableStateOf("Desain furnitur meja makan kayu jati minimalis modern bergaya interior Japandi dengan pencahayaan alami")
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Studio Visual AI",
            subtitle = "Generator Gambar Kayu & Desain • Kontrol Rasio Aspek",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            AppleSectionCard(title = "Pengaturan Prompt & Rasio Aspek") {
                OutlinedTextField(
                    value = promptText,
                    onValueChange = { promptText = it },
                    label = { Text("Deskripsi Gambar") },
                    minLines = 3,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("ai_image_prompt_input")
                )

                Spacer(modifier = Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Rounded.AspectRatio,
                        contentDescription = "Rasio Aspek",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Pilih Aspect Ratio:",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SupportedAspectRatio.entries.forEach { ratio ->
                        FilterChip(
                            selected = selectedRatio == ratio,
                            onClick = { onSelectRatio(ratio) },
                            label = { Text(ratio.label) },
                            modifier = Modifier.testTag("ratio_chip_${ratio.label.replace(':', '_')}")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "Metode Generasi Gambar:",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = !useStudioPro,
                            onClick = { onToggleStudioPro(false) },
                            label = { Text("Standar (Cepat)") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("mode_standar_chip")
                        )
                        FilterChip(
                            selected = useStudioPro,
                            onClick = { onToggleStudioPro(true) },
                            label = { Text("Studio Pro") },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("mode_pro_chip")
                        )
                    }
                    Text(
                        text = if (useStudioPro) {
                            "Model: gemini-3-pro-image (otomatis ke Standar bila kuota penuh)"
                        } else {
                            "Model Standar: gemini-nano-banana-2.1 (fallback gemini-3.1-flash-lite-image)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = ext.textSecondary
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = { onGenerateImage(promptText) },
                    enabled = imageUiState !is ImageGenUiState.Loading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("generate_image_button")
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Buat Gambar")
                    Spacer(Modifier.width(8.dp))
                    Text("Buat Gambar (${selectedRatio.label})")
                }
            }

            AppleSectionCard(title = "Hasil Gambar") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                        .border(1.dp, ext.hairlineDivider, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    when (val state = imageUiState) {
                        is ImageGenUiState.Idle -> {
                            Text(
                                text = "Pilih rasio aspek lalu tekan Buat Gambar (Metode Standar siap digunakan).",
                                style = MaterialTheme.typography.bodyMedium,
                                color = ext.textSecondary,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                        is ImageGenUiState.Loading -> {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Spacer(Modifier.height(10.dp))
                                Text(
                                    text = "Sedang menyintesis gambar (${selectedRatio.label})...",
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }
                        is ImageGenUiState.Success -> {
                            Column(modifier = Modifier.fillMaxSize()) {
                                Image(
                                    bitmap = state.bitmap.asImageBitmap(),
                                    contentDescription = "Gambar AI (${state.ratio.label})",
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                )
                                val modeNote = if (state.usedFallback) {
                                    "Model: ${state.modelUsed} (fallback otomatis)"
                                } else {
                                    "Model: ${state.modelUsed}"
                                }
                                Text(
                                    text = modeNote,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = ext.textSecondary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                        is ImageGenUiState.Error -> {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(16.dp)
                            ) {
                                Text(
                                    text = "Gagal: ${state.message}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview AI Image Studio Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun AiImageStudioScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        AiImageStudioScreen(
            session = ActiveUserSession(
                isLoggedIn = true,
                nama = "Budi Teli",
                nik = "TL01"
            ),
            connectionState = DatabaseHelpers.ConnectionProbeResult(
                routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                detailMessage = "Jaringan Kantor"
            ),
            onHomeClick = {},
            onLogoutClick = {}
        )
    }
}

