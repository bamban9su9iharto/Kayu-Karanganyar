package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.repository.ActiveUserSession
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.KayuTopBar
import com.example.ui.theme.LocalKayuColors
import com.example.ui.viewmodel.AiViewModel
import com.example.ui.viewmodel.ChatMessageItem

/**
 * Layar Asisten AI Kayu Karanganyar berbasis Firebase AI Logic (`gemini-3.8-flash`):
 * - Mendukung percakapan multi-turn dengan riwayat pesan
 * - Streaming respons real-time
 * - Toggle Pencarian Google (Google Search Grounding) lengkap dengan tampilan kueri & sumber tautan
 */
@Composable
fun AiChatScreen(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit,
    aiViewModel: AiViewModel? = if (LocalInspectionMode.current) null else viewModel()
) {
    BackHandler { onHomeClick() }

    if (aiViewModel == null) {
        AiChatContent(
            session = session,
            connectionState = connectionState,
            messages = listOf(
                ChatMessageItem(
                    id = 1L,
                    isUser = true,
                    text = "Berapa kubikasi CBM kayu log diameter 24 cm panjang 260 cm?"
                ),
                ChatMessageItem(
                    id = 2L,
                    isUser = false,
                    text = "Dengan rumus resmi pabrik (0,7854 × D² × P / 1.000.000), volumenya adalah 0,118 m³."
                )
            ),
            isSending = false,
            searchEnabled = true,
            chatError = null,
            onToggleSearch = {},
            onSendMessage = {},
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )
        return
    }

    val messages by aiViewModel.chatMessages.collectAsStateWithLifecycle()
    val isSending by aiViewModel.isChatSending.collectAsStateWithLifecycle()
    val searchEnabled by aiViewModel.enableSearchGrounding.collectAsStateWithLifecycle()
    val chatError by aiViewModel.chatError.collectAsStateWithLifecycle()

    AiChatContent(
        session = session,
        connectionState = connectionState,
        messages = messages,
        isSending = isSending,
        searchEnabled = searchEnabled,
        chatError = chatError,
        onToggleSearch = aiViewModel::toggleSearchGrounding,
        onSendMessage = aiViewModel::sendChatMessage,
        onHomeClick = onHomeClick,
        onLogoutClick = onLogoutClick
    )
}

@Composable
private fun AiChatContent(
    session: ActiveUserSession,
    connectionState: DatabaseHelpers.ConnectionProbeResult,
    messages: List<ChatMessageItem>,
    isSending: Boolean,
    searchEnabled: Boolean,
    chatError: String?,
    onToggleSearch: (Boolean) -> Unit,
    onSendMessage: (String) -> Unit,
    onHomeClick: () -> Unit,
    onLogoutClick: () -> Unit
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val ext = LocalKayuColors.current

    LaunchedEffect(messages.size, messages.lastOrNull()?.text?.length) {
        if (messages.isNotEmpty()) {
            listState.animateScrollToItem(messages.lastIndex)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        KayuTopBar(
            title = "Asisten AI Kayu",
            subtitle = "Gemini Multi-Turn • Pencarian Google",
            showHomeButton = true,
            isLoggedIn = session.isLoggedIn,
            connectionState = connectionState,
            onHomeClick = onHomeClick,
            onLogoutClick = onLogoutClick
        )

        // Bar toggle Google Search Grounding
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = searchEnabled,
                    onClick = { onToggleSearch(!searchEnabled) },
                    leadingIcon = {
                        Icon(
                            Icons.Rounded.Public,
                            contentDescription = "Google Search Grounding",
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    label = {
                        Text(
                            if (searchEnabled) "Google Search Grounding: Aktif"
                            else "Google Search Grounding: Nonaktif"
                        )
                    },
                    modifier = Modifier.testTag("toggle_google_search_chip")
                )
            }
        }

        // Thread percakapan
        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(messages, key = { it.id }) { msg ->
                ChatBubble(msg = msg)
            }
        }

        if (!chatError.isNullOrBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                Text(
                    text = chatError!!,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(10.dp)
                )
            }
        }

        // Kotak input pesan
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp,
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("Tanya tentang kayu, CBM, atau harga pasar...") },
                    maxLines = 3,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("ai_chat_input")
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        val toSend = inputText
                        inputText = ""
                        onSendMessage(toSend)
                    },
                    enabled = !isSending && inputText.isNotBlank(),
                    modifier = Modifier
                        .size(48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            if (inputText.isNotBlank() && !isSending) MaterialTheme.colorScheme.primary
                            else ext.hairlineDivider.copy(alpha = 0.4f)
                        )
                        .testTag("ai_chat_send_button")
                ) {
                    if (isSending) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim pesan",
                            tint = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChatBubble(msg: ChatMessageItem) {
    val context = LocalContext.current
    val ext = LocalKayuColors.current

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.isUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            color = if (msg.isUser) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 1.dp,
            modifier = Modifier
                .widthIn(max = 560.dp)
                .border(
                    1.dp,
                    if (msg.isUser) MaterialTheme.colorScheme.primary else ext.hairlineDivider.copy(alpha = 0.6f),
                    RoundedCornerShape(16.dp)
                )
        ) {
            Column(modifier = Modifier.padding(12.dp)) {
                Text(
                    text = msg.text.ifBlank { if (msg.isStreaming) "Mengetik..." else "" },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (msg.isUser) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                )

                if (msg.searchQueries.isNotEmpty() || msg.sources.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    if (msg.searchQueries.isNotEmpty()) {
                        Text(
                            text = "Pencarian Google: ${msg.searchQueries.joinToString(" • ")}",
                            style = MaterialTheme.typography.labelSmall,
                            color = ext.systemBlue,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                    }
                    if (msg.sources.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            msg.sources.forEach { src ->
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(ext.systemBlue.copy(alpha = 0.12f))
                                        .clickable {
                                            runCatching {
                                                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(src.uri)))
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = src.title,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = ext.systemBlue
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Icon(
                                        Icons.Rounded.OpenInNew,
                                        contentDescription = "Buka sumber",
                                        tint = ext.systemBlue,
                                        modifier = Modifier.size(12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@androidx.compose.ui.tooling.preview.Preview(
    name = "Preview AI Chat Screen",
    showBackground = true,
    showSystemUi = true
)
@Composable
private fun AiChatScreenPreview() {
    com.example.ui.theme.KayuKaranganyarTheme {
        AiChatScreen(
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

