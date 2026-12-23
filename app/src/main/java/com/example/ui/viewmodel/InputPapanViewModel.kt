package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.AppRepository
import com.example.data.repository.GalaranKayuLogOption
import com.example.helpers.AppHelpers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class InputPapanValidationResult(
    val missingFields: List<String>
) {
    val isCompleteForServer: Boolean get() = missingFields.isEmpty()
}

data class InputPapanUiState(
    val isEditMode: Boolean = false,
    val palet: GalaranPaletEntity = GalaranPaletEntity(
        kodePalet = "",
        tglPalet = AppHelpers.todayIsoDate(),
        admin = "",
        jmlPcs = 0,
        totalCbm = 0.0,
        syncStatus = SyncStatus.LOCAL_DRAFT
    ),
    val items: List<GalaranItemEntity> = emptyList(),
    val adminOptions: List<String> = emptyList(),
    val latestAdmin: String = "",
    val logOptions: List<GalaranKayuLogOption> = emptyList(),
    val defaultHargaRibuan: String = "0",
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val isLoadingSupport: Boolean = false,
    val message: String? = null,
    val savedSuccessfully: Boolean = false,
    val deletedSuccessfully: Boolean = false
) {
    val isLocked: Boolean get() = palet.syncStatus == SyncStatus.SYNCED_LOCKED
    val isEditExistingServer: Boolean get() = palet.serverId != null && palet.serverId > 0L

    val totalPcs: Int get() = items.size
    val totalCbm: Double get() = items.sumOf { it.cbm }
    val totalHargaRp: Double get() = items.sumOf { it.hargaRibuan * 1000.0 }
    val ukuranSummary: String get() = AppHelpers.buildGalaranUkuranSummary(items)

    val latestUkuranDisplay: String
        get() = items.lastOrNull()?.ukuran?.takeIf { it.isNotBlank() } ?: "-"

    val latestCbmDisplay: String
        get() = AppHelpers.formatDecimalId(items.lastOrNull()?.cbm ?: 0.0, 6)

    val validation: InputPapanValidationResult
        get() {
            val missing = mutableListOf<String>()
            if (palet.kodePalet.isBlank()) missing.add("Kode Palet (*)")
            if (palet.tglPalet.isBlank()) missing.add("Tanggal Palet (*)")
            if (items.isEmpty()) missing.add("Minimal 1 Papan Galaran (*)")
            return InputPapanValidationResult(missing)
        }

    val formCaption: String
        get() = when {
            isLocked -> "PENERIMAAN GALARAN : ${palet.kodePalet} (TERKUNCI)"
            isEditMode && palet.kodePalet.isNotBlank() -> "PENERIMAAN GALARAN : ${palet.kodePalet}"
            else -> "Palet Baru : Penerimaan Galaran"
        }

    fun adjustedLogOptionsFor(editingIndex: Int?): List<GalaranKayuLogOption> {
        val editingItem = editingIndex?.let { items.getOrNull(it) }
        val draftUsedByLogId = items
            .filterIndexed { i, _ -> i != editingIndex }
            .filter { (it.idLogServer ?: 0L) > 0L }
            .groupBy { it.idLogServer!! }
            .mapValues { (_, list) -> list.sumOf { it.cbm } }

        val merged = logOptions.map { opt ->
            val draftExtra = draftUsedByLogId[opt.idLog] ?: 0.0
            opt.copy(usedCbm = opt.usedCbm + draftExtra)
        }.filter { opt ->
            opt.usedCbm < opt.cbmLog || opt.idLog == editingItem?.idLogServer
        }

        return if (editingItem?.idLogServer != null &&
            editingItem.idLogServer > 0L &&
            merged.none { it.idLog == editingItem.idLogServer }
        ) {
            listOf(
                GalaranKayuLogOption(
                    idLog = editingItem.idLogServer,
                    kodeLog = editingItem.kodeLog.ifBlank { "#${editingItem.idLogServer}" },
                    cbmLog = maxOf(editingItem.cbm, 0.0),
                    usedCbm = 0.0
                )
            ) + merged
        } else {
            merged
        }
    }
}

/**
 * ViewModel khusus halaman penuh Insert / Modify / Audit Penerimaan Papan Galaran
 * (`InputPapanScreen`), terpisah dari `MainAppViewModel` seperti `TeliFormViewModel`
 * dan `JualFormViewModel`.
 */
class InputPapanViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val galaranDao = db.galaranDao()
    private val repository = AppRepository(
        application,
        db.sessionDao(),
        db.supplierDao(),
        db.timberDao(),
        db.penerimaanDao(),
        db.penjualanDao(),
        galaranDao,
        db.papanDao(),
        db.mdfTebalDao()
    )

    private val _uiState = MutableStateFlow(InputPapanUiState())
    val uiState: StateFlow<InputPapanUiState> = _uiState.asStateFlow()

    private val mutationMutex = Mutex()
    private var hasEditedKodeManually = false
    private var hasEditedAdminManually = false
    private var openedAsExistingPalet = false

    fun initializeForm(paletLocalId: Long) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isLoading = true,
                    savedSuccessfully = false,
                    deletedSuccessfully = false,
                    message = null
                )
            }
            hasEditedKodeManually = false
            hasEditedAdminManually = false

            if (paletLocalId > 0L) {
                val existing = galaranDao.getPaletById(paletLocalId)
                if (existing != null) {
                    openedAsExistingPalet = true
                    val existingItems = galaranDao.getItemsForPalet(existing.localId)
                    val localAdmins = runCatching { galaranDao.getDistinctAdmins() }.getOrDefault(emptyList())
                    val mergedAdmins = (listOf(existing.admin.trim()).filter { it.isNotBlank() } + localAdmins)
                        .distinctBy { it.lowercase() }
                        .sortedBy { it.lowercase() }
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            palet = existing.copy(
                                jmlPcs = existingItems.size,
                                totalCbm = existingItems.sumOf { item -> item.cbm }
                            ),
                            items = existingItems,
                            adminOptions = mergedAdmins,
                            latestAdmin = existing.admin.trim(),
                            isLoading = false
                        )
                    }
                    if (existing.syncStatus != SyncStatus.SYNCED_LOCKED) {
                        refreshSupportData()
                    }
                    return@launch
                }
            }

            openedAsExistingPalet = false
            val today = AppHelpers.todayIsoDate()
            val grouping = AppHelpers.deriveDateGrouping(today)
            val localNextNum = runCatching { repository.getLocalNextGalaranPaletNumber() }.getOrDefault(1)
            val localLatestAdmin = runCatching { galaranDao.getLatestAdmin().orEmpty().trim() }.getOrDefault("")
            val localAdmins = runCatching { galaranDao.getDistinctAdmins() }.getOrDefault(emptyList())
            val mergedAdmins = (listOf(localLatestAdmin).filter { it.isNotBlank() } + localAdmins)
                .distinctBy { it.lowercase() }
                .sortedBy { it.lowercase() }

            _uiState.update {
                it.copy(
                    isEditMode = false,
                    palet = GalaranPaletEntity(
                        kodePalet = AppHelpers.buildGalaranPaletCode(localNextNum),
                        tglPalet = today,
                        bulan = grouping.wulanLabel.uppercase(),
                        wk = grouping.weekNumber,
                        wln = today.drop(5).take(2).ifBlank { "01" },
                        hariLabel = grouping.hariLabel,
                        admin = localLatestAdmin,
                        jmlPcs = 0,
                        totalCbm = 0.0,
                        syncStatus = SyncStatus.LOCAL_DRAFT
                    ),
                    items = emptyList(),
                    adminOptions = mergedAdmins,
                    latestAdmin = localLatestAdmin,
                    isLoading = false
                )
            }
            refreshSupportData()
        }
    }

    fun refreshSupportData() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoadingSupport = true) }
            try {
                val admins = runCatching { repository.fetchGalaranAdminSuggestions() }.getOrDefault(emptyList())
                val logs = runCatching { repository.fetchAvailableGalaranKayuLogs() }.getOrDefault(emptyList())
                val latestAdminServer = runCatching { repository.fetchLatestGalaranAdmin() }.getOrDefault("")
                val nextNum = runCatching { repository.getNextGalaranPaletNumber() }.getOrDefault(1)

                _uiState.update { state ->
                    val shouldUpdateKode = !openedAsExistingPalet &&
                        !state.isLocked &&
                        !hasEditedKodeManually
                    val shouldUpdateAdmin = !openedAsExistingPalet &&
                        !state.isLocked &&
                        !hasEditedAdminManually &&
                        latestAdminServer.isNotBlank()
                    val mergedAdmins = (state.adminOptions + admins + listOf(latestAdminServer).filter { it.isNotBlank() })
                        .distinctBy { it.lowercase() }
                        .sortedBy { it.lowercase() }

                    state.copy(
                        palet = state.palet.copy(
                            kodePalet = if (shouldUpdateKode) AppHelpers.buildGalaranPaletCode(nextNum) else state.palet.kodePalet,
                            admin = if (shouldUpdateAdmin) latestAdminServer.trim() else state.palet.admin
                        ),
                        adminOptions = mergedAdmins,
                        latestAdmin = latestAdminServer.ifBlank { state.latestAdmin },
                        logOptions = logs,
                        isLoadingSupport = false
                    )
                }
            } catch (_: Throwable) {
                _uiState.update { it.copy(isLoadingSupport = false) }
            }
        }
    }

    fun updateHeaderFields(
        kodePalet: String? = null,
        tglPalet: String? = null,
        admin: String? = null
    ) {
        if (_uiState.value.isLocked) return
        _uiState.update { state ->
            if (kodePalet != null) hasEditedKodeManually = true
            if (admin != null) hasEditedAdminManually = true
            val nextDate = tglPalet ?: state.palet.tglPalet
            val grouping = if (nextDate.length >= 10) AppHelpers.deriveDateGrouping(nextDate) else null
            state.copy(
                palet = state.palet.copy(
                    kodePalet = kodePalet ?: state.palet.kodePalet,
                    tglPalet = nextDate,
                    bulan = grouping?.wulanLabel?.uppercase() ?: state.palet.bulan,
                    wk = grouping?.weekNumber ?: state.palet.wk,
                    wln = if (nextDate.length >= 7) nextDate.drop(5).take(2) else state.palet.wln,
                    hariLabel = grouping?.hariLabel ?: state.palet.hariLabel,
                    admin = admin ?: state.palet.admin
                )
            )
        }
    }

    fun updateDefaultHargaRibuan(value: String) {
        if (_uiState.value.isLocked) return
        _uiState.update { it.copy(defaultHargaRibuan = value) }
    }

    fun upsertItem(item: GalaranItemEntity, editingIndex: Int?) {
        if (_uiState.value.isLocked) return
        _uiState.update { state ->
            val updatedItems = state.items.toMutableList()
            if (editingIndex != null && editingIndex in updatedItems.indices) {
                updatedItems[editingIndex] = item
            } else {
                updatedItems.add(item)
            }
            state.copy(
                items = updatedItems,
                palet = state.palet.copy(
                    jmlPcs = updatedItems.size,
                    totalCbm = updatedItems.sumOf { it.cbm }
                )
            )
        }
    }

    fun removeItem(index: Int) {
        if (_uiState.value.isLocked) return
        _uiState.update { state ->
            if (index !in state.items.indices) return@update state
            val updatedItems = state.items.toMutableList().apply { removeAt(index) }
            state.copy(
                items = updatedItems,
                palet = state.palet.copy(
                    jmlPcs = updatedItems.size,
                    totalCbm = updatedItems.sumOf { it.cbm }
                )
            )
        }
    }

    private fun preparePaletForSave(state: InputPapanUiState): GalaranPaletEntity {
        val cleanDate = state.palet.tglPalet.trim().ifBlank { AppHelpers.todayIsoDate() }
        val grouping = AppHelpers.deriveDateGrouping(cleanDate)
        return state.palet.copy(
            kodePalet = state.palet.kodePalet.trim(),
            tglPalet = cleanDate,
            bulan = state.palet.bulan.ifBlank { grouping.wulanLabel.uppercase() },
            wk = if (state.palet.wk > 0) state.palet.wk else grouping.weekNumber,
            wln = state.palet.wln.ifBlank { cleanDate.drop(5).take(2).ifBlank { "01" } },
            hariLabel = grouping.hariLabel,
            admin = state.palet.admin.trim(),
            jmlPcs = state.items.size,
            totalCbm = state.items.sumOf { it.cbm }
        )
    }

    fun saveToLocalSqlite() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                val prepared = preparePaletForSave(state)
                val res = repository.saveLocalGalaranPalet(prepared, state.items)
                if (res.isSuccess) {
                    val saved = res.getOrThrow()
                    val savedItems = galaranDao.getItemsForPalet(saved.localId)
                    openedAsExistingPalet = true
                    _uiState.update {
                        it.copy(
                            isEditMode = true,
                            palet = saved,
                            items = savedItems,
                            savedSuccessfully = true,
                            message = if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                                "Palet ${saved.kodePalet} tersimpan di perangkat & siap dikirim."
                            } else {
                                "Palet ${saved.kodePalet} tersimpan sebagai draf di perangkat."
                            }
                        )
                    }
                } else {
                    _uiState.update {
                        it.copy(message = res.exceptionOrNull()?.message ?: "Gagal menyimpan palet galaran.")
                    }
                }
            }
        }
    }

    fun syncOnlineAndLock() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) return@withLock
                if (!state.validation.isCompleteForServer) {
                    _uiState.update {
                        it.copy(
                            message = "Lengkapi isian wajib terlebih dahulu: ${state.validation.missingFields.joinToString(", ")}"
                        )
                    }
                    return@withLock
                }

                _uiState.update { it.copy(isSyncing = true) }
                try {
                    val prepared = preparePaletForSave(state)
                    val saveRes = repository.saveLocalGalaranPalet(prepared, state.items)
                    if (saveRes.isFailure) {
                        _uiState.update {
                            it.copy(
                                isSyncing = false,
                                message = saveRes.exceptionOrNull()?.message ?: "Gagal menyimpan data lokal."
                            )
                        }
                        return@withLock
                    }
                    val saved = saveRes.getOrThrow()
                    val syncRes = repository.syncGalaranPaletToMySql(saved.localId)
                    if (syncRes.isSuccess) {
                        val syncedPalet = syncRes.getOrThrow()
                        val syncedItems = galaranDao.getItemsForPalet(syncedPalet.localId)
                        openedAsExistingPalet = true
                        _uiState.update {
                            it.copy(
                                isEditMode = true,
                                palet = syncedPalet,
                                items = syncedItems,
                                isSyncing = false,
                                savedSuccessfully = true,
                                message = "Palet ${syncedPalet.kodePalet} berhasil dikirim ke server & TERKUNCI."
                            )
                        }
                    } else {
                        val savedItems = galaranDao.getItemsForPalet(saved.localId)
                        _uiState.update {
                            it.copy(
                                isEditMode = true,
                                palet = saved,
                                items = savedItems,
                                isSyncing = false,
                                message = syncRes.exceptionOrNull()?.message
                                    ?: "Gagal kirim ke server. Data tersimpan aman di perangkat."
                            )
                        }
                    }
                } finally {
                    _uiState.update { it.copy(isSyncing = false) }
                }
            }
        }
    }

    fun deletePalet() {
        viewModelScope.launch {
            mutationMutex.withLock {
                val state = _uiState.value
                if (state.isLocked) {
                    _uiState.update {
                        it.copy(message = "Palet ${state.palet.kodePalet} sudah disetor / TERKUNCI sehingga tidak dapat dihapus.")
                    }
                    return@withLock
                }
                if (state.palet.localId <= 0L) {
                    _uiState.update { it.copy(deletedSuccessfully = true) }
                    return@withLock
                }
                val res = repository.deleteLocalGalaranPalet(state.palet.localId)
                if (res.isSuccess) {
                    _uiState.update { it.copy(deletedSuccessfully = true) }
                } else {
                    _uiState.update {
                        it.copy(message = res.exceptionOrNull()?.message ?: "Gagal menghapus palet.")
                    }
                }
            }
        }
    }

    fun clearMessage() {
        _uiState.update { it.copy(message = null) }
    }
}
