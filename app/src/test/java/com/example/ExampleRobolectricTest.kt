package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.ModuleNoteEntity
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SyncStatus
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.GalaranPaletWithItems
import com.example.data.repository.PapanPaletWithItems
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GalaranListScreen
import com.example.ui.screens.OperationalModuleScreen
import com.example.ui.screens.PapanListScreen
import com.example.ui.theme.KayuKaranganyarTheme
import com.example.ui.viewmodel.ChangePasswordUiState
import com.example.ui.viewmodel.TimberProofUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun readStringFromContext_returnsAppName() {
        val appName = context.getString(R.string.app_name)
        assertEquals("Kayu Karanganyar", appName)
    }

    @Test
    fun appRoutes_moduleRoute_encodesAndDecodesTitlesSafely() {
        val routeMdf = AppRoutes.moduleRoute("MDF_MASUK", "Penerimaan MDF")
        assertEquals("module/MDF_MASUK/Penerimaan%20MDF", routeMdf)
        val encodedPart = routeMdf.substringAfterLast("/")
        assertEquals("Penerimaan MDF", Uri.decode(encodedPart))

        val routePenjualan = AppRoutes.moduleRoute("PENJUALAN_PAPAN", "Penjualan / Pemakaian Papan")
        val encodedPenjualan = routePenjualan.substringAfterLast("/")
        assertEquals("Penjualan / Pemakaian Papan", Uri.decode(encodedPenjualan))
    }

    @Test
    fun moduleNoteDao_batchUpsertMonthlyFilterAndAuditLock_workCorrectly() = runBlocking {
        val dao = db.moduleNoteDao()

        val batchNotes = (1..300).map { i ->
            val date = if (i <= 200) {
                "2026-12-${((i % 28) + 1).toString().padStart(2, '0')}"
            } else {
                "2026-11-${((i % 28) + 1).toString().padStart(2, '0')}"
            }
            ModuleNoteEntity(
                serverId = 1000L + i,
                moduleType = "PENJUALAN_PAPAN",
                kodeDokumen = "JLP-${1000 + i}",
                tanggal = date,
                pihakTerkait = "Pembeli Papan $i",
                spesifikasi = "Bayur 2x20x200",
                jumlah = 5.0,
                satuan = "m³",
                nilaiRp = 1_500_000.0,
                catatan = "Batch sync #$i",
                operatorNama = "Admin Penjualan",
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        dao.upsertAll(batchNotes)

        val draftNote = ModuleNoteEntity(
            moduleType = "PENJUALAN_PAPAN",
            kodeDokumen = "JLP-DRAFT-1",
            tanggal = "2026-12-02",
            pihakTerkait = "CV Sengon Jaya",
            spesifikasi = "Sengon 3cm",
            jumlah = 3.0,
            satuan = "m³",
            nilaiRp = 900_000.0,
            catatan = "Draf lokal",
            operatorNama = "Admin Penjualan",
            syncStatus = SyncStatus.LOCAL_DRAFT
        )
        val draftLocalId = dao.upsert(draftNote)

        val withServerId = dao.getAllWithServerId("PENJUALAN_PAPAN")
        assertEquals(300, withServerId.size)

        val decemberNotes = dao.observeByModuleInRange("PENJUALAN_PAPAN", "2026-12-01", "2026-12-31").first()
        assertEquals(201, decemberNotes.size)
        assertTrue(decemberNotes.all { it.tanggal in "2026-12-01".."2026-12-31" })

        val lockedLocalId = withServerId.first().localId
        assertEquals(0, dao.deleteUnlocked(lockedLocalId))
        assertEquals(1, dao.deleteUnlocked(draftLocalId))
    }

    @Test
    fun dashboardScreen_clickPenerimaanPapan_navigatesToPapanList() {
        var openedPapan = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                DashboardScreen(
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true,
                        permPenjualan = true,
                        permAdmin = true
                    ),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.WAN_KNOCKED,
                        detailMessage = "Terhubung Online"
                    ),
                    changePasswordState = ChangePasswordUiState.Idle,
                    timberProofState = TimberProofUiState.Idle,
                    showProofDialog = false,
                    onOpenLogin = {},
                    onLogout = {},
                    onRefreshConnection = {},
                    onRunProofCheck = {},
                    onDismissProofDialog = {},
                    onChangePassword = { _, _, _ -> },
                    onResetChangePassword = {},
                    onOpenTimberList = {},
                    onOpenTeli = {},
                    onOpenPapanList = { openedPapan = true },
                    onOpenModule = { _, _ -> },
                    onOpenSettings = {},
                    onOpenAiChat = {},
                    onOpenAiImageStudio = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("btn_penerimaan_papan"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_penerimaan_papan")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(openedPapan)
    }

    @Test
    fun operationalModuleScreen_penjualanPapan_rendersNotesPeriodFilterAndDialogsWithoutCrash() {
        val periods = listOf(
            SepekanPeriodEntity(
                wulan = "Desember 2026",
                tglAwal = "2026-12-01",
                tglAkhir = "2026-12-31",
                sortOrder = 0
            ),
            SepekanPeriodEntity(
                wulan = "November 2026",
                tglAwal = "2026-11-01",
                tglAkhir = "2026-11-30",
                sortOrder = 1
            )
        )
        val notes = listOf(
            ModuleNoteEntity(
                localId = 1L,
                serverId = 401L,
                moduleType = "PENJUALAN_PAPAN",
                kodeDokumen = "JLP-0401",
                tanggal = "2026-12-02",
                pihakTerkait = "UD Papan Makmur",
                spesifikasi = "Bayur 2x20x200",
                jumlah = 8.0,
                satuan = "m³",
                nilaiRp = 12_000_000.0,
                catatan = "Kirim gudang A",
                operatorNama = "Afid",
                syncStatus = SyncStatus.SYNCED_LOCKED
            ),
            ModuleNoteEntity(
                localId = 0L,
                moduleType = "PENJUALAN_PAPAN",
                kodeDokumen = "JLP-NEW",
                tanggal = "2026-12-02",
                pihakTerkait = "CV Kayu Sejahtera",
                spesifikasi = "Mahoni 3x15x200",
                jumlah = 4.0,
                satuan = "m³",
                nilaiRp = 6_000_000.0,
                catatan = "",
                operatorNama = "Afid",
                syncStatus = SyncStatus.READY_TO_SYNC
            ),
            ModuleNoteEntity(
                localId = 0L,
                moduleType = "PENJUALAN_PAPAN",
                kodeDokumen = "JLP-NEW",
                tanggal = "2026-12-02",
                pihakTerkait = "CV Kayu Sejahtera 2",
                spesifikasi = "Mahoni 3x15x200",
                jumlah = 2.0,
                satuan = "m³",
                nilaiRp = 3_000_000.0,
                catatan = "",
                operatorNama = "Afid",
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        var selectedPeriodState = periods.first()

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                OperationalModuleScreen(
                    moduleType = "PENJUALAN_PAPAN",
                    moduleTitle = "Penjualan / Pemakaian Papan",
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true,
                        permPenjualan = true
                    ),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.WAN_KNOCKED,
                        detailMessage = "Terhubung Online"
                    ),
                    periods = periods,
                    selectedPeriod = selectedPeriodState,
                    notes = notes,
                    isRefreshing = false,
                    onSelectPeriod = { selectedPeriodState = it },
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSaveNote = {},
                    onLockNote = {},
                    onDeleteNote = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("PENJUALAN / PEMAKAIAN PAPAN BULAN DESEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("module_notes_list").assertIsDisplayed()

        // Tap periode ComboBox dan pilih November 2026
        composeTestRule.onNodeWithTag("period_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("November 2026 (2026-11-01 .. 2026-11-30)").performClick()
        composeTestRule.waitForIdle()
        assertEquals("November 2026", selectedPeriodState.wulan)

        // Tap kartu terkunci (localId = 1L) -> pastikan dialog detail terkunci terbuka
        composeTestRule.onNodeWithTag("module_note_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("module_form_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Tap tombol + Tambah -> pastikan dialog tambah catatan terbuka tanpa crash
        composeTestRule.onNodeWithTag("module_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("module_form_pihak_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("module_form_cancel_button").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun galaranDao_batchSyncMonthlyFilterAndAuditLock_workCorrectly() = runBlocking {
        val dao = db.galaranDao()

        val novPalet = GalaranPaletEntity(
            serverId = 501L,
            kodePalet = "GL2611-01",
            tglPalet = "2026-11-20",
            namaDisplay = "GL2611-01",
            bulan = "NOVEMBER",
            wk = 47,
            wik = "47",
            wln = "11",
            hariLabel = "20/11 Jumat",
            admin = "Teli Galaran",
            jmlPcs = 2,
            totalCbm = 0.084,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val novItems = listOf(
            GalaranItemEntity(
                serverId = 7001L,
                paletLocalId = 0L,
                idPaletServer = 501L,
                kodePapan = "GL2611-012",
                ukuran = "120×12×2",
                cbm = 0.042,
                hargaRibuan = 2500.0,
                kayu = "galaran",
                urutU1 = 2,
                syncStatus = SyncStatus.SYNCED_LOCKED
            ),
            GalaranItemEntity(
                serverId = 7002L,
                paletLocalId = 0L,
                idPaletServer = 501L,
                kodePapan = "GL2611-011",
                ukuran = "120×12×2",
                cbm = 0.042,
                hargaRibuan = 2500.0,
                kayu = "galaran",
                urutU1 = 1,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        val decPalet = novPalet.copy(
            serverId = 502L,
            kodePalet = "GL2612-01",
            tglPalet = "2026-12-02",
            bulan = "DESEMBER",
            wk = 49,
            wln = "12"
        )

        dao.replaceSyncedPaletsBatch(listOf(novPalet to novItems, decPalet to emptyList()))

        val novResults = dao.observePaletsInRange("2026-11-01", "2026-11-30").first()
        assertEquals(1, novResults.size)
        assertEquals("GL2611-01", novResults.first().kodePalet)

        val sortedItems = dao.getItemsForPalet(novResults.first().localId)
        assertEquals(2, sortedItems.size)
        assertEquals(1, sortedItems.first().urutU1)

        // Audit lock refuses deleting synced palet, but allows deleting local draft
        assertEquals(0, dao.deleteUnlockedPalet(novResults.first().localId))
        val draftId = dao.insertPalet(
            GalaranPaletEntity(
                kodePalet = "GL-DRAFT",
                tglPalet = "2026-11-28",
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        assertEquals(1, dao.deleteUnlockedPalet(draftId))
    }

    @Test
    fun dashboardScreen_clickPenerimaanGalaran_navigatesToGalaranList() {
        var openedGalaran = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                DashboardScreen(
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true,
                        permPenjualan = true,
                        permAdmin = true
                    ),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.WAN_KNOCKED,
                        detailMessage = "Terhubung Online"
                    ),
                    changePasswordState = ChangePasswordUiState.Idle,
                    timberProofState = TimberProofUiState.Idle,
                    showProofDialog = false,
                    onOpenLogin = {},
                    onLogout = {},
                    onRefreshConnection = {},
                    onRunProofCheck = {},
                    onDismissProofDialog = {},
                    onChangePassword = { _, _, _ -> },
                    onResetChangePassword = {},
                    onOpenTimberList = {},
                    onOpenTeli = {},
                    onOpenGalaranList = { openedGalaran = true },
                    onOpenModule = { _, _ -> },
                    onOpenSettings = {},
                    onOpenAiChat = {},
                    onOpenAiImageStudio = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("btn_penerimaan_galaran"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_penerimaan_galaran")
            .assertIsDisplayed()
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue(openedGalaran)
    }

    @Test
    fun galaranListScreen_rendersHasGridAndDialogsWithoutCrash() {
        val period = SepekanPeriodEntity(
            wulan = "November 2026",
            tglAwal = "2026-11-01",
            tglAkhir = "2026-11-30",
            sortOrder = 0
        )
        val palet = GalaranPaletEntity(
            localId = 1L,
            serverId = 901L,
            kodePalet = "GL2611-01",
            tglPalet = "2026-11-26",
            bulan = "NOVEMBER",
            wk = 48,
            wik = "48",
            wln = "11",
            hariLabel = "26/11 Kamis",
            admin = "Afid",
            jmlPcs = 1,
            totalCbm = 0.042,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val items = listOf(
            GalaranItemEntity(
                localId = 1L,
                paletLocalId = 1L,
                kodePapan = "GL2611-011",
                ukuran = "120×12×2",
                cbm = 0.042,
                hargaRibuan = 2500.0,
                kayu = "galaran",
                urutU1 = 1,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        var savedCalled = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                GalaranListScreen(
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true
                    ),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    paletsWithItems = listOf(GalaranPaletWithItems(palet, items)),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSavePalet = { _, _, _ -> savedCalled = true },
                    onDeletePalet = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("DAFTAR GALARAN BULAN NOVEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_galaran_grid").assertIsDisplayed()

        // Tap palet terkunci -> buka dialog detail lalu tutup
        composeTestRule.onNodeWithTag("galaran_palet_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_form_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Tap +Penerimaan -> tambah item galaran dan simpan draf lokal
        composeTestRule.onNodeWithTag("galaran_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_form_add_item_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_form_save_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(savedCalled)
    }

    @Test
    fun papanDao_subTypeFilterRangeAndAuditLock_worksCorrectly() = runBlocking {
        val dao = db.papanDao()

        val basahPalet = PapanPaletEntity(
            serverId = 601L,
            papanType = PapanSubType.BASAH.key,
            kode = "PP2611-01",
            tglFilter = "2026-11-20",
            tglDisplay = "2026-11-20",
            bulan = "NOVEMBER",
            wk = 47,
            wik = "47",
            wln = "11",
            hariLabel = "20/11 Jumat",
            admin = "Teli Papan",
            jmlPcs = 2,
            totalCbm = 0.096,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val basahItems = listOf(
            PapanItemEntity(
                serverId = 8001L,
                paletLocalId = 0L,
                idDetailServer = 601L,
                kodePapan = "PP2611-011",
                ukuran = "200×20×2.5",
                cbm = 0.048,
                hargaRibuan = 3200.0,
                kayu = "Bayur",
                urutU1 = 1,
                syncStatus = SyncStatus.SYNCED_LOCKED
            ),
            PapanItemEntity(
                serverId = 8002L,
                paletLocalId = 0L,
                idDetailServer = 601L,
                kodePapan = "PP2611-012",
                ukuran = "200×20×2.5",
                cbm = 0.048,
                hargaRibuan = 3400.0,
                kayu = "Mahoni",
                urutU1 = 2,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        val keringOven = basahPalet.copy(
            serverId = 701L,
            papanType = PapanSubType.KERING.key,
            kode = "OVN-01",
            tglFilter = "2026-11-22",
            tglDisplay = "2026-12-05"
        )
        val siapPakaiPalet = basahPalet.copy(
            serverId = 801L,
            papanType = PapanSubType.SIAP_PAKAI.key,
            kode = "PP2611-09",
            tglFilter = "2026-11-25",
            tglDisplay = "2026-11-25"
        )

        dao.replaceSyncedPaletsInRange(PapanSubType.BASAH.key, "2026-11-01", "2026-11-30", listOf(basahPalet to basahItems))
        dao.replaceSyncedPaletsInRange(PapanSubType.KERING.key, "2026-11-01", "2026-11-30", listOf(keringOven to emptyList()))
        dao.replaceSyncedPaletsInRange(PapanSubType.SIAP_PAKAI.key, "2026-11-01", "2026-11-30", listOf(siapPakaiPalet to emptyList()))

        val basahRes = dao.observePaletsInRange(PapanSubType.BASAH.key, "2026-11-01", "2026-11-30").first()
        assertEquals(1, basahRes.size)
        assertEquals("PP2611-01", basahRes.first().kode)

        val keringRes = dao.observePaletsInRange(PapanSubType.KERING.key, "2026-11-01", "2026-11-30").first()
        assertEquals(1, keringRes.size)
        assertEquals("OVN-01", keringRes.first().kode)

        val siapRes = dao.observePaletsInRange(PapanSubType.SIAP_PAKAI.key, "2026-11-01", "2026-11-30").first()
        assertEquals(1, siapRes.size)
        assertEquals("PP2611-09", siapRes.first().kode)

        val items = dao.getItemsForPalet(basahRes.first().localId)
        assertEquals(2, items.size)

        // Audit lock: synced palet cannot be deleted, local draft can be deleted
        assertEquals(0, dao.deleteUnlockedPalet(basahRes.first().localId))
        val draftId = dao.insertPalet(
            PapanPaletEntity(
                papanType = PapanSubType.BASAH.key,
                kode = "PP-DRAFT",
                tglFilter = "2026-11-28",
                tglDisplay = "2026-11-28",
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        assertEquals(1, dao.deleteUnlockedPalet(draftId))
    }

    @Test
    fun papanListScreen_filtersSubTypesMonthsAndOpensDialogsWithoutCrash() {
        val periods = listOf(
            SepekanPeriodEntity(
                wulan = "November 2026",
                tglAwal = "2026-11-01",
                tglAkhir = "2026-11-30",
                sortOrder = 0
            ),
            SepekanPeriodEntity(
                wulan = "Desember 2026",
                tglAwal = "2026-12-01",
                tglAkhir = "2026-12-31",
                sortOrder = 1
            )
        )
        val palet = PapanPaletEntity(
            localId = 1L,
            serverId = 801L,
            papanType = PapanSubType.BASAH.key,
            kode = "PP2611-01",
            tglFilter = "2026-11-26",
            tglDisplay = "2026-11-26",
            bulan = "NOVEMBER",
            wk = 48,
            wik = "48",
            wln = "11",
            hariLabel = "26/11 Kamis",
            admin = "Afid",
            jmlPcs = 1,
            totalCbm = 0.048,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val items = listOf(
            PapanItemEntity(
                localId = 1L,
                paletLocalId = 1L,
                kodePapan = "PP2611-011",
                ukuran = "200×20×2.5",
                cbm = 0.048,
                hargaRibuan = 3200.0,
                kayu = "Bayur",
                urutU1 = 1,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        var selectedType = PapanSubType.BASAH
        var selectedPeriod = periods.first()
        var savedCalled = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PapanListScreen(
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true
                    ),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    selectedPapanType = selectedType,
                    periods = periods,
                    selectedPeriod = selectedPeriod,
                    paletsWithItems = listOf(PapanPaletWithItems(palet, items)),
                    isRefreshing = false,
                    onSelectPapanType = { selectedType = it },
                    onSelectPeriod = { selectedPeriod = it },
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSavePalet = { _, _, _ -> savedCalled = true },
                    onDeletePalet = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("DAFTAR PAPAN BASAH BULAN NOVEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_papan_grid").assertIsDisplayed()

        // Filter 1: Tipe Papan (Papan Basah, Papan Kering, Papan Siap Pakai)
        composeTestRule.onNodeWithTag("papan_filter_kering").performClick()
        assertEquals(PapanSubType.KERING, selectedType)
        composeTestRule.onNodeWithTag("papan_filter_siap_pakai").performClick()
        assertEquals(PapanSubType.SIAP_PAKAI, selectedType)
        composeTestRule.onNodeWithTag("papan_filter_basah").performClick()
        assertEquals(PapanSubType.BASAH, selectedType)

        // Filter 2: Bulan (ComboBox SepekanPeriodComboBox)
        composeTestRule.onNodeWithTag("period_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Desember 2026 (2026-12-01 .. 2026-12-31)").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Desember 2026", selectedPeriod.wulan)

        // Tap palet terkunci -> buka dialog detail lalu tutup
        composeTestRule.onNodeWithTag("has_papan_grid")
            .performScrollToNode(hasTestTag("papan_palet_card_1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_palet_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_form_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Tap +Penerimaan -> tambah item papan dan simpan draf lokal
        composeTestRule.onNodeWithTag("papan_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_form_add_item_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_form_save_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(savedCalled)
    }

    @Test
    fun sepekanPeriodComboBox_emptyPeriods_doesNotExpandPopup() {
        var expanded by mutableStateOf(false)

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                SepekanPeriodComboBox(
                    selectedPeriod = null,
                    periods = emptyList(),
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    onSelectPeriod = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("period_combobox").assertIsNotEnabled()
        composeTestRule.onNodeWithText("Belum ada periode").assertIsDisplayed()
        assertEquals(false, expanded)
    }

    @Test
    fun timberDao_deleteAllLogsForNota_preventsDuplicateLogsOnSyncUpdate() = runBlocking {
        val dao = db.timberDao()
        val notaId = dao.insertNota(
            KayuMasukEntity(
                serverId = 99L,
                kodeNota = "TK26095-0099",
                tgl = "2026-12-03",
                weekNumber = 49,
                hariLabel = "03/12 Kamis",
                wulanLabel = "Desember 2026",
                idSup = 2012000000091L,
                namaSup = "Supplier Uji",
                kodeSup3Digit = "095",
                lokasi = "KECAPI",
                gudang = "KARANG ANYAR",
                asal = "Jepara",
                adminTeli = "Budi Teli",
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        dao.insertLogs(
            listOf(
                KayuLogEntity(
                    serverId = 1L,
                    notaLocalId = notaId,
                    kodeLog = "Y0001",
                    nomerBarcode = "2600000000018",
                    kayu = "Bayur",
                    tipeLog = "A5",
                    panjang = 2.6,
                    diameter = 24.0,
                    cbmLog = 0.118,
                    rpBeli = 150000.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )

        // Simulasikan sinkron ulang saat server bertambah menjadi 2 batang
        dao.deleteAllLogsForNota(notaId)
        dao.insertLogs(
            listOf(
                KayuLogEntity(
                    serverId = 1L,
                    notaLocalId = notaId,
                    kodeLog = "Y0001",
                    nomerBarcode = "2600000000018",
                    kayu = "Bayur",
                    tipeLog = "A5",
                    panjang = 2.6,
                    diameter = 24.0,
                    cbmLog = 0.118,
                    rpBeli = 150000.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                ),
                KayuLogEntity(
                    serverId = 2L,
                    notaLocalId = notaId,
                    kodeLog = "Y0002",
                    nomerBarcode = "2600000000025",
                    kayu = "Bayur",
                    tipeLog = "A5",
                    panjang = 2.6,
                    diameter = 25.0,
                    cbmLog = 0.128,
                    rpBeli = 160000.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )

        val storedLogs = dao.getLogsForNota(notaId)
        assertEquals(2, storedLogs.size)
    }

    @Test
    fun papanListScreen_togglingRefreshingAndSelectingPeriod_completesCleanly() {
        val periods = listOf(
            SepekanPeriodEntity("November 2026", "2026-11-01", "2026-11-30", 0),
            SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 1)
        )
        var refreshing by mutableStateOf(false)
        var selectedPeriod by mutableStateOf(periods.first())

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PapanListScreen(
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    selectedPapanType = PapanSubType.BASAH,
                    periods = periods,
                    selectedPeriod = selectedPeriod,
                    paletsWithItems = emptyList(),
                    isRefreshing = refreshing,
                    onSelectPapanType = {},
                    onSelectPeriod = {
                        selectedPeriod = it
                        refreshing = true
                    },
                    onRefresh = { refreshing = !refreshing },
                    onSyncAllReady = {},
                    onSavePalet = { _, _, _ -> },
                    onDeletePalet = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("period_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Desember 2026 (2026-12-01 .. 2026-12-31)").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Desember 2026", selectedPeriod.wulan)
        assertTrue(refreshing)
    }
}
