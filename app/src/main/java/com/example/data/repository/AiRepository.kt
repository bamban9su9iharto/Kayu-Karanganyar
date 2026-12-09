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
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ResponseModality
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.Tool
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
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

data class GeneratedImageResult(
    val bitmap: Bitmap,
    val modelUsed: String,
    val usedFallback: Boolean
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
        const val IMAGE_MODEL_STANDARD = "gemini-nano-banana-2.1"
        const val IMAGE_MODEL_LITE_FALLBACK = "gemini-3.1-flash-lite-image"
        const val IMAGE_MODEL_PRO = "gemini-3-pro-image"
        private const val IMAGE_PRIMARY_TIMEOUT_MS = 30_000L
        private const val IMAGE_FALLBACK_TIMEOUT_MS = 30_000L

        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )

        private const val CHAT_SYSTEM_INSTRUCTION =
            "Anda adalah Asisten Operasional Ahli Kayu & Sawmill untuk PT Pijar Sukma (Kayu Karanganyar). " +
                "Bantu pengguna terkait jenis kayu (Bayur, Mahoni, Jati), klasifikasi log A2-A10, " +
                "perhitungan kubikasi CBM ((0.7854 * D^2 * P)/1000000), proses rebusan/oven, " +
                "papan/galaran/MDF, serta manajemen stok & harga pasar. Jawab dalam Bahasa Indonesia yang ringkas, profesional, dan akurat."
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) {
            return true
        }
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        val raw = e.message.orEmpty().lowercase()
        if ("app check" in raw || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(raw)) {
            return false
        }
        return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(raw) ||
            TRANSIENT_PHRASES.any { it in raw }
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
     * Menghasilkan gambar dengan Gemini Image Model secara default memakai metode standar
     * (`gemini-nano-banana-2.1`) dengan failover otomatis ke `gemini-3.1-flash-lite-image`
     * (atau dari `gemini-3-pro-image` ke `gemini-nano-banana-2.1` bila kuota/timeout terjadi).
     */
    suspend fun generateTimberImage(
        prompt: String,
        aspectRatio: SupportedAspectRatio,
        useStudioProModel: Boolean = false
    ): Result<GeneratedImageResult> {
        val primaryModelName = if (useStudioProModel) IMAGE_MODEL_PRO else IMAGE_MODEL_STANDARD
        val fallbackModelName = if (useStudioProModel) IMAGE_MODEL_STANDARD else IMAGE_MODEL_LITE_FALLBACK

        val config = generationConfig {
            responseModalities = listOf(ResponseModality.IMAGE)
            imageConfig = ImageConfig.builder()
                .setAspectRatio(aspectRatio.ratioValue)
                .setImageSize(ImageSize.SIZE_1K)
                .build()
        }

        suspend fun invokeModel(modelName: String, timeoutMs: Long): Bitmap? {
            val model = Firebase.ai.generativeModel(
                modelName = modelName,
                generationConfig = config
            )
            return withTimeout(timeoutMs) {
                val response = model.generateContent(prompt)
                response.candidates.firstOrNull()
                    ?.content?.parts?.filterIsInstance<ImagePart>()
                    ?.firstOrNull()?.image
            }
        }

        var usedFallback = false
        var activeModelName = primaryModelName
        val bitmap: Bitmap? = try {
            invokeModel(primaryModelName, IMAGE_PRIMARY_TIMEOUT_MS)
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary image model $primaryModelName timed out; failing over to $fallbackModelName", e)
            usedFallback = true
            activeModelName = fallbackModelName
            invokeFallbackImageModel(fallbackModelName, ::invokeModel)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                Log.e(TAG, "Image generation failed (non-transient) on $primaryModelName", e)
                return Result.failure(IllegalStateException(formatImageGenError(e)))
            }
            Log.w(TAG, "Primary image model $primaryModelName hit quota/transient failure; failing over to $fallbackModelName", e)
            usedFallback = true
            activeModelName = fallbackModelName
            try {
                invokeModel(fallbackModelName, IMAGE_FALLBACK_TIMEOUT_MS)
            } catch (fe: TimeoutCancellationException) {
                Log.e(TAG, "Fallback image model $fallbackModelName timed out", fe)
                return Result.failure(IllegalStateException("Pembuatan gambar melebihi batas waktu 60 detik."))
            } catch (fe: CancellationException) {
                throw fe
            } catch (fe: Exception) {
                Log.e(TAG, "Fallback image model $fallbackModelName failed", fe)
                return Result.failure(IllegalStateException(formatImageGenError(fe)))
            }
        }

        return if (bitmap != null) {
            Result.success(
                GeneratedImageResult(
                    bitmap = bitmap,
                    modelUsed = activeModelName,
                    usedFallback = usedFallback
                )
            )
        } else {
            Result.failure(IllegalStateException("Model ($activeModelName) tidak mengembalikan gambar."))
        }
    }

    private suspend fun invokeFallbackImageModel(
        fallbackModelName: String,
        invoker: suspend (String, Long) -> Bitmap?
    ): Bitmap? {
        return try {
            invoker(fallbackModelName, IMAGE_FALLBACK_TIMEOUT_MS)
        } catch (fe: TimeoutCancellationException) {
            throw IllegalStateException("Pembuatan gambar melebihi batas waktu 60 detik.", fe)
        } catch (fe: CancellationException) {
            throw fe
        } catch (fe: Exception) {
            throw IllegalStateException(formatImageGenError(fe), fe)
        }
    }

    private fun formatImageGenError(e: Exception): String {
        val raw = e.localizedMessage?.trim().orEmpty().ifBlank { "Gagal membuat gambar." }
        val lower = raw.lowercase()
        val isFreeTierQuota = "free_tier" in lower || ("quota" in lower && "limit: 0" in lower)
        return if (isFreeTierQuota) {
            "Kuota gambar pada paket Firebase Free/Spark tidak tersedia (limit: 0). " +
                "Model pembuatan gambar Gemini (termasuk metode standar) memerlukan paket Firebase Blaze (pay-as-you-go).\n\nDetail server: $raw"
        } else {
            raw
        }
    }
}
