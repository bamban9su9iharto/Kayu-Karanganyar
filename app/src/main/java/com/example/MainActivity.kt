package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.core.configureAppCheck
import com.example.ui.screens.AiChatScreen
import com.example.ui.screens.AiImageStudioScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GalaranListScreen
import com.example.ui.screens.InputPapanScreen
import com.example.ui.screens.JualFormScreen
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OvenListScreen
import com.example.ui.screens.PENERIMAAN_JENIS_KAYU_LOG
import com.example.ui.screens.PapanListScreen
import com.example.ui.screens.PenerimaanListScreen
import com.example.ui.screens.PenjualanListScreen
import com.example.ui.screens.RebusanScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TeliFormScreen
import com.example.ui.theme.KayuKaranganyarTheme
import com.example.ui.viewmodel.InputPapanMode
import com.example.ui.viewmodel.MainAppViewModel
import android.net.Uri

/**
 * Rute unik untuk Navigation Compose pada seluruh layar Kayu Karanganyar.
 */
object AppRoutes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_LOGIN = "login"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_PENERIMAAN = "penerimaan/{jenis}/{title}"
    const val ROUTE_PAPAN_LIST = "papan_list"
    const val ROUTE_OVEN_LIST = "oven_list"
    const val ROUTE_GALARAN_LIST = "galaran_list"
    const val ROUTE_REBUSAN = "rebusan"
    const val ROUTE_INPUT_PAPAN = "input_papan/{paletId}/{mode}"
    const val ROUTE_TELI_FORM = "teli_form/{notaId}/{kayu}"
    const val ROUTE_PENJUALAN = "penjualan/{jenis}/{title}"
    const val ROUTE_JUAL_FORM = "jual_form/{penjualanId}"
    const val ROUTE_AI_CHAT = "ai_chat"
    const val ROUTE_AI_IMAGE = "ai_image"

    fun inputPapanRoute(
        paletId: Long = 0L,
        mode: InputPapanMode = InputPapanMode.GALARAN
    ): String = "input_papan/$paletId/${mode.key}"
    fun teliFormRoute(notaId: Long, kayu: String): String = "teli_form/$notaId/${Uri.encode(kayu)}"
    fun jualFormRoute(penjualanId: Long = 0L): String = "jual_form/$penjualanId"
    fun penerimaanRoute(
        jenis: String = PENERIMAAN_JENIS_KAYU_LOG,
        title: String = "Daftar Kayu Log"
    ): String {
        return "penerimaan/${Uri.encode(jenis)}/${Uri.encode(title)}"
    }
    fun penjualanRoute(jenis: String, title: String): String {
        return "penjualan/${Uri.encode(jenis)}/${Uri.encode(title)}"
    }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // WAJIB: Konfigurasi Firebase App Check dengan launch intent sebelum setContent & ViewModel
        configureAppCheck(this, intent)

        // Wajib: Fullscreen Edge-to-Edge agar warna top bar menyatu mulus dengan status bar
        enableEdgeToEdge()

        setContent {
            KayuKaranganyarTheme {
                val navController = rememberNavController()
                val mainVm: MainAppViewModel = viewModel()
                val session by mainVm.sessionState.collectAsStateWithLifecycle()
                val config by mainVm.configState.collectAsStateWithLifecycle()
                val connectionState by mainVm.connectionState.collectAsStateWithLifecycle()
                val loginState by mainVm.loginState.collectAsStateWithLifecycle()
                val changePasswordState by mainVm.changePasswordState.collectAsStateWithLifecycle()
                val timberProofState by mainVm.timberProofState.collectAsStateWithLifecycle()
                val connectionTestState by mainVm.connectionTestState.collectAsStateWithLifecycle()
                val showProofDialog by mainVm.showProofDialog.collectAsStateWithLifecycle()
                val statusBanner by mainVm.statusBanner.collectAsStateWithLifecycle()
                val periods by mainVm.periodsState.collectAsStateWithLifecycle()
                val selectedPeriod by mainVm.selectedPeriod.collectAsStateWithLifecycle()
                val selectedTimberKayuType by mainVm.selectedTimberKayuType.collectAsStateWithLifecycle()
                val notasWithLogs by mainVm.notasWithLogsState.collectAsStateWithLifecycle()
                val isRefreshing by mainVm.isRefreshingList.collectAsStateWithLifecycle()

                val snackbarHostState = remember { SnackbarHostState() }
                val lifecycleOwner = LocalLifecycleOwner.current

                // Jaminan perpanjangan masa akses otomatis sebelum 8 jam setiap kali aplikasi kembali aktif
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            mainVm.ensureConnectionReadyOnResume()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(statusBanner) {
                    val msg = statusBanner
                    if (!msg.isNullOrBlank()) {
                        snackbarHostState.showSnackbar(msg)
                        mainVm.clearBanner()
                    }
                }

                val navigateHome: () -> Unit = {
                    navController.popBackStack(AppRoutes.ROUTE_DASHBOARD, inclusive = false)
                }

                val handleLogout: () -> Unit = {
                    mainVm.logout()
                    navController.popBackStack(AppRoutes.ROUTE_DASHBOARD, inclusive = false)
                }

                Scaffold(
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier
                                .navigationBarsPadding()
                                .imePadding()
                        )
                    },
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier.fillMaxSize()
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = AppRoutes.ROUTE_DASHBOARD
                        ) {
                            composable(AppRoutes.ROUTE_DASHBOARD) {
                                DashboardScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    changePasswordState = changePasswordState,
                                    timberProofState = timberProofState,
                                    showProofDialog = showProofDialog,
                                    onOpenLogin = {
                                        mainVm.resetLoginState()
                                        navController.navigate(AppRoutes.ROUTE_LOGIN)
                                    },
                                    onLogout = handleLogout,
                                    onRefreshConnection = mainVm::refreshConnectionProbe,
                                    onRunProofCheck = { mainVm.runTimberProofCheck(openDialog = true) },
                                    onDismissProofDialog = mainVm::dismissProofDialog,
                                    onChangePassword = mainVm::changePassword,
                                    onResetChangePassword = mainVm::resetChangePasswordState,
                                    onOpenPenerimaan = { jenis, title ->
                                        navController.navigate(AppRoutes.penerimaanRoute(jenis, title))
                                    },
                                    onOpenTeli = { kayu ->
                                        navController.navigate(AppRoutes.teliFormRoute(0L, kayu))
                                    },
                                    onOpenPapanList = {
                                        navController.navigate(AppRoutes.ROUTE_PAPAN_LIST)
                                    },
                                    onOpenOvenList = {
                                        navController.navigate(AppRoutes.ROUTE_OVEN_LIST)
                                    },
                                    onOpenGalaranList = {
                                        navController.navigate(AppRoutes.ROUTE_GALARAN_LIST)
                                    },
                                    onOpenRebusan = {
                                        navController.navigate(AppRoutes.ROUTE_REBUSAN)
                                    },
                                    onOpenPenjualan = { jenis, title ->
                                        navController.navigate(AppRoutes.penjualanRoute(jenis, title))
                                    },
                                    onOpenSettings = {
                                        navController.navigate(AppRoutes.ROUTE_SETTINGS)
                                    },
                                    onOpenAiChat = {
                                        navController.navigate(AppRoutes.ROUTE_AI_CHAT)
                                    },
                                    onOpenAiImageStudio = {
                                        navController.navigate(AppRoutes.ROUTE_AI_IMAGE)
                                    },
                                    config = config,
                                    connectionTestState = connectionTestState,
                                    onTestServerConnection = mainVm::testServerConnection,
                                    onDiscoverLocalServer = mainVm::discoverLocalServer,
                                    onConnectServer = mainVm::connectServer,
                                    onResetConnectionTest = mainVm::resetConnectionTestState
                                )
                            }

                            composable(AppRoutes.ROUTE_LOGIN) {
                                LoginScreen(
                                    loginState = loginState,
                                    connectionState = connectionState,
                                    onSubmitLogin = mainVm::login,
                                    onCancel = { navController.popBackStack() },
                                    onLoginSuccess = {
                                        navController.popBackStack(AppRoutes.ROUTE_DASHBOARD, inclusive = false)
                                    },
                                    onRefreshConnection = mainVm::refreshConnectionProbe
                                )
                            }

                            composable(AppRoutes.ROUTE_SETTINGS) {
                                SettingsScreen(
                                    session = session,
                                    config = config,
                                    connectionState = connectionState,
                                    onLoadFromServer = mainVm::loadSettings,
                                    onSave = mainVm::saveSettings,
                                    onRefreshConnection = mainVm::refreshConnectionProbe,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }

                            composable(
                                route = AppRoutes.ROUTE_PENERIMAAN,
                                arguments = listOf(
                                    navArgument("jenis") { type = NavType.StringType },
                                    navArgument("title") { type = NavType.StringType }
                                )
                            ) { backStack ->
                                val jenis = backStack.arguments?.getString("jenis") ?: PENERIMAAN_JENIS_KAYU_LOG
                                val encTitle = backStack.arguments?.getString("title") ?: "Daftar Kayu Log"
                                val title = runCatching { Uri.decode(encTitle) }.getOrDefault(encTitle)
                                val isKayuLog = jenis.equals(PENERIMAAN_JENIS_KAYU_LOG, ignoreCase = true)

                                if (isKayuLog) {
                                    LaunchedEffect(jenis) {
                                        mainVm.refreshTimberList()
                                    }

                                    PenerimaanListScreen(
                                        jenisPenerimaan = jenis,
                                        moduleTitle = title,
                                        session = session,
                                        connectionState = connectionState,
                                        periods = periods,
                                        selectedPeriod = selectedPeriod,
                                        selectedKayuType = selectedTimberKayuType,
                                        notasWithLogs = notasWithLogs,
                                        isRefreshing = isRefreshing,
                                        onSelectKayuType = mainVm::selectTimberKayuType,
                                        onSelectPeriod = mainVm::selectPeriod,
                                        onRefresh = mainVm::refreshTimberList,
                                        onSyncAllReady = mainVm::syncAllReadyNotas,
                                        onAddPenerimaan = {
                                            navController.navigate(
                                                AppRoutes.teliFormRoute(0L, selectedTimberKayuType.key)
                                            )
                                        },
                                        onOpenNota = { localId ->
                                            navController.navigate(
                                                AppRoutes.teliFormRoute(localId, selectedTimberKayuType.key)
                                            )
                                        },
                                        companyAddress = config.alamatPerusahaan,
                                        onDeleteNota = mainVm::deleteLocalNota,
                                        onDeleteKayuMasuk = mainVm::deletePenerimaanKayu,
                                        onHomeClick = navigateHome,
                                        onLogoutClick = handleLogout
                                    )
                                } else {
                                    val penerimaanItems by mainVm.penerimaanListState.collectAsStateWithLifecycle()
                                    val isRefreshingPenerimaan by mainVm.isRefreshingPenerimaan.collectAsStateWithLifecycle()
                                    val suppliers by mainVm.suppliersState.collectAsStateWithLifecycle()
                                    val mdfTebalOptions by mainVm.mdfTebalState.collectAsStateWithLifecycle()
                                    val nextMdfSequence by mainVm.nextMdfSequence.collectAsStateWithLifecycle()

                                    LaunchedEffect(jenis) {
                                        mainVm.openPenerimaanModule(jenis)
                                    }

                                    PenerimaanListScreen(
                                        jenisPenerimaan = jenis,
                                        moduleTitle = title,
                                        session = session,
                                        connectionState = connectionState,
                                        periods = periods,
                                        selectedPeriod = selectedPeriod,
                                        items = penerimaanItems,
                                        suppliers = suppliers,
                                        mdfTebalOptions = mdfTebalOptions,
                                        nextMdfSequence = nextMdfSequence,
                                        companyAddress = config.alamatPerusahaan,
                                        isRefreshing = isRefreshingPenerimaan,
                                        onSelectPeriod = { period -> mainVm.selectPeriodForPenerimaan(period, jenis) },
                                        onRefresh = { mainVm.refreshPenerimaan(jenis) },
                                        onRefreshMdfSupport = mainVm::refreshMdfSupportData,
                                        onSyncAllReady = { mainVm.syncAllReadyPenerimaan(jenis) },
                                        onSaveItem = { master, details -> mainVm.savePenerimaan(master, details) },
                                        onLockItem = { master, details -> mainVm.lockPenerimaanOnline(master, details) },
                                        onDeleteItem = mainVm::deletePenerimaan,
                                        onHomeClick = navigateHome,
                                        onLogoutClick = handleLogout
                                    )
                                }
                            }

                            composable(AppRoutes.ROUTE_PAPAN_LIST) {
                                val selectedPapanType by mainVm.selectedPapanType.collectAsStateWithLifecycle()
                                val papanWithItems by mainVm.papanWithItemsState.collectAsStateWithLifecycle()
                                val isRefreshingPapan by mainVm.isRefreshingPapan.collectAsStateWithLifecycle()

                                LaunchedEffect(Unit) {
                                    mainVm.openPapanModule()
                                }

                                PapanListScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    selectedPapanType = selectedPapanType,
                                    periods = periods,
                                    selectedPeriod = selectedPeriod,
                                    paletsWithItems = papanWithItems,
                                    companyAddress = config.alamatPerusahaan,
                                    isRefreshing = isRefreshingPapan,
                                    onSelectPapanType = mainVm::selectPapanType,
                                    onSelectPeriod = mainVm::selectPeriodForPapan,
                                    onRefresh = mainVm::refreshPapanList,
                                    onSyncAllReady = mainVm::syncAllReadyPapan,
                                    onAddPalet = {
                                        navController.navigate(
                                            AppRoutes.inputPapanRoute(0L, InputPapanMode.PAPAN_BASAH)
                                        )
                                    },
                                    onOpenPaletForm = { localId ->
                                        navController.navigate(
                                            AppRoutes.inputPapanRoute(localId, InputPapanMode.PAPAN_BASAH)
                                        )
                                    },
                                    onSavePalet = mainVm::savePapanPalet,
                                    onDeletePalet = mainVm::deletePapanPalet,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }

                            composable(AppRoutes.ROUTE_OVEN_LIST) {
                                val ovenItems by mainVm.ovenWithDetailsState.collectAsStateWithLifecycle()
                                val isRefreshingOven by mainVm.isRefreshingOven.collectAsStateWithLifecycle()

                                LaunchedEffect(Unit) {
                                    mainVm.openOvenModule()
                                }

                                OvenListScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    periods = periods,
                                    selectedPeriod = selectedPeriod,
                                    ovenItems = ovenItems,
                                    isRefreshing = isRefreshingOven,
                                    onSelectPeriod = mainVm::selectPeriodForOven,
                                    onRefresh = mainVm::refreshOvenList,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }

                            composable(AppRoutes.ROUTE_GALARAN_LIST) {
                                val galaranWithItems by mainVm.galaranWithItemsState.collectAsStateWithLifecycle()
                                val isRefreshingGalaran by mainVm.isRefreshingGalaran.collectAsStateWithLifecycle()

                                LaunchedEffect(Unit) {
                                    mainVm.openGalaranModule()
                                }

                                GalaranListScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    periods = periods,
                                    selectedPeriod = selectedPeriod,
                                    paletsWithItems = galaranWithItems,
                                    companyAddress = config.alamatPerusahaan,
                                    isRefreshing = isRefreshingGalaran,
                                    onSelectPeriod = mainVm::selectPeriodForGalaran,
                                    onRefresh = mainVm::refreshGalaranList,
                                    onSyncAllReady = mainVm::syncAllReadyGalaran,
                                    onAddPalet = {
                                        navController.navigate(
                                            AppRoutes.inputPapanRoute(0L, InputPapanMode.GALARAN)
                                        )
                                    },
                                    onOpenPaletForm = { localId ->
                                        navController.navigate(
                                            AppRoutes.inputPapanRoute(localId, InputPapanMode.GALARAN)
                                        )
                                    },
                                    onDeletePalet = mainVm::deleteGalaranPalet,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }

                            composable(AppRoutes.ROUTE_REBUSAN) {
                                RebusanScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    initialPeriod = selectedPeriod,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }

                            composable(
                                route = AppRoutes.ROUTE_INPUT_PAPAN,
                                arguments = listOf(
                                    navArgument("paletId") { type = NavType.LongType },
                                    navArgument("mode") { type = NavType.StringType }
                                )
                            ) { backStack ->
                                val paletId = backStack.arguments?.getLong("paletId") ?: 0L
                                val mode = InputPapanMode.fromKey(backStack.arguments?.getString("mode"))
                                InputPapanScreen(
                                    paletLocalId = paletId,
                                    mode = mode,
                                    session = session,
                                    config = config,
                                    connectionState = connectionState,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout,
                                    onBackToList = { navController.popBackStack() }
                                )
                            }

                            composable(
                                route = AppRoutes.ROUTE_TELI_FORM,
                                arguments = listOf(
                                    navArgument("notaId") { type = NavType.LongType },
                                    navArgument("kayu") { type = NavType.StringType }
                                )
                            ) { backStack ->
                                val notaId = backStack.arguments?.getLong("notaId") ?: 0L
                                val kayu = backStack.arguments?.getString("kayu") ?: "Bayur"
                                TeliFormScreen(
                                    notaLocalId = notaId,
                                    initialKayu = kayu,
                                    session = session,
                                    config = config,
                                    connectionState = connectionState,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout,
                                    onBackToList = { navController.popBackStack() }
                                )
                            }

                            composable(
                                route = AppRoutes.ROUTE_PENJUALAN,
                                arguments = listOf(
                                    navArgument("jenis") { type = NavType.StringType },
                                    navArgument("title") { type = NavType.StringType }
                                )
                            ) { backStack ->
                                val jenis = backStack.arguments?.getString("jenis") ?: "PENJUALAN_KAYU"
                                val encTitle = backStack.arguments?.getString("title") ?: "Penjualan"
                                val title = runCatching { Uri.decode(encTitle) }.getOrDefault(encTitle)
                                val penjualanItems by mainVm.penjualanListState.collectAsStateWithLifecycle()
                                val penjualanKayuBundles by mainVm.penjualanWithKayuLogsState.collectAsStateWithLifecycle()
                                val isRefreshingPenjualan by mainVm.isRefreshingPenjualan.collectAsStateWithLifecycle()

                                LaunchedEffect(jenis) {
                                    mainVm.openPenjualanModule(jenis)
                                }

                                PenjualanListScreen(
                                    jenisPenjualan = jenis,
                                    moduleTitle = title,
                                    session = session,
                                    connectionState = connectionState,
                                    periods = periods,
                                    selectedPeriod = selectedPeriod,
                                    items = penjualanItems,
                                    isRefreshing = isRefreshingPenjualan,
                                    onSelectPeriod = { period -> mainVm.selectPeriodForPenjualan(period, jenis) },
                                    onRefresh = { mainVm.refreshPenjualan(jenis) },
                                    onSyncAllReady = { mainVm.syncAllReadyPenjualan(jenis) },
                                    onSaveItem = mainVm::savePenjualan,
                                    onLockItem = mainVm::lockPenjualanOnline,
                                    onDeleteItem = mainVm::deletePenjualan,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout,
                                    kayuDetailBundles = penjualanKayuBundles,
                                    onLoadKayuDetails = mainVm::loadPenjualanKayuDetails,
                                    onDeleteKayuJual = mainVm::deletePenjualanKayu,
                                    onAddKayuJual = {
                                        navController.navigate(AppRoutes.jualFormRoute(0L))
                                    },
                                    onOpenKayuJualForm = { localId ->
                                        navController.navigate(AppRoutes.jualFormRoute(localId))
                                    },
                                    companyAddress = config.alamatPerusahaan
                                )
                            }

                            composable(
                                route = AppRoutes.ROUTE_JUAL_FORM,
                                arguments = listOf(
                                    navArgument("penjualanId") { type = NavType.LongType }
                                )
                            ) { backStack ->
                                val penjualanId = backStack.arguments?.getLong("penjualanId") ?: 0L
                                JualFormScreen(
                                    penjualanLocalId = penjualanId,
                                    session = session,
                                    config = config,
                                    connectionState = connectionState,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout,
                                    onBackToList = { navController.popBackStack() }
                                )
                            }

                            composable(AppRoutes.ROUTE_AI_CHAT) {
                                AiChatScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }

                            composable(AppRoutes.ROUTE_AI_IMAGE) {
                                AiImageStudioScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
