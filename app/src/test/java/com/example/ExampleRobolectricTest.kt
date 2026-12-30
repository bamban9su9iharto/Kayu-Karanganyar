package com.example

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.KayuCbmEntity
import com.example.data.local.KayuHargaEntity
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.MdfTebalEntity
import com.example.data.local.OvenDetailEntity
import com.example.data.local.OvenMasterEntity
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.PenerimaanDetailEntity
import com.example.data.local.PenerimaanEntity
import com.example.data.local.PenerimaanJenis
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanJenis
import com.example.data.local.PenjualanKayuLogDetailEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SessionAndConfigEntity
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TimberKayuFilter
import com.example.data.repository.ActiveUserSession
import com.example.data.repository.AppRepository
import com.example.data.repository.AuthAndSettingsRepository
import com.example.data.repository.AvailableKayuLogOption
import com.example.data.repository.FournisseurBuyerOption
import com.example.data.repository.GalaranKayuLogOption
import com.example.data.repository.GalaranPaletWithItems
import com.example.data.repository.NotaWithLogs
import com.example.data.repository.OvenWithDetails
import com.example.data.repository.PapanPaletWithItems
import com.example.data.repository.PenerimaanWithDetails
import com.example.data.repository.PenjualanWithKayuLogs
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import com.example.ui.components.SepekanPeriodComboBox
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.GalaranListScreen
import com.example.ui.screens.InputPapanContent
import com.example.ui.screens.JualFormContent
import com.example.ui.screens.OvenListScreen
import com.example.ui.screens.PENERIMAAN_JENIS_KAYU_LOG
import com.example.ui.screens.PapanListScreen
import com.example.ui.screens.PenerimaanListScreen
import com.example.ui.screens.PenjualanListScreen
import com.example.ui.screens.TeliFormContent
import com.example.ui.theme.KayuKaranganyarTheme
import com.example.ui.viewmodel.ChangePasswordUiState
import com.example.ui.viewmodel.ConnectionTestUiState
import com.example.ui.viewmodel.InputPapanMode
import com.example.ui.viewmodel.InputPapanUiState
import com.example.ui.viewmodel.JualFormUiState
import com.example.ui.viewmodel.TeliFormUiState
import com.example.ui.viewmodel.TeliFormViewModel
import com.example.ui.viewmodel.TimberProofUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
    fun appRoutes_penerimaanAndPenjualanRoutes_encodeAndDecodeTitlesSafely() {
        val routeKayu = AppRoutes.penerimaanRoute(PENERIMAAN_JENIS_KAYU_LOG, "Daftar Kayu Log")
        assertEquals("penerimaan/KAYU_LOG/Daftar%20Kayu%20Log", routeKayu)
        assertEquals("Daftar Kayu Log", Uri.decode(routeKayu.substringAfterLast("/")))

        val routeMdf = AppRoutes.penerimaanRoute("MDF_MASUK", "Penerimaan MDF")
        assertEquals("penerimaan/MDF_MASUK/Penerimaan%20MDF", routeMdf)
        assertEquals("Penerimaan MDF", Uri.decode(routeMdf.substringAfterLast("/")))

        val routePenjualan = AppRoutes.penjualanRoute("PENJUALAN_PAPAN", "Penjualan / Pemakaian Papan")
        assertEquals("penjualan/PENJUALAN_PAPAN/Penjualan%20%2F%20Pemakaian%20Papan", routePenjualan)
        assertEquals("Penjualan / Pemakaian Papan", Uri.decode(routePenjualan.substringAfterLast("/")))
    }

    @Test
    fun penjualanDao_batchUpsertMonthlyFilterAndAuditLock_workCorrectly() = runBlocking {
        val dao = db.penjualanDao()

        val batchPenjualan = (1..300).map { i ->
            val date = if (i <= 200) {
                "2026-12-${((i % 28) + 1).toString().padStart(2, '0')}"
            } else {
                "2026-11-${((i % 28) + 1).toString().padStart(2, '0')}"
            }
            PenjualanEntity(
                serverId = 1000L + i,
                jenisPenjualan = PenjualanJenis.PAPAN.key,
                kodeDokumen = "JLP-${1000 + i}",
                tanggal = date,
                pembeli = "Pembeli Papan $i",
                spesifikasi = "Bayur 2x20x200",
                jumlah = 5.0,
                satuan = "m³",
                nilaiRp = 1_500_000.0,
                catatan = "Batch sync #$i",
                operatorNama = "Admin Penjualan",
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        dao.upsertAll(batchPenjualan)

        val draftPenjualan = PenjualanEntity(
            jenisPenjualan = PenjualanJenis.PAPAN.key,
            kodeDokumen = "JLP-DRAFT-1",
            tanggal = "2026-12-02",
            pembeli = "CV Sengon Jaya",
            spesifikasi = "Sengon 3cm",
            jumlah = 3.0,
            satuan = "m³",
            nilaiRp = 900_000.0,
            catatan = "Draf lokal",
            operatorNama = "Admin Penjualan",
            syncStatus = SyncStatus.LOCAL_DRAFT
        )
        val draftLocalId = dao.upsert(draftPenjualan)

        val withServerId = dao.getAllWithServerId(PenjualanJenis.PAPAN.key)
        assertEquals(300, withServerId.size)

        val decemberRows = dao.observeByJenisInRange(PenjualanJenis.PAPAN.key, "2026-12-01", "2026-12-31").first()
        assertEquals(201, decemberRows.size)
        assertTrue(decemberRows.all { it.tanggal in "2026-12-01".."2026-12-31" })

        val lockedLocalId = withServerId.first().localId
        assertEquals(0, dao.deleteUnlocked(lockedLocalId))
        assertEquals(1, dao.deleteUnlocked(draftLocalId))
    }

    @Test
    fun penerimaanDao_batchUpsertWithDetailsAndAuditLock_workCorrectly() = runBlocking {
        val dao = db.penerimaanDao()

        val syncedItem = PenerimaanEntity(
            serverId = 901L,
            jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
            kodeDokumen = "MDF26787-038",
            tanggal = "2026-12-04",
            supplierAtauBagian = "PT Panel Makmur (787)",
            spesifikasi = "MDF 12mm (244×122×1.2)",
            jumlah = 80.0,
            satuan = "Lembar",
            nilaiRp = 12_400_000.0,
            totalCbm = 2.858,
            jmlDetail = 1,
            catatan = "LOKAL",
            operatorNama = "Afid",
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val syncedDetails = listOf(
            PenerimaanDetailEntity(
                serverId = 5001L,
                penerimaanLocalId = 0L,
                idMasterServer = 901L,
                kodeDetail = "MDF-12",
                namaBarang = "MDF Plain 12mm",
                ukuran = "244×122×1.2",
                qty = 80.0,
                satuan = "Lembar",
                cbm = 2.858,
                harga = 155_000.0,
                subtotal = 12_400_000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        dao.replaceSyncedPenerimaanBatch(listOf(syncedItem to syncedDetails))

        val draftId = dao.upsert(
            PenerimaanEntity(
                jenisPenerimaan = PenerimaanJenis.REBUSAN.key,
                kodeDokumen = "RBS-DRAFT-1",
                tanggal = "2026-12-04",
                supplierAtauBagian = "Kamar Rebus 2",
                spesifikasi = "Bayur 4cm",
                jumlah = 2.0,
                satuan = "Batch",
                nilaiRp = 0.0,
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )

        val mdfDec = dao.observeByJenisInRange(PenerimaanJenis.MDF_MASUK.key, "2026-12-01", "2026-12-31").first()
        assertEquals(1, mdfDec.size)
        val loadedMaster = mdfDec.first()
        assertEquals("MDF26787-038", loadedMaster.kodeDokumen)
        assertEquals("PT Panel Makmur (787)", loadedMaster.supplierAtauBagian)
        assertEquals(2.858, loadedMaster.totalCbm, 0.001)

        val loadedDetails = dao.getDetailsForPenerimaan(loadedMaster.localId)
        assertEquals(1, loadedDetails.size)
        assertEquals("MDF Plain 12mm", loadedDetails.first().namaBarang)

        assertEquals(0, dao.deleteUnlocked(loadedMaster.localId))
        assertEquals(1, dao.deleteUnlocked(draftId))

        // Uji replaceSyncedPenerimaanInRange mengganti data synced di periode yang sama tanpa menghapus draf lokal
        val mdfDraftId = dao.upsert(
            PenerimaanEntity(
                jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
                kodeDokumen = "MDF-DRAFT-1",
                tanggal = "2026-12-10",
                supplierAtauBagian = "Supplier Draft",
                spesifikasi = "10 9mm",
                jumlah = 10.0,
                satuan = "Lembar",
                nilaiRp = 1_500_000.0,
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        val refreshedMdf = syncedItem.copy(
            kodeDokumen = "MDF26787-038-NEW",
            jumlah = 120.0,
            nilaiRp = 18_500_000.0,
            jmlDetail = 2
        )
        dao.replaceSyncedPenerimaanInRange(
            jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            entries = listOf(refreshedMdf to syncedDetails)
        )
        val afterReplace = dao.observeByJenisInRange(PenerimaanJenis.MDF_MASUK.key, "2026-12-01", "2026-12-31").first()
        assertEquals(2, afterReplace.size)
        assertTrue(afterReplace.any { it.kodeDokumen == "MDF26787-038-NEW" && it.jumlah == 120.0 })
        assertTrue(afterReplace.any { it.localId == mdfDraftId && it.syncStatus == SyncStatus.LOCAL_DRAFT })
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
                    onOpenPenerimaan = { _, _ -> },
                    onOpenTeli = {},
                    onOpenPapanList = { openedPapan = true },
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
    fun penjualanListScreen_rendersPeriodFilterAndDialogsWithoutCrash() {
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
        val items = listOf(
            PenjualanEntity(
                localId = 1L,
                serverId = 401L,
                jenisPenjualan = PenjualanJenis.PAPAN.key,
                kodeDokumen = "JLP-0401",
                tanggal = "2026-12-02",
                pembeli = "UD Papan Makmur",
                spesifikasi = "Bayur 2x20x200",
                jumlah = 8.0,
                satuan = "m³",
                nilaiRp = 12_000_000.0,
                catatan = "Kirim gudang A",
                operatorNama = "Afid",
                syncStatus = SyncStatus.SYNCED_LOCKED
            ),
            PenjualanEntity(
                localId = 0L,
                jenisPenjualan = PenjualanJenis.PAPAN.key,
                kodeDokumen = "JLP-NEW",
                tanggal = "2026-12-02",
                pembeli = "CV Kayu Sejahtera",
                spesifikasi = "Mahoni 3x15x200",
                jumlah = 4.0,
                satuan = "m³",
                nilaiRp = 6_000_000.0,
                catatan = "",
                operatorNama = "Afid",
                syncStatus = SyncStatus.READY_TO_SYNC
            ),
            PenjualanEntity(
                localId = 0L,
                jenisPenjualan = PenjualanJenis.PAPAN.key,
                kodeDokumen = "JLP-NEW",
                tanggal = "2026-12-02",
                pembeli = "CV Kayu Sejahtera 2",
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
                PenjualanListScreen(
                    jenisPenjualan = PenjualanJenis.PAPAN.key,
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
                    items = items,
                    isRefreshing = false,
                    onSelectPeriod = { selectedPeriodState = it },
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSaveItem = {},
                    onLockItem = {},
                    onDeleteItem = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("PENJUALAN / PEMAKAIAN PAPAN BULAN DESEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penjualan_list").assertIsDisplayed()

        // Tap periode ComboBox dan pilih November 2026
        composeTestRule.onNodeWithTag("period_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("November 2026 (2026-11-01 .. 2026-11-30)").performClick()
        composeTestRule.waitForIdle()
        assertEquals("November 2026", selectedPeriodState.wulan)

        // Tap kartu terkunci (localId = 1L) -> pastikan dialog detail terkunci terbuka
        composeTestRule.onNodeWithTag("penjualan_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penjualan_form_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Tap tombol + Tambah -> pastikan dialog tambah penjualan terbuka tanpa crash
        composeTestRule.onNodeWithTag("penjualan_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penjualan_form_pembeli_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penjualan_form_cancel_button").performClick()
        composeTestRule.waitForIdle()
    }

    @Test
    fun penerimaanListScreen_mdfMasuk_rendersMasterDetailSummaryAndSupplierName() {
        val period = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)
        val item = PenerimaanEntity(
            localId = 1L,
            serverId = 201L,
            jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
            kodeDokumen = "MDF26000-039",
            tanggal = "2026-12-02",
            supplierAtauBagian = "CV Rejeki Jaya Makmur Abadi 787",
            spesifikasi = "300 E2-6 | 200 E2-9",
            jumlah = 500.0,
            satuan = "Lembar",
            nilaiRp = 42_500_000.0,
            totalCbm = 0.0,
            jmlDetail = 2,
            idSup = 20260000000091L,
            invoiceNo = "RJMA/SJ-2200020498",
            truckNo = "H 9525 PG",
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val details = listOf(
            PenerimaanDetailEntity(
                localId = 1L,
                penerimaanLocalId = 1L,
                kodeDetail = "11",
                namaBarang = "E2 6mm",
                ukuran = "Ketebalan 6mm",
                qty = 300.0,
                satuan = "Lembar",
                cbm = 0.0,
                harga = 75_000.0,
                subtotal = 22_500_000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED
            ),
            PenerimaanDetailEntity(
                localId = 2L,
                penerimaanLocalId = 1L,
                kodeDetail = "12",
                namaBarang = "E2 9mm",
                ukuran = "Ketebalan 9mm",
                qty = 200.0,
                satuan = "Lembar",
                cbm = 0.0,
                harga = 100_000.0,
                subtotal = 20_000_000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        val suppliers = listOf(
            SupplierEntity(
                idSup = 20260000000091L,
                namaSup = "CV Rejeki Jaya Makmur Abadi",
                kodeSup3Digit = "787",
                lastLokasi = "KARANG ANYAR",
                lastAsal = "JAWA TENGAH",
                frequencyRank = 1
            )
        )
        val mdfTebalOptions = listOf(
            MdfTebalEntity(id = 11L, nama = "E2 6mm", tebal = 6.0, harga = 75_000.0),
            MdfTebalEntity(id = 12L, nama = "E2 9mm", tebal = 9.0, harga = 100_000.0)
        )
        var savedMaster: PenerimaanEntity? = null
        var savedDetails: List<PenerimaanDetailEntity> = emptyList()

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PenerimaanListScreen(
                    jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
                    moduleTitle = "Penerimaan MDF",
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    items = listOf(PenerimaanWithDetails(item, details)),
                    suppliers = suppliers,
                    mdfTebalOptions = mdfTebalOptions,
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSaveItem = { m, d ->
                        savedMaster = m
                        savedDetails = d
                    },
                    onLockItem = { _, _ -> },
                    onDeleteItem = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("PENERIMAAN MDF BULAN DESEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithText("2026-12-02 • CV Rejeki Jaya Makmur Abadi 787").assertIsDisplayed()
        composeTestRule.onNodeWithText("Total MDF: 500 Lembar • 300 E2-6 | 200 E2-9").assertIsDisplayed()
        composeTestRule.onNodeWithText("• E2 6mm (Ketebalan 6mm)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_op_list").assertIsDisplayed()

        // Buka popup detail terkunci dan pastikan rincian + tombol Cetak muncul
        composeTestRule.onNodeWithTag("penerimaan_op_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("RJMA/SJ-2200020498").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("H 9525 PG").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_mdf_detail_table").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_mdf_print_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_mdf_print_a4_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_mdf_print_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_form_close_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Buka + Tambah MDF: default no.dokumen terakhir (MDF26000-039) + 1 -> MDF26000-040
        // Lalu pilih supplier 20260000000091 (kode 787) -> berubah jadi MDF26787-040
        composeTestRule.onNodeWithTag("penerimaan_op_add_button").performClick()
        composeTestRule.waitForIdle()
        val yy = com.example.helpers.AppHelpers.currentTwoDigitYear()
        composeTestRule.onNodeWithTag("penerimaan_form_kode_input").assertTextContains("MDF${yy}000-040")
        composeTestRule.onNodeWithTag("penerimaan_mdf_pick_supplier_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("CV Rejeki Jaya Makmur Abadi (787)").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_form_kode_input").assertTextContains("MDF${yy}787-040")
        composeTestRule.onNodeWithTag("penerimaan_mdf_detail_qty_input").performScrollTo().performTextInput("150")
        composeTestRule.onNodeWithTag("penerimaan_mdf_add_detail_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_form_save_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(20260000000091L, savedMaster?.idSup)
        assertEquals("MDF${yy}787-040", savedMaster?.kodeDokumen)
        assertEquals(150.0, savedMaster?.jumlah ?: 0.0, 0.01)
        assertEquals(11_250_000.0, savedMaster?.nilaiRp ?: 0.0, 0.01)
        assertEquals(1, savedDetails.size)
        assertEquals(75_000.0, savedDetails.first().harga, 0.01)
    }

    @Test
    fun appHelpers_mdfDocCode_parsesAndIncrementsCorrectly() {
        assertEquals(39, com.example.helpers.AppHelpers.extractMdfSequence("MDF26000-039", "26"))
        assertEquals(null, com.example.helpers.AppHelpers.extractMdfSequence("MDF25000-039", "26"))
        assertEquals("MDF26000-040", com.example.helpers.AppHelpers.buildMdfDocCode("26", "000", 40))
        assertEquals("MDF26787-040", com.example.helpers.AppHelpers.buildMdfDocCode("26", "787", 40))
    }

    @Test
    fun mdfTebalDao_replaceAllAndObserve_returnsOrderedCatalog() = runBlocking {
        val dao = db.mdfTebalDao()
        dao.replaceAll(
            listOf(
                MdfTebalEntity(id = 3L, nama = "E2 15mm", tebal = 15.0, harga = 160_000.0),
                MdfTebalEntity(id = 1L, nama = "E2 6mm", tebal = 6.0, harga = 75_000.0),
                MdfTebalEntity(id = 2L, nama = "E2 9mm", tebal = 9.0, harga = 100_000.0)
            )
        )
        val rows = dao.getAll()
        assertEquals(3, rows.size)
        assertEquals("E2 15mm", rows[0].nama)
        assertEquals("E2 6mm", rows[1].nama)
        assertEquals(100_000.0, rows[2].harga, 0.01)
    }

    @Test
    fun penerimaanListScreen_kayuLogMode_rendersHasGridWithoutCrash() {
        val period = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)
        var addClicked = false
        var selectedKayu by mutableStateOf(TimberKayuFilter.BAYUR)
        val mixedNota = KayuMasukEntity(
            localId = 1L,
            serverId = 100L,
            kodeNota = "TM26495-0237",
            tgl = "2026-12-02",
            weekNumber = 49,
            hariLabel = "02/12 Rabu",
            wulanLabel = "Desember 2026",
            idSup = 1L,
            namaSup = "Rizka KECAPI",
            kodeSup3Digit = "495",
            lokasi = "KECAPI",
            gudang = "KARANG ANYAR",
            asal = "Jepara",
            adminTeli = "Budi",
            jmlPcs = 3,
            totalCbm = 0.600,
            totalRp = 600_000.0,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val mixedLogs = listOf(
            KayuLogEntity(1L, 1L, 1L, 100L, "Y0001", "111", "Bayur", "A5", 200.0, 30.0, 0.200, 200_000.0, SyncStatus.SYNCED_LOCKED),
            KayuLogEntity(2L, 2L, 1L, 100L, "J0001", "222", "Jati", "A4", 200.0, 30.0, 0.200, 250_000.0, SyncStatus.SYNCED_LOCKED),
            KayuLogEntity(3L, 3L, 1L, 100L, "N930", "333", "GALARAN", "A3", 160.0, 35.0, 0.200, 150_000.0, SyncStatus.SYNCED_LOCKED)
        )

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PenerimaanListScreen(
                    jenisPenerimaan = PENERIMAAN_JENIS_KAYU_LOG,
                    moduleTitle = "Daftar Kayu Log",
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    selectedKayuType = selectedKayu,
                    notasWithLogs = listOf(NotaWithLogs(mixedNota, mixedLogs)),
                    isRefreshing = false,
                    onSelectKayuType = { selectedKayu = it },
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onAddPenerimaan = { addClicked = true },
                    onOpenNota = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("kayu_filter_bayur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("kayu_filter_jati").assertIsDisplayed()
        composeTestRule.onNodeWithTag("kayu_filter_lain").assertIsDisplayed()
        composeTestRule.onNodeWithText("DAFTAR KAYU BAYUR BULAN DESEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasTestTag("nota_card_1"))
        // List hanya menampilkan master + summary (detail Y0001 belum tampil di list)
        composeTestRule.onNodeWithText("Y0001").assertDoesNotExist()
        // Ketuk nota -> dialog detail terbuka dengan tombol X, Print, Hapus, Tambah Kayu, & baris Y0001
        composeTestRule.onNodeWithTag("nota_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_kayu_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_close_icon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_print_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_edit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_delete_button").assertIsDisplayed()
        val y0001Bounds = composeTestRule.onNodeWithText("Y0001").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Kolom detail Y0001 tidak boleh menyusut", (y0001Bounds.right - y0001Bounds.left).value > 20f)
        composeTestRule.onNodeWithTag("penerimaan_detail_close_icon").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("kayu_filter_jati").performClick()
        composeTestRule.waitForIdle()
        assertEquals(TimberKayuFilter.JATI, selectedKayu)
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasText("DAFTAR KAYU JATI BULAN DESEMBER 2026"))
        composeTestRule.onNodeWithText("DAFTAR KAYU JATI BULAN DESEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasTestTag("nota_card_1"))
        composeTestRule.onNodeWithText("J0001").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nota_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("J0001").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_close_icon").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("kayu_filter_lain").performClick()
        composeTestRule.waitForIdle()
        assertEquals(TimberKayuFilter.LAIN, selectedKayu)
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasText("DAFTAR KAYU LAIN - LAIN BULAN DESEMBER 2026"))
        composeTestRule.onNodeWithText("DAFTAR KAYU LAIN - LAIN BULAN DESEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasTestTag("nota_card_1"))
        composeTestRule.onNodeWithText("N930").assertDoesNotExist()
        composeTestRule.onNodeWithTag("nota_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("N930").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_close_icon").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_penerimaan_button").assertIsDisplayed().performClick()
        assertTrue(addClicked)
    }

    @Test
    fun timberKayuFilter_sqlConditionsAndRepositoryObserve_filterCorrectly() = runBlocking {
        assertEquals("a.kayu = 'Bayur'", TimberKayuFilter.BAYUR.sqlCondition())
        assertEquals("a.kayu = 'Jati'", TimberKayuFilter.JATI.sqlCondition())
        assertEquals("a.kayu not in ('Bayur', 'Jati')", TimberKayuFilter.LAIN.sqlCondition())

        val repo = AppRepository(
            context = context,
            sessionDao = db.sessionDao(),
            supplierDao = db.supplierDao(),
            timberDao = db.timberDao(),
            penerimaanDao = db.penerimaanDao(),
            penjualanDao = db.penjualanDao(),
            galaranDao = db.galaranDao(),
            papanDao = db.papanDao(),
            mdfTebalDao = db.mdfTebalDao()
        )
        val notaId = db.timberDao().insertNota(
            KayuMasukEntity(
                serverId = 200L,
                kodeNota = "TM26495-0300",
                tgl = "2026-12-05",
                weekNumber = 49,
                hariLabel = "05/12 Sabtu",
                wulanLabel = "Desember 2026",
                idSup = 1L,
                namaSup = "Rizka",
                kodeSup3Digit = "495",
                lokasi = "KECAPI",
                gudang = "KARANG ANYAR",
                asal = "Jepara",
                adminTeli = "Budi",
                jmlPcs = 4,
                totalCbm = 0.85,
                totalRp = 950_000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        db.timberDao().insertLogs(
            listOf(
                KayuLogEntity(0L, 1L, notaId, 200L, "Y0010", "1", "Bayur", "A5", 200.0, 30.0, 0.25, 300_000.0, SyncStatus.SYNCED_LOCKED),
                KayuLogEntity(0L, 2L, notaId, 200L, "J0010", "2", "Jati", "A5", 200.0, 30.0, 0.20, 350_000.0, SyncStatus.SYNCED_LOCKED),
                KayuLogEntity(0L, 3L, notaId, 200L, "Z0010", "3", "Mahoni", "A4", 200.0, 30.0, 0.22, 180_000.0, SyncStatus.SYNCED_LOCKED),
                KayuLogEntity(0L, 4L, notaId, 200L, "N930", "4", "GALARAN", "A3", 160.0, 35.0, 0.18, 120_000.0, SyncStatus.SYNCED_LOCKED)
            )
        )

        val bayurList = repo.observeNotasWithLogs("2026-12-01", "2026-12-31", TimberKayuFilter.BAYUR).first()
        assertEquals(1, bayurList.size)
        assertEquals(1, bayurList.first().logs.size)
        assertEquals("Bayur", bayurList.first().logs.first().kayu)
        assertEquals(1, bayurList.first().nota.jmlPcs)
        assertEquals(0.25, bayurList.first().nota.totalCbm, 0.001)

        val jatiList = repo.observeNotasWithLogs("2026-12-01", "2026-12-31", TimberKayuFilter.JATI).first()
        assertEquals(1, jatiList.size)
        assertEquals(1, jatiList.first().logs.size)
        assertEquals("Jati", jatiList.first().logs.first().kayu)

        val lainList = repo.observeNotasWithLogs("2026-12-01", "2026-12-31", TimberKayuFilter.LAIN).first()
        assertEquals(1, lainList.size)
        assertEquals(2, lainList.first().logs.size)
        assertEquals(2, lainList.first().nota.jmlPcs)
        assertEquals(0.40, lainList.first().nota.totalCbm, 0.001)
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
                    onOpenPenerimaan = { _, _ -> },
                    onOpenTeli = {},
                    onOpenGalaranList = { openedGalaran = true },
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
            kodePalet = "G218",
            tglPalet = "2026-11-26",
            bulan = "NOVEMBER",
            wk = 48,
            wik = "48",
            wln = "11",
            hariLabel = "26/11 Kamis",
            admin = "Khamid dan Nurul",
            jmlPcs = 1,
            totalCbm = 0.042,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val items = listOf(
            GalaranItemEntity(
                localId = 1L,
                paletLocalId = 1L,
                kodePapan = "1G218",
                ukuran = "120×12×2",
                cbm = 0.042,
                hargaRibuan = 2500.0,
                kayu = "Galaran",
                urutU1 = 1,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        var addClicked = false
        var openedEditPaletId: Long? = null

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
                    onAddPalet = { addClicked = true },
                    onOpenPaletForm = { openedEditPaletId = it },
                    onDeletePalet = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("DAFTAR GALARAN BULAN NOVEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_galaran_grid").assertIsDisplayed()
        // List hanya menampilkan master + summary ukuran, baris detail papan belum muncul
        composeTestRule.onNodeWithText("1G218").assertDoesNotExist()
        composeTestRule.onNodeWithText("Galaran: 1× 120×12×2").assertIsDisplayed()

        // Tap palet terkunci -> buka dialog detail dengan Print, Edit, Hapus
        composeTestRule.onNodeWithTag("galaran_palet_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_palet_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_detail_print_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_detail_edit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_detail_delete_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_detail_dialog_table").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("1G218").performScrollTo().assertIsDisplayed()

        // Hapus palet terkunci -> muncul warning tidak bisa dihapus
        composeTestRule.onNodeWithTag("galaran_detail_delete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_locked_delete_warning_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_locked_delete_warning_ok_button").performClick()
        composeTestRule.waitForIdle()

        // Edit palet terkunci -> memanggil onOpenPaletForm dengan localId palet
        composeTestRule.onNodeWithTag("galaran_detail_edit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L, openedEditPaletId)

        // Tap +Penerimaan -> memanggil onAddPalet ke halaman InputPapanScreen
        composeTestRule.onNodeWithTag("galaran_add_button").performClick()
        composeTestRule.waitForIdle()
        assertTrue(addClicked)
    }

    @Test
    fun inputPapanScreen_rendersMasterDetailPopupEditAndSave() {
        var currentState = InputPapanUiState(
            palet = GalaranPaletEntity(
                kodePalet = "G219",
                tglPalet = "2026-11-27",
                admin = "Suyono",
                jmlPcs = 0,
                totalCbm = 0.0,
                syncStatus = SyncStatus.LOCAL_DRAFT
            ),
            items = emptyList(),
            adminOptions = listOf("Khamid dan Nurul", "Suyono"),
            latestAdmin = "Suyono",
            logOptions = listOf(
                GalaranKayuLogOption(
                    idLog = 101L,
                    kodeLog = "G0101",
                    cbmLog = 0.50,
                    usedCbm = 0.10
                )
            )
        )
        val stateHolder = androidx.compose.runtime.mutableStateOf(currentState)
        var saveClicked = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                InputPapanContent(
                    uiState = stateHolder.value,
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true
                    ),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onRefreshSupport = {},
                    onUpdateHeaderFields = { kode, tgl, admin ->
                        val s = stateHolder.value
                        stateHolder.value = s.copy(
                            palet = s.palet.copy(
                                kodePalet = kode ?: s.palet.kodePalet,
                                tglPalet = tgl ?: s.palet.tglPalet,
                                admin = admin ?: s.palet.admin
                            )
                        )
                    },
                    onUpdateDefaultHarga = {
                        stateHolder.value = stateHolder.value.copy(defaultHargaRibuan = it)
                    },
                    onUpsertItem = { item, index ->
                        val list = stateHolder.value.items.toMutableList()
                        if (index == null) list.add(item) else list[index] = item
                        stateHolder.value = stateHolder.value.copy(items = list)
                    },
                    onRemoveItem = { index ->
                        val list = stateHolder.value.items.toMutableList()
                        if (index in list.indices) list.removeAt(index)
                        stateHolder.value = stateHolder.value.copy(items = list)
                    },
                    onSaveLocal = { saveClicked = true },
                    onSyncOnline = {},
                    onDeletePalet = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_papan_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kode_input").assertTextContains("G219")
        composeTestRule.onNodeWithTag("input_papan_admin_input").assertTextContains("Suyono")
        composeTestRule.onNodeWithTag("input_papan_ukuran_input").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("input_papan_cbm_input").assertIsNotEnabled()

        // Combobox admin bisa dipilih dan diedit manual
        composeTestRule.onNodeWithTag("input_papan_admin_dropdown_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_papan_admin_dropdown_list").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("Khamid dan Nurul").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_papan_admin_input").performScrollTo().assertTextContains("Khamid dan Nurul")
        composeTestRule.onNodeWithTag("input_papan_admin_input").performTextReplacement("FICO OKTAPRIYANTO")

        // Tap + membuka popup detail Galaran
        composeTestRule.onNodeWithTag("input_papan_add_item_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_detail_input_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_detail_tgl_input").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("galaran_detail_kode_palet_input").assertIsNotEnabled().assertTextContains("G219")
        composeTestRule.onNodeWithTag("galaran_detail_kode_papan_input").assertIsNotEnabled().assertTextContains("1G219")

        composeTestRule.onNodeWithTag("galaran_detail_p_input").performScrollTo().performTextInput("211")
        composeTestRule.onNodeWithTag("galaran_detail_la_input").performScrollTo().performTextInput("25")
        composeTestRule.onNodeWithTag("galaran_detail_lb_input").performScrollTo().performTextInput("26")
        composeTestRule.onNodeWithTag("galaran_detail_ta_input").performScrollTo().performTextInput("6.7")
        composeTestRule.onNodeWithTag("galaran_detail_tb_input").performScrollTo().performTextInput("6.7")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("galaran_detail_t_preview").performScrollTo().assertTextContains("210")
        composeTestRule.onNodeWithTag("galaran_detail_ukuran_preview").performScrollTo().assertTextContains("211×25.5×6.7")
        composeTestRule.onNodeWithTag("galaran_detail_cbm_preview").performScrollTo().assertTextContains("0,036049 m³")
        composeTestRule.onNodeWithText("T").assertIsDisplayed()
        composeTestRule.onNode(
            hasText("Ukuran") and hasAnyAncestor(hasTestTag("galaran_detail_input_dialog"))
        ).assertIsDisplayed()
        composeTestRule.onNodeWithText("T (Batas rendah)").assertDoesNotExist()
        composeTestRule.onNodeWithText("Ukuran (p_jadi×l_jadi×t_jadi)").assertDoesNotExist()

        composeTestRule.onNodeWithTag("galaran_detail_confirm_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("input_papan_ukuran_input").performScrollTo().assertTextContains("211×25.5×6.7")
        composeTestRule.onNodeWithTag("input_papan_cbm_input").performScrollTo().assertTextContains("0,036049")

        // Tap baris untuk edit -> default kolom P diambil dari Field T (210)
        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_detail_table"))
        composeTestRule.onNodeWithText("1G219").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_detail_p_input").performScrollTo().assertTextContains("210")
        composeTestRule.onNodeWithTag("galaran_detail_cancel_button").performClick()
        composeTestRule.waitForIdle()

        // Simpan lokal
        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_save_local_button"))
        composeTestRule.onNodeWithTag("input_papan_save_local_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(saveClicked)
        val savedState = stateHolder.value
        assertEquals("G219", savedState.palet.kodePalet)
        assertEquals("FICO OKTAPRIYANTO", savedState.palet.admin)
        assertEquals(1, savedState.items.size)
        val savedItem = savedState.items.first()
        assertEquals("Galaran", savedItem.kayu)
        assertEquals(101L, savedItem.idLogServer)
        assertEquals("G0101", savedItem.kodeLog)
        assertEquals("1G219", savedItem.kodePapan)
        assertEquals(210.0, savedItem.tValue, 0.0001)
        assertEquals(211.0, savedItem.pJadi, 0.0001)
        assertEquals(25.5, savedItem.lJadi, 0.0001)
        assertEquals(6.7, savedItem.tJadi, 0.0001)
        assertEquals(0.036049, savedItem.cbm, 0.0000005)
        assertEquals(0.0, savedItem.hargaRibuan, 0.0001)
    }

    @Test
    fun appHelpers_galaranCode_extractsAndBuildsCorrectly() {
        assertEquals(218, com.example.helpers.AppHelpers.extractGalaranNumber("G218"))
        assertEquals("G219", com.example.helpers.AppHelpers.buildGalaranPaletCode(219))
    }

    @Test
    fun appHelpers_papanPaletCodeByKayu_mapsPrefixesAndExtractsStrictly() {
        assertEquals(
            listOf("Bayur", "Mahoni", "Tebal", "Jati", "Oak KE", "Oak KA"),
            AppHelpers.PAPAN_BASAH_KAYU_OPTIONS
        )
        assertEquals("R1", AppHelpers.buildPaletCodeForKayu("Bayur", 1))
        assertEquals("MH1", AppHelpers.buildPaletCodeForKayu("Mahoni", 1))
        assertEquals("H1", AppHelpers.buildPaletCodeForKayu("Tebal", 1))
        assertEquals("T1", AppHelpers.buildPaletCodeForKayu("Jati", 1))
        assertEquals("KE1", AppHelpers.buildPaletCodeForKayu("Oak KE", 1))
        assertEquals("KA1", AppHelpers.buildPaletCodeForKayu("Oak KA", 1))
        assertEquals("G1", AppHelpers.buildPaletCodeForKayu("Galaran", 1))

        assertEquals(12, AppHelpers.extractPaletNumberByPrefix("MH12", "MH"))
        assertNull(AppHelpers.extractPaletNumberByPrefix("MH12", "H"))
        assertEquals(7, AppHelpers.extractPaletNumberByPrefix("KE7", "KE"))
        assertNull(AppHelpers.extractPaletNumberByPrefix("KA7", "KE"))
        assertEquals(9, AppHelpers.extractPaletNumberByPrefix("KA9", "KA"))
        assertNull(AppHelpers.extractPaletNumberByPrefix("KE9", "KA"))
        assertEquals(8, AppHelpers.extractPaletNumberByPrefix("H8", "H"))
        assertEquals(21, AppHelpers.extractPaletNumberByPrefix("R21", "R"))
        assertEquals(5, AppHelpers.extractPaletNumberByPrefix("T5", "T"))
        assertEquals(218, AppHelpers.extractPaletNumberByPrefix("G218", "G"))
    }

    @Test
    fun appHelpers_resolvePapanHargaPerM3_matchesKayuTAndJatiWithoutTipe() {
        val rules = listOf(
            AppHelpers.PapanHargaRule("Galaran", "160", 3_300_000.0),
            AppHelpers.PapanHargaRule("Galaran", "200", 3_500_000.0),
            AppHelpers.PapanHargaRule("Bayur", "2.3", 3_500_000.0),
            AppHelpers.PapanHargaRule("Bayur", "2.5", 3_700_000.0),
            AppHelpers.PapanHargaRule("Bayur", "4", 3_900_000.0),
            AppHelpers.PapanHargaRule("Bayur", "4.5", 4_100_000.0),
            AppHelpers.PapanHargaRule("Bayur", "5", 4_300_000.0),
            AppHelpers.PapanHargaRule("Oak KE", "3.5", 5_200_000.0),
            AppHelpers.PapanHargaRule("Oak KA", "3.5", 5_400_000.0),
            AppHelpers.PapanHargaRule("Jati", "", 8_500_000.0)
        )

        // Galaran P=162 -> T=160 -> Rp 3.300.000/m³ -> harga = volume * 3.300.000
        val metrics = AppHelpers.calculateGalaranMetrics(panjangPapan = 162.0, la = 20.0, lb = 20.0, ta = 5.0, tb = 5.0, kayu = "Galaran")
        assertEquals(160.0, metrics.tValue, 0.0001)
        val galaranHarga = AppHelpers.resolvePapanHargaPerM3("Galaran", metrics.tValue, rules)
        assertEquals(3_300_000.0, galaranHarga, 0.0001)
        val hargaRibuan = AppHelpers.calculatePapanHargaRibuan(metrics.volum, galaranHarga)
        assertEquals(metrics.volum * 3_300_000.0, hargaRibuan * 1000.0, 0.01)

        // Selain Galaran: <= 2.3 -> 2.3, 2.3 < t_jadi < 3.0 -> 2.5, >= 3.0 turun ke bawah sesuai tier tabel
        assertEquals(0.0, AppHelpers.calculatePapanTFromTJadi(0.0), 0.0001)
        assertEquals(2.3, AppHelpers.calculatePapanTFromTJadi(0.3), 0.0001)
        assertEquals(2.3, AppHelpers.calculatePapanTFromTJadi(2.0), 0.0001)
        assertEquals(2.3, AppHelpers.calculatePapanTFromTJadi(2.3), 0.0001)
        assertEquals(2.5, AppHelpers.calculatePapanTFromTJadi(2.35), 0.0001)
        assertEquals(2.5, AppHelpers.calculatePapanTFromTJadi(2.5), 0.0001)
        assertEquals(2.5, AppHelpers.calculatePapanTFromTJadi(2.9), 0.0001)
        assertEquals(3.0, AppHelpers.calculatePapanTFromTJadi(3.0), 0.0001)
        assertEquals(3.0, AppHelpers.calculatePapanTFromTJadi(3.4), 0.0001)
        assertEquals(3.5, AppHelpers.calculatePapanTFromTJadi(3.5), 0.0001)
        assertEquals(3.5, AppHelpers.calculatePapanTFromTJadi(3.9), 0.0001)
        assertEquals(4.0, AppHelpers.calculatePapanTFromTJadi(4.0), 0.0001)
        assertEquals(4.0, AppHelpers.calculatePapanTFromTJadi(4.2), 0.0001)
        assertEquals(4.5, AppHelpers.calculatePapanTFromTJadi(4.5), 0.0001)
        assertEquals(4.5, AppHelpers.calculatePapanTFromTJadi(4.7), 0.0001)
        assertEquals(4.5, AppHelpers.calculatePapanTFromTJadi(5.0), 0.0001)
        assertEquals(4.5, AppHelpers.calculatePapanTFromTJadi(5.4), 0.0001)
        assertEquals(5.5, AppHelpers.calculatePapanTFromTJadi(5.5), 0.0001)
        assertEquals(5.5, AppHelpers.calculatePapanTFromTJadi(5.9), 0.0001)
        assertEquals(6.0, AppHelpers.calculatePapanTFromTJadi(6.0), 0.0001)
        assertEquals(6.5, AppHelpers.calculatePapanTFromTJadi(7.2), 0.0001)
        assertEquals(7.5, AppHelpers.calculatePapanTFromTJadi(7.9), 0.0001)
        assertEquals(8.0, AppHelpers.calculatePapanTFromTJadi(8.8), 0.0001)
        assertEquals(9.0, AppHelpers.calculatePapanTFromTJadi(9.9), 0.0001)
        assertEquals(10.0, AppHelpers.calculatePapanTFromTJadi(11.5), 0.0001)
        assertEquals(12.0, AppHelpers.calculatePapanTFromTJadi(13.0), 0.0001)
        val bayurMetrics = AppHelpers.calculateGalaranMetrics(panjangPapan = 203.0, la = 21.0, lb = 26.0, ta = 4.7, tb = 4.7, kayu = "Bayur")
        assertEquals(4.5, bayurMetrics.tValue, 0.0001)

        // Selain Galaran cocok berdasarkan kayu dan tipe = T desimal (2.3, 2.5, 4.5 != 4)
        assertEquals(3_500_000.0, AppHelpers.resolvePapanHargaPerM3("Bayur", 2.3, rules), 0.0001)
        assertEquals(3_700_000.0, AppHelpers.resolvePapanHargaPerM3("Bayur", 2.5, rules), 0.0001)
        assertEquals(3_900_000.0, AppHelpers.resolvePapanHargaPerM3("Bayur", 4.0, rules), 0.0001)
        assertEquals(4_100_000.0, AppHelpers.resolvePapanHargaPerM3("Bayur", 4.5, rules), 0.0001)
        assertEquals(4_300_000.0, AppHelpers.resolvePapanHargaPerM3("Bayur", 5.0, rules), 0.0001)
        assertEquals(0.0, AppHelpers.resolvePapanHargaPerM3("Bayur", 3.5, rules), 0.0001)
        assertEquals(5_200_000.0, AppHelpers.resolvePapanHargaPerM3("Oak KE", 3.5, rules), 0.0001)
        assertEquals(5_400_000.0, AppHelpers.resolvePapanHargaPerM3("Oak KA", 3.5, rules), 0.0001)

        // Khusus Jati langsung ambil tarif aktif tanpa filter tipe
        assertEquals(8_500_000.0, AppHelpers.resolvePapanHargaPerM3("Jati", 120.0, rules), 0.0001)
        assertEquals(8_500_000.0, AppHelpers.resolvePapanHargaPerM3("jati", 250.0, rules), 0.0001)

        // Utamakan kolom jual_subsd1 meskipun ada kolom angka lain seperti tahun = 2025
        val bayurRow = mapOf("papan" to "Bayur", "tipe" to "4.5", "tahun" to "2025", "jual_subsd1" to "4100000", "aktif" to "1")
        assertEquals(4_100_000.0, AppHelpers.parsePapanHargaRuleRow(bayurRow, "Bayur")?.hargaPerM3 ?: 0.0, 0.0001)
        val altRow1 = mapOf("papan" to "Galaran", "tipe" to "160", "harga_papan" to "3300000", "aktif" to "1")
        val altRow2 = mapOf("papan" to "Bayur", "tipe" to "200", "rp_m3" to "4.100.000", "aktif" to "1")
        val altRow3 = mapOf("papan" to "Jati", "tipe" to "", "nominal" to "8500000", "aktif" to "1")
        assertEquals(3_300_000.0, AppHelpers.parsePapanHargaRuleRow(altRow1, "Galaran")?.hargaPerM3 ?: 0.0, 0.0001)
        assertEquals(4_100_000.0, AppHelpers.parsePapanHargaRuleRow(altRow2, "Bayur")?.hargaPerM3 ?: 0.0, 0.0001)
        assertEquals(8_500_000.0, AppHelpers.parsePapanHargaRuleRow(altRow3, "Jati")?.hargaPerM3 ?: 0.0, 0.0001)
    }

    @Test
    fun inputPapanScreen_papanBasahMode_allowsKayuComboBoxAndEditableKodePapan() {
        val stateHolder = androidx.compose.runtime.mutableStateOf(
            InputPapanUiState(
                mode = InputPapanMode.PAPAN_BASAH,
                selectedKayu = "Bayur",
                palet = GalaranPaletEntity(
                    kodePalet = "R1",
                    tglPalet = "2026-12-23",
                    admin = "Admin Bayur",
                    jmlPcs = 0,
                    totalCbm = 0.0,
                    syncStatus = SyncStatus.LOCAL_DRAFT
                ),
                adminOptions = listOf("Admin Bayur", "Admin Mahoni"),
                latestAdmin = "Admin Bayur",
                logOptions = listOf(
                    GalaranKayuLogOption(
                        idLog = 202L,
                        kodeLog = "M5001",
                        cbmLog = 0.80,
                        usedCbm = 0.10
                    )
                ),
                hargaRules = listOf(
                    AppHelpers.PapanHargaRule("Mahoni", "3", 3_500_000.0)
                )
            )
        )

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                InputPapanContent(
                    uiState = stateHolder.value,
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true
                    ),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onRefreshSupport = {},
                    onSelectKayu = { nextKayu ->
                        val s = stateHolder.value
                        val nextKode = AppHelpers.buildPaletCodeForKayu(nextKayu, 1)
                        val nextAdmin = if (nextKayu == "Mahoni") "Admin Mahoni" else "Admin Bayur"
                        stateHolder.value = s.copy(
                            selectedKayu = nextKayu,
                            palet = s.palet.copy(kodePalet = nextKode, admin = nextAdmin),
                            latestAdmin = nextAdmin
                        )
                    },
                    onUpdateHeaderFields = { kode, tgl, admin ->
                        val s = stateHolder.value
                        stateHolder.value = s.copy(
                            palet = s.palet.copy(
                                kodePalet = kode ?: s.palet.kodePalet,
                                tglPalet = tgl ?: s.palet.tglPalet,
                                admin = admin ?: s.palet.admin
                            )
                        )
                    },
                    onUpdateDefaultHarga = {},
                    onUpsertItem = { item, index ->
                        val list = stateHolder.value.items.toMutableList()
                        if (index == null) list.add(item) else list[index] = item
                        stateHolder.value = stateHolder.value.copy(items = list)
                    },
                    onRemoveItem = {},
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeletePalet = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Default mode Papan Basah = Bayur, kode palet R1, caption sesuai Bayur
        composeTestRule.onNodeWithText("Palet Baru : Penerimaan Papan Bayur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kode_input").assertTextContains("R1")
        composeTestRule.onNodeWithTag("input_papan_admin_input").assertTextContains("Admin Bayur")
        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_add_item_button"))
        composeTestRule.onNodeWithText("Tambah Papan Bayur").assertIsDisplayed()

        // Ubah ComboBox Kayu -> Mahoni (MH1 & Admin Mahoni)
        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_kayu_combobox"))
        composeTestRule.onNodeWithTag("input_papan_kayu_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_papan_kayu_option_bayur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kayu_option_tebal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kayu_option_jati").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kayu_option_oak_ke").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kayu_option_oak_ka").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kayu_option_mahoni").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithText("Palet Baru : Penerimaan Papan Mahoni").assertIsDisplayed()
        composeTestRule.onNodeWithTag("input_papan_kode_input").assertTextContains("MH1")
        composeTestRule.onNodeWithTag("input_papan_admin_input").assertTextContains("Admin Mahoni")
        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_add_item_button"))
        composeTestRule.onNodeWithText("Tambah Papan Mahoni").assertIsDisplayed()

        // Buka popup detail -> kode papan otomatis 1MH1 DAN bisa diedit (enable = true)
        composeTestRule.onNodeWithTag("input_papan_add_item_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tambah Detail Mahoni").assertIsDisplayed()
        composeTestRule.onNodeWithTag("galaran_detail_kode_papan_input")
            .assertIsEnabled()
            .assertTextContains("1MH1")
            .performTextReplacement("1MH1-A")

        composeTestRule.onNodeWithTag("galaran_detail_p_input").performScrollTo().performTextInput("200")
        composeTestRule.onNodeWithTag("galaran_detail_la_input").performScrollTo().performTextInput("20")
        composeTestRule.onNodeWithTag("galaran_detail_lb_input").performScrollTo().performTextInput("20")
        composeTestRule.onNodeWithTag("galaran_detail_ta_input").performScrollTo().performTextInput("3")
        composeTestRule.onNodeWithTag("galaran_detail_tb_input").performScrollTo().performTextInput("3")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_detail_harga_satuan_preview").performScrollTo().assertTextContains("Rp 3.500.000")
        composeTestRule.onNodeWithTag("galaran_detail_harga_preview").performScrollTo().assertTextContains("Rp 42.000")

        composeTestRule.onNodeWithTag("galaran_detail_confirm_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, stateHolder.value.items.size)
        val savedItem = stateHolder.value.items.first()
        assertEquals("Mahoni", savedItem.kayu)
        assertEquals("1MH1-A", savedItem.kodePapan)
        assertEquals(3.0, savedItem.tValue, 0.0001)
        assertEquals(42.0, savedItem.hargaRibuan, 0.0001)

        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_harga_input"))
        composeTestRule.onNodeWithTag("input_papan_harga_input")
            .assertIsNotEnabled()
            .assertTextContains("42")
    }

    @Test
    fun inputPapanDetailDialog_largeBayurLogList_capsVisibleItemsAndFiltersSmoothly() {
        val hugeLogs = (1L..2500L).map { id ->
            GalaranKayuLogOption(
                idLog = id,
                kodeLog = "Y${id.toString().padStart(4, '0')}",
                cbmLog = 0.90,
                usedCbm = 0.10
            )
        }
        val state = InputPapanUiState(
            mode = InputPapanMode.PAPAN_BASAH,
            selectedKayu = "Bayur",
            palet = GalaranPaletEntity(
                kodePalet = "R1106",
                tglPalet = "2026-12-23",
                admin = "Admin Bayur",
                syncStatus = SyncStatus.LOCAL_DRAFT
            ),
            logOptions = hugeLogs
        )

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                InputPapanContent(
                    uiState = state,
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onRefreshSupport = {},
                    onSelectKayu = {},
                    onUpdateHeaderFields = { _, _, _ -> },
                    onUpdateDefaultHarga = {},
                    onUpsertItem = { _, _ -> },
                    onRemoveItem = {},
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeletePalet = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("input_papan_scroll_list")
            .performScrollToNode(hasTestTag("input_papan_add_item_button"))
        composeTestRule.onNodeWithTag("input_papan_add_item_button").performClick()
        composeTestRule.waitForIdle()

        // Buka dropdown dengan 2500 log -> hanya menampilkan maks 40 item via LazyColumn tanpa lag/crash
        composeTestRule.onNodeWithTag("galaran_detail_kode_log_toggle").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_detail_kode_log_list").performScrollTo().assertIsDisplayed()

        // Ketik pencarian kode log -> tetap responsif dan menampilkan Y2490 & Y2499
        composeTestRule.onNodeWithTag("galaran_detail_kode_log_input").performScrollTo().performTextReplacement("Y2499")
        composeTestRule.mainClock.advanceTimeBy(250L)
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_detail_kode_log_option_2499").performScrollTo().assertIsDisplayed()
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
        var addPaletClicks = 0
        var openedEditId = 0L
        var savedCalled = false
        var deletedId = 0L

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
                    onAddPalet = { addPaletClicks++ },
                    onOpenPaletForm = { openedEditId = it },
                    onSavePalet = { _, _, _ -> savedCalled = true },
                    onDeletePalet = { deletedId = it },
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("DAFTAR PAPAN BASAH BULAN NOVEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_papan_grid").assertIsDisplayed()
        // Tampilan awal hanya summary (baris kode papan detail belum tampil sebelum diklik)
        composeTestRule.onNodeWithTag("has_papan_grid")
            .performScrollToNode(hasTestTag("papan_palet_card_1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("PP2611-011").assertDoesNotExist()
        composeTestRule.onNodeWithText("Bayur: 1× 200×20×2.5").assertIsDisplayed()

        // Filter 1: Tipe Papan (Papan Basah, Papan Kering, Papan Siap Pakai)
        composeTestRule.onNodeWithTag("papan_filter_kering").performClick()
        assertEquals(PapanSubType.KERING, selectedType)
        // Tombol + Penerimaan disamakan untuk tab Papan Kering
        composeTestRule.onNodeWithTag("papan_add_button").performClick()
        assertEquals(1, addPaletClicks)

        composeTestRule.onNodeWithTag("papan_filter_siap_pakai").performClick()
        assertEquals(PapanSubType.SIAP_PAKAI, selectedType)
        // Tombol + Penerimaan disamakan untuk tab Papan Siap Pakai
        composeTestRule.onNodeWithTag("papan_add_button").performClick()
        assertEquals(2, addPaletClicks)

        composeTestRule.onNodeWithTag("papan_filter_basah").performClick()
        assertEquals(PapanSubType.BASAH, selectedType)
        composeTestRule.onNodeWithTag("papan_add_button").performClick()
        assertEquals(3, addPaletClicks)

        // Filter 2: Bulan (ComboBox SepekanPeriodComboBox)
        composeTestRule.onNodeWithTag("period_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Desember 2026 (2026-12-01 .. 2026-12-31)").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Desember 2026", selectedPeriod.wulan)

        // Tap palet terkunci -> buka PapanPaletDetailDialog dengan tombol Print, Edit, Hapus
        composeTestRule.onNodeWithTag("has_papan_grid")
            .performScrollToNode(hasTestTag("papan_palet_card_1"))
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_palet_card_1").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_palet_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("papan_detail_dialog_table").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText("PP2611-011").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("papan_detail_print_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("papan_detail_edit_button").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("papan_detail_delete_button").performScrollTo().assertIsDisplayed()

        // Tap Hapus pada dokumen terkunci -> muncul peringatan tidak bisa dihapus (seperti Galaran)
        composeTestRule.onNodeWithTag("papan_detail_delete_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("papan_locked_delete_warning_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("papan_locked_delete_warning_ok_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(0L, deletedId)

        // Tap Edit -> memanggil onOpenPaletForm dengan localId palet
        composeTestRule.onNodeWithTag("papan_detail_edit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(1L, openedEditId)
        assertEquals(false, savedCalled)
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

    @Test
    fun databaseHelpers_cancelledJob_propagatesCancellationWithoutSwallowing() = runBlocking {
        var caughtCancellation = false
        val job = launch {
            try {
                delay(50)
                DatabaseHelpers.selQry(context, db.sessionDao(), "produksi", "select 1")
            } catch (_: CancellationException) {
                caughtCancellation = true
            }
        }
        delay(10)
        job.cancel()
        job.join()
        assertTrue(caughtCancellation)
    }

    @Test
    fun dashboardScreen_showsSingleInputTeliKayuAndOvenKayu_navigatesProperly() {
        var openedTeli = false
        var openedOven = false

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
                    onOpenPenerimaan = { _, _ -> },
                    onOpenTeli = { openedTeli = true },
                    onOpenPapanList = {},
                    onOpenOvenList = { openedOven = true },
                    onOpenSettings = {},
                    onOpenAiChat = {},
                    onOpenAiImageStudio = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("btn_teli_bayur").assertDoesNotExist()
        composeTestRule.onNodeWithTag("btn_teli_mahoni").assertDoesNotExist()
        composeTestRule.onNodeWithTag("btn_teli_jati").assertDoesNotExist()

        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("btn_teli_kayu"))
        composeTestRule.onNodeWithTag("btn_teli_kayu").assertIsDisplayed().performClick()
        assertTrue(openedTeli)

        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("btn_oven_kayu"))
        composeTestRule.onNodeWithTag("btn_oven_kayu").assertIsDisplayed().performClick()
        assertTrue(openedOven)
    }

    @Test
    fun ovenDao_replaceInRange_storesMastersAndDetails() = runBlocking {
        val dao = db.ovenDao()
        val master = OvenMasterEntity(
            idOven = 42L,
            tgl = "2026-11-20",
            hariRaw = "Jumat, 20/11\r 2026 Week 47",
            hariLabel = "Jumat, 20/11 2026 Week 47",
            weekNumber = 47,
            nota = "OV-11",
            admin = "Suyono",
            ket = "OVEN OV-11 Suyono",
            uNota = "OVEN0000000042",
            detailNota = "⬇️ Kode Palet P210 2Pcs 0.350 m3",
            uItem = 6.2,
            jml = 2.0,
            cbm = 0.350,
            aKey = "1001Bayur",
            tbsh = 4,
            hargaTotal = 750_000.0
        )
        val details = listOf(
            OvenDetailEntity(
                ovenLocalId = 0L,
                idOven = 42L,
                idPalet = 210L,
                kode = "P210",
                kodePapan = "1P210",
                detailNota = "⬇️ Kode Palet P210 2Pcs 0.350 m3",
                aKey = "1001Bayur",
                tValue = 6.2,
                la = 35.0,
                lb = 34.0,
                ta = 6.2,
                tb = 6.2,
                volum = 0.175,
                sttp = "OK",
                kayu = "Bayur",
                harga = 375_000.0,
                ukuran = "250×35×6.2"
            )
        )

        dao.replaceInRange("2026-11-01", "2026-11-30", listOf(master to details))

        val storedMasters = dao.observeMastersInRange("2026-11-01", "2026-11-30").first()
        val storedDetails = dao.observeAllDetails().first()
        assertEquals(1, storedMasters.size)
        assertEquals("OV-11", storedMasters.first().nota)
        assertEquals(1, storedDetails.size)
        assertEquals("1P210", storedDetails.first().kodePapan)
    }

    @Test
    fun ovenListScreen_rendersMasterDetailWithoutFilterTabsAndOpensDialog() {
        val period = SepekanPeriodEntity("November 2026", "2026-11-01", "2026-11-30", 0)
        val master = OvenMasterEntity(
            localId = 1L,
            idOven = 42L,
            tgl = "2026-11-20",
            hariLabel = "Jumat, 20/11 2026 Week 47",
            weekNumber = 47,
            nota = "OV-11",
            admin = "Suyono",
            ket = "OVEN OV-11 Suyono",
            uNota = "OVEN0000000042",
            detailNota = "⬇️ Kode Palet P210 1Pcs 0.175 m3",
            jml = 1.0,
            cbm = 0.175,
            hargaTotal = 375_000.0
        )
        val detail = OvenDetailEntity(
            localId = 1L,
            ovenLocalId = 1L,
            idOven = 42L,
            idPalet = 210L,
            kode = "P210",
            kodePapan = "1P210",
            detailNota = "⬇️ Kode Palet P210 1Pcs 0.175 m3",
            volum = 0.175,
            kayu = "Bayur",
            harga = 375_000.0,
            ukuran = "250×35×6.2"
        )

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                OvenListScreen(
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    ovenItems = listOf(OvenWithDetails(master, listOf(detail))),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // Pastikan tidak ada filter tab Kayu Bayur / Kayu Jati / Kayu Lain - Lain
        composeTestRule.onNodeWithTag("kayu_filter_bayur").assertDoesNotExist()
        composeTestRule.onNodeWithTag("kayu_filter_jati").assertDoesNotExist()
        composeTestRule.onNodeWithTag("kayu_filter_lain").assertDoesNotExist()

        composeTestRule.onNodeWithText("DAFTAR OVEN KAYU BULAN NOVEMBER 2026").assertIsDisplayed()
        composeTestRule.onNodeWithTag("has_oven_grid").performScrollToNode(hasTestTag("oven_card_42"))
        composeTestRule.onNodeWithTag("oven_card_42").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("oven_detail_close_button").assertIsDisplayed().performClick()
    }

    @Test
    fun dashboardScreen_connectionButtonBesideMasuk_requiresTestSuccessBeforeConnect() {
        var testState by mutableStateOf<ConnectionTestUiState>(ConnectionTestUiState.Idle)
        var savedHost = ""
        var savedPort = ""
        var savedUseCustom = false
        var shouldSimulateSuccess = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                DashboardScreen(
                    session = ActiveUserSession(isLoggedIn = false),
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
                    onOpenTeli = {},
                    onOpenSettings = {},
                    onOpenAiChat = {},
                    onOpenAiImageStudio = {},
                    config = SessionAndConfigEntity(
                        useCustomServer = false,
                        customServerHost = "192.168.0.52",
                        customServerPort = 3307
                    ),
                    connectionTestState = testState,
                    onTestServerConnection = { host, portText, useCustom ->
                        testState = if (shouldSimulateSuccess) {
                            ConnectionTestUiState.Success(
                                message = "Koneksi Berhasil",
                                detail = "Terhubung ke $host:$portText",
                                host = host,
                                port = portText.toInt(),
                                useCustomServer = useCustom
                            )
                        } else {
                            ConnectionTestUiState.Error(
                                message = "Koneksi Gagal",
                                detail = "Timeout"
                            )
                        }
                    },
                    onConnectServer = { host, portText, useCustom, onSuccess ->
                        savedHost = host
                        savedPort = portText
                        savedUseCustom = useCustom
                        onSuccess()
                    },
                    onResetConnectionTest = {
                        testState = ConnectionTestUiState.Idle
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        // Button Masuk dan button Koneksi keduanya tampil berdampingan saat belum login
        composeTestRule.onNodeWithTag("login_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("connection_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Awalnya Connect harus nonaktif sampai Test berhasil
        composeTestRule.onNodeWithTag("connection_connect_button").assertIsNotEnabled()

        // Pilih mode Lokal PC -> otomatis mengisi 192.168.0.52 dan 3307
        composeTestRule.onNodeWithTag("connection_mode_local").performClick()
        composeTestRule.onNodeWithTag("connection_ip_input").assertTextContains("192.168.0.52")
        composeTestRule.onNodeWithTag("connection_port_input").assertTextContains("3307")

        // Tes gagal -> tampil "Koneksi Gagal" dan Connect tetap nonaktif
        shouldSimulateSuccess = false
        composeTestRule.onNodeWithTag("connection_test_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("connection_test_status").performScrollTo().assertIsDisplayed().assertTextContains("Koneksi Gagal", substring = true)
        composeTestRule.onNodeWithTag("connection_connect_button").assertIsNotEnabled()

        // Ubah IP dan tes berhasil -> tampil "Koneksi Berhasil" dan Connect aktif
        composeTestRule.onNodeWithTag("connection_ip_input").performScrollTo().performTextReplacement("192.168.0.99")
        composeTestRule.onNodeWithTag("connection_port_input").performScrollTo().performTextReplacement("3307")
        shouldSimulateSuccess = true
        composeTestRule.onNodeWithTag("connection_test_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("connection_test_status").performScrollTo().assertIsDisplayed().assertTextContains("Koneksi Berhasil", substring = true)
        composeTestRule.onNodeWithTag("connection_connect_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals("192.168.0.99", savedHost)
        assertEquals("3307", savedPort)
        assertTrue(savedUseCustom)
    }

    @Test
    fun sessionDaoAndDatabaseHelpers_persistCustomLocalServerAndSkipWanKnock() = runBlocking {
        val dao = db.sessionDao()
        dao.upsertConfig(
            SessionAndConfigEntity(
                useCustomServer = true,
                customServerHost = "192.168.0.52",
                customServerPort = 3307
            )
        )
        val loaded = dao.getConfig()!!
        assertTrue(loaded.useCustomServer)
        assertEquals("192.168.0.52", loaded.customServerHost)
        assertEquals(3307, loaded.customServerPort)

        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = loaded.useCustomServer,
            customHost = loaded.customServerHost,
            customPort = loaded.customServerPort
        )
        assertFalse(DatabaseHelpers.performWanPortKnocking())

        // Pulihkan mode default online agar tidak memengaruhi test lain
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = false,
            customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
            customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        )
    }

    @Test
    fun dashboardScreen_discoverLocalServer_autoFillsIpAndEnablesConnect() {
        var testState by mutableStateOf<ConnectionTestUiState>(ConnectionTestUiState.Idle)
        var connectedHost = ""
        var connectedPort = ""

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                DashboardScreen(
                    session = ActiveUserSession(isLoggedIn = false),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(),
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
                    onOpenTeli = {},
                    onOpenSettings = {},
                    onOpenAiChat = {},
                    onOpenAiImageStudio = {},
                    config = SessionAndConfigEntity(
                        useCustomServer = true,
                        customServerHost = "192.168.0.52",
                        customServerPort = 3307
                    ),
                    connectionTestState = testState,
                    onDiscoverLocalServer = { _, _ ->
                        testState = ConnectionTestUiState.Success(
                            message = "Koneksi Berhasil",
                            detail = "Server MySQL lokal ditemukan di 10.0.2.2:3307",
                            host = "10.0.2.2",
                            port = 3307,
                            useCustomServer = true
                        )
                    },
                    onConnectServer = { host, portText, _, onSuccess ->
                        connectedHost = host
                        connectedPort = portText
                        onSuccess()
                    },
                    onResetConnectionTest = {
                        testState = ConnectionTestUiState.Idle
                    }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("connection_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("connection_discover_button").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("connection_ip_input").performScrollTo().assertTextContains("10.0.2.2")
        composeTestRule.onNodeWithTag("connection_port_input").performScrollTo().assertTextContains("3307")
        composeTestRule.onNodeWithTag("connection_connect_button").assertIsEnabled().performClick()
        composeTestRule.waitForIdle()

        assertEquals("10.0.2.2", connectedHost)
        assertEquals("3307", connectedPort)
    }

    @Test
    fun databaseHelpers_resolveServerConfig_syncsFromSessionDaoWhenInMemoryStale() = runBlocking {
        val dao = db.sessionDao()
        dao.upsertConfig(
            SessionAndConfigEntity(
                useCustomServer = true,
                customServerHost = "192.168.0.52",
                customServerPort = 3307
            )
        )

        // Simulasikan state in-memory masih default Online (belum tersinkron)
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = false,
            customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
            customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        )

        // Pemanggilan berbasis sessionDao harus otomatis menyinkronkan ke Mode Lokal PC dari Room
        val renewalMs = DatabaseHelpers.millisUntilNextWanRenewal(dao)
        assertEquals(DatabaseHelpers.KNOCK_RENEWAL_THRESHOLD_MS, renewalMs)
        val synced = DatabaseHelpers.getActiveServerConfig()
        assertTrue(synced.useCustomServer)
        assertEquals("192.168.0.52", synced.customHost)
        assertEquals(3307, synced.customPort)

        // Pulihkan mode default online agar tidak memengaruhi test lain
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = false,
            customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
            customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        )
    }

    @Test
    fun authRepository_mlebuPasswordQueries_switchBetweenOnlineAndLocalMysql8() {
        val repo = AuthAndSettingsRepository(context, db.sessionDao())

        // Server Online (MySQL 5): tetap memakai password(?)
        assertEquals(
            "select user_id, user_name from login_app.mlebu where (user_name=? or user_id=?) and passwd=password(?) limit 1",
            repo.buildMlebuLoginSql(isLocalServer = false)
        )
        assertEquals(
            "select user_id from login_app.mlebu where user_id=? and user_name=? and passwd=password(?) limit 1",
            repo.buildMlebuVerifyPasswordSql(isLocalServer = false)
        )
        assertEquals(
            "update login_app.mlebu set passwd=password(?) where user_id=? and user_name=? and passwd=password(?)",
            repo.buildMlebuUpdatePasswordSql(isLocalServer = false)
        )

        // Lokal PC (MySQL 8): memakai concat('*', upper(sha1(unhex(sha1(?)))))
        assertEquals(
            "select user_id, user_name from login_app.mlebu where (user_name=? or user_id=?) and passwd=concat('*', upper(sha1(unhex(sha1(?))))) limit 1",
            repo.buildMlebuLoginSql(isLocalServer = true)
        )
        assertEquals(
            "select user_id from login_app.mlebu where user_id=? and user_name=? and passwd=concat('*', upper(sha1(unhex(sha1(?))))) limit 1",
            repo.buildMlebuVerifyPasswordSql(isLocalServer = true)
        )
        assertEquals(
            "update login_app.mlebu set passwd=concat('*', upper(sha1(unhex(sha1(?))))) where user_id=? and user_name=? and passwd=concat('*', upper(sha1(unhex(sha1(?)))))",
            repo.buildMlebuUpdatePasswordSql(isLocalServer = true)
        )
    }

    @Test
    fun authRepository_loginDirectMySql_surfacesLocalServerErrorInsteadOfOnlineMessage() = runBlocking {
        val dao = db.sessionDao()
        dao.upsertConfig(
            SessionAndConfigEntity(
                useCustomServer = true,
                customServerHost = "127.0.0.1",
                customServerPort = 33999
            )
        )
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = false,
            customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
            customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        )

        val repo = AuthAndSettingsRepository(context, dao)
        val result = repo.loginDirectMySql("afid", "12345")
        assertTrue(result.isFailure)
        val errMsg = result.exceptionOrNull()?.message.orEmpty()
        assertFalse(errMsg.contains("server perusahaan", ignoreCase = true))
        assertTrue(
            "Error harus menyebut server lokal atau status jaringan, dapat: $errMsg",
            errMsg.contains("127.0.0.1:33999") || errMsg.contains("offline", ignoreCase = true) || errMsg.contains("tidak terhubung", ignoreCase = true)
        )

        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = false,
            customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
            customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        )
    }

    @Test
    fun databaseHelpers_shouldUseWanKnockingForTest_triggersOnOnlineEvenWhenCurrentlyLocal() {
        // Simulasikan saat ini aplikasi masih berada di Mode Lokal PC, lalu user pilih tab Server Online & klik Test
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "192.168.0.52",
            customPort = 3307
        )

        assertTrue(
            DatabaseHelpers.shouldUseWanKnockingForTest(
                host = DatabaseHelpers.ONLINE_WAN_HOST,
                useCustomServer = false
            )
        )
        assertFalse(
            DatabaseHelpers.shouldUseWanKnockingForTest(
                host = "192.168.0.52",
                useCustomServer = true
            )
        )
        assertFalse(
            DatabaseHelpers.shouldUseWanKnockingForTest(
                host = "192.168.0.1",
                useCustomServer = false
            )
        )

        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = false,
            customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
            customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
        )
    }

    @Test
    fun teliFormScreen_masterKayuComboBox_locksBayurJati_andSwitchesLainOptionsWithSingleButton() {
        var activeFilter by mutableStateOf(TimberKayuFilter.BAYUR)
        var selectedKayu by mutableStateOf("Bayur")

        composeTestRule.setContent {
            val prefix = com.example.helpers.AppHelpers.notaPrefixForKayu(selectedKayu)
            val uiState = TeliFormUiState(
                kayuFilter = activeFilter,
                selectedMasterKayu = selectedKayu,
                defaultKayu = selectedKayu,
                nota = KayuMasukEntity(
                    kodeNota = "${prefix}26495-0239",
                    tgl = "2026-12-10",
                    weekNumber = 50,
                    hariLabel = "10/12 Kamis",
                    wulanLabel = "Desember 2026",
                    idSup = 1L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = "KARANG ANYAR",
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            KayuKaranganyarTheme {
                TeliFormContent(
                    uiState = uiState,
                    session = ActiveUserSession(isLoggedIn = true, nama = "Fico", nik = "001", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Lokal PC"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenSupplierPicker = {},
                    onSelectMasterKayu = { selectedKayu = it },
                    onUpdateHeaderFields = { _, _, _, _ -> },
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeleteNota = {},
                    onAddLogItem = { _, _, _, _, _ -> },
                    onRemoveLogItem = {},
                    onLookupPrice = { _, _ -> 0.0 },
                    onSearchSuppliers = {},
                    onLoadMoreSuppliers = {},
                    onRefreshSuppliers = {},
                    onSelectSupplier = {},
                    onClearMessage = {}
                )
            }
        }

        // 1. Tab Kayu Bayur -> default Bayur, locked (enabled = false), 1 tombol tambah Bayur
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("master_kode_nota_text").assertTextContains("TB26495-0239")
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("master_kayu_combobox"))
        composeTestRule.onNodeWithTag("master_kayu_combobox")
            .assertIsDisplayed()
            .assertTextContains("Bayur")
            .assertIsNotEnabled()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button")
            .assertIsDisplayed()
            .assertTextContains("Tambah Kayu Bayur")
        composeTestRule.onNodeWithTag("add_bayur_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_mahoni_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_jati_button").assertDoesNotExist()

        // 2. Tab Kayu Jati -> default Jati, locked (enabled = false), 1 tombol tambah Jati
        activeFilter = TimberKayuFilter.JATI
        selectedKayu = "Jati"
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("master_kode_nota_text"))
        composeTestRule.onNodeWithTag("master_kode_nota_text").assertTextContains("TJ26495-0239")
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("master_kayu_combobox"))
        composeTestRule.onNodeWithTag("master_kayu_combobox")
            .assertTextContains("Jati")
            .assertIsNotEnabled()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button")
            .assertTextContains("Tambah Kayu Jati")

        // 3. Tab Kayu Lain - Lain -> default Galaran, enabled, dropdown berisi Galaran/Mahoni/Standart
        activeFilter = TimberKayuFilter.LAIN
        selectedKayu = "Galaran"
        composeTestRule.waitForIdle()
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("master_kode_nota_text"))
        composeTestRule.onNodeWithTag("master_kode_nota_text").assertTextContains("TG26495-0239")
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("master_kayu_combobox"))
        composeTestRule.onNodeWithTag("master_kayu_combobox")
            .assertTextContains("Galaran")
            .assertIsEnabled()
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("master_kayu_option_galaran").assertIsDisplayed()
        composeTestRule.onNodeWithTag("master_kayu_option_mahoni").assertIsDisplayed()
        composeTestRule.onNodeWithTag("master_kayu_option_standart").assertIsDisplayed()

        // Pilih Mahoni -> kode nota berganti TM26495-0239 dan tombol bawah mengikuti Mahoni
        composeTestRule.onNodeWithTag("master_kayu_option_mahoni").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("master_kayu_combobox").assertTextContains("Mahoni")
        composeTestRule.onNodeWithTag("master_kode_nota_text").assertTextContains("TM26495-0239")
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button")
            .assertTextContains("Tambah Kayu Mahoni")
            .performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Tipe Log (A2 – A10)").assertIsDisplayed()
        composeTestRule.onNodeWithText("Tambah Log").assertIsDisplayed()
    }

    @Test
    fun serverSwitch_clearCachedServerData_removesAllSyncedCachesAndPreservesLocalDrafts() = runBlocking {
        val repo = AppRepository(
            context = context,
            sessionDao = db.sessionDao(),
            supplierDao = db.supplierDao(),
            timberDao = db.timberDao(),
            penerimaanDao = db.penerimaanDao(),
            penjualanDao = db.penjualanDao(),
            galaranDao = db.galaranDao(),
            papanDao = db.papanDao(),
            mdfTebalDao = db.mdfTebalDao(),
            ovenDao = db.ovenDao()
        )

        db.sessionDao().upsertConfig(
            SessionAndConfigEntity(
                useCustomServer = true,
                customServerHost = "192.168.0.52",
                customServerPort = 3307
            )
        )
        db.supplierDao().replaceAllPeriods(
            listOf(SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0))
        )
        db.supplierDao().replaceAllSuppliers(
            listOf(SupplierEntity(495L, "Rizka", "495", "KECAPI", "Jepara", 0))
        )
        db.mdfTebalDao().replaceAll(listOf(MdfTebalEntity(1L, "MDF 9mm", 9.0, 75000.0)))

        val syncedNotaId = db.timberDao().insertNota(
            KayuMasukEntity(
                serverId = 100L, kodeNota = "TB26495-0001", tgl = "2026-12-10",
                weekNumber = 50, hariLabel = "10/12 Kamis", wulanLabel = "Desember 2026",
                idSup = 495L, namaSup = "Rizka", kodeSup3Digit = "495",
                lokasi = "KECAPI", gudang = "KARANG ANYAR", asal = "Jepara",
                adminTeli = "Fico", jmlPcs = 1, totalCbm = 0.25, totalRp = 250000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        db.timberDao().insertLogs(
            listOf(
                KayuLogEntity(
                    serverId = 200L, notaLocalId = syncedNotaId, idMasukServer = 100L,
                    kodeLog = "Y0001", nomerBarcode = "Y0001", kayu = "Bayur", tipeLog = "A2",
                    panjang = 200.0, diameter = 28.0, cbmLog = 0.25, rpBeli = 250000.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )
        val draftNotaId = db.timberDao().insertNota(
            KayuMasukEntity(
                kodeNota = "TB26495-0002", tgl = "2026-12-10",
                weekNumber = 50, hariLabel = "10/12 Kamis", wulanLabel = "Desember 2026",
                idSup = 495L, namaSup = "Rizka", kodeSup3Digit = "495",
                lokasi = "KECAPI", gudang = "KARANG ANYAR", asal = "Jepara",
                adminTeli = "Fico", syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        db.timberDao().insertLogs(
            listOf(
                KayuLogEntity(
                    notaLocalId = draftNotaId, kodeLog = "Y0002", nomerBarcode = "Y0002",
                    kayu = "Bayur", tipeLog = "A2", panjang = 200.0, diameter = 26.0,
                    cbmLog = 0.12, rpBeli = 120000.0, syncStatus = SyncStatus.LOCAL_DRAFT
                )
            )
        )

        val syncedMdfId = db.penerimaanDao().upsert(
            PenerimaanEntity(
                serverId = 10L, jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
                kodeDokumen = "MDF26495-001", tanggal = "2026-12-10",
                supplierAtauBagian = "Rizka", spesifikasi = "10 MDF-9", jumlah = 10.0,
                satuan = "Lembar", nilaiRp = 750000.0, syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        db.penerimaanDao().insertDetails(
            listOf(
                PenerimaanDetailEntity(
                    penerimaanLocalId = syncedMdfId, namaBarang = "MDF 9mm", qty = 10.0,
                    satuan = "Lembar", harga = 75000.0, subtotal = 750000.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )
        db.penerimaanDao().upsert(
            PenerimaanEntity(
                jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
                kodeDokumen = "MDF26495-002", tanggal = "2026-12-10",
                supplierAtauBagian = "Rizka", spesifikasi = "5 MDF-9", jumlah = 5.0,
                satuan = "Lembar", nilaiRp = 375000.0, syncStatus = SyncStatus.READY_TO_SYNC
            )
        )

        db.penjualanDao().upsertAll(
            listOf(
                PenjualanEntity(
                    serverId = 55L, jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "JLK-1", tanggal = "2026-12-10", pembeli = "Buyer Lama",
                    spesifikasi = "Bayur", jumlah = 1.0, satuan = "m³", nilaiRp = 1000000.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                ),
                PenjualanEntity(
                    jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "JLK-DRAFT", tanggal = "2026-12-10", pembeli = "Buyer Draft",
                    spesifikasi = "Jati", jumlah = 2.0, satuan = "m³", nilaiRp = 2000000.0,
                    syncStatus = SyncStatus.LOCAL_DRAFT
                )
            )
        )

        val syncedGalId = db.galaranDao().insertPalet(
            GalaranPaletEntity(
                serverId = 71L, kodePalet = "G001", tglPalet = "2026-12-10",
                admin = "Fico", jmlPcs = 1, totalCbm = 0.05, syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        db.galaranDao().insertItems(
            listOf(
                GalaranItemEntity(
                    serverId = 701L, paletLocalId = syncedGalId, idPaletServer = 71L,
                    kodePapan = "G0011", cbm = 0.05, syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )
        db.galaranDao().insertPalet(
            GalaranPaletEntity(
                kodePalet = "G002", tglPalet = "2026-12-10", admin = "Fico",
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )

        val syncedPapId = db.papanDao().insertPalet(
            PapanPaletEntity(
                serverId = 81L, papanType = PapanSubType.BASAH.key, kode = "P001",
                tglFilter = "2026-12-10", tglDisplay = "2026-12-10",
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        db.papanDao().insertItems(
            listOf(
                PapanItemEntity(
                    serverId = 801L, paletLocalId = syncedPapId, idDetailServer = 81L,
                    kodePapan = "P0011", cbm = 0.08, syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )
        db.papanDao().insertPalet(
            PapanPaletEntity(
                papanType = PapanSubType.BASAH.key, kode = "P002",
                tglFilter = "2026-12-10", tglDisplay = "2026-12-10",
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )

        val ovenId = db.ovenDao().insertMaster(
            OvenMasterEntity(idOven = 91L, tgl = "2026-12-10", nota = "OVEN-91")
        )
        db.ovenDao().insertDetails(
            listOf(OvenDetailEntity(ovenLocalId = ovenId, idOven = 91L, kodePapan = "OV1"))
        )

        // Eksekusi pembersihan cache server sebelum mengunduh ulang dari server tujuan baru
        repo.clearCachedServerData(db)

        // Semua data referensi & hasil unduhan server lama harus terhapus bersih
        assertTrue(db.supplierDao().getPeriods().isEmpty())
        assertTrue(db.supplierDao().getSuppliersPaged(50, 0).isEmpty())
        assertTrue(db.mdfTebalDao().getAll().isEmpty())
        assertTrue(db.ovenDao().observeMastersInRange("2026-12-01", "2026-12-31").first().isEmpty())
        assertTrue(db.ovenDao().observeAllDetails().first().isEmpty())

        val remainingNotas = db.timberDao().getNotasInRange("", "")
        assertEquals(1, remainingNotas.size)
        assertEquals("TB26495-0002", remainingNotas.first().kodeNota)
        assertEquals(1, db.timberDao().observeAllLogs().first().size)

        val remainingMdf = db.penerimaanDao().observeByJenis(PenerimaanJenis.MDF_MASUK.key).first()
        assertEquals(1, remainingMdf.size)
        assertEquals("MDF26495-002", remainingMdf.first().kodeDokumen)
        assertTrue(db.penerimaanDao().observeAllDetails().first().isEmpty())

        val remainingJual = db.penjualanDao().observeByJenis(PenjualanJenis.KAYU.key).first()
        assertEquals(1, remainingJual.size)
        assertEquals("JLK-DRAFT", remainingJual.first().kodeDokumen)

        val remainingGal = db.galaranDao().observePaletsInRange("", "").first()
        assertEquals(1, remainingGal.size)
        assertEquals("G002", remainingGal.first().kodePalet)
        assertTrue(db.galaranDao().observeAllItems().first().isEmpty())

        val remainingPap = db.papanDao().observePaletsInRange(PapanSubType.BASAH.key, "", "").first()
        assertEquals(1, remainingPap.size)
        assertEquals("P002", remainingPap.first().kode)
        assertTrue(db.papanDao().observeAllItems().first().isEmpty())

        // Pengaturan server koneksi tetap tersimpan
        val cfg = db.sessionDao().getConfig()!!
        assertTrue(cfg.useCustomServer)
        assertEquals("192.168.0.52", cfg.customServerHost)
    }

    @Test
    fun daoRangeReplacement_replacesOldServerPeriodsAndModuleRowsInsteadOfAccumulating() = runBlocking {
        // 1. Periode dari Server A diganti penuh oleh periode dari Server B
        db.supplierDao().replaceAllPeriods(
            listOf(
                SepekanPeriodEntity("November 2026", "2026-11-01", "2026-11-30", 0),
                SepekanPeriodEntity("Oktober 2026", "2026-10-01", "2026-10-31", 1)
            )
        )
        db.supplierDao().replaceAllPeriods(
            listOf(SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0))
        )
        val periods = db.supplierDao().getPeriods()
        assertEquals(1, periods.size)
        assertEquals("Desember 2026", periods.first().wulan)

        // 2. Penjualan & Galaran SYNCED_LOCKED pada rentang periode terganti (tidak menumpuk)
        db.penjualanDao().replaceSyncedInRange(
            jenisPenjualan = PenjualanJenis.KAYU.key,
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            items = listOf(
                PenjualanEntity(
                    serverId = 1L, jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "JL-OLD-1", tanggal = "2026-12-05", pembeli = "A",
                    spesifikasi = "Bayur", jumlah = 1.0, satuan = "m³", nilaiRp = 100.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                ),
                PenjualanEntity(
                    serverId = 2L, jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "JL-OLD-2", tanggal = "2026-12-06", pembeli = "B",
                    spesifikasi = "Jati", jumlah = 2.0, satuan = "m³", nilaiRp = 200.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )
        db.penjualanDao().replaceSyncedInRange(
            jenisPenjualan = PenjualanJenis.KAYU.key,
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            items = listOf(
                PenjualanEntity(
                    serverId = 9L, jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "JL-NEW-1", tanggal = "2026-12-08", pembeli = "C",
                    spesifikasi = "Mahoni", jumlah = 3.0, satuan = "m³", nilaiRp = 300.0,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            )
        )
        val penjualanRows = db.penjualanDao().observeByJenisInRange(
            PenjualanJenis.KAYU.key, "2026-12-01", "2026-12-31"
        ).first()
        assertEquals(1, penjualanRows.size)
        assertEquals("JL-NEW-1", penjualanRows.first().kodeDokumen)

        db.galaranDao().replaceSyncedPaletsInRange(
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            entries = listOf(
                GalaranPaletEntity(
                    serverId = 10L, kodePalet = "G-OLD", tglPalet = "2026-12-05",
                    syncStatus = SyncStatus.SYNCED_LOCKED
                ) to listOf(
                    GalaranItemEntity(
                        serverId = 101L, paletLocalId = 0L, kodePapan = "G-OLD1",
                        syncStatus = SyncStatus.SYNCED_LOCKED
                    )
                )
            )
        )
        db.galaranDao().replaceSyncedPaletsInRange(
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            entries = emptyList()
        )
        assertTrue(db.galaranDao().observePaletsInRange("2026-12-01", "2026-12-31").first().isEmpty())
    }

    @Test
    fun kayuLogComputedDefaults_fcodeKodeAndKeterangan_matchSpecification() {
        assertEquals("2600123", AppHelpers.buildKayuLogFcode("0002600123"))
        assertEquals("2600000000018", AppHelpers.buildKayuLogFcode("2600000000018"))
        assertEquals("", AppHelpers.buildKayuLogFcode("0000"))

        // fcode dari LEFT OUTER JOIN produksi.papat (papat.id = kayu_log.id)
        assertEquals(
            "789",
            AppHelpers.resolveKayuLogFcode(
                papatNomer = "000789",
                fallbackBarcode = "0026000000018",
                detailId = 4921L,
                isColumnNullable = true
            )
        )
        assertEquals(
            null,
            AppHelpers.resolveKayuLogFcode(
                papatNomer = null,
                fallbackBarcode = "0026000000018",
                detailId = 4921L,
                isColumnNullable = true
            )
        )
        assertEquals(
            "26000000018",
            AppHelpers.resolveKayuLogFcode(
                papatNomer = null,
                fallbackBarcode = "0026000000018",
                detailId = 4921L,
                isColumnNullable = false
            )
        )

        assertEquals("KB/4921", AppHelpers.buildKayuLogKode(4921L))
        assertEquals("2500000000010", AppHelpers.buildKayuLogNomer(1L))
        assertEquals("2500000049210", AppHelpers.buildKayuLogNomer(4921L))
        assertEquals("2512345678900", AppHelpers.buildKayuLogNomer(1234567890L))

        val ketGalaran = AppHelpers.buildKayuLogKeterangan(
            namaSupplier = "Barokah (SUPA'AT) 095",
            gudang = "GALARAN",
            lokasi = "KARANG ANYAR"
        )
        assertEquals(
            "Fungsi: Barokah (SUPA'AT) 095\n" +
                "Disimpan: KARANG ANYAR\n" +
                "Dibongkar: KARANG ANYAR\n" +
                "Beli dari: Barokah (SUPA'AT) 095",
            ketGalaran
        )

        val ketKarangAnyar = AppHelpers.buildKayuLogKeterangan(
            namaSupplier = "Barokah (SUPA'AT) 095",
            gudang = "KARANG ANYAR",
            lokasi = "KARANG ANYAR"
        )
        assertEquals(ketGalaran, ketKarangAnyar)

        val ketKecapi = AppHelpers.buildKayuLogKeterangan(
            namaSupplier = "Rizka 495",
            gudang = "KECAPI",
            lokasi = "Jepara"
        )
        assertEquals(
            "Fungsi: Rizka 495\n" +
                "Disimpan: KECAPI\n" +
                "Dibongkar: Jepara\n" +
                "Beli dari: Rizka 495",
            ketKecapi
        )
    }

    @Test
    fun saveLocalNota_populatesKayuLogDefaultsAndTriggersMasterTotalsFromDetails() = runBlocking {
        val repo = AppRepository(
            context = context,
            sessionDao = db.sessionDao(),
            supplierDao = db.supplierDao(),
            timberDao = db.timberDao(),
            penerimaanDao = db.penerimaanDao(),
            penjualanDao = db.penjualanDao(),
            galaranDao = db.galaranDao(),
            papanDao = db.papanDao(),
            mdfTebalDao = db.mdfTebalDao()
        )

        val master = KayuMasukEntity(
            kodeNota = "TB26095-0169",
            tgl = "2026-12-14",
            weekNumber = 51,
            hariLabel = "14/12 Senin",
            wulanLabel = "Desember 2026",
            idSup = 95L,
            namaSup = "Barokah (SUPA'AT) 095",
            kodeSup3Digit = "095",
            lokasi = "KARANG ANYAR",
            gudang = "KARANG ANYAR",
            asal = "Jepara",
            adminTeli = "Fico",
            jmlPcs = 999, // Sengaja diisi salah untuk menguji trigger recalculate dari kayu_log
            totalCbm = 99.0,
            totalRp = 0.0
        )
        val logs = listOf(
            KayuLogEntity(
                notaLocalId = 0L,
                kodeLog = "Y5930",
                nomerBarcode = "0026000000018",
                kayu = "Bayur",
                tipeLog = "A3",
                panjang = 2.6,
                diameter = 24.0,
                cbmLog = 0.001,
                rpBeli = 500_000.0
            ),
            KayuLogEntity(
                notaLocalId = 0L,
                kodeLog = "Y5932",
                nomerBarcode = "0260000000025",
                kayu = "Bayur",
                tipeLog = "A4",
                panjang = 2.6,
                diameter = 24.0,
                cbmLog = 0.001,
                rpBeli = 550_000.0
            ),
            KayuLogEntity(
                notaLocalId = 0L,
                kodeLog = "Y5935",
                nomerBarcode = "2600000000032",
                kayu = "Bayur",
                tipeLog = "A5",
                panjang = 2.6,
                diameter = 24.0,
                cbmLog = 0.001,
                rpBeli = 584_000.0
            )
        )

        val savedMaster = repo.saveLocalNota(master, logs).getOrThrow()
        assertEquals(3, savedMaster.jmlPcs)
        assertEquals(0.003, savedMaster.totalCbm, 0.0001)
        assertEquals(1_634_000.0, savedMaster.totalRp, 0.1)
        assertEquals(SyncStatus.READY_TO_SYNC, savedMaster.syncStatus)

        val persisted = repo.getNotaWithLogs(savedMaster.localId)!!
        assertEquals(3, persisted.logs.size)
        val expectedKet =
            "Fungsi: Barokah (SUPA'AT) 095\n" +
                "Disimpan: KARANG ANYAR\n" +
                "Dibongkar: KARANG ANYAR\n" +
                "Beli dari: Barokah (SUPA'AT) 095"
        persisted.logs.forEach { log ->
            assertEquals(log.localId.toString(), log.uidMatitem)
            assertEquals("KB/${log.localId}", log.kode)
            assertEquals(AppHelpers.buildKayuLogNomer(log.localId), log.nomerBarcode)
            assertFalse(log.fcode.startsWith("0"))
            assertEquals(expectedKet, log.keterangan)
            assertEquals(SyncStatus.READY_TO_SYNC, log.syncStatus)
        }
        assertEquals("26000000018", persisted.logs[0].fcode)
        assertEquals("260000000025", persisted.logs[1].fcode)
        assertEquals("2600000000032", persisted.logs[2].fcode)

        // Simulasikan penambahan 1 detail baru -> master jmlPcs dan totalCbm ikut terupdate seperti trigger
        val extraLog = KayuLogEntity(
            notaLocalId = savedMaster.localId,
            kodeLog = "Y5936",
            nomerBarcode = "0002600000049",
            kayu = "Bayur",
            tipeLog = "A6",
            panjang = 2.6,
            diameter = 30.0,
            cbmLog = 0.120,
            rpBeli = 200_000.0
        )
        val afterAddMaster = repo.saveLocalNota(persisted.nota, persisted.logs + extraLog).getOrThrow()
        assertEquals(4, afterAddMaster.jmlPcs)
        assertEquals(0.123, afterAddMaster.totalCbm, 0.0001)
        assertEquals(1_834_000.0, afterAddMaster.totalRp, 0.1)
    }

    @Test
    fun appDatabase_migration11To12_preservesAndBackfillsExistingLocalNota() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(11) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE kayu_masuk (
                                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                serverId INTEGER,
                                kodeNota TEXT NOT NULL,
                                tgl TEXT NOT NULL,
                                weekNumber INTEGER NOT NULL,
                                hariLabel TEXT NOT NULL,
                                wulanLabel TEXT NOT NULL,
                                idSup INTEGER NOT NULL,
                                namaSup TEXT NOT NULL,
                                kodeSup3Digit TEXT NOT NULL,
                                lokasi TEXT NOT NULL,
                                gudang TEXT NOT NULL,
                                asal TEXT NOT NULL,
                                adminTeli TEXT NOT NULL,
                                jmlPcs INTEGER NOT NULL,
                                totalCbm REAL NOT NULL,
                                totalRp REAL NOT NULL,
                                syncStatus TEXT NOT NULL,
                                lastSyncError TEXT,
                                updatedAtMs INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE kayu_log (
                                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                serverId INTEGER,
                                notaLocalId INTEGER NOT NULL,
                                idMasukServer INTEGER,
                                kodeLog TEXT NOT NULL,
                                nomerBarcode TEXT NOT NULL,
                                kayu TEXT NOT NULL,
                                tipeLog TEXT NOT NULL,
                                panjang REAL NOT NULL,
                                diameter REAL NOT NULL,
                                cbmLog REAL NOT NULL,
                                rpBeli REAL NOT NULL,
                                syncStatus TEXT NOT NULL,
                                FOREIGN KEY(notaLocalId) REFERENCES kayu_masuk(localId) ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO kayu_masuk (
                                localId, serverId, kodeNota, tgl, weekNumber, hariLabel, wulanLabel,
                                idSup, namaSup, kodeSup3Digit, lokasi, gudang, asal, adminTeli,
                                jmlPcs, totalCbm, totalRp, syncStatus, lastSyncError, updatedAtMs
                            ) VALUES (
                                1, NULL, 'TB26095-0169', '2026-12-14', 51, '14/12 Senin', 'Desember 2026',
                                95, 'Barokah (SUPA''AT) 095', '095', 'KARANG ANYAR', 'GALARAN', 'Jepara', 'Fico',
                                0, 0.0, 0.0, 'READY_TO_SYNC', NULL, 1000
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO kayu_log (
                                localId, serverId, notaLocalId, idMasukServer, kodeLog, nomerBarcode,
                                kayu, tipeLog, panjang, diameter, cbmLog, rpBeli, syncStatus
                            ) VALUES (
                                77, NULL, 1, NULL, 'Y5930', '0026000000018',
                                'Bayur', 'A3', 2.6, 24.0, 0.001, 500000.0, 'READY_TO_SYNC'
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use {
            val sqlDb = it.writableDatabase
            AppDatabase.MIGRATION_11_12.migrate(sqlDb)

            sqlDb.query("SELECT uidMatitem, fcode, kode, keterangan FROM kayu_log WHERE localId = 77").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("77", cursor.getString(0))
                assertEquals("26000000018", cursor.getString(1))
                assertEquals("KB/77", cursor.getString(2))
                assertEquals(
                    "Fungsi: Barokah (SUPA'AT) 095\n" +
                        "Disimpan: KARANG ANYAR\n" +
                        "Dibongkar: KARANG ANYAR\n" +
                        "Beli dari: Barokah (SUPA'AT) 095",
                    cursor.getString(3)
                )
            }

            sqlDb.query("SELECT jmlPcs, totalCbm, totalRp FROM kayu_masuk WHERE localId = 1").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(1, cursor.getInt(0))
                assertEquals(0.001, cursor.getDouble(1), 0.0001)
                assertEquals(500000.0, cursor.getDouble(2), 0.1)
            }
        }
    }

    @Test
    fun teliFormScreen_adminTeliComboBox_supportsLoggedInDefaultDropdownAndManualInput() = runBlocking {
        db.timberDao().insertNota(
            KayuMasukEntity(
                kodeNota = "TB26095-0200",
                tgl = "2026-12-10",
                weekNumber = 50,
                hariLabel = "10/12 Kamis",
                wulanLabel = "Desember 2026",
                idSup = 95L,
                namaSup = "Barokah 095",
                kodeSup3Digit = "095",
                lokasi = "KECAPI",
                gudang = "KARANG ANYAR",
                asal = "Jepara",
                adminTeli = "Suyono"
            )
        )
        db.timberDao().insertNota(
            KayuMasukEntity(
                kodeNota = "TB26095-0201",
                tgl = "2026-12-11",
                weekNumber = 50,
                hariLabel = "11/12 Jumat",
                wulanLabel = "Desember 2026",
                idSup = 95L,
                namaSup = "Barokah 095",
                kodeSup3Digit = "095",
                lokasi = "KECAPI",
                gudang = "KARANG ANYAR",
                asal = "Jepara",
                adminTeli = "Khamid"
            )
        )
        val distinctAdmins = db.timberDao().getDistinctAdminTeli()
        assertEquals(listOf("Khamid", "Suyono"), distinctAdmins)

        var currentAdminTeli by mutableStateOf("FICO OKTAPRIYANTO")
        composeTestRule.setContent {
            val uiState = TeliFormUiState(
                kayuFilter = TimberKayuFilter.BAYUR,
                selectedMasterKayu = "Bayur",
                defaultKayu = "Bayur",
                adminTeliOptions = listOf("FICO OKTAPRIYANTO") + distinctAdmins,
                nota = KayuMasukEntity(
                    kodeNota = "TB26095-0245",
                    tgl = "2026-12-15",
                    weekNumber = 51,
                    hariLabel = "15/12 Selasa",
                    wulanLabel = "Desember 2026",
                    idSup = 95L,
                    namaSup = "Barokah 095",
                    kodeSup3Digit = "095",
                    lokasi = "KECAPI",
                    gudang = "KARANG ANYAR",
                    asal = "Jepara",
                    adminTeli = currentAdminTeli
                )
            )
            KayuKaranganyarTheme {
                TeliFormContent(
                    uiState = uiState,
                    session = ActiveUserSession(isLoggedIn = true, nama = "FICO OKTAPRIYANTO", nik = "3467", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Lokal PC"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenSupplierPicker = {},
                    onSelectMasterKayu = {},
                    onUpdateHeaderFields = { _, _, _, _ -> },
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeleteNota = {},
                    onAddLogItem = { _, _, _, _, _ -> },
                    onRemoveLogItem = {},
                    onLookupPrice = { _, _ -> 0.0 },
                    onSearchSuppliers = {},
                    onLoadMoreSuppliers = {},
                    onRefreshSuppliers = {},
                    onSelectSupplier = {},
                    onClearMessage = {},
                    onUpdateAdminTeli = { currentAdminTeli = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("teli_admin_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("FICO OKTAPRIYANTO")

        composeTestRule.onNodeWithTag("teli_admin_dropdown_toggle").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("teli_admin_dropdown_list")
            .performScrollTo()
            .assertIsDisplayed()
        composeTestRule.onNodeWithText("Khamid")
            .performScrollTo()
            .performClick()
        composeTestRule.waitForIdle()
        assertEquals("Khamid", currentAdminTeli)
        composeTestRule.onNodeWithTag("teli_admin_input").assertTextContains("Khamid")

        composeTestRule.onNodeWithTag("teli_admin_input").performTextReplacement("Teli Manual")
        composeTestRule.waitForIdle()
        assertEquals("Teli Manual", currentAdminTeli)
    }

    @Test
    fun teliFormScreen_horizontalGudangJenisKayuAboveAdminAndAddLogDefaultsKodeLog_workCorrectly() {
        var selectedGudang by mutableStateOf("KARANG ANYAR")
        var capturedKodeLog: String? = null
        var capturedPanjang: Double? = null
        var capturedDiameter: Double? = null
        var capturedLogs by mutableStateOf<List<KayuLogEntity>>(emptyList())

        composeTestRule.setContent {
            val uiState = TeliFormUiState(
                kayuFilter = TimberKayuFilter.BAYUR,
                selectedMasterKayu = "Bayur",
                defaultKayu = "Bayur",
                logs = capturedLogs,
                nota = KayuMasukEntity(
                    kodeNota = "TB26495-0245",
                    tgl = "2026-12-15",
                    weekNumber = 51,
                    hariLabel = "15/12 Selasa",
                    wulanLabel = "Desember 2026",
                    idSup = 95L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = selectedGudang,
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            KayuKaranganyarTheme {
                TeliFormContent(
                    uiState = uiState,
                    session = ActiveUserSession(isLoggedIn = true, nama = "Fico", nik = "001", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Lokal PC"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenSupplierPicker = {},
                    onSelectMasterKayu = {},
                    onUpdateHeaderFields = { _, _, g, _ -> if (g != null) selectedGudang = g },
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeleteNota = {},
                    onAddLogItem = { _, _, _, _, _ -> },
                    onLookupNextKodeLog = { "Y7980" },
                    onAddLogItemWithKode = { kayu, kodeLog, tipe, p, d, rp ->
                        capturedKodeLog = kodeLog
                        capturedPanjang = p
                        capturedDiameter = d
                        capturedLogs = capturedLogs + KayuLogEntity(
                            notaLocalId = 0L,
                            kodeLog = kodeLog,
                            nomerBarcode = AppHelpers.buildKayuLogNomer(1L),
                            kayu = kayu,
                            tipeLog = tipe,
                            panjang = p,
                            diameter = d,
                            cbmLog = AppHelpers.calculateCbmLog(p, d),
                            rpBeli = rp
                        )
                    },
                    onRemoveLogItem = {},
                    onLookupPrice = { _, _ -> 0.0 },
                    onSearchSuppliers = {},
                    onLoadMoreSuppliers = {},
                    onRefreshSuppliers = {},
                    onSelectSupplier = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        // 1. Penerima / Gudang mendatar (horizontal sebelah-menyebelah) dan bisa dipilih
        val karangAnyarNode = composeTestRule.onNodeWithTag("gudang_option_karang_anyar")
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsSelected()
        val kecapiNode = composeTestRule.onNodeWithTag("gudang_option_kecapi")
            .performScrollTo()
            .assertIsDisplayed()

        val kaBounds = karangAnyarNode.getUnclippedBoundsInRoot()
        val kecBounds = kecapiNode.getUnclippedBoundsInRoot()
        assertTrue("KECAPI harus di sebelah kanan KARANG ANYAR", kecBounds.left >= kaBounds.right)
        assertTrue("KARANG ANYAR dan KECAPI harus sejajar horizontal", kotlin.math.abs(kaBounds.top.value - kecBounds.top.value) < 4f)

        kecapiNode.performClick()
        composeTestRule.waitForIdle()
        assertEquals("KECAPI", selectedGudang)
        composeTestRule.onNodeWithTag("gudang_option_kecapi").assertIsSelected()

        // 2. Jenis Kayu tepat di bawah Gudang dan di atas Admin Teli (ukur pada posisi scroll yang sama)
        composeTestRule.onNodeWithTag("teli_admin_input").performScrollTo()
        composeTestRule.waitForIdle()
        val gudangBounds = composeTestRule.onNodeWithTag("gudang_selector_row").getUnclippedBoundsInRoot()
        val kayuBounds = composeTestRule.onNodeWithTag("master_kayu_combobox").getUnclippedBoundsInRoot()
        val adminBounds = composeTestRule.onNodeWithTag("teli_admin_input").getUnclippedBoundsInRoot()
        assertTrue("Jenis Kayu harus di bawah Penerima/Gudang", kayuBounds.top >= gudangBounds.bottom)
        assertTrue("Jenis Kayu harus di atas Admin Teli", adminBounds.top >= kayuBounds.bottom)

        // 3. Buka dialog Tambah Log -> cek Kode Log + ikon barcode di atas Panjang, default 200.00 & 35.00 (2 desimal)
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button").performClick()
        composeTestRule.waitForIdle()

        val kodeNode = composeTestRule.onNodeWithTag("add_log_kode_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("Y7980")
        composeTestRule.onNodeWithTag("scan_kode_log_button").assertIsDisplayed()

        val panjangNode = composeTestRule.onNodeWithTag("add_log_panjang_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("200.00")
        assertTrue(
            "Input Kode Log harus berada di atas Panjang P",
            panjangNode.getUnclippedBoundsInRoot().top >= kodeNode.getUnclippedBoundsInRoot().bottom
        )

        val diameterNode = composeTestRule.onNodeWithTag("add_log_diameter_input")
            .performScrollTo()
            .assertIsDisplayed()
            .assertTextContains("35.00")
        composeTestRule.onNodeWithText("Diameter D (2 desimal) *").assertIsDisplayed()
        composeTestRule.onNodeWithText("Diameter D (4 desimal) *").assertDoesNotExist()
        assertTrue(
            "Input Diameter D harus berada di bawah Panjang P",
            diameterNode.getUnclippedBoundsInRoot().top >= panjangNode.getUnclippedBoundsInRoot().bottom
        )

        // 4. Validasi kode_log kosong ditolak, lalu input manual kode_log tersimpan bersama P=200.00 & D=35.00
        kodeNode.performScrollTo().performTextReplacement("")
        composeTestRule.onNodeWithTag("confirm_add_log_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Kode Log wajib diisi.").performScrollTo().assertIsDisplayed()

        kodeNode.performScrollTo().performTextReplacement("Y7984")
        composeTestRule.onNodeWithTag("confirm_add_log_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("Y7984", capturedKodeLog)
        assertEquals(200.0, capturedPanjang ?: 0.0, 0.01)
        assertEquals(35.0, capturedDiameter ?: 0.0, 0.01)
        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasText("P: 200,00 | D: 35,00 | CBM: 1,225"))
        composeTestRule.onNodeWithText("P: 200,00 | D: 35,00 | CBM: 1,225").assertIsDisplayed()
    }

    @Test
    fun teliFormViewModel_addLogItem_usesCustomKodeLogOrFallsBackToAutoSequence() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val appDb = AppDatabase.getInstance(appContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            appDb.clearAllTables()
        }
        appDb.sessionDao().upsertConfig(
            SessionAndConfigEntity(
                useCustomServer = true,
                customServerHost = "127.0.0.1",
                customServerPort = 65432
            )
        )
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "127.0.0.1",
            customPort = 65432
        )
        try {
            val vm = TeliFormViewModel(ApplicationProvider.getApplicationContext())
            vm.initializeForm(notaLocalId = 0L, initialKayu = "Bayur", fallbackAdminName = "Fico")
            var waited = 0L
            while (vm.uiState.value.isLoading && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }

            vm.addLogItem(
                kayu = "Bayur",
                tipeLog = "A5",
                panjang = 200.0,
                diameter = 35.0,
                customRpBeli = 250000.0,
                customKodeLog = "Y7984",
                customRpJual = 300000.0
            )
            waited = 0L
            while (vm.uiState.value.logs.isEmpty() && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            val logsAfterCustom = vm.uiState.value.logs
            assertEquals(1, logsAfterCustom.size)
            assertEquals("Y7984", logsAfterCustom.first().kodeLog)
            assertEquals(200.0, logsAfterCustom.first().panjang, 0.01)
            assertEquals(35.0, logsAfterCustom.first().diameter, 0.01)
            assertEquals(AppHelpers.calculateCbmLog(200.0, 35.0), logsAfterCustom.first().cbmLog, 0.001)
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appDb.clearAllTables()
            }
            DatabaseHelpers.updateActiveServerConfig(
                useCustomServer = false,
                customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
                customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
            )
        }
    }

    @Test
    fun appDatabase_migration12To13_addsRpJualAndKayuHargaTable() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(12) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE kayu_masuk (
                                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                serverId INTEGER,
                                kodeNota TEXT NOT NULL,
                                tgl TEXT NOT NULL,
                                weekNumber INTEGER NOT NULL,
                                hariLabel TEXT NOT NULL,
                                wulanLabel TEXT NOT NULL,
                                idSup INTEGER NOT NULL,
                                namaSup TEXT NOT NULL,
                                kodeSup3Digit TEXT NOT NULL,
                                lokasi TEXT NOT NULL,
                                gudang TEXT NOT NULL,
                                asal TEXT NOT NULL,
                                adminTeli TEXT NOT NULL,
                                jmlPcs INTEGER NOT NULL,
                                totalCbm REAL NOT NULL,
                                totalRp REAL NOT NULL,
                                syncStatus TEXT NOT NULL,
                                lastSyncError TEXT,
                                updatedAtMs INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            CREATE TABLE kayu_log (
                                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                serverId INTEGER,
                                notaLocalId INTEGER NOT NULL,
                                idMasukServer INTEGER,
                                kodeLog TEXT NOT NULL,
                                nomerBarcode TEXT NOT NULL,
                                kayu TEXT NOT NULL,
                                tipeLog TEXT NOT NULL,
                                panjang REAL NOT NULL,
                                diameter REAL NOT NULL,
                                cbmLog REAL NOT NULL,
                                rpBeli REAL NOT NULL,
                                syncStatus TEXT NOT NULL,
                                uidMatitem TEXT NOT NULL DEFAULT '',
                                fcode TEXT NOT NULL DEFAULT '',
                                kode TEXT NOT NULL DEFAULT '',
                                keterangan TEXT NOT NULL DEFAULT '',
                                FOREIGN KEY(notaLocalId) REFERENCES kayu_masuk(localId) ON DELETE CASCADE
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO kayu_masuk (
                                localId, serverId, kodeNota, tgl, weekNumber, hariLabel, wulanLabel,
                                idSup, namaSup, kodeSup3Digit, lokasi, gudang, asal, adminTeli,
                                jmlPcs, totalCbm, totalRp, syncStatus, lastSyncError, updatedAtMs
                            ) VALUES (
                                1, NULL, 'TJ26095-0001', '2026-12-16', 51, '16/12 Rabu', 'Desember 2026',
                                95, 'Rizka 095', '095', 'KECAPI', 'KECAPI', 'Jepara', 'Fico',
                                1, 0.192, 384000.0, 'READY_TO_SYNC', NULL, 1000
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO kayu_log (
                                localId, serverId, notaLocalId, idMasukServer, kodeLog, nomerBarcode,
                                kayu, tipeLog, panjang, diameter, cbmLog, rpBeli, syncStatus
                            ) VALUES (
                                10, NULL, 1, NULL, 'J0001', '2500000000100',
                                'Jati', 'A3', 200.0, 35.0, 0.192, 384000.0, 'READY_TO_SYNC'
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use {
            val sqlDb = it.writableDatabase
            AppDatabase.MIGRATION_12_13.migrate(sqlDb)

            sqlDb.query("SELECT rpBeli, rpJual FROM kayu_log WHERE localId = 10").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(384000.0, cursor.getDouble(0), 0.1)
                assertEquals(0.0, cursor.getDouble(1), 0.1)
            }

            sqlDb.execSQL(
                "INSERT INTO kayu_harga (kayu, tipe, hargaBeli, hargaJual) VALUES ('Jati', 'A3', 2000000.0, 2600000.0)"
            )
            sqlDb.query("SELECT hargaBeli, hargaJual FROM kayu_harga WHERE kayu = 'Jati' AND tipe = 'A3'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(2_000_000.0, cursor.getDouble(0), 0.1)
                assertEquals(2_600_000.0, cursor.getDouble(1), 0.1)
            }
        }
    }

    @Test
    fun kayuHarga_lookupAndAddLog_computesRpBeliAndRpJualFromCbmTimesMasterRate() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val appDb = AppDatabase.getInstance(appContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            appDb.clearAllTables()
        }
        val offlineConfig = SessionAndConfigEntity(
            useCustomServer = true,
            customServerHost = "127.0.0.1",
            customServerPort = 65432
        )
        db.sessionDao().upsertConfig(offlineConfig)
        appDb.sessionDao().upsertConfig(offlineConfig)
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "127.0.0.1",
            customPort = 65432
        )
        try {
            val repo = AppRepository(
                context = context,
                sessionDao = db.sessionDao(),
                supplierDao = db.supplierDao(),
                timberDao = db.timberDao(),
                penerimaanDao = db.penerimaanDao(),
                penjualanDao = db.penjualanDao(),
                galaranDao = db.galaranDao(),
                papanDao = db.papanDao(),
                mdfTebalDao = db.mdfTebalDao(),
                ovenDao = db.ovenDao()
            )
            db.timberDao().upsertKayuHarga(
                KayuHargaEntity(
                    kayu = "Jati",
                    tipe = "A3",
                    hargaBeli = 2_000_000.0,
                    hargaJual = 2_600_000.0
                )
            )
            val rate = repo.lookupKayuHarga("Jati", "A3")
            assertEquals(2_000_000.0, rate.hargaBeli, 0.1)
            assertEquals(2_600_000.0, rate.hargaJual, 0.1)

            val cbm = AppHelpers.calculateCbmLog(200.0, 35.0) // 1.225 (35*35*200/200000)
            assertEquals(1.225, cbm, 0.0001)
            // Harga dihitung dari CBM dibulatkan ke atas 2 desimal (1.225 -> 1.23)
            assertEquals(2_460_000.0, AppHelpers.calculateHargaFromCbm(cbm, rate.hargaBeli), 0.1)
            assertEquals(3_198_000.0, AppHelpers.calculateHargaFromCbm(cbm, rate.hargaJual), 0.1)

            appDb.timberDao().upsertKayuHarga(
                KayuHargaEntity(
                    kayu = "Jati",
                    tipe = "A3",
                    hargaBeli = 2_000_000.0,
                    hargaJual = 2_600_000.0
                )
            )

            val vm = TeliFormViewModel(ApplicationProvider.getApplicationContext())
            vm.initializeForm(notaLocalId = 0L, initialKayu = "Jati", fallbackAdminName = "Fico")
            var waited = 0L
            while (vm.uiState.value.isLoading && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }

            vm.addLogItem(
                kayu = "Jati",
                tipeLog = "A3",
                panjang = 200.0,
                diameter = 35.0,
                customRpBeli = null,
                customKodeLog = "J0101",
                customRpJual = null
            )
            waited = 0L
            while (vm.uiState.value.logs.isEmpty() && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals(1, vm.uiState.value.logs.size)
            val log = vm.uiState.value.logs.first()
            assertEquals("J0101", log.kodeLog)
            assertEquals(1.23, log.cbmLog, 0.0001)
            assertEquals(2_460_000.0, log.rpBeli, 0.1)
            assertEquals(3_198_000.0, log.rpJual, 0.1)
            assertEquals(2_460_000.0, vm.uiState.value.nota.totalRp, 0.1)

            repo.clearCachedServerData(db)
            assertTrue(db.timberDao().getAllKayuHarga().isEmpty())
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appDb.clearAllTables()
            }
            DatabaseHelpers.updateActiveServerConfig(
                useCustomServer = false,
                customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
                customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
            )
        }
    }

    @Test
    fun addLogDialog_kayuHargaAutoCalculatesRpBeliAndRpJualOnTipeAndDimensionChange() {
        var capturedRpBeli: Double? = null
        var capturedRpJual: Double? = null

        composeTestRule.setContent {
            val uiState = TeliFormUiState(
                kayuFilter = TimberKayuFilter.JATI,
                selectedMasterKayu = "Jati",
                defaultKayu = "Jati",
                nota = KayuMasukEntity(
                    kodeNota = "TJ26495-0245",
                    tgl = "2026-12-16",
                    weekNumber = 51,
                    hariLabel = "16/12 Rabu",
                    wulanLabel = "Desember 2026",
                    idSup = 95L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = "KECAPI",
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            KayuKaranganyarTheme {
                TeliFormContent(
                    uiState = uiState,
                    session = ActiveUserSession(isLoggedIn = true, nama = "Fico", nik = "001", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Lokal PC"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenSupplierPicker = {},
                    onSelectMasterKayu = {},
                    onUpdateHeaderFields = { _, _, _, _ -> },
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeleteNota = {},
                    onAddLogItem = { _, _, _, _, _ -> },
                    onLookupNextKodeLog = { "J0001" },
                    onLookupHargaRate = { _, tipe ->
                        when (tipe) {
                            "A3" -> AppRepository.KayuHargaRate(hargaBeli = 2_000_000.0, hargaJual = 2_600_000.0)
                            else -> AppRepository.KayuHargaRate(hargaBeli = 1_000_000.0, hargaJual = 1_400_000.0)
                        }
                    },
                    onAddLogItemFull = { _, _, _, _, _, rpBeli, rpJual, _, _ ->
                        capturedRpBeli = rpBeli
                        capturedRpJual = rpJual
                    },
                    onRemoveLogItem = {},
                    onLookupPrice = { _, _ -> 0.0 },
                    onSearchSuppliers = {},
                    onLoadMoreSuppliers = {},
                    onRefreshSuppliers = {},
                    onSelectSupplier = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button").performClick()
        composeTestRule.waitForIdle()

        // Default: Jati A3, P=200.00, D=35.00 -> CBM 1.225 roundUp2 = 1.23 -> rp_beli = 2460000, rp_jual = 3198000
        composeTestRule.onNodeWithText("A3").assertIsSelected()
        composeTestRule.onNodeWithTag("add_log_harga_input").performScrollTo().assertTextContains("2460000")
        composeTestRule.onNodeWithTag("add_log_harga_jual_input").performScrollTo().assertTextContains("3198000")

        // Ganti Tipe Log ke A5 -> CBM 1.23 * 1_000_000 = 1230000, 1.23 * 1_400_000 = 1722000
        composeTestRule.onNodeWithText("A5").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_harga_input").performScrollTo().assertTextContains("1230000")
        composeTestRule.onNodeWithTag("add_log_harga_jual_input").performScrollTo().assertTextContains("1722000")

        // Ganti Panjang P ke 250.00 -> CBM 1.5313 roundUp2 = 1.54 -> 1.54 * 1_000_000 = 1540000, 1.54 * 1_400_000 = 2156000
        composeTestRule.onNodeWithTag("add_log_panjang_input").performScrollTo().performTextReplacement("250.00")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_harga_input").performScrollTo().assertTextContains("1540000")
        composeTestRule.onNodeWithTag("add_log_harga_jual_input").performScrollTo().assertTextContains("2156000")

        composeTestRule.onNodeWithTag("confirm_add_log_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(1_540_000.0, capturedRpBeli ?: 0.0, 0.1)
        assertEquals(2_156_000.0, capturedRpJual ?: 0.0, 0.1)
    }

    @Test
    fun appDatabase_migration13To14_createsKayuCbmTable() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(13) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE kayu_harga (
                                kayu TEXT NOT NULL,
                                tipe TEXT NOT NULL,
                                hargaBeli REAL NOT NULL DEFAULT 0.0,
                                hargaJual REAL NOT NULL DEFAULT 0.0,
                                PRIMARY KEY(kayu, tipe)
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use {
            val sqlDb = it.writableDatabase
            AppDatabase.MIGRATION_13_14.migrate(sqlDb)
            sqlDb.execSQL("INSERT INTO kayu_cbm (d, p, cbm) VALUES (35.0, 200.0, 0.192)")
            sqlDb.query("SELECT cbm FROM kayu_cbm WHERE d = 35.0 AND p = 200.0").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals(0.192, cursor.getDouble(0), 0.0001)
            }
        }
    }

    @Test
    fun kayuCbm_masterLookupOverridesFormulaAndFallsBackWhenMissing() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val appDb = AppDatabase.getInstance(appContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            appDb.clearAllTables()
        }
        val offlineConfig = SessionAndConfigEntity(
            useCustomServer = true,
            customServerHost = "127.0.0.1",
            customServerPort = 65432
        )
        db.sessionDao().upsertConfig(offlineConfig)
        appDb.sessionDao().upsertConfig(offlineConfig)
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "127.0.0.1",
            customPort = 65432
        )
        try {
            val repo = AppRepository(
                context = context,
                sessionDao = db.sessionDao(),
                supplierDao = db.supplierDao(),
                timberDao = db.timberDao(),
                penerimaanDao = db.penerimaanDao(),
                penjualanDao = db.penjualanDao(),
                galaranDao = db.galaranDao(),
                papanDao = db.papanDao(),
                mdfTebalDao = db.mdfTebalDao(),
                ovenDao = db.ovenDao()
            )
            db.timberDao().upsertKayuCbm(KayuCbmEntity(d = 35.0, p = 200.0, cbm = 0.215))

            // 1. Jika (d, p) ada di kayu_cbm -> ambil dari kayu_cbm
            val masterHit = repo.lookupKayuCbm(panjang = 200.0, diameter = 35.0)
            assertTrue(masterHit.fromMasterTable)
            assertEquals(0.215, masterHit.cbm, 0.0001)

            // 2. Jika (d, p) tidak ada di kayu_cbm -> fallback rumus d * d * p / 200000 (never 0)
            val fallbackHit = repo.lookupKayuCbm(panjang = 210.0, diameter = 36.0)
            assertFalse(fallbackHit.fromMasterTable)
            assertEquals(1.3608, fallbackHit.cbm, 0.0001)

            // 3. ViewModel addLogItem menggunakan cbm dari kayu_cbm untuk perkalian rp_beli & rp_jual
            appDb.timberDao().upsertKayuCbm(KayuCbmEntity(d = 35.0, p = 200.0, cbm = 0.215))
            appDb.timberDao().upsertKayuHarga(
                KayuHargaEntity(
                    kayu = "Jati",
                    tipe = "A3",
                    hargaBeli = 2_000_000.0,
                    hargaJual = 2_500_000.0
                )
            )

            val vm = TeliFormViewModel(ApplicationProvider.getApplicationContext())
            vm.initializeForm(notaLocalId = 0L, initialKayu = "Jati", fallbackAdminName = "Fico")
            var waited = 0L
            while (vm.uiState.value.isLoading && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }

            vm.addLogItem(
                kayu = "Jati",
                tipeLog = "A3",
                panjang = 200.0,
                diameter = 35.0,
                customRpBeli = null,
                customKodeLog = "J0202",
                customRpJual = null
            )
            waited = 0L
            while (vm.uiState.value.logs.isEmpty() && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()

            assertEquals(1, vm.uiState.value.logs.size)
            val savedLog = vm.uiState.value.logs.first()
            assertEquals(0.22, savedLog.cbmLog, 0.0001)
            assertEquals(440_000.0, savedLog.rpBeli, 0.1)
            assertEquals(550_000.0, savedLog.rpJual, 0.1)

            repo.clearCachedServerData(db)
            assertTrue(db.timberDao().getAllKayuCbm().isEmpty())
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appDb.clearAllTables()
            }
            DatabaseHelpers.updateActiveServerConfig(
                useCustomServer = false,
                customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
                customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
            )
        }
    }

    @Test
    fun addLogDialog_usesKayuCbmLookupForHargaCalculationAndFallbackWhenAbsent() {
        var capturedRpBeli: Double? = null
        var capturedRpJual: Double? = null

        composeTestRule.setContent {
            val uiState = TeliFormUiState(
                kayuFilter = TimberKayuFilter.JATI,
                selectedMasterKayu = "Jati",
                defaultKayu = "Jati",
                nota = KayuMasukEntity(
                    kodeNota = "TJ26495-0245",
                    tgl = "2026-12-16",
                    weekNumber = 51,
                    hariLabel = "16/12 Rabu",
                    wulanLabel = "Desember 2026",
                    idSup = 95L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = "KECAPI",
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            KayuKaranganyarTheme {
                TeliFormContent(
                    uiState = uiState,
                    session = ActiveUserSession(isLoggedIn = true, nama = "Fico", nik = "001", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Lokal PC"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenSupplierPicker = {},
                    onSelectMasterKayu = {},
                    onUpdateHeaderFields = { _, _, _, _ -> },
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeleteNota = {},
                    onAddLogItem = { _, _, _, _, _ -> },
                    onLookupNextKodeLog = { "J0001" },
                    onLookupHargaRate = { _, _ ->
                        AppRepository.KayuHargaRate(hargaBeli = 2_000_000.0, hargaJual = 3_000_000.0)
                    },
                    onLookupCbm = { p, d ->
                        if (p == 200.0 && d == 35.0) {
                            AppRepository.KayuCbmLookupResult(cbm = 0.250, fromMasterTable = true)
                        } else {
                            AppRepository.KayuCbmLookupResult(
                                cbm = AppHelpers.calculateCbmLog(p, d),
                                fromMasterTable = false
                            )
                        }
                    },
                    onAddLogItemFull = { _, _, _, _, _, rpBeli, rpJual, _, _ ->
                        capturedRpBeli = rpBeli
                        capturedRpJual = rpJual
                    },
                    onRemoveLogItem = {},
                    onLookupPrice = { _, _ -> 0.0 },
                    onSearchSuppliers = {},
                    onLoadMoreSuppliers = {},
                    onRefreshSuppliers = {},
                    onSelectSupplier = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button").performClick()
        composeTestRule.waitForIdle()

        // Hit kayu_cbm (D=35, P=200) -> CBM 0,25 -> beli 500000, jual 750000
        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("0,25 m³", substring = true)
        composeTestRule.onNodeWithTag("add_log_cbm_source_info").performScrollTo().assertTextContains("Master produksi.kayu_cbm", substring = true)
        composeTestRule.onNodeWithTag("add_log_harga_input").performScrollTo().assertTextContains("500000")
        composeTestRule.onNodeWithTag("add_log_harga_jual_input").performScrollTo().assertTextContains("750000")

        // Miss di kayu_cbm (D=20, P=100) -> fallback (20*20*100)/200000 = 0,20 -> beli 400000, jual 600000
        composeTestRule.onNodeWithTag("add_log_panjang_input").performScrollTo().performTextReplacement("100.00")
        composeTestRule.onNodeWithTag("add_log_diameter_input").performScrollTo().performTextReplacement("20.00")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("0,20 m³", substring = true)
        composeTestRule.onNodeWithTag("add_log_cbm_source_info").performScrollTo().assertTextContains("Rumus D × D × P / 200.000", substring = true)
        composeTestRule.onNodeWithTag("add_log_harga_input").performScrollTo().assertTextContains("400000")
        composeTestRule.onNodeWithTag("add_log_harga_jual_input").performScrollTo().assertTextContains("600000")

        composeTestRule.onNodeWithTag("confirm_add_log_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(400_000.0, capturedRpBeli ?: 0.0, 0.1)
        assertEquals(600_000.0, capturedRpJual ?: 0.0, 0.1)
    }

    @Test
    fun appDatabase_migration15To16_addsKategoriColumnToKayuLog() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dbName = "test_migration_15_16_${System.currentTimeMillis()}.db"
        val sqliteDb = android.database.sqlite.SQLiteDatabase.openOrCreateDatabase(
            context.getDatabasePath(dbName).apply { parentFile?.mkdirs() },
            null
        )
        try {
            sqliteDb.execSQL(
                """
                CREATE TABLE kayu_log (
                    localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                    serverId INTEGER,
                    notaLocalId INTEGER NOT NULL,
                    idMasukServer INTEGER,
                    kodeLog TEXT NOT NULL,
                    nomerBarcode TEXT NOT NULL,
                    kayu TEXT NOT NULL,
                    tipeLog TEXT NOT NULL,
                    panjang REAL NOT NULL,
                    diameter REAL NOT NULL,
                    cbmLog REAL NOT NULL,
                    rpBeli REAL NOT NULL,
                    syncStatus TEXT NOT NULL,
                    uidMatitem TEXT NOT NULL,
                    fcode TEXT NOT NULL,
                    kode TEXT NOT NULL,
                    keterangan TEXT NOT NULL,
                    rpJual REAL NOT NULL
                )
                """.trimIndent()
            )
            val supportDb = androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory()
                .create(
                    androidx.sqlite.db.SupportSQLiteOpenHelper.Configuration.builder(context)
                        .name(dbName)
                        .callback(object : androidx.sqlite.db.SupportSQLiteOpenHelper.Callback(15) {
                            override fun onCreate(db: androidx.sqlite.db.SupportSQLiteDatabase) {}
                            override fun onUpgrade(
                                db: androidx.sqlite.db.SupportSQLiteDatabase,
                                oldVersion: Int,
                                newVersion: Int
                            ) {}
                        })
                        .build()
                ).writableDatabase
            sqliteDb.close()
            AppDatabase.MIGRATION_15_16.migrate(supportDb)
            supportDb.execSQL(
                """
                INSERT INTO kayu_log (
                    notaLocalId, kodeLog, nomerBarcode, kayu, tipeLog,
                    panjang, diameter, cbmLog, rpBeli, syncStatus,
                    uidMatitem, fcode, kode, keterangan, rpJual
                ) VALUES (1, 'Y0001', '0000000000001', 'Bayur', 'A5', 200.0, 35.0, 0.25, 500000.0, 'LOCAL_DRAFT', '', '', '', '', 750000.0)
                """.trimIndent()
            )
            supportDb.query("SELECT kategori FROM kayu_log WHERE kodeLog = 'Y0001'").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("-", cursor.getString(0))
            }
            supportDb.close()
        } finally {
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun addLogDialog_kemplengKategoriShowsPanjangKayuResetsOnPDChangeAndUsesNewFormula() {
        var capturedKategori = ""
        var capturedPanjangKayu = -1.0
        var capturedRpBeli = 0.0
        var capturedRpJual = 0.0

        composeTestRule.setContent {
            val uiState = TeliFormUiState(
                kayuFilter = TimberKayuFilter.BAYUR,
                selectedMasterKayu = "Bayur",
                defaultKayu = "Bayur",
                nota = KayuMasukEntity(
                    kodeNota = "TB26495-0245",
                    tgl = "2026-12-21",
                    weekNumber = 52,
                    hariLabel = "21/12 Senin",
                    wulanLabel = "Desember 2026",
                    idSup = 95L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = "KECAPI",
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            KayuKaranganyarTheme {
                TeliFormContent(
                    uiState = uiState,
                    session = ActiveUserSession(isLoggedIn = true, nama = "Fico", nik = "001", permPenerimaan = true),
                    config = SessionAndConfigEntity(),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Lokal PC"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenSupplierPicker = {},
                    onSelectMasterKayu = {},
                    onUpdateHeaderFields = { _, _, _, _ -> },
                    onSaveLocal = {},
                    onSyncOnline = {},
                    onDeleteNota = {},
                    onAddLogItem = { _, _, _, _, _ -> },
                    onLookupNextKodeLog = { "Y8023" },
                    onLookupHargaRate = { _, _ ->
                        AppRepository.KayuHargaRate(hargaBeli = 1_000_000.0, hargaJual = 1_500_000.0)
                    },
                    onLookupCbm = { _, _ ->
                        AppRepository.KayuCbmLookupResult(cbm = 0.21, fromMasterTable = true)
                    },
                    onAddLogItemFull = { _, _, _, _, _, rpBeli, rpJual, kategori, panjangKayu ->
                        capturedRpBeli = rpBeli
                        capturedRpJual = rpJual
                        capturedKategori = kategori
                        capturedPanjangKayu = panjangKayu
                    },
                    onRemoveLogItem = {},
                    onLookupPrice = { _, _ -> 0.0 },
                    onSearchSuppliers = {},
                    onLoadMoreSuppliers = {},
                    onRefreshSuppliers = {},
                    onSelectSupplier = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.onNode(hasScrollToNodeAction())
            .performScrollToNode(hasTestTag("add_log_button"))
        composeTestRule.onNodeWithTag("add_log_button").performClick()
        composeTestRule.waitForIdle()

        // Default kategori = "-" -> Panjang Kayu tidak tampil & memakai master kayu_cbm
        composeTestRule.onNodeWithTag("add_log_kategori_combobox").performScrollTo().assertTextContains("-", substring = true)
        composeTestRule.onNodeWithTag("add_log_panjang_kayu_input").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("0,21 m³", substring = true)

        // Ganti kategori ke "Kempleng" -> Panjang Kayu tampil & wajib diisi
        composeTestRule.onNodeWithTag("add_log_kategori_combobox").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_kategori_option_kempleng").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_panjang_kayu_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("0,00 m³", substring = true)

        // Isi Panjang Kayu = 100 -> D=35, P=200, PK=100 => 35*200*100 / 1.000.000 = 0.70 m³
        composeTestRule.onNodeWithTag("add_log_panjang_kayu_input").performScrollTo().performTextInput("100")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("0,70 m³", substring = true)
        composeTestRule.onNodeWithTag("add_log_cbm_source_info").performScrollTo().assertTextContains("Rumus Kempleng", substring = true)
        composeTestRule.onNodeWithTag("add_log_harga_input").performScrollTo().assertTextContains("700000")
        composeTestRule.onNodeWithTag("add_log_harga_jual_input").performScrollTo().assertTextContains("1050000")

        // Ubah Diameter -> Panjang Kayu otomatis dikosongkan dan wajib diisi lagi
        composeTestRule.onNodeWithTag("add_log_diameter_input").performScrollTo().performTextReplacement("40.00")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("0,00 m³", substring = true)

        // Isi ulang Panjang Kayu = 125 -> D=40, P=200, PK=125 => 1.00 m³
        composeTestRule.onNodeWithTag("add_log_panjang_kayu_input").performScrollTo().performTextInput("125")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("add_log_cbm_preview").performScrollTo().assertTextContains("1,00 m³", substring = true)

        composeTestRule.onNodeWithTag("confirm_add_log_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals("Kempleng", capturedKategori)
        assertEquals(125.0, capturedPanjangKayu, 0.001)
        assertEquals(1_000_000.0, capturedRpBeli, 0.1)
        assertEquals(1_500_000.0, capturedRpJual, 0.1)
    }

    @Test
    fun teliFormViewModel_addLogItemKempleng_savesKategoriAndComputesCbmFromPanjangKayu() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val appDb = AppDatabase.getInstance(appContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            appDb.clearAllTables()
        }
        val offlineConfig = SessionAndConfigEntity(
            useCustomServer = true,
            customServerHost = "127.0.0.1",
            customServerPort = 65432
        )
        appDb.sessionDao().upsertConfig(offlineConfig)
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "127.0.0.1",
            customPort = 65432
        )
        try {
            appDb.timberDao().upsertKayuCbm(KayuCbmEntity(d = 35.0, p = 200.0, cbm = 0.21))
            appDb.timberDao().upsertKayuHarga(
                KayuHargaEntity(
                    kayu = "Bayur",
                    tipe = "A5",
                    hargaBeli = 1_000_000.0,
                    hargaJual = 1_500_000.0
                )
            )
            val vm = TeliFormViewModel(ApplicationProvider.getApplicationContext())
            vm.initializeForm(notaLocalId = 0L, initialKayu = "Bayur", fallbackAdminName = "Fico")
            var waited = 0L
            while (vm.uiState.value.isLoading && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }
            vm.addLogItem(
                kayu = "Bayur",
                tipeLog = "A5",
                panjang = 200.0,
                diameter = 35.0,
                customRpBeli = null,
                customKodeLog = "Y9001",
                customRpJual = null,
                kategori = "Kempleng",
                panjangKayu = 101.0 // 35*200*101/1_000_000 = 0.707 -> roundUp2 = 0.71
            )
            waited = 0L
            while (vm.uiState.value.logs.isEmpty() && waited < 5000L) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
                delay(20)
                waited += 20
            }
            org.robolectric.shadows.ShadowLooper.idleMainLooper()
            val savedLog = vm.uiState.value.logs.first()
            assertEquals("Kempleng", savedLog.kategori)
            assertEquals(0.71, savedLog.cbmLog, 0.0001)
            assertEquals(710_000.0, savedLog.rpBeli, 0.1)
            assertEquals(1_065_000.0, savedLog.rpJual, 0.1)
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appDb.clearAllTables()
            }
            DatabaseHelpers.updateActiveServerConfig(
                useCustomServer = false,
                customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
                customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
            )
        }
    }

    @Test
    fun migration14To15_addsPenjualanMasterFieldsAndKayuLogDetailTable() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name("migration_14_15_test.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(14) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE penjualan (
                                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                serverId INTEGER,
                                jenisPenjualan TEXT NOT NULL,
                                kodeDokumen TEXT NOT NULL,
                                tanggal TEXT NOT NULL,
                                pembeli TEXT NOT NULL,
                                spesifikasi TEXT NOT NULL,
                                jumlah REAL NOT NULL,
                                satuan TEXT NOT NULL,
                                nilaiRp REAL NOT NULL,
                                catatan TEXT NOT NULL,
                                operatorNama TEXT NOT NULL,
                                syncStatus TEXT NOT NULL,
                                lastSyncError TEXT,
                                updatedAtMs INTEGER NOT NULL
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use {
            val sqlDb = it.writableDatabase
            AppDatabase.MIGRATION_14_15.migrate(sqlDb)
            sqlDb.execSQL(
                """
                INSERT INTO penjualan (
                    serverId, jenisPenjualan, kodeDokumen, tanggal, pembeli, spesifikasi,
                    jumlah, satuan, nilaiRp, catatan, operatorNama, syncStatus, lastSyncError,
                    updatedAtMs, tglGraji, lokasiGraji, gudang, idPeng
                ) VALUES (
                    588, 'PENJUALAN_KAYU', 'BK-26-273', '2026-12-12', 'Edy Purwanto 330', 'STANDART',
                    5.39, 'm³', 7905750.0, '', 'Fico', 'SYNCED_LOCKED', NULL,
                    123456, '2026-12-12', 'Kecapi', 'KECAPI', 330
                )
                """.trimIndent()
            )
            sqlDb.execSQL(
                """
                INSERT INTO penjualan_kayu_log (
                    serverId, penjualanLocalId, idJualServer, kodeLog, diameter, panjang, cbmLog, tipeLog, kayu, rpJual
                ) VALUES (
                    10, 1, 588, 'Z1940', 33.0, 150.0, 0.13, 'A3', 'STANDART', 208000.0
                )
                """.trimIndent()
            )
            sqlDb.query("SELECT tglGraji, gudang, idPeng FROM penjualan WHERE serverId = 588").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("2026-12-12", cursor.getString(0))
                assertEquals("KECAPI", cursor.getString(1))
                assertEquals(330L, cursor.getLong(2))
            }
            sqlDb.query("SELECT kodeLog, rpJual FROM penjualan_kayu_log WHERE idJualServer = 588").use { cursor ->
                assertTrue(cursor.moveToFirst())
                assertEquals("Z1940", cursor.getString(0))
                assertEquals(208000.0, cursor.getDouble(1), 0.1)
            }
        }
    }

    @Test
    fun penjualanKayu_daoPersistsMasterDetailAndCascadeDeletes() = runBlocking {
        val master = PenjualanEntity(
            serverId = 588L,
            jenisPenjualan = PenjualanJenis.KAYU.key,
            kodeDokumen = "BK-26-273",
            tanggal = "2026-12-12",
            pembeli = "Edy Purwanto 330",
            spesifikasi = "STANDART",
            jumlah = 0.40,
            satuan = "m³",
            nilaiRp = 667_000.0,
            operatorNama = "Fico",
            syncStatus = SyncStatus.SYNCED_LOCKED,
            tglGraji = "2026-12-12",
            lokasiGraji = "Kecapi",
            gudang = "KECAPI",
            idPeng = 330L
        )
        val details = listOf(
            PenjualanKayuLogDetailEntity(
                serverId = 1001L,
                penjualanLocalId = 0L,
                idJualServer = 588L,
                kodeLog = "Z1940",
                diameter = 33.0,
                panjang = 150.0,
                cbmLog = 0.13,
                tipeLog = "A3",
                kayu = "STANDART",
                rpJual = 208_000.0
            ),
            PenjualanKayuLogDetailEntity(
                serverId = 1002L,
                penjualanLocalId = 0L,
                idJualServer = 588L,
                kodeLog = "Z2062",
                diameter = 40.0,
                panjang = 200.0,
                cbmLog = 0.27,
                tipeLog = "A4",
                kayu = "STANDART",
                rpJual = 459_000.0
            )
        )

        db.penjualanDao().replacePenjualanKayuInRange(
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            bundles = listOf(master to details)
        )

        val repo = AppRepository(
            context = context,
            sessionDao = db.sessionDao(),
            supplierDao = db.supplierDao(),
            timberDao = db.timberDao(),
            penerimaanDao = db.penerimaanDao(),
            penjualanDao = db.penjualanDao(),
            galaranDao = db.galaranDao(),
            papanDao = db.papanDao(),
            mdfTebalDao = db.mdfTebalDao(),
            ovenDao = db.ovenDao()
        )
        val observed = repo.observePenjualanWithKayuLogs(
            jenisPenjualan = PenjualanJenis.KAYU.key,
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31"
        ).first()
        assertEquals(1, observed.size)
        assertEquals("BK-26-273", observed.first().master.kodeDokumen)
        assertEquals(2, observed.first().logs.size)
        assertEquals("Z1940", observed.first().logs.first().kodeLog)

        val masterLocalId = observed.first().master.localId
        val deletedCount = db.penjualanDao().deleteByIdAnyStatus(masterLocalId)
        assertEquals(1, deletedCount)
        assertTrue(db.penjualanDao().getKayuLogDetailsForMaster(masterLocalId).isEmpty())
    }

    @Test
    fun penjualanKayu_summaryHelperGroupsAndSortsTipeLog() {
        val logs = listOf(
            PenjualanKayuLogDetailEntity(penjualanLocalId = 1L, kodeLog = "Z2066", tipeLog = "A6", cbmLog = 0.64),
            PenjualanKayuLogDetailEntity(penjualanLocalId = 1L, kodeLog = "Z1940", tipeLog = "A3", cbmLog = 0.13),
            PenjualanKayuLogDetailEntity(penjualanLocalId = 1L, kodeLog = "Z1941", tipeLog = "A3", cbmLog = 0.17),
            PenjualanKayuLogDetailEntity(penjualanLocalId = 1L, kodeLog = "Z2061", tipeLog = "A4", cbmLog = 0.41)
        )
        val summary = AppHelpers.buildPenjualanKayuTipeSummary(logs)
        assertEquals("2 A3 0,30 m³ | 1 A4 0,41 m³ | 1 A6 0,64 m³", summary)
        assertEquals("12/12/2026", AppHelpers.formatDateSlashId("2026-12-12"))
    }

    @Test
    fun penjualanKayuListScreen_rendersMasterDetailAndOpensDialogWithPrintAndDeleteConfirm() {
        val period = SepekanPeriodEntity(
            wulan = "Desember 2026",
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            sortOrder = 0
        )
        val master = PenjualanEntity(
            localId = 10L,
            serverId = 588L,
            jenisPenjualan = PenjualanJenis.KAYU.key,
            kodeDokumen = "BK-26-273",
            tanggal = "2026-12-12",
            pembeli = "Edy Purwanto 330",
            spesifikasi = "STANDART",
            jumlah = 0.40,
            satuan = "m³",
            nilaiRp = 667_000.0,
            operatorNama = "Fico",
            syncStatus = SyncStatus.SYNCED_LOCKED,
            tglGraji = "2026-12-12",
            lokasiGraji = "Kecapi",
            gudang = "KECAPI",
            idPeng = 330L
        )
        val logs = listOf(
            PenjualanKayuLogDetailEntity(
                localId = 1L,
                serverId = 1001L,
                penjualanLocalId = 10L,
                idJualServer = 588L,
                kodeLog = "Z1940",
                diameter = 33.0,
                panjang = 150.0,
                cbmLog = 0.13,
                tipeLog = "A3",
                kayu = "STANDART",
                rpJual = 208_000.0
            ),
            PenjualanKayuLogDetailEntity(
                localId = 2L,
                serverId = 1002L,
                penjualanLocalId = 10L,
                idJualServer = 588L,
                kodeLog = "Z2062",
                diameter = 40.0,
                panjang = 200.0,
                cbmLog = 0.27,
                tipeLog = "A4",
                kayu = "STANDART",
                rpJual = 459_000.0
            )
        )
        var deletedMaster: PenjualanEntity? = null
        var editedLocalId: Long? = null

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PenjualanListScreen(
                    jenisPenjualan = PenjualanJenis.KAYU.key,
                    moduleTitle = "Penjualan Kayu Log",
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Fico",
                        nik = "001",
                        permPenerimaan = true,
                        permPenjualan = true
                    ),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    items = listOf(master),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSaveItem = {},
                    onLockItem = {},
                    onDeleteItem = {},
                    onHomeClick = {},
                    onLogoutClick = {},
                    kayuDetailBundles = listOf(PenjualanWithKayuLogs(master, logs)),
                    onLoadKayuDetails = { logs },
                    onDeleteKayuJual = { deletedMaster = it },
                    onOpenKayuJualForm = { editedLocalId = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        // List menampilkan ringkasan master + total & tipe log saja (detail belum ditampilkan di list)
        composeTestRule.onNodeWithText("BK-26-273").assertIsDisplayed()
        composeTestRule.onNodeWithText("2 Pcs • 0,40 m³").assertIsDisplayed()
        composeTestRule.onNodeWithText("Z1940").assertDoesNotExist()
        composeTestRule.onNodeWithText("Z2062").assertDoesNotExist()

        // Tap kartu -> dialog master-detail terbuka dengan detail lengkap (lebar > 20dp), Print, Edit & Hapus
        composeTestRule.onNodeWithTag("penjualan_kayu_card_10").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penjualan_kayu_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penjualan_detail_print_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penjualan_detail_edit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penjualan_detail_delete_button").assertIsDisplayed()

        // Pastikan tabel detail ter-render penuh (kolom kiri Z1940 & kolom kanan 208.000 tidak menyusut)
        val z1940Bounds = composeTestRule.onNodeWithText("Z1940").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Kolom detail Z1940 tidak boleh menyusut/kosong", (z1940Bounds.right - z1940Bounds.left).value > 20f)
        val hargaBounds = composeTestRule.onNodeWithText("208.000").performScrollTo().assertIsDisplayed().getUnclippedBoundsInRoot()
        assertTrue("Kolom harga 208.000 tidak boleh menyusut/kosong", (hargaBounds.right - hargaBounds.left).value > 20f)
        composeTestRule.onNodeWithText("Z2062").performScrollTo().assertIsDisplayed()

        // Klik Hapus pada nota terkunci -> muncul warning tidak bisa dihapus
        composeTestRule.onNodeWithTag("penjualan_detail_delete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penjualan_locked_delete_warning_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penjualan_locked_delete_warning_ok_button").performClick()
        composeTestRule.waitForIdle()
        assertNull(deletedMaster)

        // Klik Edit -> memanggil onOpenKayuJualForm dengan localId nota
        composeTestRule.onNodeWithTag("penjualan_detail_edit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(10L, editedLocalId)
    }

    @Test
    fun galaranPaletDetailDialog_draftPaletAllowsEditAndDeleteConfirm() {
        val period = SepekanPeriodEntity(
            wulan = "November 2026",
            tglAwal = "2026-11-01",
            tglAkhir = "2026-11-30",
            sortOrder = 0
        )
        val draftPalet = GalaranPaletEntity(
            localId = 55L,
            kodePalet = "G220",
            tglPalet = "2026-11-27",
            bulan = "NOVEMBER",
            wk = 48,
            wik = "48",
            wln = "11",
            hariLabel = "27/11 Jumat",
            admin = "Suyono",
            jmlPcs = 1,
            totalCbm = 0.036049,
            syncStatus = SyncStatus.LOCAL_DRAFT
        )
        val draftItems = listOf(
            GalaranItemEntity(
                localId = 551L,
                paletLocalId = 55L,
                kodePapan = "1G220",
                ukuran = "211×25.5×6.7",
                cbm = 0.036049,
                tValue = 210.0,
                pJadi = 211.0,
                lJadi = 25.5,
                tJadi = 6.7,
                la = 25.0,
                lb = 26.0,
                ta = 6.7,
                tb = 6.7,
                kayu = "Galaran",
                urutU1 = 1,
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        var deletedId: Long? = null
        var editedId: Long? = null

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                GalaranListScreen(
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.OFFLINE,
                        detailMessage = "Offline"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    paletsWithItems = listOf(GalaranPaletWithItems(draftPalet, draftItems)),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onAddPalet = {},
                    onOpenPaletForm = { editedId = it },
                    onDeletePalet = { deletedId = it },
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("1G220").assertDoesNotExist()
        composeTestRule.onNodeWithTag("galaran_palet_card_55").performClick()
        composeTestRule.waitForIdle()

        // Edit memanggil onOpenPaletForm dengan index palet G220 (55L)
        composeTestRule.onNodeWithTag("galaran_detail_edit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(55L, editedId)

        // Buka detail lagi -> Hapus draf meminta konfirmasi dan memanggil onDeletePalet
        composeTestRule.onNodeWithTag("galaran_palet_card_55").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_detail_delete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("galaran_delete_confirm_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(55L, deletedId)
    }

    @Test
    fun penerimaanKayuDetailDialog_lockedNotaShowsDeleteWarning() {
        val period = SepekanPeriodEntity(
            wulan = "Desember 2026",
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            sortOrder = 0
        )
        val lockedNota = KayuMasukEntity(
            localId = 8L,
            serverId = 244L,
            kodeNota = "TB26095-0244",
            tgl = "2026-12-14",
            weekNumber = 51,
            hariLabel = "14/12 Senin",
            wulanLabel = "Desember 2026",
            idSup = 95L,
            namaSup = "Barokah 095",
            kodeSup3Digit = "095",
            lokasi = "KECAPI",
            gudang = "KARANG ANYAR",
            asal = "Jepara",
            adminTeli = "Frendy",
            jmlPcs = 1,
            totalCbm = 0.250,
            totalRp = 400_000.0,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        val lockedLog = KayuLogEntity(
            localId = 80L,
            notaLocalId = 8L,
            kodeLog = "Y8001",
            nomerBarcode = "2500000000800",
            kayu = "Bayur",
            tipeLog = "A3",
            panjang = 200.0,
            diameter = 35.0,
            cbmLog = 0.250,
            rpBeli = 400_000.0,
            syncStatus = SyncStatus.SYNCED_LOCKED
        )
        var deletedMaster: KayuMasukEntity? = null

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PenerimaanListScreen(
                    jenisPenerimaan = PENERIMAAN_JENIS_KAYU_LOG,
                    moduleTitle = "Daftar Kayu Log",
                    session = ActiveUserSession(isLoggedIn = true, nama = "Frendy", nik = "01", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    selectedKayuType = TimberKayuFilter.BAYUR,
                    notasWithLogs = listOf(NotaWithLogs(lockedNota, listOf(lockedLog))),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onDeleteKayuMasuk = { deletedMaster = it },
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasTestTag("nota_card_8"))
        composeTestRule.onNodeWithTag("nota_card_8").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_kayu_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_delete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_locked_delete_warning_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_locked_delete_warning_ok_button").performClick()
        composeTestRule.waitForIdle()
        assertNull(deletedMaster)
    }

    @Test
    fun penerimaanKayuDetailDialog_draftNotaShowsPrintHapusTambahKayuAndXClose() {
        val period = SepekanPeriodEntity(
            wulan = "Desember 2026",
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            sortOrder = 0
        )
        val draftNota = KayuMasukEntity(
            localId = 7L,
            kodeNota = "TB26095-0007",
            tgl = "2026-12-14",
            weekNumber = 51,
            hariLabel = "14/12 Senin",
            wulanLabel = "Desember 2026",
            idSup = 95L,
            namaSup = "Barokah 095",
            kodeSup3Digit = "095",
            lokasi = "KECAPI",
            gudang = "KARANG ANYAR",
            asal = "Jepara",
            adminTeli = "Frendy",
            jmlPcs = 1,
            totalCbm = 0.250,
            totalRp = 400_000.0,
            syncStatus = SyncStatus.LOCAL_DRAFT
        )
        val draftLog = KayuLogEntity(
            localId = 70L,
            notaLocalId = 7L,
            kodeLog = "Y7001",
            nomerBarcode = "2500000000700",
            kayu = "Bayur",
            tipeLog = "A3",
            panjang = 200.0,
            diameter = 35.0,
            cbmLog = 0.250,
            rpBeli = 400_000.0,
            syncStatus = SyncStatus.LOCAL_DRAFT
        )
        var openedEditorId: Long? = null
        var deletedMaster: KayuMasukEntity? = null

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PenerimaanListScreen(
                    jenisPenerimaan = PENERIMAAN_JENIS_KAYU_LOG,
                    moduleTitle = "Daftar Kayu Log",
                    session = ActiveUserSession(isLoggedIn = true, nama = "Frendy", nik = "01", permPenerimaan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Jaringan Kantor"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    selectedKayuType = TimberKayuFilter.BAYUR,
                    notasWithLogs = listOf(NotaWithLogs(draftNota, listOf(draftLog))),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onOpenNota = { openedEditorId = it },
                    onDeleteKayuMasuk = { deletedMaster = it },
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Y7001").assertDoesNotExist()
        composeTestRule.onNodeWithTag("has_timber_grid")
            .performScrollToNode(hasTestTag("nota_card_7"))
        composeTestRule.onNodeWithTag("nota_card_7").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("penerimaan_kayu_detail_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_close_icon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_print_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_edit_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("penerimaan_detail_delete_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("Y7001").performScrollTo().assertIsDisplayed()

        // Tap Edit -> membuka editor TeliFormScreen dengan nota yang sama
        composeTestRule.onNodeWithTag("penerimaan_detail_edit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        assertEquals(7L, openedEditorId)

        // Buka lagi dan uji konfirmasi Hapus
        composeTestRule.onNodeWithTag("nota_card_7").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_detail_delete_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penerimaan_delete_confirm_button").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals(7L, deletedMaster?.localId)
    }

    @Test
    fun penerimaanKayu_deleteSyncedNota_removesMasterAndDetailsLocallyWhenNoServerIdOrViaDao() = runBlocking {
        val dao = db.timberDao()
        val masterId = dao.insertNota(
            KayuMasukEntity(
                serverId = 244L,
                kodeNota = "TB26495-0244",
                tgl = "2026-12-10",
                weekNumber = 50,
                hariLabel = "10/12 Kamis",
                wulanLabel = "Desember 2026",
                idSup = 495L,
                namaSup = "Rizka KECAPI",
                kodeSup3Digit = "495",
                lokasi = "KECAPI",
                gudang = "KECAPI",
                asal = "Pacitan",
                adminTeli = "Frendy",
                jmlPcs = 2,
                totalCbm = 0.25,
                totalRp = 362_500.0,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        dao.insertLogs(
            listOf(
                KayuLogEntity(0L, 1001L, masterId, 244L, "Y7991", "1", "Bayur", "A2", 200.0, 25.0, 0.11, 159_500.0, SyncStatus.SYNCED_LOCKED),
                KayuLogEntity(0L, 1002L, masterId, 244L, "Y7997", "2", "Bayur", "A2", 200.0, 28.0, 0.14, 203_000.0, SyncStatus.SYNCED_LOCKED)
            )
        )

        assertEquals(2, dao.getLogsForNota(masterId).size)
        assertNotNull(dao.getNotaById(masterId))

        assertEquals(2, dao.deleteAllLogsForNota(masterId))
        assertEquals(1, dao.deleteNotaByIdAnyStatus(masterId))
        assertEquals(0, dao.getLogsForNota(masterId).size)
        assertNull(dao.getNotaById(masterId))

        val draftId = dao.insertNota(
            KayuMasukEntity(
                serverId = null,
                kodeNota = "TB26495-0245",
                tgl = "2026-12-11",
                weekNumber = 50,
                hariLabel = "11/12 Jumat",
                wulanLabel = "Desember 2026",
                idSup = 495L,
                namaSup = "Rizka KECAPI",
                kodeSup3Digit = "495",
                lokasi = "KECAPI",
                gudang = "KECAPI",
                asal = "Pacitan",
                adminTeli = "Frendy",
                jmlPcs = 1,
                totalCbm = 0.11,
                totalRp = 159_500.0,
                syncStatus = SyncStatus.LOCAL_DRAFT
            )
        )
        dao.insertLog(
            KayuLogEntity(0L, null, draftId, null, "Y7999", "3", "Bayur", "A2", 200.0, 25.0, 0.11, 159_500.0, SyncStatus.LOCAL_DRAFT)
        )
        val repo = AppRepository(
            context = context,
            sessionDao = db.sessionDao(),
            supplierDao = db.supplierDao(),
            timberDao = dao,
            penerimaanDao = db.penerimaanDao(),
            penjualanDao = db.penjualanDao(),
            galaranDao = db.galaranDao(),
            papanDao = db.papanDao(),
            mdfTebalDao = db.mdfTebalDao()
        )
        val draftEntity = dao.getNotaById(draftId)!!
        val delRes = repo.deletePenerimaanKayu(draftEntity)
        assertTrue(delRes.isSuccess)
        assertEquals(1, delRes.getOrDefault(-1))
        assertNull(dao.getNotaById(draftId))
        assertEquals(0, dao.getLogsForNota(draftId).size)
    }

    @Test
    fun penjualanDao_savePenjualanKayuLocalWithDetails_replacesDetailsWithoutOrphans() = runBlocking {
        val dao = db.penjualanDao()
        val master = PenjualanEntity(
            localId = 0L,
            serverId = null,
            jenisPenjualan = PenjualanJenis.KAYU.key,
            kodeDokumen = "BK-26-901",
            tanggal = "2026-12-20",
            pembeli = "Edy Purwanto 330",
            idPeng = 330L,
            gudang = "KECAPI",
            tglGraji = "2026-12-20",
            lokasiGraji = "Kecapi",
            spesifikasi = "2 Log",
            jumlah = 0.30,
            satuan = "m³",
            nilaiRp = 480_000.0,
            catatan = "Uji simpan lokal",
            operatorNama = "Frendy",
            syncStatus = SyncStatus.READY_TO_SYNC
        )
        val initialLogs = listOf(
            PenjualanKayuLogDetailEntity(
                localId = 0L,
                serverId = 9001L,
                penjualanLocalId = 0L,
                idJualServer = null,
                kodeLog = "Z1940",
                diameter = 33.0,
                panjang = 150.0,
                cbmLog = 0.13,
                tipeLog = "A3",
                kayu = "STANDART",
                rpJual = 208_000.0
            ),
            PenjualanKayuLogDetailEntity(
                localId = 0L,
                serverId = 9002L,
                penjualanLocalId = 0L,
                idJualServer = null,
                kodeLog = "Z1941",
                diameter = 31.0,
                panjang = 200.0,
                cbmLog = 0.17,
                tipeLog = "A3",
                kayu = "STANDART",
                rpJual = 272_000.0
            )
        )

        val saved = dao.savePenjualanKayuLocalWithDetails(master, initialLogs)
        assertTrue(saved.localId > 0L)
        assertEquals(2, dao.getKayuLogDetailsForMaster(saved.localId).size)

        val updatedSaved = dao.savePenjualanKayuLocalWithDetails(
            master = saved.copy(jumlah = 0.13, nilaiRp = 208_000.0),
            logs = listOf(initialLogs.first())
        )
        assertEquals(saved.localId, updatedSaved.localId)
        val remainingLogs = dao.getKayuLogDetailsForMaster(saved.localId)
        assertEquals(1, remainingLogs.size)
        assertEquals("Z1940", remainingLogs.first().kodeLog)
        assertEquals(9001L, remainingLogs.first().serverId)
    }

    @Test
    fun jualFormScreen_rendersTopBarPicksBuyerAdminLogAndSyncs() {
        val buyers = listOf(
            FournisseurBuyerOption(
                idPeng = 330L,
                nama = "Edy Purwanto",
                displayLabel = "330-Edy Purwanto",
                usageCount = 5
            ),
            FournisseurBuyerOption(
                idPeng = 410L,
                nama = "Produksi Mentah",
                displayLabel = "410-Produksi Mentah",
                usageCount = 2
            )
        )
        val availableLogs = listOf(
            AvailableKayuLogOption(
                id = 9001L,
                kodeLog = "Z1940",
                tipeLog = "A3",
                idJual = 0L,
                diameter = 33.0,
                panjang = 150.0,
                rpJual = 208_000.0,
                kayu = "STANDART",
                cbmLog = 0.13
            )
        )

        var state by mutableStateOf(
            JualFormUiState(
                master = PenjualanEntity(
                    jenisPenjualan = PenjualanJenis.KAYU.key,
                    kodeDokumen = "BK-26-274",
                    tanggal = "2026-12-20",
                    pembeli = "",
                    spesifikasi = "0 Log",
                    jumlah = 0.0,
                    satuan = "m³",
                    nilaiRp = 0.0,
                    tglGraji = "2026-12-20",
                    gudang = "KARANG ANYAR",
                    operatorNama = "Afid"
                ),
                allBuyers = buyers,
                adminTeliOptions = listOf("Frendy", "Budi"),
                availableLogs = availableLogs
            )
        )
        var syncTriggered = false

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                JualFormContent(
                    uiState = state,
                    session = ActiveUserSession(
                        isLoggedIn = true,
                        nama = "Afid",
                        nik = "001",
                        permPenerimaan = true,
                        permPenjualan = true
                    ),
                    config = SessionAndConfigEntity(alamatPerusahaan = "PT Pijar Sukma"),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.WAN_KNOCKED,
                        detailMessage = "Terhubung"
                    ),
                    onHomeClick = {},
                    onLogoutClick = {},
                    onOpenBuyerPicker = {},
                    onSearchBuyers = { q -> state = state.copy(buyerQuery = q) },
                    onRefreshBuyers = {},
                    onSelectBuyer = { opt ->
                        state = state.copy(
                            master = state.master.copy(idPeng = opt.idPeng, pembeli = opt.nama)
                        )
                    },
                    onSelectFilterKayu = { kayu ->
                        state = state.copy(selectedFilterKayu = kayu)
                    },
                    onUpdateHeaderFields = { kode, tgl, tglGraji, gudang, lokasi, cat ->
                        state = state.copy(
                            master = state.master.copy(
                                kodeDokumen = kode ?: state.master.kodeDokumen,
                                tanggal = tgl ?: state.master.tanggal,
                                tglGraji = tglGraji ?: state.master.tglGraji,
                                gudang = gudang ?: state.master.gudang,
                                lokasiGraji = lokasi ?: state.master.lokasiGraji,
                                catatan = cat ?: state.master.catatan
                            )
                        )
                    },
                    onUpdateAdminTeli = { adm ->
                        state = state.copy(master = state.master.copy(operatorNama = adm))
                    },
                    onRefreshAdminTeli = {},
                    onOpenAvailableLogPicker = {},
                    onSearchAvailableLogs = { q -> state = state.copy(availableLogQuery = q) },
                    onRefreshAvailableLogs = {},
                    onAddLogOption = { opt ->
                        state = state.copy(logs = state.logs + opt.toDetailEntity())
                    },
                    onRemoveLogItem = { idx ->
                        val next = state.logs.toMutableList().apply { removeAt(idx) }
                        state = state.copy(logs = next)
                    },
                    onSaveLocal = {},
                    onSyncOnline = { syncTriggered = true },
                    onDeleteNota = {},
                    onClearMessage = {}
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("jual_form_screen").assertIsDisplayed()
        composeTestRule.onNodeWithText("Nota Baru : Penjualan Kayu Log").assertIsDisplayed()

        // Default jenis kayu adalah BAYUR dan menggantikan Penerima / Gudang
        assertEquals("BAYUR", state.selectedFilterKayu)
        composeTestRule.onNodeWithTag("jual_filter_kayu_combobox").performScrollTo().assertTextContains("BAYUR")
        composeTestRule.onNodeWithTag("jual_filter_kayu_combobox").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("jual_filter_kayu_option_standart").performScrollTo().assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        assertEquals("STANDART", state.selectedFilterKayu)

        // Pilih pembeli dari akses.fournisseur (Ref-Nama -> id_peng)
        composeTestRule.onNodeWithTag("jual_pick_buyer_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("jual_buyer_option_330").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        // Isi manual admin_teli
        composeTestRule.onNodeWithTag("jual_admin_input").performScrollTo().performTextReplacement("Frendy")
        composeTestRule.waitForIdle()

        // Tambahkan detail log dari produksi.kayu_log where id_jual = 0 & kayu = STANDART
        composeTestRule.onNodeWithTag("jual_form_scroll_list")
            .performScrollToNode(hasTestTag("jual_add_log_button"))
        composeTestRule.onNodeWithText("Tambah Kayu Log (STANDART)").assertIsDisplayed()
        composeTestRule.onNodeWithTag("jual_add_log_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Filter: id_jual = 0 & kayu = STANDART").assertIsDisplayed()
        composeTestRule.onNodeWithTag("jual_available_log_9001").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("jual_form_scroll_list")
            .performScrollToNode(hasTestTag("jual_log_row_0"))
        composeTestRule.onNodeWithTag("jual_log_row_0").assertIsDisplayed()

        // Kirim & Kunci
        composeTestRule.onNodeWithTag("jual_form_scroll_list")
            .performScrollToNode(hasTestTag("jual_sync_lock_button"))
        composeTestRule.onNodeWithTag("jual_sync_lock_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue(syncTriggered)
        assertEquals(330L, state.master.idPeng)
        assertEquals("Edy Purwanto", state.master.pembeli)
        assertEquals("Frendy", state.master.operatorNama)
        assertEquals(1, state.logs.size)
        assertEquals("Z1940", state.logs.first().kodeLog)
        assertEquals(9001L, state.logs.first().serverId)
        assertEquals(0.13, state.logs.first().cbmLog, 0.001)
        assertEquals(208_000.0, state.logs.first().rpJual, 0.01)
    }

    @Test
    fun penjualanListScreen_kayuLog_navigatesToJualFormScreenOnAddAndDraftClick() {
        val period = SepekanPeriodEntity("Desember 2026", "2026-12-01", "2026-12-31", 0)
        val draft = PenjualanEntity(
            localId = 42L,
            jenisPenjualan = PenjualanJenis.KAYU.key,
            kodeDokumen = "BK-26-300",
            tanggal = "2026-12-20",
            pembeli = "Edy Purwanto",
            idPeng = 330L,
            gudang = "KECAPI",
            spesifikasi = "1 Log",
            jumlah = 0.13,
            satuan = "m³",
            nilaiRp = 208_000.0,
            syncStatus = SyncStatus.LOCAL_DRAFT
        )
        var addTriggered = false
        var openedLocalId = -1L

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                PenjualanListScreen(
                    jenisPenjualan = PenjualanJenis.KAYU.key,
                    moduleTitle = "Penjualan Kayu Log",
                    session = ActiveUserSession(isLoggedIn = true, nama = "Afid", nik = "001", permPenjualan = true),
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.WAN_KNOCKED,
                        detailMessage = "Terhubung"
                    ),
                    periods = listOf(period),
                    selectedPeriod = period,
                    items = listOf(draft),
                    isRefreshing = false,
                    onSelectPeriod = {},
                    onRefresh = {},
                    onSyncAllReady = {},
                    onSaveItem = {},
                    onLockItem = {},
                    onDeleteItem = {},
                    onHomeClick = {},
                    onLogoutClick = {},
                    kayuDetailBundles = listOf(PenjualanWithKayuLogs(master = draft, logs = emptyList())),
                    onAddKayuJual = { addTriggered = true },
                    onOpenKayuJualForm = { openedLocalId = it }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("penjualan_add_button").performClick()
        assertTrue(addTriggered)

        composeTestRule.onNodeWithTag("penjualan_kayu_card_42").performClick()
        assertEquals(42L, openedLocalId)
    }

    @Test
    fun penjualanKayu_codeGenerationUsesGkFor232BkOtherwiseAndLatestAdminTeli() = runBlocking {
        val dao = db.penjualanDao()
        dao.upsert(
            PenjualanEntity(
                localId = 0L,
                serverId = 580L,
                jenisPenjualan = PenjualanJenis.KAYU.key,
                kodeDokumen = "BK-26-330",
                tanggal = "2026-12-10",
                pembeli = "Edy Purwanto",
                idPeng = 330L,
                spesifikasi = "1 Log",
                jumlah = 0.13,
                satuan = "m³",
                nilaiRp = 208_000.0,
                operatorNama = "Budi",
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )
        dao.upsert(
            PenjualanEntity(
                localId = 0L,
                serverId = 588L,
                jenisPenjualan = PenjualanJenis.KAYU.key,
                kodeDokumen = "GK-26-335",
                tanggal = "2026-12-18",
                pembeli = "Produksi Mentah",
                idPeng = 232L,
                spesifikasi = "2 Log",
                jumlah = 0.30,
                satuan = "m³",
                nilaiRp = 480_000.0,
                operatorNama = "Frendy",
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        )

        val repo = AppRepository(
            context = context,
            sessionDao = db.sessionDao(),
            supplierDao = db.supplierDao(),
            timberDao = db.timberDao(),
            penerimaanDao = db.penerimaanDao(),
            penjualanDao = dao,
            galaranDao = db.galaranDao(),
            papanDao = db.papanDao(),
            mdfTebalDao = db.mdfTebalDao()
        )

        assertEquals("Frendy", dao.getLatestOperatorByJenis(PenjualanJenis.KAYU.key))
        assertTrue(repo.fetchLatestPenjualanAdminTeli().isNotBlank())
        val gkCode = repo.generateNextPenjualanKayuCode("2026-12-21", idPeng = 232L)
        val bkCode = repo.generateNextPenjualanKayuCode("2026-12-21", idPeng = 330L)
        assertTrue("Expected GK-26- prefix, got $gkCode", gkCode.startsWith("GK-26-"))
        assertTrue("Expected BK-26- prefix, got $bkCode", bkCode.startsWith("BK-26-"))
        assertEquals(gkCode.substringAfterLast('-'), bkCode.substringAfterLast('-'))
        assertTrue((gkCode.substringAfterLast('-').toIntOrNull() ?: 0) >= 336)
    }

    @Test
    fun generateNextKodeLog_filtersByKayuAndPreservesPrefix() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val appDb = AppDatabase.getInstance(appContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            appDb.clearAllTables()
        }
        val offlineConfig = SessionAndConfigEntity(
            useCustomServer = true,
            customServerHost = "127.0.0.1",
            customServerPort = 65432
        )
        appDb.sessionDao().upsertConfig(offlineConfig)
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "127.0.0.1",
            customPort = 65432
        )
        try {
            val notaId = appDb.timberDao().insertNota(
                KayuMasukEntity(
                    kodeNota = "TB26495-0300",
                    tgl = "2026-12-21",
                    weekNumber = 52,
                    hariLabel = "21/12 Senin",
                    wulanLabel = "Desember 2026",
                    idSup = 495L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = "KECAPI",
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            appDb.timberDao().insertLogs(
                listOf(
                    KayuLogEntity(
                        notaLocalId = notaId,
                        kodeLog = "M5939",
                        nomerBarcode = "2600000000018",
                        kayu = "Bayur",
                        tipeLog = "A3",
                        panjang = 200.0,
                        diameter = 35.0,
                        cbmLog = 0.21,
                        rpBeli = 210_000.0
                    ),
                    KayuLogEntity(
                        notaLocalId = notaId,
                        kodeLog = "J9999",
                        nomerBarcode = "2600000000025",
                        kayu = "Jati",
                        tipeLog = "A3",
                        panjang = 200.0,
                        diameter = 35.0,
                        cbmLog = 0.21,
                        rpBeli = 210_000.0
                    )
                )
            )
            val repo = AppRepository(
                context = appContext,
                sessionDao = appDb.sessionDao(),
                supplierDao = appDb.supplierDao(),
                timberDao = appDb.timberDao(),
                penerimaanDao = appDb.penerimaanDao(),
                penjualanDao = appDb.penjualanDao(),
                galaranDao = appDb.galaranDao(),
                papanDao = appDb.papanDao(),
                mdfTebalDao = appDb.mdfTebalDao()
            )
            assertEquals("M5940", repo.generateNextKodeLog("Bayur"))
            assertEquals("J10000", repo.generateNextKodeLog("Jati"))
            assertEquals("Z0001", repo.generateNextKodeLog("Mahoni"))
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appDb.clearAllTables()
            }
            DatabaseHelpers.updateActiveServerConfig(
                useCustomServer = false,
                customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
                customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
            )
        }
    }

    @Test
    fun appDatabase_migration16To17_addsGalaranDetailColumns() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name("migration_16_17_test.db")
                .callback(object : SupportSQLiteOpenHelper.Callback(16) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE galaran_graji (
                                localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                                serverId INTEGER,
                                paletLocalId INTEGER NOT NULL,
                                idPaletServer INTEGER,
                                kodePapan TEXT NOT NULL,
                                tValue REAL NOT NULL DEFAULT 0.0,
                                la REAL NOT NULL DEFAULT 0.0,
                                lb REAL NOT NULL DEFAULT 0.0,
                                ta REAL NOT NULL DEFAULT 0.0,
                                tb REAL NOT NULL DEFAULT 0.0,
                                hargaRibuan REAL NOT NULL DEFAULT 0.0,
                                ukuran TEXT NOT NULL DEFAULT '',
                                cbm REAL NOT NULL DEFAULT 0.0,
                                kayu TEXT NOT NULL DEFAULT 'Galaran',
                                urutU1 INTEGER NOT NULL DEFAULT 0,
                                syncStatus TEXT NOT NULL DEFAULT 'LOCAL_DRAFT'
                            )
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )
        helper.use {
            val sqlDb = it.writableDatabase
            AppDatabase.MIGRATION_16_17.migrate(sqlDb)
            sqlDb.query("PRAGMA table_info(galaran_graji)").use { cursor ->
                val cols = mutableSetOf<String>()
                while (cursor.moveToNext()) {
                    cols.add(cursor.getString(cursor.getColumnIndexOrThrow("name")))
                }
                assertTrue(cols.containsAll(listOf("idLogServer", "kodeLog", "pJadi", "lJadi", "tJadi")))
            }
        }
    }

    @Test
    fun fetchAvailableGalaranKayuLogs_filtersGalaranWithRemainingCbm() = runBlocking {
        val appContext = ApplicationProvider.getApplicationContext<Context>()
        val appDb = AppDatabase.getInstance(appContext)
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            appDb.clearAllTables()
        }
        val offlineConfig = SessionAndConfigEntity(
            useCustomServer = true,
            customServerHost = "127.0.0.1",
            customServerPort = 65432
        )
        appDb.sessionDao().upsertConfig(offlineConfig)
        DatabaseHelpers.updateActiveServerConfig(
            useCustomServer = true,
            customHost = "127.0.0.1",
            customPort = 65432
        )
        try {
            val notaId = appDb.timberDao().insertNota(
                KayuMasukEntity(
                    kodeNota = "TG26495-0301",
                    tgl = "2026-12-22",
                    weekNumber = 52,
                    hariLabel = "22/12 Selasa",
                    wulanLabel = "Desember 2026",
                    idSup = 495L,
                    namaSup = "Rizka 495",
                    kodeSup3Digit = "495",
                    lokasi = "KECAPI",
                    gudang = "KECAPI",
                    asal = "Jepara",
                    adminTeli = "Fico"
                )
            )
            appDb.timberDao().insertLogs(
                listOf(
                    KayuLogEntity(
                        serverId = 201L,
                        notaLocalId = notaId,
                        kodeLog = "G0201",
                        nomerBarcode = "2600000000201",
                        kayu = "Galaran",
                        tipeLog = "A3",
                        panjang = 200.0,
                        diameter = 35.0,
                        cbmLog = 0.25,
                        rpBeli = 250_000.0
                    ),
                    KayuLogEntity(
                        serverId = 202L,
                        notaLocalId = notaId,
                        kodeLog = "G0202",
                        nomerBarcode = "2600000000202",
                        kayu = "Galaran",
                        tipeLog = "A3",
                        panjang = 200.0,
                        diameter = 35.0,
                        cbmLog = 0.10,
                        rpBeli = 100_000.0
                    ),
                    KayuLogEntity(
                        serverId = 203L,
                        notaLocalId = notaId,
                        kodeLog = "Y0203",
                        nomerBarcode = "2600000000203",
                        kayu = "Bayur",
                        tipeLog = "A3",
                        panjang = 200.0,
                        diameter = 35.0,
                        cbmLog = 0.30,
                        rpBeli = 300_000.0
                    )
                )
            )
            val paletId = appDb.galaranDao().insertPalet(
                GalaranPaletEntity(
                    kodePalet = "G219",
                    tglPalet = "2026-12-22",
                    admin = "Fico"
                )
            )
            appDb.galaranDao().insertItems(
                listOf(
                    GalaranItemEntity(
                        paletLocalId = paletId,
                        idLogServer = 201L,
                        kodeLog = "G0201",
                        kodePapan = "1G219",
                        cbm = 0.10
                    ),
                    GalaranItemEntity(
                        paletLocalId = paletId,
                        idLogServer = 202L,
                        kodeLog = "G0202",
                        kodePapan = "2G219",
                        cbm = 0.12
                    )
                )
            )
            val repo = AppRepository(
                context = appContext,
                sessionDao = appDb.sessionDao(),
                supplierDao = appDb.supplierDao(),
                timberDao = appDb.timberDao(),
                penerimaanDao = appDb.penerimaanDao(),
                penjualanDao = appDb.penjualanDao(),
                galaranDao = appDb.galaranDao(),
                papanDao = appDb.papanDao(),
                mdfTebalDao = appDb.mdfTebalDao()
            )
            val available = repo.fetchAvailableGalaranKayuLogs()
            assertEquals(1, available.size)
            assertEquals(201L, available.first().idLog)
            assertEquals("G0201", available.first().kodeLog)
            assertEquals(0.15, available.first().sisaCbm, 0.0001)
        } finally {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                appDb.clearAllTables()
            }
            DatabaseHelpers.updateActiveServerConfig(
                useCustomServer = false,
                customHost = DatabaseHelpers.DEFAULT_LOCAL_PC_HOST,
                customPort = DatabaseHelpers.DEFAULT_LOCAL_PC_PORT
            )
        }
    }

    @Test
    fun `rebusan mappers normalize dates and filter by selected period`() {
        val planningDecDone = com.example.ui.viewmodel.mapRebusPlanningRow(
            mapOf(
                "ID" to "10",
                "stt" to "1",
                "tugas" to "Sawmill",
                "catatan" to "Prioritas pagi",
                "mulai" to "10:00:00",
                "selesei" to "12:15:30",
                "durasi" to "8130",
                "fotoada" to "1",
                "tgl" to "2026-12-21",
                "foto1" to "foto_a.jpg",
                "foto2" to ""
            )
        )
        val planningDecPending = com.example.ui.viewmodel.mapRebusPlanningRow(
            mapOf(
                "ID" to "12",
                "st" to "1",
                "stt" to "0",
                "tugas" to "Ripsaw",
                "tgl" to "2026-12-22",
                "mulai" to "08:00:00",
                "selesei" to "09:00:00",
                "fotoada" to "0"
            )
        )
        val planningNov = com.example.ui.viewmodel.mapRebusPlanningRow(
            mapOf(
                "ID" to "11",
                "stt" to "0",
                "tugas" to "Langsir log",
                "tgl" to "2026-11-15",
                "mulai" to "08:00:00",
                "selesei" to "09:00:00"
            )
        )
        assertEquals("2026-12-21", planningDecDone.tanggal)
        assertEquals("21/12/2026", planningDecDone.tanggalDisplay)
        assertTrue(planningDecDone.statusDone)
        assertEquals(1, planningDecDone.stt)
        assertEquals("02:15:30", planningDecDone.durasiDisplay)
        assertTrue(planningDecDone.hasFoto)
        // stt=0 must override st=1
        assertFalse(planningDecPending.statusDone)
        assertEquals(0, planningDecPending.stt)
        assertEquals("01:00:00", planningDecPending.durasiDisplay)
        assertFalse(planningDecPending.hasFoto)
        assertFalse(planningNov.statusDone)

        val harianJan = com.example.ui.viewmodel.mapRebusanHarianRow(
            mapOf(
                "id" to "20",
                "foto_ada" to "1",
                "photo1" to "p1.jpg",
                "kegiatan" to "Rebus Balok",
                "jam_mulai" to "21/1/2026 15.50.00",
                "jam_selesai" to "21/1/2026 18.00.00",
                "cbm" to "1.5",
                "orang" to "3",
                "ket" to "Oven 2",
                "durasi" to "7800"
            )
        )
        val harianDec = com.example.ui.viewmodel.mapRebusanHarianRow(
            mapOf(
                "id" to "21",
                "foto_ada" to "0",
                "photo1" to "",
                "photo2" to "",
                "kegiatan" to "Bongkar Rebusan",
                "tgl" to "2026-12-21",
                "jam_mulai" to "07:30:00",
                "jam_selesai" to "08:35:30",
                "cbm" to "2.346",
                "orang" to "4",
                "ket" to "Selesai"
            )
        )
        assertEquals("2026-01-21", harianJan.tanggal)
        assertEquals("21/01/2026", harianJan.tanggalDisplay)
        assertTrue(harianJan.hasFoto)
        assertEquals("1,50", harianJan.cbmDisplay)
        assertEquals("02:10:00", harianJan.durasiDisplay)
        assertEquals("3", harianJan.orang)
        assertFalse(harianDec.hasFoto)
        assertEquals("2,35", harianDec.cbmDisplay)
        assertEquals("01:05:30", harianDec.durasiDisplay)

        val decPeriod = SepekanPeriodEntity(
            wulan = "Desember 2026",
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            sortOrder = 0
        )
        val stateBelum = com.example.ui.viewmodel.RebusanUiState(
            selectedPlanningTab = com.example.ui.viewmodel.PlanningChecklistTab.BELUM_CHECKLIST,
            periods = listOf(decPeriod),
            selectedPeriod = decPeriod,
            planningRows = listOf(planningDecDone, planningDecPending, planningNov),
            harianRows = listOf(harianJan, harianDec)
        )
        assertEquals(1, stateBelum.belumChecklistCount)
        assertEquals(1, stateBelum.checklistCount)
        assertEquals(listOf(planningDecPending), stateBelum.filteredPlanningRows)
        assertEquals(3600L, stateBelum.totalPlanningDurasiDetik)
        assertEquals(listOf(harianDec), stateBelum.filteredHarianRows)
        assertEquals(2.346, stateBelum.totalHarianCbm, 0.0001)

        val stateChecklist = stateBelum.copy(
            selectedPlanningTab = com.example.ui.viewmodel.PlanningChecklistTab.CHECKLIST
        )
        assertEquals(listOf(planningDecDone), stateChecklist.filteredPlanningRows)
        assertEquals(8130L, stateChecklist.totalPlanningDurasiDetik)

        val searched = stateChecklist.copy(searchQuery = "selesai")
        assertTrue(searched.filteredPlanningRows.isEmpty())
        assertEquals(listOf(harianDec), searched.filteredHarianRows)

        // Verify jam_selesei + gbr1/gbr2 mapping, time normalization, and Drive helper naming
        val harianGbr = com.example.ui.viewmodel.mapRebusanHarianRow(
            mapOf(
                "id" to "1",
                "kegiatan" to "OBAT LOG",
                "tgl" to "2026-12-29",
                "jam_mulai" to "2026-12-29 08:37:44",
                "jam_selesei" to "2026-12-29 09:07:44",
                "mulai" to "08:37:44",
                "selesei" to "09:07:44",
                "gbr1" to "1.FOTO 1.083744.jpg",
                "gbr2" to "1.FOTO 2.083744.jpg",
                "photo1" to "https://drive.google.com/file/d/1J1mzoH_RPTmJz80-Ldk8-VAfSURx-PZP/view?usp=drivesdk",
                "photo2" to ""
            )
        )
        assertTrue(harianGbr.hasFoto)
        assertEquals("1.FOTO 1.083744.jpg", harianGbr.gbr1)
        assertEquals("1.FOTO 2.083744.jpg", harianGbr.gbr2)
        assertEquals("00:30:00", harianGbr.durasiDisplay)
        assertEquals("08:37:44", com.example.ui.viewmodel.normalizeTimeHhMmSs("08.37.44", "00:00:00"))
        assertEquals("08:37:00", com.example.ui.viewmodel.normalizeTimeHhMmSs("08:37", "00:00:00"))
        assertEquals(
            "1.FOTO 1.083744.jpg",
            com.example.helpers.GoogleDriveUploadHelper.buildRebusanPhotoFileName(1L, "FOTO 1", "08:37:44", "jpg")
        )
        assertEquals(
            "https://drive.google.com/file/d/abc123/view?usp=drivesdk",
            com.example.helpers.GoogleDriveUploadHelper.buildDriveViewUrl("abc123")
        )
        assertEquals(
            "1.FOTO 1.",
            com.example.helpers.GoogleDriveUploadHelper.buildRebusanPhotoPrefix(1L, "FOTO 1")
        )
        assertEquals(
            "1J1mzoH_RPTmJz80-Ldk8-VAfSURx-PZP",
            com.example.helpers.GoogleDriveUploadHelper.extractDriveFileId(
                "https://drive.google.com/file/d/1J1mzoH_RPTmJz80-Ldk8-VAfSURx-PZP/view?usp=drivesdk"
            )
        )
        assertEquals(
            "xyz_987",
            com.example.helpers.GoogleDriveUploadHelper.extractDriveFileId(
                "https://drive.google.com/open?id=xyz_987"
            )
        )
        assertEquals(
            null,
            com.example.helpers.GoogleDriveUploadHelper.extractDriveFileId("not-a-drive-url")
        )
        assertEquals(
            listOf(
                "https://drive.google.com/thumbnail?id=abc123&sz=w800",
                "https://lh3.googleusercontent.com/d/abc123=w800",
                "https://drive.google.com/uc?export=view&id=abc123"
            ),
            com.example.helpers.GoogleDriveUploadHelper.buildDriveImageCandidateUrls(
                "https://drive.google.com/file/d/abc123/view?usp=drivesdk"
            )
        )
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-xhdpi")
    fun `rebusan screen displays two tabs required columns and add dialog`() {
        val period = SepekanPeriodEntity(
            wulan = "Desember 2026",
            tglAwal = "2026-12-01",
            tglAkhir = "2026-12-31",
            sortOrder = 0
        )
        val planningPending = com.example.ui.viewmodel.RebusPlanningRow(
            id = 1L,
            tanggal = "2026-12-22",
            tanggalDisplay = "22/12/2026",
            statusDone = false,
            stt = 0,
            namaTugas = "Ripsaw",
            catatan = "Menunggu",
            waktuMulai = "08.00.00",
            waktuSelesai = "09.00.00",
            durasiDetik = 3600L,
            fotoAdaFlag = 0
        )
        val planningDone = com.example.ui.viewmodel.RebusPlanningRow(
            id = 2L,
            tanggal = "2026-12-21",
            tanggalDisplay = "21/12/2026",
            statusDone = true,
            stt = 1,
            namaTugas = "Sawmill",
            catatan = "Shift pagi",
            waktuMulai = "10.00.00",
            waktuSelesai = "12.15.30",
            durasiDetik = 8130L,
            fotoAdaFlag = 1
        )
        val harianRow = com.example.ui.viewmodel.RebusanHarianRow(
            id = 3L,
            tanggal = "2026-12-21",
            tanggalDisplay = "21/12/2026",
            fotoAdaFlag = 1,
            jenisPekerjaan = "Rebus Papan",
            waktuMulai = "21/12/2026 08.00.00",
            waktuSelesai = "21/12/2026 09.05.30",
            cbm = 2.35,
            orang = "2",
            keterangan = "Normal",
            durasiDetik = 3930L
        )
        val session = ActiveUserSession(isLoggedIn = true, userName = "Tester")
        var uiState by mutableStateOf(
            com.example.ui.viewmodel.RebusanUiState(
                selectedTab = com.example.ui.viewmodel.RebusanTab.PLANNING_SAWMILL,
                selectedPlanningTab = com.example.ui.viewmodel.PlanningChecklistTab.BELUM_CHECKLIST,
                periods = listOf(period),
                selectedPeriod = period,
                planningRows = listOf(planningPending, planningDone),
                harianRows = listOf(harianRow)
            )
        )

        composeTestRule.setContent {
            KayuKaranganyarTheme {
                com.example.ui.screens.RebusanContent(
                    uiState = uiState,
                    session = session,
                    connectionState = DatabaseHelpers.ConnectionProbeResult(
                        routeMode = DatabaseHelpers.NetworkRouteMode.LAN_DIRECT,
                        detailMessage = "Terhubung"
                    ),
                    onSelectTab = { uiState = uiState.copy(selectedTab = it) },
                    onSelectPlanningTab = { uiState = uiState.copy(selectedPlanningTab = it) },
                    onSelectPeriod = { uiState = uiState.copy(selectedPeriod = it) },
                    onSearchQueryChange = { uiState = uiState.copy(searchQuery = it) },
                    onRefresh = {},
                    onSavePlanning = {},
                    onTogglePlanningStatus = {},
                    onDeletePlanning = {},
                    onSaveHarian = {},
                    onDeleteHarian = {},
                    onDismissMessage = {},
                    onHomeClick = {},
                    onLogoutClick = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Verify top 2 tabs share equal width
        val topLeftBounds = composeTestRule.onNodeWithTag("rebusan_tab_planning").getUnclippedBoundsInRoot()
        val topRightBounds = composeTestRule.onNodeWithTag("rebusan_tab_harian").getUnclippedBoundsInRoot()
        assertEquals(
            (topLeftBounds.right - topLeftBounds.left).value,
            (topRightBounds.right - topRightBounds.left).value,
            1.5f
        )

        // Verify bottom 2 tabs on Planning Sawmill share equal width
        val bottomLeftBounds = composeTestRule.onNodeWithTag("rebusan_planning_tab_belum").assertIsDisplayed().getUnclippedBoundsInRoot()
        val bottomRightBounds = composeTestRule.onNodeWithTag("rebusan_planning_tab_checklist").assertIsDisplayed().getUnclippedBoundsInRoot()
        assertEquals(
            (bottomLeftBounds.right - bottomLeftBounds.left).value,
            (bottomRightBounds.right - bottomRightBounds.left).value,
            1.5f
        )

        // Belum Checklist (stt = 0) is active by default with 5 compact columns & Durasi summary
        composeTestRule.onNodeWithTag("rebusan_planning_grid").assertIsDisplayed()
        listOf("Cek", "Tugas", "Catatan", "Durasi", "Foto")
            .forEach { header ->
                composeTestRule.onNodeWithText(header, useUnmergedTree = true).assertIsDisplayed()
            }
        composeTestRule.onNodeWithText("Belum Checklist: 1 Tugas • Belum 1 • Selesai 1 • Durasi 01:00:00", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Ripsaw", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("01:00:00", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Sawmill", useUnmergedTree = true).assertDoesNotExist()

        // Switch bottom tab to Checklist (stt = 1)
        composeTestRule.onNodeWithTag("rebusan_planning_tab_checklist").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Checklist: 1 Tugas • Belum 1 • Selesai 1 • Durasi 02:15:30", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Sawmill", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("02:15:30", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Ripsaw", useUnmergedTree = true).assertDoesNotExist()

        // Open + Tambah dialog on Planning tab
        composeTestRule.onNodeWithTag("rebusan_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rebusan_planning_form_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText("Batal").performClick()
        composeTestRule.waitForIdle()

        // Switch to Input Harian Sawmill tab & verify bottom Planning tabs are hidden + 6 compact columns + Total CBM summary
        composeTestRule.onNodeWithTag("rebusan_tab_harian").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rebusan_planning_bottom_tabs").assertDoesNotExist()
        composeTestRule.onNodeWithTag("rebusan_harian_grid").assertIsDisplayed()
        listOf("Foto", "Tugas", "Keterangan", "CBM", "Orang", "Durasi")
            .forEach { header ->
                composeTestRule.onNodeWithText(header, useUnmergedTree = true).assertIsDisplayed()
            }
        composeTestRule.onNodeWithText("1 Aktivitas • 2 Orang • Total CBM 2,35", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("Rebus Papan", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("2,35", useUnmergedTree = true).assertIsDisplayed()
        composeTestRule.onNodeWithText("01:05:30", useUnmergedTree = true).assertIsDisplayed()

        // Open + Tambah dialog on Input Harian tab
        composeTestRule.onNodeWithTag("rebusan_add_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("rebusan_harian_form_dialog").assertIsDisplayed()

        // Ada Foto / Kategori field removed; time pickers & camera/gallery photo pickers exist
        composeTestRule.onNodeWithText("Ada Foto / Kategori", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Foto 1 (URL/Path)", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("Foto 2 (URL/Path)", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("rebusan_harian_mulai_picker").assertExists()
        composeTestRule.onNodeWithTag("rebusan_harian_selesai_picker").assertExists()
        composeTestRule.onNodeWithTag("rebusan_harian_foto1_camera").assertExists()
        composeTestRule.onNodeWithTag("rebusan_harian_foto1_gallery").assertExists()
        composeTestRule.onNodeWithTag("rebusan_harian_foto2_camera").assertExists()
        composeTestRule.onNodeWithTag("rebusan_harian_foto2_gallery").assertExists()

        // Open Jenis Pekerjaan multi-select checkbox dialog
        composeTestRule.onNodeWithTag("rebusan_harian_jenis_input").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("jenis_pekerjaan_picker_dialog").assertIsDisplayed()
        listOf("OBAT LOG", "OBAT PAPAN", "OVEN", "KEGIATAN LAINNYA", "MASALAH")
            .forEach { option ->
                composeTestRule.onNodeWithText(option, useUnmergedTree = true).assertIsDisplayed()
            }
        composeTestRule.onNodeWithTag("jenis_pekerjaan_select_all").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("jenis_pekerjaan_done").assertIsDisplayed().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(
            "OBAT LOG, OBAT PAPAN, OVEN, KEGIATAN LAINNYA, MASALAH",
            useUnmergedTree = true
        ).assertIsDisplayed()
    }
}
