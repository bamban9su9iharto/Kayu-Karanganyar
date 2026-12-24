package com.example

import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.helpers.AppHelpers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pengujian unit untuk helper kalkulasi kubikasi kayu, penomoran nota/log,
 * barcode 13 digit, dan validasi isian wajib (*) sebelum sinkronisasi MySQL.
 */
class ExampleUnitTest {

    @Test
    fun cbmCalculation_matchesFallbackFormulaAndNeverZeroForPositiveDimensions() {
        // D = 24, P = 260 -> (24 * 24 * 260) / 200_000 = 0.7488
        val cbm = AppHelpers.calculateCbmLog(panjangM = 260.0, diameterCm = 24.0)
        assertEquals(0.7488, cbm, 0.0001)

        // D = 35, P = 200 -> (35 * 35 * 200) / 200_000 = 1.225
        val defaultCbm = AppHelpers.calculateCbmLog(panjangM = 200.0, diameterCm = 35.0)
        assertEquals(1.225, defaultCbm, 0.0001)

        // Dimensi kecil positif tidak boleh menghasilkan 0 agar perkalian harga selalu valid
        val smallCbm = AppHelpers.calculateCbmLog(panjangM = 1.0, diameterCm = 1.0)
        assertTrue(smallCbm > 0.0)

        assertEquals(0.0, AppHelpers.calculateCbmLog(panjangM = 0.0, diameterCm = 35.0), 0.0001)
        assertEquals(0.0, AppHelpers.calculateCbmLog(panjangM = 200.0, diameterCm = 0.0), 0.0001)
    }

    @Test
    fun cbmRoundUp2_formatAndHargaCalculation_areExactAndAvoidFloatDrift() {
        assertEquals(0.0, AppHelpers.roundUpCbm2(0.0), 0.0001)
        assertEquals(0.14, AppHelpers.roundUpCbm2(0.14), 0.0001)
        assertEquals(0.15, AppHelpers.roundUpCbm2(0.1401), 0.0001)
        assertEquals(0.12, AppHelpers.roundUpCbm2(0.118), 0.0001)
        assertEquals(0.22, AppHelpers.roundUpCbm2(0.215), 0.0001)
        assertEquals(1.23, AppHelpers.roundUpCbm2(1.225), 0.0001)
        assertEquals(0.01, AppHelpers.roundUpCbm2(0.0001), 0.0001)

        assertEquals("0,00", AppHelpers.formatCbmId(0.0))
        assertEquals("0,14", AppHelpers.formatCbmId(0.14))
        assertEquals("0,15", AppHelpers.formatCbmId(0.1401))
        assertEquals("0,12", AppHelpers.formatCbmId(0.118))
        assertEquals("1,23", AppHelpers.formatCbmId(1.225))

        // Penjumlahan bebas drift floating-point (0.1 + 0.2 tidak menjadi 0.31)
        assertEquals(0.30, AppHelpers.sumCbmRoundUp2(listOf(0.1, 0.2)), 0.0001)
        // Tiap log dibulatkan ke atas 2 desimal dulu (0.111 -> 0.12, 0.111 -> 0.12 => 0.24)
        assertEquals(0.24, AppHelpers.sumCbmRoundUp2(listOf(0.111, 0.111)), 0.0001)

        // Harga dihitung dari CBM yang sudah dibulatkan ke atas 2 desimal terlebih dahulu
        assertEquals(2_460_000.0, AppHelpers.calculateHargaFromCbm(1.225, 2_000_000.0), 0.01)
        assertEquals(440_000.0, AppHelpers.calculateHargaFromCbm(0.215, 2_000_000.0), 0.01)
        assertEquals(140_000.0, AppHelpers.calculateHargaFromCbm(0.14, 1_000_000.0), 0.01)
        assertEquals(150_000.0, AppHelpers.calculateHargaFromCbm(0.1401, 1_000_000.0), 0.01)
        assertEquals(0.0, AppHelpers.calculateHargaFromCbm(0.0, 2_000_000.0), 0.01)

        // Rumus Kempleng: (D * P * panjangKayu) / 1_000_000
        assertEquals(0.7, AppHelpers.calculateCbmLogKempleng(panjang = 200.0, diameter = 35.0, panjangKayu = 100.0), 0.0001)
        assertEquals(0.707, AppHelpers.calculateCbmLogKempleng(panjang = 200.0, diameter = 35.0, panjangKayu = 101.0), 0.0001)
        assertEquals(0.71, AppHelpers.roundUpCbm2(AppHelpers.calculateCbmLogKempleng(200.0, 35.0, 101.0)), 0.0001)
        assertEquals(0.0, AppHelpers.calculateCbmLogKempleng(panjang = 200.0, diameter = 35.0, panjangKayu = 0.0), 0.0001)
    }

    @Test
    fun notaAndKodeLogFormatting_areCorrect() {
        assertEquals("TK26015-0007", AppHelpers.buildNotaCode("26", "15", 7))
        assertEquals("Y0042", AppHelpers.buildKodeLog("Bayur", 42))
        assertEquals("Z0009", AppHelpers.buildKodeLog("Mahoni", 9))
        assertEquals("J0123", AppHelpers.buildKodeLog("Jati", 123))
    }

    @Test
    fun kodeLogAutoIncrement_preservesPrefixAndIncrementsHighestNumber() {
        val parsed = AppHelpers.parseKodeLogParts("M5939")
        assertEquals("M", parsed?.prefix)
        assertEquals(5939, parsed?.number)
        assertEquals(4, parsed?.digitWidth)

        assertEquals(
            "M5940",
            AppHelpers.nextKodeLogFromCandidates("Bayur", listOf("M1200", "M5939", "Y0042"))
        )
        assertEquals(
            "M10000",
            AppHelpers.nextKodeLogFromCandidates("Mahoni", listOf("M9999"))
        )
        assertEquals(
            "KB010",
            AppHelpers.nextKodeLogFromCandidates("Standart", listOf("KB009", "KB003"))
        )
        assertEquals(
            "M5941",
            AppHelpers.nextKodeLogFromCandidates("Bayur", listOf("M5939"), offset = 1)
        )
        assertEquals(
            "Y0001",
            AppHelpers.nextKodeLogFromCandidates("Bayur", emptyList())
        )
    }

    @Test
    fun galaranBoardCalculations_computeTAnd6DecimalVolumeCorrectly() {
        assertEquals(0.0, AppHelpers.calculateGalaranT(0.0), 0.0001)
        assertEquals(120.0, AppHelpers.calculateGalaranT(95.0), 0.0001)
        assertEquals(120.0, AppHelpers.calculateGalaranT(119.0), 0.0001)
        assertEquals(120.0, AppHelpers.calculateGalaranT(120.0), 0.0001)
        assertEquals(120.0, AppHelpers.calculateGalaranT(129.0), 0.0001)
        assertEquals(130.0, AppHelpers.calculateGalaranT(130.0), 0.0001)
        assertEquals(130.0, AppHelpers.calculateGalaranT(140.0), 0.0001)
        assertEquals(130.0, AppHelpers.calculateGalaranT(145.0), 0.0001)
        assertEquals(150.0, AppHelpers.calculateGalaranT(146.0), 0.0001)
        assertEquals(150.0, AppHelpers.calculateGalaranT(149.0), 0.0001)
        assertEquals(150.0, AppHelpers.calculateGalaranT(150.0), 0.0001)
        assertEquals(150.0, AppHelpers.calculateGalaranT(159.0), 0.0001)
        assertEquals(160.0, AppHelpers.calculateGalaranT(162.0), 0.0001)
        assertEquals(160.0, AppHelpers.calculateGalaranT(165.0), 0.0001)
        assertEquals(170.0, AppHelpers.calculateGalaranT(179.0), 0.0001)
        assertEquals(180.0, AppHelpers.calculateGalaranT(185.0), 0.0001)
        assertEquals(190.0, AppHelpers.calculateGalaranT(199.0), 0.0001)
        assertEquals(200.0, AppHelpers.calculateGalaranT(200.0), 0.0001)
        assertEquals(210.0, AppHelpers.calculateGalaranT(211.0), 0.0001)
        assertEquals(210.0, AppHelpers.calculateGalaranT(244.0), 0.0001)
        assertEquals(210.0, AppHelpers.calculateGalaranT(245.0), 0.0001)
        assertEquals(250.0, AppHelpers.calculateGalaranT(246.0), 0.0001)
        assertEquals(250.0, AppHelpers.calculateGalaranT(250.0), 0.0001)
        assertEquals(250.0, AppHelpers.calculateGalaranT(270.0), 0.0001)

        val m = AppHelpers.calculateGalaranMetrics(
            panjangPapan = 211.0,
            la = 25.0,
            lb = 26.0,
            ta = 6.7,
            tb = 6.7
        )
        assertEquals(210.0, m.tValue, 0.0001)
        assertEquals(211.0, m.pJadi, 0.0001)
        assertEquals(25.5, m.lJadi, 0.0001)
        assertEquals(6.7, m.tJadi, 0.0001)
        assertEquals(0.036049, m.volum, 0.0000005)
        assertEquals("211×25.5×6.7", m.ukuran)

        assertEquals("1G210", AppHelpers.buildGalaranKodePapan(1, "G210"))
        assertEquals("2G210", AppHelpers.buildGalaranKodePapan(2, "G210"))
        assertEquals("24/08/2026", AppHelpers.formatIsoToDdMmYyyy("2026-08-24"))
    }

    @Test
    fun barcode13Digit_isNumericAndLength13() {
        val barcode = AppHelpers.generateBarcode13Digit("26", 50079L)
        assertEquals(13, barcode.length)
        assertTrue(barcode.all { it.isDigit() })
    }

    @Test
    fun mandatoryValidation_blocksIncompleteNotaFromServerSync() {
        val incompleteNota = KayuMasukEntity(
            kodeNota = "TK26000-0001",
            tgl = "2026-11-26",
            weekNumber = 48,
            hariLabel = "26/11 Kamis",
            wulanLabel = "November 2026",
            idSup = 0L,
            namaSup = "",
            kodeSup3Digit = "000",
            lokasi = "",
            gudang = "KARANG ANYAR",
            asal = "",
            adminTeli = "Budi"
        )
        val res = AppHelpers.validateNotaMandatoryFields(incompleteNota, emptyList())
        assertFalse(res.isCompleteForServer)
        assertTrue(res.missingFields.isNotEmpty())

        val completeNota = incompleteNota.copy(
            idSup = 2012000000091L,
            namaSup = "Barokah (SUPA'AT) 095",
            lokasi = "KECAPI",
            asal = "Jepara"
        )
        val validLog = KayuLogEntity(
            notaLocalId = 1L,
            kodeLog = "Y0001",
            nomerBarcode = "2600000000018",
            kayu = "Bayur",
            tipeLog = "A5",
            panjang = 260.0,
            diameter = 24.0,
            cbmLog = 0.118,
            rpBeli = 150000.0
        )
        val okRes = AppHelpers.validateNotaMandatoryFields(completeNota, listOf(validLog))
        assertTrue(okRes.isCompleteForServer)
    }

    @Test
    fun penerimaanAndPenjualanEntities_preserveSyncAndPeriodMetadata() {
        val grouping = AppHelpers.deriveDateGrouping("2026-12-02")
        assertTrue(grouping.wulanLabel.contains("2026"))

        val penerimaan = com.example.data.local.PenerimaanEntity(
            serverId = 44L,
            jenisPenerimaan = com.example.data.local.PenerimaanJenis.MDF_MASUK.key,
            kodeDokumen = "MDF-00044",
            tanggal = "2026-12-02",
            supplierAtauBagian = "PT Panel Makmur",
            spesifikasi = "MDF 12mm",
            jumlah = 3.0,
            satuan = "Palet",
            nilaiRp = 12000000.0,
            catatan = "Masuk gudang B",
            operatorNama = "Afid",
            syncStatus = com.example.data.local.SyncStatus.SYNCED_LOCKED
        )
        assertEquals(44L, penerimaan.serverId)
        assertEquals("MDF_MASUK", penerimaan.jenisPenerimaan)
        assertTrue(penerimaan.tanggal in "2026-12-01".."2026-12-31")

        val penjualan = com.example.data.local.PenjualanEntity(
            serverId = 77L,
            jenisPenjualan = com.example.data.local.PenjualanJenis.KAYU.key,
            kodeDokumen = "JLK-00077",
            tanggal = "2026-12-02",
            pembeli = "PT Mebel Nusantara",
            spesifikasi = "Bayur A5",
            jumlah = 12.5,
            satuan = "m³",
            nilaiRp = 25000000.0,
            catatan = "Muat armada 1",
            operatorNama = "Budi",
            syncStatus = com.example.data.local.SyncStatus.SYNCED_LOCKED
        )
        assertEquals(77L, penjualan.serverId)
        assertEquals("PENJUALAN_KAYU", penjualan.jenisPenjualan)
        assertTrue(penjualan.tanggal in "2026-12-01".."2026-12-31")
    }

    @Test
    fun notaPrefixAndYearExtraction_matchTimberTypes() {
        assertEquals("TB", AppHelpers.notaPrefixForKayu("Bayur"))
        assertEquals("TJ", AppHelpers.notaPrefixForKayu("Jati"))
        assertEquals("TM", AppHelpers.notaPrefixForKayu("Mahoni"))
        assertEquals("TG", AppHelpers.notaPrefixForKayu("Galaran"))
        assertEquals("TS", AppHelpers.notaPrefixForKayu("Standart"))

        assertEquals(2026 to "26", AppHelpers.extractYearFromIsoDate("2026-12-10"))
        assertEquals(238, AppHelpers.extractNotaSequence("TB26495-0238"))
        assertEquals("TB26495-0239", AppHelpers.buildNotaCode("26", "495", 239, "TB"))
        assertEquals("TJ26495-0239", AppHelpers.buildNotaCode("26", "495", 239, "TJ"))
        assertEquals("TM26495-0239", AppHelpers.buildNotaCode("26", "495", 239, "TM"))
        assertEquals("TG26495-0239", AppHelpers.buildNotaCode("26", "495", 239, "TG"))
        assertEquals("TS26495-0239", AppHelpers.buildNotaCode("26", "495", 239, "TS"))
        assertEquals("G0005", AppHelpers.buildKodeLog("Galaran", 5))
        assertEquals("S0012", AppHelpers.buildKodeLog("Standart", 12))
    }

    @Test
    fun timberKayuFilter_resolveInitialKayu_locksBayurAndJatiAndOffersThreeForLain() {
        val bayur = com.example.data.local.TimberKayuFilter.resolveInitialKayu("BAYUR")
        assertEquals(com.example.data.local.TimberKayuFilter.BAYUR, bayur.first)
        assertEquals("Bayur", bayur.second)
        assertTrue(bayur.first.isMasterKayuLocked)
        assertEquals(listOf("Bayur"), bayur.first.selectableKayuOptions)

        val jati = com.example.data.local.TimberKayuFilter.resolveInitialKayu("JATI")
        assertEquals(com.example.data.local.TimberKayuFilter.JATI, jati.first)
        assertEquals("Jati", jati.second)
        assertTrue(jati.first.isMasterKayuLocked)
        assertEquals(listOf("Jati"), jati.first.selectableKayuOptions)

        val lain = com.example.data.local.TimberKayuFilter.resolveInitialKayu("LAIN")
        assertEquals(com.example.data.local.TimberKayuFilter.LAIN, lain.first)
        assertEquals("Galaran", lain.second)
        assertFalse(lain.first.isMasterKayuLocked)
        assertEquals(listOf("Galaran", "Mahoni", "Standart"), lain.first.selectableKayuOptions)

        val mahoni = com.example.data.local.TimberKayuFilter.resolveInitialKayu("Mahoni")
        assertEquals(com.example.data.local.TimberKayuFilter.LAIN, mahoni.first)
        assertEquals("Mahoni", mahoni.second)
    }

    @Test
    fun mandatoryValidation_rejectsIncompleteLogDetail() {
        val nota = KayuMasukEntity(
            kodeNota = "TB26495-0239",
            tgl = "2026-12-10",
            weekNumber = 50,
            hariLabel = "10/12 Kamis",
            wulanLabel = "Desember 2026",
            idSup = 2012000000091L,
            namaSup = "Rizka 495",
            kodeSup3Digit = "495",
            lokasi = "KECAPI",
            gudang = "KARANG ANYAR",
            asal = "Jepara",
            adminTeli = "Fico"
        )
        val brokenLog = KayuLogEntity(
            notaLocalId = 1L,
            kodeLog = "Y0001",
            nomerBarcode = "2600000000018",
            kayu = "Bayur",
            tipeLog = "A5",
            panjang = 260.0,
            diameter = 24.0,
            cbmLog = 0.0,
            rpBeli = 150000.0
        )
        val res = AppHelpers.validateNotaMandatoryFields(nota, listOf(brokenLog))
        assertFalse(res.isCompleteForServer)
    }
}
