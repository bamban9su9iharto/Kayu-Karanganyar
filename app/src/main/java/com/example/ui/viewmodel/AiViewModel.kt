package com.example.ui.viewmodel

import android.graphics.Bitmap
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.repository.AiRepository
import com.example.data.repository.GroundingSourceItem
import com.example.data.repository.SupportedAspectRatio
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatMessageItem(
    val id: Long,
    val isUser: Boolean,
    val text: String,
    val isStreaming: Boolean = false,
    val searchQueries: List<String> = emptyList(),
    val sources: List<GroundingSourceItem> = emptyList()
)

sealed interface ImageGenUiState {
    data object Idle : ImageGenUiState
    data object Loading : ImageGenUiState
    data class Success(
        val bitmap: Bitmap,
        val ratio: SupportedAspectRatio,
        val prompt: String,
        val modelUsed: String = AiRepository.IMAGE_MODEL_STANDARD,
        val usedFallback: Boolean = false
    ) : ImageGenUiState
    data class Error(val message: String) : ImageGenUiState
}

/**
 * ViewModel untuk layanan AI Gemini (Chatbot Multi-Turn dengan Google Search Grounding
 * serta Studio Generator Gambar dengan pemilihan Aspect Ratio).
 */
class AiViewModel : ViewModel() {

    companion object {
        private const val TAG = "AiViewModel"
    }

    private val aiRepository = AiRepository()

    private val _chatMessages = MutableStateFlow(
        listOf(
            ChatMessageItem(
                id = 1L,
                isUser = false,
                text = "Halo! Saya Asisten Operasional PT Pijar Sukma. Tanyakan seputar klasifikasi kayu Bayur/Mahoni/Jati, kalkulasi kubikasi CBM, proses rebusan, atau aktifkan Pencarian Google untuk data pasar terkini."
            )
        )
    )
    val chatMessages: StateFlow<List<ChatMessageItem>> = _chatMessages.asStateFlow()

    private val _isChatSending = MutableStateFlow(false)
    val isChatSending: StateFlow<Boolean> = _isChatSending.asStateFlow()

    private val _enableSearchGrounding = MutableStateFlow(true)
    val enableSearchGrounding: StateFlow<Boolean> = _enableSearchGrounding.asStateFlow()

    private val _chatError = MutableStateFlow<String?>(null)
    val chatError: StateFlow<String?> = _chatError.asStateFlow()

    private val _imageUiState = MutableStateFlow<ImageGenUiState>(ImageGenUiState.Idle)
    val imageUiState: StateFlow<ImageGenUiState> = _imageUiState.asStateFlow()

    private val _selectedRatio = MutableStateFlow(SupportedAspectRatio.RATIO_16_9)
    val selectedRatio: StateFlow<SupportedAspectRatio> = _selectedRatio.asStateFlow()

    private val _useStudioPro = MutableStateFlow(false)
    val useStudioPro: StateFlow<Boolean> = _useStudioPro.asStateFlow()

    fun toggleSearchGrounding(enabled: Boolean) {
        _enableSearchGrounding.value = enabled
    }

    fun selectAspectRatio(ratio: SupportedAspectRatio) {
        _selectedRatio.value = ratio
    }

    fun toggleStudioPro(enabled: Boolean) {
        _useStudioPro.value = enabled
    }

    fun clearChatError() {
        _chatError.value = null
    }

    fun sendChatMessage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty() || _isChatSending.value) return

        val historySnapshot = _chatMessages.value
            .drop(1) // Lewati pesan sambutan awal agar riwayat tetap alami
            .filter { it.text.isNotBlank() && !it.isStreaming }
            .map { it.isUser to it.text }

        val userMsgId = System.currentTimeMillis()
        val botMsgId = userMsgId + 1L

        _chatMessages.update {
            it + ChatMessageItem(id = userMsgId, isUser = true, text = trimmed) +
                ChatMessageItem(id = botMsgId, isUser = false, text = "", isStreaming = true)
        }
        _isChatSending.value = true
        _chatError.value = null

        viewModelScope.launch {
            try {
                aiRepository.streamChatReply(
                    historyPairs = historySnapshot,
                    userPrompt = trimmed,
                    enableGoogleSearch = _enableSearchGrounding.value
                ).collect { chunk ->
                    _chatMessages.update { list ->
                        list.map { msg ->
                            if (msg.id == botMsgId) {
                                msg.copy(
                                    text = chunk.partialText,
                                    isStreaming = !chunk.isComplete,
                                    searchQueries = chunk.searchQueries,
                                    sources = chunk.sources
                                )
                            } else msg
                        }
                    }
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "Chat timeout", e)
                _chatError.value = "Waktu tunggu Gemini habis (60 detik). Silakan coba lagi."
                removeEmptyStreamingBubble(botMsgId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Chat failed", e)
                _chatError.value = e.localizedMessage ?: "Gagal menghubungi Gemini AI."
                removeEmptyStreamingBubble(botMsgId)
            } finally {
                _isChatSending.value = false
            }
        }
    }

    private fun removeEmptyStreamingBubble(botMsgId: Long) {
        _chatMessages.update { list ->
            list.mapNotNull { msg ->
                if (msg.id == botMsgId && msg.text.isBlank()) null
                else if (msg.id == botMsgId) msg.copy(isStreaming = false)
                else msg
            }
        }
    }

    fun generateImage(prompt: String) {
        val trimmed = prompt.trim()
        if (trimmed.isEmpty()) {
            _imageUiState.value = ImageGenUiState.Error("Masukkan deskripsi gambar terlebih dahulu.")
            return
        }
        val ratio = _selectedRatio.value
        val pro = _useStudioPro.value

        viewModelScope.launch {
            _imageUiState.value = ImageGenUiState.Loading
            try {
                val res = aiRepository.generateTimberImage(trimmed, ratio, pro)
                if (res.isSuccess) {
                    val data = res.getOrThrow()
                    _imageUiState.value = ImageGenUiState.Success(
                        bitmap = data.bitmap,
                        ratio = ratio,
                        prompt = trimmed,
                        modelUsed = data.modelUsed,
                        usedFallback = data.usedFallback
                    )
                } else {
                    _imageUiState.value = ImageGenUiState.Error(
                        res.exceptionOrNull()?.message ?: "Gagal menghasilkan gambar."
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Image generation failed", e)
                _imageUiState.value = ImageGenUiState.Error(
                    e.localizedMessage ?: "Gagal menghasilkan gambar."
                )
            }
        }
    }
}
