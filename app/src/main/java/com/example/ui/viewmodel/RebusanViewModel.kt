package com.example.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.SepekanPeriodEntity
import com.example.data.repository.AppRepository
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.helpers.GoogleDriveUploadHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.sql.Connection
import java.sql.PreparedStatement
import java.sql.Statement
import java.sql.Types
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Daftar opsi checkbox Jenis Pekerjaan pada form Input Harian Sawmill.
 */
val REBUSAN_JENIS_PEKERJAAN_OPTIONS = listOf(
    "OBAT LOG",
    "OBAT PAPAN",
    "OVEN",
    "KEGIATAN LAINNYA",
    "MASALAH"
)

/**
 * Tab utama pada layar Aktivitas Rebusan (`RebusanScreen`).
 */
enum class RebusanTab(val label: String, val testTag: String) {
    PLANNING_SAWMILL("Planning Sawmill", "rebusan_tab_planning"),
    INPUT_HARIAN("Input Harian Sawmill", "rebusan_tab_harian")
}

/**
 * Sub-tab bawah pada menu Planning Sawmill:
 * - Belum Checklist -> filter `stt = 0`
 * - Checklist -> filter `stt = 1`
 */
enum class PlanningChecklistTab(
    val label: String,
    val testTag: String,
    val sttValue: Int
) {
    BELUM_CHECKLIST("Belum Checklist", "rebusan_planning_tab_belum", 0),
    CHECKLIST("Checklist", "rebusan_planning_tab_checklist", 1)
}

/**
 * Representasi satu baris `produksi.rebus_planning` (Tab Planning Sawmill).
 */
data class RebusPlanningRow(
    val id: Long = 0L,
    val idKeyColumn: String = "",
    val idRawValue: String = "",
    val tanggal: String = "",
    val tanggalDisplay: String = "",
    val statusDone: Boolean = false,
    val stt: Int = if (statusDone) 1 else 0,
    val statusRaw: String = "",
    val namaTugas: String = "",
    val catatan: String = "",
    val waktuMulai: String = "",
    val waktuSelesai: String = "",
    val durasiDetik: Long? = null,
    val foto1: String = "",
    val foto2: String = "",
    val gbr1: String = "",
    val gbr2: String = "",
    val adaFoto: String = "",
    val fotoAdaFlag: Int? = null,
    val rawColumns: Map<String, String> = emptyMap()
) {
    val hasFoto: Boolean
        get() = when (fotoAdaFlag) {
            1 -> true
            0 -> false
            else -> foto1.isNotBlank() || foto2.isNotBlank() || gbr1.isNotBlank() || gbr2.isNotBlank()
        }
    val adaFotoDisplay: String
        get() = adaFoto.ifBlank { if (hasFoto) "ADA" else "" }
    val durasiDisplay: String
        get() = formatDurationSeconds(durasiDetik)
}

/**
 * Representasi satu baris `produksi.rebusan` (Tab Input Harian Sawmill).
 */
data class RebusanHarianRow(
    val id: Long = 0L,
    val idKeyColumn: String = "",
    val idRawValue: String = "",
    val tanggal: String = "",
    val tanggalDisplay: String = "",
    val adaFoto: String = "",
    val fotoAdaFlag: Int? = null,
    val jenisPekerjaan: String = "",
    val waktuMulai: String = "",
    val waktuSelesai: String = "",
    val cbm: Double = 0.0,
    val orang: String = "",
    val keterangan: String = "",
    val durasiDetik: Long? = null,
    val foto1: String = "",
    val foto2: String = "",
    val gbr1: String = "",
    val gbr2: String = "",
    val rawColumns: Map<String, String> = emptyMap()
) {
    val hasFoto: Boolean
        get() = when (fotoAdaFlag) {
            1 -> true
            0 -> false
            else -> foto1.isNotBlank() || foto2.isNotBlank() || gbr1.isNotBlank() || gbr2.isNotBlank()
        }
    val adaFotoDisplay: String
        get() = adaFoto.ifBlank { if (hasFoto) "FOTO" else "" }
    val cbmDisplay: String
        get() = AppHelpers.formatDecimalId(cbm, 2)
    val durasiDisplay: String
        get() = formatDurationSeconds(durasiDetik)
}

/**
 * Input form tambah/ubah data Planning Sawmill (`produksi.rebus_planning`).
 */
data class PlanningFormInput(
    val existing: RebusPlanningRow? = null,
    val tanggal: String = AppHelpers.todayIsoDate(),
    val statusDone: Boolean = false,
    val namaTugas: String = "",
    val catatan: String = "",
    val waktuMulai: String = "",
    val waktuSelesai: String = "",
    val foto1: String = "",
    val foto2: String = "",
    val gbr1: String = "",
    val gbr2: String = "",
    val foto1Uri: String = "",
    val foto2Uri: String = "",
    val adaFoto: String = ""
)

/**
 * Input form tambah/ubah data Input Harian Sawmill (`produksi.rebusan`).
 */
data class HarianFormInput(
    val existing: RebusanHarianRow? = null,
    val tanggal: String = AppHelpers.todayIsoDate(),
    val jenisPekerjaan: String = "",
    val waktuMulai: String = "",
    val waktuSelesai: String = "",
    val cbm: String = "",
    val orang: String = "1",
    val keterangan: String = "",
    val foto1: String = "",
    val foto2: String = "",
    val gbr1: String = "",
    val gbr2: String = "",
    val foto1Uri: String = "",
    val foto2Uri: String = ""
)

/**
 * State UI untuk `RebusanScreen`.
 */
data class RebusanUiState(
    val selectedTab: RebusanTab = RebusanTab.PLANNING_SAWMILL,
    val selectedPlanningTab: PlanningChecklistTab = PlanningChecklistTab.BELUM_CHECKLIST,
    val periods: List<SepekanPeriodEntity> = emptyList(),
    val selectedPeriod: SepekanPeriodEntity? = null,
    val planningRows: List<RebusPlanningRow> = emptyList(),
    val harianRows: List<RebusanHarianRow> = emptyList(),
    val searchQuery: String = "",
    val isLoading: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val statusMessage: String? = null
) {
    /**
     * Data Planning Sawmill yang sudah difilter berdasarkan periode dan pencarian,
     * sebelum dipisah berdasarkan tab `stt = 0` (Belum Checklist) / `stt = 1` (Checklist).
     */
    val periodFilteredPlanningRows: List<RebusPlanningRow>
        get() {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val period = selectedPeriod
            return planningRows.filter { row ->
                val matchesPeriod = if (period == null || row.tanggal.isBlank()) {
                    period == null
                } else {
                    row.tanggal >= period.tglAwal && row.tanggal <= period.tglAkhir
                }
                val matchesQuery = q.isEmpty() ||
                    row.namaTugas.lowercase(Locale.ROOT).contains(q) ||
                    row.catatan.lowercase(Locale.ROOT).contains(q) ||
                    row.adaFotoDisplay.lowercase(Locale.ROOT).contains(q) ||
                    row.tanggalDisplay.lowercase(Locale.ROOT).contains(q)
                matchesPeriod && matchesQuery
            }.sortedWith(
                compareByDescending<RebusPlanningRow> { it.tanggal }
                    .thenByDescending { it.waktuMulai }
                    .thenByDescending { it.id }
            )
        }

    val belumChecklistCount: Int
        get() = periodFilteredPlanningRows.count { it.stt == 0 }

    val checklistCount: Int
        get() = periodFilteredPlanningRows.count { it.stt == 1 }

    val filteredPlanningRows: List<RebusPlanningRow>
        get() = periodFilteredPlanningRows.filter { it.stt == selectedPlanningTab.sttValue }

    val totalPlanningDurasiDetik: Long
        get() = filteredPlanningRows.sumOf { (it.durasiDetik ?: 0L).coerceAtLeast(0L) }

    val filteredHarianRows: List<RebusanHarianRow>
        get() {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            val period = selectedPeriod
            return harianRows.filter { row ->
                val matchesPeriod = if (period == null || row.tanggal.isBlank()) {
                    period == null
                } else {
                    row.tanggal >= period.tglAwal && row.tanggal <= period.tglAkhir
                }
                val matchesQuery = q.isEmpty() ||
                    row.jenisPekerjaan.lowercase(Locale.ROOT).contains(q) ||
                    row.keterangan.lowercase(Locale.ROOT).contains(q) ||
                    row.cbmDisplay.lowercase(Locale.ROOT).contains(q) ||
                    row.orang.lowercase(Locale.ROOT).contains(q) ||
                    row.durasiDisplay.lowercase(Locale.ROOT).contains(q) ||
                    row.tanggalDisplay.lowercase(Locale.ROOT).contains(q)
                matchesPeriod && matchesQuery
            }.sortedWith(
                compareByDescending<RebusanHarianRow> { it.tanggal }
                    .thenByDescending { it.waktuMulai }
                    .thenByDescending { it.id }
            )
        }

    val totalHarianCbm: Double
        get() = filteredHarianRows.sumOf { it.cbm }
}

private data class RebusanColumnMeta(
    val name: String,
    val dataType: String,
    val isAutoIncrement: Boolean,
    val isNullable: Boolean,
    val hasDefault: Boolean,
    val isGenerated: Boolean
)

/**
 * ViewModel khusus layar Aktivitas Rebusan (2 Tab: Planning Sawmill & Input Harian Sawmill)
 * dengan sumber data langsung dari:
 * - `SELECT a.* FROM produksi.rebus_planning a`
 * - `SELECT a.* FROM produksi.rebusan a`
 */
class RebusanViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val sessionDao = db.sessionDao()
    private val supplierDao = db.supplierDao()
    private val repository = AppRepository(
        application,
        sessionDao,
        supplierDao,
        db.timberDao(),
        db.penerimaanDao(),
        db.penjualanDao(),
        db.galaranDao(),
        db.papanDao(),
        db.mdfTebalDao()
    )

    private val _uiState = MutableStateFlow(RebusanUiState())
    val uiState: StateFlow<RebusanUiState> = _uiState.asStateFlow()

    private var initialized = false
    private var periodLoadSeq = 0L

    fun initializeIfNeeded(initialPeriod: SepekanPeriodEntity? = null) {
        if (initialized) {
            if (initialPeriod != null && _uiState.value.selectedPeriod == null) {
                _uiState.update { it.copy(selectedPeriod = initialPeriod) }
            }
            return
        }
        initialized = true
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val cachedPeriods = runCatching { supplierDao.getPeriods() }.getOrDefault(emptyList())
            val initialPeriods = if (cachedPeriods.isNotEmpty()) cachedPeriods else fallbackCurrentMonthPeriods()
            val chosenInitial = initialPeriod
                ?: pickCurrentOrFirstPeriod(initialPeriods)
            _uiState.update {
                it.copy(
                    periods = initialPeriods,
                    selectedPeriod = chosenInitial
                )
            }
            loadPeriodsAndData(preferSelected = chosenInitial)
        }
    }

    fun selectTab(tab: RebusanTab) {
        _uiState.update { it.copy(selectedTab = tab, errorMessage = null) }
    }

    fun selectPlanningTab(tab: PlanningChecklistTab) {
        _uiState.update { it.copy(selectedPlanningTab = tab, errorMessage = null) }
    }

    fun selectPeriod(period: SepekanPeriodEntity) {
        _uiState.update { it.copy(selectedPeriod = period, errorMessage = null) }
        refreshDataForPeriod(period)
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(errorMessage = null, statusMessage = null) }
    }

    fun refreshAll() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            loadPeriodsAndData(preferSelected = _uiState.value.selectedPeriod)
        }
    }

    private fun refreshDataForPeriod(period: SepekanPeriodEntity) {
        val reqSeq = ++periodLoadSeq
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            val planningRes = fetchPlanningRows(period)
            val harianRes = fetchHarianRows(period)
            if (reqSeq != periodLoadSeq) return@launch
            val errors = buildList {
                planningRes.exceptionOrNull()?.message?.let { add("Planning Sawmill: $it") }
                harianRes.exceptionOrNull()?.message?.let { add("Input Harian Sawmill: $it") }
            }
            _uiState.update { state ->
                state.copy(
                    planningRows = if (planningRes.isSuccess) planningRes.getOrDefault(emptyList()) else state.planningRows,
                    harianRows = if (harianRes.isSuccess) harianRes.getOrDefault(emptyList()) else state.harianRows,
                    isLoading = false,
                    errorMessage = errors.joinToString("\n").ifBlank { null }
                )
            }
        }
    }

    private suspend fun fetchPlanningRows(period: SepekanPeriodEntity?): Result<List<RebusPlanningRow>> {
        val ctx = getApplication<Application>()
        if (period != null && period.tglAwal.isNotBlank() && period.tglAkhir.isNotBlank()) {
            val exactSql = """
                select
                    a.*,
                    time_to_sec(timediff(a.selesei, a.mulai)) as durasi,
                    if(coalesce(a.foto1, '') <> '' or coalesce(a.foto2, '') <> '', 1, 0) as fotoada
                from produksi.rebus_planning a
                where date(a.tgl) between ? and ?
                order by a.tgl desc
            """.trimIndent()
            val exactRes = DatabaseHelpers.selQry(
                ctx,
                sessionDao,
                "produksi",
                exactSql,
                listOf(period.tglAwal, period.tglAkhir)
            )
            if (exactRes.isSuccess) {
                return exactRes.map { rows -> rows.map(::mapRebusPlanningRow) }
            }
            val errMsg = exactRes.exceptionOrNull()?.message.orEmpty()
            if (!errMsg.contains("Unknown column", ignoreCase = true)) {
                return Result.failure(
                    exactRes.exceptionOrNull() ?: IllegalStateException("Gagal memuat planning sawmill")
                )
            }
        }
        val fallbackSql = "select a.* from produksi.rebus_planning a"
        return DatabaseHelpers.selQry(ctx, sessionDao, "produksi", fallbackSql)
            .map { rows -> rows.map(::mapRebusPlanningRow) }
    }

    private suspend fun fetchHarianRows(period: SepekanPeriodEntity?): Result<List<RebusanHarianRow>> {
        val ctx = getApplication<Application>()
        if (period != null && period.tglAwal.isNotBlank() && period.tglAkhir.isNotBlank()) {
            val endColCandidates = listOf("jam_selesai", "jam_selesei")
            for (endCol in endColCandidates) {
                val exactSql = """
                    select
                        a.*,
                        if(coalesce(a.photo1, '') <> '' or coalesce(a.photo2, '') <> '', 1, 0) as foto_ada,
                        time_to_sec(timediff(a.$endCol, a.jam_mulai)) as durasi
                    from produksi.rebusan a
                    where date(a.tgl) between ? and ?
                    order by a.tgl
                """.trimIndent()
                val exactRes = DatabaseHelpers.selQry(
                    ctx,
                    sessionDao,
                    "produksi",
                    exactSql,
                    listOf(period.tglAwal, period.tglAkhir)
                )
                if (exactRes.isSuccess) {
                    return exactRes.map { rows -> rows.map(::mapRebusanHarianRow) }
                }
                val errMsg = exactRes.exceptionOrNull()?.message.orEmpty()
                if (!errMsg.contains("Unknown column", ignoreCase = true)) {
                    return Result.failure(
                        exactRes.exceptionOrNull() ?: IllegalStateException("Gagal memuat data rebusan")
                    )
                }
            }
        }
        val fallbackSql = "select a.* from produksi.rebusan a"
        return DatabaseHelpers.selQry(ctx, sessionDao, "produksi", fallbackSql)
            .map { rows -> rows.map(::mapRebusanHarianRow) }
    }

    private suspend fun loadPeriodsAndData(preferSelected: SepekanPeriodEntity?) {
        val periodsRes = runCatching { repository.refreshSepekanPeriods() }
        val loadedPeriods = periodsRes.getOrNull()?.getOrNull()?.takeIf { it.isNotEmpty() }
            ?: _uiState.value.periods.ifEmpty { fallbackCurrentMonthPeriods() }

        val resolvedPeriod = preferSelected?.let { prev ->
            loadedPeriods.firstOrNull { it.wulan.equals(prev.wulan, ignoreCase = true) }
        } ?: pickCurrentOrFirstPeriod(loadedPeriods)

        val reqSeq = ++periodLoadSeq

        val planningRes = fetchPlanningRows(resolvedPeriod)
        val harianRes = fetchHarianRows(resolvedPeriod)

        val planningRows = planningRes.getOrDefault(emptyList())
        val harianRows = harianRes.getOrDefault(emptyList())

        val errors = buildList {
            planningRes.exceptionOrNull()?.message?.let { add("Planning Sawmill: $it") }
            harianRes.exceptionOrNull()?.message?.let { add("Input Harian Sawmill: $it") }
        }

        _uiState.update { state ->
            state.copy(
                periods = loadedPeriods,
                selectedPeriod = resolvedPeriod,
                planningRows = if (planningRes.isSuccess && reqSeq == periodLoadSeq) planningRows else state.planningRows,
                harianRows = if (harianRes.isSuccess && reqSeq == periodLoadSeq) harianRows else state.harianRows,
                isLoading = false,
                errorMessage = errors.joinToString("\n").ifBlank { null },
                statusMessage = if (errors.isEmpty()) {
                    "Data diperbarui: ${planningRows.size} planning, ${harianRows.size} input harian."
                } else {
                    null
                }
            )
        }
    }

    fun savePlanning(input: PlanningFormInput) {
        if (input.namaTugas.trim().isBlank()) {
            _uiState.update { it.copy(errorMessage = "Nama tugas wajib diisi.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, statusMessage = null) }
            val ctx = getApplication<Application>()
            val todayIso = input.tanggal.trim().ifBlank { AppHelpers.todayIsoDate() }
            val hasAnyPhoto = input.foto1.isNotBlank() || input.foto2.isNotBlank() ||
                input.gbr1.isNotBlank() || input.gbr2.isNotBlank() ||
                input.foto1Uri.isNotBlank() || input.foto2Uri.isNotBlank()
            val autoAdaFoto = if (hasAnyPhoto) "ADA" else ""

            var savedKeyCol = input.existing?.idKeyColumn.orEmpty()
            var savedIdRaw = input.existing?.idRawValue.orEmpty()
            var savedRecordId = input.existing?.id ?: 0L
            var cachedColumns: List<RebusanColumnMeta> = emptyList()

            // 1. Simpan/update data utama terlebih dahulu untuk mendapatkan ID asli dari MySQL
            val result = DatabaseHelpers.execTransaction(ctx, sessionDao, "produksi") { conn ->
                val cols = readColumns(conn, "produksi", "rebus_planning")
                require(cols.isNotEmpty()) { "Struktur tabel produksi.rebus_planning tidak ditemukan." }
                cachedColumns = cols
                val writable = cols.filter { !it.isAutoIncrement && !it.isGenerated }
                val values = LinkedHashMap<String, Any?>()

                findCol(writable, "stt", "st", "status", "cek", "check", "selesai", "done")?.let { col ->
                    values[col.name] = formatStatusForColumn(col, input.statusDone)
                }
                findCol(writable, "tugas", "nama_tugas", "task", "pekerjaan", "kegiatan", "nama")?.let { col ->
                    values[col.name] = input.namaTugas.trim()
                }
                findCol(writable, "catatan", "note", "keterangan", "ket")?.let { col ->
                    values[col.name] = input.catatan.trim()
                }
                findCol(writable, "tgl", "tanggal", "date", "tgl_planning")?.let { col ->
                    values[col.name] = formatDateTimeValueForColumn(col, todayIso, input.waktuMulai)
                }
                findCol(writable, "mulai", "waktu_mulai", "jam_mulai", "start")?.let { col ->
                    values[col.name] = formatDateTimeValueForColumn(col, todayIso, input.waktuMulai)
                }
                findCol(writable, "selesei", "selesai", "waktu_selesai", "jam_selesai", "end")?.let { col ->
                    values[col.name] = if (input.waktuSelesai.isBlank()) {
                        if (col.isNullable) null else ""
                    } else {
                        formatDateTimeValueForColumn(col, todayIso, input.waktuSelesai)
                    }
                }
                findCol(writable, "fotoada", "ada_foto", "has_foto", "status_foto")?.let { col ->
                    values[col.name] = autoAdaFoto
                }

                // Pertahankan nilai foto/gambar lama jika user tidak mengganti.
                // Untuk kolom BLOB (gbr1/gbr2), jangan timpa binary image dengan String!
                if (input.foto1Uri.isBlank()) {
                    findExactCol(writable, "foto1", "foto_1", "photo1", "photo_1")?.let { col ->
                        values[col.name] = input.foto1.trim()
                    }
                    findExactCol(writable, "gbr1", "gambar1", "gambar_1")?.let { col ->
                        if (col.dataType in BLOB_TYPES) {
                            val wasCleared = input.existing?.gbr1?.isNotBlank() == true && input.gbr1.isBlank()
                            if (wasCleared) {
                                values[col.name] = if (col.isNullable) null else ByteArray(0)
                            }
                        } else {
                            values[col.name] = input.gbr1.trim()
                        }
                    }
                }
                if (input.foto2Uri.isBlank()) {
                    findExactCol(writable, "foto2", "foto_2", "photo2", "photo_2")?.let { col ->
                        values[col.name] = input.foto2.trim()
                    }
                    findExactCol(writable, "gbr2", "gambar2", "gambar_2")?.let { col ->
                        if (col.dataType in BLOB_TYPES) {
                            val wasCleared = input.existing?.gbr2?.isNotBlank() == true && input.gbr2.isBlank()
                            if (wasCleared) {
                                values[col.name] = if (col.isNullable) null else ByteArray(0)
                            }
                        } else {
                            values[col.name] = input.gbr2.trim()
                        }
                    }
                }

                val existing = input.existing
                if (existing != null && existing.idKeyColumn.isNotBlank() && existing.idRawValue.isNotBlank()) {
                    executeDynamicUpdate(conn, "produksi", "rebus_planning", existing.idKeyColumn, existing.idRawValue, values)
                } else {
                    fillRequiredDefaults(writable, values, todayIso)
                    val insertedId = executeDynamicInsertReturningId(conn, "produksi", "rebus_planning", values)
                    if (insertedId > 0L) {
                        savedRecordId = insertedId
                        savedIdRaw = insertedId.toString()
                        if (savedKeyCol.isBlank()) {
                            savedKeyCol = findExactCol(cols, "id", "ID", "id_planning", "id_rebus_planning")?.name ?: "id"
                        }
                    }
                }
            }

            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Gagal menyimpan Planning Sawmill: ${result.exceptionOrNull()?.message ?: "Terjadi kesalahan"}"
                    )
                }
                return@launch
            }

            // 2. Upload foto baru ke Google Drive (GDRIVE_PLANNING_WEBHOOK_URL) & simpan BLOB ke gbr1/gbr2
            val hhmmss = currentTimeHhMmSs().replace(":", "")
            val photoUpdates = LinkedHashMap<String, Any?>()
            val uploadWarnings = mutableListOf<String>()

            if (input.foto1Uri.isNotBlank()) {
                val uri1 = Uri.parse(input.foto1Uri)
                val (ext1, mime1) = GoogleDriveUploadHelper.resolveImageExtensionAndMime(ctx, uri1)
                val fileName1 = GoogleDriveUploadHelper.buildRebusanPhotoFileName(savedRecordId, "FOTO 1", hhmmss, ext1)
                val existingFileId1 = GoogleDriveUploadHelper.extractDriveFileId(
                    input.foto1.ifBlank { input.existing?.foto1.orEmpty() }
                )
                val replacePrefix1 = if (savedRecordId > 0L) {
                    GoogleDriveUploadHelper.buildRebusanPhotoPrefix(savedRecordId, "FOTO 1")
                } else {
                    null
                }
                val gbr1Col = findExactCol(cachedColumns, "gbr1", "gambar1", "gambar_1")
                if (gbr1Col != null && gbr1Col.dataType in BLOB_TYPES) {
                    val maxBlobBytes = maxBlobBytesForType(gbr1Col.dataType)
                    val blobBytes = GoogleDriveUploadHelper.compressImageForMysqlBlob(ctx, uri1, maxBlobBytes)
                    if (blobBytes != null && blobBytes.isNotEmpty()) {
                        photoUpdates[gbr1Col.name] = blobBytes
                    } else {
                        uploadWarnings.add("Foto 1 gagal dikompres ke kolom BLOB gbr1.")
                    }
                }
                val uploadRes = GoogleDriveUploadHelper.uploadImageToPlanningFolder(
                    context = ctx,
                    imageUri = uri1,
                    fileName = fileName1,
                    mimeType = mime1,
                    existingFileId = existingFileId1,
                    replacePrefix = replacePrefix1
                )
                if (uploadRes.isSuccess) {
                    val driveUrl = uploadRes.getOrThrow()
                    if (gbr1Col != null && gbr1Col.dataType !in BLOB_TYPES) {
                        photoUpdates[gbr1Col.name] = fileName1
                    }
                    findExactCol(cachedColumns, "foto1", "foto_1", "photo1", "photo_1")?.let { photoUpdates[it.name] = driveUrl }
                } else {
                    uploadWarnings.add("Foto 1 ($fileName1): ${uploadRes.exceptionOrNull()?.message ?: "gagal upload"}")
                }
            }

            if (input.foto2Uri.isNotBlank()) {
                val uri2 = Uri.parse(input.foto2Uri)
                val (ext2, mime2) = GoogleDriveUploadHelper.resolveImageExtensionAndMime(ctx, uri2)
                val fileName2 = GoogleDriveUploadHelper.buildRebusanPhotoFileName(savedRecordId, "FOTO 2", hhmmss, ext2)
                val existingFileId2 = GoogleDriveUploadHelper.extractDriveFileId(
                    input.foto2.ifBlank { input.existing?.foto2.orEmpty() }
                )
                val replacePrefix2 = if (savedRecordId > 0L) {
                    GoogleDriveUploadHelper.buildRebusanPhotoPrefix(savedRecordId, "FOTO 2")
                } else {
                    null
                }
                val gbr2Col = findExactCol(cachedColumns, "gbr2", "gambar2", "gambar_2")
                if (gbr2Col != null && gbr2Col.dataType in BLOB_TYPES) {
                    val maxBlobBytes = maxBlobBytesForType(gbr2Col.dataType)
                    val blobBytes = GoogleDriveUploadHelper.compressImageForMysqlBlob(ctx, uri2, maxBlobBytes)
                    if (blobBytes != null && blobBytes.isNotEmpty()) {
                        photoUpdates[gbr2Col.name] = blobBytes
                    } else {
                        uploadWarnings.add("Foto 2 gagal dikompres ke kolom BLOB gbr2.")
                    }
                }
                val uploadRes = GoogleDriveUploadHelper.uploadImageToPlanningFolder(
                    context = ctx,
                    imageUri = uri2,
                    fileName = fileName2,
                    mimeType = mime2,
                    existingFileId = existingFileId2,
                    replacePrefix = replacePrefix2
                )
                if (uploadRes.isSuccess) {
                    val driveUrl = uploadRes.getOrThrow()
                    if (gbr2Col != null && gbr2Col.dataType !in BLOB_TYPES) {
                        photoUpdates[gbr2Col.name] = fileName2
                    }
                    findExactCol(cachedColumns, "foto2", "foto_2", "photo2", "photo_2")?.let { photoUpdates[it.name] = driveUrl }
                } else {
                    uploadWarnings.add("Foto 2 ($fileName2): ${uploadRes.exceptionOrNull()?.message ?: "gagal upload"}")
                }
            }

            if (photoUpdates.isNotEmpty() && savedKeyCol.isNotBlank() && savedIdRaw.isNotBlank()) {
                val updatePhotoRes = DatabaseHelpers.execTransaction(ctx, sessionDao, "produksi") { conn ->
                    executeDynamicUpdate(conn, "produksi", "rebus_planning", savedKeyCol, savedIdRaw, photoUpdates)
                }
                if (updatePhotoRes.isFailure) {
                    uploadWarnings.add("Gagal update kolom foto di database: ${updatePhotoRes.exceptionOrNull()?.message}")
                }
            }

            val baseStatus = if (input.existing != null) {
                "Planning Sawmill berhasil diperbarui."
            } else {
                "Planning Sawmill berhasil ditambahkan."
            }
            _uiState.update {
                it.copy(
                    isSaving = false,
                    statusMessage = baseStatus,
                    errorMessage = if (uploadWarnings.isNotEmpty()) uploadWarnings.joinToString("\n") else null
                )
            }
            loadPeriodsAndData(preferSelected = _uiState.value.selectedPeriod)
        }
    }

    fun togglePlanningStatus(row: RebusPlanningRow) {
        if (row.idKeyColumn.isBlank() || row.idRawValue.isBlank()) return
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val nextDone = !row.statusDone
            val result = DatabaseHelpers.execTransaction(getApplication(), sessionDao, "produksi") { conn ->
                val cols = readColumns(conn, "produksi", "rebus_planning")
                val statusCol = findCol(cols, "stt", "st", "status", "cek", "check", "selesai", "done")
                    ?: throw IllegalStateException("Kolom status pada rebus_planning tidak ditemukan.")
                val values = mapOf(statusCol.name to formatStatusForColumn(statusCol, nextDone))
                executeDynamicUpdate(conn, "produksi", "rebus_planning", row.idKeyColumn, row.idRawValue, values)
            }
            if (result.isSuccess) {
                _uiState.update { it.copy(isSaving = false, statusMessage = "Status tugas diperbarui.") }
                loadPeriodsAndData(preferSelected = _uiState.value.selectedPeriod)
            } else {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Gagal mengubah status: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun deletePlanning(row: RebusPlanningRow) {
        if (row.idKeyColumn.isBlank() || row.idRawValue.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Data tidak memiliki kunci ID untuk dihapus.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val sql = "delete from produksi.rebus_planning where ${quoteIdent(row.idKeyColumn)} = ?"
            val exec = DatabaseHelpers.execSql(getApplication(), sessionDao, "produksi", sql, listOf(row.idRawValue))
            if (exec.success) {
                _uiState.update { it.copy(isSaving = false, statusMessage = "Planning Sawmill berhasil dihapus.") }
                loadPeriodsAndData(preferSelected = _uiState.value.selectedPeriod)
            } else {
                _uiState.update { it.copy(isSaving = false, errorMessage = "Gagal menghapus: ${exec.errorMessage}") }
            }
        }
    }

    fun saveHarian(input: HarianFormInput) {
        if (input.jenisPekerjaan.trim().isBlank()) {
            _uiState.update { it.copy(errorMessage = "Pilih minimal satu Jenis Pekerjaan.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null, statusMessage = null) }
            val ctx = getApplication<Application>()
            val todayIso = input.tanggal.trim().ifBlank { AppHelpers.todayIsoDate() }
            val startTime = normalizeTimeHhMmSs(input.waktuMulai, fallback = currentTimeHhMmSs())
            val endTime = normalizeTimeHhMmSs(input.waktuSelesai, fallback = "")
            val hasAnyPhoto = input.foto1.isNotBlank() || input.foto2.isNotBlank() ||
                input.foto1Uri.isNotBlank() || input.foto2Uri.isNotBlank()
            val autoAdaFoto = if (hasAnyPhoto) "FOTO" else "KEGIATAN LAINNYA"

            // 1. Simpan/update data utama terlebih dahulu untuk mendapatkan ID asli dari MySQL
            var savedKeyCol = input.existing?.idKeyColumn.orEmpty()
            var savedIdRaw = input.existing?.idRawValue.orEmpty()
            var savedRecordId = input.existing?.id ?: 0L
            var cachedColumns: List<RebusanColumnMeta> = emptyList()

            val result = DatabaseHelpers.execTransaction(ctx, sessionDao, "produksi") { conn ->
                val cols = readColumns(conn, "produksi", "rebusan")
                require(cols.isNotEmpty()) { "Struktur tabel produksi.rebusan tidak ditemukan." }
                cachedColumns = cols
                val writable = cols.filter { !it.isAutoIncrement && !it.isGenerated }
                val values = LinkedHashMap<String, Any?>()

                findExactCol(writable, "ada_foto", "kategori", "status_foto")?.let { col ->
                    values[col.name] = autoAdaFoto
                }
                findCol(writable, "kegiatan", "jenis_pekerjaan", "pekerjaan", "jenis", "aktivitas")?.let { col ->
                    values[col.name] = input.jenisPekerjaan.trim()
                }
                findExactCol(writable, "tgl", "tanggal", "date", "tgl_rebus")?.let { col ->
                    values[col.name] = formatDateTimeValueForColumn(col, todayIso, startTime)
                }
                // Waktu Mulai -> jam_mulai (datetime) & mulai (time otomatis)
                findExactCol(writable, "jam_mulai", "waktu_mulai")?.let { col ->
                    values[col.name] = "$todayIso $startTime"
                }
                findExactCol(writable, "mulai")?.let { col ->
                    values[col.name] = startTime
                }
                // Waktu Selesai -> jam_selesai / jam_selesei (datetime) & selesai / selesei (time otomatis)
                findExactCol(writable, "jam_selesai", "jam_selesei", "waktu_selesai")?.let { col ->
                    values[col.name] = if (endTime.isBlank()) {
                        if (col.isNullable) null else ""
                    } else {
                        "$todayIso $endTime"
                    }
                }
                findExactCol(writable, "selesai", "selesei")?.let { col ->
                    values[col.name] = if (endTime.isBlank()) {
                        if (col.isNullable) null else ""
                    } else {
                        endTime
                    }
                }
                findExactCol(writable, "cbm", "volume", "vol")?.let { col ->
                    val parsed = parseDecimalFlexible(input.cbm)
                    values[col.name] = if (col.dataType in FLOAT_TYPES) parsed else input.cbm.trim()
                }
                findCol(writable, "orang", "jml_orang", "jumlah_orang", "pekerja", "personil")?.let { col ->
                    val parsed = input.orang.trim().toIntOrNull()
                    values[col.name] = if (col.dataType in INT_TYPES) (parsed ?: 0) else input.orang.trim()
                }
                findExactCol(writable, "ket", "keterangan", "catatan", "note")?.let { col ->
                    values[col.name] = input.keterangan.trim()
                }
                // Pertahankan nilai foto/gambar lama jika user tidak mengganti.
                // Untuk kolom BLOB (gbr1/gbr2), jangan timpa binary image dengan String!
                if (input.foto1Uri.isBlank()) {
                    findExactCol(writable, "photo1", "photo_1", "foto1", "foto_1")?.let { col ->
                        values[col.name] = input.foto1.trim()
                    }
                    findExactCol(writable, "gbr1", "gambar1", "gambar_1")?.let { col ->
                        if (col.dataType in BLOB_TYPES) {
                            val wasCleared = input.existing?.gbr1?.isNotBlank() == true && input.gbr1.isBlank()
                            if (wasCleared) {
                                values[col.name] = if (col.isNullable) null else ByteArray(0)
                            }
                        } else {
                            values[col.name] = input.gbr1.trim()
                        }
                    }
                }
                if (input.foto2Uri.isBlank()) {
                    findExactCol(writable, "photo2", "photo_2", "foto2", "foto_2")?.let { col ->
                        values[col.name] = input.foto2.trim()
                    }
                    findExactCol(writable, "gbr2", "gambar2", "gambar_2")?.let { col ->
                        if (col.dataType in BLOB_TYPES) {
                            val wasCleared = input.existing?.gbr2?.isNotBlank() == true && input.gbr2.isBlank()
                            if (wasCleared) {
                                values[col.name] = if (col.isNullable) null else ByteArray(0)
                            }
                        } else {
                            values[col.name] = input.gbr2.trim()
                        }
                    }
                }

                val existing = input.existing
                if (existing != null && existing.idKeyColumn.isNotBlank() && existing.idRawValue.isNotBlank()) {
                    executeDynamicUpdate(conn, "produksi", "rebusan", existing.idKeyColumn, existing.idRawValue, values)
                } else {
                    fillRequiredDefaults(writable, values, todayIso)
                    val insertedId = executeDynamicInsertReturningId(conn, "produksi", "rebusan", values)
                    if (insertedId > 0L) {
                        savedRecordId = insertedId
                        savedIdRaw = insertedId.toString()
                        if (savedKeyCol.isBlank()) {
                            savedKeyCol = findExactCol(cols, "id", "ID", "id_rebusan", "id_rebus")?.name ?: "id"
                        }
                    }
                }
            }

            if (result.isFailure) {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Gagal menyimpan Input Harian Sawmill: ${result.exceptionOrNull()?.message ?: "Terjadi kesalahan"}"
                    )
                }
                return@launch
            }

            // 2. Upload foto baru (jika dipilih/dijepret) ke Google Drive dengan format ID.FOTO 1.HHMMSS.ext
            val hhmmss = currentTimeHhMmSs().replace(":", "")
            val photoUpdates = LinkedHashMap<String, Any?>()
            val uploadWarnings = mutableListOf<String>()

            if (input.foto1Uri.isNotBlank()) {
                val uri1 = Uri.parse(input.foto1Uri)
                val (ext1, mime1) = GoogleDriveUploadHelper.resolveImageExtensionAndMime(ctx, uri1)
                val fileName1 = GoogleDriveUploadHelper.buildRebusanPhotoFileName(savedRecordId, "FOTO 1", hhmmss, ext1)
                val existingFileId1 = GoogleDriveUploadHelper.extractDriveFileId(
                    input.foto1.ifBlank { input.existing?.foto1.orEmpty() }
                )
                val replacePrefix1 = if (savedRecordId > 0L) {
                    GoogleDriveUploadHelper.buildRebusanPhotoPrefix(savedRecordId, "FOTO 1")
                } else {
                    null
                }
                val gbr1Col = findExactCol(cachedColumns, "gbr1", "gambar1", "gambar_1")
                if (gbr1Col != null && gbr1Col.dataType in BLOB_TYPES) {
                    val maxBlobBytes = maxBlobBytesForType(gbr1Col.dataType)
                    val blobBytes = GoogleDriveUploadHelper.compressImageForMysqlBlob(ctx, uri1, maxBlobBytes)
                    if (blobBytes != null && blobBytes.isNotEmpty()) {
                        photoUpdates[gbr1Col.name] = blobBytes
                    } else {
                        uploadWarnings.add("Foto 1 gagal dikompres ke kolom BLOB gbr1.")
                    }
                }
                val uploadRes = GoogleDriveUploadHelper.uploadImageToRebusanFolder(
                    context = ctx,
                    imageUri = uri1,
                    fileName = fileName1,
                    mimeType = mime1,
                    existingFileId = existingFileId1,
                    replacePrefix = replacePrefix1
                )
                if (uploadRes.isSuccess) {
                    val driveUrl = uploadRes.getOrThrow()
                    if (gbr1Col != null && gbr1Col.dataType !in BLOB_TYPES) {
                        photoUpdates[gbr1Col.name] = fileName1
                    }
                    findExactCol(cachedColumns, "photo1", "photo_1", "foto1", "foto_1")?.let { photoUpdates[it.name] = driveUrl }
                } else {
                    uploadWarnings.add("Foto 1 ($fileName1): ${uploadRes.exceptionOrNull()?.message ?: "gagal upload"}")
                }
            }

            if (input.foto2Uri.isNotBlank()) {
                val uri2 = Uri.parse(input.foto2Uri)
                val (ext2, mime2) = GoogleDriveUploadHelper.resolveImageExtensionAndMime(ctx, uri2)
                val fileName2 = GoogleDriveUploadHelper.buildRebusanPhotoFileName(savedRecordId, "FOTO 2", hhmmss, ext2)
                val existingFileId2 = GoogleDriveUploadHelper.extractDriveFileId(
                    input.foto2.ifBlank { input.existing?.foto2.orEmpty() }
                )
                val replacePrefix2 = if (savedRecordId > 0L) {
                    GoogleDriveUploadHelper.buildRebusanPhotoPrefix(savedRecordId, "FOTO 2")
                } else {
                    null
                }
                val gbr2Col = findExactCol(cachedColumns, "gbr2", "gambar2", "gambar_2")
                if (gbr2Col != null && gbr2Col.dataType in BLOB_TYPES) {
                    val maxBlobBytes = maxBlobBytesForType(gbr2Col.dataType)
                    val blobBytes = GoogleDriveUploadHelper.compressImageForMysqlBlob(ctx, uri2, maxBlobBytes)
                    if (blobBytes != null && blobBytes.isNotEmpty()) {
                        photoUpdates[gbr2Col.name] = blobBytes
                    } else {
                        uploadWarnings.add("Foto 2 gagal dikompres ke kolom BLOB gbr2.")
                    }
                }
                val uploadRes = GoogleDriveUploadHelper.uploadImageToRebusanFolder(
                    context = ctx,
                    imageUri = uri2,
                    fileName = fileName2,
                    mimeType = mime2,
                    existingFileId = existingFileId2,
                    replacePrefix = replacePrefix2
                )
                if (uploadRes.isSuccess) {
                    val driveUrl = uploadRes.getOrThrow()
                    if (gbr2Col != null && gbr2Col.dataType !in BLOB_TYPES) {
                        photoUpdates[gbr2Col.name] = fileName2
                    }
                    findExactCol(cachedColumns, "photo2", "photo_2", "foto2", "foto_2")?.let { photoUpdates[it.name] = driveUrl }
                } else {
                    uploadWarnings.add("Foto 2 ($fileName2): ${uploadRes.exceptionOrNull()?.message ?: "gagal upload"}")
                }
            }

            if (photoUpdates.isNotEmpty() && savedKeyCol.isNotBlank() && savedIdRaw.isNotBlank()) {
                val updatePhotoRes = DatabaseHelpers.execTransaction(ctx, sessionDao, "produksi") { conn ->
                    executeDynamicUpdate(conn, "produksi", "rebusan", savedKeyCol, savedIdRaw, photoUpdates)
                }
                if (updatePhotoRes.isFailure) {
                    uploadWarnings.add("Gagal update kolom foto di database: ${updatePhotoRes.exceptionOrNull()?.message}")
                }
            }

            val baseStatus = if (input.existing != null) {
                "Input Harian Sawmill berhasil diperbarui."
            } else {
                "Input Harian Sawmill berhasil ditambahkan."
            }
            _uiState.update {
                it.copy(
                    isSaving = false,
                    statusMessage = baseStatus,
                    errorMessage = if (uploadWarnings.isNotEmpty()) uploadWarnings.joinToString("\n") else null
                )
            }
            loadPeriodsAndData(preferSelected = _uiState.value.selectedPeriod)
        }
    }

    fun deleteHarian(row: RebusanHarianRow) {
        if (row.idKeyColumn.isBlank() || row.idRawValue.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Data tidak memiliki kunci ID untuk dihapus.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            val sql = "delete from produksi.rebusan where ${quoteIdent(row.idKeyColumn)} = ?"
            val exec = DatabaseHelpers.execSql(getApplication(), sessionDao, "produksi", sql, listOf(row.idRawValue))
            if (exec.success) {
                _uiState.update { it.copy(isSaving = false, statusMessage = "Input Harian Sawmill berhasil dihapus.") }
                loadPeriodsAndData(preferSelected = _uiState.value.selectedPeriod)
            } else {
                _uiState.update { it.copy(isSaving = false, errorMessage = "Gagal menghapus: ${exec.errorMessage}") }
            }
        }
    }

    private fun readColumns(conn: Connection, schema: String, table: String): List<RebusanColumnMeta> {
        val list = mutableListOf<RebusanColumnMeta>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery("SHOW COLUMNS FROM ${quoteIdent(schema)}.${quoteIdent(table)}").use { rs ->
                while (rs.next()) {
                    val name = rs.getString("Field")?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val rawType = rs.getString("Type")?.lowercase(Locale.ROOT).orEmpty()
                    val extra = rs.getString("Extra").orEmpty()
                    list.add(
                        RebusanColumnMeta(
                            name = name,
                            dataType = rawType.substringBefore("(").trim(),
                            isAutoIncrement = extra.contains("auto_increment", ignoreCase = true),
                            isNullable = rs.getString("Null").equals("YES", ignoreCase = true),
                            hasDefault = rs.getString("Default") != null,
                            isGenerated = extra.contains("generated", ignoreCase = true)
                        )
                    )
                }
            }
        }
        return list
    }

    private fun findExactCol(cols: List<RebusanColumnMeta>, vararg candidates: String): RebusanColumnMeta? {
        for (c in candidates) {
            cols.firstOrNull { it.name.equals(c, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun findCol(cols: List<RebusanColumnMeta>, vararg candidates: String): RebusanColumnMeta? {
        for (c in candidates) {
            cols.firstOrNull { it.name.equals(c, ignoreCase = true) }?.let { return it }
        }
        for (c in candidates) {
            cols.firstOrNull { it.name.contains(c, ignoreCase = true) }?.let { return it }
        }
        return null
    }

    private fun fillRequiredDefaults(
        writable: List<RebusanColumnMeta>,
        values: MutableMap<String, Any?>,
        todayIso: String
    ) {
        for (col in writable) {
            if (!values.containsKey(col.name) && !col.isNullable && !col.hasDefault) {
                values[col.name] = when (col.dataType) {
                    in INT_TYPES -> 0
                    in FLOAT_TYPES -> 0.0
                    in BLOB_TYPES -> ByteArray(0)
                    "date" -> todayIso
                    "datetime", "timestamp" -> "$todayIso 00:00:00"
                    "time" -> "00:00:00"
                    else -> ""
                }
            }
        }
    }

    private fun executeDynamicInsert(
        conn: Connection,
        schema: String,
        table: String,
        values: Map<String, Any?>
    ) {
        executeDynamicInsertReturningId(conn, schema, table, values)
    }

    private fun executeDynamicInsertReturningId(
        conn: Connection,
        schema: String,
        table: String,
        values: Map<String, Any?>
    ): Long {
        require(values.isNotEmpty()) { "Tidak ada kolom yang dapat disimpan ke $schema.$table." }
        val colsSql = values.keys.joinToString(", ") { quoteIdent(it) }
        val placeholders = values.keys.joinToString(", ") { "?" }
        val sql = "insert into ${quoteIdent(schema)}.${quoteIdent(table)} ($colsSql) values ($placeholders)"
        conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
            values.values.forEachIndexed { idx, value -> bindVal(stmt, idx + 1, value) }
            stmt.executeUpdate()
            stmt.generatedKeys.use { rs ->
                if (rs.next()) {
                    val key = rs.getLong(1)
                    if (key > 0L) return key
                }
            }
        }
        conn.createStatement().use { stmt ->
            stmt.executeQuery("SELECT LAST_INSERT_ID()").use { rs ->
                if (rs.next()) return rs.getLong(1)
            }
        }
        return 0L
    }

    private fun executeDynamicUpdate(
        conn: Connection,
        schema: String,
        table: String,
        idColumn: String,
        idValue: String,
        values: Map<String, Any?>
    ) {
        require(values.isNotEmpty()) { "Tidak ada perubahan kolom untuk disimpan." }
        val setClause = values.keys.joinToString(", ") { "${quoteIdent(it)} = ?" }
        val sql = "update ${quoteIdent(schema)}.${quoteIdent(table)} set $setClause where ${quoteIdent(idColumn)} = ?"
        conn.prepareStatement(sql).use { stmt ->
            var idx = 1
            values.values.forEach { bindVal(stmt, idx++, it) }
            bindVal(stmt, idx, idValue)
            stmt.executeUpdate()
        }
    }

    private fun bindVal(stmt: PreparedStatement, index: Int, value: Any?) {
        when (value) {
            null -> stmt.setNull(index, Types.NULL)
            is ByteArray -> stmt.setBytes(index, value)
            is Int -> stmt.setInt(index, value)
            is Long -> stmt.setLong(index, value)
            is Double -> stmt.setDouble(index, value)
            is Boolean -> stmt.setInt(index, if (value) 1 else 0)
            else -> stmt.setString(index, value.toString())
        }
    }

    private fun maxBlobBytesForType(dataType: String): Int {
        return when (dataType.lowercase(Locale.ROOT)) {
            "tinyblob" -> 240
            "mediumblob", "longblob" -> 240_000
            else -> 60_000 // MySQL BLOB limit is 65,535 bytes
        }
    }

    private fun formatStatusForColumn(col: RebusanColumnMeta, done: Boolean): Any {
        return when (col.dataType) {
            in INT_TYPES -> if (done) 1 else 0
            else -> if (done) "1" else "0"
        }
    }

    private fun formatDateTimeValueForColumn(
        col: RebusanColumnMeta,
        isoDate: String,
        rawTimeOrDateTime: String
    ): String {
        val clean = rawTimeOrDateTime.trim().replace(".", ":")
        val timePart = extractTimePart(clean) ?: "00:00:00"
        val datePart = extractIsoDate(clean).ifBlank { isoDate.ifBlank { AppHelpers.todayIsoDate() } }
        return when (col.dataType) {
            "date" -> datePart
            "time" -> timePart
            "datetime", "timestamp" -> "$datePart $timePart"
            else -> clean.ifBlank { "$datePart $timePart" }
        }
    }

    private fun quoteIdent(ident: String): String = "`${ident.replace("`", "")}`"

    private fun pickCurrentOrFirstPeriod(periods: List<SepekanPeriodEntity>): SepekanPeriodEntity? {
        if (periods.isEmpty()) return null
        val today = AppHelpers.todayIsoDate()
        return periods.firstOrNull { today >= it.tglAwal && today <= it.tglAkhir } ?: periods.first()
    }

    private fun fallbackCurrentMonthPeriods(): List<SepekanPeriodEntity> {
        val today = AppHelpers.todayIsoDate()
        val info = AppHelpers.deriveDateGrouping(today)
        val ym = today.take(7)
        return listOf(
            SepekanPeriodEntity(
                wulan = info.wulanLabel,
                tglAwal = "$ym-01",
                tglAkhir = "$ym-31",
                sortOrder = 0
            )
        )
    }

    companion object {
        private val INT_TYPES = setOf("tinyint", "smallint", "mediumint", "int", "integer", "bigint", "bit", "bool", "boolean")
        private val FLOAT_TYPES = setOf("decimal", "numeric", "float", "double", "real")
        private val BLOB_TYPES = setOf("blob", "tinyblob", "mediumblob", "longblob", "binary", "varbinary")
    }
}

/**
 * Memetakan baris dinamis `SELECT a.* FROM produksi.rebus_planning a` ke [RebusPlanningRow].
 */
fun mapRebusPlanningRow(raw: Map<String, String>): RebusPlanningRow {
    val (idCol, idVal) = pickColumnAndValue(raw, listOf("id", "id_planning", "id_rebus_planning", "id_rebus"))
    val (sttCol, sttVal) = pickExactColumnAndValue(raw, "stt")
    val statusRaw: String
    val statusDone: Boolean
    val stt: Int
    if (sttCol.isNotBlank()) {
        statusRaw = sttVal
        statusDone = isTruthyRebusanStatus(sttVal)
        stt = if (statusDone) 1 else 0
    } else {
        val fallbackRaw = pickValue(raw, listOf("st", "status", "cek", "checklist", "is_done", "done", "selesai_st"))
        statusRaw = fallbackRaw
        statusDone = isTruthyRebusanStatus(fallbackRaw)
        stt = if (statusDone) 1 else 0
    }
    val namaTugas = pickValue(raw, listOf("tugas", "nama_tugas", "task", "nama_pekerjaan", "pekerjaan", "kegiatan", "nama"))
    val catatan = pickValue(raw, listOf("catatan", "note", "keterangan", "ket"))
    val waktuMulaiRaw = pickValue(raw, listOf("mulai", "waktu_mulai", "jam_mulai", "start_time", "start"))
    val waktuSelesaiRaw = pickValue(raw, listOf("selesei", "selesai", "waktu_selesai", "jam_selesai", "end_time", "end"))
    val tglRaw = pickValue(raw, listOf("tgl", "tanggal", "date", "tgl_planning", "tgl_tugas", "created_at"))
    val durasiRaw = pickValue(raw, listOf("durasi", "durasi_detik"))
    val (fotoAdaCol, fotoAdaVal) = pickExactColumnAndValue(raw, "fotoada")
    val foto1 = pickValue(raw, listOf("foto1", "foto_1", "photo1", "photo_1"))
    val foto2 = pickValue(raw, listOf("foto2", "foto_2", "photo2", "photo_2"))
    val gbr1 = pickValue(raw, listOf("gbr1", "gambar1", "gambar_1"))
    val gbr2 = pickValue(raw, listOf("gbr2", "gambar2", "gambar_2"))
    val adaFoto = pickValue(raw, listOf("ada_foto", "has_foto", "status_foto"))

    val hasAnyPhoto = foto1.isNotBlank() || foto2.isNotBlank() || gbr1.isNotBlank() || gbr2.isNotBlank()
    val fotoAdaFlag: Int? = if (hasAnyPhoto) {
        1
    } else if (fotoAdaCol.isNotBlank()) {
        if (isTruthyRebusanStatus(fotoAdaVal)) 1 else 0
    } else {
        0
    }

    val durasiDetik = parseDurationSeconds(durasiRaw)
        ?: computeDurationSecondsFromTimes(waktuMulaiRaw, waktuSelesaiRaw)

    val isoDate = extractIsoDate(tglRaw, waktuMulaiRaw, waktuSelesaiRaw)
    return RebusPlanningRow(
        id = idVal.toLongOrNull() ?: 0L,
        idKeyColumn = idCol,
        idRawValue = idVal,
        tanggal = isoDate,
        tanggalDisplay = formatDisplayDate(isoDate),
        statusDone = statusDone,
        stt = stt,
        statusRaw = statusRaw,
        namaTugas = namaTugas,
        catatan = catatan,
        waktuMulai = formatDisplayTime(waktuMulaiRaw),
        waktuSelesai = formatDisplayTime(waktuSelesaiRaw),
        durasiDetik = durasiDetik,
        foto1 = foto1,
        foto2 = foto2,
        gbr1 = gbr1,
        gbr2 = gbr2,
        adaFoto = adaFoto,
        fotoAdaFlag = fotoAdaFlag,
        rawColumns = raw
    )
}

/**
 * Memetakan baris `produksi.rebusan` ke [RebusanHarianRow].
 */
fun mapRebusanHarianRow(raw: Map<String, String>): RebusanHarianRow {
    val (idCol, idVal) = pickColumnAndValue(raw, listOf("id", "id_rebusan", "id_rebus", "id_input"))
    val (fotoAdaCol, fotoAdaVal) = pickExactColumnAndValue(raw, "foto_ada")
    val adaFoto = pickValue(raw, listOf("ada_foto", "kategori", "status_foto", "tipe", "has_foto"))
    val jenisPekerjaan = pickValue(raw, listOf("kegiatan", "jenis_pekerjaan", "pekerjaan", "jenis", "aktivitas", "nama_tugas"))
    val waktuMulaiRaw = pickValue(raw, listOf("jam_mulai", "waktu_mulai", "mulai", "start_time", "start"))
    val waktuSelesaiRaw = pickValue(raw, listOf("jam_selesai", "jam_selesei", "waktu_selesai", "selesai", "selesei", "end_time", "end"))
    val tglRaw = pickValue(raw, listOf("tgl", "tanggal", "date", "tgl_rebus", "tgl_input", "created_at"))
    val cbmRaw = pickValue(raw, listOf("cbm", "volume", "vol"))
    val orang = pickValue(raw, listOf("orang", "jml_orang", "jumlah_orang", "pekerja", "personil", "qty_orang"))
    val keterangan = pickValue(raw, listOf("ket", "keterangan", "catatan", "note"))
    val durasiRaw = pickValue(raw, listOf("durasi", "durasi_detik"))
    val foto1 = pickValue(raw, listOf("photo1", "photo_1", "foto1", "foto_1"))
    val foto2 = pickValue(raw, listOf("photo2", "photo_2", "foto2", "foto_2"))
    val gbr1 = pickValue(raw, listOf("gbr1", "gambar1", "gambar_1"))
    val gbr2 = pickValue(raw, listOf("gbr2", "gambar2", "gambar_2"))

    val fotoAdaFlag: Int? = if (fotoAdaCol.isNotBlank()) {
        if (isTruthyRebusanStatus(fotoAdaVal)) 1 else 0
    } else if (foto1.isNotBlank() || foto2.isNotBlank() || gbr1.isNotBlank() || gbr2.isNotBlank()) {
        1
    } else {
        0
    }

    val durasiDetik = parseDurationSeconds(durasiRaw)
        ?: computeDurationSecondsFromTimes(waktuMulaiRaw, waktuSelesaiRaw)

    val isoDate = extractIsoDate(tglRaw, waktuMulaiRaw, waktuSelesaiRaw)
    return RebusanHarianRow(
        id = idVal.toLongOrNull() ?: 0L,
        idKeyColumn = idCol,
        idRawValue = idVal,
        tanggal = isoDate,
        tanggalDisplay = formatDisplayDate(isoDate),
        adaFoto = adaFoto,
        fotoAdaFlag = fotoAdaFlag,
        jenisPekerjaan = jenisPekerjaan,
        waktuMulai = formatDisplayDateTime(waktuMulaiRaw),
        waktuSelesai = formatDisplayDateTime(waktuSelesaiRaw),
        cbm = parseDecimalFlexible(cbmRaw),
        orang = orang,
        keterangan = keterangan,
        durasiDetik = durasiDetik,
        foto1 = foto1,
        foto2 = foto2,
        gbr1 = gbr1,
        gbr2 = gbr2,
        rawColumns = raw
    )
}

internal fun parseDecimalFlexible(raw: String): Double {
    val clean = raw.trim().replace(" ", "")
    if (clean.isBlank()) return 0.0
    val normalized = if (clean.contains(",") && clean.contains(".")) {
        if (clean.lastIndexOf(',') > clean.lastIndexOf('.')) {
            clean.replace(".", "").replace(",", ".")
        } else {
            clean.replace(",", "")
        }
    } else if (clean.contains(",")) {
        clean.replace(",", ".")
    } else {
        clean
    }
    return normalized.toDoubleOrNull()?.takeIf { it.isFinite() } ?: 0.0
}

private fun parseDurationSeconds(raw: String): Long? {
    val clean = raw.trim()
    if (clean.isBlank()) return null
    clean.toLongOrNull()?.let { return it }
    clean.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { return it.toLong() }
    return null
}

private fun computeDurationSecondsFromTimes(startRaw: String, endRaw: String): Long? {
    val startTime = extractTimePart(startRaw) ?: return null
    val endTime = extractTimePart(endRaw) ?: return null
    fun toSec(hms: String): Long {
        val parts = hms.split(":")
        val h = parts.getOrNull(0)?.toLongOrNull() ?: 0L
        val m = parts.getOrNull(1)?.toLongOrNull() ?: 0L
        val s = parts.getOrNull(2)?.toLongOrNull() ?: 0L
        return h * 3600L + m * 60L + s
    }
    val diff = toSec(endTime) - toSec(startTime)
    return if (diff >= 0L) diff else null
}

internal fun formatDurationSeconds(seconds: Long?): String {
    if (seconds == null || seconds < 0L) return "-"
    val h = seconds / 3600L
    val m = (seconds % 3600L) / 60L
    val s = seconds % 60L
    return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
}

private fun pickExactColumnAndValue(row: Map<String, String>, columnName: String): Pair<String, String> {
    val exact = row.entries.firstOrNull { it.key.trim().equals(columnName, ignoreCase = true) }
    return if (exact != null) exact.key to exact.value.trim() else "" to ""
}

private fun pickColumnAndValue(row: Map<String, String>, candidates: List<String>): Pair<String, String> {
    for (cand in candidates) {
        val exact = row.entries.firstOrNull { it.key.trim().equals(cand, ignoreCase = true) }
        if (exact != null) return exact.key to exact.value.trim()
    }
    for (cand in candidates) {
        val partial = row.entries.firstOrNull { it.key.trim().contains(cand, ignoreCase = true) }
        if (partial != null) return partial.key to partial.value.trim()
    }
    return "" to ""
}

private fun pickValue(row: Map<String, String>, candidates: List<String>): String {
    for (cand in candidates) {
        val exact = row.entries.firstOrNull { it.key.trim().equals(cand, ignoreCase = true) }
        if (exact != null && exact.value.isNotBlank()) return exact.value.trim()
    }
    for (cand in candidates) {
        val partial = row.entries.firstOrNull { it.key.trim().contains(cand, ignoreCase = true) }
        if (partial != null && partial.value.isNotBlank()) return partial.value.trim()
    }
    return ""
}

internal fun isTruthyRebusanStatus(raw: String): Boolean {
    val norm = raw.trim().lowercase(Locale.ROOT)
    return norm in setOf("1", "true", "ya", "y", "yes", "selesai", "done", "ok", "v", "✓", "check", "checked")
}

internal fun extractIsoDate(vararg candidates: String): String {
    val isoRegex = Regex("""(\d{4})[-/](\d{1,2})[-/](\d{1,2})""")
    val dmyRegex = Regex("""(\d{1,2})[-/](\d{1,2})[-/](\d{4})""")
    for (raw in candidates) {
        val clean = raw.trim()
        if (clean.isBlank()) continue
        isoRegex.find(clean)?.let { m ->
            val y = m.groupValues[1]
            val mo = m.groupValues[2].padStart(2, '0')
            val d = m.groupValues[3].padStart(2, '0')
            return "$y-$mo-$d"
        }
        dmyRegex.find(clean)?.let { m ->
            val d = m.groupValues[1].padStart(2, '0')
            val mo = m.groupValues[2].padStart(2, '0')
            val y = m.groupValues[3]
            return "$y-$mo-$d"
        }
    }
    return ""
}

internal fun extractTimePartPublic(raw: String): String? = extractTimePart(raw)

internal fun currentTimeHhMmSs(): String {
    return SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
}

internal fun normalizeTimeHhMmSs(raw: String, fallback: String): String {
    val clean = raw.trim().replace(".", ":")
    if (clean.isBlank()) return fallback
    val extracted = extractTimePart(clean)
    return extracted ?: fallback
}

private fun extractTimePart(raw: String): String? {
    val match = Regex("""(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?""").find(raw) ?: return null
    val hh = match.groupValues[1].toIntOrNull()?.coerceIn(0, 23)?.toString()?.padStart(2, '0') ?: return null
    val mm = match.groupValues[2].toIntOrNull()?.coerceIn(0, 59)?.toString()?.padStart(2, '0') ?: return null
    val ss = match.groupValues[3].ifBlank { "00" }.toIntOrNull()?.coerceIn(0, 59)?.toString()?.padStart(2, '0') ?: "00"
    return "$hh:$mm:$ss"
}

private fun formatDisplayDate(isoDate: String): String {
    if (isoDate.length < 10) return isoDate
    val parts = isoDate.take(10).split("-")
    return if (parts.size == 3) "${parts[2]}/${parts[1]}/${parts[0]}" else isoDate
}

private fun formatDisplayTime(raw: String): String {
    val clean = raw.trim()
    if (clean.isBlank()) return ""
    val time = extractTimePart(clean) ?: return clean
    return time.replace(":", ".")
}

private fun formatDisplayDateTime(raw: String): String {
    val clean = raw.trim().removeSuffix(".0")
    if (clean.isBlank()) return ""
    val iso = extractIsoDate(clean)
    val time = extractTimePart(clean)?.replace(":", ".")
    return when {
        iso.isNotBlank() && time != null -> "${formatDisplayDate(iso)} $time"
        iso.isNotBlank() -> formatDisplayDate(iso)
        time != null -> time
        else -> clean
    }
}
