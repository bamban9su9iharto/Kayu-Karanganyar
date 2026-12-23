package com.example.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Status sinkronisasi & penguncian audit nota:
 * - LOCAL_DRAFT: Masih tersimpan di SQLite lokal (isian * belum lengkap atau belum di-sync), bebas diedit/dihapus.
 * - READY_TO_SYNC: Isian * sudah lengkap di lokal dan siap dikirim ke MySQL, masih bebas diedit/dihapus.
 * - SYNCED_LOCKED: Berhasil disinkronkan ke server MySQL -> TERKUNCI PENUH (tidak dapat diubah/dihapus).
 */
enum class SyncStatus {
    LOCAL_DRAFT,
    READY_TO_SYNC,
    SYNCED_LOCKED
}

/**
 * Tabel konfigurasi non-kredensial lokal (alamat perusahaan, nama admin operasional,
 * dan stempel waktu tiket Port Knocking WAN 8 jam).
 * CATATAN KEAMANAN: Dilarang keras menyimpan user_id login, password, atau salinan
 * tabel login_app.mlebu di SQLite.
 */
@Entity(tableName = "session_and_config")
data class SessionAndConfigEntity(
    @PrimaryKey val id: Int = 1,
    val lastWanKnockEpochMs: Long = 0L,
    val alamatPerusahaan: String = "PT Pijar Sukma — Karanganyar",
    val adminPenjualan: String = "",
    val adminTeliKayu: String = "",
    val adminTeliPapan: String = "",
    val useCustomServer: Boolean = false,
    val customServerHost: String = "192.168.0.52",
    val customServerPort: Int = 3307
)

/**
 * Cache daftar supplier agar ComboBox dapat menampilkan data per 7 baris secara cepat
 * dan tetap berfungsi saat offline, diurutkan berdasarkan frekuensi pengiriman 1 tahun terakhir.
 */
@Entity(tableName = "suppliers")
data class SupplierEntity(
    @PrimaryKey val idSup: Long,
    val namaSup: String,
    val kodeSup3Digit: String,
    val lastLokasi: String,
    val lastAsal: String,
    val frequencyRank: Int
)

/**
 * Cache daftar periode Bulan + Tahun dari produksi.sepekan beserta tanggal min/max
 * serta mapping tanggal ke nomor minggu (w53) dan nama hari.
 */
@Entity(tableName = "sepekan_periods")
data class SepekanPeriodEntity(
    @PrimaryKey val wulan: String,
    val tglAwal: String,
    val tglAkhir: String,
    val sortOrder: Int
)

/**
 * Tabel master penerimaan kayu log (produksi.kayu_masuk) di SQLite lokal.
 * Mendukung alur Insert/Modified lokal dan mengunci nota setelah Sync Online ke MySQL.
 */
@Entity(tableName = "kayu_masuk")
data class KayuMasukEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null,
    val kodeNota: String,
    val tgl: String, // Format yyyy-MM-dd
    val weekNumber: Int,
    val hariLabel: String, // Format dd/MM Hari
    val wulanLabel: String, // Format Bulan Tahun
    val idSup: Long,
    val namaSup: String,
    val kodeSup3Digit: String,
    val lokasi: String,
    val gudang: String, // KARANG ANYAR atau KECAPI
    val asal: String,
    val adminTeli: String,
    val jmlPcs: Int = 0,
    val totalCbm: Double = 0.0,
    val totalRp: Double = 0.0,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT,
    val lastSyncError: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Tabel detail kayu log per batang (produksi.kayu_log) yang terhubung ke KayuMasukEntity.
 */
@Entity(
    tableName = "kayu_log",
    foreignKeys = [
        ForeignKey(
            entity = KayuMasukEntity::class,
            parentColumns = ["localId"],
            childColumns = ["notaLocalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["notaLocalId"])]
)
data class KayuLogEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null,
    val notaLocalId: Long,
    val idMasukServer: Long? = null,
    val kodeLog: String,
    val nomerBarcode: String,
    val kayu: String, // Bayur, Mahoni, atau Jati
    val tipeLog: String, // A2 .. A10
    val panjang: Double, // Meter, 2 digit desimal
    val diameter: Double, // Cm, 4 digit desimal
    val cbmLog: Double, // Kalkulasi otomatis
    val rpBeli: Double, // cbm_log * harga_beli (produksi.kayu_harga)
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT,
    val uidMatitem: String = "", // Default = ID detail (localId atau serverId)
    val fcode: String = "", // Default = trim(leading '0' from nomerBarcode)
    val kode: String = "", // Default = concat('KB/', ID)
    val keterangan: String = "", // Ringkasan Fungsi, Disimpan, Dibongkar, Beli dari
    val rpJual: Double = 0.0, // cbm_log * harga_jual (produksi.kayu_harga)
    val kategori: String = "-" // "-" atau "Kempleng" (produksi.kayu_log.kategori)
)

/**
 * Cache tabel master harga kayu per m3 (produksi.kayu_harga) berdasarkan kayu dan tipe log.
 */
@Entity(
    tableName = "kayu_harga",
    primaryKeys = ["kayu", "tipe"]
)
data class KayuHargaEntity(
    val kayu: String,
    val tipe: String,
    val hargaBeli: Double = 0.0,
    val hargaJual: Double = 0.0
)

/**
 * Cache tabel master kubikasi kayu per diameter & panjang (produksi.kayu_cbm).
 */
@Entity(
    tableName = "kayu_cbm",
    primaryKeys = ["d", "p"]
)
data class KayuCbmEntity(
    val d: Double,
    val p: Double,
    val cbm: Double
)

/**
 * Filter tipe kayu log pada layar Daftar Kayu Log (`PenerimaanListScreen`):
 * - `BAYUR`: `kayu = 'Bayur'`
 * - `JATI`: `kayu = 'Jati'`
 * - `LAIN`: `kayu not in ('Bayur', 'Jati')` (misal Mahoni, Galaran, Sengon, dll.)
 */
enum class TimberKayuFilter(
    val key: String,
    val label: String,
    val defaultInputKayu: String,
    val selectableKayuOptions: List<String>
) {
    BAYUR("BAYUR", "Kayu Bayur", "Bayur", listOf("Bayur")),
    JATI("JATI", "Kayu Jati", "Jati", listOf("Jati")),
    LAIN("LAIN", "Kayu Lain - Lain", "Galaran", listOf("Galaran", "Mahoni", "Standart"));

    val isMasterKayuLocked: Boolean get() = this != LAIN

    fun matches(kayuValue: String): Boolean {
        val normalized = kayuValue.trim()
        return when (this) {
            BAYUR -> normalized.equals("Bayur", ignoreCase = true)
            JATI -> normalized.equals("Jati", ignoreCase = true)
            LAIN -> !normalized.equals("Bayur", ignoreCase = true) &&
                !normalized.equals("Jati", ignoreCase = true)
        }
    }

    fun sqlCondition(columnAlias: String = "a.kayu"): String = when (this) {
        BAYUR -> "$columnAlias = 'Bayur'"
        JATI -> "$columnAlias = 'Jati'"
        LAIN -> "$columnAlias not in ('Bayur', 'Jati')"
    }

    companion object {
        fun fromNavArg(raw: String?): TimberKayuFilter {
            val clean = raw?.trim().orEmpty()
            return when {
                clean.equals("BAYUR", ignoreCase = true) ||
                    clean.equals("Bayur", ignoreCase = true) -> BAYUR
                clean.equals("JATI", ignoreCase = true) ||
                    clean.equals("Jati", ignoreCase = true) -> JATI
                clean.equals("LAIN", ignoreCase = true) ||
                    clean.equals("Galaran", ignoreCase = true) ||
                    clean.equals("Mahoni", ignoreCase = true) ||
                    clean.equals("Standart", ignoreCase = true) -> LAIN
                else -> BAYUR
            }
        }

        fun resolveInitialKayu(raw: String?): Pair<TimberKayuFilter, String> {
            val filter = fromNavArg(raw)
            val clean = raw?.trim().orEmpty()
            val selected = when (filter) {
                BAYUR -> "Bayur"
                JATI -> "Jati"
                LAIN -> LAIN.selectableKayuOptions.firstOrNull {
                    it.equals(clean, ignoreCase = true)
                } ?: LAIN.defaultInputKayu
            }
            return filter to selected
        }
    }
}

/**
 * Kategori modul penerimaan non-log/non-papan (`MDF_MASUK` dan `REBUSAN`).
 * (Penerimaan Kayu menggunakan `KayuMasukEntity` + `KayuLogEntity`,
 * Penerimaan Papan menggunakan `PapanPaletEntity` + `PapanItemEntity`,
 * Penerimaan Galaran menggunakan `GalaranPaletEntity` + `GalaranItemEntity`.)
 */
enum class PenerimaanJenis(
    val key: String,
    val label: String,
    val codePrefix: String,
    val defaultUnit: String
) {
    MDF_MASUK("MDF_MASUK", "Penerimaan MDF", "MDF", "Lembar"),
    REBUSAN("REBUSAN", "Aktivitas Rebusan", "RBS", "Batch");

    companion object {
        fun fromKey(key: String): PenerimaanJenis =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: MDF_MASUK
    }
}

/**
 * Entitas pencatatan penerimaan MDF & aktivitas rebusan di SQLite lokal
 * dengan filter periode bulanan, sinkronisasi MySQL terpisah, dan audit lock.
 */
@Entity(
    tableName = "penerimaan",
    indices = [Index(value = ["jenisPenerimaan", "tanggal"])]
)
data class PenerimaanEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null,
    val jenisPenerimaan: String, // MDF_MASUK atau REBUSAN
    val kodeDokumen: String,
    val tanggal: String, // yyyy-MM-dd
    val supplierAtauBagian: String, // Nama Supplier MDF atau Departemen/Bagian Rebusan
    val spesifikasi: String, // Ringkasan ukuran/ketebalan MDF atau Batch/Kamar rebus
    val jumlah: Double, // Total Palet, Lembar, Batch, atau pcs
    val satuan: String, // Palet, Lembar, Batch, pcs
    val nilaiRp: Double, // Total nilai transaksi (Rp)
    val totalCbm: Double = 0.0, // Total kubikasi m3 (jika ada di master/detail)
    val jmlDetail: Int = 0, // Jumlah baris detail item
    val catatan: String = "",
    val operatorNama: String = "",
    val idSup: Long? = null, // bahan.suppliers._id (khususnya untuk produksi.mdf_masuk)
    val invoiceNo: String = "", // produksi.mdf_masuk.invo
    val pinvNo: String = "", // produksi.mdf_masuk.pinv
    val shieldNo: String = "", // produksi.mdf_masuk.shield
    val truckNo: String = "", // produksi.mdf_masuk.truck
    val sopirNama: String = "", // produksi.mdf_masuk.sopir
    val merk: String = "", // produksi.mdf_masuk.merk
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT,
    val lastSyncError: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Katalog ketebalan & harga MDF dari `produksi.mdf_tebal`.
 */
@Entity(tableName = "mdf_tebal")
data class MdfTebalEntity(
    @PrimaryKey val id: Long,
    val nama: String,
    val tebal: Double = 0.0,
    val harga: Double = 0.0
)

/**
 * Tabel detail item untuk modul Penerimaan MDF & Aktivitas Rebusan
 * (terhubung ke master `PenerimaanEntity`).
 */
@Entity(
    tableName = "penerimaan_detail",
    foreignKeys = [
        ForeignKey(
            entity = PenerimaanEntity::class,
            parentColumns = ["localId"],
            childColumns = ["penerimaanLocalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["penerimaanLocalId"])]
)
data class PenerimaanDetailEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null,
    val penerimaanLocalId: Long,
    val idMasterServer: Long? = null,
    val kodeDetail: String = "",
    val namaBarang: String = "",
    val ukuran: String = "",
    val qty: Double = 0.0,
    val satuan: String = "",
    val cbm: Double = 0.0,
    val harga: Double = 0.0,
    val subtotal: Double = 0.0,
    val keterangan: String = "",
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT
)

/**
 * Kategori modul penjualan / pemakaian pabrik untuk Kayu Log, Papan, dan MDF.
 */
enum class PenjualanJenis(
    val key: String,
    val label: String,
    val codePrefix: String,
    val defaultUnit: String
) {
    KAYU("PENJUALAN_KAYU", "Penjualan Kayu Log", "JLK", "m³"),
    PAPAN("PENJUALAN_PAPAN", "Penjualan / Pemakaian Papan", "JLP", "m³"),
    MDF("PENJUALAN_MDF", "Penjualan / Pemakaian MDF", "JLM", "Lembar");

    companion object {
        fun fromKey(key: String): PenjualanJenis =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: KAYU
    }
}

/**
 * Entitas pencatatan penjualan / pemakaian Kayu Log, Papan, dan MDF di SQLite lokal
 * dengan filter periode bulanan, sinkronisasi MySQL terpisah, dan audit lock.
 */
@Entity(
    tableName = "penjualan",
    indices = [Index(value = ["jenisPenjualan", "tanggal"])]
)
data class PenjualanEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null,
    val jenisPenjualan: String, // PENJUALAN_KAYU, PENJUALAN_PAPAN, PENJUALAN_MDF
    val kodeDokumen: String,
    val tanggal: String, // yyyy-MM-dd
    val pembeli: String, // Pembeli atau tujuan pemakaian
    val spesifikasi: String, // Jenis kayu, grade, atau ukuran
    val jumlah: Double, // Volume m3 atau lembar
    val satuan: String, // m³ atau Lembar
    val nilaiRp: Double,
    val catatan: String = "",
    val operatorNama: String = "",
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT,
    val lastSyncError: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis(),
    val tglGraji: String = "",
    val lokasiGraji: String = "",
    val gudang: String = "",
    val idPeng: Long = 0L
)

/**
 * Tabel detail batang kayu log terjual (`produksi.kayu_log` dengan `id_jual = master.ID`)
 * yang terhubung ke master `PenjualanEntity` untuk tampilan master-detail & cetak nota.
 */
@Entity(
    tableName = "penjualan_kayu_log",
    foreignKeys = [
        ForeignKey(
            entity = PenjualanEntity::class,
            parentColumns = ["localId"],
            childColumns = ["penjualanLocalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [
        Index(value = ["penjualanLocalId"]),
        Index(value = ["idJualServer"])
    ]
)
data class PenjualanKayuLogDetailEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null,
    val penjualanLocalId: Long,
    val idJualServer: Long? = null,
    val kodeLog: String = "",
    val diameter: Double = 0.0,
    val panjang: Double = 0.0,
    val cbmLog: Double = 0.0,
    val tipeLog: String = "",
    val kayu: String = "",
    val rpJual: Double = 0.0
)

/**
 * Tabel master palet penerimaan galaran (produksi.papan_palet + produksi.sepekan + ringkasan d)
 * di SQLite lokal untuk tampilan HAS-Grid setara Penerimaan Kayu.
 */
@Entity(
    tableName = "galaran_palet",
    indices = [Index(value = ["tglPalet", "kodePalet"])]
)
data class GalaranPaletEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null, // id_detail (a.id_palet / b.ID)
    val kodePalet: String, // b.kode
    val tglPalet: String, // b.tgl_palet (yyyy-MM-dd)
    val namaDisplay: String = "", // concat(b.kode, ..., d.jml, ..., b.admin)
    val bulan: String = "", // upper(c.bulan)
    val wk: Int = 1, // c.wk
    val wik: String = "", // c.wik
    val wln: String = "01", // lpad(c.bln, 2, "0")
    val hariLabel: String = "", // dd/MM Hari
    val admin: String = "", // b.admin
    val jmlPcs: Int = 0, // d.jml
    val totalCbm: Double = 0.0, // d.cbm
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT,
    val lastSyncError: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Tabel detail papan/lembar galaran (produksi.papan_graji dengan kayu='galaran' dan id_jual=0).
 */
@Entity(
    tableName = "galaran_graji",
    foreignKeys = [
        ForeignKey(
            entity = GalaranPaletEntity::class,
            parentColumns = ["localId"],
            childColumns = ["paletLocalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["paletLocalId"])]
)
data class GalaranItemEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null, // a.ID
    val paletLocalId: Long,
    val idPaletServer: Long? = null, // a.id_palet
    val idLogServer: Long? = null, // a.id_log -> produksi.kayu_log.id
    val kodeLog: String = "", // produksi.kayu_log.kode_log
    val kodePapan: String, // a.kode_papan
    val tValue: Double = 0.0, // a.T (batas rendah kelipatan 10 dari P)
    val pJadi: Double = 0.0, // a.p_jadi (= P)
    val lJadi: Double = 0.0, // a.l_jadi (= (LA + LB) / 2)
    val tJadi: Double = 0.0, // a.t_jadi (= (TA + TB) / 2)
    val la: Double = 0.0, // a.LA
    val lb: Double = 0.0, // a.LB
    val ta: Double = 0.0, // a.TA
    val tb: Double = 0.0, // a.TB
    val hargaRibuan: Double = 0.0, // round(a.harga/1000)
    val ukuran: String = "", // p_jadi x l_jadi x t_jadi
    val cbm: Double = 0.0, // round(a.volum, 6)
    val kayu: String = "Galaran", // a.kayu
    val urutU1: Int = 0, // round(replace(a.kode_papan, b.kode, ""))
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT
)

/**
 * 3 sub-kategori filter untuk modul Penerimaan Papan (`produksi.papan_graji` dengan `a.kayu <> 'galaran'`).
 */
enum class PapanSubType(val key: String, val label: String) {
    BASAH("BASAH", "Papan Basah"),
    KERING("KERING", "Papan Kering"),
    SIAP_PAKAI("SIAP_PAKAI", "Papan Siap Pakai")
}

/**
 * Tabel master palet/oven penerimaan papan (`produksi.papan_palet`, `produksi.papan_oven`, `produksi.sepekan`)
 * di SQLite lokal untuk tampilan HAS-Grid dengan filter sub-tipe Papan Basah / Kering / Siap Pakai.
 */
@Entity(
    tableName = "papan_palet",
    indices = [Index(value = ["papanType", "tglFilter", "kode"])]
)
data class PapanPaletEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null, // id_detail (id_palet untuk BASAH/SIAP_PAKAI, id_oven untuk KERING)
    val papanType: String, // BASAH, KERING, SIAP_PAKAI
    val kode: String, // b.kode / b.nama (oven) / d.kode
    val tglFilter: String, // tanggal range query (`tgl_palet` yyyy-MM-dd)
    val tglDisplay: String, // `b.tgl_palet` / `b.tgl_keluar` / `d.tgl_palet`
    val namaDisplay: String = "",
    val bulan: String = "", // upper(c.bulan)
    val wk: Int = 1, // c.wk
    val wik: String = "", // c.wik
    val wln: String = "01", // lpad(c.bln, 2, "0")
    val hariLabel: String = "", // dd/MM Hari
    val admin: String = "",
    val jmlPcs: Int = 0,
    val totalCbm: Double = 0.0,
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT,
    val lastSyncError: String? = null,
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Tabel detail papan gergajian (`produksi.papan_graji` dengan `a.kayu <> 'galaran'` dan `a.id_jual = 0`).
 */
@Entity(
    tableName = "papan_graji",
    foreignKeys = [
        ForeignKey(
            entity = PapanPaletEntity::class,
            parentColumns = ["localId"],
            childColumns = ["paletLocalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["paletLocalId"])]
)
data class PapanItemEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val serverId: Long? = null, // a.ID
    val paletLocalId: Long,
    val idDetailServer: Long? = null, // id_detail
    val idOvenServer: Long? = null, // a.id_oven
    val kodePapan: String, // a.kode_papan
    val tValue: Double = 0.0, // a.T
    val la: Double = 0.0, // a.LA
    val lb: Double = 0.0, // a.LB
    val ta: Double = 0.0, // a.TA
    val tb: Double = 0.0, // a.TB
    val hargaRibuan: Double = 0.0, // round(a.harga/1000)
    val ukuran: String = "", // p_jadi x l_jadi x t_jadi
    val cbm: Double = 0.0, // round(a.volum, 3)
    val kayu: String = "", // a.kayu
    val urutU1: Int = 0, // round(replace(a.kode_papan, kode_palet, ""))
    val syncStatus: SyncStatus = SyncStatus.LOCAL_DRAFT
)

/**
 * Tabel master Oven Kayu (`produksi.papan_oven` + `produksi.papan_graji` + `produksi.papan_palet` + `produksi.sepekan`)
 * sesuai master query `OvenListScreen`.
 */
@Entity(
    tableName = "oven_master",
    indices = [Index(value = ["tgl", "uNota"])]
)
data class OvenMasterEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val idOven: Long, // a.id_oven
    val tgl: String, // b.tgl_masuk (yyyy-MM-dd)
    val hariRaw: String = "", // hari dari query SQL
    val hariLabel: String = "", // ringkasan tanggal & hari untuk header grup
    val weekNumber: Int = 1, // wik / week year
    val nota: String = "", // b.nama
    val admin: String = "", // e.admin
    val ket: String = "", // concat("OVEN ", b.nama, " ", e.admin)
    val uNota: String = "", // concat("OVEN", lpad(b.ID, 10, "0"))
    val detailNota: String = "", // detail_nota
    val uItem: Double = 0.0, // a.T
    val jml: Double = 0.0, // e.jml
    val cbm: Double = 0.0, // e.cbm
    val aKey: String = "", // AKey
    val tbsh: Int = 4, // tbsh
    val hargaTotal: Double = 0.0, // sum(ifnull(a.harga, 0))
    val updatedAtMs: Long = System.currentTimeMillis()
)

/**
 * Tabel detail item Oven Kayu (`produksi.papan_graji` terhubung ke `OvenMasterEntity` via `ovenLocalId`).
 */
@Entity(
    tableName = "oven_detail",
    foreignKeys = [
        ForeignKey(
            entity = OvenMasterEntity::class,
            parentColumns = ["localId"],
            childColumns = ["ovenLocalId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index(value = ["ovenLocalId", "idPalet"])]
)
data class OvenDetailEntity(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0L,
    val ovenLocalId: Long,
    val idOven: Long,
    val idPalet: Long = 0L,
    val kode: String = "", // a.kode
    val kodePapan: String = "", // a.kode_papan
    val detailNota: String = "", // detail_nota
    val aKey: String = "", // AKey
    val tValue: Double = 0.0, // a.T
    val la: Double = 0.0, // a.LA
    val lb: Double = 0.0, // a.LB
    val ta: Double = 0.0, // a.TA
    val tb: Double = 0.0, // a.TB
    val volum: Double = 0.0, // a.volum
    val sttp: String = "", // a.sttp
    val kayu: String = "", // a.kayu
    val harga: Double = 0.0, // a.harga
    val ukuran: String = "" // p_jadi × l_jadi × t_jadi
)



