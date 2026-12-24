package com.example.data.repository

import android.content.Context
import com.example.data.local.AppDatabase
import com.example.data.local.GalaranDao
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.KayuCbmEntity
import com.example.data.local.KayuHargaEntity
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.MdfTebalDao
import com.example.data.local.MdfTebalEntity
import com.example.data.local.OvenDao
import com.example.data.local.OvenDetailEntity
import com.example.data.local.OvenMasterEntity
import com.example.data.local.PapanDao
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.PenerimaanDao
import com.example.data.local.PenerimaanDetailEntity
import com.example.data.local.PenerimaanEntity
import com.example.data.local.PenerimaanJenis
import com.example.data.local.PenjualanDao
import com.example.data.local.PenjualanEntity
import com.example.data.local.PenjualanJenis
import com.example.data.local.PenjualanKayuLogDetailEntity
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SessionDao
import com.example.data.local.SupplierDao
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TimberDao
import com.example.data.local.TimberKayuFilter
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext
import kotlin.math.roundToLong

/**
 * Model gabungan satu Nota Penerimaan beserta daftar detail kayu log-nya untuk UI & HAS-Grid.
 */
data class NotaWithLogs(
    val nota: KayuMasukEntity,
    val logs: List<KayuLogEntity>
)

/**
 * Model gabungan satu nota Penjualan Kayu Log (`produksi.kayu_jual`) beserta daftar batang
 * detailnya (`produksi.kayu_log` dengan `id_jual = master.ID`).
 */
data class PenjualanWithKayuLogs(
    val master: PenjualanEntity,
    val logs: List<PenjualanKayuLogDetailEntity>
)

/**
 * Opsi pembeli / penerima (`akses.fournisseur`) untuk `id_peng` pada Penjualan Kayu Log.
 */
data class FournisseurBuyerOption(
    val idPeng: Long,
    val nama: String,
    val displayLabel: String,
    val usageCount: Int = 0
)

/**
 * Opsi batang kayu log yang belum terjual (`produksi.kayu_log` dengan `id_jual = 0`)
 * untuk dipilih ke dalam detail nota Penjualan Kayu Log.
 */
data class AvailableKayuLogOption(
    val id: Long,
    val kodeLog: String,
    val tipeLog: String,
    val idJual: Long,
    val diameter: Double,
    val panjang: Double,
    val rpJual: Double,
    val kayu: String,
    val cbmLog: Double
) {
    fun toDetailEntity(
        penjualanLocalId: Long = 0L,
        idJualServer: Long? = null
    ): PenjualanKayuLogDetailEntity = PenjualanKayuLogDetailEntity(
        localId = 0L,
        serverId = id,
        penjualanLocalId = penjualanLocalId,
        idJualServer = idJualServer,
        kodeLog = kodeLog,
        diameter = diameter,
        panjang = panjang,
        cbmLog = cbmLog,
        tipeLog = tipeLog,
        kayu = kayu,
        rpJual = rpJual
    )
}

/**
 * Model gabungan satu Palet Penerimaan Galaran beserta daftar detail papan galaran (`produksi.papan_graji`)
 * untuk tampilan HAS-Grid setara Penerimaan Kayu.
 */
data class GalaranPaletWithItems(
    val palet: GalaranPaletEntity,
    val items: List<GalaranItemEntity>
)

/**
 * Pilihan `kayu_log` berjenis `Galaran` untuk input detail papan Galaran
 * (`produksi.papan_graji.id_log`), lengkap dengan sisa volume tersedia.
 */
data class GalaranKayuLogOption(
    val idLog: Long,
    val kodeLog: String,
    val cbmLog: Double,
    val usedCbm: Double = 0.0
) {
    val sisaCbm: Double
        get() = (cbmLog - usedCbm).coerceAtLeast(0.0)
}

/**
 * Model gabungan satu Palet/Oven Penerimaan Papan beserta daftar detail papan (`produksi.papan_graji`)
 * untuk tampilan HAS-Grid dengan filter Papan Basah, Papan Kering, dan Papan Siap Pakai.
 */
data class PapanPaletWithItems(
    val palet: PapanPaletEntity,
    val items: List<PapanItemEntity>
)

/**
 * Model gabungan satu dokumen Penerimaan (MDF / Rebusan) beserta daftar item detailnya.
 */
data class PenerimaanWithDetails(
    val master: PenerimaanEntity,
    val details: List<PenerimaanDetailEntity>
)

/**
 * Model gabungan satu dokumen Oven Kayu (`produksi.papan_oven`) beserta daftar detail papan (`produksi.papan_graji`).
 */
data class OvenWithDetails(
    val master: OvenMasterEntity,
    val details: List<OvenDetailEntity>
)

/**
 * Repository utama operasional Kayu Karanganyar:
 * - Mengelola cache lokal SQLite (Room) agar stabil saat koneksi terputus
 * - Melakukan Smart Sync ke MySQL (LAN 192.168.0.1:3306 / WAN 210.87.88.182:12321 + Knocking)
 * - Menegakkan aturan penguncian nota (`SYNCED_LOCKED`) setelah berhasil sync online
 */
class AppRepository(
    private val context: Context,
    private val sessionDao: SessionDao,
    private val supplierDao: SupplierDao,
    private val timberDao: TimberDao,
    private val penerimaanDao: PenerimaanDao,
    private val penjualanDao: PenjualanDao,
    private val galaranDao: GalaranDao,
    private val papanDao: PapanDao,
    private val mdfTebalDao: MdfTebalDao? = null,
    private val ovenDao: OvenDao? = null
) {
    val periodsFlow: Flow<List<SepekanPeriodEntity>> = supplierDao.observePeriods()
    val suppliersFlow: Flow<List<SupplierEntity>> = supplierDao.observeAllSuppliers()
    val mdfTebalFlow: Flow<List<MdfTebalEntity>> =
        mdfTebalDao?.observeAll() ?: kotlinx.coroutines.flow.flowOf(emptyList())

    fun observeNotasWithLogs(
        tglAwal: String,
        tglAkhir: String,
        kayuFilter: TimberKayuFilter? = null
    ): Flow<List<NotaWithLogs>> {
        return combine(
            timberDao.observeNotasInRange(tglAwal, tglAkhir),
            timberDao.observeAllLogs()
        ) { notas, allLogs ->
            val grouped = allLogs.groupBy { it.notaLocalId }
            notas.mapNotNull { nota ->
                val allNotaLogs = grouped[nota.localId].orEmpty().sortedWith(
                    compareBy<KayuLogEntity> { it.kayu }
                        .thenBy { if (it.tipeLog == "A10") 1 else 0 }
                        .thenBy { it.tipeLog }
                        .thenBy { it.localId }
                )
                if (kayuFilter == null) {
                    NotaWithLogs(nota = nota, logs = allNotaLogs)
                } else {
                    val filteredLogs = allNotaLogs.filter { kayuFilter.matches(it.kayu) }
                    when {
                        filteredLogs.isEmpty() -> {
                            if (allNotaLogs.isEmpty() && nota.syncStatus != SyncStatus.SYNCED_LOCKED) {
                                NotaWithLogs(nota = nota, logs = emptyList())
                            } else {
                                null
                            }
                        }
                        filteredLogs.size == allNotaLogs.size && filteredLogs.size == nota.jmlPcs -> {
                            NotaWithLogs(nota = nota, logs = filteredLogs)
                        }
                        else -> {
                            NotaWithLogs(
                                nota = nota.copy(
                                    jmlPcs = filteredLogs.size,
                                    totalCbm = filteredLogs.sumOf { it.cbmLog },
                                    totalRp = filteredLogs.sumOf { it.rpBeli }
                                ),
                                logs = filteredLogs
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun getNotaWithLogs(localId: Long): NotaWithLogs? {
        val nota = timberDao.getNotaById(localId) ?: return null
        val logs = timberDao.getLogsForNota(localId)
        return NotaWithLogs(nota, logs)
    }

    /**
     * Memuat daftar periode Bulan + Tahun dari `produksi.sepekan` dan menyimpannya ke SQLite lokal.
     */
    suspend fun refreshSepekanPeriods(): Result<List<SepekanPeriodEntity>> {
        val sql = """
            select concat(bulan, ' ', tahun) wulan, min(tgl) awal, max(tgl) akhir
            from produksi.sepekan
            group by bulan, tahun
            order by max(tgl) desc
        """.trimIndent()

        val res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
        if (res.isSuccess) {
            val mapped = res.getOrDefault(emptyList()).mapIndexed { idx, row ->
                SepekanPeriodEntity(
                    wulan = row["wulan"].orEmpty(),
                    tglAwal = row["awal"].orEmpty(),
                    tglAkhir = row["akhir"].orEmpty(),
                    sortOrder = idx
                )
            }.filter { it.wulan.isNotBlank() }
            if (mapped.isNotEmpty()) {
                supplierDao.replaceAllPeriods(mapped)
                return Result.success(mapped)
            }
        }

        // Fallback lokal jika offline atau tabel sepekan belum terjangkau
        val cached = supplierDao.getPeriods()
        if (cached.isNotEmpty()) return Result.success(cached)

        val today = AppHelpers.todayIsoDate()
        val info = AppHelpers.deriveDateGrouping(today)
        val ym = today.substring(0, 7)
        val fallback = listOf(
            SepekanPeriodEntity(
                wulan = info.wulanLabel,
                tglAwal = "$ym-01",
                tglAkhir = "$ym-31",
                sortOrder = 0
            )
        )
        supplierDao.upsertPeriods(fallback)
        return Result.success(fallback)
    }

    /**
     * Memuat daftar supplier dari `bahan.suppliers` terurut berdasarkan frekuensi pengiriman
     * 1 tahun terakhir (baik Kayu Log maupun MDF) dan menyimpannya ke SQLite.
     */
    suspend fun refreshSuppliers(): Result<List<SupplierEntity>> {
        val sql = """
            select
                b._id id_sup,
                b.name_ nama_sup,
                right(lpad(ifnull(b.code_, b._id), 3, '0'), 3) kode_sup,
                coalesce(k.lokasi, '') lokasi,
                coalesce(k.asal, '') asal,
                (coalesce(k.jml, 0) + coalesce(m.jml, 0)) total_freq
            from bahan.suppliers b
            left outer join (
                select id_sup, count(ID) jml, max(lokasi) lokasi, max(asal) asal
                from produksi.kayu_masuk
                where tgl between adddate(curdate(), interval -1 year) and curdate()
                group by id_sup
            ) k on k.id_sup = b._id
            left outer join (
                select id_sup, count(ID) jml
                from produksi.mdf_masuk
                where tgl_trima between adddate(curdate(), interval -1 year) and curdate()
                group by id_sup
            ) m on m.id_sup = b._id
            order by total_freq desc, b.name_ asc
            limit 500
        """.trimIndent()

        var res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
        if (res.isFailure || res.getOrDefault(emptyList()).isEmpty()) {
            val fallbackSql = """
                select _id id_sup, name_ nama_sup, right(lpad(ifnull(code_, _id), 3, '0'), 3) kode_sup
                from bahan.suppliers
                order by name_ asc
                limit 500
            """.trimIndent()
            res = DatabaseHelpers.selQry(context, sessionDao, "bahan", fallbackSql)
        }
        if (res.isSuccess) {
            val list = res.getOrDefault(emptyList()).mapIndexedNotNull { idx, row ->
                val id = row["id_sup"]?.trim()?.toLongOrNull() ?: return@mapIndexedNotNull null
                SupplierEntity(
                    idSup = id,
                    namaSup = row["nama_sup"].orEmpty().ifBlank { "Supplier #$id" },
                    kodeSup3Digit = row["kode_sup"].orEmpty().padStart(3, '0').takeLast(3),
                    lastLokasi = row["lokasi"].orEmpty(),
                    lastAsal = row["asal"].orEmpty(),
                    frequencyRank = idx
                )
            }
            if (list.isNotEmpty()) {
                supplierDao.replaceAllSuppliers(list)
                return Result.success(list)
            }
        }
        val cached = supplierDao.getSuppliersPaged(limit = 50, offset = 0)
        return if (res.isFailure && cached.isEmpty()) {
            Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal memuat daftar supplier."))
        } else {
            Result.success(cached)
        }
    }

    /**
     * Memuat katalog ketebalan & harga MDF dari `produksi.mdf_tebal` ke SQLite lokal
     * untuk pemilihan item detail otomatis beserta harganya pada form Penerimaan MDF.
     */
    suspend fun refreshMdfTebalCatalog(): Result<List<MdfTebalEntity>> {
        val sql = """
            select
                a.ID,
                ifnull(a.nama, '') as nama,
                coalesce(a.tebal, 0) as tebal,
                coalesce(a.harga, 0) as harga
            from produksi.mdf_tebal a
            order by a.nama asc, a.tebal asc
        """.trimIndent()

        val res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
        if (res.isSuccess) {
            val list = res.getOrDefault(emptyList()).mapNotNull { row ->
                val id = row["ID"]?.trim()?.toLongOrNull() ?: return@mapNotNull null
                val tebal = parseRemoteNumber(row["tebal"]) ?: 0.0
                val rawNama = row["nama"]?.trim().orEmpty()
                val nama = rawNama.ifBlank {
                    if (tebal > 0.0) "MDF ${formatTrimmedDim(tebal)}mm" else "MDF #$id"
                }
                val harga = parseRemoteNumber(row["harga"]) ?: 0.0
                MdfTebalEntity(id = id, nama = nama, tebal = tebal, harga = harga)
            }
            if (list.isNotEmpty()) {
                mdfTebalDao?.replaceAll(list)
                return Result.success(list)
            }
        }
        val cached = mdfTebalDao?.getAll().orEmpty()
        return if (res.isFailure && cached.isEmpty()) {
            Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal memuat katalog ketebalan MDF."))
        } else {
            Result.success(cached)
        }
    }

    suspend fun getSuppliersPaged(limit: Int = 7, offset: Int = 0): List<SupplierEntity> {
        return supplierDao.getSuppliersPaged(limit, offset)
    }

    suspend fun searchSuppliers(query: String): List<SupplierEntity> {
        return if (query.isBlank()) {
            supplierDao.getSuppliersPaged(limit = 7, offset = 0)
        } else {
            supplierDao.searchSuppliers(query.trim(), limit = 21)
        }
    }

    /**
     * Mengambil histori lokasi dan asal kayu terakhir berdasarkan supplier yang dipilih.
     */
    suspend fun fetchLastSupplierLokasiAndAsal(idSup: Long): Pair<String, String> {
        val sql = "select lokasi, asal from produksi.kayu_masuk where id_sup = ? order by tgl desc limit 1"
        val res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql, listOf(idSup))
        val row = res.getOrNull()?.firstOrNull()
        if (row != null) {
            return (row["lokasi"].orEmpty() to row["asal"].orEmpty())
        }
        val cached = supplierDao.searchSuppliers("", 50).firstOrNull { it.idSup == idSup }
        return (cached?.lastLokasi.orEmpty() to cached?.lastAsal.orEmpty())
    }

    suspend fun getLocalAdminTeliSuggestions(): List<String> {
        return timberDao.getDistinctAdminTeli()
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    /**
     * Mengambil daftar `admin_teli` unik yang pernah diinput pada `produksi.kayu_masuk`
     * (diurutkan dari yang paling sering dipakai), digabung dengan riwayat SQLite lokal.
     */
    suspend fun fetchAdminTeliSuggestions(): List<String> {
        val sql = """
            select trim(admin_teli) as admin_teli, count(*) as freq
            from produksi.kayu_masuk
            where ifnull(trim(admin_teli), '') <> ''
            group by trim(admin_teli)
            order by freq desc, admin_teli asc
            limit 100
        """.trimIndent()
        val remoteAdmins = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
            .getOrDefault(emptyList())
            .mapNotNull { row -> row["admin_teli"]?.trim()?.takeIf { it.isNotBlank() } }
        val localAdmins = getLocalAdminTeliSuggestions()
        return (remoteAdmins + localAdmins)
            .distinctBy { it.lowercase() }
    }

    /**
     * Mengunduh daftar kayu log periode terpilih dari MySQL dan menyimpannya ke SQLite
     * dengan status `SYNCED_LOCKED` (karena berasal dari arsip server pusat).
     */
    suspend fun refreshTimberListFromServer(
        tglAwal: String,
        tglAkhir: String,
        kayuFilter: TimberKayuFilter? = null
    ): Result<Int> {
        val kayuWhereClause = kayuFilter?.let { "\n            and ${it.sqlCondition("a.kayu")}" }.orEmpty()
        val sqlWithPapat = """
            select concat(c.bulan, ' ', c.tahun) wulan,
                   c.w53,
                   b.id as id_masuk,
                   b.tgl,
                   concat(date_format(b.tgl, '%d/%m '), c.hari) hari,
                   b.kode nota,
                   concat(ifnull(d.name_, ''), ' ', ifnull(b.lokasi, '')) nama_sup,
                   b.lokasi,
                   b.gudang,
                   b.asal,
                   b.admin_teli,
                   b.id_sup,
                   b.jml pcs,
                   b.cbm,
                   b.tot_rp,
                   a.id as id_log,
                   a.kode_log,
                   a.nomer,
                   a.cbm_log,
                   a.P,
                   a.D,
                   a.kayu,
                   a.tipe_log,
                   a.rp_beli,
                   a.rp_jual,
                   a.kategori,
                   e.nomer as papat_nomer
            from produksi.kayu_log a
            left outer join produksi.kayu_masuk b on b.id = a.id_masuk
            left outer join produksi.sepekan c on c.tgl = b.tgl
            left outer join bahan.suppliers d on d._id = b.id_sup
            left outer join produksi.papat e on e.id = a.id
            where b.tgl between ? and ?$kayuWhereClause
            order by b.tgl desc, nota, a.id_masuk, nama_sup, a.kayu, if(a.tipe_log='A10',1,0), a.tipe_log
        """.trimIndent()

        var res = DatabaseHelpers.selQry(
            context = context,
            sessionDao = sessionDao,
            databaseName = "produksi",
            sql = sqlWithPapat,
            params = listOf(tglAwal, tglAkhir)
        )
        if (res.isFailure) {
            val errMsg = res.exceptionOrNull()?.message.orEmpty()
            if (errMsg.contains("papat", ignoreCase = true) || errMsg.contains("Unknown column", ignoreCase = true)) {
                val fallbackSql = """
                    select concat(c.bulan, ' ', c.tahun) wulan,
                           c.w53,
                           b.id as id_masuk,
                           b.tgl,
                           concat(date_format(b.tgl, '%d/%m '), c.hari) hari,
                           b.kode nota,
                           concat(ifnull(d.name_, ''), ' ', ifnull(b.lokasi, '')) nama_sup,
                           b.lokasi,
                           b.gudang,
                           b.asal,
                           b.admin_teli,
                           b.id_sup,
                           b.jml pcs,
                           b.cbm,
                           b.tot_rp,
                           a.id as id_log,
                           a.kode_log,
                           a.nomer,
                           a.cbm_log,
                           a.P,
                           a.D,
                           a.kayu,
                           a.tipe_log,
                           a.rp_beli
                    from produksi.kayu_log a
                    left outer join produksi.kayu_masuk b on b.id = a.id_masuk
                    left outer join produksi.sepekan c on c.tgl = b.tgl
                    left outer join bahan.suppliers d on d._id = b.id_sup
                    where b.tgl between ? and ?$kayuWhereClause
                    order by b.tgl desc, nota, a.id_masuk, nama_sup, a.kayu, if(a.tipe_log='A10',1,0), a.tipe_log
                """.trimIndent()
                res = DatabaseHelpers.selQry(
                    context = context,
                    sessionDao = sessionDao,
                    databaseName = "produksi",
                    sql = fallbackSql,
                    params = listOf(tglAwal, tglAkhir)
                )
            }
        }
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal memuat data dari server perusahaan."))
        }

        val rows = res.getOrDefault(emptyList())
        val byServerNota = rows.groupBy { it["id_masuk"]?.toLongOrNull() ?: 0L }.filterKeys { it > 0L }

        // Rekonsiliasi nota SYNCED_LOCKED pada rentang periode yang sudah tidak ada di server baru/terkini
        val existingSyncedNotas = timberDao.getNotasInRange(tglAwal, tglAkhir)
            .filter { it.syncStatus == SyncStatus.SYNCED_LOCKED }
        for (existingNota in existingSyncedNotas) {
            val sid = existingNota.serverId
            if (sid != null && byServerNota.containsKey(sid)) continue
            if (kayuFilter == null) {
                timberDao.deleteSyncedNotaById(existingNota.localId)
            } else {
                val existingLogs = timberDao.getLogsForNota(existingNota.localId)
                val remainingLogs = existingLogs.filter {
                    !kayuFilter.matches(it.kayu) || it.syncStatus != SyncStatus.SYNCED_LOCKED
                }
                if (remainingLogs.size != existingLogs.size) {
                    if (remainingLogs.isEmpty()) {
                        timberDao.deleteSyncedNotaById(existingNota.localId)
                    } else {
                        timberDao.deleteAllLogsForNota(existingNota.localId)
                        timberDao.insertLogs(remainingLogs.map { it.copy(localId = 0L, notaLocalId = existingNota.localId) })
                    }
                } else if (existingLogs.isEmpty()) {
                    timberDao.deleteSyncedNotaById(existingNota.localId)
                }
            }
        }

        byServerNota.forEach { (serverId, detailRows) ->
            val first = detailRows.first()
            val tgl = first["tgl"].orEmpty()
            val derived = AppHelpers.deriveDateGrouping(tgl)
            val existingLocal = timberDao.getNotaByServerId(serverId)

            val notaEntity = KayuMasukEntity(
                localId = existingLocal?.localId ?: 0L,
                serverId = serverId,
                kodeNota = first["nota"].orEmpty(),
                tgl = tgl,
                weekNumber = first["w53"]?.toIntOrNull() ?: derived.weekNumber,
                hariLabel = first["hari"].orEmpty().ifBlank { derived.hariLabel },
                wulanLabel = first["wulan"].orEmpty().ifBlank { derived.wulanLabel },
                idSup = first["id_sup"]?.trim()?.toLongOrNull() ?: 0L,
                namaSup = first["nama_sup"].orEmpty().trim(),
                kodeSup3Digit = (first["id_sup"] ?: "0").padStart(3, '0').takeLast(3),
                lokasi = first["lokasi"].orEmpty(),
                gudang = first["gudang"].orEmpty(),
                asal = first["asal"].orEmpty(),
                adminTeli = first["admin_teli"].orEmpty(),
                jmlPcs = first["pcs"]?.toIntOrNull() ?: detailRows.size,
                totalCbm = first["cbm"]?.toDoubleOrNull() ?: detailRows.sumOf { it["cbm_log"]?.toDoubleOrNull() ?: 0.0 },
                totalRp = first["tot_rp"]?.toDoubleOrNull() ?: detailRows.sumOf { it["rp_beli"]?.toDoubleOrNull() ?: 0.0 },
                syncStatus = SyncStatus.SYNCED_LOCKED,
                lastSyncError = null
            )

            val notaLocalId = if (existingLocal != null) {
                timberDao.updateNota(notaEntity)
                existingLocal.localId
            } else {
                timberDao.insertNota(notaEntity)
            }

            // Ganti detail lokal untuk nota server yang sudah tersinkron agar sesuai database pusat
            val existingLogs = timberDao.getLogsForNota(notaLocalId)
            val notaKeterangan = AppHelpers.buildKayuLogKeterangan(
                namaSupplier = notaEntity.namaSup,
                gudang = notaEntity.gudang,
                lokasi = notaEntity.lokasi
            )
            val mappedLogs = detailRows.map { r ->
                val serverLogId = r["id_log"]?.toLongOrNull()
                val nomerVal = r["nomer"].orEmpty()
                val papatNomer = r["papat_nomer"].orEmpty()
                val fcodeSource = papatNomer.ifBlank { nomerVal }
                KayuLogEntity(
                    serverId = serverLogId,
                    notaLocalId = notaLocalId,
                    idMasukServer = serverId,
                    kodeLog = r["kode_log"].orEmpty(),
                    nomerBarcode = nomerVal,
                    kayu = r["kayu"].orEmpty(),
                    tipeLog = r["tipe_log"].orEmpty(),
                    panjang = r["P"]?.toDoubleOrNull() ?: 0.0,
                    diameter = r["D"]?.toDoubleOrNull() ?: 0.0,
                    cbmLog = r["cbm_log"]?.toDoubleOrNull() ?: 0.0,
                    rpBeli = r["rp_beli"]?.toDoubleOrNull() ?: 0.0,
                    rpJual = r["rp_jual"]?.toDoubleOrNull() ?: 0.0,
                    uidMatitem = serverLogId?.toString().orEmpty(),
                    fcode = AppHelpers.buildKayuLogFcode(fcodeSource),
                    kode = serverLogId?.let { AppHelpers.buildKayuLogKode(it) }.orEmpty(),
                    keterangan = notaKeterangan,
                    syncStatus = SyncStatus.SYNCED_LOCKED,
                    kategori = r["kategori"]?.trim()?.takeIf { it.isNotBlank() } ?: "-"
                )
            }
            if (kayuFilter == null) {
                val normalizedExisting = existingLogs.map { it.copy(localId = 0L, notaLocalId = notaLocalId) }
                if (normalizedExisting != mappedLogs) {
                    if (existingLogs.isNotEmpty()) {
                        timberDao.deleteAllLogsForNota(notaLocalId)
                    }
                    if (mappedLogs.isNotEmpty()) {
                        timberDao.insertLogs(mappedLogs)
                    }
                }
            } else {
                val preservedOtherLogs = existingLogs.filter { !kayuFilter.matches(it.kayu) }
                val currentScopedLogs = existingLogs
                    .filter { kayuFilter.matches(it.kayu) }
                    .map { it.copy(localId = 0L, notaLocalId = notaLocalId) }
                if (mappedLogs.isNotEmpty() && currentScopedLogs != mappedLogs) {
                    val merged = preservedOtherLogs.map { it.copy(localId = 0L, notaLocalId = notaLocalId) } + mappedLogs
                    if (existingLogs.isNotEmpty()) {
                        timberDao.deleteAllLogsForNota(notaLocalId)
                    }
                    timberDao.insertLogs(merged)
                }
            }
        }
        return Result.success(byServerNota.size)
    }

    /**
     * Menghasilkan nomor nota berikutnya format `<Prefix><yy><kode_sup>-<4 digit urut>`
     * (`TB`=Bayur, `TJ`=Jati, `TM`=Mahoni, `TG`=Galaran, `TS`=Standart) berdasarkan tahun tanggal dipilih.
     */
    suspend fun generateNextNotaCode(
        supplierThreeDigits: String,
        kayu: String = "Bayur",
        tglIso: String = AppHelpers.todayIsoDate()
    ): String {
        val (yearInt, yy) = AppHelpers.extractYearFromIsoDate(tglIso)
        val sup3 = supplierThreeDigits.filter { it.isDigit() }.padStart(3, '0').takeLast(3)
        val prefix = AppHelpers.notaPrefixForKayu(kayu)
        val sql = """
            select (substring_index(a.kode,'-',-1))+1 nomer
            from produksi.kayu_masuk a
            where year(a.tgl) = ?
            order by nomer desc
            limit 1
        """.trimIndent()
        val rawServer = DatabaseHelpers.selQr(context, sessionDao, "produksi", sql, listOf(yearInt))
        val serverSeq = rawServer?.trim()?.toDoubleOrNull()?.toInt()
        val yearPrefix = "$yearInt-"
        val localMaxSeq = timberDao.getPendingNotas()
            .filter { it.tgl.startsWith(yearPrefix) }
            .mapNotNull { AppHelpers.extractNotaSequence(it.kodeNota) }
            .maxOrNull() ?: 0
        val seq = maxOf(serverSeq ?: 1, localMaxSeq + 1)
        return AppHelpers.buildNotaCode(yy, sup3, seq, prefix)
    }

    /**
     * Menghasilkan kode_log berikutnya dari `produksi.kayu_log` sesuai jenis kayu (`kayu = ?`)
     * dengan mengambil angka tertinggi dan menambahkannya +1 sambil mempertahankan prefix aslinya
     * (contoh: `M5939` + 1 = `M5940`).
     */
    suspend fun generateNextKodeLog(kayu: String, localPendingOffset: Int = 0): String {
        val cleanKayu = kayu.trim()
        val sql = """
            select trim(kode_log) as kode_log
            from produksi.kayu_log
            where upper(trim(kayu)) = upper(trim(?))
              and trim(coalesce(kode_log, '')) <> ''
            order by cast(substring(trim(kode_log), 2) as unsigned) desc, length(trim(kode_log)) desc, trim(kode_log) desc
            limit 50
        """.trimIndent()
        val serverCodes = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql, listOf(cleanKayu))
            .getOrNull()
            ?.mapNotNull { row ->
                (row["kode_log"] ?: row.values.firstOrNull())?.trim()?.takeIf { it.isNotBlank() }
            }
            .orEmpty()
        val localCodes = timberDao.getKodeLogsByKayu(cleanKayu)
        return AppHelpers.nextKodeLogFromCandidates(
            kayu = cleanKayu,
            candidates = serverCodes + localCodes,
            offset = localPendingOffset
        )
    }

    data class KayuHargaRate(
        val hargaBeli: Double = 0.0,
        val hargaJual: Double = 0.0
    )

    /**
     * Mengunduh seluruh tarif master harga kayu dari `produksi.kayu_harga` ke SQLite lokal
     * agar perhitungan `cbm_log * harga_beli` dan `cbm_log * harga_jual` selalu siap online maupun offline.
     */
    suspend fun refreshKayuHargaFromServer(): Result<Int> {
        val sql = """
            select kayu, tipe, harga_beli, harga_jual
            from produksi.kayu_harga
            where ifnull(trim(kayu), '') <> '' and ifnull(trim(tipe), '') <> ''
        """.trimIndent()
        var res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
        if (res.isFailure && res.exceptionOrNull()?.message.orEmpty().contains("Unknown column", ignoreCase = true)) {
            res = DatabaseHelpers.selQry(context, sessionDao, "produksi", "select * from produksi.kayu_harga")
        }
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal memuat master kayu_harga."))
        }
        val mapped = res.getOrDefault(emptyList()).mapNotNull { row ->
            val kayuVal = (row["kayu"] ?: row["jenis_kayu"])?.trim().orEmpty()
            val tipeVal = (row["tipe"] ?: row["tipe_log"])?.trim().orEmpty()
            if (kayuVal.isBlank() || tipeVal.isBlank()) return@mapNotNull null
            val beli = (row["harga_beli"] ?: row["rp_beli"] ?: row["harga"])?.toDoubleOrNull() ?: 0.0
            val jual = (row["harga_jual"] ?: row["rp_jual"])?.toDoubleOrNull() ?: 0.0
            KayuHargaEntity(
                kayu = kayuVal,
                tipe = tipeVal,
                hargaBeli = beli,
                hargaJual = jual
            )
        }
        timberDao.replaceAllKayuHarga(mapped)
        return Result.success(mapped.size)
    }

    /**
     * Mengambil harga master per m3 (`harga_beli` & `harga_jual`) dari `produksi.kayu_harga`
     * berdasarkan filter `kayu` dan `tipe`, dengan fallback ke cache SQLite lokal saat offline.
     */
    suspend fun lookupKayuHarga(kayu: String, tipeLog: String): KayuHargaRate {
        val cleanKayu = kayu.trim()
        val cleanTipe = tipeLog.trim()
        if (cleanKayu.isBlank() || cleanTipe.isBlank()) return KayuHargaRate()

        val sql = """
            select harga_beli, harga_jual
            from produksi.kayu_harga
            where kayu = ? and tipe = ?
            limit 1
        """.trimIndent()
        var res = DatabaseHelpers.selQry(
            context = context,
            sessionDao = sessionDao,
            databaseName = "produksi",
            sql = sql,
            params = listOf(cleanKayu, cleanTipe)
        )
        if (res.isFailure && res.exceptionOrNull()?.message.orEmpty().contains("Unknown column", ignoreCase = true)) {
            res = DatabaseHelpers.selQry(
                context = context,
                sessionDao = sessionDao,
                databaseName = "produksi",
                sql = "select * from produksi.kayu_harga where kayu = ? and tipe = ? limit 1",
                params = listOf(cleanKayu, cleanTipe)
            )
        }
        val remoteRow = res.getOrNull()?.firstOrNull()
        if (remoteRow != null) {
            val beli = (remoteRow["harga_beli"] ?: remoteRow["rp_beli"] ?: remoteRow["harga"])?.toDoubleOrNull() ?: 0.0
            val jual = (remoteRow["harga_jual"] ?: remoteRow["rp_jual"])?.toDoubleOrNull() ?: 0.0
            timberDao.upsertKayuHarga(
                KayuHargaEntity(
                    kayu = cleanKayu,
                    tipe = cleanTipe,
                    hargaBeli = beli,
                    hargaJual = jual
                )
            )
            return KayuHargaRate(hargaBeli = beli, hargaJual = jual)
        }

        val cached = timberDao.getKayuHarga(cleanKayu, cleanTipe)
        if (cached != null) {
            return KayuHargaRate(hargaBeli = cached.hargaBeli, hargaJual = cached.hargaJual)
        }
        return KayuHargaRate()
    }

    data class KayuCbmLookupResult(
        val cbm: Double = 0.0,
        val fromMasterTable: Boolean = false
    )

    /**
     * Mengunduh tabel referensi kubikasi `produksi.kayu_cbm` ke SQLite lokal agar lookup
     * `select cbm from produksi.kayu_cbm where d = ? and p = ?` tersedia offline maupun online.
     */
    suspend fun refreshKayuCbmFromServer(): Result<Int> {
        val sql = """
            select d, p, cbm
            from produksi.kayu_cbm
            where cbm > 0
        """.trimIndent()
        var res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
        if (res.isFailure && res.exceptionOrNull()?.message.orEmpty().contains("Unknown column", ignoreCase = true)) {
            res = DatabaseHelpers.selQry(context, sessionDao, "produksi", "select * from produksi.kayu_cbm")
        }
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal memuat master kayu_cbm."))
        }
        val mapped = res.getOrDefault(emptyList()).mapNotNull { row ->
            val dVal = (row["d"] ?: row["D"] ?: row["diameter"])?.toDoubleOrNull() ?: return@mapNotNull null
            val pVal = (row["p"] ?: row["P"] ?: row["panjang"])?.toDoubleOrNull() ?: return@mapNotNull null
            val cbmVal = (row["cbm"] ?: row["cbm_log"])?.toDoubleOrNull() ?: return@mapNotNull null
            if (dVal <= 0.0 || pVal <= 0.0 || cbmVal <= 0.0) return@mapNotNull null
            KayuCbmEntity(d = dVal, p = pVal, cbm = cbmVal)
        }
        timberDao.replaceAllKayuCbm(mapped)
        return Result.success(mapped.size)
    }

    /**
     * Mengambil nilai CBM dari `produksi.kayu_cbm` (`select cbm from produksi.kayu_cbm where d = ? and p = ? limit 1`)
     * dengan fallback cache SQLite lokal dan rumus cadangan `(D * D * P) / 200000`.
     * Menjamin nilai CBM > 0 bila P > 0 dan D > 0 agar perkalian harga selalu valid.
     */
    suspend fun lookupKayuCbm(panjang: Double, diameter: Double): KayuCbmLookupResult {
        if (panjang <= 0.0 || diameter <= 0.0) {
            return KayuCbmLookupResult(cbm = 0.0, fromMasterTable = false)
        }

        val sql = """
            select cbm
            from produksi.kayu_cbm
            where d = ? and p = ?
            limit 1
        """.trimIndent()
        val res = DatabaseHelpers.selQry(
            context = context,
            sessionDao = sessionDao,
            databaseName = "produksi",
            sql = sql,
            params = listOf(diameter, panjang)
        )
        val remoteCbm = res.getOrNull()
            ?.firstOrNull()
            ?.let { row -> (row["cbm"] ?: row["cbm_log"] ?: row.values.firstOrNull())?.toDoubleOrNull() }
            ?.takeIf { it > 0.0 }
        if (remoteCbm != null) {
            timberDao.upsertKayuCbm(KayuCbmEntity(d = diameter, p = panjang, cbm = remoteCbm))
            return KayuCbmLookupResult(cbm = remoteCbm, fromMasterTable = true)
        }

        val cached = timberDao.getKayuCbm(d = diameter, p = panjang)?.cbm?.takeIf { it > 0.0 }
        if (cached != null) {
            return KayuCbmLookupResult(cbm = cached, fromMasterTable = true)
        }

        val fallbackCbm = AppHelpers.calculateCbmLog(panjangM = panjang, diameterCm = diameter)
        return KayuCbmLookupResult(cbm = fallbackCbm, fromMasterTable = false)
    }

    /**
     * Mencari histori harga beli (`rp_beli`) terakhir untuk kombinasi jenis kayu, tipe log, dan supplier.
     */
    suspend fun lookupHistoricalRpBeli(kayu: String, tipeLog: String, idSup: Long): Double {
        if (idSup > 0L) {
            val sql = """
                select a.rp_beli
                from produksi.kayu_log a
                left join produksi.kayu_masuk b on a.id_masuk = b.ID
                where a.kayu = ? and a.tipe_log = ? and b.id_sup = ?
                order by b.tgl desc, a.ID desc
                limit 1
            """.trimIndent()
            val serverPrice = DatabaseHelpers.selQr(
                context, sessionDao, "produksi", sql, listOf(kayu, tipeLog, idSup)
            )?.toDoubleOrNull()
            if (serverPrice != null && serverPrice > 0.0) return serverPrice

            val localPrice = timberDao.getLastLocalHarga(kayu, tipeLog, idSup)
            if (localPrice != null && localPrice > 0.0) return localPrice
        }
        return 0.0
    }

    /**
     * Menyimpan Nota dan detail kayu log ke SQLite lokal.
     * Menolak perubahan secara tegas jika nota sudah berstatus `SYNCED_LOCKED`.
     */
    suspend fun saveLocalNota(
        notaInput: KayuMasukEntity,
        logsInput: List<KayuLogEntity>
    ): Result<KayuMasukEntity> {
        if (notaInput.localId > 0L) {
            val existing = timberDao.getNotaById(notaInput.localId)
            if (existing?.syncStatus == SyncStatus.SYNCED_LOCKED) {
                return Result.failure(
                    IllegalStateException("Nota ${existing.kodeNota} sudah tersinkronisasi online dan TERKUNCI PENUH untuk audit pabrik.")
                )
            }
        }

        val grouping = AppHelpers.deriveDateGrouping(notaInput.tgl)
        val validation = AppHelpers.validateNotaMandatoryFields(notaInput, logsInput)
        val nextStatus = if (validation.isCompleteForServer) {
            SyncStatus.READY_TO_SYNC
        } else {
            SyncStatus.LOCAL_DRAFT
        }

        val totalPcs = logsInput.size
        val totalCbm = AppHelpers.sumCbmRoundUp2(logsInput.map { it.cbmLog })
        val totalRp = logsInput.sumOf { it.rpBeli }
        val logKeterangan = AppHelpers.buildKayuLogKeterangan(
            namaSupplier = notaInput.namaSup,
            gudang = notaInput.gudang,
            lokasi = notaInput.lokasi
        )

        val preparedNota = notaInput.copy(
            weekNumber = grouping.weekNumber,
            hariLabel = grouping.hariLabel,
            wulanLabel = grouping.wulanLabel,
            jmlPcs = totalPcs,
            totalCbm = totalCbm,
            totalRp = totalRp,
            syncStatus = nextStatus,
            updatedAtMs = System.currentTimeMillis()
        )

        val cleanLogs = logsInput.map { log ->
            val effectiveId = log.serverId ?: log.localId.takeIf { it > 0L }
            log.copy(
                localId = 0L,
                notaLocalId = preparedNota.localId,
                uidMatitem = effectiveId?.toString().orEmpty(),
                fcode = log.fcode.ifBlank { AppHelpers.buildKayuLogFcode(log.nomerBarcode) },
                kode = effectiveId?.let { AppHelpers.buildKayuLogKode(it) }.orEmpty(),
                keterangan = logKeterangan,
                syncStatus = nextStatus
            )
        }

        val savedMaster = timberDao.saveNotaWithLogsAndRefreshMaster(
            preparedNota = preparedNota,
            preparedLogs = cleanLogs
        )

        return Result.success(savedMaster)
    }

    /**
     * Menghapus nota lokal beserta detailnya (didahului penghapusan detail).
     * Ditolak jika nota sudah `SYNCED_LOCKED`.
     */
    suspend fun deleteLocalNota(localId: Long): Result<Unit> {
        val existing = timberDao.getNotaById(localId)
            ?: return Result.failure(IllegalArgumentException("Nota tidak ditemukan."))
        if (existing.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.failure(
                IllegalStateException("Nota ${existing.kodeNota} TERKUNCI PENUH karena sudah tercatat di pusat data.")
            )
        }
        timberDao.deleteUnlockedLogsForNota(localId)
        timberDao.deleteUnlockedNota(localId)
        return Result.success(Unit)
    }

    /**
     * Menghapus nota Penerimaan Kayu Log dari `produksi.kayu_masuk` beserta seluruh detail
     * di `produksi.kayu_log` (`id_masuk = <id master>`) dalam satu transaksi MySQL atomik,
     * lalu menghapus master & detail dari SQLite lokal. Untuk draf lokal (`serverId == null`),
     * penghapusan dilakukan langsung di SQLite lokal.
     */
    suspend fun deletePenerimaanKayu(nota: KayuMasukEntity): Result<Int> = withContext(Dispatchers.IO) {
        if (nota.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return@withContext Result.failure(
                IllegalStateException("Nota ${nota.kodeNota} sudah disetor ke server / TERKUNCI dan tidak dapat dihapus.")
            )
        }
        val serverId = nota.serverId
        if (serverId == null || serverId <= 0L) {
            val localLogs = if (nota.localId > 0L) {
                timberDao.deleteAllLogsForNota(nota.localId)
            } else 0
            if (nota.localId > 0L) {
                timberDao.deleteNotaByIdAnyStatus(nota.localId)
            }
            return@withContext Result.success(localLogs)
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val cols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_masuk") }
                .getOrDefault(emptyList())
            val idColName = findRemoteColumn(cols, "ID", "id", "id_masuk")?.name ?: "ID"

            val deletedLogs = conn.prepareStatement(
                "DELETE FROM produksi.kayu_log WHERE id_masuk = ?"
            ).use { stmt ->
                stmt.setLong(1, serverId)
                stmt.executeUpdate()
            }

            conn.prepareStatement(
                "DELETE FROM produksi.kayu_masuk WHERE ${safeSqlIdent(idColName)} = ?"
            ).use { stmt ->
                stmt.setLong(1, serverId)
                stmt.executeUpdate()
            }

            deletedLogs
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage
                ?: "Gagal menghapus data penerimaan di server. Pastikan koneksi aktif."
            return@withContext Result.failure(IllegalStateException(err))
        }

        if (nota.localId > 0L) {
            timberDao.deleteAllLogsForNota(nota.localId)
            timberDao.deleteNotaByIdAnyStatus(nota.localId)
        }
        Result.success(txResult.getOrDefault(0))
    }

    /**
     * Menyinkronkan satu nota lokal ke MySQL Server secara atomik (master lalu detail),
     * dan langsung mengunci status menjadi `SYNCED_LOCKED` apabila sukses!
     */
    suspend fun syncNotaToMySql(localId: Long): Result<KayuMasukEntity> {
        val nota = timberDao.getNotaById(localId)
            ?: return Result.failure(IllegalArgumentException("Nota tidak ditemukan."))
        if (nota.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(nota)
        }
        val logs = timberDao.getLogsForNota(localId)
        val validation = AppHelpers.validateNotaMandatoryFields(nota, logs)
        if (!validation.isCompleteForServer) {
            return Result.failure(
                IllegalStateException(
                    "Isian bertanda (*) belum lengkap (${validation.missingFields.joinToString(", ")})."
                )
            )
        }

        val config = sessionDao.getConfig()
        val adminTeli = nota.adminTeli.trim().ifBlank { config?.adminTeliKayu.orEmpty().trim() }
        val totalPcs = logs.size
        val totalCbm = AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog })
        val totalRp = logs.sumOf { it.rpBeli }
        val logKeterangan = AppHelpers.buildKayuLogKeterangan(
            namaSupplier = nota.namaSup,
            gudang = nota.gudang,
            lokasi = nota.lokasi
        )

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val masterCols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_masuk") }
                .getOrDefault(emptyList())
            val masterIdColMeta = findRemoteColumn(masterCols, "ID", "id")
                ?: masterCols.firstOrNull { it.isAutoIncrement }

            val generatedMasterId = if (masterCols.isNotEmpty()) {
                val masterPairs = linkedMapOf<String, Any?>()
                var manualMasterId: Long? = null

                if (masterIdColMeta != null && !masterIdColMeta.isAutoIncrement) {
                    val nextMasterId = conn.prepareStatement(
                        "select coalesce(max(${safeSqlIdent(masterIdColMeta.name)}), 0) + 1 from produksi.kayu_masuk"
                    ).use { stmt ->
                        stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L }
                    }
                    masterPairs[masterIdColMeta.name] = nextMasterId
                    manualMasterId = nextMasterId
                }

                for (col in masterCols) {
                    if (col.isAutoIncrement || col.isGenerated || col.isBlobType()) continue
                    if (masterPairs.containsKey(col.name)) continue
                    val value: Any? = when (col.name.lowercase()) {
                        "kode", "nota", "no_nota" -> nota.kodeNota
                        "tgl", "tanggal" -> nota.tgl
                        "id_sup", "sup_id", "id_supplier" -> nota.idSup
                        "gudang" -> nota.gudang
                        "lokasi" -> nota.lokasi
                        "asal" -> nota.asal
                        "admin_teli", "admin" -> adminTeli
                        "jml", "pcs", "qty" -> totalPcs
                        "cbm", "total_cbm" -> totalCbm
                        "tot_rp", "total_rp", "rp" -> totalRp
                        "ket", "keterangan" -> ""
                        else -> if (!col.isNullable && !col.hasDefault) {
                            defaultFallbackValueForColumn(col, nota.tgl)
                        } else {
                            null
                        }
                    }
                    val shouldInclude = col.name.lowercase() in setOf(
                        "kode", "nota", "no_nota", "tgl", "tanggal",
                        "id_sup", "sup_id", "id_supplier", "gudang", "lokasi", "asal",
                        "admin_teli", "admin", "jml", "pcs", "qty",
                        "cbm", "total_cbm", "tot_rp", "total_rp", "rp",
                        "ket", "keterangan"
                    ) || (!col.isNullable && !col.hasDefault)
                    if (shouldInclude) {
                        masterPairs[col.name] = value
                    }
                }

                val mColsSql = masterPairs.keys.joinToString(", ") { safeSqlIdent(it) }
                val mPlaceholdersSql = masterPairs.keys.joinToString(", ") { "?" }
                val masterSql = "insert into produksi.kayu_masuk($mColsSql) values ($mPlaceholdersSql)"
                val insertedKey = conn.prepareStatement(
                    masterSql,
                    java.sql.Statement.RETURN_GENERATED_KEYS
                ).use { stmt ->
                    DatabaseHelpers.bindParameters(stmt, masterPairs.values.toList())
                    stmt.executeUpdate()
                    stmt.generatedKeys.use { rs ->
                        if (rs.next()) rs.getLong(1) else 0L
                    }
                }
                manualMasterId ?: insertedKey
            } else {
                val masterSql = """
                    insert into produksi.kayu_masuk(kode, tgl, id_sup, gudang, lokasi, asal, admin_teli, jml, cbm, tot_rp, ket)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
                conn.prepareStatement(
                    masterSql,
                    java.sql.Statement.RETURN_GENERATED_KEYS
                ).use { stmt ->
                    stmt.setString(1, nota.kodeNota)
                    stmt.setString(2, nota.tgl)
                    stmt.setLong(3, nota.idSup)
                    stmt.setString(4, nota.gudang)
                    stmt.setString(5, nota.lokasi)
                    stmt.setString(6, nota.asal)
                    stmt.setString(7, adminTeli)
                    stmt.setInt(8, totalPcs)
                    stmt.setDouble(9, totalCbm)
                    stmt.setDouble(10, totalRp)
                    stmt.setString(11, "")
                    stmt.executeUpdate()
                    stmt.generatedKeys.use { rs ->
                        if (rs.next()) rs.getLong(1) else 0L
                    }
                }
            }

            if (generatedMasterId <= 0L) {
                throw IllegalStateException("Server tidak mengembalikan nomor pencatatan nota.")
            }

            val detailCols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_log") }
                .getOrDefault(emptyList())
            val papatCols = runCatching { readColumnsFromTable(conn, "produksi", "papat") }
                .getOrDefault(emptyList())
            val papatIdColName = findRemoteColumn(papatCols, "ID", "id")?.name ?: "id"
            val papatNomerColName = findRemoteColumn(papatCols, "nomer", "no_urut", "nomor")?.name ?: "nomer"

            val assignedDetailIds = mutableListOf<Long>()
            val assignedNomers = mutableListOf<String>()
            val assignedFcodes = mutableListOf<String>()

            fun uidValueForColumn(col: RemoteColumnMeta, detailId: Long): Any {
                return if (col.dataType in setOf("tinyint", "smallint", "mediumint", "int", "integer", "bigint")) {
                    detailId
                } else {
                    detailId.toString()
                }
            }

            fun nomerValueForColumn(col: RemoteColumnMeta?, nomerText: String, detailId: Long): Any {
                return if (col != null && col.dataType in setOf("tinyint", "smallint", "mediumint", "int", "integer", "bigint")) {
                    nomerText.toLongOrNull() ?: detailId
                } else {
                    nomerText
                }
            }

            fun lookupPapatNomer(detailId: Long): String? {
                if (papatCols.isEmpty()) return null
                return runCatching {
                    conn.prepareStatement(
                        "select ${safeSqlIdent(papatNomerColName)} from produksi.papat where ${safeSqlIdent(papatIdColName)} = ? limit 1"
                    ).use { pStmt ->
                        pStmt.setLong(1, detailId)
                        pStmt.executeQuery().use { rs ->
                            if (rs.next()) rs.getString(1) else null
                        }
                    }
                }.getOrNull()
            }

            fun resolveFcodeForDetail(
                col: RemoteColumnMeta?,
                detailId: Long,
                fallbackBarcode: String
            ): Pair<Any?, String> {
                val papatNomer = lookupPapatNomer(detailId)
                val fcodeStr = AppHelpers.resolveKayuLogFcode(
                    papatNomer = papatNomer,
                    fallbackBarcode = fallbackBarcode,
                    detailId = detailId,
                    isColumnNullable = col == null || col.isNullable
                )
                val boundVal: Any? = when {
                    fcodeStr == null -> null
                    col != null && col.dataType in setOf("tinyint", "smallint", "mediumint", "int", "integer", "bigint") ->
                        fcodeStr.toLongOrNull() ?: if (!col.isNullable) detailId else null
                    else -> fcodeStr
                }
                return boundVal to (fcodeStr ?: "")
            }

            if (detailCols.isNotEmpty()) {
                val dIdCol = findRemoteColumn(detailCols, "ID", "id")
                    ?: detailCols.firstOrNull { it.isAutoIncrement }
                val nomerCol = detailCols.firstOrNull { it.name.lowercase() in setOf("nomer", "no_barcode", "barcode") }
                val uidCol = findRemoteColumn(detailCols, "uid_matitem")
                val kodeCol = detailCols.firstOrNull { it.name.equals("kode", ignoreCase = true) }
                val fcodeCol = detailCols.firstOrNull { it.name.equals("fcode", ignoreCase = true) }

                val knownDetailCols = setOf(
                    "nomer", "no_barcode", "barcode", "kode_log",
                    "uid_matitem", "fcode", "kode",
                    "p", "panjang", "d", "diameter", "cbm_log", "cbm", "volum",
                    "id_masuk", "tipe_log", "tipe", "kayu", "jenis_kayu",
                    "rp_beli", "harga", "rp_jual", "harga_jual",
                    "tgl", "tanggal", "id_sup", "gudang", "lokasi", "asal",
                    "nota", "no_nota", "kode_nota", "admin_teli", "admin", "ket", "keterangan", "kategori"
                )
                val targetCols = detailCols.filter { col ->
                    if (col.isAutoIncrement || col.isGenerated || col.isBlobType()) return@filter false
                    val isManualPk = dIdCol != null && col.name.equals(dIdCol.name, ignoreCase = true)
                    isManualPk || col.name.lowercase() in knownDetailCols || (!col.isNullable && !col.hasDefault)
                }

                val dColsSql = targetCols.joinToString(", ") { safeSqlIdent(it.name) }
                val dPlaceholdersSql = targetCols.joinToString(", ") { "?" }
                val detailSql = "insert into produksi.kayu_log($dColsSql) values ($dPlaceholdersSql)"

                if (dIdCol != null && !dIdCol.isAutoIncrement) {
                    var nextDetailId = conn.prepareStatement("select coalesce(max(${safeSqlIdent(dIdCol.name)}), 0) + 1 from produksi.kayu_log")
                        .use { stmt ->
                            stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L }
                        }

                    conn.prepareStatement(detailSql).use { stmt ->
                        for (log in logs) {
                            val rowDetailId = nextDetailId++
                            assignedDetailIds.add(rowDetailId)
                            val generatedNomer = AppHelpers.buildKayuLogNomer(rowDetailId)
                            assignedNomers.add(generatedNomer)
                            val (fcodeBoundVal, fcodeText) = resolveFcodeForDetail(fcodeCol, rowDetailId, generatedNomer)
                            assignedFcodes.add(fcodeText)
                            val kodeVal = AppHelpers.buildKayuLogKode(rowDetailId)
                            val rowParams = targetCols.map { col ->
                                if (col.name.equals(dIdCol.name, ignoreCase = true)) {
                                    rowDetailId
                                } else {
                                    when (col.name.lowercase()) {
                                        "nomer", "no_barcode", "barcode" -> nomerValueForColumn(col, generatedNomer, rowDetailId)
                                        "kode_log" -> log.kodeLog
                                        "uid_matitem" -> uidValueForColumn(col, rowDetailId)
                                        "fcode" -> fcodeBoundVal
                                        "kode" -> kodeVal
                                        "p", "panjang" -> log.panjang
                                        "d", "diameter" -> log.diameter
                                        "cbm_log", "cbm", "volum" -> log.cbmLog
                                        "id_masuk" -> generatedMasterId
                                        "tipe_log", "tipe" -> log.tipeLog
                                        "kayu", "jenis_kayu" -> log.kayu
                                        "rp_beli", "harga" -> log.rpBeli
                                        "rp_jual", "harga_jual" -> log.rpJual
                                        "tgl", "tanggal" -> nota.tgl
                                        "id_sup" -> nota.idSup
                                        "gudang" -> nota.gudang
                                        "lokasi" -> nota.lokasi
                                        "asal" -> nota.asal
                                        "nota", "no_nota", "kode_nota" -> nota.kodeNota
                                        "admin_teli", "admin" -> adminTeli
                                        "ket", "keterangan" -> logKeterangan
                                        "kategori" -> log.kategori.ifBlank { "-" }
                                        else -> defaultFallbackValueForColumn(col, nota.tgl)
                                    }
                                }
                            }
                            DatabaseHelpers.bindParameters(stmt, rowParams)
                            stmt.addBatch()
                        }
                        stmt.executeBatch()
                    }
                } else {
                    val tempBase = ((System.nanoTime() / 1000L) % 800_000L) + 100_000L
                    val idColNameForUpdate = dIdCol?.name ?: "ID"

                    conn.prepareStatement(
                        detailSql,
                        java.sql.Statement.RETURN_GENERATED_KEYS
                    ).use { stmt ->
                        logs.forEachIndexed { idx, log ->
                            val tempSeq = tempBase + idx
                            val rowParams = targetCols.map { col ->
                                when (col.name.lowercase()) {
                                    "nomer", "no_barcode", "barcode" -> {
                                        if (col.dataType in setOf("tinyint", "smallint", "mediumint", "int", "integer", "bigint")) {
                                            if (col.dataType == "bigint") 9_000_000_000_000L + tempSeq else tempSeq
                                        } else {
                                            "T$tempSeq"
                                        }
                                    }
                                    "kode_log" -> log.kodeLog
                                    "uid_matitem" -> uidValueForColumn(col, tempSeq)
                                    "fcode" -> if (col.dataType in setOf("tinyint", "smallint", "mediumint", "int", "integer", "bigint")) tempSeq else "T$tempSeq"
                                    "kode" -> "KB/T$tempSeq"
                                    "p", "panjang" -> log.panjang
                                    "d", "diameter" -> log.diameter
                                    "cbm_log", "cbm", "volum" -> log.cbmLog
                                    "id_masuk" -> generatedMasterId
                                    "tipe_log", "tipe" -> log.tipeLog
                                    "kayu", "jenis_kayu" -> log.kayu
                                    "rp_beli", "harga" -> log.rpBeli
                                    "rp_jual", "harga_jual" -> log.rpJual
                                    "tgl", "tanggal" -> nota.tgl
                                    "id_sup" -> nota.idSup
                                    "gudang" -> nota.gudang
                                    "lokasi" -> nota.lokasi
                                    "asal" -> nota.asal
                                    "nota", "no_nota", "kode_nota" -> nota.kodeNota
                                    "admin_teli", "admin" -> adminTeli
                                    "ket", "keterangan" -> logKeterangan
                                    "kategori" -> log.kategori.ifBlank { "-" }
                                    else -> defaultFallbackValueForColumn(col, nota.tgl)
                                }
                            }
                            DatabaseHelpers.bindParameters(stmt, rowParams)
                            stmt.executeUpdate()
                            val genDetailId = stmt.generatedKeys.use { rs ->
                                if (rs.next()) rs.getLong(1) else 0L
                            }.let { key ->
                                if (key > 0L) key else {
                                    conn.createStatement().use { idStmt ->
                                        idStmt.executeQuery("select last_insert_id()").use { rs ->
                                            if (rs.next()) rs.getLong(1) else 0L
                                        }
                                    }
                                }
                            }
                            if (genDetailId <= 0L) {
                                throw IllegalStateException("Server tidak mengembalikan ID detail kayu_log.")
                            }
                            assignedDetailIds.add(genDetailId)
                            val realNomer = AppHelpers.buildKayuLogNomer(genDetailId)
                            assignedNomers.add(realNomer)

                            val (fcodeBoundVal, fcodeText) = resolveFcodeForDetail(fcodeCol, genDetailId, realNomer)
                            assignedFcodes.add(fcodeText)

                            val updateAssignments = mutableListOf<String>()
                            val updateParams = mutableListOf<Any?>()
                            if (nomerCol != null && !nomerCol.isGenerated) {
                                updateAssignments.add("${safeSqlIdent(nomerCol.name)} = ?")
                                updateParams.add(nomerValueForColumn(nomerCol, realNomer, genDetailId))
                            }
                            if (uidCol != null && !uidCol.isGenerated) {
                                updateAssignments.add("${safeSqlIdent(uidCol.name)} = ?")
                                updateParams.add(uidValueForColumn(uidCol, genDetailId))
                            }
                            if (kodeCol != null && !kodeCol.isGenerated) {
                                updateAssignments.add("${safeSqlIdent(kodeCol.name)} = ?")
                                updateParams.add(AppHelpers.buildKayuLogKode(genDetailId))
                            }
                            if (fcodeCol != null && !fcodeCol.isGenerated) {
                                updateAssignments.add("${safeSqlIdent(fcodeCol.name)} = ?")
                                updateParams.add(fcodeBoundVal)
                            }
                            if (updateAssignments.isNotEmpty()) {
                                updateParams.add(genDetailId)
                                val updateSql = "update produksi.kayu_log set ${updateAssignments.joinToString(", ")} where ${safeSqlIdent(idColNameForUpdate)} = ?"
                                conn.prepareStatement(updateSql).use { uStmt ->
                                    DatabaseHelpers.bindParameters(uStmt, updateParams)
                                    uStmt.executeUpdate()
                                }
                            }
                        }
                    }
                }
            } else {
                // Fallback jika metadata kolom tidak terbaca
                var nextDetailId = conn.prepareStatement("select coalesce(max(ID), 0) + 1 from produksi.kayu_log")
                    .use { stmt ->
                        stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L }
                    }

                val detailSql = """
                    insert into produksi.kayu_log(ID, nomer, kode_log, P, D, cbm_log, id_masuk, tipe_log, kayu, rp_beli)
                    values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """.trimIndent()
                conn.prepareStatement(detailSql).use { stmt ->
                    for (log in logs) {
                        val rowDetailId = nextDetailId++
                        assignedDetailIds.add(rowDetailId)
                        val realNomer = AppHelpers.buildKayuLogNomer(rowDetailId)
                        assignedNomers.add(realNomer)
                        assignedFcodes.add(
                            lookupPapatNomer(rowDetailId)?.let { AppHelpers.buildKayuLogFcode(it) }
                                ?: AppHelpers.buildKayuLogFcode(realNomer)
                        )
                        stmt.setLong(1, rowDetailId)
                        stmt.setString(2, realNomer)
                        stmt.setString(3, log.kodeLog)
                        stmt.setDouble(4, log.panjang)
                        stmt.setDouble(5, log.diameter)
                        stmt.setDouble(6, log.cbmLog)
                        stmt.setLong(7, generatedMasterId)
                        stmt.setString(8, log.tipeLog)
                        stmt.setString(9, log.kayu)
                        stmt.setDouble(10, log.rpBeli)
                        stmt.addBatch()
                    }
                    stmt.executeBatch()
                }
            }

            // Sinkronkan field master kayu_masuk (jml = COUNT detail, cbm = SUM cbm_log) langsung dari kayu_log
            val mIdName = masterIdColMeta?.name ?: "ID"
            val jmlColName = findRemoteColumn(masterCols, "jml", "pcs", "qty")?.name ?: "jml"
            val cbmMasterColName = findRemoteColumn(masterCols, "cbm", "total_cbm")?.name ?: "cbm"
            val fkColName = findRemoteColumn(detailCols, "id_masuk")?.name ?: "id_masuk"
            val cbmDetailColName = findRemoteColumn(detailCols, "cbm_log", "cbm", "volum")?.name ?: "cbm_log"
            val syncMasterTotalsSql = """
                update produksi.kayu_masuk
                set ${safeSqlIdent(jmlColName)} = (select count(*) from produksi.kayu_log where ${safeSqlIdent(fkColName)} = ?),
                    ${safeSqlIdent(cbmMasterColName)} = (select coalesce(round(sum(${safeSqlIdent(cbmDetailColName)}), 2), 0) from produksi.kayu_log where ${safeSqlIdent(fkColName)} = ?)
                where ${safeSqlIdent(mIdName)} = ?
            """.trimIndent()
            conn.prepareStatement(syncMasterTotalsSql).use { mStmt ->
                mStmt.setLong(1, generatedMasterId)
                mStmt.setLong(2, generatedMasterId)
                mStmt.setLong(3, generatedMasterId)
                mStmt.executeUpdate()
            }

            listOf(
                generatedMasterId,
                assignedDetailIds.toList(),
                assignedNomers.toList(),
                assignedFcodes.toList()
            )
        }

        if (txResult.isFailure) {
            val errMsg = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim data ke pusat data."
            timberDao.updateNota(nota.copy(lastSyncError = errMsg))
            return Result.failure(IllegalStateException(errMsg))
        }

        val txData = txResult.getOrThrow()
        val serverId = txData[0] as Long
        @Suppress("UNCHECKED_CAST")
        val serverDetailIds = txData[1] as List<Long>
        @Suppress("UNCHECKED_CAST")
        val serverNomers = txData[2] as List<String>
        @Suppress("UNCHECKED_CAST")
        val serverFcodes = txData[3] as List<String>
        // KUNCI PENUH NOTA & SELURUH DETAILNYA setelah sync sukses
        val lockedNota = nota.copy(
            serverId = serverId,
            adminTeli = adminTeli,
            jmlPcs = totalPcs,
            totalCbm = totalCbm,
            totalRp = totalRp,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        timberDao.updateNota(lockedNota)
        val lockedLogs = logs.mapIndexed { idx, item ->
            val detailServerId = serverDetailIds.getOrNull(idx) ?: item.serverId ?: item.localId
            val resolvedNomer = serverNomers.getOrNull(idx)?.takeIf { it.isNotBlank() }
                ?: AppHelpers.buildKayuLogNomer(detailServerId)
            val resolvedFcode = serverFcodes.getOrNull(idx)?.takeIf { it.isNotBlank() }
                ?: item.fcode.ifBlank { AppHelpers.buildKayuLogFcode(resolvedNomer) }
            item.copy(
                serverId = serverDetailIds.getOrNull(idx) ?: item.serverId,
                idMasukServer = serverId,
                nomerBarcode = resolvedNomer,
                uidMatitem = detailServerId.toString(),
                fcode = resolvedFcode,
                kode = AppHelpers.buildKayuLogKode(detailServerId),
                keterangan = logKeterangan,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        timberDao.insertLogs(lockedLogs)
        timberDao.syncMasterTotalsFromDetails(nota.localId)
        return Result.success(timberDao.getNotaById(nota.localId) ?: lockedNota)
    }

    /**
     * Menjalankan Smart Sync untuk semua nota lokal yang bertatus `READY_TO_SYNC`.
     */
    suspend fun syncAllReadyNotas(): Pair<Int, Int> {
        val pending = timberDao.getPendingNotas().filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { nota ->
            if (syncNotaToMySql(nota.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }

    // --- Helper Metadata Tabel MySQL ---

    data class RemoteTableSyncResult(
        val tableMatched: Boolean,
        val matchedTableName: String? = null,
        val syncedCount: Int = 0
    )

    private data class RemoteColumnMeta(
        val name: String,
        val dataType: String,
        val isAutoIncrement: Boolean,
        val isNullable: Boolean,
        val rawType: String = "",
        val hasDefault: Boolean = false,
        val isGenerated: Boolean = false
    )

    private data class DiscoveredRemoteTable(
        val schema: String,
        val table: String,
        val isBaseTable: Boolean,
        val idCol: RemoteColumnMeta?,
        val codeCol: RemoteColumnMeta?,
        val dateCol: RemoteColumnMeta?,
        val partyCol: RemoteColumnMeta?,
        val specCol: RemoteColumnMeta?,
        val qtyCol: RemoteColumnMeta?,
        val unitCol: RemoteColumnMeta?,
        val valueCol: RemoteColumnMeta?,
        val noteCol: RemoteColumnMeta?,
        val operatorCol: RemoteColumnMeta?,
        val cbmCol: RemoteColumnMeta? = null,
        val locationCol: RemoteColumnMeta? = null,
        val priceCol: RemoteColumnMeta? = null,
        val allCols: List<RemoteColumnMeta> = emptyList()
    )

    private data class DiscoveredDetailTable(
        val schema: String,
        val table: String,
        val isBaseTable: Boolean,
        val idCol: RemoteColumnMeta?,
        val fkCol: RemoteColumnMeta,
        val fkMatchesCode: Boolean,
        val codeCol: RemoteColumnMeta?,
        val nameCol: RemoteColumnMeta?,
        val sizeCol: RemoteColumnMeta?,
        val pCol: RemoteColumnMeta?,
        val lCol: RemoteColumnMeta?,
        val tCol: RemoteColumnMeta?,
        val qtyCol: RemoteColumnMeta?,
        val unitCol: RemoteColumnMeta?,
        val cbmCol: RemoteColumnMeta?,
        val priceCol: RemoteColumnMeta?,
        val subtotalCol: RemoteColumnMeta?,
        val noteCol: RemoteColumnMeta?,
        val allCols: List<RemoteColumnMeta>
    )

    private fun safeSqlIdent(name: String): String = "`${name.replace("`", "")}`"

    private fun RemoteColumnMeta.isBlobType(): Boolean =
        dataType in setOf("blob", "tinyblob", "mediumblob", "longblob", "binary", "varbinary")

    private fun parseRemoteNumber(raw: String?): Double? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isBlank()) return null
        val normalized = if (cleaned.contains('.') && cleaned.contains(',')) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned.replace(".", "").replace(",", ".")
            } else {
                cleaned.replace(",", "")
            }
        } else if (cleaned.contains(',')) {
            cleaned.replace(",", ".")
        } else {
            cleaned
        }
        return normalized.toDoubleOrNull()
    }

    private fun formatTrimmedDim(v: Double): String {
        return if (v == v.toLong().toDouble()) v.toLong().toString() else AppHelpers.formatDecimalId(v, 2)
    }

    private fun listCandidateSchemas(
        conn: java.sql.Connection,
        priorityOrder: Map<String, Int>
    ): List<String> {
        val schemas = mutableListOf<String>()
        runCatching {
            conn.createStatement().use { stmt ->
                stmt.executeQuery("SHOW DATABASES").use { rs ->
                    while (rs.next()) {
                        val dbName = rs.getString(1)?.trim().orEmpty()
                        val lower = dbName.lowercase()
                        if (dbName.isNotBlank() &&
                            lower !in setOf("information_schema", "mysql", "performance_schema", "sys", "login_app", "bddhrd")
                        ) {
                            schemas.add(dbName)
                        }
                    }
                }
            }
        }
        return schemas.sortedByDescending { priorityOrder[it.lowercase()] ?: 10 }
            .ifEmpty { listOf("produksi") }
    }

    private fun readColumnsFromTable(
        conn: java.sql.Connection,
        schema: String,
        table: String
    ): List<RemoteColumnMeta> {
        val cols = mutableListOf<RemoteColumnMeta>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery("SHOW COLUMNS FROM ${safeSqlIdent(schema)}.${safeSqlIdent(table)}").use { rs ->
                while (rs.next()) {
                    val name = rs.getString("Field")?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val rawType = rs.getString("Type")?.lowercase().orEmpty()
                    val baseType = rawType.substringBefore("(").trim()
                    val isNull = rs.getString("Null").equals("YES", ignoreCase = true)
                    val defaultVal = rs.getString("Default")
                    val extra = rs.getString("Extra").orEmpty()
                    cols.add(
                        RemoteColumnMeta(
                            name = name,
                            dataType = baseType,
                            isAutoIncrement = extra.contains("auto_increment", ignoreCase = true),
                            isNullable = isNull,
                            rawType = rawType,
                            hasDefault = defaultVal != null,
                            isGenerated = extra.contains("generated", ignoreCase = true)
                        )
                    )
                }
            }
        }
        return cols
    }

    private fun defaultFallbackValueForColumn(col: RemoteColumnMeta, todayIso: String): Any {
        return when (col.dataType) {
            "enum" -> {
                val match = Regex("""'([^']*)'""").find(col.rawType)
                match?.groupValues?.getOrNull(1) ?: ""
            }
            "tinyint", "smallint", "mediumint", "int", "integer", "bigint", "bit", "bool", "boolean" -> 0
            "decimal", "numeric", "float", "double", "real" -> 0.0
            "date" -> todayIso.ifBlank { AppHelpers.todayIsoDate() }
            "datetime", "timestamp" -> "${todayIso.ifBlank { AppHelpers.todayIsoDate() }} 00:00:00"
            "time" -> "00:00:00"
            "year" -> AppHelpers.extractYearFromIsoDate(todayIso).first
            else -> ""
        }
    }

    private fun findRemoteColumn(cols: List<RemoteColumnMeta>, vararg candidates: String): RemoteColumnMeta? {
        for (cand in candidates) {
            val exact = cols.firstOrNull { it.name.equals(cand, ignoreCase = true) }
            if (exact != null) return exact
        }
        for (cand in candidates) {
            val partial = cols.firstOrNull { it.name.contains(cand, ignoreCase = true) }
            if (partial != null) return partial
        }
        return null
    }

    private fun resolveSupplierNamesOnConnection(
        conn: java.sql.Connection,
        supplierIds: Collection<Long>
    ): Map<Long, String> {
        val cleanIds = supplierIds.filter { it > 0L }.distinct()
        if (cleanIds.isEmpty()) return emptyMap()
        val resolved = HashMap<Long, String>(cleanIds.size)
        cleanIds.chunked(150).forEach { chunk ->
            val placeholders = chunk.joinToString(", ") { "?" }
            val sql = "SELECT _id, name_, code_ FROM `bahan`.`suppliers` WHERE _id IN ($placeholders)"
            runCatching {
                conn.prepareStatement(sql).use { stmt ->
                    chunk.forEachIndexed { idx, id -> stmt.setLong(idx + 1, id) }
                    stmt.executeQuery().use { rs ->
                        while (rs.next()) {
                            val id = rs.getString(1)?.trim()?.toLongOrNull() ?: continue
                            val name = rs.getString(2)?.trim().orEmpty()
                            val code = rs.getString(3)?.trim().orEmpty()
                            if (name.isNotBlank()) {
                                val display = if (code.isNotBlank()) {
                                    "$name (${code.padStart(3, '0')})"
                                } else {
                                    name
                                }
                                resolved[id] = display
                            }
                        }
                    }
                }
            }
        }
        return resolved
    }

    private fun queryRowsFromDiscoveredTable(
        conn: java.sql.Connection,
        meta: DiscoveredRemoteTable,
        tglAwal: String,
        tglAkhir: String
    ): List<Map<String, String>> {
        val selectCols = if (meta.allCols.isNotEmpty()) {
            meta.allCols.filterNot { it.isBlobType() }.distinctBy { it.name }
        } else {
            listOfNotNull(
                meta.idCol,
                meta.codeCol,
                meta.dateCol,
                meta.partyCol,
                meta.specCol,
                meta.qtyCol,
                meta.unitCol,
                meta.cbmCol,
                meta.priceCol,
                meta.valueCol,
                meta.locationCol,
                meta.noteCol,
                meta.operatorCol
            ).distinctBy { it.name }
        }
        if (selectCols.isEmpty()) return emptyList()

        val colsProjection = selectCols.joinToString(", ") { safeSqlIdent(it.name) }
        val fqTable = "${safeSqlIdent(meta.schema)}.${safeSqlIdent(meta.table)}"
        val hasDateFilter = meta.dateCol != null && tglAwal.isNotBlank() && tglAkhir.isNotBlank()
        val whereClause = if (hasDateFilter) {
            "WHERE ${safeSqlIdent(meta.dateCol!!.name)} >= ? AND ${safeSqlIdent(meta.dateCol.name)} <= CONCAT(?, ' 23:59:59')"
        } else {
            ""
        }
        val orderByParts = buildList {
            meta.dateCol?.let { add("${safeSqlIdent(it.name)} DESC") }
            meta.idCol?.let { add("${safeSqlIdent(it.name)} DESC") }
        }
        val orderByClause = if (orderByParts.isNotEmpty()) "ORDER BY ${orderByParts.joinToString(", ")}" else ""
        val sql = "SELECT $colsProjection FROM $fqTable $whereClause $orderByClause LIMIT 300".trim()

        val fetchedRows = mutableListOf<Map<String, String>>()
        conn.prepareStatement(sql).use { stmt ->
            if (hasDateFilter) {
                stmt.setString(1, tglAwal)
                stmt.setString(2, tglAkhir)
            }
            stmt.executeQuery().use { rs ->
                val rsMeta = rs.metaData
                val colCount = rsMeta.columnCount
                while (rs.next()) {
                    val row = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
                    for (i in 1..colCount) {
                        val label = rsMeta.getColumnLabel(i)
                        row[label] = runCatching { rs.getString(i) ?: "" }.getOrDefault("")
                    }
                    fetchedRows.add(row)
                }
            }
        }
        return fetchedRows
    }

    // --- Modul Penerimaan MDF & Aktivitas Rebusan (Terpisah ke `PenerimaanEntity` & `PenerimaanDao`) ---

    private val discoveredPenerimaanTableCache = java.util.concurrent.ConcurrentHashMap<String, DiscoveredRemoteTable?>()
    private val discoveredPenerimaanDetailTableCache = java.util.concurrent.ConcurrentHashMap<String, DiscoveredDetailTable?>()

    fun observePenerimaan(
        jenisPenerimaan: String,
        tglAwal: String = "",
        tglAkhir: String = ""
    ): Flow<List<PenerimaanEntity>> {
        return if (tglAwal.isBlank() && tglAkhir.isBlank()) {
            penerimaanDao.observeByJenis(jenisPenerimaan)
        } else {
            penerimaanDao.observeByJenisInRange(jenisPenerimaan, tglAwal, tglAkhir)
        }
    }

    fun observePenerimaanWithDetails(
        jenisPenerimaan: String,
        tglAwal: String = "",
        tglAkhir: String = ""
    ): Flow<List<PenerimaanWithDetails>> {
        return combine(
            observePenerimaan(jenisPenerimaan, tglAwal, tglAkhir),
            penerimaanDao.observeAllDetails()
        ) { masters, allDetails ->
            val grouped = allDetails.groupBy { it.penerimaanLocalId }
            masters.map { master ->
                PenerimaanWithDetails(
                    master = master,
                    details = grouped[master.localId].orEmpty().sortedBy { it.localId }
                )
            }
        }
    }

    private fun scoreTableForPenerimaan(
        jenisPenerimaan: String,
        schema: String,
        table: String,
        tableType: String
    ): Int {
        val s = schema.lowercase()
        val t = table.lowercase()
        val full = "$s.$t"

        if (t in setOf("kayu_masuk", "kayu_log", "papan_palet", "papan_graji", "papan_oven", "sepekan", "config", "suppliers", "mlebu")) {
            return 0
        }

        val preferredNames = when (jenisPenerimaan) {
            PenerimaanJenis.MDF_MASUK.key -> listOf("mdf_masuk", "terima_mdf", "beli_mdf", "penerimaan_mdf")
            PenerimaanJenis.REBUSAN.key -> listOf("rebusan", "aktivitas_rebusan", "kayu_rebus", "rebus")
            else -> emptyList()
        }

        var score = 0
        val exactIdx = preferredNames.indexOf(t)
        if (exactIdx >= 0) {
            score += 1000 - (exactIdx * 20)
        } else {
            val matched = when (jenisPenerimaan) {
                PenerimaanJenis.MDF_MASUK.key ->
                    full.contains("mdf") && !full.contains("jual") && !full.contains("keluar") && !full.contains("pakai") &&
                        (full.contains("masuk") || full.contains("terima") || full.contains("beli"))
                PenerimaanJenis.REBUSAN.key ->
                    full.contains("rebus")
                else -> false
            }
            if (!matched) return 0
            score += 400
        }

        if (tableType == "BASE TABLE") score += 50
        if (s == "produksi") score += 30
        if (!t.contains("detail") && !t.contains("log") && !t.contains("temp") && !t.contains("item")) score += 20
        return score
    }

    private fun discoverRemotePenerimaanTableOnConnection(
        conn: java.sql.Connection,
        jenisPenerimaan: String,
        forceRediscover: Boolean = false
    ): DiscoveredRemoteTable? {
        if (!forceRediscover && discoveredPenerimaanTableCache.containsKey(jenisPenerimaan)) {
            return discoveredPenerimaanTableCache[jenisPenerimaan]
        }

        val prioritizedSchemas = listCandidateSchemas(
            conn,
            mapOf("produksi" to 100, "gudang" to 90, "bahan" to 80)
        )
        var bestCandidate: Triple<String, String, Boolean>? = null
        var bestScore = 0

        for (schema in prioritizedSchemas) {
            runCatching {
                conn.createStatement().use { stmt ->
                    stmt.executeQuery("SHOW FULL TABLES FROM ${safeSqlIdent(schema)}").use { rs ->
                        while (rs.next()) {
                            val table = rs.getString(1)?.trim().orEmpty()
                            val tableType = if (rs.metaData.columnCount >= 2) rs.getString(2)?.trim().orEmpty() else "BASE TABLE"
                            if (table.isBlank()) continue
                            val score = scoreTableForPenerimaan(jenisPenerimaan, schema, table, tableType)
                            if (score > bestScore) {
                                bestScore = score
                                bestCandidate = Triple(schema, table, tableType.equals("BASE TABLE", ignoreCase = true))
                            }
                        }
                    }
                }
            }
        }

        val chosen = bestCandidate ?: run {
            discoveredPenerimaanTableCache[jenisPenerimaan] = null
            return null
        }

        val (schema, table, isBaseTable) = chosen
        val cols = readColumnsFromTable(conn, schema, table)
        val specCol = findRemoteColumn(
            cols,
            "spesifikasi", "spek", "ukuran", "size", "ketebalan", "tebal", "batch",
            "kamar", "jenis_kayu", "kayu", "jenis", "nama_barang", "barang", "grade"
        )
        val locationCol = findRemoteColumn(cols, "lokasi", "gudang", "asal", "tempat")
        val noteCol = cols.firstOrNull { c ->
            c.name != specCol?.name &&
                c.name != locationCol?.name &&
                listOf("catatan", "keterangan", "ket", "note", "notes", "memo")
                    .any { key -> c.name.equals(key, ignoreCase = true) || c.name.contains(key, ignoreCase = true) }
        }
        val discovered = DiscoveredRemoteTable(
            schema = schema,
            table = table,
            isBaseTable = isBaseTable,
            idCol = findRemoteColumn(cols, "id", "_id", "id_masuk", "id_rebus", "id_rebusan", "id_mdf", "id_terima")
                ?: cols.firstOrNull { it.isAutoIncrement },
            codeCol = findRemoteColumn(cols, "kode_dokumen", "kode_masuk", "kode_rebus", "no_nota", "kode_nota", "nota", "no_dok", "kode", "nomer"),
            dateCol = findRemoteColumn(cols, "tgl_masuk", "tgl_rebus", "tgl_terima", "tgl", "tanggal", "date"),
            partyCol = findRemoteColumn(cols, "nama_sup", "nama_supplier", "supplier_name", "supplier", "id_sup", "id_supplier", "sup_id", "departemen", "dept", "bagian"),
            specCol = specCol,
            qtyCol = findRemoteColumn(cols, "jml_palet", "palet", "jml_lembar", "lembar", "lbr", "jumlah", "qty", "jml", "tot_pcs", "jml_pcs", "pcs", "keping", "batch"),
            unitCol = findRemoteColumn(cols, "satuan", "unit"),
            valueCol = findRemoteColumn(cols, "tot_rp", "total_rp", "nilai_rp", "total_harga", "tot_harga", "harga_total", "rp_total", "grand_total", "subtotal", "sub_total", "rp_beli", "total_beli", "total", "nilai", "nominal", "rp", "harga"),
            noteCol = noteCol,
            operatorCol = findRemoteColumn(cols, "admin_teli", "admin_papan", "admin", "operator", "petugas", "user_name", "user", "created_by"),
            cbmCol = findRemoteColumn(cols, "tot_cbm", "total_cbm", "cbm", "volum", "volume", "vol", "m3", "kubik"),
            locationCol = locationCol,
            priceCol = findRemoteColumn(cols, "harga_beli", "hrg_beli", "rp_beli", "harga_satuan", "harga", "hrg"),
            allCols = cols
        )
        discoveredPenerimaanTableCache[jenisPenerimaan] = discovered
        return discovered
    }

    private fun scoreCandidateDetailTableName(
        jenisPenerimaan: String,
        master: DiscoveredRemoteTable,
        schema: String,
        table: String,
        tableType: String
    ): Int {
        val s = schema.lowercase()
        val t = table.lowercase()
        val mt = master.table.lowercase()
        if (s.equals(master.schema, ignoreCase = true) && t == mt) return 0
        if (t in setOf("kayu_masuk", "kayu_log", "papan_palet", "papan_graji", "papan_oven", "sepekan", "config", "suppliers", "mlebu")) {
            return 0
        }

        val preferredDetailNames = when (jenisPenerimaan) {
            PenerimaanJenis.MDF_MASUK.key -> listOf(
                "mdf_masuk_detail", "detail_mdf_masuk", "mdf_detail", "detail_mdf",
                "mdf_masuk_item", "mdf_item", "mdf_isi", "mdf_log", "mdf_list",
                "mdf_stok", "terima_mdf_detail", "beli_mdf_detail", "mdf"
            )
            PenerimaanJenis.REBUSAN.key -> listOf(
                "rebusan_detail", "detail_rebusan", "rebus_detail", "detail_rebus",
                "kayu_rebus_detail", "rebusan_item", "rebus_item", "rebus_log"
            )
            else -> emptyList()
        }

        var score = 0
        val idx = preferredDetailNames.indexOf(t)
        if (idx >= 0) {
            score += 900 - (idx * 20)
        } else {
            val isMdfRelated = jenisPenerimaan == PenerimaanJenis.MDF_MASUK.key &&
                (t.contains("mdf") || t.startsWith("${mt}_")) &&
                !t.contains("jual") && !t.contains("keluar") && !t.contains("pakai") && !t.contains("sale")
            val isRebusRelated = jenisPenerimaan == PenerimaanJenis.REBUSAN.key &&
                (t.contains("rebus") || t.startsWith("${mt}_"))
            if (!isMdfRelated && !isRebusRelated) return 0
            score += 350
        }
        if (t.contains("detail") || t.contains("item") || t.contains("isi") || t.contains("log") || t.contains("list")) {
            score += 200
        }
        if (s.equals(master.schema, ignoreCase = true)) score += 60
        if (tableType.equals("BASE TABLE", ignoreCase = true)) score += 40
        return score
    }

    private fun discoverRemotePenerimaanDetailTableOnConnection(
        conn: java.sql.Connection,
        jenisPenerimaan: String,
        master: DiscoveredRemoteTable,
        forceRediscover: Boolean = false
    ): DiscoveredDetailTable? {
        val cacheKey = "$jenisPenerimaan|${master.schema}.${master.table}"
        if (!forceRediscover && discoveredPenerimaanDetailTableCache.containsKey(cacheKey)) {
            return discoveredPenerimaanDetailTableCache[cacheKey]
        }

        val prioritizedSchemas = listCandidateSchemas(
            conn,
            mapOf(master.schema.lowercase() to 110, "produksi" to 100, "gudang" to 90, "bahan" to 80)
        )
        val candidates = mutableListOf<Triple<String, String, Int>>()
        val candidateBaseFlag = HashMap<String, Boolean>()

        for (schema in prioritizedSchemas) {
            runCatching {
                conn.createStatement().use { stmt ->
                    stmt.executeQuery("SHOW FULL TABLES FROM ${safeSqlIdent(schema)}").use { rs ->
                        while (rs.next()) {
                            val table = rs.getString(1)?.trim().orEmpty()
                            val tableType = if (rs.metaData.columnCount >= 2) rs.getString(2)?.trim().orEmpty() else "BASE TABLE"
                            if (table.isBlank()) continue
                            val nameScore = scoreCandidateDetailTableName(jenisPenerimaan, master, schema, table, tableType)
                            if (nameScore > 0) {
                                candidates.add(Triple(schema, table, nameScore))
                                candidateBaseFlag["$schema.$table"] = tableType.equals("BASE TABLE", ignoreCase = true)
                            }
                        }
                    }
                }
            }
        }

        val masterIdColName = master.idCol?.name?.takeIf {
            !it.equals("id", ignoreCase = true) && !it.equals("_id", ignoreCase = true)
        }
        val masterCodeColName = master.codeCol?.name?.takeIf {
            !it.equals("kode", ignoreCase = true)
        }

        var bestDetail: DiscoveredDetailTable? = null
        var bestTotalScore = 0

        for ((schema, table, nameScore) in candidates.sortedByDescending { it.third }.take(12)) {
            val cols = runCatching { readColumnsFromTable(conn, schema, table) }.getOrNull().orEmpty()
            if (cols.isEmpty()) continue

            val intFk = findRemoteColumn(
                cols,
                *listOfNotNull(
                    masterIdColName,
                    "id_${master.table}",
                    "id_masuk",
                    "id_mdf_masuk",
                    "id_mdf",
                    "id_rebusan",
                    "id_rebus",
                    "id_terima",
                    "id_penerimaan",
                    "id_nota",
                    "id_master",
                    "id_head",
                    "id_header",
                    "id_parent"
                ).distinct().toTypedArray()
            )
            val codeFk = if (intFk == null) {
                findRemoteColumn(
                    cols,
                    *listOfNotNull(
                        masterCodeColName,
                        "kode_masuk",
                        "kode_mdf",
                        "kode_rebus",
                        "kode_dokumen",
                        "kode_nota",
                        "no_nota"
                    ).distinct().toTypedArray()
                )
            } else {
                null
            }
            val fkCol = intFk ?: codeFk ?: continue

            val idCol = cols.firstOrNull {
                it.name != fkCol.name &&
                    (it.isAutoIncrement || it.name.equals("id", true) || it.name.equals("_id", true) || it.name.equals("id_detail", true))
            }
            val codeCol = cols.firstOrNull {
                it.name != fkCol.name &&
                    listOf("kode_detail", "kode_item", "kode_barang", "kode_log", "kode_mdf", "nomer", "kode")
                        .any { k -> it.name.equals(k, true) || it.name.contains(k, true) }
            }
            val nameCol = cols.firstOrNull {
                it.name != fkCol.name && it.name != codeCol?.name &&
                    listOf("nama_barang", "nama_mdf", "nama_item", "nama", "barang", "item", "jenis_mdf", "jenis_kayu", "kayu", "jenis", "merk", "deskripsi", "grade")
                        .any { k -> it.name.equals(k, true) || it.name.contains(k, true) }
            }
            val sizeCol = findRemoteColumn(cols, "ukuran", "size", "spesifikasi", "spek", "dimensi", "ketebalan", "tebal", "tipe")
            val pCol = findRemoteColumn(cols, "p", "panjang", "p_jadi")
            val lCol = findRemoteColumn(cols, "l", "lebar", "l_jadi")
            val tCol = findRemoteColumn(cols, "t", "tebal", "t_jadi", "tinggi")
            val qtyCol = findRemoteColumn(cols, "lembar", "lbr", "qty", "jml", "jumlah", "pcs", "keping", "kpg", "batang", "btg", "palet", "plt", "ikat", "pack")
            val unitCol = findRemoteColumn(cols, "satuan", "unit")
            val cbmCol = findRemoteColumn(cols, "cbm", "volum", "volume", "vol", "m3", "kubik")
            val priceCol = findRemoteColumn(cols, "harga_beli", "hrg_beli", "rp_beli", "harga_satuan", "harga", "hrg", "price", "tarif")
            val subtotalCol = findRemoteColumn(cols, "subtotal", "sub_total", "tot_rp", "total_rp", "total_harga", "tot_harga", "rp_total", "jumlah_rp", "jml_rp", "nilai", "nominal", "total")
            val noteCol = cols.firstOrNull { c ->
                c.name != fkCol.name && c.name != nameCol?.name && c.name != sizeCol?.name &&
                    listOf("keterangan", "ket", "catatan", "note", "memo")
                        .any { k -> c.name.equals(k, true) || c.name.contains(k, true) }
            }

            val hasPayload = listOfNotNull(nameCol, sizeCol, pCol, lCol, tCol, qtyCol, cbmCol, priceCol, subtotalCol).isNotEmpty()
            if (!hasPayload) continue

            val payloadCount = listOfNotNull(nameCol, sizeCol, qtyCol, cbmCol, priceCol, subtotalCol).size
            val totalScore = nameScore + (if (intFk != null) 2000 else 1200) + (payloadCount * 80)
            if (totalScore > bestTotalScore) {
                bestTotalScore = totalScore
                bestDetail = DiscoveredDetailTable(
                    schema = schema,
                    table = table,
                    isBaseTable = candidateBaseFlag["$schema.$table"] ?: true,
                    idCol = idCol,
                    fkCol = fkCol,
                    fkMatchesCode = (intFk == null && codeFk != null),
                    codeCol = codeCol,
                    nameCol = nameCol,
                    sizeCol = sizeCol,
                    pCol = pCol,
                    lCol = lCol,
                    tCol = tCol,
                    qtyCol = qtyCol,
                    unitCol = unitCol,
                    cbmCol = cbmCol,
                    priceCol = priceCol,
                    subtotalCol = subtotalCol,
                    noteCol = noteCol,
                    allCols = cols
                )
            }
        }

        discoveredPenerimaanDetailTableCache[cacheKey] = bestDetail
        return bestDetail
    }

    private fun queryDetailRowsOnConnection(
        conn: java.sql.Connection,
        detailMeta: DiscoveredDetailTable,
        keys: List<String>,
        numericFk: Boolean
    ): List<Map<String, String>> {
        val cleanKeys = keys.map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (cleanKeys.isEmpty()) return emptyList()

        val selectCols = detailMeta.allCols.filterNot { it.isBlobType() }.distinctBy { it.name }
        if (selectCols.isEmpty()) return emptyList()
        val projection = selectCols.joinToString(", ") { safeSqlIdent(it.name) }
        val fqTable = "${safeSqlIdent(detailMeta.schema)}.${safeSqlIdent(detailMeta.table)}"
        val orderBy = detailMeta.idCol?.let { "ORDER BY ${safeSqlIdent(it.name)} ASC" } ?: ""

        val out = mutableListOf<Map<String, String>>()
        cleanKeys.chunked(100).forEach { chunk ->
            val placeholders = chunk.joinToString(", ") { "?" }
            val sql = "SELECT $projection FROM $fqTable WHERE ${safeSqlIdent(detailMeta.fkCol.name)} IN ($placeholders) $orderBy LIMIT 2000".trim()
            runCatching {
                conn.prepareStatement(sql).use { stmt ->
                    chunk.forEachIndexed { idx, key ->
                        val numeric = if (numericFk) key.toLongOrNull() else null
                        if (numeric != null) {
                            stmt.setLong(idx + 1, numeric)
                        } else {
                            stmt.setString(idx + 1, key)
                        }
                    }
                    stmt.executeQuery().use { rs ->
                        val rsMeta = rs.metaData
                        val count = rsMeta.columnCount
                        while (rs.next()) {
                            val row = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
                            for (i in 1..count) {
                                row[rsMeta.getColumnLabel(i)] = runCatching { rs.getString(i) ?: "" }.getOrDefault("")
                            }
                            out.add(row)
                        }
                    }
                }
            }
        }
        return out
    }

    /**
     * Query khusus Penerimaan MDF (`produksi.mdf_plus` + `produksi.mdf_masuk` + `produksi.mdf_tebal`
     * + `bahan.suppliers` + `produksi.sepekan`) agar menghasilkan total lembar (`t_mdf`),
     * total rupiah (`trp`), komposisi ketebalan (`jml_mdf`), nama supplier (`penjual`),
     * dan rincian ketebalan per nota penerimaan.
     */
    private suspend fun refreshMdfMasukFromServer(
        tglAwal: String,
        tglAkhir: String
    ): Result<RemoteTableSyncResult> = withContext(Dispatchers.IO) {
        val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = dbOpen.connection
            ?: return@withContext Result.failure(
                IllegalStateException(dbOpen.errorMessage ?: "Gagal terhubung ke server perusahaan.")
            )

        return@withContext try {
            val hasDateRange = tglAwal.isNotBlank() && tglAkhir.isNotBlank()
            val subDatePredicate = if (hasDateRange) "where m.tgl_trima between ? and ?" else ""
            val outerDatePredicate = if (hasDateRange) "where b.tgl_trima between ? and ?" else ""

            val masterSql = """
                select
                    b.ID as id_masuk,
                    b.tgl_trima,
                    trim(leading ', ' from concat(
                        ifnull(s.hari, ''),
                        case when ifnull(s.hari, '') <> '' then ', ' else '' end,
                        date_format(b.tgl_trima, '%e/%c %Y'),
                        case when ifnull(s.wik, '') <> '' then concat(' Week ', s.wik) else '' end
                    )) as hari_label,
                    b.pinv,
                    b.invo,
                    b.shield,
                    b.truck,
                    b.sopir,
                    b.merk,
                    b.nomer as kode,
                    b.id_sup,
                    trim(concat(
                        ifnull(c.name_, concat('Supplier #', b.id_sup)),
                        if(c.code_ is null or c.code_ = '', '', concat(' ', lpad(c.code_, 3, '0')))
                    )) as penjual,
                    agg.jml_mdf,
                    coalesce(agg.t_mdf, 0) as t_mdf,
                    coalesce(agg.trp, 0) as trp
                from produksi.mdf_masuk b
                left outer join bahan.suppliers c on c._id = b.id_sup
                left outer join produksi.sepekan s on s.tgl = b.tgl_trima
                left outer join (
                    select
                        id_masuk as ID,
                        group_concat(concat(jml, ' ', tipe) order by urut separator ' | ') as jml_mdf,
                        sum(jml) as t_mdf,
                        sum(rp) as trp
                    from (
                        select
                            a.id_masuk,
                            replace(
                                replace(ifnull(nullif(mt.nama, ''), concat(coalesce(mt.tebal, 0), 'mm')), 'mm', ''),
                                ' ',
                                '-'
                            ) as tipe,
                            count(a.ID) as jml_tp,
                            round(sum(a.qty)) as jml,
                            coalesce(mt.tebal, 0) as urut,
                            sum(a.qty * coalesce(mt.harga, 0)) as rp
                        from produksi.mdf_plus a
                        left outer join produksi.mdf_masuk m on m.ID = a.id_masuk
                        left outer join produksi.mdf_tebal mt on mt.ID = a.id_mdf
                        $subDatePredicate
                        group by a.id_masuk, a.id_mdf, mt.nama, mt.tebal
                    ) sub_mdf
                    group by id_masuk
                ) agg on agg.ID = b.ID
                $outerDatePredicate
                order by b.tgl_trima desc, b.ID desc
            """.trimIndent()

            val detailSql = """
                select
                    a.id_masuk,
                    e.ID as id_mdf,
                    ifnull(e.nama, '') as nama_mdf,
                    coalesce(e.tebal, 0) as tebal,
                    round(sum(a.qty)) as jml,
                    coalesce(e.harga, 0) as harga_satuan,
                    sum(a.qty * coalesce(e.harga, 0)) as rp
                from produksi.mdf_plus a
                left outer join produksi.mdf_masuk b on b.ID = a.id_masuk
                left outer join produksi.mdf_tebal e on e.ID = a.id_mdf
                $outerDatePredicate
                group by a.id_masuk, a.id_mdf, e.tebal, e.nama, e.harga
                order by b.tgl_trima desc, a.id_masuk desc, e.tebal asc
            """.trimIndent()

            fun executeSelect(
                c: java.sql.Connection,
                sql: String,
                params: List<String>
            ): List<Map<String, String>> {
                val out = mutableListOf<Map<String, String>>()
                c.prepareStatement(sql).use { stmt ->
                    params.forEachIndexed { idx, p -> stmt.setString(idx + 1, p) }
                    stmt.executeQuery().use { rs ->
                        val meta = rs.metaData
                        val count = meta.columnCount
                        while (rs.next()) {
                            val row = java.util.TreeMap<String, String>(String.CASE_INSENSITIVE_ORDER)
                            for (i in 1..count) {
                                row[meta.getColumnLabel(i)] = runCatching { rs.getString(i) ?: "" }.getOrDefault("")
                            }
                            out.add(row)
                        }
                    }
                }
                return out
            }

            val (masterRows, detailRows) = conn.use { c ->
                val mParams = if (hasDateRange) listOf(tglAwal, tglAkhir, tglAwal, tglAkhir) else emptyList()
                val dParams = if (hasDateRange) listOf(tglAwal, tglAkhir) else emptyList()
                val masters = executeSelect(c, masterSql, mParams)
                val details = executeSelect(c, detailSql, dParams)
                masters to details
            }

            val detailsByMasukId = detailRows.groupBy { it["id_masuk"]?.trim()?.toLongOrNull() ?: 0L }
            val now = System.currentTimeMillis()
            val entries = masterRows.mapNotNull { row ->
                val idMasuk = row["id_masuk"]?.trim()?.toLongOrNull() ?: return@mapNotNull null
                val rawDate = row["tgl_trima"]?.trim().orEmpty()
                val normalizedDate = if (rawDate.length >= 10 && rawDate[4] == '-' && rawDate[7] == '-') {
                    rawDate.substring(0, 10)
                } else {
                    rawDate.ifBlank { AppHelpers.todayIsoDate() }
                }
                val kode = row["kode"]?.trim().orEmpty().ifBlank { "MDF-$idMasuk" }
                val penjual = row["penjual"]?.trim().orEmpty().ifBlank {
                    row["id_sup"]?.trim()?.takeIf { it.isNotBlank() }?.let { "Supplier #$it" } ?: "Supplier MDF"
                }
                val jmlMdf = row["jml_mdf"]?.trim().orEmpty()
                val tMdf = parseRemoteNumber(row["t_mdf"]) ?: 0.0
                val trp = parseRemoteNumber(row["trp"]) ?: 0.0

                val hariLabel = row["hari_label"]?.trim()?.trimStart(',', ' ').orEmpty()
                val merk = row["merk"]?.trim().orEmpty()
                val truck = row["truck"]?.trim().orEmpty()
                val sopir = row["sopir"]?.trim().orEmpty()
                val pinv = row["pinv"]?.trim().orEmpty()
                val invo = row["invo"]?.trim().orEmpty()
                val shield = row["shield"]?.trim().orEmpty()
                val noteParts = buildList {
                    if (hariLabel.isNotBlank()) add(hariLabel)
                    if (merk.isNotBlank()) add("Merk: $merk")
                    val armada = listOf(truck, sopir.takeIf { it.isNotBlank() }?.let { "($it)" })
                        .filterNotNull()
                        .filter { it.isNotBlank() }
                        .joinToString(" ")
                    if (armada.isNotBlank()) add("Truk: $armada")
                    if (pinv.isNotBlank() && pinv != "0") add("PINV: $pinv")
                    if (invo.isNotBlank() && invo != "0") add("INV: $invo")
                    if (shield.isNotBlank() && shield != "0") add("Shield: $shield")
                }

                val mappedDetails = detailsByMasukId[idMasuk].orEmpty().mapIndexed { idx, dr ->
                    val qty = parseRemoteNumber(dr["jml"]) ?: 0.0
                    val harga = parseRemoteNumber(dr["harga_satuan"]) ?: 0.0
                    val rp = parseRemoteNumber(dr["rp"]) ?: (qty * harga)
                    val namaMdf = dr["nama_mdf"]?.trim().orEmpty()
                    val tebalVal = parseRemoteNumber(dr["tebal"]) ?: 0.0
                    val ukuranMm = if (tebalVal > 0.0) {
                        val tebalStr = if (tebalVal == tebalVal.toLong().toDouble()) {
                            tebalVal.toLong().toString()
                        } else {
                            AppHelpers.formatDecimalId(tebalVal, 2)
                        }
                        "Ketebalan ${tebalStr}mm"
                    } else {
                        "-"
                    }
                    PenerimaanDetailEntity(
                        serverId = dr["id_mdf"]?.trim()?.toLongOrNull(),
                        penerimaanLocalId = 0L,
                        idMasterServer = idMasuk,
                        kodeDetail = dr["id_mdf"]?.trim().orEmpty(),
                        namaBarang = namaMdf.ifBlank { ukuranMm.takeIf { it != "-" } ?: "MDF #${idx + 1}" },
                        ukuran = ukuranMm,
                        qty = qty,
                        satuan = "Lembar",
                        cbm = 0.0,
                        harga = harga,
                        subtotal = rp,
                        keterangan = "",
                        syncStatus = SyncStatus.SYNCED_LOCKED
                    )
                }

                val resolvedQty = if (tMdf > 0.0) tMdf else mappedDetails.sumOf { it.qty }
                val resolvedRp = if (trp > 0.0) trp else mappedDetails.sumOf { it.subtotal }
                val resolvedSpec = jmlMdf.ifBlank {
                    mappedDetails.joinToString(" | ") { d ->
                        val q = if (d.qty == d.qty.toLong().toDouble()) d.qty.toLong().toString() else AppHelpers.formatDecimalId(d.qty, 0)
                        "$q ${d.namaBarang.replace("mm", "", ignoreCase = true).trim().replace(" ", "-")}"
                    }.ifBlank { "-" }
                }

                val masterEntity = PenerimaanEntity(
                    localId = 0L,
                    serverId = idMasuk,
                    jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
                    kodeDokumen = kode,
                    tanggal = normalizedDate,
                    supplierAtauBagian = penjual,
                    spesifikasi = resolvedSpec,
                    jumlah = resolvedQty,
                    satuan = "Lembar",
                    nilaiRp = resolvedRp,
                    totalCbm = 0.0,
                    jmlDetail = mappedDetails.size,
                    catatan = noteParts.joinToString(" • "),
                    operatorNama = "",
                    idSup = row["id_sup"]?.trim()?.toLongOrNull(),
                    invoiceNo = invo.takeIf { it != "0" }.orEmpty(),
                    pinvNo = pinv.takeIf { it != "0" }.orEmpty(),
                    shieldNo = shield.takeIf { it != "0" }.orEmpty(),
                    truckNo = truck,
                    sopirNama = sopir,
                    merk = merk,
                    syncStatus = SyncStatus.SYNCED_LOCKED,
                    lastSyncError = null,
                    updatedAtMs = now
                )
                masterEntity to mappedDetails
            }

            penerimaanDao.replaceSyncedPenerimaanInRange(
                jenisPenerimaan = PenerimaanJenis.MDF_MASUK.key,
                tglAwal = tglAwal,
                tglAkhir = tglAkhir,
                entries = entries
            )

            Result.success(
                RemoteTableSyncResult(
                    tableMatched = true,
                    matchedTableName = "produksi.mdf_masuk + produksi.mdf_plus",
                    syncedCount = entries.size
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Menghitung nomor urut berikutnya dari cache/draf SQLite lokal untuk Penerimaan MDF.
     */
    suspend fun getLocalNextMdfSequenceNumber(
        yearTwoDigits: String = AppHelpers.currentTwoDigitYear()
    ): Int {
        val yy = yearTwoDigits.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        val localMax = penerimaanDao.getAllKodeDokumenByJenis(PenerimaanJenis.MDF_MASUK.key)
            .mapNotNull { AppHelpers.extractMdfSequence(it, yy) }
            .maxOrNull() ?: 0
        return localMax + 1
    }

    /**
     * Mengambil nomor urut berikutnya untuk Penerimaan MDF:
     * memeriksa nilai maksimum kolom `nomer` dari `produksi.mdf_masuk` (MySQL) serta data lokal SQLite,
     * lalu ditambah 1 (contoh: terakhir `MDF26000-039` -> `40` -> `040`).
     */
    suspend fun getNextMdfSequenceNumber(
        yearTwoDigits: String = AppHelpers.currentTwoDigitYear()
    ): Int {
        val yy = yearTwoDigits.filter { it.isDigit() }.padStart(2, '0').takeLast(2)
        val sql = """
            select coalesce(max(cast(substring_index(nomer, '-', -1) as unsigned)), 0) as max_seq
            from produksi.mdf_masuk
            where nomer like concat('MDF', ?, '%-%')
              and substring_index(nomer, '-', -1) regexp '^[0-9]+$'
        """.trimIndent()
        val serverMax = DatabaseHelpers.selQr(context, sessionDao, "produksi", sql, listOf(yy))
            ?.trim()
            ?.toIntOrNull() ?: 0
        val localNext = getLocalNextMdfSequenceNumber(yy)
        return maxOf(serverMax + 1, localNext, 1)
    }

    suspend fun generateNextMdfDocCode(
        supplierThreeDigits: String = "000",
        yearTwoDigits: String = AppHelpers.currentTwoDigitYear()
    ): String {
        val seq = getNextMdfSequenceNumber(yearTwoDigits)
        return AppHelpers.buildMdfDocCode(yearTwoDigits, supplierThreeDigits, seq)
    }

    suspend fun refreshPenerimaanFromServer(
        jenisPenerimaan: String,
        tglAwal: String,
        tglAkhir: String
    ): Result<RemoteTableSyncResult> = withContext(Dispatchers.IO) {
        if (jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
            return@withContext refreshMdfMasukFromServer(tglAwal, tglAkhir)
        }
        val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = dbOpen.connection
            ?: return@withContext Result.failure(
                IllegalStateException(dbOpen.errorMessage ?: "Gagal terhubung ke server perusahaan.")
            )

        return@withContext try {
            data class FetchedPenerimaanBundle(
                val masterMeta: DiscoveredRemoteTable?,
                val detailMeta: DiscoveredDetailTable?,
                val masterRows: List<Map<String, String>>,
                val detailRows: List<Map<String, String>>,
                val supplierMap: Map<Long, String>
            )

            val bundle = conn.use { c ->
                val meta = discoverRemotePenerimaanTableOnConnection(c, jenisPenerimaan)
                    ?: return@use FetchedPenerimaanBundle(null, null, emptyList(), emptyList(), emptyMap())
                val rows = queryRowsFromDiscoveredTable(c, meta, tglAwal, tglAkhir)
                val detailMeta = discoverRemotePenerimaanDetailTableOnConnection(c, jenisPenerimaan, meta)

                // Kumpulkan seluruh id supplier (baik dari id_sup/id_supplier ataupun partyCol numerik)
                val supIdCol = findRemoteColumn(meta.allCols, "id_sup", "id_supplier", "sup_id")
                val candidateSupIds = rows.mapNotNull { row ->
                    val explicit = supIdCol?.let { row[it.name]?.trim()?.toLongOrNull() }
                    val partyNum = meta.partyCol?.let { col ->
                        val v = row[col.name]?.trim().orEmpty()
                        if (v.isNotEmpty() && v.all { ch -> ch.isDigit() }) v.toLongOrNull() else null
                    }
                    explicit ?: partyNum
                }.filter { it > 0L }.distinct()

                val supplierMap = resolveSupplierNamesOnConnection(c, candidateSupIds)

                val detailRows = if (detailMeta != null && rows.isNotEmpty()) {
                    val lookupKeys = if (detailMeta.fkMatchesCode) {
                        rows.mapNotNull { r -> meta.codeCol?.let { r[it.name]?.trim() } }
                    } else {
                        rows.mapNotNull { r -> meta.idCol?.let { r[it.name]?.trim() } }
                    }
                    queryDetailRowsOnConnection(
                        conn = c,
                        detailMeta = detailMeta,
                        keys = lookupKeys,
                        numericFk = !detailMeta.fkMatchesCode
                    )
                } else {
                    emptyList()
                }

                FetchedPenerimaanBundle(meta, detailMeta, rows, detailRows, supplierMap)
            }

            val tableMeta = bundle.masterMeta
                ?: return@withContext Result.success(RemoteTableSyncResult(tableMatched = false))

            val jenisEnum = PenerimaanJenis.fromKey(jenisPenerimaan)
            val cachedSuppliers = supplierDao.getSuppliersPaged(limit = 500, offset = 0).associateBy { it.idSup }
            val existingByServerId = penerimaanDao.getAllWithServerId(jenisPenerimaan)
                .mapNotNull { entity -> entity.serverId?.let { sid -> sid to entity.localId } }
                .toMap()

            val detailMeta = bundle.detailMeta
            val detailsByMasterKey: Map<String, List<Map<String, String>>> = if (detailMeta != null) {
                bundle.detailRows.groupBy { r -> r[detailMeta.fkCol.name]?.trim().orEmpty() }
            } else {
                emptyMap()
            }

            val supIdCol = findRemoteColumn(tableMeta.allCols, "id_sup", "id_supplier", "sup_id")
            val explicitSupNameCol = findRemoteColumn(tableMeta.allCols, "nama_sup", "nama_supplier", "supplier_name", "nm_sup")

            val now = System.currentTimeMillis()
            val usedServerIds = HashSet<Long>(bundle.masterRows.size)
            val batchEntries = bundle.masterRows.mapIndexed { index, row ->
                val rawIdStr = tableMeta.idCol?.let { row[it.name]?.trim() }.orEmpty()
                val rawServerId = rawIdStr.toLongOrNull()
                val rawDate = tableMeta.dateCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val normalizedDate = if (rawDate.length >= 10 && rawDate[4] == '-' && rawDate[7] == '-') {
                    rawDate.substring(0, 10)
                } else {
                    rawDate.ifBlank { AppHelpers.todayIsoDate() }
                }

                val rawCode = tableMeta.codeCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                var candidateServerId = rawServerId ?: (
                    (jenisPenerimaan + "|" + normalizedDate + "|" + rawCode + "|" + index)
                        .hashCode().toLong().let { h -> kotlin.math.abs(if (h == Long.MIN_VALUE) 1L else h) + 1_000_000_000L }
                    )
                while (!usedServerIds.add(candidateServerId)) {
                    candidateServerId += 1L
                }

                // Resolve Nama Supplier: prioritaskan nama eksplisit non-angka -> bahan.suppliers -> cache lokal -> kode
                val explicitName = explicitSupNameCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val numericSupId = supIdCol?.let { row[it.name]?.trim()?.toLongOrNull() }
                    ?: tableMeta.partyCol?.let { col ->
                        val v = row[col.name]?.trim().orEmpty()
                        if (v.isNotEmpty() && v.all { ch -> ch.isDigit() }) v.toLongOrNull() else null
                    }
                val resolvedSupFromServer = numericSupId?.let { id ->
                    bundle.supplierMap[id] ?: cachedSuppliers[id]?.let { s ->
                        if (s.kodeSup3Digit.isNotBlank()) "${s.namaSup} (${s.kodeSup3Digit})" else s.namaSup
                    }
                }.orEmpty()
                val fallbackParty = tableMeta.partyCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val finalParty = when {
                    explicitName.isNotBlank() && !explicitName.all { it.isDigit() } -> explicitName
                    resolvedSupFromServer.isNotBlank() -> resolvedSupFromServer
                    fallbackParty.isNotBlank() -> fallbackParty
                    else -> "Internal Pabrik"
                }

                val masterCbm = parseRemoteNumber(tableMeta.cbmCol?.let { row[it.name] }) ?: 0.0
                val masterQty = parseRemoteNumber(tableMeta.qtyCol?.let { row[it.name] }) ?: 0.0
                val masterValue = parseRemoteNumber(tableMeta.valueCol?.let { row[it.name] }) ?: 0.0
                val masterPrice = parseRemoteNumber(tableMeta.priceCol?.let { row[it.name] }) ?: 0.0
                val masterSpec = tableMeta.specCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val masterUnit = tableMeta.unitCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val masterLocation = tableMeta.locationCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val masterNote = tableMeta.noteCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val combinedNote = listOf(masterLocation, masterNote)
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" • ")

                val lookupKey = if (detailMeta?.fkMatchesCode == true) rawCode else rawIdStr
                val rawChildRows = if (lookupKey.isNotBlank()) detailsByMasterKey[lookupKey].orEmpty() else emptyList()

                val mappedDetails = if (detailMeta != null && rawChildRows.isNotEmpty()) {
                    rawChildRows.mapIndexed { dIdx, dr ->
                        val dQty = parseRemoteNumber(detailMeta.qtyCol?.let { dr[it.name] }) ?: 0.0
                        val dCbm = parseRemoteNumber(detailMeta.cbmCol?.let { dr[it.name] }) ?: 0.0
                        val dPrice = parseRemoteNumber(detailMeta.priceCol?.let { dr[it.name] }) ?: 0.0
                        val dSubRaw = parseRemoteNumber(detailMeta.subtotalCol?.let { dr[it.name] }) ?: 0.0
                        val dSub = when {
                            dSubRaw > 0.0 -> dSubRaw
                            dPrice > 0.0 && dQty > 0.0 -> {
                                val priceColLower = detailMeta.priceCol?.name?.lowercase().orEmpty()
                                val looksLikeLineTotal = priceColLower.contains("rp_beli") || priceColLower.contains("total")
                                if (looksLikeLineTotal) dPrice else dPrice * dQty
                            }
                            dPrice > 0.0 -> dPrice
                            else -> 0.0
                        }
                        val explicitSize = detailMeta.sizeCol?.let { dr[it.name]?.trim().orEmpty() }.orEmpty()
                        val pVal = parseRemoteNumber(detailMeta.pCol?.let { dr[it.name] })
                        val lVal = parseRemoteNumber(detailMeta.lCol?.let { dr[it.name] })
                        val tVal = parseRemoteNumber(detailMeta.tCol?.let { dr[it.name] })
                        val builtDim = listOfNotNull(pVal, lVal, tVal)
                            .takeIf { it.isNotEmpty() }
                            ?.joinToString("×") { formatTrimmedDim(it) }
                            .orEmpty()
                        val dSize = explicitSize.ifBlank { builtDim }.ifBlank { "-" }
                        val dCode = detailMeta.codeCol?.let { dr[it.name]?.trim().orEmpty() }.orEmpty()
                        val dName = detailMeta.nameCol?.let { dr[it.name]?.trim().orEmpty() }.orEmpty()
                            .ifBlank { if (dCode.isNotBlank()) dCode else "Item #${dIdx + 1}" }
                        val dUnit = detailMeta.unitCol?.let { dr[it.name]?.trim().orEmpty() }.orEmpty()
                            .ifBlank { masterUnit.ifBlank { jenisEnum.defaultUnit } }
                        val dNote = detailMeta.noteCol?.let { dr[it.name]?.trim().orEmpty() }.orEmpty()

                        PenerimaanDetailEntity(
                            serverId = detailMeta.idCol?.let { dr[it.name]?.trim()?.toLongOrNull() },
                            penerimaanLocalId = 0L,
                            idMasterServer = candidateServerId,
                            kodeDetail = dCode,
                            namaBarang = dName,
                            ukuran = dSize,
                            qty = if (dQty > 0.0) dQty else 1.0,
                            satuan = dUnit,
                            cbm = (dCbm * 1000.0).toLong() / 1000.0,
                            harga = dPrice,
                            subtotal = dSub,
                            keterangan = dNote,
                            syncStatus = SyncStatus.SYNCED_LOCKED
                        )
                    }
                } else {
                    emptyList()
                }

                val detailQtySum = mappedDetails.sumOf { it.qty }
                val detailCbmSum = mappedDetails.sumOf { it.cbm }
                val detailSubtotalSum = mappedDetails.sumOf { it.subtotal }

                val finalQty = when {
                    masterQty > 0.0 -> masterQty
                    detailQtySum > 0.0 -> detailQtySum
                    mappedDetails.isNotEmpty() -> mappedDetails.size.toDouble()
                    else -> 1.0
                }
                val finalCbm = when {
                    masterCbm > 0.0 -> masterCbm
                    detailCbmSum > 0.0 -> detailCbmSum
                    else -> 0.0
                }
                val finalValue = when {
                    masterValue > 0.0 -> masterValue
                    detailSubtotalSum > 0.0 -> detailSubtotalSum
                    masterPrice > 0.0 && finalQty > 0.0 -> masterPrice * finalQty
                    else -> 0.0
                }
                val finalSpec = when {
                    masterSpec.isNotBlank() && masterSpec != "-" -> masterSpec
                    mappedDetails.isNotEmpty() -> {
                        val labels = mappedDetails.map { d ->
                            val sz = d.ukuran.takeIf { it.isNotBlank() && it != "-" }
                            if (sz != null && !d.namaBarang.contains(sz)) "${d.namaBarang} ($sz)" else d.namaBarang
                        }.distinct()
                        if (labels.size <= 2) labels.joinToString(", ")
                        else "${labels.take(2).joinToString(", ")} +${labels.size - 2} item"
                    }
                    else -> "-"
                }
                val inferredUnitFromDetail = mappedDetails.firstOrNull { it.satuan.isNotBlank() }?.satuan.orEmpty()
                val inferredUnitFromCol = when {
                    tableMeta.qtyCol?.name?.contains("cbm", true) == true || tableMeta.qtyCol?.name?.contains("vol", true) == true -> "m³"
                    tableMeta.qtyCol?.name?.contains("lbr", true) == true || tableMeta.qtyCol?.name?.contains("lembar", true) == true -> "Lembar"
                    tableMeta.qtyCol?.name?.contains("pcs", true) == true -> "pcs"
                    else -> ""
                }
                val finalUnit = masterUnit.ifBlank { inferredUnitFromDetail }.ifBlank { inferredUnitFromCol }.ifBlank { jenisEnum.defaultUnit }

                val masterEntity = PenerimaanEntity(
                    localId = existingByServerId[candidateServerId] ?: 0L,
                    serverId = candidateServerId,
                    jenisPenerimaan = jenisPenerimaan,
                    kodeDokumen = rawCode.ifBlank { "${jenisEnum.codePrefix}-$candidateServerId" },
                    tanggal = normalizedDate,
                    supplierAtauBagian = finalParty,
                    spesifikasi = finalSpec,
                    jumlah = finalQty,
                    satuan = finalUnit,
                    nilaiRp = finalValue,
                    totalCbm = (finalCbm * 1000.0).toLong() / 1000.0,
                    jmlDetail = mappedDetails.size,
                    catatan = combinedNote,
                    operatorNama = tableMeta.operatorCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty(),
                    syncStatus = SyncStatus.SYNCED_LOCKED,
                    lastSyncError = null,
                    updatedAtMs = now
                )

                masterEntity to mappedDetails
            }

            penerimaanDao.replaceSyncedPenerimaanInRange(
                jenisPenerimaan = jenisPenerimaan,
                tglAwal = tglAwal,
                tglAkhir = tglAkhir,
                entries = batchEntries
            )

            Result.success(
                RemoteTableSyncResult(
                    tableMatched = true,
                    matchedTableName = "${tableMeta.schema}.${tableMeta.table}",
                    syncedCount = batchEntries.size
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun savePenerimaan(
        item: PenerimaanEntity,
        details: List<PenerimaanDetailEntity> = emptyList()
    ): Result<PenerimaanEntity> {
        if (item.localId > 0L) {
            val existing = penerimaanDao.getById(item.localId)
            if (existing?.syncStatus == SyncStatus.SYNCED_LOCKED) {
                return Result.failure(IllegalStateException("Dokumen penerimaan sudah terkunci setelah sinkronisasi."))
            }
        }
        val cleanDetails = details.map { d ->
            val sub = if (d.subtotal > 0.0) d.subtotal else (d.qty * d.harga)
            d.copy(subtotal = sub)
        }
        val aggQty = if (cleanDetails.isNotEmpty()) cleanDetails.sumOf { it.qty } else item.jumlah
        val aggCbm = if (cleanDetails.isNotEmpty()) cleanDetails.sumOf { it.cbm } else item.totalCbm
        val aggNilai = if (cleanDetails.isNotEmpty()) cleanDetails.sumOf { it.subtotal } else item.nilaiRp
        val aggSpec = if (item.jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true) && cleanDetails.isNotEmpty()) {
            cleanDetails.joinToString(" | ") { d ->
                val q = if (d.qty == d.qty.toLong().toDouble()) d.qty.toLong().toString() else AppHelpers.formatDecimalId(d.qty, 0)
                "$q ${d.namaBarang.replace("mm", "", ignoreCase = true).trim().replace(" ", "-")}"
            }
        } else if (item.spesifikasi.isNotBlank() && item.spesifikasi != "-") {
            item.spesifikasi
        } else if (cleanDetails.isNotEmpty()) {
            cleanDetails.take(2).joinToString(", ") { d ->
                if (d.ukuran.isNotBlank() && d.ukuran != "-") "${d.namaBarang} (${d.ukuran})" else d.namaBarang
            }
        } else {
            "-"
        }

        val catatanComputed = if (
            item.jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true) &&
            item.catatan.isBlank()
        ) {
            buildList {
                if (item.merk.isNotBlank()) add("Merk: ${item.merk}")
                val armada = listOfNotNull(
                    item.truckNo.takeIf { it.isNotBlank() },
                    item.sopirNama.takeIf { it.isNotBlank() }?.let { "($it)" }
                ).joinToString(" ")
                if (armada.isNotBlank()) add("Truk: $armada")
                if (item.pinvNo.isNotBlank()) add("PINV: ${item.pinvNo}")
                if (item.invoiceNo.isNotBlank()) add("INV: ${item.invoiceNo}")
                if (item.shieldNo.isNotBlank()) add("Shield: ${item.shieldNo}")
            }.joinToString(" • ")
        } else {
            item.catatan
        }

        val nextStatus = if (
            item.supplierAtauBagian.isNotBlank() &&
            item.tanggal.isNotBlank() &&
            aggQty > 0.0
        ) {
            SyncStatus.READY_TO_SYNC
        } else {
            SyncStatus.LOCAL_DRAFT
        }
        val prepared = item.copy(
            spesifikasi = aggSpec,
            jumlah = aggQty,
            nilaiRp = aggNilai,
            totalCbm = (aggCbm * 1000.0).toLong() / 1000.0,
            jmlDetail = cleanDetails.size,
            catatan = catatanComputed,
            syncStatus = nextStatus,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        val id = penerimaanDao.upsert(prepared)
        val savedLocalId = if (prepared.localId > 0L) prepared.localId else id
        penerimaanDao.deleteUnlockedDetailsForPenerimaan(savedLocalId)
        if (cleanDetails.isNotEmpty()) {
            penerimaanDao.insertDetails(
                cleanDetails.map {
                    it.copy(
                        localId = 0L,
                        penerimaanLocalId = savedLocalId,
                        syncStatus = nextStatus
                    )
                }
            )
        }
        return Result.success(prepared.copy(localId = savedLocalId))
    }

    suspend fun deletePenerimaan(localId: Long): Result<Unit> {
        penerimaanDao.deleteUnlockedDetailsForPenerimaan(localId)
        val deleted = penerimaanDao.deleteUnlocked(localId)
        return if (deleted > 0) Result.success(Unit)
        else Result.failure(IllegalStateException("Dokumen penerimaan terkunci tidak dapat dihapus."))
    }

    private suspend fun syncMdfMasukToMySql(
        item: PenerimaanEntity,
        details: List<PenerimaanDetailEntity>
    ): Result<PenerimaanEntity> {
        if (details.isEmpty()) {
            return Result.failure(
                IllegalStateException("Tambahkan minimal 1 ketebalan MDF terlebih dahulu sebelum mengirim data.")
            )
        }
        val supId = item.idSup ?: 0L
        if (supId <= 0L) {
            return Result.failure(
                IllegalStateException("Pilih Supplier MDF dari daftar supplier terlebih dahulu.")
            )
        }

        val columnsRes = withContext(Dispatchers.IO) {
            val openRes = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = openRes.connection
                ?: return@withContext Result.failure<Pair<List<RemoteColumnMeta>, List<RemoteColumnMeta>>>(
                    IllegalStateException(openRes.errorMessage ?: "Tidak dapat terhubung ke server perusahaan.")
                )
            try {
                conn.use { c ->
                    val mCols = readColumnsFromTable(c, "produksi", "mdf_masuk")
                    val dCols = readColumnsFromTable(c, "produksi", "mdf_plus")
                    Result.success(mCols to dCols)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

        if (columnsRes.isFailure) {
            val err = columnsRes.exceptionOrNull()?.message ?: "Tabel produksi.mdf_masuk / mdf_plus tidak dapat diakses."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val (masterCols, detailCols) = columnsRes.getOrThrow()
        if (masterCols.isEmpty() || detailCols.isEmpty()) {
            val err = "Struktur kolom tabel produksi.mdf_masuk atau produksi.mdf_plus tidak ditemukan."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val idCol = findRemoteColumn(masterCols, "ID", "id") ?: masterCols.firstOrNull { it.isAutoIncrement }
            val nomerCol = findRemoteColumn(masterCols, "nomer", "kode", "no_nota")
            val tglCol = findRemoteColumn(masterCols, "tgl_trima", "tgl_terima", "tgl_masuk", "tgl", "tanggal")
            val supCol = findRemoteColumn(masterCols, "id_sup", "id_supplier", "sup_id")
            val invoCol = findRemoteColumn(masterCols, "invo", "invoice")
            val pinvCol = findRemoteColumn(masterCols, "pinv")
            val shieldCol = findRemoteColumn(masterCols, "shield")
            val truckCol = findRemoteColumn(masterCols, "truck", "kendaraan", "nopol")
            val sopirCol = findRemoteColumn(masterCols, "sopir", "driver")
            val merkCol = findRemoteColumn(masterCols, "merk", "kayu")

            val insertPairs = linkedMapOf<String, Any?>()
            var manualId: Long? = null
            if (idCol != null && !idCol.isAutoIncrement) {
                val nextId = conn.prepareStatement("SELECT COALESCE(MAX(${safeSqlIdent(idCol.name)}), 0) + 1 FROM produksi.mdf_masuk")
                    .use { stmt -> stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L } }
                insertPairs[idCol.name] = nextId
                manualId = nextId
            }

            nomerCol?.let { insertPairs[it.name] = item.kodeDokumen }
            tglCol?.let { insertPairs[it.name] = item.tanggal }
            supCol?.let { insertPairs[it.name] = supId }
            invoCol?.let { insertPairs[it.name] = item.invoiceNo }
            pinvCol?.let { insertPairs[it.name] = item.pinvNo }
            shieldCol?.let { insertPairs[it.name] = item.shieldNo }
            truckCol?.let { insertPairs[it.name] = item.truckNo }
            sopirCol?.let { insertPairs[it.name] = item.sopirNama }
            merkCol?.let { insertPairs[it.name] = item.merk }

            val colsSql = insertPairs.keys.joinToString(", ") { safeSqlIdent(it) }
            val placeholdersSql = insertPairs.keys.joinToString(", ") { "?" }
            val insertMasterSql = "INSERT INTO produksi.mdf_masuk ($colsSql) VALUES ($placeholdersSql)"
            val generatedId = conn.prepareStatement(insertMasterSql, java.sql.Statement.RETURN_GENERATED_KEYS).use { stmt ->
                DatabaseHelpers.bindParameters(stmt, insertPairs.values.toList())
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs -> if (rs.next()) rs.getLong(1) else 0L }
            }
            val savedMasterId = manualId ?: generatedId
            if (savedMasterId <= 0L) {
                throw IllegalStateException("ID master produksi.mdf_masuk gagal diperoleh setelah insert.")
            }

            val dIdCol = findRemoteColumn(detailCols, "ID", "id") ?: detailCols.firstOrNull { it.isAutoIncrement }
            val dFkCol = findRemoteColumn(detailCols, "id_masuk", "id_master", "masuk_id")
                ?: throw IllegalStateException("Kolom foreign key id_masuk tidak ditemukan pada produksi.mdf_plus.")
            val dMdfCol = findRemoteColumn(detailCols, "id_mdf", "mdf_id", "id_tebal")
                ?: throw IllegalStateException("Kolom id_mdf tidak ditemukan pada produksi.mdf_plus.")
            val dQtyCol = findRemoteColumn(detailCols, "qty", "jml", "jumlah", "lembar")
                ?: throw IllegalStateException("Kolom qty tidak ditemukan pada produksi.mdf_plus.")
            val dHargaCol = findRemoteColumn(detailCols, "harga", "hrg")

            var nextDetailId = dIdCol?.takeIf { !it.isAutoIncrement }?.let { dId ->
                conn.prepareStatement("SELECT COALESCE(MAX(${safeSqlIdent(dId.name)}), 0) + 1 FROM produksi.mdf_plus")
                    .use { s -> s.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L } }
            } ?: 0L

            for (detail in details) {
                val idMdf = detail.kodeDetail.toLongOrNull() ?: detail.serverId ?: 0L
                if (idMdf <= 0L) {
                    throw IllegalStateException("ID ketebalan MDF tidak valid untuk item ${detail.namaBarang}.")
                }
                val dPairs = linkedMapOf<String, Any?>()
                if (dIdCol != null && !dIdCol.isAutoIncrement) {
                    dPairs[dIdCol.name] = nextDetailId++
                }
                dPairs[dFkCol.name] = savedMasterId
                dPairs[dMdfCol.name] = idMdf
                dPairs[dQtyCol.name] = detail.qty
                dHargaCol?.let { dPairs[it.name] = detail.harga }

                val dColsSql = dPairs.keys.joinToString(", ") { safeSqlIdent(it) }
                val dPlaceholdersSql = dPairs.keys.joinToString(", ") { "?" }
                conn.prepareStatement("INSERT INTO produksi.mdf_plus ($dColsSql) VALUES ($dPlaceholdersSql)").use { stmt ->
                    DatabaseHelpers.bindParameters(stmt, dPairs.values.toList())
                    stmt.executeUpdate()
                }
            }
            savedMasterId
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim Penerimaan MDF ke server."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val serverId = txResult.getOrThrow().takeIf { it > 0L }
        val locked = item.copy(
            serverId = serverId ?: item.serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        penerimaanDao.upsert(locked)
        penerimaanDao.deleteDetailsForPenerimaan(locked.localId)
        penerimaanDao.insertDetails(
            details.map {
                it.copy(
                    localId = 0L,
                    penerimaanLocalId = locked.localId,
                    idMasterServer = locked.serverId,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            }
        )
        return Result.success(locked)
    }

    suspend fun syncPenerimaanToMySql(localId: Long): Result<PenerimaanEntity> {
        val item = penerimaanDao.getById(localId)
            ?: return Result.failure(IllegalArgumentException("Data penerimaan tidak ditemukan."))
        if (item.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(item)
        }
        val details = penerimaanDao.getDetailsForPenerimaan(localId)
        if (item.jenisPenerimaan.equals(PenerimaanJenis.MDF_MASUK.key, ignoreCase = true)) {
            if (item.supplierAtauBagian.isBlank() || item.tanggal.isBlank() || item.jumlah <= 0.0) {
                return Result.failure(
                    IllegalStateException("Lengkapi Tanggal, Supplier, dan minimal 1 ketebalan MDF (> 0) sebelum mengirim data.")
                )
            }
            return syncMdfMasukToMySql(item, details)
        }
        if (item.supplierAtauBagian.isBlank() || item.tanggal.isBlank() || item.jumlah <= 0.0) {
            return Result.failure(
                IllegalStateException("Lengkapi Tanggal, Supplier / Bagian, dan Jumlah (> 0) sebelum mengirim data.")
            )
        }

        val discoverRes = withContext(Dispatchers.IO) {
            val openRes = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = openRes.connection
                ?: return@withContext Result.failure<Pair<DiscoveredRemoteTable?, DiscoveredDetailTable?>>(
                    IllegalStateException(openRes.errorMessage ?: "Tidak dapat terhubung ke server perusahaan.")
                )
            try {
                conn.use { c ->
                    val master = discoverRemotePenerimaanTableOnConnection(c, item.jenisPenerimaan)
                    val detail = master?.let { discoverRemotePenerimaanDetailTableOnConnection(c, item.jenisPenerimaan, it) }
                    Result.success(master to detail)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (discoverRes.isFailure) {
            val err = discoverRes.exceptionOrNull()?.message ?: "Server perusahaan tidak terjangkau."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val (tableMeta, detailMeta) = discoverRes.getOrNull() ?: (null to null)
        if (tableMeta == null || !tableMeta.isBaseTable) {
            val err = "Tabel penyimpanan penerimaan di server belum tersedia. Data tetap tersimpan aman di perangkat."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val fqTable = "${safeSqlIdent(tableMeta.schema)}.${safeSqlIdent(tableMeta.table)}"
        val insertPairs = linkedMapOf<String, Any?>()
        tableMeta.codeCol?.let { insertPairs[it.name] = item.kodeDokumen }
        tableMeta.dateCol?.let { insertPairs[it.name] = item.tanggal }
        tableMeta.partyCol?.let { col ->
            if (col.dataType in listOf("int", "bigint", "smallint", "mediumint", "tinyint")) {
                insertPairs[col.name] = item.supplierAtauBagian.filter { it.isDigit() }.toLongOrNull() ?: 0L
            } else {
                insertPairs[col.name] = item.supplierAtauBagian
            }
        }
        tableMeta.specCol?.let { insertPairs[it.name] = item.spesifikasi }
        tableMeta.qtyCol?.let { insertPairs[it.name] = item.jumlah }
        tableMeta.cbmCol?.let { insertPairs[it.name] = item.totalCbm }
        tableMeta.unitCol?.let { insertPairs[it.name] = item.satuan }
        tableMeta.valueCol?.let { insertPairs[it.name] = item.nilaiRp }
        tableMeta.noteCol?.let { insertPairs[it.name] = item.catatan }
        tableMeta.operatorCol?.let { insertPairs[it.name] = item.operatorNama }

        if (insertPairs.isEmpty()) {
            val err = "Kolom tabel ${tableMeta.schema}.${tableMeta.table} tidak cocok untuk pengiriman penerimaan."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, tableMeta.schema) { conn ->
            var manualId: Long? = null
            val idCol = tableMeta.idCol
            if (idCol != null && !idCol.isAutoIncrement) {
                val nextId = conn.prepareStatement("SELECT COALESCE(MAX(${safeSqlIdent(idCol.name)}), 0) + 1 FROM $fqTable")
                    .use { stmt -> stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L } }
                insertPairs[idCol.name] = nextId
                manualId = nextId
            }
            val colsSql = insertPairs.keys.joinToString(", ") { safeSqlIdent(it) }
            val placeholdersSql = insertPairs.keys.joinToString(", ") { "?" }
            val insertSql = "INSERT INTO $fqTable ($colsSql) VALUES ($placeholdersSql)"

            val generatedId = conn.prepareStatement(insertSql, java.sql.Statement.RETURN_GENERATED_KEYS).use { stmt ->
                DatabaseHelpers.bindParameters(stmt, insertPairs.values.toList())
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs -> if (rs.next()) rs.getLong(1) else 0L }
            }
            val savedMasterId = manualId ?: generatedId

            if (detailMeta != null && detailMeta.isBaseTable && details.isNotEmpty() && savedMasterId > 0L) {
                val fqDetail = "${safeSqlIdent(detailMeta.schema)}.${safeSqlIdent(detailMeta.table)}"
                var nextDetailId = detailMeta.idCol?.takeIf { !it.isAutoIncrement }?.let { dId ->
                    conn.prepareStatement("SELECT COALESCE(MAX(${safeSqlIdent(dId.name)}), 0) + 1 FROM $fqDetail")
                        .use { s -> s.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L } }
                } ?: 0L

                for (detail in details) {
                    val dPairs = linkedMapOf<String, Any?>()
                    if (detailMeta.idCol != null && !detailMeta.idCol.isAutoIncrement) {
                        dPairs[detailMeta.idCol.name] = nextDetailId++
                    }
                    dPairs[detailMeta.fkCol.name] = if (detailMeta.fkMatchesCode) item.kodeDokumen else savedMasterId
                    detailMeta.codeCol?.let { dPairs[it.name] = detail.kodeDetail }
                    detailMeta.nameCol?.let { dPairs[it.name] = detail.namaBarang }
                    detailMeta.sizeCol?.let { dPairs[it.name] = detail.ukuran }
                    detailMeta.qtyCol?.let { dPairs[it.name] = detail.qty }
                    detailMeta.unitCol?.let { dPairs[it.name] = detail.satuan }
                    detailMeta.cbmCol?.let { dPairs[it.name] = detail.cbm }
                    detailMeta.priceCol?.let { dPairs[it.name] = detail.harga }
                    detailMeta.subtotalCol?.let { dPairs[it.name] = detail.subtotal }
                    detailMeta.noteCol?.let { dPairs[it.name] = detail.keterangan }
                    if (dPairs.size > 1) {
                        val dCols = dPairs.keys.joinToString(", ") { safeSqlIdent(it) }
                        val dPlaceholders = dPairs.keys.joinToString(", ") { "?" }
                        conn.prepareStatement("INSERT INTO $fqDetail ($dCols) VALUES ($dPlaceholders)").use { stmt ->
                            DatabaseHelpers.bindParameters(stmt, dPairs.values.toList())
                            stmt.executeUpdate()
                        }
                    }
                }
            }
            savedMasterId
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim penerimaan ke pusat data."
            penerimaanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val serverId = txResult.getOrThrow().takeIf { it > 0L }
        val locked = item.copy(
            serverId = serverId ?: item.serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        penerimaanDao.upsert(locked)
        if (details.isNotEmpty()) {
            penerimaanDao.insertDetails(
                details.map {
                    it.copy(
                        idMasterServer = locked.serverId,
                        syncStatus = SyncStatus.SYNCED_LOCKED
                    )
                }
            )
        }
        return Result.success(locked)
    }

    suspend fun syncAllReadyPenerimaan(jenisPenerimaan: String): Pair<Int, Int> {
        val pending = penerimaanDao.getPendingByJenis(jenisPenerimaan)
            .filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { item ->
            if (syncPenerimaanToMySql(item.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }

    suspend fun lockPenerimaanAfterServerCheck(
        item: PenerimaanEntity,
        details: List<PenerimaanDetailEntity> = emptyList()
    ): Result<PenerimaanEntity> {
        val persisted = savePenerimaan(item, details).getOrElse { return Result.failure(it) }
        return syncPenerimaanToMySql(persisted.localId)
    }

    // --- Modul Penjualan Kayu, Papan & MDF (Terpisah ke `PenjualanEntity` & `PenjualanDao`) ---

    private val discoveredPenjualanTableCache = java.util.concurrent.ConcurrentHashMap<String, DiscoveredRemoteTable?>()

    fun observePenjualan(
        jenisPenjualan: String,
        tglAwal: String = "",
        tglAkhir: String = ""
    ): Flow<List<PenjualanEntity>> {
        return if (tglAwal.isBlank() && tglAkhir.isBlank()) {
            penjualanDao.observeByJenis(jenisPenjualan)
        } else {
            penjualanDao.observeByJenisInRange(jenisPenjualan, tglAwal, tglAkhir)
        }
    }

    fun observePenjualanWithKayuLogs(
        jenisPenjualan: String,
        tglAwal: String = "",
        tglAkhir: String = ""
    ): Flow<List<PenjualanWithKayuLogs>> {
        return combine(
            observePenjualan(jenisPenjualan, tglAwal, tglAkhir),
            penjualanDao.observeAllKayuLogDetails()
        ) { masters, allLogs ->
            val grouped = allLogs.groupBy { it.penjualanLocalId }
            masters.map { master ->
                val logsForMaster = grouped[master.localId].orEmpty().sortedWith(
                    compareBy<PenjualanKayuLogDetailEntity> { detail ->
                        val num = detail.tipeLog.filter(Char::isDigit).toIntOrNull() ?: Int.MAX_VALUE
                        num
                    }.thenBy { it.tipeLog }.thenBy { it.kodeLog }.thenBy { it.localId }
                )
                PenjualanWithKayuLogs(master = master, logs = logsForMaster)
            }
        }
    }

    private fun extractFirstNonBlank(map: Map<String, String>, vararg keys: String): String {
        for (key in keys) {
            val found = map[key.lowercase()]?.trim().orEmpty()
            if (found.isNotBlank()) return found
        }
        return ""
    }

    private fun extractFirstDouble(map: Map<String, String>, vararg keys: String): Double? {
        for (key in keys) {
            val raw = map[key.lowercase()]?.trim()?.replace(",", ".").orEmpty()
            if (raw.isNotBlank()) {
                val parsed = raw.toDoubleOrNull()
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun extractFirstLong(map: Map<String, String>, vararg keys: String): Long? {
        for (key in keys) {
            val raw = map[key.lowercase()]?.trim().orEmpty()
            if (raw.isNotBlank()) {
                val parsed = raw.toLongOrNull()
                if (parsed != null) return parsed
            }
        }
        return null
    }

    private fun normalizeIsoDate(raw: String, fallback: String = ""): String {
        val trimmed = raw.trim()
        return if (trimmed.length >= 10 && trimmed[4] == '-' && trimmed[7] == '-') {
            trimmed.substring(0, 10)
        } else {
            trimmed.ifBlank { fallback }
        }
    }

    private fun queryKayuLogDetailsByIdJualList(
        conn: java.sql.Connection,
        idJualList: List<Long>
    ): Map<Long, List<PenjualanKayuLogDetailEntity>> {
        if (idJualList.isEmpty()) return emptyMap()
        val result = linkedMapOf<Long, MutableList<PenjualanKayuLogDetailEntity>>()
        idJualList.distinct().chunked(200).forEach { chunk ->
            val placeholders = chunk.joinToString(",") { "?" }
            val sql = """
                select a.kode_log, a.D, a.P, a.cbm_log, a.tipe_log, a.kayu, a.rp_jual, a.*
                from produksi.kayu_log a
                where a.id_jual in ($placeholders)
                order by a.id_jual asc, a.tipe_log asc, a.kode_log asc
            """.trimIndent()
            conn.prepareStatement(sql).use { stmt ->
                chunk.forEachIndexed { idx, idJual -> stmt.setLong(idx + 1, idJual) }
                stmt.executeQuery().use { rs ->
                    val meta = rs.metaData
                    val colCount = meta.columnCount
                    var idColIdx = -1
                    var idJualColIdx = -1
                    for (i in 8..colCount) {
                        val label = meta.getColumnLabel(i).orEmpty().trim().lowercase()
                        if (idColIdx == -1 && (label == "id" || label == "id_log")) idColIdx = i
                        if (idJualColIdx == -1 && label == "id_jual") idJualColIdx = i
                    }
                    while (rs.next()) {
                        val kodeLog = rs.getString(1)?.trim().orEmpty()
                        val d = rs.getDouble(2)
                        val p = rs.getDouble(3)
                        val cbmLog = rs.getDouble(4)
                        val tipeLog = rs.getString(5)?.trim().orEmpty()
                        val kayu = rs.getString(6)?.trim().orEmpty()
                        val rpJual = rs.getDouble(7)
                        val detailServerId = if (idColIdx in 1..colCount) {
                            rs.getLong(idColIdx).takeIf { !rs.wasNull() && it > 0L }
                        } else null
                        val idJualVal = if (idJualColIdx in 1..colCount) {
                            rs.getLong(idJualColIdx)
                        } else {
                            if (chunk.size == 1) chunk.first() else 0L
                        }
                        if (idJualVal <= 0L) continue
                        val list = result.getOrPut(idJualVal) { mutableListOf() }
                        list.add(
                            PenjualanKayuLogDetailEntity(
                                serverId = detailServerId,
                                penjualanLocalId = 0L,
                                idJualServer = idJualVal,
                                kodeLog = kodeLog,
                                diameter = d,
                                panjang = p,
                                cbmLog = cbmLog,
                                tipeLog = tipeLog,
                                kayu = kayu,
                                rpJual = rpJual
                            )
                        )
                    }
                }
            }
        }
        return result
    }

    private suspend fun refreshPenjualanKayuFromServer(
        tglAwal: String,
        tglAkhir: String
    ): Result<RemoteTableSyncResult> = withContext(Dispatchers.IO) {
        val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = dbOpen.connection
            ?: return@withContext Result.failure(
                IllegalStateException(dbOpen.errorMessage ?: "Gagal terhubung ke server perusahaan.")
            )

        return@withContext try {
            val bundles = conn.use { c ->
                val hasDateRange = tglAwal.isNotBlank() && tglAkhir.isNotBlank()
                val whereClause = if (hasDateRange) "where a.tgl between ? and ?" else ""
                val sql = """
                    select a.*, b.Nom_fournisseur
                    from produksi.kayu_jual a
                    left outer join akses.fournisseur b on b.Ref_fournisseur = a.id_peng
                    $whereClause
                    order by a.tgl desc
                """.trimIndent()

                val masterRows = mutableListOf<Map<String, String>>()
                c.prepareStatement(sql).use { stmt ->
                    if (hasDateRange) {
                        stmt.setString(1, tglAwal)
                        stmt.setString(2, tglAkhir)
                    }
                    stmt.executeQuery().use { rs ->
                        val meta = rs.metaData
                        val colCount = meta.columnCount
                        while (rs.next()) {
                            val row = linkedMapOf<String, String>()
                            for (i in 1..colCount) {
                                val label = meta.getColumnLabel(i)?.trim().orEmpty().lowercase()
                                if (label.isBlank()) continue
                                val value = rs.getString(i)?.trim().orEmpty()
                                if (!row.containsKey(label) || value.isNotBlank()) {
                                    row[label] = value
                                }
                            }
                            masterRows.add(row)
                        }
                    }
                }

                val idJualList = masterRows.mapNotNull { row ->
                    extractFirstLong(row, "id", "id_jual")
                }.filter { it > 0L }
                val detailsByIdJual = queryKayuLogDetailsByIdJualList(c, idJualList)
                val now = System.currentTimeMillis()

                masterRows.mapNotNull { row ->
                    val serverId = extractFirstLong(row, "id", "id_jual") ?: return@mapNotNull null
                    val logs = detailsByIdJual[serverId].orEmpty()
                    val tgl = normalizeIsoDate(
                        extractFirstNonBlank(row, "tgl", "tgl_jual", "tanggal"),
                        AppHelpers.todayIsoDate()
                    )
                    val tglGraji = normalizeIsoDate(
                        extractFirstNonBlank(row, "tgl_graji", "tanggal_graji")
                    )
                    val lokasiGraji = extractFirstNonBlank(row, "lokasi_graji", "lokasi", "tempat_graji")
                    val gudang = extractFirstNonBlank(row, "gudang", "cabang", "lokasi_simpan")
                    val idPeng = extractFirstLong(row, "id_peng", "id_pembeli", "id_cust") ?: 0L
                    val pembeli = extractFirstNonBlank(
                        row,
                        "nom_fournisseur",
                        "pembeli",
                        "nama_pembeli",
                        "nama_buyer",
                        "nama_cust"
                    ).ifBlank { if (idPeng > 0L) "Pembeli #$idPeng" else "-" }
                    val kodeNota = extractFirstNonBlank(
                        row,
                        "kode_nota",
                        "kode",
                        "no_nota",
                        "nota",
                        "kode_jual",
                        "nomer"
                    ).ifBlank { "BK-$serverId" }
                    val adminTeli = extractFirstNonBlank(
                        row,
                        "admin_teli",
                        "admin",
                        "admin_jual",
                        "operator",
                        "user_name",
                        "user"
                    )
                    val catatan = extractFirstNonBlank(row, "keterangan", "ket", "catatan", "note")
                    val masterCbm = extractFirstDouble(row, "cbm", "total_cbm", "cbm_log", "jml_cbm", "volume")
                    val detailCbmSum = logs.sumOf { it.cbmLog }
                    val totalCbm = if (masterCbm != null && masterCbm > 0.0) masterCbm else detailCbmSum

                    val masterRp = extractFirstDouble(row, "tot_rp", "total_rp", "rp_jual", "nilai_rp", "total", "grand_total")
                    val detailRpSum = logs.sumOf { it.rpJual }
                    val totalRp = if (masterRp != null && masterRp > 0.0) masterRp else detailRpSum

                    val spesifikasi = extractFirstNonBlank(row, "kayu", "jenis_kayu", "spesifikasi")
                        .ifBlank {
                            logs.map { it.kayu.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ")
                                .ifBlank { "Kayu Log" }
                        }

                    val masterEntity = PenjualanEntity(
                        localId = 0L,
                        serverId = serverId,
                        jenisPenjualan = PenjualanJenis.KAYU.key,
                        kodeDokumen = kodeNota,
                        tanggal = tgl,
                        pembeli = pembeli,
                        spesifikasi = spesifikasi,
                        jumlah = totalCbm,
                        satuan = PenjualanJenis.KAYU.defaultUnit,
                        nilaiRp = totalRp,
                        catatan = catatan,
                        operatorNama = adminTeli,
                        syncStatus = SyncStatus.SYNCED_LOCKED,
                        lastSyncError = null,
                        updatedAtMs = now,
                        tglGraji = tglGraji,
                        lokasiGraji = lokasiGraji,
                        gudang = gudang,
                        idPeng = idPeng
                    )
                    masterEntity to logs
                }
            }

            penjualanDao.replacePenjualanKayuInRange(
                tglAwal = tglAwal,
                tglAkhir = tglAkhir,
                bundles = bundles
            )

            Result.success(
                RemoteTableSyncResult(
                    tableMatched = true,
                    matchedTableName = "produksi.kayu_jual",
                    syncedCount = bundles.size
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun fetchPenjualanKayuDetails(
        master: PenjualanEntity
    ): Result<List<PenjualanKayuLogDetailEntity>> = withContext(Dispatchers.IO) {
        val serverId = master.serverId
        if (serverId == null || serverId <= 0L) {
            return@withContext Result.success(penjualanDao.getKayuLogDetailsForMaster(master.localId))
        }
        val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = dbOpen.connection
            ?: return@withContext Result.success(penjualanDao.getKayuLogDetailsForMaster(master.localId))

        return@withContext try {
            val details = conn.use { c ->
                queryKayuLogDetailsByIdJualList(c, listOf(serverId))[serverId].orEmpty()
            }
            if (master.localId > 0L) {
                penjualanDao.replaceKayuLogDetailsForMaster(
                    penjualanLocalId = master.localId,
                    idJualServer = serverId,
                    logs = details
                )
            }
            Result.success(details)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.success(penjualanDao.getKayuLogDetailsForMaster(master.localId))
        }
    }

    /**
     * Menghapus nota Penjualan Kayu Log dari `produksi.kayu_jual` sekaligus mengembalikan seluruh
     * batang log terkait di `produksi.kayu_log` (`id_jual = 0`) dalam satu transaksi MySQL atomik,
     * lalu menghapus master & detail dari SQLite lokal.
     */
    suspend fun deletePenjualanKayu(item: PenjualanEntity): Result<Int> = withContext(Dispatchers.IO) {
        if (item.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return@withContext Result.failure(
                IllegalStateException("Nota ${item.kodeDokumen} sudah disetor ke server / TERKUNCI dan tidak dapat dihapus.")
            )
        }
        val serverId = item.serverId
        if (serverId == null || serverId <= 0L) {
            if (item.localId > 0L) {
                penjualanDao.deleteByIdAnyStatus(item.localId)
            }
            return@withContext Result.success(0)
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val cols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_jual") }.getOrDefault(emptyList())
            val idColName = findRemoteColumn(cols, "id", "id_jual")?.name ?: "ID"

            val resetCount = conn.prepareStatement(
                "UPDATE produksi.kayu_log SET id_jual = 0 WHERE id_jual = ?"
            ).use { stmt ->
                stmt.setLong(1, serverId)
                stmt.executeUpdate()
            }

            conn.prepareStatement(
                "DELETE FROM produksi.kayu_jual WHERE ${safeSqlIdent(idColName)} = ?"
            ).use { stmt ->
                stmt.setLong(1, serverId)
                stmt.executeUpdate()
            }

            resetCount
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage
                ?: "Gagal menghapus data penjualan di server. Pastikan koneksi aktif."
            return@withContext Result.failure(IllegalStateException(err))
        }

        if (item.localId > 0L) {
            penjualanDao.deleteByIdAnyStatus(item.localId)
        }
        Result.success(txResult.getOrDefault(0))
    }

    /**
     * Mengambil daftar pembeli (`id_peng`) aktif dari `akses.fournisseur` dengan format
     * `concat(a.Ref_fournisseur,'-',a.Nom_fournisseur)` dan mengurutkan pembeli yang
     * pernah dipakai di `produksi.kayu_jual` terlebih dahulu.
     */
    suspend fun fetchPenjualanBuyersFromFournisseur(): Result<List<FournisseurBuyerOption>> =
        withContext(Dispatchers.IO) {
            val localUsage = penjualanDao.getAllWithServerId(PenjualanJenis.KAYU.key)
                .filter { it.idPeng > 0L }
                .groupingBy { it.idPeng }
                .eachCount()

            val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = dbOpen.connection
            if (conn == null) {
                val fallback = penjualanDao.getAllWithServerId(PenjualanJenis.KAYU.key)
                    .filter { it.idPeng > 0L }
                    .groupBy { it.idPeng }
                    .map { (idPeng, list) ->
                        val nama = list.first().pembeli.ifBlank { "Pembeli #$idPeng" }
                        FournisseurBuyerOption(
                            idPeng = idPeng,
                            nama = nama,
                            displayLabel = "$idPeng-$nama",
                            usageCount = list.size
                        )
                    }
                    .sortedWith(compareByDescending<FournisseurBuyerOption> { it.usageCount }.thenBy { it.nama.lowercase() })
                return@withContext if (fallback.isNotEmpty()) {
                    Result.success(fallback)
                } else {
                    Result.failure(
                        IllegalStateException(dbOpen.errorMessage ?: "Gagal memuat daftar pembeli dari server.")
                    )
                }
            }

            return@withContext try {
                val list = conn.use { c ->
                    val serverUsage = runCatching {
                        val map = mutableMapOf<Long, Int>()
                        c.prepareStatement(
                            "select id_peng, count(*) jml from produksi.kayu_jual where id_peng > 0 group by id_peng"
                        ).use { stmt ->
                            stmt.executeQuery().use { rs ->
                                while (rs.next()) {
                                    val id = rs.getLong(1)
                                    val cnt = rs.getInt(2)
                                    if (id > 0L) map[id] = cnt
                                }
                            }
                        }
                        map
                    }.getOrDefault(emptyMap())

                    val sql = """
                        select a.Ref_fournisseur id_peng,
                               a.Nom_fournisseur nama,
                               concat(a.Ref_fournisseur, '-', a.Nom_fournisseur) supplier
                        from akses.fournisseur a
                        where a.Arsip <> 1
                        order by a.Nom_fournisseur
                    """.trimIndent()
                    val rows = mutableListOf<FournisseurBuyerOption>()
                    c.prepareStatement(sql).use { stmt ->
                        stmt.executeQuery().use { rs ->
                            while (rs.next()) {
                                val idPeng = rs.getLong(1)
                                if (idPeng <= 0L) continue
                                val nama = rs.getString(2)?.trim().orEmpty()
                                val display = rs.getString(3)?.trim().orEmpty()
                                    .ifBlank { "$idPeng-$nama" }
                                val freq = serverUsage[idPeng] ?: localUsage[idPeng] ?: 0
                                rows.add(
                                    FournisseurBuyerOption(
                                        idPeng = idPeng,
                                        nama = nama.ifBlank { display },
                                        displayLabel = display,
                                        usageCount = freq
                                    )
                                )
                            }
                        }
                    }
                    rows.sortedWith(
                        compareByDescending<FournisseurBuyerOption> { it.usageCount > 0 }
                            .thenByDescending { it.usageCount }
                            .thenBy { it.nama.lowercase() }
                    )
                }
                Result.success(list)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Mengambil riwayat unik `admin_teli` dari `produksi.kayu_jual` digabung dengan cache lokal.
     */
    suspend fun fetchPenjualanAdminTeliSuggestions(): List<String> = withContext(Dispatchers.IO) {
        val local = runCatching {
            penjualanDao.getDistinctOperatorsByJenis(PenjualanJenis.KAYU.key)
        }.getOrDefault(emptyList())

        val server = runCatching {
            val sql = "select distinct admin_teli admin_teli from produksi.kayu_jual order by admin_teli"
            val res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
            if (res.isSuccess) {
                res.getOrDefault(emptyList())
                    .mapNotNull { row -> row["admin_teli"]?.trim()?.takeIf { it.isNotBlank() } }
            } else {
                emptyList()
            }
        }.getOrDefault(emptyList())

        (server + local)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    /**
     * Mengambil nilai `admin_teli` terakhir yang diinput pada `produksi.kayu_jual`
     * (dengan fallback ke data lokal terbaru di Room).
     */
    suspend fun fetchLatestPenjualanAdminTeli(): String = withContext(Dispatchers.IO) {
        val fromServer = runCatching {
            val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = dbOpen.connection ?: return@runCatching ""
            conn.use { c ->
                val cols = runCatching { readColumnsFromTable(c, "produksi", "kayu_jual") }.getOrDefault(emptyList())
                val adminCol = findRemoteColumn(cols, "admin_teli", "admin", "operator")?.name ?: return@use ""
                val idCol = findRemoteColumn(cols, "id", "ID", "id_jual")?.name ?: "id"
                val sql = """
                    select trim(${safeSqlIdent(adminCol)})
                    from produksi.kayu_jual
                    where coalesce(trim(${safeSqlIdent(adminCol)}), '') <> ''
                    order by ${safeSqlIdent(idCol)} desc
                    limit 1
                """.trimIndent()
                c.prepareStatement(sql).use { stmt ->
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) rs.getString(1)?.trim().orEmpty() else ""
                    }
                }
            }
        }.getOrDefault("")

        if (fromServer.isNotBlank()) return@withContext fromServer
        runCatching {
            penjualanDao.getLatestOperatorByJenis(PenjualanJenis.KAYU.key)?.trim().orEmpty()
        }.getOrDefault("")
    }

    /**
     * Mengambil daftar kayu log yang belum terjual (`produksi.kayu_log` dengan `id_jual = 0`)
     * untuk pemilihan detail pada input Penjualan Kayu Log.
     */
    suspend fun fetchAvailableKayuLogsForSale(
        searchQuery: String = "",
        kayuFilter: String = ""
    ): Result<List<AvailableKayuLogOption>> =
        withContext(Dispatchers.IO) {
            val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = dbOpen.connection
                ?: return@withContext Result.failure(
                    IllegalStateException(dbOpen.errorMessage ?: "Gagal terhubung ke server untuk memuat kayu log.")
                )

            return@withContext try {
                val logs = conn.use { c ->
                    val cols = runCatching { readColumnsFromTable(c, "produksi", "kayu_log") }
                        .getOrDefault(emptyList())
                    val hasCbmCol = cols.any { it.name.equals("cbm_log", ignoreCase = true) }
                    val cbmExpr = if (hasCbmCol) "coalesce(a.cbm_log, 0)" else "0"
                    val q = searchQuery.trim()
                    val kFilter = kayuFilter.trim().uppercase(java.util.Locale.ROOT)
                    val whereClauses = mutableListOf("a.id_jual = 0")
                    val params = mutableListOf<String>()
                    if (kFilter.isNotBlank()) {
                        whereClauses.add("upper(trim(coalesce(a.kayu, ''))) = ?")
                        params.add(kFilter)
                    }
                    if (q.isNotBlank()) {
                        whereClauses.add("(a.kode_log like ? or a.kayu like ? or a.tipe_log like ?)")
                        val like = "%$q%"
                        params.add(like)
                        params.add(like)
                        params.add(like)
                    }
                    val sql = """
                        select a.id, a.kode_log, a.tipe_log, a.id_jual, a.D, a.P, a.rp_jual, a.kayu, $cbmExpr as cbm_log
                        from produksi.kayu_log a
                        where ${whereClauses.joinToString(" and ")}
                        order by a.kode_log asc
                        limit 500
                    """.trimIndent()
                    val items = mutableListOf<AvailableKayuLogOption>()
                    c.prepareStatement(sql).use { stmt ->
                        params.forEachIndexed { idx, value ->
                            stmt.setString(idx + 1, value)
                        }
                        stmt.executeQuery().use { rs ->
                            while (rs.next()) {
                                val id = rs.getLong(1)
                                if (id <= 0L) continue
                                val kodeLog = rs.getString(2)?.trim().orEmpty()
                                val tipeLog = rs.getString(3)?.trim().orEmpty()
                                val idJual = rs.getLong(4)
                                val d = rs.getDouble(5)
                                val p = rs.getDouble(6)
                                val rpJual = rs.getDouble(7)
                                val kayu = rs.getString(8)?.trim().orEmpty()
                                val rawCbm = rs.getDouble(9)
                                val cbm = if (rawCbm > 0.0) rawCbm else AppHelpers.calculateCbmLog(p, d)
                                items.add(
                                    AvailableKayuLogOption(
                                        id = id,
                                        kodeLog = kodeLog,
                                        tipeLog = tipeLog,
                                        idJual = idJual,
                                        diameter = d,
                                        panjang = p,
                                        rpJual = rpJual,
                                        kayu = kayu,
                                        cbmLog = cbm
                                    )
                                )
                            }
                        }
                    }
                    items
                }
                Result.success(logs)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Membuat nomor nota otomatis Penjualan Kayu Log:
     * - Jika `id_peng == 232` (Produksi Mentah): `GK-YY-XXX`
     * - Selain 232: `BK-YY-XXX`
     * Nomor urut diambil dari:
     * `select nomer+1 from (select left(substring_index(a.kode,'-',-1),3) nomer from produksi.kayu_jual a where year(a.tgl) = ? and kode like '%-%' and a.id_peng > 0 order by nomer desc) a limit 1`
     */
    suspend fun generateNextPenjualanKayuCode(
        tglIso: String,
        idPeng: Long = 0L
    ): String {
        val (fullYear, yy) = AppHelpers.extractYearFromIsoDate(tglIso)
        val prefix = if (idPeng == 232L) "GK-$yy-" else "BK-$yy-"
        val localMax = runCatching {
            penjualanDao.getAllKodeDokumenByJenis(PenjualanJenis.KAYU.key)
                .mapNotNull { code ->
                    val trimmed = code.trim()
                    if (!trimmed.contains("-$yy-", ignoreCase = true)) return@mapNotNull null
                    trimmed.substringAfterLast('-', "").take(3).toIntOrNull()
                }
                .maxOrNull() ?: 0
        }.getOrDefault(0)
        val serverNext = runCatching {
            val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = dbOpen.connection ?: return@runCatching 0
            conn.use { c ->
                val cols = runCatching { readColumnsFromTable(c, "produksi", "kayu_jual") }.getOrDefault(emptyList())
                val codeCol = findRemoteColumn(cols, "kode", "kode_nota", "no_nota", "nota", "kode_jual", "nomer")?.name
                    ?: return@use 0
                val tglCol = findRemoteColumn(cols, "tgl", "tanggal", "tgl_nota")?.name
                    ?: return@use 0
                val idPengCol = findRemoteColumn(cols, "id_peng", "id_sup")?.name
                    ?: return@use 0
                val safeCode = safeSqlIdent(codeCol)
                val safeTgl = safeSqlIdent(tglCol)
                val safeIdPeng = safeSqlIdent(idPengCol)
                val qSql = """
                    select nomer + 1 from (
                        select left(substring_index(a.$safeCode, '-', -1), 3) nomer
                        from produksi.kayu_jual a
                        where year(a.$safeTgl) = ? and a.$safeCode like '%-%' and a.$safeIdPeng > 0
                        order by nomer desc
                    ) a limit 1
                """.trimIndent()
                c.prepareStatement(qSql).use { stmt ->
                    stmt.setInt(1, fullYear)
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) rs.getDouble(1).toInt() else 0
                    }
                }
            }
        }.getOrDefault(0)
        val next = maxOf(localMax + 1, if (serverNext > 0) serverNext else 1)
        return "$prefix${next.toString().padStart(3, '0')}"
    }

    /**
     * Menyimpan draf master + detail Penjualan Kayu Log ke SQLite lokal.
     */
    suspend fun savePenjualanKayuLocal(
        master: PenjualanEntity,
        logs: List<PenjualanKayuLogDetailEntity>
    ): Result<PenjualanEntity> {
        val totalCbm = AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog })
        val totalRp = logs.sumOf { it.rpJual }
        val spec = logs.map { it.kayu.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ")
            .ifBlank { master.spesifikasi.ifBlank { "Kayu Log" } }
        val ready = master.idPeng > 0L && master.pembeli.isNotBlank() && master.tanggal.isNotBlank() && logs.isNotEmpty()
        val preparedMaster = master.copy(
            jenisPenjualan = PenjualanJenis.KAYU.key,
            spesifikasi = spec,
            jumlah = totalCbm,
            satuan = PenjualanJenis.KAYU.defaultUnit,
            nilaiRp = totalRp,
            syncStatus = if (master.syncStatus == SyncStatus.SYNCED_LOCKED) {
                SyncStatus.SYNCED_LOCKED
            } else if (ready) {
                SyncStatus.READY_TO_SYNC
            } else {
                SyncStatus.LOCAL_DRAFT
            },
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        return Result.success(penjualanDao.savePenjualanKayuLocalWithDetails(preparedMaster, logs))
    }

    /**
     * Menyimpan master ke `produksi.kayu_jual` lalu langsung memperbarui `id_jual = <id master>`
     * pada seluruh `produksi.kayu_log` yang dipilih dalam satu transaksi MySQL atomik.
     * Jika mengedit nota lama, log yang dihapus dari daftar akan dikembalikan (`id_jual = 0`).
     */
    suspend fun saveAndSyncPenjualanKayuToMySql(
        master: PenjualanEntity,
        logs: List<PenjualanKayuLogDetailEntity>,
        removedServerLogIds: List<Long> = emptyList()
    ): Result<PenjualanEntity> = withContext(Dispatchers.IO) {
        if (master.idPeng <= 0L || master.pembeli.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Pilih Pembeli / Supplier (`id_peng`) dari daftar yang tersedia.")
            )
        }
        if (master.tanggal.isBlank()) {
            return@withContext Result.failure(
                IllegalArgumentException("Tanggal nota wajib diisi.")
            )
        }
        if (logs.isEmpty()) {
            return@withContext Result.failure(
                IllegalArgumentException("Pilih minimal 1 batang kayu log pada detail.")
            )
        }

        val totalCbm = AppHelpers.sumCbmRoundUp2(logs.map { it.cbmLog })
        val totalRp = logs.sumOf { it.rpJual }
        val spec = logs.map { it.kayu.trim() }.filter { it.isNotBlank() }.distinct().joinToString(", ")
            .ifBlank { "Kayu Log" }
        val localDraft = savePenjualanKayuLocal(
            master.copy(spesifikasi = spec, jumlah = totalCbm, nilaiRp = totalRp),
            logs
        ).getOrElse { return@withContext Result.failure(it) }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val masterCols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_jual") }
                .getOrDefault(emptyList())
            val logCols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_log") }
                .getOrDefault(emptyList())
            val idColMeta = findRemoteColumn(masterCols, "ID", "id", "id_jual")
                ?: masterCols.firstOrNull { it.isAutoIncrement }
            val masterIdColName = idColMeta?.name ?: "ID"
            val logIdColName = findRemoteColumn(logCols, "ID", "id", "id_log")?.name ?: "id"

            val fieldPairs = linkedMapOf<String, Any?>()
            val tglGrajiValue = master.tglGraji.ifBlank { master.tanggal }
            val gudangValue = master.gudang.ifBlank { AppHelpers.GUDANG_OPTIONS.first() }
            if (masterCols.isNotEmpty()) {
                for (col in masterCols) {
                    if (col.isAutoIncrement || col.isGenerated || col.isBlobType()) continue
                    val lc = col.name.lowercase()
                    val matchedValue: Any? = when (lc) {
                        "kode", "kode_nota", "no_nota", "nota", "kode_jual", "nomer" -> master.kodeDokumen
                        "tgl", "tgl_jual", "tanggal" -> master.tanggal
                        "tgl_graji", "tanggal_graji" -> tglGrajiValue
                        "lokasi_graji", "lokasi", "tempat_graji" -> master.lokasiGraji
                        "gudang", "cabang", "lokasi_simpan" -> gudangValue
                        "id_peng", "id_pembeli", "id_cust" -> master.idPeng
                        "admin_teli", "admin", "admin_jual", "operator" -> master.operatorNama
                        "jml", "pcs", "qty" -> logs.size
                        "cbm", "total_cbm", "cbm_log", "jml_cbm", "volume" -> totalCbm
                        "tot_rp", "total_rp", "rp_jual", "nilai_rp", "total", "grand_total" -> totalRp
                        "ket", "keterangan", "catatan", "note" -> master.catatan
                        else -> null
                    }
                    val isKnownCol = lc in setOf(
                        "kode", "kode_nota", "no_nota", "nota", "kode_jual", "nomer",
                        "tgl", "tgl_jual", "tanggal", "tgl_graji", "tanggal_graji",
                        "lokasi_graji", "lokasi", "tempat_graji", "gudang", "cabang", "lokasi_simpan",
                        "id_peng", "id_pembeli", "id_cust", "admin_teli", "admin", "admin_jual", "operator",
                        "jml", "pcs", "qty", "cbm", "total_cbm", "cbm_log", "jml_cbm", "volume",
                        "tot_rp", "total_rp", "rp_jual", "nilai_rp", "total", "grand_total",
                        "ket", "keterangan", "catatan", "note"
                    )
                    if (isKnownCol) {
                        fieldPairs[col.name] = matchedValue
                    } else if ((master.serverId == null || master.serverId <= 0L) && !col.isNullable && !col.hasDefault) {
                        fieldPairs[col.name] = defaultFallbackValueForColumn(col, master.tanggal)
                    }
                }
            }

            val existingServerId = master.serverId?.takeIf { it > 0L }
            val resolvedMasterId = if (existingServerId != null) {
                if (fieldPairs.isNotEmpty()) {
                    val setSql = fieldPairs.keys.joinToString(", ") { "${safeSqlIdent(it)} = ?" }
                    conn.prepareStatement(
                        "UPDATE produksi.kayu_jual SET $setSql WHERE ${safeSqlIdent(masterIdColName)} = ?"
                    ).use { stmt ->
                        DatabaseHelpers.bindParameters(stmt, fieldPairs.values.toList() + existingServerId)
                        stmt.executeUpdate()
                    }
                }
                existingServerId
            } else {
                var manualId: Long? = null
                if (idColMeta != null && !idColMeta.isAutoIncrement) {
                    val nextId = conn.prepareStatement(
                        "SELECT COALESCE(MAX(${safeSqlIdent(masterIdColName)}), 0) + 1 FROM produksi.kayu_jual"
                    ).use { stmt ->
                        stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L }
                    }
                    fieldPairs[masterIdColName] = nextId
                    manualId = nextId
                }
                if (fieldPairs.isEmpty()) {
                    throw IllegalStateException("Struktur kolom produksi.kayu_jual tidak terbaca.")
                }
                val colsSql = fieldPairs.keys.joinToString(", ") { safeSqlIdent(it) }
                val placeholders = fieldPairs.keys.joinToString(", ") { "?" }
                val generatedId = conn.prepareStatement(
                    "INSERT INTO produksi.kayu_jual ($colsSql) VALUES ($placeholders)",
                    java.sql.Statement.RETURN_GENERATED_KEYS
                ).use { stmt ->
                    DatabaseHelpers.bindParameters(stmt, fieldPairs.values.toList())
                    stmt.executeUpdate()
                    stmt.generatedKeys.use { rs -> if (rs.next()) rs.getLong(1) else 0L }
                }
                val idOut = manualId ?: generatedId
                if (idOut <= 0L) {
                    throw IllegalStateException("Server tidak mengembalikan ID master produksi.kayu_jual.")
                }
                idOut
            }

            // Kembalikan log yang dilepas dari nota (bila mode edit nota lama)
            if (existingServerId != null && removedServerLogIds.isNotEmpty()) {
                val resetSql = "UPDATE produksi.kayu_log SET id_jual = 0 WHERE ${safeSqlIdent(logIdColName)} = ? AND id_jual = ?"
                conn.prepareStatement(resetSql).use { stmt ->
                    removedServerLogIds.distinct().forEach { logId ->
                        stmt.setLong(1, logId)
                        stmt.setLong(2, existingServerId)
                        stmt.executeUpdate()
                    }
                }
            }

            // Langsung update produksi.kayu_log.id_jual = id master kayu_jual
            val updateLogSql = "UPDATE produksi.kayu_log SET id_jual = ? WHERE ${safeSqlIdent(logIdColName)} = ?"
            conn.prepareStatement(updateLogSql).use { stmt ->
                logs.mapNotNull { it.serverId?.takeIf { id -> id > 0L } }.distinct().forEach { logId ->
                    stmt.setLong(1, resolvedMasterId)
                    stmt.setLong(2, logId)
                    stmt.executeUpdate()
                }
            }

            resolvedMasterId
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage
                ?: "Gagal menyimpan Penjualan Kayu Log ke server."
            penjualanDao.upsert(localDraft.copy(lastSyncError = err))
            return@withContext Result.failure(IllegalStateException(err))
        }

        val serverId = txResult.getOrThrow()
        val lockedMaster = localDraft.copy(
            serverId = serverId,
            tglGraji = master.tglGraji.ifBlank { master.tanggal },
            gudang = master.gudang.ifBlank { AppHelpers.GUDANG_OPTIONS.first() },
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        val savedLocked = penjualanDao.savePenjualanKayuLocalWithDetails(
            master = lockedMaster,
            logs = logs.map { it.copy(idJualServer = serverId) }
        )
        Result.success(savedLocked)
    }

    /**
     * Memperbarui langsung `produksi.kayu_log.id_jual = idJualServer` untuk 1 batang log
     * saat user memilih detail pada nota Penjualan Kayu Log yang sudah memiliki ID master di server.
     */
    suspend fun assignKayuLogToPenjualanOnServer(
        idJualServer: Long,
        kayuLogServerId: Long
    ): Result<Unit> = withContext(Dispatchers.IO) {
        if (idJualServer <= 0L || kayuLogServerId <= 0L) {
            return@withContext Result.failure(IllegalArgumentException("ID master atau ID log tidak valid."))
        }
        val tx = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val logCols = runCatching { readColumnsFromTable(conn, "produksi", "kayu_log") }.getOrDefault(emptyList())
            val logIdColName = findRemoteColumn(logCols, "ID", "id", "id_log")?.name ?: "id"
            conn.prepareStatement(
                "UPDATE produksi.kayu_log SET id_jual = ? WHERE ${safeSqlIdent(logIdColName)} = ?"
            ).use { stmt ->
                stmt.setLong(1, idJualServer)
                stmt.setLong(2, kayuLogServerId)
                stmt.executeUpdate()
            }
        }
        if (tx.isSuccess) Result.success(Unit)
        else Result.failure(tx.exceptionOrNull() ?: IllegalStateException("Gagal memperbarui id_jual log."))
    }

    private fun scoreTableForPenjualan(
        jenisPenjualan: String,
        schema: String,
        table: String,
        tableType: String
    ): Int {
        val s = schema.lowercase()
        val t = table.lowercase()
        val full = "$s.$t"

        if (t in setOf("kayu_masuk", "kayu_log", "papan_palet", "papan_graji", "papan_oven", "sepekan", "config", "suppliers", "mlebu")) {
            return 0
        }

        val preferredNames = when (jenisPenjualan) {
            PenjualanJenis.KAYU.key -> listOf("penjualan_kayu", "kayu_jual", "jual_kayu", "kayu_keluar", "penjualan_log", "log_jual")
            PenjualanJenis.PAPAN.key -> listOf("penjualan_papan", "papan_jual", "jual_papan", "papan_keluar", "pemakaian_papan", "papan_pakai")
            PenjualanJenis.MDF.key -> listOf("penjualan_mdf", "mdf_jual", "jual_mdf", "mdf_keluar", "pemakaian_mdf", "mdf_pakai")
            else -> emptyList()
        }

        var score = 0
        val exactIdx = preferredNames.indexOf(t)
        if (exactIdx >= 0) {
            score += 1000 - (exactIdx * 20)
        } else {
            val matched = when (jenisPenjualan) {
                PenjualanJenis.KAYU.key ->
                    (full.contains("kayu") || full.contains("log")) &&
                        (full.contains("jual") || full.contains("keluar") || full.contains("penjualan")) &&
                        !t.contains("papan") && !t.contains("mdf")
                PenjualanJenis.PAPAN.key ->
                    full.contains("papan") &&
                        (full.contains("jual") || full.contains("keluar") || full.contains("pakai") || full.contains("penjualan"))
                PenjualanJenis.MDF.key ->
                    full.contains("mdf") &&
                        (full.contains("jual") || full.contains("keluar") || full.contains("pakai") || full.contains("penjualan"))
                else -> false
            }
            if (!matched) return 0
            score += 400
        }

        if (tableType == "BASE TABLE") score += 50
        if (s == "penjualan" || s == "produksi") score += 30
        if (!t.contains("detail") && !t.contains("log") && !t.contains("temp")) score += 20
        return score
    }

    private fun discoverRemotePenjualanTableOnConnection(
        conn: java.sql.Connection,
        jenisPenjualan: String,
        forceRediscover: Boolean = false
    ): DiscoveredRemoteTable? {
        if (!forceRediscover && discoveredPenjualanTableCache.containsKey(jenisPenjualan)) {
            return discoveredPenjualanTableCache[jenisPenjualan]
        }

        val prioritizedSchemas = listCandidateSchemas(
            conn,
            mapOf("penjualan" to 100, "produksi" to 95, "gudang" to 80, "bahan" to 60)
        )
        var bestCandidate: Triple<String, String, Boolean>? = null
        var bestScore = 0

        for (schema in prioritizedSchemas) {
            runCatching {
                conn.createStatement().use { stmt ->
                    stmt.executeQuery("SHOW FULL TABLES FROM ${safeSqlIdent(schema)}").use { rs ->
                        while (rs.next()) {
                            val table = rs.getString(1)?.trim().orEmpty()
                            val tableType = if (rs.metaData.columnCount >= 2) rs.getString(2)?.trim().orEmpty() else "BASE TABLE"
                            if (table.isBlank()) continue
                            val score = scoreTableForPenjualan(jenisPenjualan, schema, table, tableType)
                            if (score > bestScore) {
                                bestScore = score
                                bestCandidate = Triple(schema, table, tableType.equals("BASE TABLE", ignoreCase = true))
                            }
                        }
                    }
                }
            }
        }

        val chosen = bestCandidate ?: run {
            discoveredPenjualanTableCache[jenisPenjualan] = null
            return null
        }

        val (schema, table, isBaseTable) = chosen
        val cols = readColumnsFromTable(conn, schema, table)
        val specCol = findRemoteColumn(
            cols,
            "spesifikasi", "spek", "kayu", "jenis_kayu", "jenis", "ukuran",
            "size", "nama_barang", "barang", "tipe_log", "tipe", "grade"
        )
        val noteCol = cols.firstOrNull { c ->
            c.name != specCol?.name && listOf("catatan", "keterangan", "ket", "note", "notes", "memo")
                .any { key -> c.name.equals(key, ignoreCase = true) || c.name.contains(key, ignoreCase = true) }
        }
        val discovered = DiscoveredRemoteTable(
            schema = schema,
            table = table,
            isBaseTable = isBaseTable,
            idCol = findRemoteColumn(cols, "id", "_id", "id_jual", "id_penjualan", "id_keluar") ?: cols.firstOrNull { it.isAutoIncrement },
            codeCol = findRemoteColumn(cols, "kode_dokumen", "kode_jual", "no_nota", "kode_nota", "nota", "no_faktur", "kode", "nomer"),
            dateCol = findRemoteColumn(cols, "tgl_jual", "tgl_keluar", "tgl_pakai", "tgl", "tanggal", "date"),
            partyCol = findRemoteColumn(cols, "pembeli", "nama_buyer", "buyer", "nama_cust", "customer", "pelanggan", "tujuan", "lokasi", "gudang", "id_buyer", "id_cust", "id_customer"),
            specCol = specCol,
            qtyCol = findRemoteColumn(cols, "cbm", "total_cbm", "cbm_log", "volume", "vol", "lembar", "jumlah", "qty", "jml", "pcs", "batang", "btg"),
            unitCol = findRemoteColumn(cols, "satuan", "unit"),
            valueCol = findRemoteColumn(cols, "tot_rp", "total_rp", "nilai_rp", "grand_total", "total_harga", "rp_jual", "total", "nilai", "nominal", "rp", "harga"),
            noteCol = noteCol,
            operatorCol = findRemoteColumn(cols, "admin_jual", "admin", "operator", "petugas", "user_name", "user", "created_by")
        )
        discoveredPenjualanTableCache[jenisPenjualan] = discovered
        return discovered
    }

    suspend fun refreshPenjualanFromServer(
        jenisPenjualan: String,
        tglAwal: String,
        tglAkhir: String
    ): Result<RemoteTableSyncResult> = withContext(Dispatchers.IO) {
        if (jenisPenjualan == PenjualanJenis.KAYU.key) {
            return@withContext refreshPenjualanKayuFromServer(tglAwal, tglAkhir)
        }
        val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = dbOpen.connection
            ?: return@withContext Result.failure(
                IllegalStateException(dbOpen.errorMessage ?: "Gagal terhubung ke server perusahaan.")
            )

        return@withContext try {
            val (tableMeta, rows) = conn.use { c ->
                val meta = discoverRemotePenjualanTableOnConnection(c, jenisPenjualan)
                    ?: return@use null to emptyList<Map<String, String>>()
                meta to queryRowsFromDiscoveredTable(c, meta, tglAwal, tglAkhir)
            }

            if (tableMeta == null) {
                return@withContext Result.success(RemoteTableSyncResult(tableMatched = false))
            }

            val jenisEnum = PenjualanJenis.fromKey(jenisPenjualan)
            val existingByServerId = penjualanDao.getAllWithServerId(jenisPenjualan)
                .mapNotNull { entity -> entity.serverId?.let { sid -> sid to entity.localId } }
                .toMap()

            val now = System.currentTimeMillis()
            val usedServerIds = HashSet<Long>(rows.size)
            val batchEntities = rows.mapIndexed { index, row ->
                val rawServerId = tableMeta.idCol?.let { row[it.name]?.trim()?.toLongOrNull() }
                val rawDate = tableMeta.dateCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val normalizedDate = if (rawDate.length >= 10 && rawDate[4] == '-' && rawDate[7] == '-') {
                    rawDate.substring(0, 10)
                } else {
                    rawDate.ifBlank { AppHelpers.todayIsoDate() }
                }

                val rawCode = tableMeta.codeCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                var candidateServerId = rawServerId ?: (
                    (jenisPenjualan + "|" + normalizedDate + "|" + rawCode + "|" + index)
                        .hashCode().toLong().let { h -> kotlin.math.abs(if (h == Long.MIN_VALUE) 1L else h) + 1_000_000_000L }
                    )
                while (!usedServerIds.add(candidateServerId)) {
                    candidateServerId += 1L
                }

                PenjualanEntity(
                    localId = existingByServerId[candidateServerId] ?: 0L,
                    serverId = candidateServerId,
                    jenisPenjualan = jenisPenjualan,
                    kodeDokumen = rawCode.ifBlank { "${jenisEnum.codePrefix}-$candidateServerId" },
                    tanggal = normalizedDate,
                    pembeli = tableMeta.partyCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty().ifBlank { "Internal Pabrik" },
                    spesifikasi = tableMeta.specCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty().ifBlank { "-" },
                    jumlah = tableMeta.qtyCol?.let { row[it.name]?.trim()?.replace(",", ".")?.toDoubleOrNull() } ?: 1.0,
                    satuan = tableMeta.unitCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty().ifBlank { jenisEnum.defaultUnit },
                    nilaiRp = tableMeta.valueCol?.let { row[it.name]?.trim()?.replace(",", ".")?.toDoubleOrNull() } ?: 0.0,
                    catatan = tableMeta.noteCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty(),
                    operatorNama = tableMeta.operatorCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty(),
                    syncStatus = SyncStatus.SYNCED_LOCKED,
                    lastSyncError = null,
                    updatedAtMs = now
                )
            }

            penjualanDao.replaceSyncedInRange(
                jenisPenjualan = jenisPenjualan,
                tglAwal = tglAwal,
                tglAkhir = tglAkhir,
                items = batchEntities
            )

            Result.success(
                RemoteTableSyncResult(
                    tableMatched = true,
                    matchedTableName = "${tableMeta.schema}.${tableMeta.table}",
                    syncedCount = batchEntities.size
                )
            )
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun savePenjualan(item: PenjualanEntity): Result<PenjualanEntity> {
        if (item.localId > 0L) {
            val existing = penjualanDao.getById(item.localId)
            if (existing?.syncStatus == SyncStatus.SYNCED_LOCKED) {
                return Result.failure(IllegalStateException("Dokumen penjualan sudah terkunci setelah sinkronisasi."))
            }
        }
        val nextStatus = if (
            item.pembeli.isNotBlank() &&
            item.tanggal.isNotBlank() &&
            item.jumlah > 0.0
        ) {
            SyncStatus.READY_TO_SYNC
        } else {
            SyncStatus.LOCAL_DRAFT
        }
        val prepared = item.copy(
            syncStatus = nextStatus,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        val id = penjualanDao.upsert(prepared)
        return Result.success(prepared.copy(localId = if (prepared.localId > 0L) prepared.localId else id))
    }

    suspend fun deletePenjualan(localId: Long): Result<Unit> {
        val deleted = penjualanDao.deleteUnlocked(localId)
        return if (deleted > 0) Result.success(Unit)
        else Result.failure(IllegalStateException("Dokumen penjualan terkunci tidak dapat dihapus."))
    }

    suspend fun syncPenjualanToMySql(localId: Long): Result<PenjualanEntity> {
        val item = penjualanDao.getById(localId)
            ?: return Result.failure(IllegalArgumentException("Catatan penjualan tidak ditemukan."))
        if (item.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(item)
        }
        if (item.pembeli.isBlank() || item.tanggal.isBlank() || item.jumlah <= 0.0) {
            return Result.failure(
                IllegalStateException("Lengkapi Tanggal, Pembeli / Tujuan, dan Jumlah (> 0) sebelum mengirim data.")
            )
        }

        val discoverRes = withContext(Dispatchers.IO) {
            val openRes = DatabaseHelpers.openDB(context, sessionDao, "produksi")
            val conn = openRes.connection
                ?: return@withContext Result.failure<DiscoveredRemoteTable?>(
                    IllegalStateException(openRes.errorMessage ?: "Tidak dapat terhubung ke server perusahaan.")
                )
            try {
                conn.use { c -> Result.success(discoverRemotePenjualanTableOnConnection(c, item.jenisPenjualan)) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                Result.failure(e)
            }
        }
        if (discoverRes.isFailure) {
            val err = discoverRes.exceptionOrNull()?.message ?: "Server perusahaan tidak terjangkau."
            penjualanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val tableMeta = discoverRes.getOrNull()
        if (tableMeta == null || !tableMeta.isBaseTable) {
            val err = "Tabel penyimpanan penjualan di server belum tersedia. Data tetap tersimpan aman di perangkat."
            penjualanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val fqTable = "${safeSqlIdent(tableMeta.schema)}.${safeSqlIdent(tableMeta.table)}"
        val insertPairs = linkedMapOf<String, Any?>()
        tableMeta.codeCol?.let { insertPairs[it.name] = item.kodeDokumen }
        tableMeta.dateCol?.let { insertPairs[it.name] = item.tanggal }
        tableMeta.partyCol?.let { col ->
            if (col.dataType in listOf("int", "bigint", "smallint", "mediumint", "tinyint")) {
                insertPairs[col.name] = item.pembeli.filter { it.isDigit() }.toLongOrNull() ?: 0L
            } else {
                insertPairs[col.name] = item.pembeli
            }
        }
        tableMeta.specCol?.let { insertPairs[it.name] = item.spesifikasi }
        tableMeta.qtyCol?.let { insertPairs[it.name] = item.jumlah }
        tableMeta.unitCol?.let { insertPairs[it.name] = item.satuan }
        tableMeta.valueCol?.let { insertPairs[it.name] = item.nilaiRp }
        tableMeta.noteCol?.let { insertPairs[it.name] = item.catatan }
        tableMeta.operatorCol?.let { insertPairs[it.name] = item.operatorNama }

        if (insertPairs.isEmpty()) {
            val err = "Kolom tabel ${tableMeta.schema}.${tableMeta.table} tidak cocok untuk pengiriman penjualan."
            penjualanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, tableMeta.schema) { conn ->
            var manualId: Long? = null
            val idCol = tableMeta.idCol
            if (idCol != null && !idCol.isAutoIncrement) {
                val nextId = conn.prepareStatement("SELECT COALESCE(MAX(${safeSqlIdent(idCol.name)}), 0) + 1 FROM $fqTable")
                    .use { stmt -> stmt.executeQuery().use { rs -> if (rs.next()) rs.getLong(1) else 1L } }
                insertPairs[idCol.name] = nextId
                manualId = nextId
            }
            val colsSql = insertPairs.keys.joinToString(", ") { safeSqlIdent(it) }
            val placeholdersSql = insertPairs.keys.joinToString(", ") { "?" }
            val insertSql = "INSERT INTO $fqTable ($colsSql) VALUES ($placeholdersSql)"

            val generatedId = conn.prepareStatement(insertSql, java.sql.Statement.RETURN_GENERATED_KEYS).use { stmt ->
                DatabaseHelpers.bindParameters(stmt, insertPairs.values.toList())
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs -> if (rs.next()) rs.getLong(1) else 0L }
            }
            manualId ?: generatedId
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim data penjualan ke pusat data."
            penjualanDao.upsert(item.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val serverId = txResult.getOrThrow().takeIf { it > 0L }
        val locked = item.copy(
            serverId = serverId ?: item.serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        penjualanDao.upsert(locked)
        return Result.success(locked)
    }

    suspend fun syncAllReadyPenjualan(jenisPenjualan: String): Pair<Int, Int> {
        val pending = penjualanDao.getPendingByJenis(jenisPenjualan)
            .filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { item ->
            if (syncPenjualanToMySql(item.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }

    suspend fun lockPenjualanAfterServerCheck(item: PenjualanEntity): Result<PenjualanEntity> {
        val persisted = savePenjualan(item).getOrElse { return Result.failure(it) }
        return syncPenjualanToMySql(persisted.localId)
    }

    // --- Modul Penerimaan Galaran (`produksi.papan_graji` + `produksi.papan_palet` + `produksi.sepekan`) ---

    fun observeGalaranWithItems(tglAwal: String, tglAkhir: String): Flow<List<GalaranPaletWithItems>> {
        return combine(
            galaranDao.observePaletsInRange(tglAwal, tglAkhir),
            galaranDao.observeAllItems()
        ) { palets, allItems ->
            val grouped = allItems.groupBy { it.paletLocalId }
            palets.map { palet ->
                val itemsForPalet = grouped[palet.localId].orEmpty().sortedWith(
                    compareBy<GalaranItemEntity> { it.urutU1 }
                        .thenBy { it.kodePapan }
                        .thenBy { it.localId }
                )
                GalaranPaletWithItems(palet = palet, items = itemsForPalet)
            }
        }
    }

    /**
     * Mengunduh daftar Penerimaan Galaran langsung menggunakan query resmi `produksi.papan_graji`,
     * `produksi.papan_palet`, dan `produksi.sepekan` (kayu = 'galaran', id_jual = 0) untuk periode terpilih.
     */
    suspend fun refreshGalaranFromServer(
        tglAwal: String,
        tglAkhir: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val hasDateRange = tglAwal.isNotBlank() && tglAkhir.isNotBlank()
        val datePredicate = if (hasDateRange) {
            "and b.tgl_palet between ? and ?"
        } else {
            ""
        }
        val sql = """
            select
                concat(b.kode, '\r', date_format(b.tgl_palet, '%e %M %Y'), '\r', d.jml, 'pcs ', b.cbm, 'm³\r', b.admin) as nama,
                b.kode,
                b.tgl_palet,
                d.jml,
                d.cbm as palet_cbm,
                b.admin,
                a.ID,
                a.id_log,
                k.kode_log,
                a.kode_papan,
                a.T,
                a.LA,
                a.LB,
                a.TA,
                a.TB,
                a.p_jadi,
                a.l_jadi,
                a.t_jadi,
                round(a.harga / 1000) as harga,
                concat(
                    trim(trailing '.' from trim(trailing '0' from a.p_jadi)),
                    '×',
                    trim(trailing '.' from trim(trailing '0' from a.l_jadi)),
                    '×',
                    trim(trailing '.' from trim(trailing '0' from a.t_jadi))
                ) as ukuran,
                round(a.volum, 6) as item_cbm,
                a.kayu,
                a.id_palet as id_detail,
                upper(c.bulan) as bulan,
                c.wk,
                c.wik,
                lpad(c.bln, 2, '0') as wln,
                round(replace(a.kode_papan, b.kode, '')) as u1
            from produksi.papan_graji a
            left outer join produksi.papan_palet b on b.ID = a.id_palet
            left outer join produksi.kayu_log k on k.id = a.id_log
            left outer join produksi.sepekan c on c.tgl = b.tgl_palet
            left outer join (
                select a.id_palet, round(sum(a.volum), 6) as cbm, count(a.id) as jml
                from produksi.papan_graji a
                where a.kayu = 'galaran' and a.id_jual = 0
                group by a.id_palet
            ) d on d.id_palet = a.id_palet
            where a.kayu = 'galaran' $datePredicate and a.id_jual = 0
            order by a.id_palet, b.tgl_palet desc, b.ID desc, wln desc, c.wk desc, b.kode, u1
        """.trimIndent()

        val params = if (hasDateRange) listOf(tglAwal, tglAkhir) else emptyList()
        val res = DatabaseHelpers.selQry(
            context = context,
            sessionDao = sessionDao,
            databaseName = "produksi",
            sql = sql,
            params = params
        )
        if (res.isFailure) {
            return@withContext Result.failure(
                res.exceptionOrNull() ?: IllegalStateException("Gagal memuat data galaran dari server.")
            )
        }

        val rows = res.getOrDefault(emptyList())
        val byPalet = rows.groupBy { it["id_detail"]?.trim()?.toLongOrNull() ?: 0L }
            .filterKeys { it > 0L }

        val existingByServerId = galaranDao.getAllWithServerId()
            .mapNotNull { entity -> entity.serverId?.let { sid -> sid to entity.localId } }
            .toMap()

        val now = System.currentTimeMillis()
        val entries = byPalet.map { (serverPaletId, detailRows) ->
            val first = detailRows.first()
            val rawTgl = first["tgl_palet"]?.trim().orEmpty()
            val tglClean = if (rawTgl.length >= 10 && rawTgl[4] == '-' && rawTgl[7] == '-') {
                rawTgl.substring(0, 10)
            } else {
                rawTgl.ifBlank { AppHelpers.todayIsoDate() }
            }
            val derived = AppHelpers.deriveDateGrouping(tglClean)
            val kodePalet = first["kode"]?.trim().orEmpty().ifBlank { "PLT-$serverPaletId" }
            val jml = first["jml"]?.trim()?.toDoubleOrNull()?.toInt() ?: detailRows.size
            val totalCbm = first["palet_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull()
                ?: detailRows.sumOf { it["item_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0 }
            val bulanText = first["bulan"]?.trim().orEmpty().ifBlank { derived.wulanLabel.uppercase() }
            val wkVal = first["wk"]?.trim()?.toIntOrNull() ?: derived.weekNumber
            val wikVal = first["wik"]?.trim().orEmpty()
            val wlnVal = first["wln"]?.trim().orEmpty().ifBlank { tglClean.substring(5, 7) }

            val paletEntity = GalaranPaletEntity(
                localId = existingByServerId[serverPaletId] ?: 0L,
                serverId = serverPaletId,
                kodePalet = kodePalet,
                tglPalet = tglClean,
                namaDisplay = first["nama"]?.trim().orEmpty(),
                bulan = bulanText,
                wk = wkVal,
                wik = wikVal,
                wln = wlnVal,
                hariLabel = derived.hariLabel,
                admin = first["admin"]?.trim().orEmpty(),
                jmlPcs = jml,
                totalCbm = (totalCbm * 1000.0).toLong() / 1000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED,
                lastSyncError = null,
                updatedAtMs = now
            )

            val itemEntities = detailRows.mapIndexed { idx, r ->
                val rawU1 = r["u1"]?.trim()?.replace(",", ".")?.toDoubleOrNull()?.toInt() ?: (idx + 1)
                GalaranItemEntity(
                    serverId = r["ID"]?.trim()?.toLongOrNull(),
                    paletLocalId = 0L,
                    idPaletServer = serverPaletId,
                    idLogServer = r["id_log"]?.trim()?.toLongOrNull()?.takeIf { it > 0L },
                    kodeLog = r["kode_log"]?.trim().orEmpty(),
                    kodePapan = r["kode_papan"]?.trim().orEmpty().ifBlank { "$kodePalet-${idx + 1}" },
                    tValue = r["T"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    pJadi = r["p_jadi"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    lJadi = r["l_jadi"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    tJadi = r["t_jadi"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    la = r["LA"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    lb = r["LB"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    ta = r["TA"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    tb = r["TB"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    hargaRibuan = r["harga"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    ukuran = r["ukuran"]?.trim().orEmpty().ifBlank { "-" },
                    cbm = AppHelpers.roundCbm6(r["item_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0),
                    kayu = r["kayu"]?.trim().orEmpty().ifBlank { "galaran" },
                    urutU1 = rawU1,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            }
            paletEntity to itemEntities
        }

        galaranDao.replaceSyncedPaletsInRange(
            tglAwal = tglAwal,
            tglAkhir = tglAkhir,
            entries = entries
        )
        return@withContext Result.success(entries.size)
    }

    suspend fun getLocalNextPaletNumberByKayu(kayu: String): Int {
        val prefix = AppHelpers.papanPaletPrefixForKayu(kayu)
        val galaranCodes = runCatching { galaranDao.getAllKodePalet() }.getOrDefault(emptyList())
        val papanCodes = runCatching { papanDao.getAllKodePalet() }.getOrDefault(emptyList())
        val localMax = (galaranCodes + papanCodes)
            .mapNotNull { AppHelpers.extractPaletNumberByPrefix(it, prefix) }
            .maxOrNull() ?: 0
        return localMax + 1
    }

    suspend fun getLocalNextGalaranPaletNumber(): Int = getLocalNextPaletNumberByKayu("Galaran")

    /**
     * Mengambil nomor urut palet berikutnya sesuai jenis kayu:
     * - Bayur -> R(n+1)
     * - Jati -> T(n+1)
     * - Tebal -> H(n+1)
     * - Mahoni -> MH(n+1)
     * - Oak KE -> KE(n+1)
     * - Oak KA -> KA(n+1)
     * - Galaran -> G(n+1)
     */
    suspend fun getNextPaletNumberByKayu(kayu: String): Int {
        val cleanKayu = kayu.trim().ifBlank { "Galaran" }
        val prefix = AppHelpers.papanPaletPrefixForKayu(cleanKayu)
        val prefixLen = prefix.length
        val byPrefixSql = """
            select max(cast(substring(kode, ?) as unsigned)) as angka
            from produksi.papan_palet
            where upper(left(kode, ?)) = ?
              and substring(kode, ?) regexp '^[0-9]+$'
        """.trimIndent()
        var serverMax = DatabaseHelpers.selQr(
            context,
            sessionDao,
            "produksi",
            byPrefixSql,
            listOf(prefixLen + 1, prefixLen, prefix.uppercase(), prefixLen + 1)
        )?.trim()?.toIntOrNull()

        if (serverMax == null) {
            val byKayuSql = """
                select b.kode
                from produksi.papan_graji a
                inner join produksi.papan_palet b on b.ID = a.id_palet
                where upper(trim(a.kayu)) = upper(trim(?))
                group by b.ID, b.kode
                order by b.ID desc
                limit 300
            """.trimIndent()
            val rows = DatabaseHelpers.selQry(context, sessionDao, "produksi", byKayuSql, listOf(cleanKayu))
                .getOrDefault(emptyList())
            serverMax = rows.mapNotNull {
                AppHelpers.extractPaletNumberByPrefix(it["kode"].orEmpty(), prefix)
            }.maxOrNull()
        }

        if (serverMax == null) {
            val allCodesSql = """
                select kode
                from produksi.papan_palet
                order by ID desc
                limit 300
            """.trimIndent()
            val rows = DatabaseHelpers.selQry(context, sessionDao, "produksi", allCodesSql)
                .getOrDefault(emptyList())
            serverMax = rows.mapNotNull {
                AppHelpers.extractPaletNumberByPrefix(it["kode"].orEmpty(), prefix)
            }.maxOrNull()
        }

        val localNext = getLocalNextPaletNumberByKayu(cleanKayu)
        return maxOf((serverMax ?: 0) + 1, localNext, 1)
    }

    suspend fun getNextGalaranPaletNumber(): Int = getNextPaletNumberByKayu("Galaran")

    /**
     * Mengambil daftar nama Admin / Teli 8 bulan terakhir dari `produksi.papan_palet`
     * digabung dengan histori lokal agar muncul saat pengguna mengetik pada ComboBox.
     */
    suspend fun fetchGalaranAdminSuggestions(): List<String> {
        val sql = """
            select distinct trim(admin) as admin
            from produksi.papan_palet
            where ifnull(admin, '') <> ''
              and date(tgl_palet) >= date_add(curdate(), interval - 8 month)
            order by admin
        """.trimIndent()
        val remoteAdmins = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
            .getOrDefault(emptyList())
            .mapNotNull { row -> row["admin"]?.trim()?.takeIf { it.isNotBlank() } }
        val localGalaranAdmins = runCatching { galaranDao.getDistinctAdmins() }.getOrDefault(emptyList())
        val localPapanAdmins = runCatching { papanDao.getDistinctAdmins() }.getOrDefault(emptyList())
        return (remoteAdmins + localGalaranAdmins + localPapanAdmins)
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
            .sortedBy { it.lowercase() }
    }

    /**
     * Mengambil nama Admin / Teli terakhir yang diinput berdasarkan jenis kayu
     * (`WHERE upper(trim(a.kayu)) = upper(trim(?))`), disertai fallback cache lokal dengan kayu sama.
     */
    suspend fun fetchLatestAdminByKayu(kayu: String): String {
        val cleanKayu = kayu.trim().ifBlank { "Galaran" }
        val sql = """
            select trim(b.admin) as admin
            from produksi.papan_graji a
            inner join produksi.papan_palet b on b.ID = a.id_palet
            where upper(trim(a.kayu)) = upper(trim(?))
              and ifnull(trim(b.admin), '') <> ''
            order by b.ID desc
            limit 1
        """.trimIndent()
        val remoteAdmin = DatabaseHelpers.selQr(context, sessionDao, "produksi", sql, listOf(cleanKayu))
            ?.trim()
            ?.takeIf { it.isNotBlank() }
        if (remoteAdmin != null) return remoteAdmin

        val localAdmin = if (cleanKayu.equals("Galaran", ignoreCase = true)) {
            runCatching { galaranDao.getLatestAdminByKayu(cleanKayu) }.getOrNull()
                ?: runCatching { galaranDao.getLatestAdmin() }.getOrNull()
        } else {
            runCatching { papanDao.getLatestAdminByKayu(cleanKayu) }.getOrNull()
                ?: runCatching { galaranDao.getLatestAdminByKayu(cleanKayu) }.getOrNull()
        }
        return localAdmin?.trim().orEmpty()
    }

    suspend fun fetchLatestGalaranAdmin(): String = fetchLatestAdminByKayu("Galaran")

    /**
     * Mengambil daftar `produksi.kayu_log` sesuai jenis kayu yang dipilih
     * dan volume log-nya masih tersisa (`SUM(papan_graji.volum) < kayu_log.cbm_log`),
     * disertai fallback cache lokal SQLite saat offline.
     */
    suspend fun fetchAvailableKayuLogsByKayu(kayu: String): List<GalaranKayuLogOption> {
        val cleanKayu = kayu.trim().ifBlank { "Galaran" }
        val sql = """
            select
                k.id as id_log,
                trim(k.kode_log) as kode_log,
                coalesce(k.cbm_log, 0) as cbm_log,
                coalesce(p.used_cbm, 0) as used_cbm
            from produksi.kayu_log k
            left join (
                select id_log, sum(coalesce(volum, 0)) as used_cbm
                from produksi.papan_graji
                where id_log is not null and id_log > 0
                group by id_log
            ) p on p.id_log = k.id
            where upper(trim(k.kayu)) = upper(trim(?))
              and coalesce(k.cbm_log, 0) > 0
              and coalesce(p.used_cbm, 0) < coalesce(k.cbm_log, 0)
            order by k.id desc
        """.trimIndent()
        val remoteRes = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql, listOf(cleanKayu))
        if (remoteRes.isSuccess) {
            return remoteRes.getOrDefault(emptyList()).mapNotNull { row ->
                val idLog = (row["id_log"] ?: row["id"])?.trim()?.toLongOrNull() ?: return@mapNotNull null
                val kode = row["kode_log"]?.trim().orEmpty()
                if (idLog <= 0L || kode.isBlank()) return@mapNotNull null
                val cbmLog = row["cbm_log"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
                val usedCbm = row["used_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0
                if (usedCbm < cbmLog) {
                    GalaranKayuLogOption(
                        idLog = idLog,
                        kodeLog = kode,
                        cbmLog = cbmLog,
                        usedCbm = usedCbm
                    )
                } else {
                    null
                }
            }
        }

        val localLogs = timberDao.getLogsByKayu(cleanKayu)
        val fallback = mutableListOf<GalaranKayuLogOption>()
        for (log in localLogs) {
            val idLog = log.serverId ?: log.localId
            if (idLog <= 0L || log.kodeLog.isBlank() || log.cbmLog <= 0.0) continue
            val usedCbm = galaranDao.getSumCbmByLogId(idLog)
            if (usedCbm < log.cbmLog) {
                fallback.add(
                    GalaranKayuLogOption(
                        idLog = idLog,
                        kodeLog = log.kodeLog.trim(),
                        cbmLog = log.cbmLog,
                        usedCbm = usedCbm
                    )
                )
            }
        }
        return fallback
    }

    /**
     * Mengambil daftar tarif aktif dari `produksi.papan_harga`:
     * - Khusus `Jati`: langsung ambil 1 baris aktif (`limit 1`) tanpa filter `tipe`.
     * - Selain `Jati` (Galaran, Bayur, Mahoni, Tebal, dll.): ambil semua tarif aktif sesuai `papan = kayu`
     *   untuk dicocokkan langsung dengan `tipe = T` saat pengguna menginput panjang papan.
     */
    suspend fun fetchPapanHargaRulesByKayu(kayu: String): List<AppHelpers.PapanHargaRule> {
        val cleanKayu = kayu.trim().ifBlank { "Galaran" }
        val isJati = cleanKayu.equals("Jati", ignoreCase = true)
        val sql = if (isJati) {
            """
            select papan, tipe, jual_subsd1
            from produksi.papan_harga
            where upper(trim(papan)) = upper(trim(?))
              and aktif = 1
            limit 1
            """.trimIndent()
        } else {
            """
            select papan, tipe, jual_subsd1
            from produksi.papan_harga
            where upper(trim(papan)) = upper(trim(?))
              and aktif = 1
            """.trimIndent()
        }
        val remoteRes = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql, listOf(cleanKayu))
        if (remoteRes.isFailure) return emptyList()
        val rows = remoteRes.getOrDefault(emptyList())
        return rows.mapNotNull { row ->
            AppHelpers.parsePapanHargaRuleRow(row, cleanKayu)
        }
    }

    suspend fun fetchAvailableGalaranKayuLogs(): List<GalaranKayuLogOption> =
        fetchAvailableKayuLogsByKayu("Galaran")

    suspend fun saveLocalGalaranPalet(
        paletInput: GalaranPaletEntity,
        itemsInput: List<GalaranItemEntity>
    ): Result<GalaranPaletEntity> {
        if (paletInput.localId > 0L) {
            val existing = galaranDao.getPaletById(paletInput.localId)
            if (existing?.syncStatus == SyncStatus.SYNCED_LOCKED) {
                return Result.failure(
                    IllegalStateException("Palet ${existing.kodePalet} sudah tersinkronisasi dan TERKUNCI PENUH.")
                )
            }
        }

        val nextStatus = if (
            paletInput.kodePalet.isNotBlank() &&
            paletInput.tglPalet.isNotBlank() &&
            itemsInput.isNotEmpty()
        ) {
            SyncStatus.READY_TO_SYNC
        } else {
            SyncStatus.LOCAL_DRAFT
        }

        val grouping = AppHelpers.deriveDateGrouping(paletInput.tglPalet)
        val totalCbm = itemsInput.sumOf { it.cbm }
        val cleanPalet = paletInput.copy(
            hariLabel = paletInput.hariLabel.ifBlank { grouping.hariLabel },
            bulan = paletInput.bulan.ifBlank { grouping.wulanLabel.uppercase() },
            wk = if (paletInput.wk > 0) paletInput.wk else grouping.weekNumber,
            wln = paletInput.wln.ifBlank { paletInput.tglPalet.drop(5).take(2).ifBlank { "01" } },
            jmlPcs = itemsInput.size,
            totalCbm = AppHelpers.roundCbm6(totalCbm),
            syncStatus = nextStatus,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )

        val savedId = if (cleanPalet.localId == 0L) {
            galaranDao.insertPalet(cleanPalet)
        } else {
            galaranDao.updatePalet(cleanPalet)
            galaranDao.deleteUnlockedItemsForPalet(cleanPalet.localId)
            cleanPalet.localId
        }

        val cleanItems = itemsInput.mapIndexed { idx, item ->
            val metrics = if (item.pJadi > 0.0 || item.lJadi > 0.0 || item.tJadi > 0.0) {
                AppHelpers.calculateGalaranMetrics(
                    panjangPapan = if (item.pJadi > 0.0) item.pJadi else item.tValue,
                    la = item.la,
                    lb = item.lb,
                    ta = item.ta,
                    tb = item.tb
                )
            } else {
                null
            }
            item.copy(
                localId = 0L,
                paletLocalId = savedId,
                cbm = AppHelpers.roundCbm6(metrics?.volum ?: item.cbm),
                ukuran = metrics?.ukuran ?: item.ukuran,
                tValue = if (item.tValue > 0.0) item.tValue else (metrics?.tValue ?: item.tValue),
                pJadi = metrics?.pJadi ?: item.pJadi,
                lJadi = metrics?.lJadi ?: item.lJadi,
                tJadi = metrics?.tJadi ?: item.tJadi,
                kayu = "Galaran",
                urutU1 = if (item.urutU1 > 0) item.urutU1 else idx + 1,
                syncStatus = nextStatus
            )
        }
        if (cleanItems.isNotEmpty()) {
            galaranDao.insertItems(cleanItems)
        }
        return Result.success(cleanPalet.copy(localId = savedId))
    }

    suspend fun deleteLocalGalaranPalet(localId: Long): Result<Unit> {
        val existing = galaranDao.getPaletById(localId)
            ?: return Result.failure(IllegalArgumentException("Data palet galaran tidak ditemukan."))
        if (existing.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.failure(
                IllegalStateException("Palet ${existing.kodePalet} TERKUNCI PENUH karena sudah tercatat di server.")
            )
        }
        galaranDao.deleteUnlockedItemsForPalet(localId)
        galaranDao.deleteUnlockedPalet(localId)
        return Result.success(Unit)
    }

    suspend fun syncGalaranPaletToMySql(localId: Long): Result<GalaranPaletEntity> {
        val palet = galaranDao.getPaletById(localId)
            ?: return Result.failure(IllegalArgumentException("Palet galaran tidak ditemukan."))
        if (palet.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(palet)
        }
        val items = galaranDao.getItemsForPalet(localId)
        if (palet.kodePalet.isBlank() || palet.tglPalet.isBlank() || items.isEmpty()) {
            return Result.failure(
                IllegalStateException("Lengkapi Kode Palet, Tanggal Palet, dan minimal 1 item galaran.")
            )
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val paletCols = runCatching { readColumnsFromTable(conn, "produksi", "papan_palet") }
                .getOrDefault(emptyList())
            val hasKayuCol = paletCols.any { it.name.equals("kayu", ignoreCase = true) }

            val insertPaletSql = if (hasKayuCol) {
                """
                insert into produksi.papan_palet(kode, tgl_palet, cbm, admin, kayu)
                values (?, ?, ?, ?, ?)
                """.trimIndent()
            } else {
                """
                insert into produksi.papan_palet(kode, tgl_palet, cbm, admin)
                values (?, ?, ?, ?)
                """.trimIndent()
            }
            val generatedPaletId = conn.prepareStatement(
                insertPaletSql,
                java.sql.Statement.RETURN_GENERATED_KEYS
            ).use { stmt ->
                stmt.setString(1, palet.kodePalet)
                stmt.setString(2, palet.tglPalet)
                stmt.setDouble(3, palet.totalCbm)
                stmt.setString(4, palet.admin)
                if (hasKayuCol) {
                    stmt.setString(5, "Galaran")
                }
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs ->
                    if (rs.next()) rs.getLong(1) else 0L
                }
            }
            if (generatedPaletId <= 0L) {
                throw IllegalStateException("Server tidak mengembalikan ID palet baru.")
            }

            val allItemCols = runCatching { readColumnsFromTable(conn, "produksi", "papan_graji") }
                .getOrDefault(emptyList())
            val itemCols = allItemCols.filter { !it.isGenerated }
            val papanIdColName = findRemoteColumn(allItemCols, "ID", "id")?.name ?: "ID"
            val kodeColMeta = findRemoteColumn(itemCols, "kode")
            val hasIdLogCol = itemCols.isEmpty() || itemCols.any { it.name.equals("id_log", ignoreCase = true) }
            val hasPJadiCol = itemCols.any { it.name.equals("p_jadi", ignoreCase = true) }
            val hasLJadiCol = itemCols.any { it.name.equals("l_jadi", ignoreCase = true) }
            val hasTJadiCol = itemCols.any { it.name.equals("t_jadi", ignoreCase = true) }

            val papatCols = runCatching { readColumnsFromTable(conn, "produksi", "papat") }
                .getOrDefault(emptyList())
            val papatIdColName = findRemoteColumn(papatCols, "ID", "id")?.name ?: "id"
            val papatNomerColName = findRemoteColumn(papatCols, "nomer", "no_urut", "nomor")?.name ?: "nomer"

            fun lookupPapatNomer(detailId: Long): String? {
                if (papatCols.isEmpty() || detailId <= 0L) return null
                return runCatching {
                    conn.prepareStatement(
                        "select ${safeSqlIdent(papatNomerColName)} from produksi.papat where ${safeSqlIdent(papatIdColName)} = ? limit 1"
                    ).use { pStmt ->
                        pStmt.setLong(1, detailId)
                        pStmt.executeQuery().use { rs ->
                            if (rs.next()) rs.getString(1) else null
                        }
                    }
                }.getOrNull()
            }

            val colNames = mutableListOf("id_palet", "kode_papan", "T", "LA", "LB", "TA", "TB", "volum", "harga", "kayu", "id_jual")
            val valPlaceholders = mutableListOf("?", "?", "?", "?", "?", "?", "?", "?", "?", "'Galaran'", "0")
            if (hasIdLogCol) {
                colNames.add("id_log")
                valPlaceholders.add("?")
            }
            if (hasPJadiCol) {
                colNames.add("p_jadi")
                valPlaceholders.add("?")
            }
            if (hasLJadiCol) {
                colNames.add("l_jadi")
                valPlaceholders.add("?")
            }
            if (hasTJadiCol) {
                colNames.add("t_jadi")
                valPlaceholders.add("?")
            }

            val insertItemSql = "insert into produksi.papan_graji(${colNames.joinToString(", ")}) values (${valPlaceholders.joinToString(", ")})"
            val updateKodeSql = if (kodeColMeta != null) {
                "update produksi.papan_graji set ${safeSqlIdent(kodeColMeta.name)} = ? where ${safeSqlIdent(papanIdColName)} = ?"
            } else {
                null
            }
            conn.prepareStatement(insertItemSql, java.sql.Statement.RETURN_GENERATED_KEYS).use { stmt ->
                for (item in items) {
                    val effectiveT = when {
                        item.tValue > 0.0 -> item.tValue
                        item.pJadi > 0.0 -> AppHelpers.calculateGalaranT(item.pJadi)
                        else -> item.tValue
                    }
                    var pIdx = 1
                    stmt.setLong(pIdx++, generatedPaletId)
                    stmt.setString(pIdx++, item.kodePapan)
                    stmt.setDouble(pIdx++, effectiveT)
                    stmt.setDouble(pIdx++, item.la)
                    stmt.setDouble(pIdx++, item.lb)
                    stmt.setDouble(pIdx++, item.ta)
                    stmt.setDouble(pIdx++, item.tb)
                    stmt.setDouble(pIdx++, AppHelpers.roundCbm6(item.cbm))
                    stmt.setDouble(pIdx++, item.hargaRibuan * 1000.0)
                    if (hasIdLogCol) {
                        val logId = item.idLogServer
                        if (logId != null && logId > 0L) {
                            stmt.setLong(pIdx++, logId)
                        } else {
                            stmt.setNull(pIdx++, java.sql.Types.BIGINT)
                        }
                    }
                    if (hasPJadiCol) stmt.setDouble(pIdx++, item.pJadi)
                    if (hasLJadiCol) stmt.setDouble(pIdx++, item.lJadi)
                    if (hasTJadiCol) stmt.setDouble(pIdx++, item.tJadi)
                    stmt.executeUpdate()

                    val generatedItemId = stmt.generatedKeys.use { rs ->
                        if (rs.next()) rs.getLong(1) else 0L
                    }
                    if (updateKodeSql != null && generatedItemId > 0L) {
                        val papatNomer = lookupPapatNomer(generatedItemId)
                        val trimmedKode = papatNomer?.let { AppHelpers.buildKayuLogFcode(it) }.orEmpty()
                        if (trimmedKode.isNotBlank()) {
                            conn.prepareStatement(updateKodeSql).use { uStmt ->
                                uStmt.setString(1, trimmedKode)
                                uStmt.setLong(2, generatedItemId)
                                uStmt.executeUpdate()
                            }
                        }
                    }
                }
            }
            generatedPaletId
        }

        if (txResult.isFailure) {
            val errMsg = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim palet galaran ke server."
            galaranDao.updatePalet(palet.copy(lastSyncError = errMsg))
            return Result.failure(IllegalStateException(errMsg))
        }

        val serverId = txResult.getOrThrow()
        val lockedPalet = palet.copy(
            serverId = serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        val lockedItems = items.map {
            it.copy(
                idPaletServer = serverId,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        galaranDao.replaceSyncedPaletsBatch(listOf(lockedPalet to lockedItems))
        return Result.success(lockedPalet)
    }

    suspend fun syncAllReadyGalaranPalets(): Pair<Int, Int> {
        val pending = galaranDao.getPendingPalets().filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { palet ->
            if (syncGalaranPaletToMySql(palet.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }

    // --- Modul Penerimaan Papan (Basah / Kering / Siap Pakai) ---

    fun observePapanWithItems(
        papanType: PapanSubType,
        tglAwal: String,
        tglAkhir: String
    ): Flow<List<PapanPaletWithItems>> {
        return combine(
            papanDao.observePaletsInRange(papanType.key, tglAwal, tglAkhir),
            papanDao.observeAllItems()
        ) { palets, allItems ->
            val grouped = allItems.groupBy { it.paletLocalId }
            palets.map { palet ->
                val itemsForPalet = grouped[palet.localId].orEmpty().sortedWith(
                    compareBy<PapanItemEntity> { it.kayu }
                        .thenBy { it.urutU1 }
                        .thenBy { it.kodePapan }
                        .thenBy { it.localId }
                )
                PapanPaletWithItems(palet = palet, items = itemsForPalet)
            }
        }
    }

    /**
     * Mengunduh data Penerimaan Papan berdasarkan sub-filter:
     * 1. `PapanSubType.BASAH` -> `id_jual = 0 and id_oven = 0`
     * 2. `PapanSubType.KERING` -> `id_jual = 0 and id_oven > 0 and b.tgl_keluar > curdate()`
     * 3. `PapanSubType.SIAP_PAKAI` -> `id_jual = 0 and id_oven > 0 and b.tgl_keluar < curdate()`
     */
    suspend fun refreshPapanFromServer(
        papanType: PapanSubType,
        tglAwal: String,
        tglAkhir: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val hasDateRange = tglAwal.isNotBlank() && tglAkhir.isNotBlank()
        val sql = when (papanType) {
            PapanSubType.BASAH -> {
                val datePredicate = if (hasDateRange) "and b.tgl_palet between ? and ?" else ""
                """
                select
                    concat(b.kode, '\r', date_format(b.tgl_palet, '%e %M %Y'), '\r', e.jml, 'pcs ', b.cbm, 'm³\r', b.admin) as nama,
                    b.kode,
                    b.tgl_palet,
                    b.tgl_palet as filter_tgl,
                    e.jml,
                    e.cbm as palet_cbm,
                    b.admin,
                    a.ID,
                    a.kode_papan,
                    a.T,
                    a.LA,
                    a.LB,
                    a.TA,
                    a.TB,
                    round(a.harga / 1000) as harga,
                    concat(
                        trim(trailing '.' from trim(trailing '0' from a.p_jadi)),
                        '×',
                        trim(trailing '.' from trim(trailing '0' from a.l_jadi)),
                        '×',
                        trim(trailing '.' from trim(trailing '0' from a.t_jadi))
                    ) as ukuran,
                    round(a.volum, 3) as item_cbm,
                    a.kayu,
                    a.id_palet as id_detail,
                    a.id_oven,
                    upper(c.bulan) as bulan,
                    c.wk,
                    c.wik,
                    lpad(c.bln, 2, '0') as wln,
                    round(replace(a.kode_papan, b.kode, '')) as u1
                from produksi.papan_graji a
                left outer join produksi.papan_palet b on b.ID = a.id_palet
                left outer join produksi.sepekan c on c.tgl = b.tgl_palet
                left outer join (
                    select a.id_palet, round(sum(a.volum), 3) as cbm, count(a.id) as jml
                    from produksi.papan_graji a
                    where a.kayu <> 'galaran'
                    group by a.id_palet
                ) e on e.id_palet = a.id_palet
                where a.kayu <> 'galaran' and a.id_jual = 0 and a.id_oven = 0 $datePredicate
                order by b.tgl_palet desc, b.ID desc, wln desc, c.wk desc, b.kode, u1
                """.trimIndent()
            }

            PapanSubType.KERING -> {
                val datePredicate = if (hasDateRange) "and d.tgl_palet between ? and ?" else ""
                """
                select
                    a.id_oven,
                    a.ID,
                    a.kode_papan,
                    a.T,
                    a.LA,
                    a.LB,
                    a.TA,
                    a.TB,
                    round(a.harga / 1000) as harga,
                    concat(
                        trim(trailing '.' from trim(trailing '0' from a.p_jadi)),
                        '×',
                        trim(trailing '.' from trim(trailing '0' from a.l_jadi)),
                        '×',
                        trim(trailing '.' from trim(trailing '0' from a.t_jadi))
                    ) as ukuran,
                    round(a.volum, 3) as item_cbm,
                    a.kayu,
                    a.id_oven as id_detail,
                    b.tgl_keluar as tgl_palet,
                    d.tgl_palet as filter_tgl,
                    b.nama as kode,
                    upper(c.bulan) as bulan,
                    c.wk,
                    c.wik,
                    lpad(c.bln, 2, '0') as wln,
                    round(replace(a.kode_papan, d.kode, '')) as u1
                from produksi.papan_graji a
                left outer join produksi.papan_oven b on b.ID = a.id_oven
                left outer join produksi.papan_palet d on d.ID = a.id_palet
                left outer join produksi.sepekan c on c.tgl = b.tgl_masuk
                left outer join (
                    select a.id_palet, round(sum(a.volum), 3) as cbm, count(a.id) as jml
                    from produksi.papan_graji a
                    where a.kayu <> 'galaran'
                    group by a.id_palet
                ) e on e.id_palet = a.id_palet
                where a.kayu <> 'galaran' and a.id_jual = 0 and a.id_oven > 0 $datePredicate and b.tgl_keluar > curdate()
                order by b.tgl_keluar desc, b.ID desc, wln desc, c.wk desc, b.nama, u1
                """.trimIndent()
            }

            PapanSubType.SIAP_PAKAI -> {
                val datePredicate = if (hasDateRange) "and d.tgl_palet between ? and ?" else ""
                """
                select
                    concat(d.kode, '\r', date_format(d.tgl_palet, '%e %M %Y'), '\r', e.jml, 'pcs ', d.cbm, 'm³\r', d.admin) as nama,
                    d.kode,
                    d.tgl_palet,
                    d.tgl_palet as filter_tgl,
                    e.jml,
                    e.cbm as palet_cbm,
                    d.admin,
                    a.ID,
                    a.kode_papan,
                    a.T,
                    a.LA,
                    a.LB,
                    a.TA,
                    a.TB,
                    round(a.harga / 1000) as harga,
                    concat(
                        trim(trailing '.' from trim(trailing '0' from a.p_jadi)),
                        '×',
                        trim(trailing '.' from trim(trailing '0' from a.l_jadi)),
                        '×',
                        trim(trailing '.' from trim(trailing '0' from a.t_jadi))
                    ) as ukuran,
                    round(a.volum, 3) as item_cbm,
                    a.kayu,
                    a.id_palet as id_detail,
                    a.id_oven,
                    upper(c.bulan) as bulan,
                    c.wk,
                    c.wik,
                    lpad(c.bln, 2, '0') as wln,
                    round(replace(a.kode_papan, d.kode, '')) as u1
                from produksi.papan_graji a
                left outer join produksi.papan_oven b on b.ID = a.id_oven
                left outer join produksi.papan_palet d on d.ID = a.id_palet
                left outer join produksi.sepekan c on c.tgl = b.tgl_masuk
                left outer join (
                    select a.id_palet, round(sum(a.volum), 3) as cbm, count(a.id) as jml
                    from produksi.papan_graji a
                    where a.kayu <> 'galaran'
                    group by a.id_palet
                ) e on e.id_palet = a.id_palet
                where a.kayu <> 'galaran' and a.id_jual = 0 and a.id_oven > 0 and b.tgl_keluar < curdate() $datePredicate
                order by if(d.tgl_palet = '0000-00-00', 1, 0), d.tgl_palet, b.ID desc, wln desc, c.wk desc, b.nama, u1
                """.trimIndent()
            }
        }

        val params = if (hasDateRange) listOf(tglAwal, tglAkhir) else emptyList()
        val res = DatabaseHelpers.selQry(
            context = context,
            sessionDao = sessionDao,
            databaseName = "produksi",
            sql = sql,
            params = params
        )
        if (res.isFailure) {
            return@withContext Result.failure(
                res.exceptionOrNull() ?: IllegalStateException("Gagal memuat data papan dari server.")
            )
        }

        val rows = res.getOrDefault(emptyList())
        val byDetail = rows.groupBy { it["id_detail"]?.trim()?.toLongOrNull() ?: 0L }
            .filterKeys { it > 0L }

        val now = System.currentTimeMillis()
        val fallbackFilterDate = tglAwal.ifBlank { AppHelpers.todayIsoDate() }

        val entries = byDetail.map { (serverDetailId, detailRows) ->
            val first = detailRows.first()
            val rawFilterTgl = first["filter_tgl"]?.trim().orEmpty()
            val tglFilterClean = if (
                rawFilterTgl.length >= 10 &&
                rawFilterTgl[4] == '-' &&
                rawFilterTgl[7] == '-' &&
                !rawFilterTgl.startsWith("0000")
            ) {
                rawFilterTgl.substring(0, 10)
            } else {
                fallbackFilterDate
            }

            val rawDisplayTgl = first["tgl_palet"]?.trim().orEmpty()
            val tglDisplayClean = if (
                rawDisplayTgl.length >= 10 &&
                rawDisplayTgl[4] == '-' &&
                rawDisplayTgl[7] == '-' &&
                !rawDisplayTgl.startsWith("0000")
            ) {
                rawDisplayTgl.substring(0, 10)
            } else {
                tglFilterClean
            }

            val derived = AppHelpers.deriveDateGrouping(tglDisplayClean)
            val fallbackPrefix = when (papanType) {
                PapanSubType.KERING -> "OVN"
                else -> "PPN"
            }
            val kode = first["kode"]?.trim().orEmpty().ifBlank { "$fallbackPrefix-$serverDetailId" }
            val jml = first["jml"]?.trim()?.toDoubleOrNull()?.toInt() ?: detailRows.size
            val totalCbm = first["palet_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull()
                ?: detailRows.sumOf { it["item_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0 }
            val bulanText = first["bulan"]?.trim().orEmpty().ifBlank { derived.wulanLabel.uppercase() }
            val wkVal = first["wk"]?.trim()?.toIntOrNull() ?: derived.weekNumber
            val wikVal = first["wik"]?.trim().orEmpty()
            val wlnVal = first["wln"]?.trim().orEmpty().ifBlank { tglDisplayClean.drop(5).take(2).ifBlank { "01" } }
            val adminLabel = first["admin"]?.trim().orEmpty().ifBlank {
                if (papanType == PapanSubType.KERING) "Oven Kiln" else "-"
            }

            val paletEntity = PapanPaletEntity(
                localId = 0L,
                serverId = serverDetailId,
                papanType = papanType.key,
                kode = kode,
                tglFilter = tglFilterClean,
                tglDisplay = tglDisplayClean,
                namaDisplay = first["nama"]?.trim().orEmpty(),
                bulan = bulanText,
                wk = wkVal,
                wik = wikVal,
                wln = wlnVal,
                hariLabel = derived.hariLabel,
                admin = adminLabel,
                jmlPcs = jml,
                totalCbm = (totalCbm * 1000.0).toLong() / 1000.0,
                syncStatus = SyncStatus.SYNCED_LOCKED,
                lastSyncError = null,
                updatedAtMs = now
            )

            val itemEntities = detailRows.mapIndexed { idx, r ->
                val rawU1 = r["u1"]?.trim()?.replace(",", ".")?.toDoubleOrNull()?.toInt() ?: (idx + 1)
                PapanItemEntity(
                    serverId = r["ID"]?.trim()?.toLongOrNull(),
                    paletLocalId = 0L,
                    idDetailServer = serverDetailId,
                    idOvenServer = r["id_oven"]?.trim()?.toLongOrNull(),
                    kodePapan = r["kode_papan"]?.trim().orEmpty().ifBlank { "$kode-${idx + 1}" },
                    tValue = r["T"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    la = r["LA"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    lb = r["LB"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    ta = r["TA"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    tb = r["TB"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    hargaRibuan = r["harga"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    ukuran = r["ukuran"]?.trim().orEmpty().ifBlank { "-" },
                    cbm = r["item_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    kayu = r["kayu"]?.trim().orEmpty().ifBlank { "Papan" },
                    urutU1 = rawU1,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            }
            paletEntity to itemEntities
        }

        papanDao.replaceSyncedPaletsInRange(
            papanType = papanType.key,
            tglAwal = tglAwal,
            tglAkhir = tglAkhir,
            entries = entries
        )
        return@withContext Result.success(entries.size)
    }

    suspend fun saveLocalPapanPalet(
        paletInput: PapanPaletEntity,
        itemsInput: List<PapanItemEntity>
    ): Result<PapanPaletEntity> {
        if (paletInput.localId > 0L) {
            val existing = papanDao.getPaletById(paletInput.localId)
            if (existing?.syncStatus == SyncStatus.SYNCED_LOCKED) {
                return Result.failure(
                    IllegalStateException("Palet ${existing.kode} sudah tersinkronisasi dan TERKUNCI PENUH.")
                )
            }
        }

        val nextStatus = if (
            paletInput.kode.isNotBlank() &&
            paletInput.tglDisplay.isNotBlank() &&
            itemsInput.isNotEmpty()
        ) {
            SyncStatus.READY_TO_SYNC
        } else {
            SyncStatus.LOCAL_DRAFT
        }

        val grouping = AppHelpers.deriveDateGrouping(paletInput.tglDisplay)
        val totalCbm = itemsInput.sumOf { it.cbm }
        val cleanPalet = paletInput.copy(
            tglFilter = paletInput.tglFilter.ifBlank { paletInput.tglDisplay },
            hariLabel = paletInput.hariLabel.ifBlank { grouping.hariLabel },
            bulan = paletInput.bulan.ifBlank { grouping.wulanLabel.uppercase() },
            wk = if (paletInput.wk > 0) paletInput.wk else grouping.weekNumber,
            wln = paletInput.wln.ifBlank { paletInput.tglDisplay.drop(5).take(2).ifBlank { "01" } },
            jmlPcs = itemsInput.size,
            totalCbm = AppHelpers.roundCbm6(totalCbm),
            syncStatus = nextStatus,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )

        val savedId = if (cleanPalet.localId == 0L) {
            papanDao.insertPalet(cleanPalet)
        } else {
            papanDao.updatePalet(cleanPalet)
            papanDao.deleteUnlockedItemsForPalet(cleanPalet.localId)
            cleanPalet.localId
        }

        val cleanItems = itemsInput.mapIndexed { idx, item ->
            item.copy(
                localId = 0L,
                paletLocalId = savedId,
                urutU1 = if (item.urutU1 > 0) item.urutU1 else idx + 1,
                syncStatus = nextStatus
            )
        }
        if (cleanItems.isNotEmpty()) {
            papanDao.insertItems(cleanItems)
        }
        return Result.success(cleanPalet.copy(localId = savedId))
    }

    suspend fun deleteLocalPapanPalet(localId: Long): Result<Unit> {
        val existing = papanDao.getPaletById(localId)
            ?: return Result.failure(IllegalArgumentException("Data palet papan tidak ditemukan."))
        if (existing.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.failure(
                IllegalStateException("Palet ${existing.kode} TERKUNCI PENUH karena sudah tercatat di server.")
            )
        }
        papanDao.deleteUnlockedItemsForPalet(localId)
        papanDao.deleteUnlockedPalet(localId)
        return Result.success(Unit)
    }

    suspend fun syncPapanPaletToMySql(localId: Long): Result<PapanPaletEntity> {
        val palet = papanDao.getPaletById(localId)
            ?: return Result.failure(IllegalArgumentException("Palet papan tidak ditemukan."))
        if (palet.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(palet)
        }
        val items = papanDao.getItemsForPalet(localId)
        if (palet.kode.isBlank() || palet.tglDisplay.isBlank() || items.isEmpty()) {
            return Result.failure(
                IllegalStateException("Lengkapi Kode Palet, Tanggal, dan minimal 1 item papan.")
            )
        }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val insertPaletSql = """
                insert into produksi.papan_palet(kode, tgl_palet, cbm, admin)
                values (?, ?, ?, ?)
            """.trimIndent()
            val generatedPaletId = conn.prepareStatement(
                insertPaletSql,
                java.sql.Statement.RETURN_GENERATED_KEYS
            ).use { stmt ->
                stmt.setString(1, palet.kode)
                stmt.setString(2, palet.tglDisplay)
                stmt.setDouble(3, palet.totalCbm)
                stmt.setString(4, palet.admin)
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs ->
                    if (rs.next()) rs.getLong(1) else 0L
                }
            }
            if (generatedPaletId <= 0L) {
                throw IllegalStateException("Server tidak mengembalikan ID palet baru.")
            }

            val insertItemSql = """
                insert into produksi.papan_graji(id_palet, kode_papan, T, LA, LB, TA, TB, volum, harga, kayu, id_jual, id_oven)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 0)
            """.trimIndent()
            conn.prepareStatement(insertItemSql).use { stmt ->
                for (item in items) {
                    stmt.setLong(1, generatedPaletId)
                    stmt.setString(2, item.kodePapan)
                    stmt.setDouble(3, item.tValue)
                    stmt.setDouble(4, item.la)
                    stmt.setDouble(5, item.lb)
                    stmt.setDouble(6, item.ta)
                    stmt.setDouble(7, item.tb)
                    stmt.setDouble(8, item.cbm)
                    stmt.setDouble(9, item.hargaRibuan * 1000.0)
                    stmt.setString(10, item.kayu.ifBlank { "Bayur" })
                    stmt.addBatch()
                }
                stmt.executeBatch()
            }
            generatedPaletId
        }

        if (txResult.isFailure) {
            val errMsg = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim palet papan ke server."
            papanDao.updatePalet(palet.copy(lastSyncError = errMsg))
            return Result.failure(IllegalStateException(errMsg))
        }

        val serverId = txResult.getOrThrow()
        val lockedPalet = palet.copy(
            serverId = serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        papanDao.updatePalet(lockedPalet)
        val lockedItems = items.map {
            it.copy(
                idDetailServer = serverId,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        papanDao.insertItems(lockedItems)
        return Result.success(lockedPalet)
    }

    /**
     * Mengirim palet Papan Basah dari `InputPapanScreen` ke MySQL (`produksi.papan_palet` + `produksi.papan_graji`)
     * dengan dukungan `id_log`, `p_jadi`, `l_jadi`, `t_jadi`, `T` (Galaran: `floor10(p_jadi)`; selain Galaran: dari `t_jadi`), jenis `kayu` dinamis,
     * serta `kode` dari `produksi.papat.nomer` (tanpa leading zero), serupa alur Galaran.
     */
    suspend fun syncPapanBasahPaletToMySql(
        localId: Long,
        selectedKayu: String,
        fullItems: List<GalaranItemEntity>
    ): Result<PapanPaletEntity> {
        val palet = papanDao.getPaletById(localId)
            ?: return Result.failure(IllegalArgumentException("Palet papan tidak ditemukan."))
        if (palet.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(palet)
        }
        val dbItems = papanDao.getItemsForPalet(localId)
        val effectiveItems = fullItems.ifEmpty {
            dbItems.map { item ->
                GalaranItemEntity(
                    localId = item.localId,
                    serverId = item.serverId,
                    paletLocalId = item.paletLocalId,
                    idPaletServer = item.idDetailServer,
                    kodePapan = item.kodePapan,
                    tValue = item.tValue,
                    pJadi = item.tValue,
                    la = item.la,
                    lb = item.lb,
                    ta = item.ta,
                    tb = item.tb,
                    hargaRibuan = item.hargaRibuan,
                    ukuran = item.ukuran,
                    cbm = item.cbm,
                    kayu = item.kayu.ifBlank { selectedKayu },
                    urutU1 = item.urutU1,
                    syncStatus = item.syncStatus
                )
            }
        }
        if (palet.kode.isBlank() || palet.tglDisplay.isBlank() || effectiveItems.isEmpty()) {
            return Result.failure(
                IllegalStateException("Lengkapi Kode Palet, Tanggal Palet, dan minimal 1 item papan.")
            )
        }

        val effectiveKayu = selectedKayu.trim().ifBlank { "Bayur" }
        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val paletCols = runCatching { readColumnsFromTable(conn, "produksi", "papan_palet") }
                .getOrDefault(emptyList())
            val hasKayuCol = paletCols.any { it.name.equals("kayu", ignoreCase = true) }

            val insertPaletSql = if (hasKayuCol) {
                """
                insert into produksi.papan_palet(kode, tgl_palet, cbm, admin, kayu)
                values (?, ?, ?, ?, ?)
                """.trimIndent()
            } else {
                """
                insert into produksi.papan_palet(kode, tgl_palet, cbm, admin)
                values (?, ?, ?, ?)
                """.trimIndent()
            }
            val generatedPaletId = conn.prepareStatement(
                insertPaletSql,
                java.sql.Statement.RETURN_GENERATED_KEYS
            ).use { stmt ->
                stmt.setString(1, palet.kode)
                stmt.setString(2, palet.tglDisplay)
                stmt.setDouble(3, palet.totalCbm)
                stmt.setString(4, palet.admin)
                if (hasKayuCol) {
                    stmt.setString(5, effectiveKayu)
                }
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs ->
                    if (rs.next()) rs.getLong(1) else 0L
                }
            }
            if (generatedPaletId <= 0L) {
                throw IllegalStateException("Server tidak mengembalikan ID palet baru.")
            }

            val allItemCols = runCatching { readColumnsFromTable(conn, "produksi", "papan_graji") }
                .getOrDefault(emptyList())
            val itemCols = allItemCols.filter { !it.isGenerated }
            val papanIdColName = findRemoteColumn(allItemCols, "ID", "id")?.name ?: "ID"
            val kodeColMeta = findRemoteColumn(itemCols, "kode")
            val hasIdLogCol = itemCols.isEmpty() || itemCols.any { it.name.equals("id_log", ignoreCase = true) }
            val hasPJadiCol = itemCols.any { it.name.equals("p_jadi", ignoreCase = true) }
            val hasLJadiCol = itemCols.any { it.name.equals("l_jadi", ignoreCase = true) }
            val hasTJadiCol = itemCols.any { it.name.equals("t_jadi", ignoreCase = true) }

            val papatCols = runCatching { readColumnsFromTable(conn, "produksi", "papat") }
                .getOrDefault(emptyList())
            val papatIdColName = findRemoteColumn(papatCols, "ID", "id")?.name ?: "id"
            val papatNomerColName = findRemoteColumn(papatCols, "nomer", "no_urut", "nomor")?.name ?: "nomer"

            fun lookupPapatNomer(detailId: Long): String? {
                if (papatCols.isEmpty() || detailId <= 0L) return null
                return runCatching {
                    conn.prepareStatement(
                        "select ${safeSqlIdent(papatNomerColName)} from produksi.papat where ${safeSqlIdent(papatIdColName)} = ? limit 1"
                    ).use { pStmt ->
                        pStmt.setLong(1, detailId)
                        pStmt.executeQuery().use { rs ->
                            if (rs.next()) rs.getString(1) else null
                        }
                    }
                }.getOrNull()
            }

            val colNames = mutableListOf("id_palet", "kode_papan", "T", "LA", "LB", "TA", "TB", "volum", "harga", "kayu", "id_jual", "id_oven")
            val valPlaceholders = mutableListOf("?", "?", "?", "?", "?", "?", "?", "?", "?", "?", "0", "0")
            if (hasIdLogCol) {
                colNames.add("id_log")
                valPlaceholders.add("?")
            }
            if (hasPJadiCol) {
                colNames.add("p_jadi")
                valPlaceholders.add("?")
            }
            if (hasLJadiCol) {
                colNames.add("l_jadi")
                valPlaceholders.add("?")
            }
            if (hasTJadiCol) {
                colNames.add("t_jadi")
                valPlaceholders.add("?")
            }

            val insertItemSql = "insert into produksi.papan_graji(${colNames.joinToString(", ")}) values (${valPlaceholders.joinToString(", ")})"
            val updateKodeSql = if (kodeColMeta != null) {
                "update produksi.papan_graji set ${safeSqlIdent(kodeColMeta.name)} = ? where ${safeSqlIdent(papanIdColName)} = ?"
            } else {
                null
            }
            conn.prepareStatement(insertItemSql, java.sql.Statement.RETURN_GENERATED_KEYS).use { stmt ->
                for (item in effectiveItems) {
                    val itemKayu = item.kayu.ifBlank { effectiveKayu }
                    val itemTJadi = if (item.tJadi > 0.0) item.tJadi else (item.ta + item.tb) / 2.0
                    val effectiveT = when {
                        itemKayu.equals("Galaran", ignoreCase = true) && item.pJadi > 0.0 ->
                            AppHelpers.calculateGalaranT(item.pJadi)
                        item.tValue > 0.0 -> item.tValue
                        else -> AppHelpers.calculatePapanT(
                            kayu = itemKayu,
                            panjangPapan = item.pJadi,
                            tJadi = itemTJadi
                        )
                    }
                    var pIdx = 1
                    stmt.setLong(pIdx++, generatedPaletId)
                    stmt.setString(pIdx++, item.kodePapan)
                    stmt.setDouble(pIdx++, effectiveT)
                    stmt.setDouble(pIdx++, item.la)
                    stmt.setDouble(pIdx++, item.lb)
                    stmt.setDouble(pIdx++, item.ta)
                    stmt.setDouble(pIdx++, item.tb)
                    stmt.setDouble(pIdx++, AppHelpers.roundCbm6(item.cbm))
                    stmt.setDouble(pIdx++, item.hargaRibuan * 1000.0)
                    stmt.setString(pIdx++, item.kayu.ifBlank { effectiveKayu })
                    if (hasIdLogCol) {
                        val logId = item.idLogServer
                        if (logId != null && logId > 0L) {
                            stmt.setLong(pIdx++, logId)
                        } else {
                            stmt.setNull(pIdx++, java.sql.Types.BIGINT)
                        }
                    }
                    if (hasPJadiCol) stmt.setDouble(pIdx++, item.pJadi)
                    if (hasLJadiCol) stmt.setDouble(pIdx++, item.lJadi)
                    if (hasTJadiCol) stmt.setDouble(pIdx++, item.tJadi)
                    stmt.executeUpdate()

                    val generatedItemId = stmt.generatedKeys.use { rs ->
                        if (rs.next()) rs.getLong(1) else 0L
                    }
                    if (updateKodeSql != null && generatedItemId > 0L) {
                        val papatNomer = lookupPapatNomer(generatedItemId)
                        val trimmedKode = papatNomer?.let { AppHelpers.buildKayuLogFcode(it) }.orEmpty()
                        if (trimmedKode.isNotBlank()) {
                            conn.prepareStatement(updateKodeSql).use { uStmt ->
                                uStmt.setString(1, trimmedKode)
                                uStmt.setLong(2, generatedItemId)
                                uStmt.executeUpdate()
                            }
                        }
                    }
                }
            }
            generatedPaletId
        }

        if (txResult.isFailure) {
            val errMsg = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim palet papan ke server."
            papanDao.updatePalet(palet.copy(lastSyncError = errMsg))
            return Result.failure(IllegalStateException(errMsg))
        }

        val serverId = txResult.getOrThrow()
        val lockedPalet = palet.copy(
            serverId = serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        papanDao.updatePalet(lockedPalet)
        val lockedItems = dbItems.map {
            it.copy(
                idDetailServer = serverId,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        papanDao.insertItems(lockedItems)
        return Result.success(lockedPalet)
    }

    suspend fun syncAllReadyPapanPalets(papanType: PapanSubType): Pair<Int, Int> {
        val pending = papanDao.getPendingPalets(papanType.key).filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { palet ->
            if (syncPapanPaletToMySql(palet.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }

    // --- Oven Kayu (`produksi.papan_oven` + `produksi.papan_graji`) ---

    fun observeOvenWithDetails(
        tglAwal: String,
        tglAkhir: String
    ): Flow<List<OvenWithDetails>> {
        val dao = ovenDao ?: return kotlinx.coroutines.flow.flowOf(emptyList())
        return combine(
            dao.observeMastersInRange(tglAwal, tglAkhir),
            dao.observeAllDetails()
        ) { masters, allDetails ->
            val grouped = allDetails.groupBy { it.ovenLocalId }
            masters.map { master ->
                OvenWithDetails(
                    master = master,
                    details = grouped[master.localId].orEmpty()
                )
            }
        }
    }

    suspend fun refreshOvenFromServer(
        tglAwal: String,
        tglAkhir: String
    ): Result<Int> = withContext(Dispatchers.IO) {
        val dao = ovenDao ?: return@withContext Result.success(0)
        val rangeStart = tglAwal.ifBlank { "1900-01-01" }
        val rangeEnd = tglAkhir.ifBlank { "2099-12-31" }

        val masterSql = """
            select a.*
            from(
            select a.*
            from (
             select a.id_oven,b.tgl_masuk tgl,concat(c.hari,", ",date_format(b.tgl_masuk,"%e/%c\r %Y Week "),c.wik) hari
                  ,b.nama nota 
                  ,e.admin
                  ,concat("OVEN ",b.nama," ",e.admin) ket 
                  ,concat("OVEN",lpad(b.ID,10,"0")) u_nota
                  ,concat("⬇️ Kode Palet "
                    ,e.kode," ",trim(trailing "." from trim(trailing "0" from e.jml)),
                    "Pcs ",(e.cbm)," m3" ) detail_nota 
                  ,a.T u_item,e.jml,e.cbm
                  ,concat(a.ID,a.kayu) AKey
                  ,convert(4,unsigned) tbsh
                  ,sum(ifnull(a.harga,0)) hargatotal
                from produksi.papan_graji a 
                  left outer join produksi.papan_oven b on b.ID=a.id_oven 
                  left outer join produksi.papan_palet e on e.ID=a.id_palet
                  left outer join produksi.sepekan c on c.tgl=b.tgl_masuk 
                where b.tgl_masuk between ? and ?
                group by a.id_oven
                order by c.tgl desc,u_nota desc,u_item) a
                ) a
            order by a.tgl desc,a.u_nota desc,a.u_item
        """.trimIndent()

        val detailSql = """
            select a.*
            from (
             select a.id_oven,b.tgl_masuk tgl,concat(c.hari,", ",date_format(b.tgl_masuk,"%e/%c\r %Y Week "),c.wik) hari
                  ,b.nama nota 
                  ,e.admin
                  ,concat("⬇️ Kode Palet "
                    ,e.kode," ",trim(trailing "." from trim(trailing "0" from e.jml)),
                    "Pcs ",(e.cbm)," m3" ) detail_nota 
                  ,a.T u_item
                  ,concat(a.ID,a.kayu) AKey
                  ,convert(4,unsigned) tbsh
                  ,a.id_palet,a.kode,a.kode_papan,a.T,a.LA,a.LB,a.TA,a.TB,a.volum,a.sttp,a.kayu,a.harga
                  ,concat(trim(trailing "." from trim(trailing "0" from a.p_jadi)),"×",trim(trailing "." from trim(trailing "0" from a.l_jadi)),"×",trim(trailing "." from trim(trailing "0" from a.t_jadi))) ukuran
                from produksi.papan_graji a 
                  left outer join produksi.papan_oven b on b.ID=a.id_oven 
                  left outer join produksi.papan_palet e on e.ID=a.id_palet
                  left outer join produksi.sepekan c on c.tgl=b.tgl_masuk 
                where b.tgl_masuk between ? and ?
                order by a.id_oven,a.id_palet,c.tgl desc,u_item) a
        """.trimIndent()

        val openRes = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = openRes.connection
            ?: return@withContext Result.failure(
                IllegalStateException(openRes.errorMessage ?: "Offline")
            )

        val fetchedPair = try {
            conn.use { c ->
                fun readRows(sql: String): List<Map<String, String>> {
                    val rows = mutableListOf<Map<String, String>>()
                    c.prepareStatement(sql).use { stmt ->
                        DatabaseHelpers.bindParameters(stmt, listOf(rangeStart, rangeEnd))
                        stmt.executeQuery().use { rs ->
                            val meta = rs.metaData
                            val colCount = meta.columnCount
                            while (rs.next()) {
                                val row = LinkedHashMap<String, String>(colCount)
                                for (i in 1..colCount) {
                                    val label = meta.getColumnLabel(i)
                                    row[label] = runCatching { rs.getString(i) ?: "" }.getOrDefault("")
                                }
                                rows.add(row)
                            }
                        }
                    }
                    return rows
                }
                readRows(masterSql) to readRows(detailSql)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            return@withContext Result.failure(e)
        }

        val (masterRows, detailRows) = fetchedPair
        val detailsByOvenId = detailRows.groupBy { it["id_oven"]?.trim()?.toLongOrNull() ?: 0L }
        val now = System.currentTimeMillis()
        val fallbackDate = tglAwal.ifBlank { AppHelpers.todayIsoDate() }
        val weekRegex = Regex("Week\\s*(\\d+)", RegexOption.IGNORE_CASE)

        val entries = masterRows.mapNotNull { mr ->
            val idOven = mr["id_oven"]?.trim()?.toLongOrNull() ?: return@mapNotNull null
            val rawTgl = mr["tgl"]?.trim().orEmpty()
            val cleanTgl = if (
                rawTgl.length >= 10 &&
                rawTgl[4] == '-' &&
                rawTgl[7] == '-' &&
                !rawTgl.startsWith("0000")
            ) {
                rawTgl.substring(0, 10)
            } else {
                fallbackDate
            }

            val derived = AppHelpers.deriveDateGrouping(cleanTgl)
            val hariRaw = mr["hari"]?.trim().orEmpty()
            val weekNum = weekRegex.find(hariRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: derived.weekNumber
            val hariLabel = hariRaw
                .replace('\r', ' ')
                .replace('\n', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
                .ifBlank { derived.hariLabel }

            val masterEntity = OvenMasterEntity(
                localId = 0L,
                idOven = idOven,
                tgl = cleanTgl,
                hariRaw = hariRaw,
                hariLabel = hariLabel,
                weekNumber = weekNum,
                nota = mr["nota"]?.trim().orEmpty().ifBlank { "OVEN-$idOven" },
                admin = mr["admin"]?.trim().orEmpty(),
                ket = mr["ket"]?.trim().orEmpty(),
                uNota = mr["u_nota"]?.trim().orEmpty().ifBlank {
                    "OVEN" + idOven.toString().padStart(10, '0')
                },
                detailNota = mr["detail_nota"]?.trim().orEmpty(),
                uItem = parseRemoteNumber(mr["u_item"]) ?: 0.0,
                jml = parseRemoteNumber(mr["jml"]) ?: 0.0,
                cbm = parseRemoteNumber(mr["cbm"]) ?: 0.0,
                aKey = mr["AKey"]?.trim().orEmpty(),
                tbsh = mr["tbsh"]?.trim()?.toIntOrNull() ?: 4,
                hargaTotal = parseRemoteNumber(mr["hargatotal"]) ?: 0.0,
                updatedAtMs = now
            )

            val childEntities = detailsByOvenId[idOven].orEmpty().map { dr ->
                OvenDetailEntity(
                    localId = 0L,
                    ovenLocalId = 0L,
                    idOven = idOven,
                    idPalet = dr["id_palet"]?.trim()?.toLongOrNull() ?: 0L,
                    kode = dr["kode"]?.trim().orEmpty(),
                    kodePapan = dr["kode_papan"]?.trim().orEmpty(),
                    detailNota = dr["detail_nota"]?.trim().orEmpty(),
                    aKey = dr["AKey"]?.trim().orEmpty(),
                    tValue = parseRemoteNumber(dr["T"]) ?: 0.0,
                    la = parseRemoteNumber(dr["LA"]) ?: 0.0,
                    lb = parseRemoteNumber(dr["LB"]) ?: 0.0,
                    ta = parseRemoteNumber(dr["TA"]) ?: 0.0,
                    tb = parseRemoteNumber(dr["TB"]) ?: 0.0,
                    volum = parseRemoteNumber(dr["volum"]) ?: 0.0,
                    sttp = dr["sttp"]?.trim().orEmpty(),
                    kayu = dr["kayu"]?.trim().orEmpty().ifBlank { "Papan" },
                    harga = parseRemoteNumber(dr["harga"]) ?: 0.0,
                    ukuran = dr["ukuran"]?.trim().orEmpty().ifBlank { "-" }
                )
            }

            masterEntity to childEntities
        }

        dao.replaceInRange(tglAwal, tglAkhir, entries)
        return@withContext Result.success(entries.size)
    }

    // --- Pembersihan Cache & Sinkronisasi Ulang Saat Pergantian Koneksi Server ---

    data class ServerSwitchResyncSummary(
        val activePeriod: SepekanPeriodEntity?,
        val periodsCount: Int,
        val suppliersCount: Int,
        val timberNotaCount: Int,
        val errors: List<String> = emptyList()
    )

    /**
     * Menghapus seluruh cache tabel server (`SYNCED_LOCKED`, `sepekan_periods`, `suppliers`,
     * `mdf_tebal`, `oven_master`, `oven_detail`) dan cache penemuan skema tabel dinamis
     * di memori agar data server sebelumnya tidak tercampur atau menumpuk dengan server baru.
     * Draf lokal (`LOCAL_DRAFT` / `READY_TO_SYNC`) dan pengaturan koneksi tetap dipertahankan.
     */
    suspend fun clearCachedServerData(database: AppDatabase? = null) = withContext(Dispatchers.IO) {
        discoveredPenerimaanTableCache.clear()
        discoveredPenerimaanDetailTableCache.clear()
        discoveredPenjualanTableCache.clear()

        if (database != null) {
            database.clearServerCachedData()
        } else {
            timberDao.deleteAllSyncedLogs()
            timberDao.deleteAllSyncedNotas()
            timberDao.deleteAllKayuHarga()
            timberDao.deleteAllKayuCbm()
            penerimaanDao.deleteAllSyncedDetails()
            penerimaanDao.deleteAllSyncedPenerimaan()
            penjualanDao.deleteAllSyncedKayuLogDetails()
            penjualanDao.deleteAllSyncedPenjualan()
            galaranDao.deleteAllSyncedItems()
            galaranDao.deleteAllSyncedPalets()
            papanDao.deleteAllSyncedItems()
            papanDao.deleteAllSyncedPalets()
            ovenDao?.deleteAllDetails()
            ovenDao?.deleteAllMasters()
            mdfTebalDao?.deleteAll()
            supplierDao.clearSuppliers()
            supplierDao.clearPeriods()
        }
    }

    /**
     * Membersihkan seluruh cache database lokal dari server sebelumnya lalu mengunduh ulang
     * seluruh data referensi & periode aktif dari server yang baru terhubung.
     */
    suspend fun resyncAllForActiveServer(
        database: AppDatabase? = null,
        preferredWulan: String? = null
    ): ServerSwitchResyncSummary = withContext(Dispatchers.IO) {
        clearCachedServerData(database)

        val errors = mutableListOf<String>()
        val periodsRes = refreshSepekanPeriods()
        val periods = periodsRes.getOrDefault(emptyList())
        if (periodsRes.isFailure) {
            periodsRes.exceptionOrNull()?.message?.let(errors::add)
        }

        val activePeriod = periods.firstOrNull {
            !preferredWulan.isNullOrBlank() && it.wulan.equals(preferredWulan, ignoreCase = true)
        } ?: periods.firstOrNull()

        val suppliersRes = refreshSuppliers()
        if (suppliersRes.isFailure) {
            suppliersRes.exceptionOrNull()?.message?.let(errors::add)
        }
        val mdfRes = refreshMdfTebalCatalog()
        if (mdfRes.isFailure) {
            mdfRes.exceptionOrNull()?.message?.let(errors::add)
        }
        runCatching { refreshKayuHargaFromServer() }
        runCatching { refreshKayuCbmFromServer() }

        var timberCount = 0
        if (activePeriod != null) {
            val tglAwal = activePeriod.tglAwal
            val tglAkhir = activePeriod.tglAkhir

            val timberRes = refreshTimberListFromServer(tglAwal, tglAkhir, null)
            timberCount = timberRes.getOrDefault(0)
            if (timberRes.isFailure) {
                timberRes.exceptionOrNull()?.message?.let(errors::add)
            }

            runCatching { refreshGalaranFromServer(tglAwal, tglAkhir) }
            runCatching { refreshPapanFromServer(PapanSubType.BASAH, tglAwal, tglAkhir) }
            runCatching { refreshPapanFromServer(PapanSubType.KERING, tglAwal, tglAkhir) }
            runCatching { refreshPapanFromServer(PapanSubType.SIAP_PAKAI, tglAwal, tglAkhir) }
            runCatching { refreshOvenFromServer(tglAwal, tglAkhir) }
            runCatching { refreshPenerimaanFromServer(PenerimaanJenis.MDF_MASUK.key, tglAwal, tglAkhir) }
            runCatching { refreshPenerimaanFromServer(PenerimaanJenis.REBUSAN.key, tglAwal, tglAkhir) }
            runCatching { refreshPenjualanFromServer(PenjualanJenis.KAYU.key, tglAwal, tglAkhir) }
            runCatching { refreshPenjualanFromServer(PenjualanJenis.PAPAN.key, tglAwal, tglAkhir) }
            runCatching { refreshPenjualanFromServer(PenjualanJenis.MDF.key, tglAwal, tglAkhir) }
        }

        ServerSwitchResyncSummary(
            activePeriod = activePeriod,
            periodsCount = periods.size,
            suppliersCount = suppliersRes.getOrDefault(emptyList()).size,
            timberNotaCount = timberCount,
            errors = errors
        )
    }
}
