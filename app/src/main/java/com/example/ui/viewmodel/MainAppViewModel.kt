package com.example.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.MdfTebalEntity
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.PenerimaanDetailEntity
import com.example.data.local.PenerimaanEntity
import com.example.data.local.PenerimaanJenis
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanJenis
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SessionAndConfigEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TimberKayuFilter
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.AppRepository
import com.example.data.repository.AuthAndSettingsRepository
import com.example.data.repository.GalaranKayuLogOption
import com.example.data.repository.GalaranPaletWithItems
import com.example.data.repository.NotaWithLogs
import com.example.data.repository.OvenWithDetails
import com.example.data.repository.PapanPaletWithItems
import com.example.data.repository.PenerimaanWithDetails
import com.example.data.repository.TimberProofReport
import com.example.helpers.DatabaseHelpers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface LoginUiState {
    data object Idle : LoginUiState
    data class Progress(val stepMessage: String) : LoginUiState
    data object Success : LoginUiState
    data class Error(val message: String) : LoginUiState
}

sealed interface ChangePasswordUiState {
    data object Idle : ChangePasswordUiState
    data object Loading : ChangePasswordUiState
    data class Success(val message: String) : ChangePasswordUiState
    data class Error(val message: String) : ChangePasswordUiState
}

sealed interface TimberProofUiState {
    data object Idle : TimberProofUiState
    data object Loading : TimberProofUiState
    data class Success(val report: TimberProofReport) : TimberProofUiState
    data class Error(val routeDetail: String, val message: String) : TimberProofUiState
}

sealed interface ConnectionTestUiState {
    data object Idle : ConnectionTestUiState
    data object Testing : ConnectionTestUiState
    data object Discovering : ConnectionTestUiState
    data object Connecting : ConnectionTestUiState
    data class Success(
        val message: String,
        val detail: String,
        val host: String,
        val port: Int,
        val useCustomServer: Boolean
    ) : ConnectionTestUiState
    data class Error(
        val message: String,
        val detail: String = ""
    ) : ConnectionTestUiState
}

/**
 * ViewModel utama untuk Dashboard, Sesi Login/Ganti Password murni MySQL, Pengaturan,
 * Status Jaringan (LAN/WAN + Knocking), Daftar Kayu Log (HAS-Grid),
 * dan modul operasional Papan/Galaran/MDF/Rebusan/Penjualan.
 */
class MainAppViewModel(application: Application) : AndroidViewModel(application) {

    private val db = AppDatabase.getInstance(application)
    val authRepository = AuthAndSettingsRepository(application, db.sessionDao())
    val appRepository = AppRepository(
        application,
        db.sessionDao(),
        db.supplierDao(),
        db.timberDao(),
        db.penerimaanDao(),
        db.penjualanDao(),
        db.galaranDao(),
        db.papanDao(),
        db.mdfTebalDao(),
        db.ovenDao()
    )

    val sessionState: StateFlow<ActiveUserSession> = authRepository.activeSessionFlow

    val configState: StateFlow<SessionAndConfigEntity> = authRepository.configFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SessionAndConfigEntity())

    private val _connectionState = MutableStateFlow(
        DatabaseHelpers.ConnectionProbeResult(
            routeMode = DatabaseHelpers.NetworkRouteMode.OFFLINE,
            activeIpAddress = null,
            knockTicketRemainingMs = 0L,
            detailMessage = "Memeriksa jaringan..."
        )
    )
    val connectionState: StateFlow<DatabaseHelpers.ConnectionProbeResult> = _connectionState.asStateFlow()

    private val _loginState = MutableStateFlow<LoginUiState>(LoginUiState.Idle)
    val loginState: StateFlow<LoginUiState> = _loginState.asStateFlow()

    private val _changePasswordState = MutableStateFlow<ChangePasswordUiState>(ChangePasswordUiState.Idle)
    val changePasswordState: StateFlow<ChangePasswordUiState> = _changePasswordState.asStateFlow()

    private val _timberProofState = MutableStateFlow<TimberProofUiState>(TimberProofUiState.Idle)
    val timberProofState: StateFlow<TimberProofUiState> = _timberProofState.asStateFlow()

    private val _connectionTestState = MutableStateFlow<ConnectionTestUiState>(ConnectionTestUiState.Idle)
    val connectionTestState: StateFlow<ConnectionTestUiState> = _connectionTestState.asStateFlow()

    private val _showProofDialog = MutableStateFlow(false)
    val showProofDialog: StateFlow<Boolean> = _showProofDialog.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    val periodsState: StateFlow<List<SepekanPeriodEntity>> = appRepository.periodsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val suppliersState: StateFlow<List<SupplierEntity>> = appRepository.suppliersFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val mdfTebalState: StateFlow<List<MdfTebalEntity>> = appRepository.mdfTebalFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _nextMdfSequence = MutableStateFlow(1)
    val nextMdfSequence: StateFlow<Int> = _nextMdfSequence.asStateFlow()

    private val _selectedPeriod = MutableStateFlow<SepekanPeriodEntity?>(null)
    val selectedPeriod: StateFlow<SepekanPeriodEntity?> = _selectedPeriod.asStateFlow()

    private val _selectedTimberKayuType = MutableStateFlow(TimberKayuFilter.BAYUR)
    val selectedTimberKayuType: StateFlow<TimberKayuFilter> = _selectedTimberKayuType.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val notasWithLogsState: StateFlow<List<NotaWithLogs>> = combine(
        _selectedPeriod,
        _selectedTimberKayuType
    ) { period, kayuFilter ->
        period to kayuFilter
    }.flatMapLatest { (period, kayuFilter) ->
        appRepository.observeNotasWithLogs(
            tglAwal = period?.tglAwal.orEmpty(),
            tglAkhir = period?.tglAkhir.orEmpty(),
            kayuFilter = kayuFilter
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activePenerimaanJenis = MutableStateFlow(PenerimaanJenis.MDF_MASUK.key)

    @OptIn(ExperimentalCoroutinesApi::class)
    val penerimaanListState: StateFlow<List<PenerimaanWithDetails>> = combine(
        _activePenerimaanJenis,
        _selectedPeriod
    ) { jenis, period ->
        Triple(jenis, period?.tglAwal.orEmpty(), period?.tglAkhir.orEmpty())
    }.flatMapLatest { (jenis, tglAwal, tglAkhir) ->
        appRepository.observePenerimaanWithDetails(jenis, tglAwal, tglAkhir)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _activePenjualanJenis = MutableStateFlow(PenjualanJenis.KAYU.key)

    @OptIn(ExperimentalCoroutinesApi::class)
    val penjualanListState: StateFlow<List<PenjualanEntity>> = combine(
        _activePenjualanJenis,
        _selectedPeriod
    ) { jenis, period ->
        Triple(jenis, period?.tglAwal.orEmpty(), period?.tglAkhir.orEmpty())
    }.flatMapLatest { (jenis, tglAwal, tglAkhir) ->
        appRepository.observePenjualan(jenis, tglAwal, tglAkhir)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val penjualanWithKayuLogsState: StateFlow<List<com.example.data.repository.PenjualanWithKayuLogs>> = combine(
        _activePenjualanJenis,
        _selectedPeriod
    ) { jenis, period ->
        Triple(jenis, period?.tglAwal.orEmpty(), period?.tglAkhir.orEmpty())
    }.flatMapLatest { (jenis, tglAwal, tglAkhir) ->
        appRepository.observePenjualanWithKayuLogs(jenis, tglAwal, tglAkhir)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val galaranWithItemsState: StateFlow<List<GalaranPaletWithItems>> = _selectedPeriod
        .flatMapLatest { period ->
            appRepository.observeGalaranWithItems(
                tglAwal = period?.tglAwal.orEmpty(),
                tglAkhir = period?.tglAkhir.orEmpty()
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _nextGalaranNumber = MutableStateFlow(1)
    val nextGalaranNumber: StateFlow<Int> = _nextGalaranNumber.asStateFlow()

    private val _galaranAdminOptions = MutableStateFlow<List<String>>(emptyList())
    val galaranAdminOptions: StateFlow<List<String>> = _galaranAdminOptions.asStateFlow()

    private val _galaranLogOptions = MutableStateFlow<List<GalaranKayuLogOption>>(emptyList())
    val galaranLogOptions: StateFlow<List<GalaranKayuLogOption>> = _galaranLogOptions.asStateFlow()

    private val _latestGalaranAdmin = MutableStateFlow("")
    val latestGalaranAdmin: StateFlow<String> = _latestGalaranAdmin.asStateFlow()

    private val _selectedPapanType = MutableStateFlow(PapanSubType.BASAH)
    val selectedPapanType: StateFlow<PapanSubType> = _selectedPapanType.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val papanWithItemsState: StateFlow<List<PapanPaletWithItems>> = combine(
        _selectedPapanType,
        _selectedPeriod
    ) { papanType, period ->
        papanType to period
    }.flatMapLatest { (papanType, period) ->
        appRepository.observePapanWithItems(
            papanType = papanType,
            tglAwal = period?.tglAwal.orEmpty(),
            tglAkhir = period?.tglAkhir.orEmpty()
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isProbingNetwork = MutableStateFlow(false)
    val isProbingNetwork: StateFlow<Boolean> = _isProbingNetwork.asStateFlow()

    private val _isRefreshingList = MutableStateFlow(false)
    val isRefreshingList: StateFlow<Boolean> = _isRefreshingList.asStateFlow()

    private val _isRefreshingPenerimaan = MutableStateFlow(false)
    val isRefreshingPenerimaan: StateFlow<Boolean> = _isRefreshingPenerimaan.asStateFlow()

    private val _isRefreshingPenjualan = MutableStateFlow(false)
    val isRefreshingPenjualan: StateFlow<Boolean> = _isRefreshingPenjualan.asStateFlow()

    private val _isRefreshingGalaran = MutableStateFlow(false)
    val isRefreshingGalaran: StateFlow<Boolean> = _isRefreshingGalaran.asStateFlow()

    private val _isRefreshingPapan = MutableStateFlow(false)
    val isRefreshingPapan: StateFlow<Boolean> = _isRefreshingPapan.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val ovenWithDetailsState: StateFlow<List<OvenWithDetails>> = _selectedPeriod
        .flatMapLatest { period ->
            appRepository.observeOvenWithDetails(
                tglAwal = period?.tglAwal.orEmpty(),
                tglAkhir = period?.tglAkhir.orEmpty()
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _isRefreshingOven = MutableStateFlow(false)
    val isRefreshingOven: StateFlow<Boolean> = _isRefreshingOven.asStateFlow()

    private var timberRefreshJob: Job? = null
    private var penerimaanRefreshJob: Job? = null
    private var penjualanRefreshJob: Job? = null
    private var galaranRefreshJob: Job? = null
    private var papanRefreshJob: Job? = null
    private var ovenRefreshJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.ensureInitialConfigReady()
            refreshConnectionProbe()
            startAutomaticAccessRenewalLoop()
        }
    }

    /**
     * Menjamin perpanjangan akses jaringan berjalan otomatis sebelum batas 8 jam (diperbarui pada 7 jam 30 menit)
     * secara senyap di latar belakang tanpa diketahui pengguna.
     */
    private fun startAutomaticAccessRenewalLoop() {
        viewModelScope.launch {
            while (isActive) {
                val msUntilRenewal = authRepository.millisUntilNextWanRenewal()
                if (msUntilRenewal <= 0L) {
                    _connectionState.value = authRepository.ensureAutoRenewIfNeeded()
                    // Jika perangkat masih offline atau baru saja diperbarui, tunggu interval aman sebelum cek ulang
                    val nextWait = authRepository.millisUntilNextWanRenewal().coerceAtLeast(5L * 60L * 1000L)
                    delay(minOf(nextWait, 15L * 60L * 1000L))
                } else {
                    // Bangun minimal setiap 15 menit agar waktu tidur perangkat tetap terhitung akurat
                    delay(minOf(msUntilRenewal, 15L * 60L * 1000L))
                }
            }
        }
    }

    /**
     * Dipanggil otomatis saat aplikasi kembali dibuka dari latar belakang (ON_RESUME)
     * untuk memastikan masa akses 8 jam segera diperbarui bila hampir habis.
     */
    fun ensureConnectionReadyOnResume() {
        viewModelScope.launch {
            _connectionState.value = authRepository.ensureAutoRenewIfNeeded()
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun resetLoginState() {
        _loginState.value = LoginUiState.Idle
    }

    fun resetChangePasswordState() {
        _changePasswordState.value = ChangePasswordUiState.Idle
    }

    fun refreshConnectionProbe() {
        viewModelScope.launch {
            _isProbingNetwork.value = true
            _connectionState.value = authRepository.probeConnection()
            _isProbingNetwork.value = false
        }
    }

    fun resetConnectionTestState() {
        _connectionTestState.value = ConnectionTestUiState.Idle
    }

    fun testServerConnection(host: String, portText: String, useCustomServer: Boolean) {
        val cleanHost = host.trim()
        val parsedPort = portText.trim().toIntOrNull()
        if (cleanHost.isEmpty() || cleanHost.any { it.isWhitespace() } || parsedPort == null || parsedPort !in 1..65535) {
            _connectionTestState.value = ConnectionTestUiState.Error(
                message = "Koneksi Gagal",
                detail = "No IP server atau Port server tidak valid."
            )
            return
        }
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestUiState.Testing
            val outcome = authRepository.testServerConnection(
                host = cleanHost,
                port = parsedPort,
                useCustomServer = useCustomServer
            )
            _connectionTestState.value = if (outcome.success) {
                ConnectionTestUiState.Success(
                    message = outcome.message,
                    detail = outcome.detail,
                    host = cleanHost,
                    port = parsedPort,
                    useCustomServer = useCustomServer
                )
            } else {
                ConnectionTestUiState.Error(
                    message = outcome.message,
                    detail = outcome.detail
                )
            }
        }
    }

    fun discoverLocalServer(preferredHost: String, preferredPortText: String) {
        val preferredPort = preferredPortText.trim().toIntOrNull() ?: DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        viewModelScope.launch {
            _connectionTestState.value = ConnectionTestUiState.Discovering
            val outcome = authRepository.discoverLocalServer(
                preferredHost = preferredHost,
                preferredPort = preferredPort
            )
            _connectionTestState.value = if (outcome.found) {
                ConnectionTestUiState.Success(
                    message = outcome.message,
                    detail = outcome.detail,
                    host = outcome.host,
                    port = outcome.port,
                    useCustomServer = true
                )
            } else {
                ConnectionTestUiState.Error(
                    message = outcome.message,
                    detail = outcome.detail
                )
            }
        }
    }

    fun connectServer(
        host: String,
        portText: String,
        useCustomServer: Boolean,
        onConnected: () -> Unit = {}
    ) {
        val cleanHost = host.trim()
        val parsedPort = portText.trim().toIntOrNull()
            ?: if (useCustomServer) DatabaseHelpers.DEFAULT_LOCAL_PC_PORT else DatabaseHelpers.ONLINE_WAN_PORT
        viewModelScope.launch {
            _isProbingNetwork.value = true
            _connectionTestState.value = ConnectionTestUiState.Connecting
            try {
                // Hentikan sinkronisasi latar belakang yang mungkin masih memakai koneksi server lama
                timberRefreshJob?.cancel()
                penerimaanRefreshJob?.cancel()
                penjualanRefreshJob?.cancel()
                galaranRefreshJob?.cancel()
                papanRefreshJob?.cancel()
                ovenRefreshJob?.cancel()

                val previousWulan = _selectedPeriod.value?.wulan
                val probe = authRepository.saveAndApplyServerConfig(
                    host = cleanHost,
                    port = parsedPort,
                    useCustomServer = useCustomServer
                )
                _connectionState.value = probe

                // Sinkron ulang pengaturan perusahaan & seluruh cache database lokal dari server baru
                authRepository.loadSettingsFromServer()
                val summary = appRepository.resyncAllForActiveServer(
                    database = db,
                    preferredWulan = previousWulan
                )
                _selectedPeriod.value = summary.activePeriod
                _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
                _nextGalaranNumber.value = appRepository.getNextGalaranPaletNumber()
                _galaranAdminOptions.value = appRepository.fetchGalaranAdminSuggestions()
                _galaranLogOptions.value = appRepository.fetchAvailableGalaranKayuLogs()
                val lastAdmin = appRepository.fetchLatestGalaranAdmin()
                if (lastAdmin.isNotBlank()) {
                    _latestGalaranAdmin.value = lastAdmin
                }

                if (sessionState.value.isLoggedIn) {
                    runTimberProofCheck(openDialog = false)
                }

                val targetLabel = if (useCustomServer) {
                    "Server Lokal ($cleanHost:$parsedPort)"
                } else {
                    "Server Online"
                }
                _statusBanner.value = if (probe.routeMode == DatabaseHelpers.NetworkRouteMode.OFFLINE) {
                    "Koneksi disimpan ($targetLabel), tetapi server belum terjangkau untuk sinkronisasi."
                } else {
                    "Terhubung ke $targetLabel & database lokal diperbarui."
                }
                _connectionTestState.value = ConnectionTestUiState.Idle
                onConnected()
            } finally {
                _isProbingNetwork.value = false
            }
        }
    }

    fun login(userId: String, password: String) {
        viewModelScope.launch {
            _loginState.value = LoginUiState.Progress("Menghubungkan ke server perusahaan...")
            val result = authRepository.loginDirectMySql(
                userIdInput = userId,
                passwordInput = password,
                onStepProgress = { stepMsg ->
                    _loginState.value = LoginUiState.Progress(stepMsg)
                }
            )
            _connectionState.value = authRepository.probeConnection()
            if (result.isSuccess) {
                _loginState.value = LoginUiState.Success
                runTimberProofCheck(openDialog = true)
                loadInitialPeriodsAndSuppliers()
            } else {
                _loginState.value = LoginUiState.Error(
                    result.exceptionOrNull()?.message ?: "Login gagal."
                )
            }
        }
    }

    /**
     * Menjalankan pembuktian live query `produksi.kayu_log` langsung ke MySQL (tanpa SQLite)
     * dan menampilkan hasilnya pada popup pesan otomatis atau saat tombol uji ulang ditekan.
     */
    fun runTimberProofCheck(openDialog: Boolean = true) {
        viewModelScope.launch {
            if (openDialog) {
                _showProofDialog.value = true
            }
            _timberProofState.value = TimberProofUiState.Loading
            val probe = authRepository.probeConnection()
            _connectionState.value = probe
            val proofRes = authRepository.fetchTimberLogProofDirectMySql()
            if (proofRes.isSuccess) {
                _timberProofState.value = TimberProofUiState.Success(proofRes.getOrThrow())
            } else {
                _timberProofState.value = TimberProofUiState.Error(
                    routeDetail = probe.detailMessage,
                    message = proofRes.exceptionOrNull()?.message ?: "Gagal memuat ringkasan data kayu."
                )
            }
        }
    }

    fun dismissProofDialog() {
        _showProofDialog.value = false
    }

    fun changePassword(oldPassword: String, newPassword: String, confirmPassword: String) {
        viewModelScope.launch {
            _changePasswordState.value = ChangePasswordUiState.Loading
            val res = authRepository.changePasswordDirectMySql(oldPassword, newPassword, confirmPassword)
            if (res.isSuccess) {
                _changePasswordState.value = ChangePasswordUiState.Success(
                    res.getOrDefault("Kata sandi berhasil diperbarui.")
                )
            } else {
                _changePasswordState.value = ChangePasswordUiState.Error(
                    res.exceptionOrNull()?.message ?: "Gagal memperbarui kata sandi."
                )
            }
        }
    }

    fun logout() {
        authRepository.logout()
        _loginState.value = LoginUiState.Idle
        _timberProofState.value = TimberProofUiState.Idle
        _showProofDialog.value = false
        _statusBanner.value = "Anda telah keluar dari aplikasi."
    }

    fun loadSettings() {
        viewModelScope.launch {
            authRepository.loadSettingsFromServer()
            _connectionState.value = authRepository.probeConnection()
        }
    }

    fun saveSettings(
        alamat: String,
        adminPenjualan: String,
        adminTeliKayu: String,
        adminTeliPapan: String
    ) {
        viewModelScope.launch {
            val res = authRepository.saveSettings(
                alamat = alamat,
                adminPenjualan = adminPenjualan,
                adminTeliKayu = adminTeliKayu,
                adminTeliPapan = adminTeliPapan
            )
            _statusBanner.value = res.getOrNull() ?: res.exceptionOrNull()?.message
        }
    }

    private suspend fun loadInitialPeriodsAndSuppliers() {
        val periodRes = appRepository.refreshSepekanPeriods()
        val list = periodRes.getOrDefault(emptyList())
        val currentWulan = _selectedPeriod.value?.wulan
        val resolvedPeriod = list.firstOrNull { it.wulan == currentWulan } ?: list.firstOrNull()
        if (resolvedPeriod != null) {
            _selectedPeriod.value = resolvedPeriod
        }
        appRepository.refreshSuppliers()
        _selectedPeriod.value?.let { p ->
            appRepository.refreshTimberListFromServer(p.tglAwal, p.tglAkhir, _selectedTimberKayuType.value)
        }
    }

    fun selectTimberKayuType(type: TimberKayuFilter) {
        if (_selectedTimberKayuType.value == type) return
        _selectedTimberKayuType.value = type
        refreshTimberList()
    }

    fun selectPeriod(period: SepekanPeriodEntity) {
        _selectedPeriod.value = period
        refreshTimberList()
    }

    fun refreshTimberList() {
        timberRefreshJob?.cancel()
        timberRefreshJob = viewModelScope.launch {
            _isRefreshingList.value = true
            try {
                _connectionState.value = authRepository.probeConnection()
                var period = _selectedPeriod.value
                if (period == null || periodsState.value.isEmpty()) {
                    val periodRes = appRepository.refreshSepekanPeriods()
                    val list = periodRes.getOrDefault(emptyList())
                    if (_selectedPeriod.value == null && list.isNotEmpty()) {
                        _selectedPeriod.value = list.first()
                        period = _selectedPeriod.value
                    }
                }
                val activePeriod = period
                if (activePeriod != null) {
                    val res = appRepository.refreshTimberListFromServer(
                        tglAwal = activePeriod.tglAwal,
                        tglAkhir = activePeriod.tglAkhir,
                        kayuFilter = _selectedTimberKayuType.value
                    )
                    if (res.isFailure) {
                        _statusBanner.value = "Menampilkan data yang tersimpan di perangkat."
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _statusBanner.value = "Menampilkan data yang tersimpan di perangkat."
            } finally {
                _isRefreshingList.value = false
            }
        }
    }

    fun syncAllReadyNotas() {
        viewModelScope.launch {
            _isRefreshingList.value = true
            _connectionState.value = authRepository.probeConnection()
            val (ok, fail) = appRepository.syncAllReadyNotas()
            _statusBanner.value = when {
                ok == 0 && fail == 0 -> "Semua nota yang lengkap sudah terkirim dan terkunci."
                fail == 0 -> "$ok nota berhasil dikirim ke server & dikunci."
                else -> "$ok nota terkirim & terkunci, $fail nota masih tersimpan aman di perangkat."
            }
            _isRefreshingList.value = false
        }
    }

    fun deleteLocalNota(localId: Long) {
        viewModelScope.launch {
            val res = appRepository.deleteLocalNota(localId)
            _statusBanner.value = if (res.isSuccess) {
                "Nota penerimaan lokal berhasil dihapus."
            } else {
                res.exceptionOrNull()?.message ?: "Gagal menghapus nota penerimaan."
            }
        }
    }

    fun deletePenerimaanKayu(nota: KayuMasukEntity) {
        viewModelScope.launch {
            _isRefreshingList.value = true
            try {
                val res = appRepository.deletePenerimaanKayu(nota)
                _statusBanner.value = if (res.isSuccess) {
                    val deletedLogs = res.getOrDefault(0)
                    if (nota.serverId != null && nota.serverId > 0L) {
                        "Penerimaan ${nota.kodeNota} dihapus dari server beserta $deletedLogs batang kayu log."
                    } else {
                        "Nota penerimaan lokal ${nota.kodeNota} berhasil dihapus."
                    }
                } else {
                    res.exceptionOrNull()?.message ?: "Gagal menghapus penerimaan ${nota.kodeNota}."
                }
            } finally {
                _isRefreshingList.value = false
            }
        }
    }

    // --- Penerimaan MDF & Aktivitas Rebusan (Entitas & Query Terpisah: `PenerimaanEntity`) ---

    fun openPenerimaanModule(jenisPenerimaan: String) {
        _activePenerimaanJenis.value = jenisPenerimaan
        if (jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
            viewModelScope.launch {
                _nextMdfSequence.value = appRepository.getLocalNextMdfSequenceNumber()
                appRepository.refreshSuppliers()
                appRepository.refreshMdfTebalCatalog()
                _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
            }
        }
        refreshPenerimaan(jenisPenerimaan)
    }

    fun selectPeriodForPenerimaan(period: SepekanPeriodEntity, jenisPenerimaan: String) {
        _activePenerimaanJenis.value = jenisPenerimaan
        _selectedPeriod.value = period
        refreshPenerimaan(jenisPenerimaan)
    }

    fun refreshMdfSupportData() {
        viewModelScope.launch {
            _nextMdfSequence.value = maxOf(_nextMdfSequence.value, appRepository.getLocalNextMdfSequenceNumber())
            appRepository.refreshSuppliers()
            appRepository.refreshMdfTebalCatalog()
            _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
        }
    }

    fun refreshPenerimaan(jenisPenerimaan: String) {
        _activePenerimaanJenis.value = jenisPenerimaan
        penerimaanRefreshJob?.cancel()
        penerimaanRefreshJob = viewModelScope.launch {
            _isRefreshingPenerimaan.value = true
            try {
                if (jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
                    _nextMdfSequence.value = maxOf(_nextMdfSequence.value, appRepository.getLocalNextMdfSequenceNumber())
                    appRepository.refreshMdfTebalCatalog()
                }
                var period = _selectedPeriod.value
                if (period == null || periodsState.value.isEmpty()) {
                    val periodRes = appRepository.refreshSepekanPeriods()
                    val list = periodRes.getOrDefault(emptyList())
                    if (_selectedPeriod.value == null && list.isNotEmpty()) {
                        _selectedPeriod.value = list.first()
                        period = _selectedPeriod.value
                    }
                }
                val res = appRepository.refreshPenerimaanFromServer(
                    jenisPenerimaan = jenisPenerimaan,
                    tglAwal = period?.tglAwal.orEmpty(),
                    tglAkhir = period?.tglAkhir.orEmpty()
                )
                if (jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
                    _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
                }
                if (res.isSuccess) {
                    val info = res.getOrThrow()
                    if (!info.tableMatched) {
                        _statusBanner.value = "Menampilkan data lokal (tabel penerimaan belum tersedia di server)."
                    }
                } else {
                    _statusBanner.value = "Menampilkan data penerimaan yang tersimpan di perangkat."
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _statusBanner.value = "Menampilkan data penerimaan yang tersimpan di perangkat."
            } finally {
                _isRefreshingPenerimaan.value = false
            }
        }
    }

    fun savePenerimaan(
        item: PenerimaanEntity,
        details: List<PenerimaanDetailEntity> = emptyList()
    ) {
        viewModelScope.launch {
            val res = appRepository.savePenerimaan(item, details)
            if (item.jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
                _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
            }
            _statusBanner.value = if (res.isSuccess) {
                val saved = res.getOrThrow()
                if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                    "Dokumen penerimaan tersimpan & siap dikirim."
                } else {
                    "Dokumen penerimaan tersimpan sebagai draf (lengkapi tanggal, supplier/bagian, dan jumlah)."
                }
            } else {
                res.exceptionOrNull()?.message
            }
        }
    }

    fun lockPenerimaanOnline(
        item: PenerimaanEntity,
        details: List<PenerimaanDetailEntity> = emptyList()
    ) {
        viewModelScope.launch {
            _isRefreshingPenerimaan.value = true
            _connectionState.value = authRepository.probeConnection()
            val res = appRepository.lockPenerimaanAfterServerCheck(item, details)
            if (item.jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
                _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
            }
            _statusBanner.value = if (res.isSuccess) {
                "Dokumen ${item.kodeDokumen} berhasil dikirim ke server & terkunci."
            } else {
                res.exceptionOrNull()?.message
            }
            _isRefreshingPenerimaan.value = false
        }
    }

    fun syncAllReadyPenerimaan(jenisPenerimaan: String) {
        viewModelScope.launch {
            _isRefreshingPenerimaan.value = true
            _connectionState.value = authRepository.probeConnection()
            val (ok, fail) = appRepository.syncAllReadyPenerimaan(jenisPenerimaan)
            if (jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
                _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
            }
            _statusBanner.value = when {
                ok == 0 && fail == 0 -> "Semua dokumen penerimaan lengkap sudah terkirim dan terkunci."
                fail == 0 -> "$ok dokumen penerimaan berhasil dikirim ke server & dikunci."
                else -> "$ok dokumen terkirim & terkunci, $fail dokumen masih tersimpan aman di perangkat."
            }
            _isRefreshingPenerimaan.value = false
        }
    }

    fun deletePenerimaan(localId: Long) {
        viewModelScope.launch {
            val res = appRepository.deletePenerimaan(localId)
            if (_activePenerimaanJenis.value.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
                _nextMdfSequence.value = appRepository.getNextMdfSequenceNumber()
            }
            _statusBanner.value = if (res.isSuccess) {
                "Dokumen penerimaan lokal berhasil dihapus."
            } else {
                res.exceptionOrNull()?.message
            }
        }
    }

    // --- Penjualan Kayu, Papan & MDF (Entitas & Query Terpisah: `PenjualanEntity`) ---

    fun openPenjualanModule(jenisPenjualan: String) {
        _activePenjualanJenis.value = jenisPenjualan
        refreshPenjualan(jenisPenjualan)
    }

    fun selectPeriodForPenjualan(period: SepekanPeriodEntity, jenisPenjualan: String) {
        _activePenjualanJenis.value = jenisPenjualan
        _selectedPeriod.value = period
        refreshPenjualan(jenisPenjualan)
    }

    fun refreshPenjualan(jenisPenjualan: String) {
        _activePenjualanJenis.value = jenisPenjualan
        penjualanRefreshJob?.cancel()
        penjualanRefreshJob = viewModelScope.launch {
            _isRefreshingPenjualan.value = true
            try {
                var period = _selectedPeriod.value
                if (period == null || periodsState.value.isEmpty()) {
                    val periodRes = appRepository.refreshSepekanPeriods()
                    val list = periodRes.getOrDefault(emptyList())
                    if (_selectedPeriod.value == null && list.isNotEmpty()) {
                        _selectedPeriod.value = list.first()
                        period = _selectedPeriod.value
                    }
                }
                val res = appRepository.refreshPenjualanFromServer(
                    jenisPenjualan = jenisPenjualan,
                    tglAwal = period?.tglAwal.orEmpty(),
                    tglAkhir = period?.tglAkhir.orEmpty()
                )
                if (res.isSuccess) {
                    val info = res.getOrThrow()
                    if (!info.tableMatched) {
                        _statusBanner.value = "Menampilkan data lokal (tabel penjualan belum tersedia di server)."
                    }
                } else {
                    _statusBanner.value = "Menampilkan data penjualan yang tersimpan di perangkat."
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _statusBanner.value = "Menampilkan data penjualan yang tersimpan di perangkat."
            } finally {
                _isRefreshingPenjualan.value = false
            }
        }
    }

    fun savePenjualan(item: PenjualanEntity) {
        viewModelScope.launch {
            val res = appRepository.savePenjualan(item)
            _statusBanner.value = if (res.isSuccess) {
                val saved = res.getOrThrow()
                if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                    "Catatan penjualan tersimpan & siap dikirim."
                } else {
                    "Catatan penjualan tersimpan sebagai draf (lengkapi tanggal, pembeli, dan jumlah)."
                }
            } else {
                res.exceptionOrNull()?.message
            }
        }
    }

    fun lockPenjualanOnline(item: PenjualanEntity) {
        viewModelScope.launch {
            _isRefreshingPenjualan.value = true
            _connectionState.value = authRepository.probeConnection()
            val res = appRepository.lockPenjualanAfterServerCheck(item)
            _statusBanner.value = if (res.isSuccess) {
                "Penjualan ${item.kodeDokumen} berhasil dikirim ke server & terkunci."
            } else {
                res.exceptionOrNull()?.message
            }
            _isRefreshingPenjualan.value = false
        }
    }

    fun syncAllReadyPenjualan(jenisPenjualan: String) {
        viewModelScope.launch {
            _isRefreshingPenjualan.value = true
            _connectionState.value = authRepository.probeConnection()
            val (ok, fail) = appRepository.syncAllReadyPenjualan(jenisPenjualan)
            _statusBanner.value = when {
                ok == 0 && fail == 0 -> "Semua catatan penjualan lengkap sudah terkirim dan terkunci."
                fail == 0 -> "$ok catatan penjualan berhasil dikirim ke server & dikunci."
                else -> "$ok catatan terkirim & terkunci, $fail catatan masih tersimpan aman di perangkat."
            }
            _isRefreshingPenjualan.value = false
        }
    }

    fun deletePenjualan(localId: Long) {
        viewModelScope.launch {
            val res = appRepository.deletePenjualan(localId)
            _statusBanner.value = if (res.isSuccess) {
                "Catatan penjualan lokal berhasil dihapus."
            } else {
                res.exceptionOrNull()?.message
            }
        }
    }

    suspend fun loadPenjualanKayuDetails(
        master: PenjualanEntity
    ): List<com.example.data.local.PenjualanKayuLogDetailEntity> {
        return appRepository.fetchPenjualanKayuDetails(master).getOrDefault(emptyList())
    }

    fun deletePenjualanKayu(item: PenjualanEntity) {
        viewModelScope.launch {
            _isRefreshingPenjualan.value = true
            try {
                val res = appRepository.deletePenjualanKayu(item)
                _statusBanner.value = if (res.isSuccess) {
                    val resetCount = res.getOrDefault(0)
                    if (resetCount > 0) {
                        "Penjualan ${item.kodeDokumen} dihapus & $resetCount kayu log dikembalikan (id_jual = 0)."
                    } else {
                        "Penjualan ${item.kodeDokumen} berhasil dihapus."
                    }
                } else {
                    res.exceptionOrNull()?.message ?: "Gagal menghapus penjualan ${item.kodeDokumen}."
                }
            } finally {
                _isRefreshingPenjualan.value = false
            }
        }
    }

    // --- Penerimaan Galaran (`produksi.papan_graji` + `produksi.papan_palet`) ---

    fun openGalaranModule() {
        refreshGalaranSupportData()
        refreshGalaranList()
    }

    fun selectPeriodForGalaran(period: SepekanPeriodEntity) {
        _selectedPeriod.value = period
        refreshGalaranList()
    }

    fun refreshGalaranSupportData() {
        viewModelScope.launch {
            _nextGalaranNumber.value = maxOf(_nextGalaranNumber.value, appRepository.getLocalNextGalaranPaletNumber())
            val admins = appRepository.fetchGalaranAdminSuggestions()
            if (admins.isNotEmpty()) {
                _galaranAdminOptions.value = admins
            }
            _galaranLogOptions.value = appRepository.fetchAvailableGalaranKayuLogs()
            val lastAdmin = appRepository.fetchLatestGalaranAdmin()
            if (lastAdmin.isNotBlank()) {
                _latestGalaranAdmin.value = lastAdmin
            }
            _nextGalaranNumber.value = appRepository.getNextGalaranPaletNumber()
        }
    }

    fun refreshGalaranList() {
        galaranRefreshJob?.cancel()
        galaranRefreshJob = viewModelScope.launch {
            _isRefreshingGalaran.value = true
            try {
                _nextGalaranNumber.value = maxOf(_nextGalaranNumber.value, appRepository.getLocalNextGalaranPaletNumber())
                var period = _selectedPeriod.value
                if (period == null || periodsState.value.isEmpty()) {
                    val periodRes = appRepository.refreshSepekanPeriods()
                    val list = periodRes.getOrDefault(emptyList())
                    if (_selectedPeriod.value == null && list.isNotEmpty()) {
                        _selectedPeriod.value = list.first()
                        period = _selectedPeriod.value
                    }
                }
                val activePeriod = period
                if (activePeriod != null) {
                    val res = appRepository.refreshGalaranFromServer(
                        tglAwal = activePeriod.tglAwal,
                        tglAkhir = activePeriod.tglAkhir
                    )
                    if (res.isFailure) {
                        _statusBanner.value = "Menampilkan data galaran yang tersimpan di perangkat."
                    }
                }
                val admins = appRepository.fetchGalaranAdminSuggestions()
                if (admins.isNotEmpty()) {
                    _galaranAdminOptions.value = admins
                }
                _galaranLogOptions.value = appRepository.fetchAvailableGalaranKayuLogs()
                val lastAdmin = appRepository.fetchLatestGalaranAdmin()
                if (lastAdmin.isNotBlank()) {
                    _latestGalaranAdmin.value = lastAdmin
                }
                _nextGalaranNumber.value = appRepository.getNextGalaranPaletNumber()
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _statusBanner.value = "Menampilkan data galaran yang tersimpan di perangkat."
            } finally {
                _isRefreshingGalaran.value = false
            }
        }
    }

    fun saveGalaranPalet(
        palet: GalaranPaletEntity,
        items: List<GalaranItemEntity>,
        syncAfterSave: Boolean = false
    ) {
        viewModelScope.launch {
            val saveRes = appRepository.saveLocalGalaranPalet(palet, items)
            if (saveRes.isFailure) {
                _statusBanner.value = saveRes.exceptionOrNull()?.message
                return@launch
            }
            val saved = saveRes.getOrThrow()
            if (syncAfterSave) {
                _isRefreshingGalaran.value = true
                _connectionState.value = authRepository.probeConnection()
                val syncRes = appRepository.syncGalaranPaletToMySql(saved.localId)
                _statusBanner.value = if (syncRes.isSuccess) {
                    "Palet ${saved.kodePalet} berhasil dikirim ke server & dikunci."
                } else {
                    syncRes.exceptionOrNull()?.message ?: "Data tersimpan aman di perangkat."
                }
                _isRefreshingGalaran.value = false
            } else {
                _statusBanner.value = if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                    "Palet ${saved.kodePalet} tersimpan & siap dikirim."
                } else {
                    "Palet ${saved.kodePalet} tersimpan sebagai draf."
                }
            }
            refreshGalaranSupportData()
        }
    }

    fun syncAllReadyGalaran() {
        viewModelScope.launch {
            _isRefreshingGalaran.value = true
            _connectionState.value = authRepository.probeConnection()
            val (ok, fail) = appRepository.syncAllReadyGalaranPalets()
            _statusBanner.value = when {
                ok == 0 && fail == 0 -> "Semua palet galaran yang lengkap sudah terkirim dan terkunci."
                fail == 0 -> "$ok palet galaran berhasil dikirim ke server & dikunci."
                else -> "$ok palet galaran terkirim & terkunci, $fail palet masih tersimpan aman di perangkat."
            }
            refreshGalaranSupportData()
            _isRefreshingGalaran.value = false
        }
    }

    fun deleteGalaranPalet(localId: Long) {
        viewModelScope.launch {
            val res = appRepository.deleteLocalGalaranPalet(localId)
            _statusBanner.value = if (res.isSuccess) {
                "Palet galaran lokal berhasil dihapus."
            } else {
                res.exceptionOrNull()?.message
            }
            refreshGalaranSupportData()
        }
    }

    // --- Penerimaan Papan (`Papan Basah`, `Papan Kering`, `Papan Siap Pakai`) ---

    fun openPapanModule() {
        refreshPapanList()
    }

    fun selectPapanType(type: PapanSubType) {
        if (_selectedPapanType.value != type) {
            _selectedPapanType.value = type
        }
        refreshPapanList()
    }

    fun selectPeriodForPapan(period: SepekanPeriodEntity) {
        _selectedPeriod.value = period
        refreshPapanList()
    }

    fun refreshPapanList() {
        val activeType = _selectedPapanType.value
        papanRefreshJob?.cancel()
        papanRefreshJob = viewModelScope.launch {
            _isRefreshingPapan.value = true
            try {
                var period = _selectedPeriod.value
                if (period == null || periodsState.value.isEmpty()) {
                    val periodRes = appRepository.refreshSepekanPeriods()
                    val list = periodRes.getOrDefault(emptyList())
                    if (_selectedPeriod.value == null && list.isNotEmpty()) {
                        _selectedPeriod.value = list.first()
                        period = _selectedPeriod.value
                    }
                }
                val activePeriod = period
                if (activePeriod != null) {
                    val res = appRepository.refreshPapanFromServer(
                        papanType = activeType,
                        tglAwal = activePeriod.tglAwal,
                        tglAkhir = activePeriod.tglAkhir
                    )
                    if (res.isFailure) {
                        _statusBanner.value = "Menampilkan data ${activeType.label.lowercase()} yang tersimpan di perangkat."
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _statusBanner.value = "Menampilkan data ${activeType.label.lowercase()} yang tersimpan di perangkat."
            } finally {
                _isRefreshingPapan.value = false
            }
        }
    }

    fun savePapanPalet(
        palet: PapanPaletEntity,
        items: List<PapanItemEntity>,
        syncAfterSave: Boolean = false
    ) {
        viewModelScope.launch {
            val saveRes = appRepository.saveLocalPapanPalet(palet, items)
            if (saveRes.isFailure) {
                _statusBanner.value = saveRes.exceptionOrNull()?.message
                return@launch
            }
            val saved = saveRes.getOrThrow()
            if (syncAfterSave) {
                _isRefreshingPapan.value = true
                _connectionState.value = authRepository.probeConnection()
                val syncRes = appRepository.syncPapanPaletToMySql(saved.localId)
                _statusBanner.value = if (syncRes.isSuccess) {
                    "Palet ${saved.kode} berhasil dikirim ke server & dikunci."
                } else {
                    syncRes.exceptionOrNull()?.message ?: "Data tersimpan aman di perangkat."
                }
                _isRefreshingPapan.value = false
            } else {
                _statusBanner.value = if (saved.syncStatus == SyncStatus.READY_TO_SYNC) {
                    "Palet ${saved.kode} tersimpan & siap dikirim."
                } else {
                    "Palet ${saved.kode} tersimpan sebagai draf."
                }
            }
        }
    }

    fun syncAllReadyPapan() {
        val activeType = _selectedPapanType.value
        viewModelScope.launch {
            _isRefreshingPapan.value = true
            _connectionState.value = authRepository.probeConnection()
            val (ok, fail) = appRepository.syncAllReadyPapanPalets(activeType)
            _statusBanner.value = when {
                ok == 0 && fail == 0 -> "Semua palet ${activeType.label.lowercase()} yang lengkap sudah terkirim dan terkunci."
                fail == 0 -> "$ok palet ${activeType.label.lowercase()} berhasil dikirim ke server & dikunci."
                else -> "$ok palet terkirim & terkunci, $fail palet masih tersimpan aman di perangkat."
            }
            _isRefreshingPapan.value = false
        }
    }

    fun deletePapanPalet(localId: Long) {
        viewModelScope.launch {
            val res = appRepository.deleteLocalPapanPalet(localId)
            _statusBanner.value = if (res.isSuccess) {
                "Palet papan lokal berhasil dihapus."
            } else {
                res.exceptionOrNull()?.message
            }
        }
    }

    // --- Oven Kayu (`produksi.papan_oven` + `produksi.papan_graji`) ---

    fun openOvenModule() {
        refreshOvenList()
    }

    fun selectPeriodForOven(period: SepekanPeriodEntity) {
        _selectedPeriod.value = period
        refreshOvenList()
    }

    fun refreshOvenList() {
        ovenRefreshJob?.cancel()
        ovenRefreshJob = viewModelScope.launch {
            _isRefreshingOven.value = true
            try {
                _connectionState.value = authRepository.probeConnection()
                var period = _selectedPeriod.value
                if (period == null || periodsState.value.isEmpty()) {
                    val periodRes = appRepository.refreshSepekanPeriods()
                    val list = periodRes.getOrDefault(emptyList())
                    if (_selectedPeriod.value == null && list.isNotEmpty()) {
                        _selectedPeriod.value = list.first()
                        period = _selectedPeriod.value
                    }
                }
                val activePeriod = period
                if (activePeriod != null) {
                    val res = appRepository.refreshOvenFromServer(
                        tglAwal = activePeriod.tglAwal,
                        tglAkhir = activePeriod.tglAkhir
                    )
                    if (res.isFailure) {
                        _statusBanner.value = "Menampilkan data oven kayu yang tersimpan di perangkat."
                    }
                }
            } catch (ce: kotlinx.coroutines.CancellationException) {
                throw ce
            } catch (_: Throwable) {
                _statusBanner.value = "Menampilkan data oven kayu yang tersimpan di perangkat."
            } finally {
                _isRefreshingOven.value = false
            }
        }
    }
}
