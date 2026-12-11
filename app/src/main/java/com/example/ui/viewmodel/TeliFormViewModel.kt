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

    fun initializeForm(notaLocalId: Long, initialKayu: String, fallbackAdminName: String = "") {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, deletedSuccessfully = false, message = null) }
            val cfg = db.sessionDao().getConfig()
            val adminTeliDefault = cfg?.adminTeliKayu.orEmpty().ifBlank { fallbackAdminName }
            val (filter, resolvedWood) = TimberKayuFilter.resolveInitialKayu(initialKayu)

            if (notaLocalId > 0L) {
                val existing = repository.getNotaWithLogs(notaLocalId)
                if (existing != null) {
                    val existingWood = existing.logs.firstOrNull()?.kayu?.takeIf { it.isNotBlank() } ?: resolvedWood
                    val existingFilter = if (existing.logs.isNotEmpty()) {
                        TimberKayuFilter.fromNavArg(existingWood)
                    } else {
                        filter
                    }
                    val normalizedWood = existingFilter.selectableKayuOptions.firstOrNull {
                        it.equals(existingWood, ignoreCase = true)
                    } ?: existingWood
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            nota = existing.nota,
                            logs = existing.logs,
                            kayuFilter = existingFilter,
                            selectedMasterKayu = normalizedWood,
                            defaultKayu = normalizedWood,
                            isLoading = false
                        )
                    }
                    loadSuppliersInitial()
                    refreshSuppliersList(keepQuery = true)
                    return@launch
                }
            }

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
        }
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
        if (!state.isEditMode) {
            viewModelScope.launch {
                val current = _uiState.value
                val updatedKode = repository.generateNextNotaCode(
                    supplierThreeDigits = current.nota.kodeSup3Digit,
                    kayu = chosen,
                    tglIso = current.nota.tgl
                )
                _uiState.update { latest ->
                    if (!latest.isEditMode && latest.selectedMasterKayu == chosen) {
                        latest.copy(nota = latest.nota.copy(kodeNota = updatedKode))
                    } else {
                        latest
                    }
                }
            }
        }
    }

    fun selectSupplier(supplier: SupplierEntity) {
        if (_uiState.value.isLocked) return
        viewModelScope.launch {
            val stateBefore = _uiState.value
            val instantNotaCode = if (!stateBefore.isEditMode) {
                repository.generateNextNotaCode(
                    supplierThreeDigits = supplier.kodeSup3Digit,
                    kayu = stateBefore.selectedMasterKayu,
                    tglIso = stateBefore.nota.tgl
                )
            } else {
                stateBefore.nota.kodeNota
            }

            // Isi data supplier terlebih dahulu agar langsung tampil responsif
            _uiState.update { state ->
                state.copy(
                    nota = state.nota.copy(
                        idSup = supplier.idSup,
                        namaSup = "${supplier.namaSup} ${supplier.kodeSup3Digit}".trim(),
                        kodeSup3Digit = supplier.kodeSup3Digit,
                        kodeNota = instantNotaCode,
                        lokasi = supplier.lastLokasi.ifBlank { state.nota.lokasi },
                        asal = supplier.lastAsal.ifBlank { state.nota.asal }
                    )
                )
            }

            // Lengkapi lokasi & asal terakhir langsung dari transaksi supplier terakhir di server
            val (lastLokasi, lastAsal) = repository.fetchLastSupplierLokasiAndAsal(supplier.idSup)
            _uiState.update { state ->
                if (state.nota.idSup != supplier.idSup) return@update state
                state.copy(
                    nota = state.nota.copy(
                        lokasi = lastLokasi.ifBlank { state.nota.lokasi },
                        asal = lastAsal.ifBlank { state.nota.asal }
                    )
                )
            }
        }
    }

    fun updateHeaderFields(
        tgl: String? = null,
        lokasi: String? = null,
        gudang: String? = null,
        asal: String? = null
    ) {
        if (_uiState.value.isLocked) return
        val prevTgl = _uiState.value.nota.tgl
        _uiState.update { state ->
            val nextTgl = tgl ?: state.nota.tgl
            val grp = AppHelpers.deriveDateGrouping(nextTgl)
            state.copy(
                nota = state.nota.copy(
                    tgl = nextTgl,
                    weekNumber = grp.weekNumber,
                    hariLabel = grp.hariLabel,
                    wulanLabel = grp.wulanLabel,
                    lokasi = lokasi ?: state.nota.lokasi,
                    gudang = gudang ?: state.nota.gudang,
                    asal = asal ?: state.nota.asal
                )
            )
        }
        val stateAfter = _uiState.value
        val validNewYear = tgl != null && tgl.trim().take(4).let { it.length == 4 && it.all(Char::isDigit) }
        if (validNewYear && !stateAfter.isEditMode &&
            AppHelpers.extractYearFromIsoDate(prevTgl).first != AppHelpers.extractYearFromIsoDate(tgl!!).first
        ) {
            viewModelScope.launch {
                val updatedKode = repository.generateNextNotaCode(
                    supplierThreeDigits = stateAfter.nota.kodeSup3Digit,
                    kayu = stateAfter.selectedMasterKayu,
                    tglIso = tgl
                )
                _uiState.update { latest ->
                    if (!latest.isEditMode && latest.nota.tgl == tgl) {
                        latest.copy(nota = latest.nota.copy(kodeNota = updatedKode))
                    } else {
                        latest
                    }
                }
            }
        }
    }

    /**
     * Menambahkan batang log baru (`+Bayur`, `+Mahoni`, `+Jati`) dengan kode_log otomatis,
     * barcode 13 digit, CBM terhitung otomatis, dan pencarian histori harga beli (`rp_beli`).
     */
    fun addLogItem(
        kayu: String,
        tipeLog: String,
        panjang: Double,
        diameter: Double,
        customRpBeli: Double? = null
    ) {
        if (_uiState.value.isLocked) {
            _uiState.update { it.copy(message = "Nota terkunci, detail tidak dapat ditambah.") }
            return
        }
        viewModelScope.launch {
            val currentLogs = _uiState.value.logs
            val sameInitialCount = currentLogs.count {
                AppHelpers.kayuInitial(it.kayu) == AppHelpers.kayuInitial(kayu)
            }
            val kodeLog = repository.generateNextKodeLog(kayu, sameInitialCount)
            val cbm = AppHelpers.calculateCbmLog(panjang, diameter)
            val rpBeli = customRpBeli ?: repository.lookupHistoricalRpBeli(
                kayu = kayu,
                tipeLog = tipeLog,
                idSup = _uiState.value.nota.idSup
            )
            val barcodeSeed = System.currentTimeMillis() % 10_000_000L + currentLogs.size + 1L
            val barcode = AppHelpers.generateBarcode13Digit(
                AppHelpers.currentTwoDigitYear(),
                barcodeSeed
            )

            val newLog = KayuLogEntity(
                notaLocalId = _uiState.value.nota.localId,
                kodeLog = kodeLog,
                nomerBarcode = barcode,
                kayu = kayu,
                tipeLog = tipeLog,
                panjang = panjang,
                diameter = diameter,
                cbmLog = cbm,
                rpBeli = rpBeli,
                syncStatus = _uiState.value.nota.syncStatus
            )
            val updatedLogs = currentLogs + newLog
            recalculateTotalsAndUpdate(updatedLogs)
        }
    }

    suspend fun previewNextPrice(kayu: String, tipeLog: String): Double {
        return repository.lookupHistoricalRpBeli(kayu, tipeLog, _uiState.value.nota.idSup)
    }

    fun updateLogItem(index: Int, tipeLog: String, panjang: Double, diameter: Double, rpBeli: Double) {
        if (_uiState.value.isLocked) return
        val current = _uiState.value.logs.toMutableList()
        if (index !in current.indices) return
        val old = current[index]
        current[index] = old.copy(
            tipeLog = tipeLog,
            panjang = panjang,
            diameter = diameter,
            cbmLog = AppHelpers.calculateCbmLog(panjang, diameter),
            rpBeli = rpBeli
        )
        recalculateTotalsAndUpdate(current)
    }

    fun removeLogItem(index: Int) {
        if (_uiState.value.isLocked) {
            _uiState.update { it.copy(message = "Nota terkunci, detail tidak dapat dihapus.") }
            return
        }
        val current = _uiState.value.logs.toMutableList()
        if (index !in current.indices) return
        current.removeAt(index)
        recalculateTotalsAndUpdate(current)
    }

    private fun recalculateTotalsAndUpdate(updatedLogs: List<KayuLogEntity>) {
        val totalPcs = updatedLogs.size
        val totalCbm = (updatedLogs.sumOf { it.cbmLog } * 1000.0).toLong() / 1000.0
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

    fun syncOnlineAndLock() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSyncing = true, message = null) }
            val state = _uiState.value
            val saveRes = repository.saveLocalNota(state.nota, state.logs)
            if (saveRes.isFailure) {
                _uiState.update {
                    it.copy(isSyncing = false, message = saveRes.exceptionOrNull()?.message)
                }
                return@launch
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

    fun deleteNota() {
        viewModelScope.launch {
            val id = _uiState.value.nota.localId
            if (id <= 0L) {
                _uiState.update { it.copy(deletedSuccessfully = true) }
                return@launch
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
