package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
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

enum class InputPapanMode(val key: String) {
    GALARAN("GALARAN"),
    PAPAN_BASAH("PAPAN_BASAH");

    companion object {
        fun fromKey(key: String?): InputPapanMode {
            return if (key.equals(PAPAN_BASAH.key, ignoreCase = true)) PAPAN_BASAH else GALARAN
        }
    }
}

data class InputPapanValidationResult(
    val missingFields: List<String>
) {
    val isCompleteForServer: Boolean get() = missingFields.isEmpty()
}

data class InputPapanUiState(
    val mode: InputPapanMode = InputPapanMode.GALARAN,
    val selectedKayu: String = "Galaran",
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
    val hargaRules: List<AppHelpers.PapanHargaRule> = emptyList(),
    val defaultHargaRibuan: String = "0",
    val isLoading: Boolean = false,
    val isSyncing: Boolean = false,
    val isLoadingSupport: Boolean = false,
    val message: String? = null,
    val savedSuccessfully: Boolean = false,
    val deletedSuccessfully: Boolean = false
) {
    val isPapanBasah: Boolean get() = mode == InputPapanMode.PAPAN_BASAH
    val isKodePapanEditable: Boolean get() = isPapanBasah
    val isLocked: Boolean get() = palet.syncStatus == SyncStatus.SYNCED_LOCKED
    val isEditExistingServer: Boolean get() = palet.serverId != null && palet.serverId > 0L

    val effectiveKayuLabel: String
        get() = selectedKayu.trim().ifBlank { if (isPapanBasah) "Bayur" else "Galaran" }

    val kayuDisplayTitle: String
        get() = if (isPapanBasah) "Papan $effectiveKayuLabel" else "Galaran"

    val totalPcs: Int get() = items.size
    val totalCbm: Double get() = items.sumOf { it.cbm }
    val totalHargaRp: Double get() = items.sumOf { it.hargaRibuan * 1000.0 }
    val ukuranSummary: String get() = AppHelpers.buildGalaranUkuranSummary(items)

    val latestUkuranDisplay: String
        get() = items.lastOrNull()?.ukuran?.takeIf { it.isNotBlank() } ?: "-"

    val latestCbmDisplay: String
        get() = AppHelpers.formatDecimalId(items.lastOrNull()?.cbm ?: 0.0, 6)

    val latestHargaDisplay: String
        get() {
            val latest = items.lastOrNull() ?: return "0"
            val value = latest.hargaRibuan
            if (value <= 0.0) return "0"
            return if (value == value.toLong().toDouble()) {
                AppHelpers.formatIntId(value.toInt())
            } else {
                AppHelpers.formatDecimalId(value, 2)
            }
        }

    val validation: InputPapanValidationResult
        get() {
            val missing = mutableListOf<String>()
            if (palet.kodePalet.isBlank()) missing.add("Kode Palet (*)")
            if (palet.tglPalet.isBlank()) missing.add("Tanggal Palet (*)")
            if (items.isEmpty()) missing.add("Minimal 1 Papan $effectiveKayuLabel (*)")
            return InputPapanValidationResult(missing)
        }

    val formCaption: String
        get() = when {
            isLocked -> "PENERIMAAN ${kayuDisplayTitle.uppercase()} : ${palet.kodePalet} (TERKUNCI)"
            isEditMode && palet.kodePalet.isNotBlank() -> "PENERIMAAN ${kayuDisplayTitle.uppercase()} : ${palet.kodePalet}"
            else -> "Palet Baru : Penerimaan $kayuDisplayTitle"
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
 * ViewModel khusus halaman penuh Insert / Modify / Audit Penerimaan Galaran & Papan Basah
 * (`InputPapanScreen`), terpisah dari `MainAppViewModel` seperti `TeliFormViewModel`
 * dan `JualFormViewModel`.
 */
class InputPapanViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    private val galaranDao = db.galaranDao()
    private val papanDao = db.papanDao()
    private val repository = AppRepository(
        application,
        db.sessionDao(),
        db.supplierDao(),
        db.timberDao(),
        db.penerimaanDao(),
        db.penjualanDao(),
        galaranDao,
        papanDao,
        db.mdfTebalDao()
    )

    private val _uiState = MutableStateFlow(InputPapanUiState())
    val uiState: StateFlow<InputPapanUiState> = _uiState.asStateFlow()

    private val mutationMutex = Mutex()
    private var hasEditedKodeManually = false
    private var hasEditedAdminManually = false
    private var openedAsExistingPalet = false

    fun initializeForm(
        paletLocalId: Long,
        mode: InputPapanMode = InputPapanMode.GALARAN
    ) {
        viewModelScope.launch {
            val defaultKayu = if (mode == InputPapanMode.PAPAN_BASAH) "Bayur" else "Galaran"
            _uiState.update {
                it.copy(
                    mode = mode,
                    selectedKayu = defaultKayu,
                    isLoading = true,
                    savedSuccessfully = false,
                    deletedSuccessfully = false,
                    message = null
                )
            }
            hasEditedKodeManually = false
            hasEditedAdminManually = false

            if (paletLocalId > 0L) {
                if (mode == InputPapanMode.PAPAN_BASAH) {
                    val existing = papanDao.getPaletById(paletLocalId)
                    if (existing != null) {
                        openedAsExistingPalet = true
                        val existingItems = papanDao.getItemsForPalet(existing.localId)
                        val mappedItems = existingItems.map { it.toGalaranItemEntity() }
                        val detectedKayu = mappedItems.firstOrNull { it.kayu.isNotBlank() }?.kayu?.trim()
                            ?: defaultKayu
                        val localAdmins = getAllLocalAdmins()
                        val mergedAdmins = (listOf(existing.admin.trim()).filter { it.isNotBlank() } + localAdmins)
                            .distinctBy { it.lowercase() }
                            .sortedBy { it.lowercase() }
                        _uiState.update {
                            it.copy(
                                mode = mode,
                                selectedKayu = detectedKayu,
                                isEditMode = true,
                                palet = existing.toGalaranPaletEntity(
                                    jmlPcs = mappedItems.size,
                                    totalCbm = mappedItems.sumOf { item -> item.cbm }
                                ),
                                items = mappedItems,
                                adminOptions = mergedAdmins,
                                latestAdmin = existing.admin.trim(),
                                isLoading = false
                            )
                        }
                        if (existing.syncStatus != SyncStatus.SYNCED_LOCKED) {
                            refreshSupportData(kayuOverride = detectedKayu)
                        }
                        return@launch
                    }
                } else {
                    val existing = galaranDao.getPaletById(paletLocalId)
                    if (existing != null) {
                        openedAsExistingPalet = true
                        val existingItems = galaranDao.getItemsForPalet(existing.localId)
                        val localAdmins = getAllLocalAdmins()
                        val mergedAdmins = (listOf(existing.admin.trim()).filter { it.isNotBlank() } + localAdmins)
                            .distinctBy { it.lowercase() }
                            .sortedBy { it.lowercase() }
                        _uiState.update {
                            it.copy(
                                mode = mode,
                                selectedKayu = "Galaran",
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
                            refreshSupportData(kayuOverride = "Galaran")
                        }
                        return@launch
                    }
                }
            }

            openedAsExistingPalet = false
            val today = AppHelpers.todayIsoDate()
            val grouping = AppHelpers.deriveDateGrouping(today)
            val localNextNum = runCatching { repository.getLocalNextPaletNumberByKayu(defaultKayu) }.getOrDefault(1)
            val localLatestAdmin = getLocalLatestAdminByKayu(mode, defaultKayu)
            val localAdmins = getAllLocalAdmins()
            val mergedAdmins = (listOf(localLatestAdmin).filter { it.isNotBlank() } + localAdmins)
                .distinctBy { it.lowercase() }
                .sortedBy { it.lowercase() }

            _uiState.update {
                it.copy(
                    mode = mode,
                    selectedKayu = defaultKayu,
                    isEditMode = false,
                    palet = GalaranPaletEntity(
                        kodePalet = AppHelpers.buildPaletCodeForKayu(defaultKayu, localNextNum),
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
            refreshSupportData(kayuOverride = defaultKayu)
        }
    }

    fun selectKayu(kayu: String) {
        val currentState = _uiState.value
        if (!currentState.isPapanBasah || currentState.isLocked) return
        val cleanKayu = kayu.trim().ifBlank { "Bayur" }
        if (cleanKayu.equals(currentState.selectedKayu, ignoreCase = true)) return

        viewModelScope.launch {
            val shouldUpdateKode = !openedAsExistingPalet && !hasEditedKodeManually
            val oldKodePalet = currentState.palet.kodePalet.trim()
            val localNextNum = runCatching { repository.getLocalNextPaletNumberByKayu(cleanKayu) }.getOrDefault(1)
            val nextKodePalet = if (shouldUpdateKode) {
                AppHelpers.buildPaletCodeForKayu(cleanKayu, localNextNum)
            } else {
                oldKodePalet
            }
            val localLatestAdmin = getLocalLatestAdminByKayu(currentState.mode, cleanKayu)
            if (!openedAsExistingPalet) {
                hasEditedAdminManually = false
            }

            _uiState.update { state ->
                val updatedItems = state.items.mapIndexed { idx, item ->
                    val autoOld = AppHelpers.buildGalaranKodePapan(
                        if (item.urutU1 > 0) item.urutU1 else idx + 1,
                        oldKodePalet
                    )
                    val nextKodePapan = if (shouldUpdateKode && item.kodePapan == autoOld) {
                        AppHelpers.buildGalaranKodePapan(
                            if (item.urutU1 > 0) item.urutU1 else idx + 1,
                            nextKodePalet
                        )
                    } else {
                        item.kodePapan
                    }
                    item.copy(kayu = cleanKayu, kodePapan = nextKodePapan)
                }
                state.copy(
                    selectedKayu = cleanKayu,
                    palet = state.palet.copy(
                        kodePalet = nextKodePalet,
                        admin = if (!openedAsExistingPalet) localLatestAdmin else state.palet.admin
                    ),
                    items = updatedItems,
                    hargaRules = emptyList(),
                    latestAdmin = localLatestAdmin
                )
            }
            refreshSupportData(kayuOverride = cleanKayu)
        }
    }

    fun refreshSupportData(kayuOverride: String? = null) {
        viewModelScope.launch {
            val targetKayu = (kayuOverride ?: _uiState.value.effectiveKayuLabel).trim()
            val targetMode = _uiState.value.mode
            _uiState.update { it.copy(isLoadingSupport = true) }
            try {
                val admins = runCatching { repository.fetchGalaranAdminSuggestions() }.getOrDefault(emptyList())
                val logs = runCatching { repository.fetchAvailableKayuLogsByKayu(targetKayu) }.getOrDefault(emptyList())
                val hargaRules = runCatching { repository.fetchPapanHargaRulesByKayu(targetKayu) }.getOrDefault(emptyList())
                val latestAdminServer = runCatching { repository.fetchLatestAdminByKayu(targetKayu) }.getOrDefault("")
                val nextNum = runCatching { repository.getNextPaletNumberByKayu(targetKayu) }.getOrDefault(1)

                _uiState.update { state ->
                    // Abaikan hasil async jika user sudah mengganti jenis kayu lagi saat query masih berjalan
                    if (!state.effectiveKayuLabel.equals(targetKayu, ignoreCase = true) || state.mode != targetMode) {
                        return@update state.copy(isLoadingSupport = false)
                    }
                    val shouldUpdateKode = !openedAsExistingPalet &&
                        !state.isLocked &&
                        !hasEditedKodeManually
                    val oldKodePalet = state.palet.kodePalet.trim()
                    val nextKodePalet = if (shouldUpdateKode) {
                        AppHelpers.buildPaletCodeForKayu(targetKayu, nextNum)
                    } else {
                        oldKodePalet
                    }
                    val shouldUpdateAdmin = !openedAsExistingPalet &&
                        !state.isLocked &&
                        !hasEditedAdminManually
                    val resolvedAdmin = latestAdminServer.ifBlank {
                        if (shouldUpdateAdmin) state.latestAdmin else state.palet.admin
                    }
                    val mergedAdmins = (state.adminOptions + admins + listOf(latestAdminServer).filter { it.isNotBlank() })
                        .distinctBy { it.lowercase() }
                        .sortedBy { it.lowercase() }
                    val updatedItems = if (shouldUpdateKode && oldKodePalet != nextKodePalet) {
                        state.items.mapIndexed { idx, item ->
                            val autoOld = AppHelpers.buildGalaranKodePapan(
                                if (item.urutU1 > 0) item.urutU1 else idx + 1,
                                oldKodePalet
                            )
                            if (item.kodePapan == autoOld) {
                                item.copy(
                                    kodePapan = AppHelpers.buildGalaranKodePapan(
                                        if (item.urutU1 > 0) item.urutU1 else idx + 1,
                                        nextKodePalet
                                    )
                                )
                            } else {
                                item
                            }
                        }
                    } else {
                        state.items
                    }

                    state.copy(
                        palet = state.palet.copy(
                            kodePalet = nextKodePalet,
                            admin = if (shouldUpdateAdmin) resolvedAdmin.trim() else state.palet.admin
                        ),
                        items = updatedItems,
                        adminOptions = mergedAdmins,
                        latestAdmin = latestAdminServer.ifBlank { state.latestAdmin },
                        logOptions = logs,
                        hargaRules = hargaRules.ifEmpty { state.hargaRules },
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
            val cleanItem = item.copy(kayu = state.effectiveKayuLabel)
            val updatedItems = state.items.toMutableList()
            if (editingIndex != null && editingIndex in updatedItems.indices) {
                updatedItems[editingIndex] = cleanItem
            } else {
                updatedItems.add(cleanItem)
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
                if (state.isPapanBasah) {
                    val res = repository.saveLocalPapanPalet(
                        prepared.toPapanPaletEntity(PapanSubType.BASAH.key),
                        state.items.map { it.toPapanItemEntity(state.effectiveKayuLabel) }
                    )
                    if (res.isSuccess) {
                        val saved = res.getOrThrow()
                        val savedDbItems = papanDao.getItemsForPalet(saved.localId)
                        val mergedItems = state.items.mapIndexed { idx, oldItem ->
                            val dbItem = savedDbItems.getOrNull(idx)
                            oldItem.copy(
                                localId = dbItem?.localId ?: oldItem.localId,
                                paletLocalId = saved.localId,
                                kayu = state.effectiveKayuLabel,
                                syncStatus = saved.syncStatus
                            )
                        }
                        openedAsExistingPalet = true
                        _uiState.update {
                            it.copy(
                                isEditMode = true,
                                palet = saved.toGalaranPaletEntity(mergedItems.size, mergedItems.sumOf { m -> m.cbm }),
                                items = mergedItems,
                                savedSuccessfully = true,
                                message = if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                                    "Palet ${saved.kode} tersimpan di perangkat & siap dikirim."
                                } else {
                                    "Palet ${saved.kode} tersimpan sebagai draf di perangkat."
                                }
                            )
                        }
                    } else {
                        _uiState.update {
                            it.copy(message = res.exceptionOrNull()?.message ?: "Gagal menyimpan palet papan.")
                        }
                    }
                } else {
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
                    if (state.isPapanBasah) {
                        val saveRes = repository.saveLocalPapanPalet(
                            prepared.toPapanPaletEntity(PapanSubType.BASAH.key),
                            state.items.map { it.toPapanItemEntity(state.effectiveKayuLabel) }
                        )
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
                        val syncRes = repository.syncPapanBasahPaletToMySql(
                            localId = saved.localId,
                            selectedKayu = state.effectiveKayuLabel,
                            fullItems = state.items
                        )
                        if (syncRes.isSuccess) {
                            val syncedPalet = syncRes.getOrThrow()
                            val syncedItems = state.items.map {
                                it.copy(
                                    paletLocalId = syncedPalet.localId,
                                    idPaletServer = syncedPalet.serverId,
                                    kayu = state.effectiveKayuLabel,
                                    syncStatus = SyncStatus.SYNCED_LOCKED
                                )
                            }
                            openedAsExistingPalet = true
                            _uiState.update {
                                it.copy(
                                    isEditMode = true,
                                    palet = syncedPalet.toGalaranPaletEntity(syncedItems.size, syncedItems.sumOf { m -> m.cbm }),
                                    items = syncedItems,
                                    isSyncing = false,
                                    savedSuccessfully = true,
                                    message = "Palet ${syncedPalet.kode} berhasil dikirim ke server & TERKUNCI."
                                )
                            }
                        } else {
                            val savedItems = state.items.map {
                                it.copy(paletLocalId = saved.localId, syncStatus = saved.syncStatus)
                            }
                            _uiState.update {
                                it.copy(
                                    isEditMode = true,
                                    palet = saved.toGalaranPaletEntity(savedItems.size, savedItems.sumOf { m -> m.cbm }),
                                    items = savedItems,
                                    isSyncing = false,
                                    message = syncRes.exceptionOrNull()?.message
                                        ?: "Gagal kirim ke server. Data tersimpan aman di perangkat."
                                )
                            }
                        }
                    } else {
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
                val res = if (state.isPapanBasah) {
                    repository.deleteLocalPapanPalet(state.palet.localId)
                } else {
                    repository.deleteLocalGalaranPalet(state.palet.localId)
                }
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

    private suspend fun getAllLocalAdmins(): List<String> {
        val gAdmins = runCatching { galaranDao.getDistinctAdmins() }.getOrDefault(emptyList())
        val pAdmins = runCatching { papanDao.getDistinctAdmins() }.getOrDefault(emptyList())
        return (gAdmins + pAdmins)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    private suspend fun getLocalLatestAdminByKayu(mode: InputPapanMode, kayu: String): String {
        val byKayu = if (mode == InputPapanMode.GALARAN) {
            runCatching { galaranDao.getLatestAdminByKayu(kayu) }.getOrNull()
                ?: runCatching { galaranDao.getLatestAdmin() }.getOrNull()
        } else {
            runCatching { papanDao.getLatestAdminByKayu(kayu) }.getOrNull()
                ?: runCatching { galaranDao.getLatestAdminByKayu(kayu) }.getOrNull()
        }
        return byKayu?.trim().orEmpty()
    }
}

private fun GalaranPaletEntity.toPapanPaletEntity(papanType: String): PapanPaletEntity {
    return PapanPaletEntity(
        localId = localId,
        serverId = serverId,
        papanType = papanType,
        kode = kodePalet,
        tglFilter = tglPalet,
        tglDisplay = tglPalet,
        namaDisplay = namaDisplay,
        bulan = bulan,
        wk = wk,
        wik = wik,
        wln = wln,
        hariLabel = hariLabel,
        admin = admin,
        jmlPcs = jmlPcs,
        totalCbm = totalCbm,
        syncStatus = syncStatus,
        lastSyncError = lastSyncError,
        updatedAtMs = updatedAtMs
    )
}

private fun PapanPaletEntity.toGalaranPaletEntity(
    jmlPcs: Int = this.jmlPcs,
    totalCbm: Double = this.totalCbm
): GalaranPaletEntity {
    return GalaranPaletEntity(
        localId = localId,
        serverId = serverId,
        kodePalet = kode,
        tglPalet = tglDisplay.ifBlank { tglFilter },
        namaDisplay = namaDisplay,
        bulan = bulan,
        wk = wk,
        wik = wik,
        wln = wln,
        hariLabel = hariLabel,
        admin = admin,
        jmlPcs = jmlPcs,
        totalCbm = totalCbm,
        syncStatus = syncStatus,
        lastSyncError = lastSyncError,
        updatedAtMs = updatedAtMs
    )
}

private fun GalaranItemEntity.toPapanItemEntity(defaultKayu: String): PapanItemEntity {
    return PapanItemEntity(
        localId = localId,
        serverId = serverId,
        paletLocalId = paletLocalId,
        idDetailServer = idPaletServer,
        idOvenServer = 0L,
        kodePapan = kodePapan,
        tValue = tValue,
        la = la,
        lb = lb,
        ta = ta,
        tb = tb,
        hargaRibuan = hargaRibuan,
        ukuran = ukuran,
        cbm = cbm,
        kayu = kayu.ifBlank { defaultKayu },
        urutU1 = urutU1,
        syncStatus = syncStatus
    )
}

private fun PapanItemEntity.toGalaranItemEntity(): GalaranItemEntity {
    val dims = ukuran.replace("×", "x").replace("X", "x").split("x")
        .mapNotNull { it.trim().replace(",", ".").toDoubleOrNull() }
    val pFromUk = dims.getOrNull(0) ?: 0.0
    val lFromUk = dims.getOrNull(1) ?: ((la + lb) / 2.0)
    val tFromUk = dims.getOrNull(2) ?: ((ta + tb) / 2.0)
    return GalaranItemEntity(
        localId = localId,
        serverId = serverId,
        paletLocalId = paletLocalId,
        idPaletServer = idDetailServer,
        kodePapan = kodePapan,
        tValue = tValue,
        pJadi = if (pFromUk > 0.0) pFromUk else tValue,
        lJadi = lFromUk,
        tJadi = tFromUk,
        la = la,
        lb = lb,
        ta = ta,
        tb = tb,
        hargaRibuan = hargaRibuan,
        ukuran = ukuran,
        cbm = cbm,
        kayu = kayu,
        urutU1 = urutU1,
        syncStatus = syncStatus
    )
}
