package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanJenis
import com.example.data.local.PenjualanKayuLogDetailEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.AppRepository
import com.example.data.repository.AvailableKayuLogOption
import com.example.data.repository.FournisseurBuyerOption
import com.example.helpers.AppHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class JualValidationResult(
    val missingFields: List<String>
) {
    val isCompleteForServer: Boolean get() = missingFields.isEmpty()
}

val JUAL_KAYU_FILTER_OPTIONS = listOf("BAYUR", "STANDART", "GALARAN", "JATI")

data class JualFormUiState(
    val isEditMode: Boolean = false,
    val selectedFilterKayu: String = "BAYUR",
    val master: PenjualanEntity = PenjualanEntity(
        jenisPenjualan = PenjualanJenis.KAYU.key,
        kodeDokumen = "",
        tanggal = AppHelpers.todayIsoDate(),
        tglGraji = AppHelpers.todayIsoDate(),
        lokasiGraji = "",
        gudang = "KARANG ANYAR",
        idPeng = 0L,
        pembeli = "",
        spesifikasi = "0 Log",
        jumlah = 0.0,
        satuan = "m³",
        nilaiRp = 0.0,
        catatan = "",
        operatorNama = "",
        syncStatus = SyncStatus.LOCAL_DRAFT
    ),
    val logs: List<PenjualanKayuLogDetailEntity> = emptyList(),
    val removedServerLogIds: List<Long> = emptyList(),
    val allBuyers: List<FournisseurBuyerOption> = emptyList(),
    val buyerQuery: String = "",
    val isLoadingBuyers: Boolean = false,
    val buyerLoadError: String? = null,
    val adminTeliOptions: List<String> = emptyList(),
    val isLoadingAdminTeli: Boolean = false,
    val availableLogs: List<AvailableKayuLogOption> = emptyList(),
    val availableLogQuery: String = "",
    val isLoadingAvailableLogs: Boolean = false,
    val availableLogError: String? = null,
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val message: String? = null,
    val savedSuccessfully: Boolean = false,
    val deletedSuccessfully: Boolean = false
) {
    val isLocked: Boolean get() = master.syncStatus == SyncStatus.SYNCED_LOCKED
    val isEditExistingServer: Boolean get() = master.serverId != null && master.serverId > 0L

    val totalPcs: Int get() = logs.size
    val totalCbm: Double get() = AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog })
    val totalRp: Double get() = logs.sumOf { it.rpJual }
    val tipeSummary: String get() = AppHelpers.buildPenjualanKayuTipeSummary(logs)

    val filteredBuyers: List<FournisseurBuyerOption>
        get() {
            val q = buyerQuery.trim()
            return if (q.isBlank()) allBuyers
            else allBuyers.filter {
                it.displayLabel.contains(q, ignoreCase = true) ||
                    it.nama.contains(q, ignoreCase = true) ||
                    it.idPeng.toString().contains(q)
            }
        }

    val validation: JualValidationResult
        get() {
            val missing = mutableListOf<String>()
            if (master.idPeng <= 0L || master.pembeli.isBlank()) missing.add("Pembeli / id_peng (*)")
            if (master.tanggal.isBlank()) missing.add("Tanggal Nota (*)")
            if (logs.isEmpty()) missing.add("Minimal 1 Detail Kayu Log (*)")
            return JualValidationResult(missing)
        }

    val formCaption: String
        get() = when {
            isLocked -> "PENJUALAN KAYU : ${master.kodeDokumen} (TERKUNCI)"
            isEditMode && master.kodeDokumen.isNotBlank() -> "PENJUALAN KAYU : ${master.kodeDokumen}"
            else -> "Nota Baru : Penjualan Kayu Log"
        }
}

/**
 * ViewModel untuk halaman penuh Insert / Modify / Audit Penjualan Kayu Log (`JualFormScreen`),
 * mengikuti pola arsitektur `TeliFormViewModel`.
 * - Master: `produksi.kayu_jual` (`id_peng` dari `akses.fournisseur`, `admin_teli` combobox/manual)
 * - Detail: pemilihan `kode_log` dari `produksi.kayu_log where id_jual = 0` dan update `id_jual = master.id`.
 */
class JualFormViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val penjualanDao = db.penjualanDao()
    private val repository = AppRepository(
        application,
        db.sessionDao(),
        db.supplierDao(),
        db.timberDao(),
        db.penerimaanDao(),
        penjualanDao,
        db.galaranDao(),
        db.papanDao(),
        db.mdfTebalDao()
    )

    private val _uiState = MutableStateFlow(JualFormUiState())
    val uiState: StateFlow<JualFormUiState> = _uiState.asStateFlow()

    private val mutationMutex = Mutex()
    private var openedAsExistingNota = false
    private var currentLoggedInAdminDefault = ""

    fun initializeForm(penjualanLocalId: Long, fallbackAdminName: String = "") {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    savedSuccessfully = false,
                    deletedSuccessfully = false,
                    message = null
                )
            }
            val cfg = db.sessionDao().getConfig()
            val adminDefault = fallbackAdminName.trim().ifBlank { cfg?.adminTeliKayu.orEmpty().trim() }
            currentLoggedInAdminDefault = adminDefault

            val localAdmins = runCatching {
                penjualanDao.getDistinctOperatorsByJenis(PenjualanJenis.KAYU.key)
            }.getOrDefault(emptyList())
            val initialAdmins = (listOf(adminDefault).filter { it.isNotBlank() } + localAdmins)
                .distinctBy { it.lowercase() }

            if (penjualanLocalId > 0L) {
                val existing = penjualanDao.getById(penjualanLocalId)
                if (existing != null) {
                    openedAsExistingNota = true
                    val localLogs = penjualanDao.getKayuLogDetailsForMaster(existing.localId)
                    val logs = if (localLogs.isNotEmpty()) {
                        localLogs
                    } else if (existing.serverId != null && existing.serverId > 0L) {
                        runCatching { repository.fetchPenjualanKayuDetails(existing).getOrDefault(emptyList()) }
                            .getOrDefault(emptyList())
                    } else {
                        emptyList()
                    }
                    val effectiveMaster = existing.copy(
                        operatorNama = existing.operatorNama.ifBlank { adminDefault },
                        gudang = existing.gudang.ifBlank { "KARANG ANYAR" },
                        tglGraji = existing.tglGraji.ifBlank { existing.tanggal },
                        jumlah = if (logs.isNotEmpty()) AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog }) else AppHelpers.roundUpCbm2(existing.jumlah),
                        nilaiRp = if (logs.isNotEmpty()) logs.sumOf { it.rpJual } else existing.nilaiRp,
                        spesifikasi = AppHelpers.buildPenjualanKayuTipeSummary(logs).ifBlank {
                            existing.spesifikasi.ifBlank { "${logs.size} Log" }
                        }
                    )
                    val inferredKayu = logs.firstOrNull()?.kayu?.trim()?.uppercase()
                        ?.takeIf { it in JUAL_KAYU_FILTER_OPTIONS }
                        ?: "BAYUR"
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            selectedFilterKayu = inferredKayu,
                            master = effectiveMaster,
                            logs = logs,
                            removedServerLogIds = emptyList(),
                            adminTeliOptions = initialAdmins,
                            isLoading = false
                        )
                    }
                    refreshBuyers(keepQuery = true)
                    refreshAdminTeliOptions()
                    return@launch
                }
            }

            openedAsExistingNota = false
            val today = AppHelpers.todayIsoDate()
            val localLatestAdmin = runCatching {
                penjualanDao.getLatestOperatorByJenis(PenjualanJenis.KAYU.key)?.trim().orEmpty()
            }.getOrDefault("")
            val initialAdmin = localLatestAdmin.ifBlank { adminDefault }
            val generatedCode = runCatching {
                repository.generateNextPenjualanKayuCode(today, idPeng = 0L)
            }.getOrDefault("BK-${AppHelpers.extractYearFromIsoDate(today).second}-001")

            _uiState.update {
                it.copy(
                    isEditMode = false,
                    selectedFilterKayu = "BAYUR",
                    master = PenjualanEntity(
                        jenisPenjualan = PenjualanJenis.KAYU.key,
                        kodeDokumen = generatedCode,
                        tanggal = today,
                        tglGraji = today,
                        lokasiGraji = "",
                        gudang = "KARANG ANYAR",
                        idPeng = 0L,
                        pembeli = "",
                        spesifikasi = "0 Log",
                        jumlah = 0.0,
                        satuan = "m³",
                        nilaiRp = 0.0,
                        catatan = "",
                        operatorNama = initialAdmin,
                        syncStatus = SyncStatus.LOCAL_DRAFT
                    ),
                    logs = emptyList(),
                    removedServerLogIds = emptyList(),
                    adminTeliOptions = (listOf(initialAdmin).filter { a -> a.isNotBlank() } + initialAdmins)
                        .distinctBy { a -> a.lowercase() },
                    isLoading = false
                )
            }
            refreshBuyers(keepQuery = true)
            refreshAdminTeliOptions()
            // Perbarui default admin_teli dari data terakhir yg diinput di produksi.kayu_jual
            viewModelScope.launch {
                val serverLatestAdmin = runCatching { repository.fetchLatestPenjualanAdminTeli() }.getOrDefault("")
                if (serverLatestAdmin.isNotBlank()) {
                    _uiState.update { latest ->
                        val shouldApplyDefault = !openedAsExistingNota &&
                            latest.master.serverId == null &&
                            latest.master.operatorNama.trim().equals(initialAdmin.trim(), ignoreCase = true)
                        latest.copy(
                            master = if (shouldApplyDefault) latest.master.copy(operatorNama = serverLatestAdmin) else latest.master,
                            adminTeliOptions = (listOf(serverLatestAdmin) + latest.adminTeliOptions)
                                .distinctBy { it.lowercase() }
                        )
                    }
                }
            }
        }
    }

    fun openBuyerPicker() {
        refreshBuyers(keepQuery = false)
    }

    fun refreshBuyers(keepQuery: Boolean = false) {
        viewModelScope.launch {
            val activeQuery = if (keepQuery) _uiState.value.buyerQuery else ""
            _uiState.update {
                it.copy(
                    buyerQuery = activeQuery,
                    isLoadingBuyers = true,
                    buyerLoadError = null
                )
            }
            val res = repository.fetchPenjualanBuyersFromFournisseur()
            if (res.isSuccess) {
                _uiState.update {
                    it.copy(
                        allBuyers = res.getOrDefault(emptyList()),
                        isLoadingBuyers = false,
                        buyerLoadError = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingBuyers = false,
                        buyerLoadError = res.exceptionOrNull()?.message ?: "Gagal memuat daftar pembeli."
                    )
                }
            }
        }
    }

    fun searchBuyers(query: String) {
        _uiState.update { it.copy(buyerQuery = query) }
    }

    fun selectBuyer(option: FournisseurBuyerOption) {
        if (_uiState.value.isLocked) return
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                val shouldUpdateCode = !openedAsExistingNota && state.master.serverId == null
                val nextKode = if (shouldUpdateCode) {
                    val yy = AppHelpers.extractYearFromIsoDate(state.master.tanggal).second
                    val targetPrefix = if (option.idPeng == 232L) "GK-$yy-" else "BK-$yy-"
                    val existingTail = state.master.kodeDokumen.trim().substringAfterLast('-', "")
                    val instantCode = if (existingTail.isNotBlank() && existingTail.all(Char::isDigit)) {
                        "$targetPrefix${existingTail.padStart(3, '0')}"
                    } else {
                        state.master.kodeDokumen
                    }
                    runCatching {
                        repository.generateNextPenjualanKayuCode(
                            tglIso = state.master.tanggal,
                            idPeng = option.idPeng
                        )
                    }.getOrDefault(instantCode)
                } else {
                    state.master.kodeDokumen
                }
                val updatedMaster = state.master.copy(
                    kodeDokumen = nextKode,
                    idPeng = option.idPeng,
                    pembeli = option.nama
                )
                val persisted = persistDraftIfAlreadyInDbLocked(updatedMaster, state.logs)
                _uiState.update {
                    it.copy(master = persisted ?: updatedMaster)
                }
            }
        }
    }

    fun refreshAdminTeliOptions() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingAdminTeli = true) }
            val fetched = runCatching { repository.fetchPenjualanAdminTeliSuggestions() }.getOrDefault(emptyList())
            val localFallback = runCatching {
                penjualanDao.getDistinctOperatorsByJenis(PenjualanJenis.KAYU.key)
            }.getOrDefault(emptyList())
            val seed = listOf(currentLoggedInAdminDefault, _uiState.value.master.operatorNama.trim())
                .filter { it.isNotBlank() }
            val merged = (fetched + localFallback + seed).distinctBy { it.lowercase() }
            _uiState.update {
                it.copy(
                    adminTeliOptions = merged,
                    isLoadingAdminTeli = false
                )
            }
        }
    }

    fun selectFilterKayu(kayu: String) {
        val normalized = kayu.trim().uppercase()
        if (normalized !in JUAL_KAYU_FILTER_OPTIONS) return
        _uiState.update {
            if (it.selectedFilterKayu == normalized) it
            else it.copy(
                selectedFilterKayu = normalized,
                availableLogs = emptyList(),
                availableLogQuery = "",
                availableLogError = null
            )
        }
    }

    fun updateAdminTeli(adminTeli: String) {
        updateHeaderFields(operatorNama = adminTeli)
    }

    fun updateHeaderFields(
        kodeDokumen: String? = null,
        tanggal: String? = null,
        tglGraji: String? = null,
        gudang: String? = null,
        lokasiGraji: String? = null,
        catatan: String? = null,
        operatorNama: String? = null
    ) {
        if (_uiState.value.isLocked) return
        val prevTanggal = _uiState.value.master.tanggal
        _uiState.update { state ->
            state.copy(
                master = state.master.copy(
                    kodeDokumen = kodeDokumen ?: state.master.kodeDokumen,
                    tanggal = tanggal ?: state.master.tanggal,
                    tglGraji = tglGraji ?: state.master.tglGraji,
                    gudang = gudang ?: state.master.gudang,
                    lokasiGraji = lokasiGraji ?: state.master.lokasiGraji,
                    catatan = catatan ?: state.master.catatan,
                    operatorNama = operatorNama ?: state.master.operatorNama
                )
            )
        }
        val stateAfter = _uiState.value
        val validNewYear = tanggal != null && tanggal.trim().take(4).let { it.length == 4 && it.all(Char::isDigit) }
        val yearChanged = validNewYear &&
            !openedAsExistingNota &&
            stateAfter.master.serverId == null &&
            AppHelpers.extractYearFromIsoDate(prevTanggal).first != AppHelpers.extractYearFromIsoDate(tanggal).first

        if (yearChanged || stateAfter.master.localId > 0L) {
            viewModelScope.launch {
                mutationMutex.withLock {
                    val latest = _uiState.value
                    if (latest.isLocked) return@withLock
                    var target = latest.master
                    if (yearChanged && !openedAsExistingNota && target.serverId == null) {
                        val updatedKode = runCatching {
                            repository.generateNextPenjualanKayuCode(
                                tglIso = tanggal,
                                idPeng = target.idPeng
                            )
                        }.getOrDefault(target.kodeDokumen)
                        target = target.copy(kodeDokumen = updatedKode)
                    }
                    val persisted = persistDraftIfAlreadyInDbLocked(target, latest.logs)
                    _uiState.update { it.copy(master = persisted ?: target) }
                }
            }
        }
    }

    fun openAvailableLogPicker() {
        refreshAvailableLogs(keepQuery = false)
    }

    fun refreshAvailableLogs(keepQuery: Boolean = false) {
        viewModelScope.launch {
            val activeQuery = if (keepQuery) _uiState.value.availableLogQuery else ""
            val activeKayuFilter = _uiState.value.selectedFilterKayu
            _uiState.update {
                it.copy(
                    availableLogQuery = activeQuery,
                    isLoadingAvailableLogs = true,
                    availableLogError = null
                )
            }
            val res = repository.fetchAvailableKayuLogsForSale(
                searchQuery = activeQuery,
                kayuFilter = activeKayuFilter
            )
            if (res.isSuccess) {
                _uiState.update {
                    it.copy(
                        availableLogs = res.getOrDefault(emptyList()),
                        isLoadingAvailableLogs = false,
                        availableLogError = null
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isLoadingAvailableLogs = false,
                        availableLogError = res.exceptionOrNull()?.message
                            ?: "Gagal memuat stok kayu log $activeKayuFilter (id_jual = 0)."
                    )
                }
            }
        }
    }

    fun searchAvailableLogs(query: String) {
        val activeKayuFilter = _uiState.value.selectedFilterKayu
        _uiState.update { it.copy(availableLogQuery = query) }
        viewModelScope.launch {
            val res = repository.fetchAvailableKayuLogsForSale(
                searchQuery = query,
                kayuFilter = activeKayuFilter
            )
            if (res.isSuccess && _uiState.value.availableLogQuery == query && _uiState.value.selectedFilterKayu == activeKayuFilter) {
                _uiState.update {
                    it.copy(
                        availableLogs = res.getOrDefault(emptyList()),
                        availableLogError = null
                    )
                }
            }
        }
    }

    fun addLogOption(option: AvailableKayuLogOption) {
        if (_uiState.value.isLocked) {
            _uiState.update { it.copy(message = "Nota terkunci, detail tidak dapat ditambah.") }
            return
        }
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                val alreadyExists = state.logs.any {
                    (it.serverId != null && it.serverId == option.id) ||
                        (option.kodeLog.isNotBlank() && it.kodeLog.equals(option.kodeLog, ignoreCase = true))
                }
                if (alreadyExists) {
                    _uiState.update { it.copy(message = "Kayu log ${option.kodeLog} sudah ada di daftar detail.") }
                    return@withLock
                }

                val serverMasterId = state.master.serverId
                if (serverMasterId != null && serverMasterId > 0L) {
                    val assignRes = repository.assignKayuLogToPenjualanOnServer(serverMasterId, option.id)
                    if (assignRes.isFailure) {
                        _uiState.update {
                            it.copy(
                                message = assignRes.exceptionOrNull()?.message
                                    ?: "Gagal mengupdate id_jual untuk ${option.kodeLog}."
                            )
                        }
                        return@withLock
                    }
                }

                val newDetail = option.toDetailEntity(
                    penjualanLocalId = state.master.localId,
                    idJualServer = serverMasterId
                )
                val updatedLogs = state.logs + newDetail
                val updatedRemoved = state.removedServerLogIds.filterNot { it == option.id }
                val updatedMaster = recomputeMasterTotals(state.master, updatedLogs)
                val persisted = persistDraftIfAlreadyInDbLocked(updatedMaster, updatedLogs)
                _uiState.update {
                    it.copy(
                        isEditMode = it.isEditMode || (persisted != null),
                        master = persisted ?: updatedMaster,
                        logs = updatedLogs,
                        removedServerLogIds = updatedRemoved
                    )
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
                val removed = current.removeAt(index)
                val nextRemovedIds = if (removed.serverId != null && removed.serverId > 0L) {
                    (state.removedServerLogIds + removed.serverId).distinct()
                } else {
                    state.removedServerLogIds
                }
                val updatedMaster = recomputeMasterTotals(state.master, current)
                val persisted = persistDraftIfAlreadyInDbLocked(updatedMaster, current)
                _uiState.update {
                    it.copy(
                        master = persisted ?: updatedMaster,
                        logs = current,
                        removedServerLogIds = nextRemovedIds
                    )
                }
            }
        }
    }

    fun saveToLocalSqlite() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                val prepared = recomputeMasterTotals(state.master, state.logs)
                val res = repository.savePenjualanKayuLocal(prepared, state.logs)
                if (res.isSuccess) {
                    val saved = res.getOrThrow()
                    val freshLogs = penjualanDao.getKayuLogDetailsForMaster(saved.localId)
                    val infoMsg = if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                        "Penjualan ${saved.kodeDokumen} (${freshLogs.size} log) tersimpan lokal & siap dikirim ke server."
                    } else {
                        "Draf penjualan ${saved.kodeDokumen} tersimpan lokal. Lengkapi isian (*) sebelum mengirim data."
                    }
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            master = saved,
                            logs = freshLogs,
                            message = infoMsg
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(message = res.exceptionOrNull()?.message ?: "Gagal menyimpan draf penjualan kayu log.")
                    }
                }
            }
        }
    }

    fun syncOnlineAndLock() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                val valRes = state.validation
                if (!valRes.isCompleteForServer) {
                    _uiState.update {
                        it.copy(
                            message = "Lengkapi isian (*) sebelum mengirim ke server: ${valRes.missingFields.joinToString(", ")}"
                        )
                    }
                    return@withLock
                }

                _uiState.update { it.copy(isSyncing = true, message = null) }
                val prepared = recomputeMasterTotals(state.master, state.logs)
                val res = repository.saveAndSyncPenjualanKayuToMySql(
                    master = prepared,
                    logs = state.logs,
                    removedServerLogIds = state.removedServerLogIds
                )
                if (res.isSuccess) {
                    val saved = res.getOrThrow()
                    val freshLogs = penjualanDao.getKayuLogDetailsForMaster(saved.localId)
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            isSyncing = false,
                            master = saved,
                            logs = if (freshLogs.isNotEmpty()) freshLogs else state.logs,
                            removedServerLogIds = emptyList(),
                            savedSuccessfully = true,
                            message = "Penjualan ${saved.kodeDokumen} tersimpan & ${state.logs.size} kayu log diupdate (id_jual = ${saved.serverId})."
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(
                            isSyncing = false,
                            message = "Disimpan lokal (pengiriman gagal): ${res.exceptionOrNull()?.message}"
                        )
                    }
                }
            }
        }
    }

    fun deleteNota() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val master = _uiState.value.master
                if (master.localId <= 0L && (master.serverId == null || master.serverId <= 0L)) {
                    _uiState.update { it.copy(deletedSuccessfully = true) }
                    return@withLock
                }
                val res = repository.deletePenjualanKayu(master)
                if (res.isSuccess) {
                    _uiState.update { it.copy(deletedSuccessfully = true) }
                } else {
                    _uiState.update {
                        it.copy(message = res.exceptionOrNull()?.message ?: "Gagal menghapus penjualan kayu log.")
                    }
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }

    private fun recomputeMasterTotals(
        master: PenjualanEntity,
        logs: List<PenjualanKayuLogDetailEntity>
    ): PenjualanEntity {
        val summary = AppHelpers.buildPenjualanKayuTipeSummary(logs).ifBlank {
            if (logs.isEmpty()) "0 Log" else "${logs.size} Log"
        }
        return master.copy(
            jenisPenjualan = PenjualanJenis.KAYU.key,
            spesifikasi = summary,
            jumlah = AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog }),
            satuan = "m³",
            nilaiRp = logs.sumOf { it.rpJual }
        )
    }

    private suspend fun persistDraftIfAlreadyInDbLocked(
        master: PenjualanEntity,
        logs: List<PenjualanKayuLogDetailEntity>
    ): PenjualanEntity? {
        if (master.localId <= 0L) return null
        val res = repository.savePenjualanKayuLocal(master, logs)
        return res.getOrNull()
    }
}
