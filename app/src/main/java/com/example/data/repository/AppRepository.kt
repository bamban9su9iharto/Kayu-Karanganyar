package com.example.data.repository

import android.content.Context
import com.example.data.local.GalaranDao
import com.example.data.local.GalaranItemEntity
import com.example.data.local.GalaranPaletEntity
import com.example.data.local.KayuLogEntity
import com.example.data.local.KayuMasukEntity
import com.example.data.local.ModuleNoteDao
import com.example.data.local.ModuleNoteEntity
import com.example.data.local.PapanDao
import com.example.data.local.PapanItemEntity
import com.example.data.local.PapanPaletEntity
import com.example.data.local.PapanSubType
import com.example.data.local.SepekanPeriodEntity
import com.example.data.local.SessionDao
import com.example.data.local.SupplierDao
import com.example.data.local.SupplierEntity
import com.example.data.local.SyncStatus
import com.example.data.local.TimberDao
import com.example.helpers.AppHelpers
import com.example.helpers.DatabaseHelpers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.withContext

/**
 * Model gabungan satu Nota Penerimaan beserta daftar detail kayu log-nya untuk UI & HAS-Grid.
 */
data class NotaWithLogs(
    val nota: KayuMasukEntity,
    val logs: List<KayuLogEntity>
)

/**
 * Model gabungan satu Palet Penerimaan Galaran beserta daftar detail papan galaran (`produksi.papan_graji`)
 * untuk tampilan HAS-Grid setara Penerimaan Kayu.
 */
data class GalaranPaletWithItems(
    val palet: GalaranPaletEntity,
    val items: List<GalaranItemEntity>
)

/**
 * Model gabungan satu Palet/Oven Penerimaan Papan beserta daftar detail papan (`produksi.papan_graji`)
 * untuk tampilan HAS-Grid dengan filter Papan Basah, Papan Kering, dan Papan Siap Pakai.
 */
data class PapanPaletWithItems(
    val palet: PapanPaletEntity,
    val items: List<PapanItemEntity>
)

/**
 * Repository utama operasional Kayu Karanganyar:
 * - Mengelola cache lokal SQLite (Room) agar stabil saat koneksi terputus
 * - Melakukan Smart Sync ke MySQL (LAN 192.168.0.1:3306 / WAN 210.87.88.182:12321 + Knocking)
 * - Menegakkan aturan penguncian nota (`SYNCED_LOCKED`) setelah berhasil sync online
 */
class TimberRepository(
    private val context: Context,
    private val sessionDao: SessionDao,
    private val supplierDao: SupplierDao,
    private val timberDao: TimberDao,
    private val moduleNoteDao: ModuleNoteDao,
    private val galaranDao: GalaranDao,
    private val papanDao: PapanDao
) {
    val periodsFlow: Flow<List<SepekanPeriodEntity>> = supplierDao.observePeriods()
    val suppliersFlow: Flow<List<SupplierEntity>> = supplierDao.observeAllSuppliers()

    fun observeNotasWithLogs(tglAwal: String, tglAkhir: String): Flow<List<NotaWithLogs>> {
        return combine(
            timberDao.observeNotasInRange(tglAwal, tglAkhir),
            timberDao.observeAllLogs()
        ) { notas, allLogs ->
            val grouped = allLogs.groupBy { it.notaLocalId }
            notas.map { nota ->
                val logsForNota = grouped[nota.localId].orEmpty().sortedWith(
                    compareBy<KayuLogEntity> { it.kayu }
                        .thenBy { if (it.tipeLog == "A10") 1 else 0 }
                        .thenBy { it.tipeLog }
                        .thenBy { it.localId }
                )
                NotaWithLogs(nota = nota, logs = logsForNota)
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
                supplierDao.upsertPeriods(mapped)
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
     * Memuat daftar supplier terurut berdasarkan frekuensi pengiriman 1 tahun terakhir
     * dan menyimpannya ke SQLite untuk dukungan scrolling bertahap per 7 baris.
     */
    suspend fun refreshSuppliers(): Result<List<SupplierEntity>> {
        val sql = """
            select a.id_sup, b.name_ nama_sup, lpad(ifnull(b.code_, a.id_sup), 3, '0') kode_sup, a.lokasi, a.asal
            from (
               select a.id_sup, count(a.ID) jml, a.lokasi, a.asal
               from (
                  select id_sup, ID, lokasi, asal
                  from produksi.kayu_masuk
                  where tgl between adddate(curdate(), interval -1 year) and curdate()
                  order by id_sup, ID desc
               ) a
               group by id_sup order by jml desc
            ) a
            left outer join bahan.suppliers b on b._id = a.id_sup
            order by a.jml desc
        """.trimIndent()

        val res = DatabaseHelpers.selQry(context, sessionDao, "produksi", sql)
        if (res.isSuccess) {
            var list = res.getOrDefault(emptyList()).mapIndexedNotNull { idx, row ->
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
            if (list.isEmpty()) {
                val fallbackSql = """
                    select _id id_sup, name_ nama_sup, lpad(ifnull(code_, _id), 3, '0') kode_sup
                    from bahan.suppliers
                    order by name_ asc
                    limit 100
                """.trimIndent()
                val fallbackRes = DatabaseHelpers.selQry(context, sessionDao, "bahan", fallbackSql)
                if (fallbackRes.isSuccess) {
                    list = fallbackRes.getOrDefault(emptyList()).mapIndexedNotNull { idx, row ->
                        val id = row["id_sup"]?.trim()?.toLongOrNull() ?: return@mapIndexedNotNull null
                        SupplierEntity(
                            idSup = id,
                            namaSup = row["nama_sup"].orEmpty().ifBlank { "Supplier #$id" },
                            kodeSup3Digit = row["kode_sup"].orEmpty().padStart(3, '0').takeLast(3),
                            lastLokasi = "",
                            lastAsal = "",
                            frequencyRank = idx
                        )
                    }
                }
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

    /**
     * Mengunduh daftar kayu log periode terpilih dari MySQL dan menyimpannya ke SQLite
     * dengan status `SYNCED_LOCKED` (karena berasal dari arsip server pusat).
     */
    suspend fun refreshTimberListFromServer(tglAwal: String, tglAkhir: String): Result<Int> {
        val sql = """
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
            where b.tgl between ? and ?
            order by b.tgl desc, nota, a.id_masuk, nama_sup, a.kayu, if(a.tipe_log='A10',1,0), a.tipe_log
        """.trimIndent()

        val res = DatabaseHelpers.selQry(
            context = context,
            sessionDao = sessionDao,
            databaseName = "produksi",
            sql = sql,
            params = listOf(tglAwal, tglAkhir)
        )
        if (res.isFailure) {
            return Result.failure(res.exceptionOrNull() ?: IllegalStateException("Gagal memuat data dari server perusahaan."))
        }

        val rows = res.getOrDefault(emptyList())
        val byServerNota = rows.groupBy { it["id_masuk"]?.toLongOrNull() ?: 0L }.filterKeys { it > 0L }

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
            if (existingLogs.isEmpty() || existingLogs.size != detailRows.size) {
                val mappedLogs = detailRows.map { r ->
                    KayuLogEntity(
                        serverId = r["id_log"]?.toLongOrNull(),
                        notaLocalId = notaLocalId,
                        idMasukServer = serverId,
                        kodeLog = r["kode_log"].orEmpty(),
                        nomerBarcode = r["nomer"].orEmpty(),
                        kayu = r["kayu"].orEmpty(),
                        tipeLog = r["tipe_log"].orEmpty(),
                        panjang = r["P"]?.toDoubleOrNull() ?: 0.0,
                        diameter = r["D"]?.toDoubleOrNull() ?: 0.0,
                        cbmLog = r["cbm_log"]?.toDoubleOrNull() ?: 0.0,
                        rpBeli = r["rp_beli"]?.toDoubleOrNull() ?: 0.0,
                        syncStatus = SyncStatus.SYNCED_LOCKED
                    )
                }
                if (mappedLogs.isNotEmpty()) {
                    if (existingLogs.isNotEmpty()) {
                        timberDao.deleteAllLogsForNota(notaLocalId)
                    }
                    timberDao.insertLogs(mappedLogs)
                }
            }
        }
        return Result.success(byServerNota.size)
    }

    /**
     * Menghasilkan nomor nota berikutnya format `TK` + 2 digit tahun + 3 digit supplier + `-` + 4 digit urut.
     */
    suspend fun generateNextNotaCode(supplierThreeDigits: String): String {
        val yy = AppHelpers.currentTwoDigitYear()
        val sup3 = supplierThreeDigits.filter { it.isDigit() }.padStart(3, '0').takeLast(3)
        val prefix = "TK$yy"
        val sql = """
            select coalesce(max(cast(right(kode, 4) as unsigned)), 0) + 1 as next_seq
            from produksi.kayu_masuk
            where year(tgl) = year(curdate()) and left(kode, 4) = ?
        """.trimIndent()
        val serverSeq = DatabaseHelpers.selQr(context, sessionDao, "produksi", sql, listOf(prefix))?.toIntOrNull()
        val seq = serverSeq ?: ((timberDao.getPendingNotas().size + 1))
        return AppHelpers.buildNotaCode(yy, sup3, seq)
    }

    /**
     * Menghasilkan kode_log 5 digit berikutnya berdasarkan jenis kayu (`Y`/`Z`/`J` + 4 digit).
     */
    suspend fun generateNextKodeLog(kayu: String, localPendingOffset: Int = 0): String {
        val initial = AppHelpers.kayuInitial(kayu)
        val sql = """
            select coalesce(max(cast(substring(kode_log, 2) as unsigned)), 0) + 1 as next_seq
            from produksi.kayu_log
            where left(kode_log, 1) = ? and length(kode_log) = 5
        """.trimIndent()
        val serverSeq = DatabaseHelpers.selQr(context, sessionDao, "produksi", sql, listOf(initial))?.toIntOrNull()
        val localMax = timberDao.getMaxKodeLogSeq(initial) ?: 0
        val baseSeq = maxOf(serverSeq ?: 1, localMax + 1) + localPendingOffset
        return AppHelpers.buildKodeLog(kayu, baseSeq)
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
        val totalCbm = logsInput.sumOf { it.cbmLog }
        val totalRp = logsInput.sumOf { it.rpBeli }

        val preparedNota = notaInput.copy(
            weekNumber = grouping.weekNumber,
            hariLabel = grouping.hariLabel,
            wulanLabel = grouping.wulanLabel,
            jmlPcs = totalPcs,
            totalCbm = (totalCbm * 1000.0).toLong() / 1000.0,
            totalRp = totalRp,
            syncStatus = nextStatus,
            updatedAtMs = System.currentTimeMillis()
        )

        val savedNotaId = if (preparedNota.localId == 0L) {
            timberDao.insertNota(preparedNota)
        } else {
            timberDao.updateNota(preparedNota)
            timberDao.deleteUnlockedLogsForNota(preparedNota.localId)
            preparedNota.localId
        }

        val cleanLogs = logsInput.map { log ->
            log.copy(
                localId = 0L,
                notaLocalId = savedNotaId,
                syncStatus = nextStatus
            )
        }
        if (cleanLogs.isNotEmpty()) {
            timberDao.insertLogs(cleanLogs)
        }

        return Result.success(preparedNota.copy(localId = savedNotaId))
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
        val adminTeli = nota.adminTeli.ifBlank { config?.adminTeliKayu.orEmpty() }

        val txResult = DatabaseHelpers.execTransaction(context, sessionDao, "produksi") { conn ->
            val masterSql = """
                insert into produksi.kayu_masuk(kode, tgl, id_sup, gudang, lokasi, asal, admin_teli)
                values (?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
            val generatedMasterId = conn.prepareStatement(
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
                stmt.executeUpdate()
                stmt.generatedKeys.use { rs ->
                    if (rs.next()) rs.getLong(1) else 0L
                }
            }

            if (generatedMasterId <= 0L) {
                throw IllegalStateException("Server tidak mengembalikan nomor pencatatan nota.")
            }

            // Ambil ID awal untuk detail kayu_log agar kompatibel baik auto-increment maupun manual PK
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
                    stmt.setLong(1, nextDetailId++)
                    stmt.setString(2, log.nomerBarcode)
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
            generatedMasterId
        }

        if (txResult.isFailure) {
            val errMsg = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim data ke pusat data."
            timberDao.updateNota(nota.copy(lastSyncError = errMsg))
            return Result.failure(IllegalStateException(errMsg))
        }

        val serverId = txResult.getOrThrow()
        // KUNCI PENUH NOTA & SELURUH DETAILNYA setelah sync sukses
        val lockedNota = nota.copy(
            serverId = serverId,
            adminTeli = adminTeli,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        timberDao.updateNota(lockedNota)
        val lockedLogs = logs.map {
            it.copy(
                idMasukServer = serverId,
                syncStatus = SyncStatus.SYNCED_LOCKED
            )
        }
        timberDao.insertLogs(lockedLogs)
        return Result.success(lockedNota)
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

    // --- Modul Operasional Lainnya (Papan, Galaran, MDF, Rebusan, Penjualan) ---

    data class ModuleRefreshResult(
        val tableMatched: Boolean,
        val matchedTableName: String? = null,
        val syncedCount: Int = 0
    )

    private data class RemoteColumnMeta(
        val name: String,
        val dataType: String,
        val isAutoIncrement: Boolean,
        val isNullable: Boolean
    )

    private data class DiscoveredModuleTable(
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
        val operatorCol: RemoteColumnMeta?
    )

    private val discoveredModuleTableCache = java.util.concurrent.ConcurrentHashMap<String, DiscoveredModuleTable?>()

    fun observeModuleNotes(
        moduleType: String,
        tglAwal: String = "",
        tglAkhir: String = ""
    ): Flow<List<ModuleNoteEntity>> {
        return if (tglAwal.isBlank() && tglAkhir.isBlank()) {
            moduleNoteDao.observeByModule(moduleType)
        } else {
            moduleNoteDao.observeByModuleInRange(moduleType, tglAwal, tglAkhir)
        }
    }

    fun defaultUnitForModule(moduleType: String): String = when (moduleType) {
        "MDF_MASUK" -> "Palet"
        "PENJUALAN_MDF" -> "Lembar"
        "REBUSAN" -> "Batch"
        else -> "m³"
    }

    fun defaultCodePrefixForModule(moduleType: String): String = when (moduleType) {
        "MDF_MASUK" -> "MDF"
        "REBUSAN" -> "RBS"
        "PENJUALAN_KAYU" -> "JLK"
        "PENJUALAN_PAPAN" -> "JLP"
        "PENJUALAN_MDF" -> "JLM"
        else -> moduleType.take(3).uppercase()
    }

    /**
     * Menemukan tabel MySQL yang paling sesuai untuk `moduleType` melalui `SHOW DATABASES` /
     * `SHOW FULL TABLES` / `SHOW COLUMNS` dalam satu koneksi agar sangat cepat pada MySQL 5.x
     * dan tidak memicu kunci metadata `information_schema`.
     */
    private fun discoverRemoteModuleTableOnConnection(
        conn: java.sql.Connection,
        moduleType: String,
        forceRediscover: Boolean = false
    ): DiscoveredModuleTable? {
        if (!forceRediscover && discoveredModuleTableCache.containsKey(moduleType)) {
            return discoveredModuleTableCache[moduleType]
        }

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
        val prioritizedSchemas = schemas.sortedByDescending {
            when (it.lowercase()) {
                "produksi" -> 100
                "penjualan" -> 90
                "gudang" -> 80
                "bahan" -> 70
                else -> 10
            }
        }.ifEmpty { listOf("produksi") }

        var bestCandidate: Triple<String, String, Boolean>? = null
        var bestScore = 0

        for (schema in prioritizedSchemas) {
            runCatching {
                conn.createStatement().use { stmt ->
                    stmt.executeQuery("SHOW FULL TABLES FROM ${safeSqlIdent(schema)}").use { rs ->
                        while (rs.next()) {
                            val table = rs.getString(1)?.trim().orEmpty()
                            val tableType = if (rs.metaData.columnCount >= 2) {
                                rs.getString(2)?.trim().orEmpty()
                            } else {
                                "BASE TABLE"
                            }
                            if (table.isBlank()) continue
                            val score = scoreTableForModule(moduleType, schema, table, tableType)
                            if (score > bestScore) {
                                bestScore = score
                                bestCandidate = Triple(schema, table, tableType.equals("BASE TABLE", ignoreCase = true))
                            }
                        }
                    }
                }
            }
        }

        val chosen = bestCandidate
        if (chosen == null) {
            discoveredModuleTableCache[moduleType] = null
            return null
        }

        val (schema, table, isBaseTable) = chosen
        val cols = mutableListOf<RemoteColumnMeta>()
        conn.createStatement().use { stmt ->
            stmt.executeQuery("SHOW COLUMNS FROM ${safeSqlIdent(schema)}.${safeSqlIdent(table)}").use { rs ->
                while (rs.next()) {
                    val name = rs.getString("Field")?.trim().orEmpty()
                    if (name.isBlank()) continue
                    val rawType = rs.getString("Type")?.lowercase().orEmpty()
                    val baseType = rawType.substringBefore("(").trim()
                    val isNull = rs.getString("Null").equals("YES", ignoreCase = true)
                    val extra = rs.getString("Extra").orEmpty()
                    cols.add(
                        RemoteColumnMeta(
                            name = name,
                            dataType = baseType,
                            isAutoIncrement = extra.contains("auto_increment", ignoreCase = true),
                            isNullable = isNull
                        )
                    )
                }
            }
        }

        fun findCol(vararg candidates: String): RemoteColumnMeta? {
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

        val idCol = findCol("id", "_id", "id_jual", "id_masuk", "id_rebus", "id_papan", "id_galaran", "id_mdf")
            ?: cols.firstOrNull { it.isAutoIncrement }
        val codeCol = findCol("kode_dokumen", "kode_nota", "no_nota", "nota", "kode_jual", "kode_masuk", "kode_rebus", "kode", "nomer", "no_faktur", "kode_log")
        val dateCol = findCol("tgl_jual", "tgl_keluar", "tgl_rebus", "tgl_pakai", "tgl_masuk", "tgl", "tanggal", "date")
        val partyCol = findCol(
            "pembeli", "nama_buyer", "buyer", "nama_cust", "customer", "pelanggan",
            "pihak_terkait", "pihak", "nama_sup", "supplier", "tujuan", "departemen",
            "dept", "bagian", "lokasi", "gudang", "id_buyer", "id_cust", "id_customer", "id_sup"
        )
        val specCol = findCol(
            "spesifikasi", "spek", "kayu", "jenis_kayu", "jenis", "ukuran",
            "size", "nama_barang", "barang", "tipe_log", "tipe", "batch", "grade"
        )
        val qtyCol = findCol(
            "cbm", "total_cbm", "cbm_log", "volume", "vol", "jumlah",
            "qty", "jml", "palet", "lembar", "pcs", "batang", "btg"
        )
        val unitCol = findCol("satuan", "unit")
        val valueCol = findCol(
            "tot_rp", "total_rp", "nilai_rp", "grand_total", "total_harga",
            "total", "nilai", "nominal", "rp_jual", "rp_beli", "rp", "harga"
        )
        val noteCol = cols.firstOrNull { c ->
            c.name != specCol?.name && listOf("catatan", "keterangan", "ket", "note", "notes", "memo")
                .any { key -> c.name.equals(key, ignoreCase = true) || c.name.contains(key, ignoreCase = true) }
        }
        val operatorCol = findCol(
            "admin_jual", "admin_teli", "admin_papan", "admin",
            "operator", "petugas", "user_name", "user", "created_by"
        )

        val discovered = DiscoveredModuleTable(
            schema = schema,
            table = table,
            isBaseTable = isBaseTable,
            idCol = idCol,
            codeCol = codeCol,
            dateCol = dateCol,
            partyCol = partyCol,
            specCol = specCol,
            qtyCol = qtyCol,
            unitCol = unitCol,
            valueCol = valueCol,
            noteCol = noteCol,
            operatorCol = operatorCol
        )
        discoveredModuleTableCache[moduleType] = discovered
        return discovered
    }

    private suspend fun discoverRemoteModuleTable(
        moduleType: String,
        forceRediscover: Boolean = false
    ): Result<DiscoveredModuleTable?> = withContext(Dispatchers.IO) {
        if (!forceRediscover && discoveredModuleTableCache.containsKey(moduleType)) {
            return@withContext Result.success(discoveredModuleTableCache[moduleType])
        }
        val openRes = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = openRes.connection
            ?: return@withContext Result.failure(
                IllegalStateException(openRes.errorMessage ?: "Tidak dapat terhubung ke server perusahaan.")
            )
        return@withContext try {
            conn.use { c ->
                Result.success(discoverRemoteModuleTableOnConnection(c, moduleType, forceRediscover))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun scoreTableForModule(
        moduleType: String,
        schema: String,
        table: String,
        tableType: String
    ): Int {
        val s = schema.lowercase()
        val t = table.lowercase()
        val full = "$s.$t"

        // Jangan pernah mengambil tabel master kayu log penerimaan sebagai modul penjualan/lainnya
        if (t == "kayu_masuk" || t == "kayu_log" || t == "sepekan" || t == "config" || t == "suppliers" || t == "mlebu") {
            return 0
        }

        val preferredNames = when (moduleType) {
            "MDF_MASUK" -> listOf("mdf_masuk", "terima_mdf", "beli_mdf")
            "REBUSAN" -> listOf("rebusan", "aktivitas_rebusan", "kayu_rebus", "rebus")
            "PENJUALAN_KAYU" -> listOf("penjualan_kayu", "kayu_jual", "jual_kayu", "kayu_keluar", "penjualan_log", "log_jual")
            "PENJUALAN_PAPAN" -> listOf("penjualan_papan", "papan_jual", "jual_papan", "papan_keluar", "pemakaian_papan", "papan_pakai")
            "PENJUALAN_MDF" -> listOf("penjualan_mdf", "mdf_jual", "jual_mdf", "mdf_keluar", "pemakaian_mdf", "mdf_pakai")
            else -> emptyList()
        }

        var score = 0
        val exactIdx = preferredNames.indexOf(t)
        if (exactIdx >= 0) {
            score += 1000 - (exactIdx * 20)
        } else {
            val matchedKeywords = when (moduleType) {
                "MDF_MASUK" ->
                    t.contains("mdf") && !t.contains("jual") && !t.contains("keluar") && !t.contains("pakai") &&
                        (t.contains("masuk") || t.contains("terima") || t.contains("beli"))
                "REBUSAN" ->
                    t.contains("rebus")
                "PENJUALAN_KAYU" ->
                    (full.contains("kayu") || full.contains("log")) &&
                        (full.contains("jual") || full.contains("keluar") || full.contains("penjualan")) &&
                        !t.contains("papan") && !t.contains("mdf")
                "PENJUALAN_PAPAN" ->
                    full.contains("papan") &&
                        (full.contains("jual") || full.contains("keluar") || full.contains("pakai") || full.contains("penjualan"))
                "PENJUALAN_MDF" ->
                    full.contains("mdf") &&
                        (full.contains("jual") || full.contains("keluar") || full.contains("pakai") || full.contains("penjualan"))
                else -> false
            }
            if (!matchedKeywords) return 0
            score += 400
        }

        if (tableType == "BASE TABLE") score += 50
        if (s == "produksi") score += 30
        if (!t.contains("detail") && !t.contains("log") && !t.contains("temp")) score += 20
        return score
    }

    private fun safeSqlIdent(name: String): String = "`${name.replace("`", "")}`"

    /**
     * Mengunduh data modul operasional (Papan, Galaran, MDF, Rebusan, Penjualan) dari MySQL
     * dalam satu koneksi IO untuk rentang tanggal periode bulanan terpilih dan menyimpannya ke Room secara batch.
     */
    suspend fun refreshModuleNotesFromServer(
        moduleType: String,
        tglAwal: String,
        tglAkhir: String
    ): Result<ModuleRefreshResult> = withContext(Dispatchers.IO) {
        val dbOpen = DatabaseHelpers.openDB(context, sessionDao, "produksi")
        val conn = dbOpen.connection
            ?: return@withContext Result.failure(
                IllegalStateException(dbOpen.errorMessage ?: "Gagal terhubung ke server perusahaan.")
            )

        return@withContext try {
            val (tableMeta, rows) = conn.use { c ->
                val meta = discoverRemoteModuleTableOnConnection(c, moduleType)
                    ?: return@use null to emptyList<Map<String, String>>()

                val selectCols = listOfNotNull(
                    meta.idCol,
                    meta.codeCol,
                    meta.dateCol,
                    meta.partyCol,
                    meta.specCol,
                    meta.qtyCol,
                    meta.unitCol,
                    meta.valueCol,
                    meta.noteCol,
                    meta.operatorCol
                ).distinctBy { it.name }

                if (selectCols.isEmpty()) {
                    return@use meta to emptyList<Map<String, String>>()
                }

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
                c.prepareStatement(sql).use { stmt ->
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
                meta to fetchedRows
            }

            if (tableMeta == null) {
                return@withContext Result.success(
                    ModuleRefreshResult(tableMatched = false, matchedTableName = null, syncedCount = 0)
                )
            }

            val defaultUnit = defaultUnitForModule(moduleType)
            val defaultPrefix = defaultCodePrefixForModule(moduleType)
            val cachedSuppliers = supplierDao.getSuppliersPaged(limit = 500, offset = 0).associateBy { it.idSup }
            val existingByServerId = moduleNoteDao.getAllWithServerId(moduleType)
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
                    (moduleType + "|" + normalizedDate + "|" + rawCode + "|" + index)
                        .hashCode().toLong().let { h -> kotlin.math.abs(if (h == Long.MIN_VALUE) 1L else h) + 1_000_000_000L }
                    )
                while (!usedServerIds.add(candidateServerId)) {
                    candidateServerId += 1L
                }

                val rawParty = tableMeta.partyCol?.let { col ->
                    val v = row[col.name]?.trim().orEmpty()
                    if (col.name.equals("id_sup", ignoreCase = true)) {
                        v.toLongOrNull()?.let { id -> cachedSuppliers[id]?.namaSup } ?: v
                    } else {
                        v
                    }
                }.orEmpty().ifBlank { "Internal Pabrik" }

                val rawSpec = tableMeta.specCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty().ifBlank { "-" }
                val rawQty = tableMeta.qtyCol?.let { row[it.name]?.trim()?.replace(",", ".")?.toDoubleOrNull() } ?: 1.0
                val rawUnit = tableMeta.unitCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty().ifBlank { defaultUnit }
                val rawVal = tableMeta.valueCol?.let { row[it.name]?.trim()?.replace(",", ".")?.toDoubleOrNull() } ?: 0.0
                val rawNote = tableMeta.noteCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()
                val rawOp = tableMeta.operatorCol?.let { row[it.name]?.trim().orEmpty() }.orEmpty()

                val existingLocalId = existingByServerId[candidateServerId] ?: 0L
                ModuleNoteEntity(
                    localId = existingLocalId,
                    serverId = candidateServerId,
                    moduleType = moduleType,
                    kodeDokumen = rawCode.ifBlank { "$defaultPrefix-$candidateServerId" },
                    tanggal = normalizedDate,
                    pihakTerkait = rawParty,
                    spesifikasi = rawSpec,
                    jumlah = rawQty,
                    satuan = rawUnit,
                    nilaiRp = rawVal,
                    catatan = rawNote,
                    operatorNama = rawOp,
                    syncStatus = SyncStatus.SYNCED_LOCKED,
                    lastSyncError = null,
                    updatedAtMs = now
                )
            }

            if (batchEntities.isNotEmpty()) {
                moduleNoteDao.upsertAll(batchEntities)
            }

            Result.success(
                ModuleRefreshResult(
                    tableMatched = true,
                    matchedTableName = "${tableMeta.schema}.${tableMeta.table}",
                    syncedCount = batchEntities.size
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun saveModuleNote(note: ModuleNoteEntity): Result<ModuleNoteEntity> {
        if (note.localId > 0L) {
            val existing = moduleNoteDao.getById(note.localId)
            if (existing?.syncStatus == SyncStatus.SYNCED_LOCKED) {
                return Result.failure(IllegalStateException("Dokumen sudah terkunci setelah sinkronisasi."))
            }
        }
        val nextStatus = if (
            note.pihakTerkait.isNotBlank() &&
            note.tanggal.isNotBlank() &&
            note.jumlah > 0.0
        ) {
            SyncStatus.READY_TO_SYNC
        } else {
            SyncStatus.LOCAL_DRAFT
        }
        val prepared = note.copy(
            syncStatus = nextStatus,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        val id = moduleNoteDao.upsert(prepared)
        return Result.success(prepared.copy(localId = if (prepared.localId > 0L) prepared.localId else id))
    }

    suspend fun deleteModuleNote(localId: Long): Result<Unit> {
        val deleted = moduleNoteDao.deleteUnlocked(localId)
        return if (deleted > 0) Result.success(Unit)
        else Result.failure(IllegalStateException("Dokumen terkunci tidak dapat dihapus."))
    }

    /**
     * Mengirim satu catatan modul operasional ke MySQL server (INSERT) dan menguncinya jika berhasil.
     */
    suspend fun syncModuleNoteToMySql(localId: Long): Result<ModuleNoteEntity> {
        val note = moduleNoteDao.getById(localId)
            ?: return Result.failure(IllegalArgumentException("Catatan tidak ditemukan."))
        if (note.syncStatus == SyncStatus.SYNCED_LOCKED) {
            return Result.success(note)
        }
        if (note.pihakTerkait.isBlank() || note.tanggal.isBlank() || note.jumlah <= 0.0) {
            return Result.failure(
                IllegalStateException("Lengkapi Tanggal, Pihak Terkait, dan Jumlah (> 0) sebelum mengirim data.")
            )
        }

        val discoverRes = discoverRemoteModuleTable(note.moduleType)
        if (discoverRes.isFailure) {
            val err = discoverRes.exceptionOrNull()?.message ?: "Server perusahaan tidak terjangkau."
            moduleNoteDao.upsert(note.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val tableMeta = discoverRes.getOrNull()
        if (tableMeta == null || !tableMeta.isBaseTable) {
            val err = "Tabel penyimpanan di server untuk modul ini belum tersedia. Data tetap tersimpan aman di perangkat."
            moduleNoteDao.upsert(note.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val fqTable = "${safeSqlIdent(tableMeta.schema)}.${safeSqlIdent(tableMeta.table)}"
        val insertPairs = linkedMapOf<String, Any?>()

        tableMeta.codeCol?.let { insertPairs[it.name] = note.kodeDokumen }
        tableMeta.dateCol?.let { insertPairs[it.name] = note.tanggal }
        tableMeta.partyCol?.let { col ->
            if (col.dataType in listOf("int", "bigint", "smallint", "mediumint", "tinyint")) {
                val numericId = note.pihakTerkait.filter { ch -> ch.isDigit() }.toLongOrNull() ?: 0L
                insertPairs[col.name] = numericId
            } else {
                insertPairs[col.name] = note.pihakTerkait
            }
        }
        tableMeta.specCol?.let { insertPairs[it.name] = note.spesifikasi }
        tableMeta.qtyCol?.let { insertPairs[it.name] = note.jumlah }
        tableMeta.unitCol?.let { insertPairs[it.name] = note.satuan }
        tableMeta.valueCol?.let { insertPairs[it.name] = note.nilaiRp }
        tableMeta.noteCol?.let { insertPairs[it.name] = note.catatan }
        tableMeta.operatorCol?.let { insertPairs[it.name] = note.operatorNama }

        if (insertPairs.isEmpty()) {
            val err = "Kolom tabel ${tableMeta.schema}.${tableMeta.table} tidak cocok untuk pengiriman otomatis."
            moduleNoteDao.upsert(note.copy(lastSyncError = err))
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
                stmt.generatedKeys.use { rs ->
                    if (rs.next()) rs.getLong(1) else 0L
                }
            }
            manualId ?: generatedId
        }

        if (txResult.isFailure) {
            val err = txResult.exceptionOrNull()?.localizedMessage ?: "Gagal mengirim data ke pusat data."
            moduleNoteDao.upsert(note.copy(lastSyncError = err))
            return Result.failure(IllegalStateException(err))
        }

        val serverId = txResult.getOrThrow().takeIf { it > 0L }
        val locked = note.copy(
            serverId = serverId ?: note.serverId,
            syncStatus = SyncStatus.SYNCED_LOCKED,
            lastSyncError = null,
            updatedAtMs = System.currentTimeMillis()
        )
        moduleNoteDao.upsert(locked)
        return Result.success(locked)
    }

    suspend fun syncAllReadyModuleNotes(moduleType: String): Pair<Int, Int> {
        val pending = moduleNoteDao.getPendingByModule(moduleType)
            .filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { note ->
            if (syncModuleNoteToMySql(note.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }

    suspend fun lockModuleNoteAfterServerCheck(note: ModuleNoteEntity): Result<ModuleNoteEntity> {
        val saved = saveModuleNote(note)
        val persisted = saved.getOrElse { return Result.failure(it) }
        return syncModuleNoteToMySql(persisted.localId)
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
                    kodePapan = r["kode_papan"]?.trim().orEmpty().ifBlank { "$kodePalet-${idx + 1}" },
                    tValue = r["T"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    la = r["LA"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    lb = r["LB"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    ta = r["TA"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    tb = r["TB"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    hargaRibuan = r["harga"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    ukuran = r["ukuran"]?.trim().orEmpty().ifBlank { "-" },
                    cbm = r["item_cbm"]?.trim()?.replace(",", ".")?.toDoubleOrNull() ?: 0.0,
                    kayu = r["kayu"]?.trim().orEmpty().ifBlank { "galaran" },
                    urutU1 = rawU1,
                    syncStatus = SyncStatus.SYNCED_LOCKED
                )
            }
            paletEntity to itemEntities
        }

        if (entries.isNotEmpty()) {
            galaranDao.replaceSyncedPaletsBatch(entries)
        }
        return@withContext Result.success(entries.size)
    }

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
            totalCbm = (totalCbm * 1000.0).toLong() / 1000.0,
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
            item.copy(
                localId = 0L,
                paletLocalId = savedId,
                kayu = "galaran",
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
            val insertPaletSql = """
                insert into produksi.papan_palet(kode, tgl_palet, cbm, admin)
                values (?, ?, ?, ?)
            """.trimIndent()
            val generatedPaletId = conn.prepareStatement(
                insertPaletSql,
                java.sql.Statement.RETURN_GENERATED_KEYS
            ).use { stmt ->
                stmt.setString(1, palet.kodePalet)
                stmt.setString(2, palet.tglPalet)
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
                insert into produksi.papan_graji(id_palet, kode_papan, T, LA, LB, TA, TB, volum, harga, kayu, id_jual)
                values (?, ?, ?, ?, ?, ?, ?, ?, ?, 'galaran', 0)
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
                    stmt.addBatch()
                }
                stmt.executeBatch()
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
            totalCbm = (totalCbm * 1000.0).toLong() / 1000.0,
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

    suspend fun syncAllReadyPapanPalets(papanType: PapanSubType): Pair<Int, Int> {
        val pending = papanDao.getPendingPalets(papanType.key).filter { it.syncStatus == SyncStatus.READY_TO_SYNC }
        var ok = 0
        var fail = 0
        pending.forEach { palet ->
            if (syncPapanPaletToMySql(palet.localId).isSuccess) ok++ else fail++
        }
        return ok to fail
    }
}
