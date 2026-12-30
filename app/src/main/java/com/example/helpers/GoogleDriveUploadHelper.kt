package com.example.helpers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Helper untuk penamaan file foto `gbr1`/`gbr2`, pengambilan URI kamera via FileProvider,
 * dan upload foto ke folder Google Drive `1kKVm2t4SCaDk8-8up2QUaRN04x6bhWEJ` untuk disimpan
 * ke kolom `photo1`/`photo2` (`https://drive.google.com/file/d/<id>/view?usp=drivesdk`).
 */
object GoogleDriveUploadHelper {

    const val REBUSAN_DRIVE_FOLDER_ID = "1kKVm2t4SCaDk8-8up2QUaRN04x6bhWEJ"

    /**
     * Target folder/webhook Google Drive untuk masing-masing modul.
     * - [INPUT_HARIAN]: `1.INPUT HARIAN_Images` (`GDRIVE_UPLOAD_WEBHOOK_URL`)
     * - [PLANNING_SAWMILL]: `3.PLANNING SAWMILL_Images` (`GDRIVE_PLANNING_WEBHOOK_URL`)
     */
    enum class DriveUploadTarget(
        val defaultFolderId: String,
        val secretName: String
    ) {
        INPUT_HARIAN(
            defaultFolderId = REBUSAN_DRIVE_FOLDER_ID,
            secretName = "GDRIVE_UPLOAD_WEBHOOK_URL"
        ),
        PLANNING_SAWMILL(
            defaultFolderId = "",
            secretName = "GDRIVE_PLANNING_WEBHOOK_URL"
        )
    }

    private const val DRIVE_FILES_API = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_ENDPOINT =
        "https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,webViewLink"
    private val DRIVE_ID_IN_PATH_REGEX = Regex("""/file/d/([a-zA-Z0-9_-]+)""")
    private val DRIVE_ID_IN_QUERY_REGEX = Regex("""[?&]id=([a-zA-Z0-9_-]+)""")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(45, TimeUnit.SECONDS)
            .build()
    }

    /**
     * Format nama file sesuai ketentuan:
     * `"ID"."nama File Foto 1 dan Foto 2"."timestamp formatHHMMSS"."format file"`
     * Contoh: `1.FOTO 1.083744.jpg`
     */
    fun buildRebusanPhotoFileName(
        recordId: Long,
        photoLabel: String,
        timeHhMmSs: String,
        extension: String
    ): String {
        val safeId = recordId.coerceAtLeast(0L)
        val safeLabel = photoLabel.trim().ifBlank { "FOTO" }
        val digits = timeHhMmSs.filter { it.isDigit() }.take(6).padStart(6, '0')
        val safeExt = extension.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "jpg" }
        return "$safeId.$safeLabel.$digits.$safeExt"
    }

    /**
     * Prefix unik per ID record dan slot foto untuk pencarian file lama di folder Google Drive.
     * Contoh: `1.FOTO 1.` atau `1.FOTO 2.`
     */
    fun buildRebusanPhotoPrefix(recordId: Long, photoLabel: String): String {
        val safeId = recordId.coerceAtLeast(0L)
        val safeLabel = photoLabel.trim().ifBlank { "FOTO" }
        return "$safeId.$safeLabel."
    }

    /**
     * Mengekstrak Google Drive File ID dari URL `drive.google.com/file/d/<id>/view...`
     * atau `?id=<id>`. Mengembalikan `null` jika bukan URL Drive valid.
     */
    fun extractDriveFileId(urlOrId: String): String? {
        val clean = urlOrId.trim()
        if (clean.isBlank()) return null
        DRIVE_ID_IN_PATH_REGEX.find(clean)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
            return it
        }
        DRIVE_ID_IN_QUERY_REGEX.find(clean)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() }?.let {
            return it
        }
        return null
    }

    fun buildDriveViewUrl(fileId: String): String {
        return "https://drive.google.com/file/d/${fileId.trim()}/view?usp=drivesdk"
    }

    /**
     * Mengubah tautan viewer Google Drive (`/file/d/<id>/view`) menjadi daftar URL
     * gambar langsung agar bisa dirender sebagai thumbnail oleh `BitmapFactory`.
     */
    fun buildDriveImageCandidateUrls(source: String): List<String> {
        val clean = source.trim()
        if (clean.isBlank()) return emptyList()
        val driveId = extractDriveFileId(clean)
        return when {
            driveId != null -> listOf(
                "https://drive.google.com/thumbnail?id=$driveId&sz=w800",
                "https://lh3.googleusercontent.com/d/$driveId=w800",
                "https://drive.google.com/uc?export=view&id=$driveId"
            )
            clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> {
                listOf(clean)
            }
            else -> emptyList()
        }
    }

    /**
     * Mengunduh byte gambar dari URL (mendukung redirect lintas domain Google Drive).
     */
    fun downloadImageBytes(source: String): ByteArray? {
        val candidates = buildDriveImageCandidateUrls(source)
        for (url in candidates) {
            val bytes = runCatching {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Mozilla/5.0")
                    .get()
                    .build()
                httpClient.newCall(request).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val contentType = resp.header("Content-Type").orEmpty()
                    if (contentType.contains("text/html", ignoreCase = true)) return@use null
                    val data = resp.body?.bytes() ?: return@use null
                    data.takeIf { it.isNotEmpty() }
                }
            }.getOrNull()
            if (bytes != null) return bytes
        }
        return null
    }

    fun isConfigured(target: DriveUploadTarget = DriveUploadTarget.INPUT_HARIAN): Boolean {
        val webhookOk = getWebhookUrl(target).isNotBlank()
        val tokenOk = target.defaultFolderId.isNotBlank() && getAccessToken().isNotBlank()
        return webhookOk || tokenOk
    }

    fun isPlanningWebhookConfigured(): Boolean {
        return getPlanningWebhookUrl().isNotBlank()
    }

    private fun getWebhookUrl(target: DriveUploadTarget = DriveUploadTarget.INPUT_HARIAN): String {
        val raw = when (target) {
            DriveUploadTarget.INPUT_HARIAN ->
                runCatching { BuildConfig.GDRIVE_UPLOAD_WEBHOOK_URL }.getOrDefault("")
            DriveUploadTarget.PLANNING_SAWMILL ->
                runCatching { BuildConfig.GDRIVE_PLANNING_WEBHOOK_URL }.getOrDefault("")
        }.trim()
        return normalizeWebhookUrl(raw)
    }

    private fun getPlanningWebhookUrl(): String {
        return getWebhookUrl(DriveUploadTarget.PLANNING_SAWMILL)
    }

    private fun normalizeWebhookUrl(raw: String): String {
        return if (
            !raw.endsWith("_DEFAULT_VALUE") &&
            (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true))
        ) {
            raw
        } else {
            ""
        }
    }

    private fun getAccessToken(): String {
        val raw = runCatching { BuildConfig.GDRIVE_ACCESS_TOKEN }.getOrDefault("").trim()
        return if (raw.endsWith("_DEFAULT_VALUE")) "" else raw
    }

    /**
     * Membuat URI sementara yang aman menggunakan `FileProvider` untuk hasil jepretan kamera.
     */
    fun createCameraPhotoUri(context: Context, prefix: String): Uri {
        val dir = File(context.cacheDir, "rebusan_photos").apply { mkdirs() }
        val file = File(dir, "${prefix}_${System.currentTimeMillis()}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    /**
     * Menentukan ekstensi dan MIME type gambar dari ContentResolver / URI.
     */
    fun resolveImageExtensionAndMime(context: Context, uri: Uri): Pair<String, String> {
        val mime = runCatching { context.contentResolver.getType(uri) }
            .getOrNull()
            ?.takeIf { it.isNotBlank() }
            ?: "image/jpeg"
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
        val extFromPath = uri.lastPathSegment
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.takeIf { it.length in 2..5 && it.all(Char::isLetterOrDigit) }
        val ext = (extFromMime ?: extFromPath ?: "jpg")
            .lowercase(Locale.ROOT)
            .let { if (it == "jpeg") "jpg" else it }
        return ext to mime
    }

    /**
     * Mendekode data URI base64 (mis. `data:image/jpeg;base64,...`) hasil pembacaan BLOB MySQL
     * menjadi pasangan `(bytes, mimeType)`. Mengembalikan `null` jika bukan data URI valid.
     */
    fun decodeDataUriBytes(dataUri: String): Pair<ByteArray, String>? {
        val clean = dataUri.trim()
        if (!clean.startsWith("data:", ignoreCase = true)) return null
        val commaIdx = clean.indexOf(',')
        if (commaIdx <= 5 || commaIdx >= clean.lastIndex) return null
        val header = clean.substring(5, commaIdx)
        if (!header.contains(";base64", ignoreCase = true)) return null
        val mime = header.substringBefore(';').trim().ifBlank { "image/jpeg" }
        val payload = clean.substring(commaIdx + 1)
        return runCatching {
            val bytes = Base64.decode(payload, Base64.DEFAULT)
            if (bytes.isNotEmpty()) bytes to mime else null
        }.getOrNull()
    }

    fun extensionForMime(mimeType: String): String {
        val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType.trim())
        return (extFromMime ?: "jpg")
            .lowercase(Locale.ROOT)
            .let { if (it == "jpeg") "jpg" else it }
    }

    /**
     * Mengunggah file gambar ke folder Google Drive tujuan.
     * Jika `existingFileId` atau file dengan `replacePrefix` (mis. `1.FOTO 1.`) sudah ada,
     * file lama akan di-replace/diperbarui isinya (tanpa membuat duplikat baru untuk ID yang sama).
     * - Jika `GDRIVE_UPLOAD_WEBHOOK_URL` / `GDRIVE_PLANNING_WEBHOOK_URL` diset (Google Apps Script Web App):
     *   kirim JSON base64 beserta `existingFileId`, `replacePrefix`, dan `replaceExisting: true`.
     * - Jika `GDRIVE_ACCESS_TOKEN` diset (untuk folder default yang diketahui): gunakan Google Drive REST API v3.
     * - Jika belum dikonfigurasi: kembalikan error informatif tanpa membuat URL palsu.
     */
    suspend fun uploadImageToRebusanFolder(
        context: Context,
        imageUri: Uri,
        fileName: String,
        mimeType: String = "image/jpeg",
        existingFileId: String? = null,
        replacePrefix: String? = null
    ): Result<String> = uploadImageToFolder(
        context = context,
        imageUri = imageUri,
        fileName = fileName,
        target = DriveUploadTarget.INPUT_HARIAN,
        mimeType = mimeType,
        existingFileId = existingFileId,
        replacePrefix = replacePrefix
    )

    suspend fun uploadImageToPlanningFolder(
        context: Context,
        imageUri: Uri,
        fileName: String,
        mimeType: String = "image/jpeg",
        existingFileId: String? = null,
        replacePrefix: String? = null,
        folderIdOverride: String? = null
    ): Result<String> = uploadImageToFolder(
        context = context,
        imageUri = imageUri,
        fileName = fileName,
        target = DriveUploadTarget.PLANNING_SAWMILL,
        mimeType = mimeType,
        existingFileId = existingFileId,
        replacePrefix = replacePrefix,
        folderIdOverride = folderIdOverride
    )

    suspend fun uploadBytesToRebusanFolder(
        bytes: ByteArray,
        fileName: String,
        mimeType: String = "image/jpeg",
        existingFileId: String? = null,
        replacePrefix: String? = null
    ): Result<String> = uploadBytesToFolder(
        bytes = bytes,
        fileName = fileName,
        target = DriveUploadTarget.INPUT_HARIAN,
        mimeType = mimeType,
        existingFileId = existingFileId,
        replacePrefix = replacePrefix
    )

    suspend fun uploadBytesToPlanningFolder(
        bytes: ByteArray,
        fileName: String,
        mimeType: String = "image/jpeg",
        existingFileId: String? = null,
        replacePrefix: String? = null,
        folderIdOverride: String? = null
    ): Result<String> = uploadBytesToFolder(
        bytes = bytes,
        fileName = fileName,
        target = DriveUploadTarget.PLANNING_SAWMILL,
        mimeType = mimeType,
        existingFileId = existingFileId,
        replacePrefix = replacePrefix,
        folderIdOverride = folderIdOverride
    )

    suspend fun uploadImageToFolder(
        context: Context,
        imageUri: Uri,
        fileName: String,
        target: DriveUploadTarget = DriveUploadTarget.INPUT_HARIAN,
        mimeType: String = "image/jpeg",
        existingFileId: String? = null,
        replacePrefix: String? = null,
        folderIdOverride: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
        }.getOrNull() ?: return@withContext Result.failure(
            IllegalStateException("Tidak dapat membaca file gambar yang dipilih.")
        )

        if (rawBytes.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("File gambar kosong."))
        }

        uploadBytesToFolder(
            bytes = rawBytes,
            fileName = fileName,
            target = target,
            mimeType = mimeType,
            existingFileId = existingFileId,
            replacePrefix = replacePrefix,
            folderIdOverride = folderIdOverride
        )
    }

    suspend fun uploadBytesToFolder(
        bytes: ByteArray,
        fileName: String,
        target: DriveUploadTarget = DriveUploadTarget.INPUT_HARIAN,
        mimeType: String = "image/jpeg",
        existingFileId: String? = null,
        replacePrefix: String? = null,
        folderIdOverride: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        val webhookUrl = getWebhookUrl(target)
        val effectiveFolderId = folderIdOverride?.trim().takeUnless { it.isNullOrBlank() }
            ?: target.defaultFolderId
        val accessToken = if (effectiveFolderId.isNotBlank()) getAccessToken() else ""
        if (webhookUrl.isBlank() && accessToken.isBlank()) {
            val hint = if (target == DriveUploadTarget.PLANNING_SAWMILL) {
                "Tambahkan ${target.secretName} di Secrets panel AI Studio untuk folder PLANNING SAWMILL_Images."
            } else {
                "Tambahkan ${target.secretName} atau GDRIVE_ACCESS_TOKEN di Secrets panel AI Studio."
            }
            return@withContext Result.failure(
                IllegalStateException("Kredensial upload Google Drive belum diatur. $hint")
            )
        }

        if (bytes.isEmpty()) {
            return@withContext Result.failure(IllegalStateException("File gambar kosong."))
        }

        val (uploadBytes, uploadMime) = compressImageForUploadIfNeeded(bytes, mimeType)

        runCatching {
            if (webhookUrl.isNotBlank()) {
                uploadViaWebhook(
                    webhookUrl = webhookUrl,
                    folderId = effectiveFolderId,
                    fileName = fileName,
                    mimeType = uploadMime,
                    bytes = uploadBytes,
                    existingFileId = existingFileId,
                    replacePrefix = replacePrefix
                )
            } else {
                uploadViaDriveApiV3(
                    accessToken = accessToken,
                    folderId = effectiveFolderId,
                    fileName = fileName,
                    mimeType = uploadMime,
                    bytes = uploadBytes,
                    existingFileId = existingFileId,
                    replacePrefix = replacePrefix
                )
            }
        }
    }

    private fun compressImageForUploadIfNeeded(rawBytes: ByteArray, mimeType: String): Pair<ByteArray, String> {
        // Kompres hanya file besar (> 900 KB) agar upload base64 ke Google Apps Script cepat dan stabil
        if (rawBytes.size <= 900 * 1024) return rawBytes to mimeType
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            var sampleSize = 1
            val maxDim = maxOf(bounds.outWidth, bounds.outHeight)
            while (maxDim / sampleSize > 1600) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, decodeOpts)
                ?: return rawBytes to mimeType
            val out = ByteArrayOutputStream()
            bmp.compress(Bitmap.CompressFormat.JPEG, 82, out)
            bmp.recycle()
            val compressed = out.toByteArray()
            if (compressed.isNotEmpty() && compressed.size < rawBytes.size) {
                compressed to "image/jpeg"
            } else {
                rawBytes to mimeType
            }
        }.getOrDefault(rawBytes to mimeType)
    }

    /**
     * Mengompres gambar menjadi JPEG berukuran <= [maxBytes] agar muat ke kolom MySQL BLOB
     * (batas maksimum tipe `BLOB` adalah 65.535 byte; default aman: 60.000 byte).
     */
    fun compressImageForMysqlBlob(
        context: Context,
        imageUri: Uri,
        maxBytes: Int = 60_000
    ): ByteArray? {
        val rawBytes = runCatching {
            context.contentResolver.openInputStream(imageUri)?.use { it.readBytes() }
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return null

        return compressBytesToMaxJpeg(rawBytes, maxBytes)
    }

    internal fun compressBytesToMaxJpeg(rawBytes: ByteArray, maxBytes: Int): ByteArray? {
        if (rawBytes.isEmpty() || maxBytes <= 0) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
                return if (rawBytes.size <= maxBytes) rawBytes else null
            }

            var targetMaxDim = if (maxBytes >= 200_000) 1024 else 640
            val qualities = listOf(78, 65, 52, 40, 30, 22)
            var smallest: ByteArray? = null

            repeat(4) {
                val maxOrig = maxOf(bounds.outWidth, bounds.outHeight)
                var sample = 1
                while (maxOrig / sample > targetMaxDim * 2) {
                    sample *= 2
                }
                val decoded = BitmapFactory.decodeByteArray(
                    rawBytes,
                    0,
                    rawBytes.size,
                    BitmapFactory.Options().apply { inSampleSize = sample }
                ) ?: return@repeat

                val scale = minOf(1f, targetMaxDim.toFloat() / maxOf(decoded.width, decoded.height).coerceAtLeast(1))
                val scaled = if (scale < 0.99f) {
                    val w = (decoded.width * scale).toInt().coerceAtLeast(1)
                    val h = (decoded.height * scale).toInt().coerceAtLeast(1)
                    Bitmap.createScaledBitmap(decoded, w, h, true).also {
                        if (it !== decoded) decoded.recycle()
                    }
                } else {
                    decoded
                }

                try {
                    for (q in qualities) {
                        val out = ByteArrayOutputStream()
                        scaled.compress(Bitmap.CompressFormat.JPEG, q, out)
                        val candidate = out.toByteArray()
                        if (candidate.isNotEmpty() && (smallest == null || candidate.size < smallest.size)) {
                            smallest = candidate
                        }
                        if (candidate.isNotEmpty() && candidate.size <= maxBytes) {
                            return candidate
                        }
                    }
                } finally {
                    scaled.recycle()
                }
                targetMaxDim = (targetMaxDim * 0.7f).toInt().coerceAtLeast(120)
            }

            smallest?.takeIf { it.size <= maxBytes }
        }.getOrNull()
    }

    private fun uploadViaWebhook(
        webhookUrl: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        existingFileId: String?,
        replacePrefix: String?
    ): String {
        val payload = JSONObject().apply {
            if (folderId.isNotBlank()) {
                put("folderId", folderId)
            }
            put("fileName", fileName)
            put("mimeType", mimeType)
            put("base64", Base64.encodeToString(bytes, Base64.NO_WRAP))
            put("replaceExisting", true)
            if (!existingFileId.isNullOrBlank()) {
                put("existingFileId", existingFileId.trim())
            }
            if (!replacePrefix.isNullOrBlank()) {
                put("replacePrefix", replacePrefix.trim())
            }
        }
        val request = Request.Builder()
            .url(webhookUrl)
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        httpClient.newCall(request).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty().trim()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Upload Drive webhook gagal (${resp.code}): ${bodyText.take(180)}")
            }
            if (bodyText.startsWith("<") || !bodyText.startsWith("{")) {
                throw IllegalStateException(
                    "Webhook mengembalikan halaman HTML, bukan JSON. Pastikan Google Apps Script di-deploy sebagai Web App dengan akses 'Anyone'."
                )
            }
            val json = JSONObject(bodyText)
            val status = json.optString("status")
            val isError = status.equals("error", ignoreCase = true) ||
                (json.has("ok") && !json.optBoolean("ok", true)) ||
                (json.has("success") && !json.optBoolean("success", true))
            if (isError) {
                val errMsg = json.optString("message").ifBlank { json.optString("error") }.ifBlank { "terjadi kesalahan di webhook" }
                throw IllegalStateException("Webhook Google Drive error: $errMsg")
            }
            val id = json.optString("id").ifBlank { json.optString("fileId") }
            val url = json.optString("viewUrl")
                .ifBlank { json.optString("url") }
                .ifBlank { json.optString("webViewLink") }
                .ifBlank { json.optString("fileUrl") }
            return when {
                id.isNotBlank() -> buildDriveViewUrl(id)
                url.isNotBlank() -> url
                else -> throw IllegalStateException("Respons webhook tidak mengembalikan ID/URL Google Drive.")
            }
        }
    }

    private fun uploadViaDriveApiV3(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray,
        existingFileId: String?,
        replacePrefix: String?
    ): String {
        val prefixMatches = if (!replacePrefix.isNullOrBlank()) {
            findDriveFilesByPrefix(accessToken, folderId, replacePrefix)
        } else {
            emptyList()
        }

        val targetFileId = existingFileId?.trim()?.takeIf { it.isNotBlank() }
            ?: prefixMatches.firstOrNull()

        if (!targetFileId.isNullOrBlank()) {
            val patchResult = patchDriveFileInPlace(
                accessToken = accessToken,
                fileId = targetFileId,
                fileName = fileName,
                mimeType = mimeType,
                bytes = bytes
            )
            if (patchResult != null) {
                // Bersihkan duplikat lama (jika ada lebih dari 1 file dengan prefix ID.FOTO yang sama)
                prefixMatches
                    .filter { it != targetFileId }
                    .forEach { dupId -> trashDriveFileQuietly(accessToken, dupId) }
                return patchResult
            }
        }

        // Fallback create baru jika belum ada file lama atau file lama sudah terhapus (404)
        val createdUrl = createDriveFile(accessToken, folderId, fileName, mimeType, bytes)
        prefixMatches.forEach { dupId ->
            if (dupId != extractDriveFileId(createdUrl)) {
                trashDriveFileQuietly(accessToken, dupId)
            }
        }
        return createdUrl
    }

    private fun findDriveFilesByPrefix(
        accessToken: String,
        folderId: String,
        prefix: String
    ): List<String> {
        return runCatching {
            val escapedPrefix = prefix.replace("'", "\\'")
            val query = "'$folderId' in parents and name contains '$escapedPrefix' and trashed = false"
            val encodedQuery = URLEncoder.encode(query, "UTF-8")
            val url = "$DRIVE_FILES_API?q=$encodedQuery&fields=files(id,name)&orderBy=modifiedTime%20desc&pageSize=20"
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()
            httpClient.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return emptyList()
                val body = resp.body?.string().orEmpty()
                val files = JSONObject(body).optJSONArray("files") ?: return emptyList()
                buildList {
                    for (i in 0 until files.length()) {
                        val obj = files.optJSONObject(i) ?: continue
                        val id = obj.optString("id").trim()
                        val name = obj.optString("name")
                        // Pastikan kecocokan prefix ketat agar `1.FOTO 1.` tidak mengenai `11.FOTO 1.`
                        if (id.isNotBlank() && name.startsWith(prefix, ignoreCase = true)) {
                            add(id)
                        }
                    }
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun patchDriveFileInPlace(
        accessToken: String,
        fileId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String? {
        val metadata = JSONObject().apply {
            put("name", fileName)
        }
        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(
                metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            .addPart(
                bytes.toRequestBody(mimeType.toMediaType())
            )
            .build()
        val encodedId = URLEncoder.encode(fileId.trim(), "UTF-8")
        val url = "https://www.googleapis.com/upload/drive/v3/files/$encodedId?uploadType=multipart&fields=id,webViewLink"
        val request = Request.Builder()
            .url(url)
            .header("Authorization", "Bearer $accessToken")
            .patch(multipartBody)
            .build()
        httpClient.newCall(request).execute().use { resp ->
            if (resp.code == 404) {
                return null
            }
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Replace Google Drive API gagal (${resp.code}): ${bodyText.take(200)}")
            }
            val json = JSONObject(bodyText)
            val updatedId = json.optString("id").trim().ifBlank { fileId.trim() }
            return buildDriveViewUrl(updatedId)
        }
    }

    private fun createDriveFile(
        accessToken: String,
        folderId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String {
        val metadata = JSONObject().apply {
            put("name", fileName)
            put("parents", JSONArray().put(folderId))
        }
        val multipartBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(
                metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
            )
            .addPart(
                bytes.toRequestBody(mimeType.toMediaType())
            )
            .build()
        val request = Request.Builder()
            .url(DRIVE_UPLOAD_ENDPOINT)
            .header("Authorization", "Bearer $accessToken")
            .post(multipartBody)
            .build()
        httpClient.newCall(request).execute().use { resp ->
            val bodyText = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException("Upload Google Drive API gagal (${resp.code}): ${bodyText.take(200)}")
            }
            val json = JSONObject(bodyText)
            val fileId = json.optString("id").trim()
            if (fileId.isBlank()) {
                throw IllegalStateException("Google Drive tidak mengembalikan ID file.")
            }
            return buildDriveViewUrl(fileId)
        }
    }

    private fun trashDriveFileQuietly(accessToken: String, fileId: String) {
        runCatching {
            val encodedId = URLEncoder.encode(fileId.trim(), "UTF-8")
            val body = JSONObject().put("trashed", true)
                .toString()
                .toRequestBody("application/json; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("$DRIVE_FILES_API/$encodedId")
                .header("Authorization", "Bearer $accessToken")
                .patch(body)
                .build()
            httpClient.newCall(request).execute().close()
        }
    }
}
