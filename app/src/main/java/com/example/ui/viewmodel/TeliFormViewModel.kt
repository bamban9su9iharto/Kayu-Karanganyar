package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TimberKayuFilter
import com.example.data.repository.AppRepository
import com.example.helpers.AppHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.math.roundToLong

data class TeliFormUiState(
    val isEditMode: Boolean = false,
    val nota: KayuMasukEntity = KayuMasukEntity(
        kodeNota = "",
        tgl = AppHelpers.todayIsoDate(),
        weekNumber = AppHelpers.deriveDateGrouping(AppHelpers.todayIsoDate()).weekNumber,
        hariLabel = AppHelpers.deriveDateGrouping(AppHelpers.todayIsoDate()).hariLabel,
        wulanLabel = AppHelpers.deriveDateGrouping(AppHelpers.todayIsoDate()).wulanLabel,
        idSup = 0L,
        namaSup = "",
        kodeSup3Digit = "000",
        lokasi = "",
        gudang = "KARANG ANYAR",
        asal = "",
        adminTeli = ""
    ),
    val logs: List<KayuLogEntity> = emptyList(),
    val kayuFilter: TimberKayuFilter = TimberKayuFilter.BAYUR,
    val selectedMasterKayu: String = "Bayur",
    val defaultKayu: String = "Bayur",
    val suppliersPage: List<SupplierEntity> = emptyList(),
    val supplierQuery: String = "",
    val canLoadMoreSuppliers: Boolean = true,
    val isLoadingSuppliers: Boolean = false,
    val supplierLoadError: String? = null,
    val adminTeliOptions: List<String> = emptyList(),
    val isLoadingAdminTeli: Boolean = false,
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val message: String? = null,
    val deletedSuccessfully: Boolean = false
) {
    val isLocked: Boolean get() = nota.syncStatus == SyncStatus.SYNCED_LOCKED
    val availableKayuOptions: List<String> get() = kayuFilter.selectableKayuOptions
    val isMasterKayuLocked: Boolean get() = isLocked || kayuFilter.isMasterKayuLocked
    val validation: AppHelpers.NotaValidationResult
        get() = AppHelpers.validateNotaMandatoryFields(nota, logs)
    val formCaption: String
        get() = when {
            isLocked -> "PENERIMAAN KAYU : ${nota.kodeNota} (TERKUNCI)"
            isEditMode -> "PENERIMAAN KAYU : ${nota.kodeNota}"
            else -> "Nota Baru : Penerimaan $selectedMasterKayu"
        }
}

/**
 * ViewModel untuk form Insert / Modify / Audit Teli Kayu Log (Bayur, Mahoni, Jati).
 * Menegakkan validasi isian bintang (*) serta aturan penguncian penuh pasca-sinkronisasi MySQL.
 */
class TeliFormViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val repository = AppRepository(
        application,
        db.sessionDao(),
        db.supplierDao(),
        db.timberDao(),
        db.penerimaanDao(),
        db.penjualanDao(),
        db.galaranDao(),
        db.papanDao(),
        db.mdfTebalDao()
    )

    private val _uiState = MutableStateFlow(TeliFormUiState())
    val uiState: StateFlow<TeliFormUiState> = _uiState.asStateFlow()

    private var supplierOffset = 0
    private var openedAsExistingNota = false
    private val mutationMutex = Mutex()

    private var currentLoggedInAdminDefault = ""

    fun initializeForm(notaLocalId: Long, initialKayu: String, fallbackAdminName: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, deletedSuccessfully = false, message = null) }
            val cfg = db.sessionDao().getConfig()
            val adminTeliDefault = fallbackAdminName.trim().ifBlank { cfg?.adminTeliKayu.orEmpty().trim() }
            currentLoggedInAdminDefault = adminTeliDefault
            val initialLocalAdmins = (listOf(adminTeliDefault).filter { it.isNotBlank() } + repository.getLocalAdminTeliSuggestions())
                .distinctBy { it.lowercase() }
            val (filter, resolvedWood) = TimberKayuFilter.resolveInitialKayu(initialKayu)

            if (notaLocalId > 0L) {
                val existing = repository.getNotaWithLogs(notaLocalId)
                if (existing != null) {
                    openedAsExistingNota = true
                    val existingWood = existing.logs.firstOrNull()?.kayu?.takeIf { it.isNotBlank() } ?: resolvedWood
                    val existingFilter = if (existing.logs.isNotEmpty()) {
                        TimberKayuFilter.fromNavArg(existingWood)
                    } else {
                        filter
                    }
                    val normalizedWood = existingFilter.selectableKayuOptions.firstOrNull {
                        it.equals(existingWood, ignoreCase = true)
                    } ?: existingWood
                    val baseNota = if (existing.nota.adminTeli.isBlank() && adminTeliDefault.isNotBlank()) {
                        existing.nota.copy(adminTeli = adminTeliDefault)
                    } else {
                        existing.nota
                    }
                    val effectiveNota = if (existing.logs.isNotEmpty()) {
                        baseNota.copy(
                            jmlPcs = existing.logs.size,
                            totalCbm = AppHelpers.sumCbmRoundUp2(existing.logs.map { it.cbmLog }),
                            totalRp = existing.logs.sumOf { it.rpBeli }
                        )
                    } else {
                        baseNota
                    }
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            nota = effectiveNota,
                            logs = existing.logs,
                            kayuFilter = existingFilter,
                            selectedMasterKayu = normalizedWood,
                            defaultKayu = normalizedWood,
                            adminTeliOptions = initialLocalAdmins,
                            isLoading = false
                        )
                    }
                    loadSuppliersInitial()
                    refreshSuppliersList(keepQuery = true)
                    refreshAdminTeliOptions()
                    viewModelScope.launch { runCatching { repository.refreshKayuHargaFromServer() } }
                    viewModelScope.launch { runCatching { repository.refreshKayuCbmFromServer() } }
                    return@launch
                }
            }

            openedAsExistingNota = false

            val today = AppHelpers.todayIsoDate()
            val grp = AppHelpers.deriveDateGrouping(today)
            val generatedNota = repository.generateNextNotaCode(
                supplierThreeDigits = "000",
                kayu = resolvedWood,
                tglIso = today
            )
            _uiState.update {
                it.copy(
                    isEditMode = false,
                    kayuFilter = filter,
                    selectedMasterKayu = resolvedWood,
                    defaultKayu = resolvedWood,
                    adminTeliOptions = initialLocalAdmins,
                    nota = KayuMasukEntity(
                        kodeNota = generatedNota,
                        tgl = today,
                        weekNumber = grp.weekNumber,
                        hariLabel = grp.hariLabel,
                        wulanLabel = grp.wulanLabel,
                        idSup = 0L,
                        namaSup = "",
                        kodeSup3Digit = "000",
                        lokasi = "",
                        gudang = "KARANG ANYAR",
                        asal = "",
                        adminTeli = adminTeliDefault
                    ),
                    logs = emptyList(),
                    isLoading = false
                )
            }
            loadSuppliersInitial()
            refreshSuppliersList(keepQuery = true)
            refreshAdminTeliOptions()
            viewModelScope.launch { runCatching { repository.refreshKayuHargaFromServer() } }
            viewModelScope.launch { runCatching { repository.refreshKayuCbmFromServer() } }
        }
    }

    fun refreshAdminTeliOptions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAdminTeli = true) }
            val fetched = runCatching { repository.fetchAdminTeliSuggestions() }.getOrDefault(emptyList())
            val localFallback = runCatching { repository.getLocalAdminTeliSuggestions() }.getOrDefault(emptyList())
            val seed = listOf(currentLoggedInAdminDefault, _uiState.value.nota.adminTeli.trim())
                .filter { it.isNotBlank() }
            val merged = (fetched + localFallback + seed).distinctBy { it.lowercase() }
            _uiState.update { it.copy(adminTeliOptions = merged, isLoadingAdminTeli = false) }
        }
    }

    fun updateAdminTeli(adminTeli: String) {
        updateHeaderFields(adminTeli = adminTeli)
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private suspend fun loadSuppliersInitial() {
        supplierOffset = 0
        val page = repository.getSuppliersPaged(limit = 7, offset = 0)
        _uiState.update {
            it.copy(
                suppliersPage = page,
                canLoadMoreSuppliers = page.size == 7
            )
        }
    }

    /**
     * Dipanggil saat pengguna menekan "Pilih Supplier..." untuk mengambil daftar supplier
     * terbaru dari server melalui `AppRepository.refreshSuppliers()`.
     */
    fun openSupplierPicker() {
        refreshSuppliersList(keepQuery = false)
    }

    fun refreshSuppliersList(keepQuery: Boolean = false) {
        viewModelScope.launch {
            val activeQuery = if (keepQuery) _uiState.value.supplierQuery else ""
            _uiState.update {
                it.copy(
                    supplierQuery = activeQuery,
                    isLoadingSuppliers = true,
                    supplierLoadError = null
                )
            }
            val refreshRes = repository.refreshSuppliers()
            supplierOffset = 0
            val items = if (activeQuery.isBlank()) {
                repository.getSuppliersPaged(limit = 7, offset = 0)
            } else {
                repository.searchSuppliers(activeQuery)
            }
            _uiState.update {
                it.copy(
                    suppliersPage = items,
                    canLoadMoreSuppliers = activeQuery.isBlank() && items.size == 7,
                    isLoadingSuppliers = false,
                    supplierLoadError = if (refreshRes.isFailure && items.isEmpty()) {
                        refreshRes.exceptionOrNull()?.message ?: "Gagal memuat daftar supplier."
                    } else null
                )
            }
        }
    }

    fun loadMoreSuppliers() {
        if (!_uiState.value.canLoadMoreSuppliers || _uiState.value.supplierQuery.isNotBlank()) return
        viewModelScope.launch {
            val nextOffset = supplierOffset + 7
            val more = repository.getSuppliersPaged(limit = 7, offset = nextOffset)
            if (more.isNotEmpty()) {
                supplierOffset = nextOffset
                _uiState.update {
                    it.copy(
                        suppliersPage = it.suppliersPage + more,
                        canLoadMoreSuppliers = more.size == 7
                    )
                }
            } else {
                _uiState.update { it.copy(canLoadMoreSuppliers = false) }
            }
        }
    }

    fun searchSuppliers(query: String) {
        viewModelScope.launch {
            supplierOffset = 0
            val res = repository.searchSuppliers(query)
            _uiState.update {
                it.copy(
                    supplierQuery = query,
                    suppliersPage = res,
                    canLoadMoreSuppliers = query.isBlank() && res.size == 7
                )
            }
        }
    }

    fun selectMasterKayu(kayu: String) {
        val state = _uiState.value
        if (state.isMasterKayuLocked) return
        val chosen = state.availableKayuOptions.firstOrNull { it.equals(kayu, ignoreCase = true) } ?: return
        _uiState.update { it.copy(selectedMasterKayu = chosen, defaultKayu = chosen) }
        if (!openedAsExistingNota && state.nota.serverId == null) {
            viewModelScope.launch {
                mutationMutex.withLock {
                    val current = _uiState.value
                    val updatedKode = repository.generateNextNotaCode(
                        supplierThreeDigits = current.nota.kodeSup3Digit,
                        kayu = chosen,
                        tglIso = current.nota.tgl
                    )
                    val updatedNota = current.nota.copy(kodeNota = updatedKode)
                    persistDraftIfAlreadyInDbLocked(updatedNota, current.logs)
                    _uiState.update { latest ->
                        if (!latest.isLocked && latest.selectedMasterKayu == chosen && latest.nota.localId == updatedNota.localId) {
                            latest.copy(nota = if (latest.nota.localId > 0L) latest.nota.copy(kodeNota = updatedKode) else updatedNota)
                        } else {
                            latest
                        }
                    }
                }
            }
        }
    }

    fun selectSupplier(supplier: SupplierEntity) {
        if (_uiState.value.isLocked) return
        viewModelScope.launch {
            mutationMutex.withLock {
                val stateBefore = _uiState.value
                val shouldRegenCode = !openedAsExistingNota && stateBefore.nota.serverId == null
                val instantNotaCode = if (shouldRegenCode) {
                    repository.generateNextNotaCode(
                        supplierThreeDigits = supplier.kodeSup3Digit,
                        kayu = stateBefore.selectedMasterKayu,
                        tglIso = stateBefore.nota.tgl
                    )
                } else {
                    stateBefore.nota.kodeNota
                }

                // Isi data supplier terlebih dahulu agar langsung tampil responsif
                val namaSupFormatted = "${supplier.namaSup} ${supplier.kodeSup3Digit}".trim()
                val instantNota = stateBefore.nota.copy(
                    idSup = supplier.idSup,
                    namaSup = namaSupFormatted,
                    kodeSup3Digit = supplier.kodeSup3Digit,
                    kodeNota = instantNotaCode,
                    lokasi = supplier.lastLokasi.ifBlank { stateBefore.nota.lokasi },
                    asal = supplier.lastAsal.ifBlank { stateBefore.nota.asal }
                )
                val instantLogs = refreshLogsComputedFields(instantNota, stateBefore.logs)
                _uiState.update { state ->
                    state.copy(nota = instantNota, logs = instantLogs)
                }

                // Lengkapi lokasi & asal terakhir langsung dari transaksi supplier terakhir di server
                val (lastLokasi, lastAsal) = repository.fetchLastSupplierLokasiAndAsal(supplier.idSup)
                val current = _uiState.value
                if (current.nota.idSup == supplier.idSup) {
                    val finalizedNota = current.nota.copy(
                        lokasi = lastLokasi.ifBlank { current.nota.lokasi },
                        asal = lastAsal.ifBlank { current.nota.asal }
                    )
                    val finalizedLogs = refreshLogsComputedFields(finalizedNota, current.logs)
                    val persisted = persistDraftIfAlreadyInDbLocked(finalizedNota, finalizedLogs)
                    _uiState.update { latest ->
                        if (latest.nota.idSup != supplier.idSup) return@update latest
                        latest.copy(
                            nota = persisted?.nota ?: finalizedNota,
                            logs = persisted?.logs ?: finalizedLogs
                        )
                    }
                }
            }
        }
    }

    fun updateHeaderFields(
        tgl: String? = null,
        lokasi: String? = null,
        gudang: String? = null,
        asal: String? = null,
        adminTeli: String? = null
    ) {
        if (_uiState.value.isLocked) return
        val prevTgl = _uiState.value.nota.tgl
        _uiState.update { state ->
            val nextTgl = tgl ?: state.nota.tgl
            val grp = AppHelpers.deriveDateGrouping(nextTgl)
            val nextNota = state.nota.copy(
                tgl = nextTgl,
                weekNumber = grp.weekNumber,
                hariLabel = grp.hariLabel,
                wulanLabel = grp.wulanLabel,
                lokasi = lokasi ?: state.nota.lokasi,
                gudang = gudang ?: state.nota.gudang,
                asal = asal ?: state.nota.asal,
                adminTeli = adminTeli ?: state.nota.adminTeli
            )
            state.copy(
                nota = nextNota,
                logs = refreshLogsComputedFields(nextNota, state.logs)
            )
        }
        val stateAfter = _uiState.value
        val validNewYear = tgl != null && tgl.trim().take(4).let { it.length == 4 && it.all(Char::isDigit) }
        val yearChanged = validNewYear &&
            !openedAsExistingNota &&
            stateAfter.nota.serverId == null &&
            AppHelpers.extractYearFromIsoDate(prevTgl).first != AppHelpers.extractYearFromIsoDate(tgl!!).first

        if (yearChanged || stateAfter.nota.localId > 0L) {
            viewModelScope.launch {
                mutationMutex.withLock {
                    val latestState = _uiState.value
                    if (latestState.isLocked) return@withLock
                    var targetNota = latestState.nota
                    if (yearChanged && tgl != null && !openedAsExistingNota && targetNota.serverId == null) {
                        val updatedKode = repository.generateNextNotaCode(
                            supplierThreeDigits = targetNota.kodeSup3Digit,
                            kayu = latestState.selectedMasterKayu,
                            tglIso = tgl
                        )
                        targetNota = targetNota.copy(kodeNota = updatedKode)
                    }
                    val refreshedLogs = refreshLogsComputedFields(targetNota, latestState.logs)
                    val persisted = persistDraftIfAlreadyInDbLocked(targetNota, refreshedLogs)
                    _uiState.update { current ->
                        current.copy(
                            nota = persisted?.nota ?: targetNota,
                            logs = persisted?.logs ?: refreshedLogs
                        )
                    }
                }
            }
        }
    }

    /**
     * Menambahkan batang log baru dengan kode_log otomatis, barcode 13 digit,
     * CBM terhitung otomatis, nilai default (`uid_matitem`, `fcode`, `kode`, `keterangan`),
     * serta langsung memicu pembaruan `jml` & `cbm` pada master `kayu_masuk` di SQLite.
     */
    fun addLogItem(
        kayu: String,
        tipeLog: String,
        panjang: Double,
        diameter: Double,
        customRpBeli: Double? = null,
        customKodeLog: String? = null,
        customRpJual: Double? = null,
        kategori: String = "-",
        panjangKayu: Double = 0.0
    ) {
        if (_uiState.value.isLocked) {
            _uiState.update { it.copy(message = "Nota terkunci, detail tidak dapat ditambah.") }
            return
        }
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                val currentLogs = state.logs
                val cleanCustomKode = customKodeLog?.trim()?.takeIf { it.isNotBlank() }
                val kodeLog = cleanCustomKode ?: run {
                    val cleanKayu = kayu.trim()
                    val inMemoryCodes = currentLogs
                        .filter { it.kayu.trim().equals(cleanKayu, ignoreCase = true) }
                        .mapNotNull { it.kodeLog.trim().takeIf(String::isNotBlank) }
                    val generatedKode = repository.generateNextKodeLog(cleanKayu, 0)
                    val inMemoryBest = AppHelpers.pickHighestKodeLog(inMemoryCodes)
                    val generatedParsed = AppHelpers.parseKodeLogParts(generatedKode)
                    if (inMemoryBest != null && (generatedParsed == null || inMemoryBest.number >= generatedParsed.number)) {
                        AppHelpers.formatIncrementedKodeLog(inMemoryBest, increment = 1)
                    } else {
                        generatedKode
                    }
                }
                val normalizedKategori = if (kategori.trim().equals("Kempleng", ignoreCase = true)) {
                    "Kempleng"
                } else {
                    "-"
                }
                val rawCbm = if (normalizedKategori == "Kempleng") {
                    if (panjangKayu <= 0.0) {
                        _uiState.update {
                            it.copy(message = "Panjang Kayu wajib diisi untuk kategori Kempleng.")
                        }
                        return@withLock
                    }
                    AppHelpers.calculateCbmLogKempleng(
                        panjang = panjang,
                        diameter = diameter,
                        panjangKayu = panjangKayu
                    )
                } else {
                    repository.lookupKayuCbm(panjang = panjang, diameter = diameter)
                        .cbm
                        .takeIf { it > 0.0 }
                        ?: AppHelpers.calculateCbmLog(panjang, diameter)
                }
                val cbm = AppHelpers.roundUpCbm2(rawCbm)
                if (cbm <= 0.0) {
                    _uiState.update { it.copy(message = "Nilai CBM tidak valid (0). Periksa panjang dan diameter.") }
                    return@withLock
                }
                val hargaRate = if (customRpBeli == null || customRpJual == null) {
                    repository.lookupKayuHarga(kayu = kayu, tipeLog = tipeLog)
                } else {
                    AppRepository.KayuHargaRate()
                }
                val rpBeli = customRpBeli ?: AppHelpers.calculateHargaFromCbm(cbm, hargaRate.hargaBeli)
                val rpJual = customRpJual ?: AppHelpers.calculateHargaFromCbm(cbm, hargaRate.hargaJual)
                val existingBarcodes = currentLogs.map { it.nomerBarcode }.toSet()
                var previewIdSeed = (currentLogs.maxOfOrNull { it.localId } ?: 0L) + 1L
                var barcode = AppHelpers.buildKayuLogNomer(previewIdSeed)
                while (barcode in existingBarcodes) {
                    previewIdSeed += 1L
                    barcode = AppHelpers.buildKayuLogNomer(previewIdSeed)
                }

                val newLog = KayuLogEntity(
                    notaLocalId = state.nota.localId,
                    kodeLog = kodeLog,
                    nomerBarcode = barcode,
                    kayu = kayu,
                    tipeLog = tipeLog,
                    panjang = panjang,
                    diameter = diameter,
                    cbmLog = cbm,
                    rpBeli = rpBeli,
                    rpJual = rpJual,
                    fcode = AppHelpers.buildKayuLogFcode(barcode),
                    keterangan = AppHelpers.buildKayuLogKeterangan(
                        namaSupplier = state.nota.namaSup,
                        gudang = state.nota.gudang,
                        lokasi = state.nota.lokasi
                    ),
                    syncStatus = state.nota.syncStatus,
                    kategori = normalizedKategori
                )
                val updatedLogs = currentLogs + newLog
                recalculateTotalsAndUpdate(updatedLogs)

                // Trigger otomatis: simpan detail ke SQLite & perbarui master kayu_masuk (jml & cbm)
                val latestState = _uiState.value
                val saveRes = repository.saveLocalNota(latestState.nota, latestState.logs)
                if (saveRes.isSuccess) {
                    val saved = saveRes.getOrThrow()
                    val fresh = repository.getNotaWithLogs(saved.localId)
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            nota = fresh?.nota ?: saved,
                            logs = fresh?.logs ?: latestState.logs
                        )
                    }
                }
            }
        }
    }

    suspend fun previewNextKodeLog(kayu: String): String {
        val cleanKayu = kayu.trim()
        val inMemoryCodes = _uiState.value.logs
            .filter { it.kayu.trim().equals(cleanKayu, ignoreCase = true) }
            .mapNotNull { it.kodeLog.trim().takeIf(String::isNotBlank) }
        val generatedKode = repository.generateNextKodeLog(cleanKayu, 0)
        val inMemoryBest = AppHelpers.pickHighestKodeLog(inMemoryCodes)
        val generatedParsed = AppHelpers.parseKodeLogParts(generatedKode)
        return if (inMemoryBest != null && (generatedParsed == null || inMemoryBest.number >= generatedParsed.number)) {
            AppHelpers.formatIncrementedKodeLog(inMemoryBest, increment = 1)
        } else {
            generatedKode
        }
    }

    suspend fun previewKayuCbm(panjang: Double, diameter: Double): AppRepository.KayuCbmLookupResult {
        return repository.lookupKayuCbm(panjang, diameter)
    }

    suspend fun previewKayuHargaRate(kayu: String, tipeLog: String): AppRepository.KayuHargaRate {
        return repository.lookupKayuHarga(kayu, tipeLog)
    }

    suspend fun previewNextPrice(kayu: String, tipeLog: String): Double {
        return repository.lookupKayuHarga(kayu, tipeLog).hargaBeli
    }

    fun updateLogItem(
        index: Int,
        tipeLog: String,
        panjang: Double,
        diameter: Double,
        rpBeli: Double,
        rpJual: Double? = null,
        kategori: String? = null,
        panjangKayu: Double = 0.0
    ) {
        if (_uiState.value.isLocked) return
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                val current = state.logs.toMutableList()
                if (index !in current.indices) return@withLock
                val old = current[index]
                val effectiveId = old.serverId ?: old.localId.takeIf { it > 0L }
                val updatedNomer = effectiveId?.let { AppHelpers.buildKayuLogNomer(it) } ?: old.nomerBarcode
                val rawKategori = kategori ?: old.kategori
                val normalizedKategori = if (rawKategori.trim().equals("Kempleng", ignoreCase = true)) {
                    "Kempleng"
                } else {
                    "-"
                }
                val rawCbm = if (normalizedKategori == "Kempleng") {
                    if (panjangKayu <= 0.0) {
                        _uiState.update {
                            it.copy(message = "Panjang Kayu wajib diisi untuk kategori Kempleng.")
                        }
                        return@withLock
                    }
                    AppHelpers.calculateCbmLogKempleng(
                        panjang = panjang,
                        diameter = diameter,
                        panjangKayu = panjangKayu
                    )
                } else {
                    repository.lookupKayuCbm(panjang = panjang, diameter = diameter)
                        .cbm
                        .takeIf { it > 0.0 }
                        ?: AppHelpers.calculateCbmLog(panjang, diameter)
                }
                val cbm = AppHelpers.roundUpCbm2(rawCbm)
                if (cbm <= 0.0) {
                    _uiState.update { it.copy(message = "Nilai CBM tidak valid (0). Periksa panjang dan diameter.") }
                    return@withLock
                }
                val resolvedRpJual = rpJual ?: AppHelpers.calculateHargaFromCbm(
                    cbm,
                    repository.lookupKayuHarga(old.kayu, tipeLog).hargaJual
                )
                current[index] = old.copy(
                    nomerBarcode = updatedNomer,
                    tipeLog = tipeLog,
                    panjang = panjang,
                    diameter = diameter,
                    cbmLog = cbm,
                    rpBeli = rpBeli,
                    rpJual = resolvedRpJual,
                    fcode = old.fcode.ifBlank { AppHelpers.buildKayuLogFcode(updatedNomer) },
                    keterangan = AppHelpers.buildKayuLogKeterangan(
                        namaSupplier = state.nota.namaSup,
                        gudang = state.nota.gudang,
                        lokasi = state.nota.lokasi
                    ),
                    kategori = normalizedKategori
                )
                recalculateTotalsAndUpdate(current)
                val persisted = persistDraftIfAlreadyInDbLocked(_uiState.value.nota, current)
                if (persisted != null) {
                    _uiState.update { it.copy(nota = persisted.nota, logs = persisted.logs) }
                }
            }
        }
    }

    fun removeLogItem(index: Int) {
        if (_uiState.value.isLocked) {
            _uiState.update { it.copy(message = "Nota terkunci, detail tidak dapat dihapus.") }
            return
        }
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                val current = state.logs.toMutableList()
                if (index !in current.indices) return@withLock
                current.removeAt(index)
                recalculateTotalsAndUpdate(current)
                val persisted = persistDraftIfAlreadyInDbLocked(_uiState.value.nota, current)
                if (persisted != null) {
                    _uiState.update { it.copy(nota = persisted.nota, logs = persisted.logs) }
                }
            }
        }
    }

    private fun refreshLogsComputedFields(
        nota: KayuMasukEntity,
        logs: List<KayuLogEntity>
    ): List<KayuLogEntity> {
        if (logs.isEmpty()) return logs
        val ket = AppHelpers.buildKayuLogKeterangan(nota.namaSup, nota.gudang, nota.lokasi)
        return logs.map { log ->
            val effectiveId = log.serverId ?: log.localId.takeIf { it > 0L }
            val resolvedNomer = effectiveId?.let { AppHelpers.buildKayuLogNomer(it) } ?: log.nomerBarcode
            log.copy(
                nomerBarcode = resolvedNomer,
                uidMatitem = effectiveId?.toString() ?: log.uidMatitem,
                fcode = log.fcode.ifBlank { AppHelpers.buildKayuLogFcode(resolvedNomer) },
                kode = effectiveId?.let { AppHelpers.buildKayuLogKode(it) } ?: log.kode,
                keterangan = ket
            )
        }
    }

    private suspend fun persistDraftIfAlreadyInDbLocked(
        nota: KayuMasukEntity,
        logs: List<KayuLogEntity>
    ) = if (nota.localId > 0L) {
        val res = repository.saveLocalNota(nota, logs)
        if (res.isSuccess) repository.getNotaWithLogs(res.getOrThrow().localId) else null
    } else {
        null
    }

    private fun recalculateTotalsAndUpdate(updatedLogs: List<KayuLogEntity>) {
        val totalPcs = updatedLogs.size
        val totalCbm = AppHelpers.sumCbmRoundUp2(updatedLogs.map { it.cbmLog })
        val totalRp = updatedLogs.sumOf { it.rpBeli }
        _uiState.update { state ->
            state.copy(
                logs = updatedLogs,
                nota = state.nota.copy(
                    jmlPcs = totalPcs,
                    totalCbm = totalCbm,
                    totalRp = totalRp
                )
            )
        }
    }

    fun saveToLocalSqlite() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                val res = repository.saveLocalNota(state.nota, state.logs)
                if (res.isSuccess) {
                    val saved = res.getOrThrow()
                    val fresh = repository.getNotaWithLogs(saved.localId)
                    val valRes = AppHelpers.validateNotaMandatoryFields(saved, fresh?.logs ?: state.logs)
                    val infoMsg = if (valRes.isCompleteForServer) {
                        "Nota tersimpan dan siap dikirim ke pusat data."
                    } else {
                        "Nota tersimpan sementara. Lengkapi isian (*) sebelum mengirim data: ${valRes.missingFields.joinToString(", ")}"
                    }
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            nota = fresh?.nota ?: saved,
                            logs = fresh?.logs ?: state.logs,
                            message = infoMsg
                        )
                    }
                } else {
                    _uiState.update { it.copy(message = res.exceptionOrNull()?.message) }
                }
            }
        }
    }

    fun syncOnlineAndLock() {
        viewModelScope.launch {
            mutationMutex.withLock {
                _uiState.update { it.copy(isSyncing = true, message = null) }
                val state = _uiState.value
                val saveRes = repository.saveLocalNota(state.nota, state.logs)
                if (saveRes.isFailure) {
                    _uiState.update {
                        it.copy(isSyncing = false, message = saveRes.exceptionOrNull()?.message)
                    }
                    return@withLock
                }
                val savedNota = saveRes.getOrThrow()
                val syncRes = repository.syncNotaToMySql(savedNota.localId)
                if (syncRes.isSuccess) {
                    val locked = syncRes.getOrThrow()
                    val fresh = repository.getNotaWithLogs(locked.localId)
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            isSyncing = false,
                            nota = fresh?.nota ?: locked,
                            logs = fresh?.logs ?: state.logs,
                            message = "Data berhasil dikirim! Nota kini TERKUNCI PENUH untuk audit."
                        )
                    }
                } else {
                    val fresh = repository.getNotaWithLogs(savedNota.localId)
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            isSyncing = false,
                            nota = fresh?.nota ?: savedNota,
                            logs = fresh?.logs ?: state.logs,
                            message = "Disimpan sementara di perangkat (pengiriman gagal): ${syncRes.exceptionOrNull()?.message}"
                        )
                    }
                }
            }
        }
    }

    fun deleteNota() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val id = _uiState.value.nota.localId
                if (id <= 0L) {
                    _uiState.update { it.copy(deletedSuccessfully = true) }
                    return@withLock
                }
                val res = repository.deleteLocalNota(id)
                if (res.isSuccess) {
                    _uiState.update { it.copy(deletedSuccessfully = true) }
                } else {
                    _uiState.update { it.copy(message = res.exceptionOrNull()?.message) }
                }
            }
        }
    }
}
