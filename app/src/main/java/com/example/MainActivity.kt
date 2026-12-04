package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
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
import com.example.ui.screens.LoginScreen
import com.example.ui.screens.OperationalModuleScreen
import com.example.ui.screens.PapanListScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TeliFormScreen
import com.example.ui.screens.TimberListScreen
import com.example.ui.theme.KayuKaranganyarTheme
import com.example.ui.viewmodel.MainAppViewModel
import android.net.Uri

/**
 * Rute unik untuk Navigation Compose pada seluruh layar Kayu Karanganyar.
 */
object AppRoutes {
    const val ROUTE_DASHBOARD = "dashboard"
    const val ROUTE_LOGIN = "login"
    const val ROUTE_SETTINGS = "settings"
    const val ROUTE_TIMBER_LIST = "timber_list"
    const val ROUTE_PAPAN_LIST = "papan_list"
    const val ROUTE_GALARAN_LIST = "galaran_list"
    const val ROUTE_TELI_FORM = "teli_form/{notaId}/{kayu}"
    const val ROUTE_MODULE = "module/{moduleType}/{moduleTitle}"
    const val ROUTE_AI_CHAT = "ai_chat"
    const val ROUTE_AI_IMAGE = "ai_image"

    fun teliFormRoute(notaId: Long, kayu: String): String = "teli_form/$notaId/${Uri.encode(kayu)}"
    fun moduleRoute(type: String, title: String): String {
        return "module/${Uri.encode(type)}/${Uri.encode(title)}"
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
                val showProofDialog by mainVm.showProofDialog.collectAsStateWithLifecycle()
                val statusBanner by mainVm.statusBanner.collectAsStateWithLifecycle()
                val periods by mainVm.periodsState.collectAsStateWithLifecycle()
                val selectedPeriod by mainVm.selectedPeriod.collectAsStateWithLifecycle()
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
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    modifier = Modifier.fillMaxSize()
                ) { _ ->
                    Box(modifier = Modifier.fillMaxSize()) {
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
                                    onOpenTimberList = {
                                        navController.navigate(AppRoutes.ROUTE_TIMBER_LIST)
                                    },
                                    onOpenTeli = { kayu ->
                                        navController.navigate(AppRoutes.teliFormRoute(0L, kayu))
                                    },
                                    onOpenPapanList = {
                                        navController.navigate(AppRoutes.ROUTE_PAPAN_LIST)
                                    },
                                    onOpenGalaranList = {
                                        navController.navigate(AppRoutes.ROUTE_GALARAN_LIST)
                                    },
                                    onOpenModule = { type, title ->
                                        navController.navigate(AppRoutes.moduleRoute(type, title))
                                    },
                                    onOpenSettings = {
                                        navController.navigate(AppRoutes.ROUTE_SETTINGS)
                                    },
                                    onOpenAiChat = {
                                        navController.navigate(AppRoutes.ROUTE_AI_CHAT)
                                    },
                                    onOpenAiImageStudio = {
                                        navController.navigate(AppRoutes.ROUTE_AI_IMAGE)
                                    }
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

                            composable(AppRoutes.ROUTE_TIMBER_LIST) {
                                LaunchedEffect(Unit) {
                                    mainVm.refreshTimberList()
                                }

                                TimberListScreen(
                                    session = session,
                                    connectionState = connectionState,
                                    periods = periods,
                                    selectedPeriod = selectedPeriod,
                                    notasWithLogs = notasWithLogs,
                                    isRefreshing = isRefreshing,
                                    onSelectPeriod = mainVm::selectPeriod,
                                    onRefresh = mainVm::refreshTimberList,
                                    onSyncAllReady = mainVm::syncAllReadyNotas,
                                    onAddPenerimaan = {
                                        navController.navigate(AppRoutes.teliFormRoute(0L, "Bayur"))
                                    },
                                    onOpenNota = { localId ->
                                        navController.navigate(AppRoutes.teliFormRoute(localId, "Bayur"))
                                    },
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
                                )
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
                                    isRefreshing = isRefreshingPapan,
                                    onSelectPapanType = mainVm::selectPapanType,
                                    onSelectPeriod = mainVm::selectPeriodForPapan,
                                    onRefresh = mainVm::refreshPapanList,
                                    onSyncAllReady = mainVm::syncAllReadyPapan,
                                    onSavePalet = mainVm::savePapanPalet,
                                    onDeletePalet = mainVm::deletePapanPalet,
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
                                    isRefreshing = isRefreshingGalaran,
                                    onSelectPeriod = mainVm::selectPeriodForGalaran,
                                    onRefresh = mainVm::refreshGalaranList,
                                    onSyncAllReady = mainVm::syncAllReadyGalaran,
                                    onSavePalet = mainVm::saveGalaranPalet,
                                    onDeletePalet = mainVm::deleteGalaranPalet,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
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
                                route = AppRoutes.ROUTE_MODULE,
                                arguments = listOf(
                                    navArgument("moduleType") { type = NavType.StringType },
                                    navArgument("moduleTitle") { type = NavType.StringType }
                                )
                            ) { backStack ->
                                val type = backStack.arguments?.getString("moduleType") ?: "REBUSAN"
                                val encTitle = backStack.arguments?.getString("moduleTitle") ?: "Modul"
                                val title = runCatching { Uri.decode(encTitle) }.getOrDefault(encTitle)
                                val moduleNotes by mainVm.moduleNotesState.collectAsStateWithLifecycle()
                                val isRefreshingModule by mainVm.isRefreshingModule.collectAsStateWithLifecycle()

                                LaunchedEffect(type) {
                                    mainVm.openOperationalModule(type)
                                }

                                OperationalModuleScreen(
                                    moduleType = type,
                                    moduleTitle = title,
                                    session = session,
                                    connectionState = connectionState,
                                    periods = periods,
                                    selectedPeriod = selectedPeriod,
                                    notes = moduleNotes,
                                    isRefreshing = isRefreshingModule,
                                    onSelectPeriod = { period -> mainVm.selectPeriodForModule(period, type) },
                                    onRefresh = { mainVm.refreshModuleNotes(type) },
                                    onSyncAllReady = { mainVm.syncAllReadyModuleNotes(type) },
                                    onSaveNote = mainVm::saveModuleNote,
                                    onLockNote = mainVm::lockModuleNoteOnline,
                                    onDeleteNote = mainVm::deleteModuleNote,
                                    onHomeClick = navigateHome,
                                    onLogoutClick = handleLogout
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
