package com.example.data.repository

import android.graphics.Bitmap
import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.AspectRatio
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.ImageConfig
import com.google.firebase.ai.type.ImagePart
import com.google.firebase.ai.type.ImageSize
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withTimeout

/**
 * Representasi rasio aspek gambar yang dapat dipilih pengguna pada studio AI.
 */
enum class SupportedAspectRatio(val label: String, val ratioValue: AspectRatio) {
    RATIO_1_1("1:1", AspectRatio.SQUARE_1x1),
    RATIO_2_3("2:3", AspectRatio.PORTRAIT_2x3),
    RATIO_3_2("3:2", AspectRatio.LANDSCAPE_3x2),
    RATIO_3_4("3:4", AspectRatio.PORTRAIT_3x4),
    RATIO_4_3("4:3", AspectRatio.LANDSCAPE_4x3),
    RATIO_9_16("9:16", AspectRatio.PORTRAIT_9x16),
    RATIO_16_9("16:9", AspectRatio.LANDSCAPE_16x9),
    RATIO_21_9("21:9", AspectRatio.LANDSCAPE_21x9)
}

data class GroundingSourceItem(
    val title: String,
    val uri: String
)

data class ChatStreamChunk(
    val partialText: String,
    val searchQueries: List<String> = emptyList(),
    val sources: List<GroundingSourceItem> = emptyList(),
    val isComplete: Boolean = false
)

/**
 * Repository AI Gemini melalui Firebase AI Logic (`Firebase.ai` + App Check).
 * Mendukung:
 * 1. Multi-turn Chatbot operasional PT Pijar Sukma (`gemini-3.8-flash`)
 * 2. Google Search Grounding (`Tool.googleSearch()`) beserta sitasi sumber
 * 3. Runtime Image Generation dengan kontrol rasio aspek (`gemini-nano-banana-2.1` / `gemini-3-pro-image`)
 */
class AiRepository {

    companion object {
        private const val TAG = "AiRepository"
        private const val CHAT_SYSTEM_INSTRUCTION =
            "Anda adalah Asisten Operasional Ahli Kayu & Sawmill untuk PT Pijar Sukma (Kayu Karanganyar). " +
                "Bantu pengguna terkait jenis kayu (Bayur, Mahoni, Jati), klasifikasi log A2-A10, " +
                "perhitungan kubikasi CBM ((0.7854 * D^2 * P)/1000000), proses rebusan/oven, " +
                "papan/galaran/MDF, serta manajemen stok & harga pasar. Jawab dalam Bahasa Indonesia yang ringkas, profesional, dan akurat."
    }

    private val standardChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content("system") { text(CHAT_SYSTEM_INSTRUCTION) }
        )
    }

    private val searchGroundedChatModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.8-flash",
            systemInstruction = content("system") { text(CHAT_SYSTEM_INSTRUCTION) },
            tools = listOf(Tool.googleSearch())
        )
    }

    /**
     * Mengirim pesan multi-turn secara streaming dengan dukungan riwayat percakapan
     * dan opsi Google Search Grounding untuk informasi pasar/regulasi terkini.
     */
    fun streamChatReply(
        historyPairs: List<Pair<Boolean, String>>, // Pair(isUser, text)
        userPrompt: String,
        enableGoogleSearch: Boolean
    ): Flow<ChatStreamChunk> = flow {
        val model = if (enableGoogleSearch) searchGroundedChatModel else standardChatModel
        val historyContent: List<Content> = historyPairs.map { (isUser, msg) ->
            content(if (isUser) "user" else "model") { text(msg) }
        }
        val chat = model.startChat(history = historyContent)
        val accumulated = StringBuilder()
        val queries = linkedSetOf<String>()
        val sources = linkedMapOf<String, GroundingSourceItem>()

        withTimeout(60_000L) {
            chat.sendMessageStream(userPrompt).collect { chunk ->
                val piece = chunk.text.orEmpty()
                if (piece.isNotEmpty()) {
                    accumulated.append(piece)
                }
                val gm = chunk.candidates.firstOrNull()?.groundingMetadata
                gm?.webSearchQueries?.forEach { q ->
                    if (q.isNotBlank()) queries.add(q)
                }
                gm?.groundingChunks?.forEach { gc ->
                    val web = gc.web
                    val uri = web?.uri
                    if (!uri.isNullOrBlank()) {
                        sources[uri] = GroundingSourceItem(
                            title = web.title?.ifBlank { uri } ?: uri,
                            uri = uri
                        )
                    }
                }
                emit(
                    ChatStreamChunk(
                        partialText = accumulated.toString(),
                        searchQueries = queries.toList(),
                        sources = sources.values.toList(),
                        isComplete = false
                    )
                )
            }
        }
        emit(
            ChatStreamChunk(
                partialText = accumulated.toString(),
                searchQueries = queries.toList(),
                sources = sources.values.toList(),
                isComplete = true
            )
        )
    }

    /**
     * Menghasilkan gambar dengan Gemini Image Model (`gemini-nano-banana-2.1` atau `gemini-3-pro-image`)
     * sesuai pilihan Aspect Ratio pengguna.
     */
    suspend fun generateTimberImage(
        prompt: String,
        aspectRatio: SupportedAspectRatio,
        useStudioProModel: Boolean
    ): Result<Bitmap> {
        val modelName = if (useStudioProModel) "gemini-3-pro-image" else "gemini-nano-banana-2.1"
        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspectRatio.ratioValue)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }
        val model = Firebase.ai.generativeModel(
            modelName = modelName,
            generationConfig = config
        )

        return try {
            val bitmap = withTimeout(60_000L) {
                val response = model.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
            if (bitmap != null) {
                Result.success(bitmap)
            } else {
                Result.failure(IllegalStateException("Model tidak mengembalikan gambar."))
            }
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Image generation timeout", e)
            Result.failure(IllegalStateException("Pembuatan gambar melebihi batas waktu 60 detik."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Image generation failed", e)
            Result.failure(IllegalStateException(e.localizedMessage ?: "Gagal membuat gambar."))
        }
    }
}
