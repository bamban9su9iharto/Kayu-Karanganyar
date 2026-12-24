package com.example.data.local

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/**
 * Konverter enum SyncStatus untuk penyimpanan aman di SQLite Room.
 */
class KayuTypeConverters {
    @TypeConverter
    fun fromSyncStatus(status: SyncStatus): String = status.name

    @TypeConverter
    fun toSyncStatus(value: String): SyncStatus =
        runCatching { SyncStatus.valueOf(value) }.getOrDefault(SyncStatus.LOCAL_DRAFT)
}

@Dao
interface SessionDao {
    @Query("SELECT * FROM session_and_config WHERE id = 1")
    fun observeConfig(): Flow<SessionAndConfigEntity?>

    @Query("SELECT * FROM session_and_config WHERE id = 1")
    suspend fun getConfig(): SessionAndConfigEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertConfig(config: SessionAndConfigEntity)

    @Query("UPDATE session_and_config SET lastWanKnockEpochMs = :epochMs WHERE id = 1")
    suspend fun updateWanKnockTimestamp(epochMs: Long)
}

@Dao
interface SupplierDao {
    @Query("SELECT * FROM suppliers ORDER BY frequencyRank ASC, namaSup ASC")
    fun observeAllSuppliers(): Flow<List<SupplierEntity>>

    @Query("SELECT * FROM suppliers ORDER BY frequencyRank ASC, namaSup ASC LIMIT :limit OFFSET :offset")
    suspend fun getSuppliersPaged(limit: Int, offset: Int): List<SupplierEntity>

    @Query("SELECT * FROM suppliers WHERE namaSup LIKE '%' || :query || '%' OR kodeSup3Digit LIKE '%' || :query || '%' ORDER BY frequencyRank ASC LIMIT :limit")
    suspend fun searchSuppliers(query: String, limit: Int): List<SupplierEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSuppliers(items: List<SupplierEntity>)

    @Query("DELETE FROM suppliers")
    suspend fun clearSuppliers()

    @androidx.room.Transaction
    suspend fun replaceAllSuppliers(items: List<SupplierEntity>) {
        clearSuppliers()
        upsertSuppliers(items)
    }

    @Query("SELECT * FROM sepekan_periods ORDER BY sortOrder ASC")
    fun observePeriods(): Flow<List<SepekanPeriodEntity>>

    @Query("SELECT * FROM sepekan_periods ORDER BY sortOrder ASC")
    suspend fun getPeriods(): List<SepekanPeriodEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPeriods(periods: List<SepekanPeriodEntity>)

    @Query("DELETE FROM sepekan_periods")
    suspend fun clearPeriods()

    @androidx.room.Transaction
    suspend fun replaceAllPeriods(periods: List<SepekanPeriodEntity>) {
        clearPeriods()
        if (periods.isNotEmpty()) upsertPeriods(periods)
    }
}

@Dao
interface TimberDao {
    @Query(
        """
        SELECT * FROM kayu_masuk
        WHERE (:tglAwal = '' OR tgl >= :tglAwal) AND (:tglAkhir = '' OR tgl <= :tglAkhir)
        ORDER BY tgl DESC, kodeNota DESC, localId DESC
        """
    )
    fun observeNotasInRange(tglAwal: String, tglAkhir: String): Flow<List<KayuMasukEntity>>

    @Query("SELECT * FROM kayu_masuk WHERE localId = :localId")
    fun observeNotaById(localId: Long): Flow<KayuMasukEntity?>

    @Query("SELECT * FROM kayu_masuk WHERE localId = :localId")
    suspend fun getNotaById(localId: Long): KayuMasukEntity?

    @Query("SELECT * FROM kayu_masuk WHERE serverId = :serverId LIMIT 1")
    suspend fun getNotaByServerId(serverId: Long): KayuMasukEntity?

    @Query("SELECT * FROM kayu_masuk WHERE syncStatus != 'SYNCED_LOCKED' ORDER BY updatedAtMs ASC")
    suspend fun getPendingNotas(): List<KayuMasukEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertNota(nota: KayuMasukEntity): Long

    @Update
    suspend fun updateNota(nota: KayuMasukEntity)

    @Query("DELETE FROM kayu_masuk WHERE localId = :localId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedNota(localId: Long): Int

    @Query("SELECT * FROM kayu_log WHERE notaLocalId = :notaLocalId ORDER BY kayu ASC, CASE WHEN tipeLog = 'A10' THEN 1 ELSE 0 END ASC, tipeLog ASC, localId ASC")
    fun observeLogsForNota(notaLocalId: Long): Flow<List<KayuLogEntity>>

    @Query("SELECT * FROM kayu_log WHERE notaLocalId = :notaLocalId ORDER BY kayu ASC, CASE WHEN tipeLog = 'A10' THEN 1 ELSE 0 END ASC, tipeLog ASC, localId ASC")
    suspend fun getLogsForNota(notaLocalId: Long): List<KayuLogEntity>

    @Query("SELECT * FROM kayu_log")
    fun observeAllLogs(): Flow<List<KayuLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(log: KayuLogEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogs(logs: List<KayuLogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLogsReturningIds(logs: List<KayuLogEntity>): List<Long>

    @Query("UPDATE kayu_log SET uidMatitem = :uid, kode = :kode, nomerBarcode = :nomerBarcode WHERE localId = :logLocalId")
    suspend fun updateLogIdentity(logLocalId: Long, uid: String, kode: String, nomerBarcode: String)

    @Query(
        """
        UPDATE kayu_masuk
        SET jmlPcs = (SELECT COUNT(*) FROM kayu_log WHERE notaLocalId = :notaLocalId),
            totalCbm = COALESCE((SELECT ROUND(SUM(cbmLog), 3) FROM kayu_log WHERE notaLocalId = :notaLocalId), 0.0),
            totalRp = COALESCE((SELECT SUM(rpBeli) FROM kayu_log WHERE notaLocalId = :notaLocalId), 0.0)
        WHERE localId = :notaLocalId
        """
    )
    suspend fun syncMasterTotalsFromDetails(notaLocalId: Long)

    @androidx.room.Transaction
    suspend fun saveNotaWithLogsAndRefreshMaster(
        preparedNota: KayuMasukEntity,
        preparedLogs: List<KayuLogEntity>
    ): KayuMasukEntity {
        val savedNotaId = if (preparedNota.localId == 0L) {
            insertNota(preparedNota)
        } else {
            updateNota(preparedNota)
            deleteUnlockedLogsForNota(preparedNota.localId)
            preparedNota.localId
        }
        if (preparedLogs.isNotEmpty()) {
            val insertedIds = insertLogsReturningIds(
                preparedLogs.map { it.copy(localId = 0L, notaLocalId = savedNotaId) }
            )
            insertedIds.forEachIndexed { idx, rowId ->
                val src = preparedLogs[idx]
                val effectiveId = src.serverId ?: rowId
                updateLogIdentity(
                    logLocalId = rowId,
                    uid = effectiveId.toString(),
                    kode = "KB/$effectiveId",
                    nomerBarcode = com.example.helpers.AppHelpers.buildKayuLogNomer(effectiveId)
                )
            }
        }
        syncMasterTotalsFromDetails(savedNotaId)
        return getNotaById(savedNotaId) ?: preparedNota.copy(localId = savedNotaId)
    }

    @Query("DELETE FROM kayu_log WHERE localId = :logLocalId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedLog(logLocalId: Long): Int

    @Query("DELETE FROM kayu_log WHERE notaLocalId = :notaLocalId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedLogsForNota(notaLocalId: Long): Int

    @Query("DELETE FROM kayu_log WHERE notaLocalId = :notaLocalId")
    suspend fun deleteAllLogsForNota(notaLocalId: Long): Int

    @Query("SELECT * FROM kayu_masuk WHERE (:tglAwal = '' OR tgl >= :tglAwal) AND (:tglAkhir = '' OR tgl <= :tglAkhir)")
    suspend fun getNotasInRange(tglAwal: String, tglAkhir: String): List<KayuMasukEntity>

    @Query("DELETE FROM kayu_masuk WHERE localId = :localId AND syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteSyncedNotaById(localId: Long): Int

    @Query("DELETE FROM kayu_masuk WHERE localId = :localId")
    suspend fun deleteNotaByIdAnyStatus(localId: Long): Int

    @Query("DELETE FROM kayu_log WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedLogs(): Int

    @Query("DELETE FROM kayu_masuk WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedNotas(): Int

    @Query("SELECT MAX(CAST(SUBSTR(kodeLog, 2) AS INTEGER)) FROM kayu_log WHERE SUBSTR(kodeLog, 1, 1) = :initial AND LENGTH(kodeLog) = 5")
    suspend fun getMaxKodeLogSeq(initial: String): Int?

    @Query("SELECT kodeLog FROM kayu_log WHERE LOWER(TRIM(kayu)) = LOWER(TRIM(:kayu)) AND TRIM(kodeLog) <> ''")
    suspend fun getKodeLogsByKayu(kayu: String): List<String>

    @Query("SELECT * FROM kayu_log WHERE LOWER(TRIM(kayu)) = LOWER(TRIM(:kayu)) ORDER BY COALESCE(serverId, localId) DESC")
    suspend fun getLogsByKayu(kayu: String): List<KayuLogEntity>

    @Query("SELECT rpBeli FROM kayu_log l INNER JOIN kayu_masuk m ON l.notaLocalId = m.localId WHERE l.kayu = :kayu AND l.tipeLog = :tipeLog AND m.idSup = :idSup ORDER BY m.tgl DESC, l.localId DESC LIMIT 1")
    suspend fun getLastLocalHarga(kayu: String, tipeLog: String, idSup: Long): Double?

    @Query("SELECT * FROM kayu_harga WHERE LOWER(TRIM(kayu)) = LOWER(TRIM(:kayu)) AND LOWER(TRIM(tipe)) = LOWER(TRIM(:tipe)) LIMIT 1")
    suspend fun getKayuHarga(kayu: String, tipe: String): KayuHargaEntity?

    @Query("SELECT * FROM kayu_harga ORDER BY kayu ASC, tipe ASC")
    suspend fun getAllKayuHarga(): List<KayuHargaEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKayuHarga(item: KayuHargaEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKayuHargaList(items: List<KayuHargaEntity>)

    @Query("DELETE FROM kayu_harga")
    suspend fun deleteAllKayuHarga(): Int

    @androidx.room.Transaction
    suspend fun replaceAllKayuHarga(items: List<KayuHargaEntity>) {
        deleteAllKayuHarga()
        if (items.isNotEmpty()) upsertKayuHargaList(items)
    }

    @Query("SELECT * FROM kayu_cbm WHERE ABS(d - :d) < 0.0001 AND ABS(p - :p) < 0.0001 LIMIT 1")
    suspend fun getKayuCbm(d: Double, p: Double): KayuCbmEntity?

    @Query("SELECT * FROM kayu_cbm ORDER BY d ASC, p ASC")
    suspend fun getAllKayuCbm(): List<KayuCbmEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKayuCbm(item: KayuCbmEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKayuCbmList(items: List<KayuCbmEntity>)

    @Query("DELETE FROM kayu_cbm")
    suspend fun deleteAllKayuCbm(): Int

    @androidx.room.Transaction
    suspend fun replaceAllKayuCbm(items: List<KayuCbmEntity>) {
        deleteAllKayuCbm()
        if (items.isNotEmpty()) upsertKayuCbmList(items)
    }

    @Query("SELECT DISTINCT TRIM(adminTeli) FROM kayu_masuk WHERE TRIM(adminTeli) <> '' ORDER BY TRIM(adminTeli) ASC")
    suspend fun getDistinctAdminTeli(): List<String>
}

@Dao
interface PenerimaanDao {
    @Query("SELECT * FROM penerimaan WHERE jenisPenerimaan = :jenisPenerimaan ORDER BY tanggal DESC, kodeDokumen DESC, localId DESC")
    fun observeByJenis(jenisPenerimaan: String): Flow<List<PenerimaanEntity>>

    @Query(
        """
        SELECT * FROM penerimaan
        WHERE jenisPenerimaan = :jenisPenerimaan
          AND (:tglAwal = '' OR tanggal >= :tglAwal)
          AND (:tglAkhir = '' OR tanggal <= :tglAkhir)
        ORDER BY tanggal DESC, kodeDokumen DESC, localId DESC
        """
    )
    fun observeByJenisInRange(
        jenisPenerimaan: String,
        tglAwal: String,
        tglAkhir: String
    ): Flow<List<PenerimaanEntity>>

    @Query("SELECT * FROM penerimaan WHERE localId = :localId LIMIT 1")
    suspend fun getById(localId: Long): PenerimaanEntity?

    @Query("SELECT * FROM penerimaan WHERE jenisPenerimaan = :jenisPenerimaan AND serverId = :serverId LIMIT 1")
    suspend fun getByServerId(jenisPenerimaan: String, serverId: Long): PenerimaanEntity?

    @Query("SELECT * FROM penerimaan WHERE jenisPenerimaan = :jenisPenerimaan AND serverId IS NOT NULL")
    suspend fun getAllWithServerId(jenisPenerimaan: String): List<PenerimaanEntity>

    @Query("SELECT * FROM penerimaan WHERE jenisPenerimaan = :jenisPenerimaan AND syncStatus != 'SYNCED_LOCKED' ORDER BY updatedAtMs ASC")
    suspend fun getPendingByJenis(jenisPenerimaan: String): List<PenerimaanEntity>

    @Query("SELECT kodeDokumen FROM penerimaan WHERE jenisPenerimaan = :jenisPenerimaan")
    suspend fun getAllKodeDokumenByJenis(jenisPenerimaan: String): List<String>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PenerimaanEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PenerimaanEntity>)

    @Query("DELETE FROM penerimaan WHERE localId = :localId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlocked(localId: Long): Int

    @Query("SELECT * FROM penerimaan_detail ORDER BY localId ASC")
    fun observeAllDetails(): Flow<List<PenerimaanDetailEntity>>

    @Query("SELECT * FROM penerimaan_detail WHERE penerimaanLocalId = :penerimaanLocalId ORDER BY localId ASC")
    suspend fun getDetailsForPenerimaan(penerimaanLocalId: Long): List<PenerimaanDetailEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDetails(details: List<PenerimaanDetailEntity>)

    @Query("DELETE FROM penerimaan_detail WHERE penerimaanLocalId = :penerimaanLocalId")
    suspend fun deleteDetailsForPenerimaan(penerimaanLocalId: Long)

    @Query("DELETE FROM penerimaan_detail WHERE penerimaanLocalId = :penerimaanLocalId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedDetailsForPenerimaan(penerimaanLocalId: Long): Int

    @Query(
        """
        DELETE FROM penerimaan
        WHERE jenisPenerimaan = :jenisPenerimaan
          AND syncStatus = 'SYNCED_LOCKED'
          AND (:tglAwal = '' OR tanggal >= :tglAwal)
          AND (:tglAkhir = '' OR tanggal <= :tglAkhir)
        """
    )
    suspend fun deleteSyncedInRange(
        jenisPenerimaan: String,
        tglAwal: String,
        tglAkhir: String
    )

    @androidx.room.Transaction
    suspend fun replaceSyncedPenerimaanBatch(entries: List<Pair<PenerimaanEntity, List<PenerimaanDetailEntity>>>) {
        for ((master, details) in entries) {
            val savedId = if (master.localId > 0L) {
                upsert(master)
                deleteDetailsForPenerimaan(master.localId)
                master.localId
            } else {
                upsert(master)
            }
            if (details.isNotEmpty()) {
                insertDetails(details.map { it.copy(localId = 0L, penerimaanLocalId = savedId) })
            }
        }
    }

    @Query("DELETE FROM penerimaan_detail WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedDetails(): Int

    @Query("DELETE FROM penerimaan WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedPenerimaan(): Int

    @androidx.room.Transaction
    suspend fun replaceSyncedPenerimaanInRange(
        jenisPenerimaan: String,
        tglAwal: String,
        tglAkhir: String,
        entries: List<Pair<PenerimaanEntity, List<PenerimaanDetailEntity>>>
    ) {
        deleteSyncedInRange(jenisPenerimaan, tglAwal, tglAkhir)
        for ((master, details) in entries) {
            val savedId = upsert(master.copy(localId = 0L, jenisPenerimaan = jenisPenerimaan))
            if (details.isNotEmpty()) {
                insertDetails(details.map { it.copy(localId = 0L, penerimaanLocalId = savedId) })
            }
        }
    }
}

@Dao
interface PenjualanDao {
    @Query("SELECT * FROM penjualan WHERE jenisPenjualan = :jenisPenjualan ORDER BY tanggal DESC, kodeDokumen DESC, localId DESC")
    fun observeByJenis(jenisPenjualan: String): Flow<List<PenjualanEntity>>

    @Query(
        """
        SELECT * FROM penjualan
        WHERE jenisPenjualan = :jenisPenjualan
          AND (:tglAwal = '' OR tanggal >= :tglAwal)
          AND (:tglAkhir = '' OR tanggal <= :tglAkhir)
        ORDER BY tanggal DESC, kodeDokumen DESC, localId DESC
        """
    )
    fun observeByJenisInRange(
        jenisPenjualan: String,
        tglAwal: String,
        tglAkhir: String
    ): Flow<List<PenjualanEntity>>

    @Query("SELECT * FROM penjualan WHERE localId = :localId LIMIT 1")
    suspend fun getById(localId: Long): PenjualanEntity?

    @Query("SELECT * FROM penjualan WHERE jenisPenjualan = :jenisPenjualan AND serverId = :serverId LIMIT 1")
    suspend fun getByServerId(jenisPenjualan: String, serverId: Long): PenjualanEntity?

    @Query("SELECT * FROM penjualan WHERE jenisPenjualan = :jenisPenjualan AND serverId IS NOT NULL")
    suspend fun getAllWithServerId(jenisPenjualan: String): List<PenjualanEntity>

    @Query("SELECT * FROM penjualan WHERE jenisPenjualan = :jenisPenjualan AND syncStatus != 'SYNCED_LOCKED' ORDER BY updatedAtMs ASC")
    suspend fun getPendingByJenis(jenisPenjualan: String): List<PenjualanEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PenjualanEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<PenjualanEntity>)

    @Query("DELETE FROM penjualan WHERE localId = :localId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlocked(localId: Long): Int

    @Query("DELETE FROM penjualan WHERE localId = :localId")
    suspend fun deleteByIdAnyStatus(localId: Long): Int

    @Query("DELETE FROM penjualan WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedPenjualan(): Int

    @Query("SELECT * FROM penjualan_kayu_log ORDER BY tipeLog ASC, kodeLog ASC, localId ASC")
    fun observeAllKayuLogDetails(): Flow<List<PenjualanKayuLogDetailEntity>>

    @Query("SELECT * FROM penjualan_kayu_log WHERE penjualanLocalId = :penjualanLocalId ORDER BY tipeLog ASC, kodeLog ASC, localId ASC")
    suspend fun getKayuLogDetailsForMaster(penjualanLocalId: Long): List<PenjualanKayuLogDetailEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertKayuLogDetails(items: List<PenjualanKayuLogDetailEntity>)

    @Query("DELETE FROM penjualan_kayu_log WHERE penjualanLocalId = :penjualanLocalId")
    suspend fun deleteKayuLogDetailsForMaster(penjualanLocalId: Long): Int

    @Query("DELETE FROM penjualan_kayu_log WHERE penjualanLocalId IN (SELECT localId FROM penjualan WHERE syncStatus = 'SYNCED_LOCKED')")
    suspend fun deleteAllSyncedKayuLogDetails(): Int

    @Query(
        """
        DELETE FROM penjualan
        WHERE jenisPenjualan = :jenisPenjualan
          AND syncStatus = 'SYNCED_LOCKED'
          AND (:tglAwal = '' OR tanggal >= :tglAwal)
          AND (:tglAkhir = '' OR tanggal <= :tglAkhir)
        """
    )
    suspend fun deleteSyncedInRange(
        jenisPenjualan: String,
        tglAwal: String,
        tglAkhir: String
    ): Int

    @androidx.room.Transaction
    suspend fun replaceSyncedInRange(
        jenisPenjualan: String,
        tglAwal: String,
        tglAkhir: String,
        items: List<PenjualanEntity>
    ) {
        deleteSyncedInRange(jenisPenjualan, tglAwal, tglAkhir)
        if (items.isNotEmpty()) {
            upsertAll(items.map { it.copy(localId = 0L, jenisPenjualan = jenisPenjualan) })
        }
    }

    @androidx.room.Transaction
    suspend fun replacePenjualanKayuInRange(
        tglAwal: String,
        tglAkhir: String,
        bundles: List<Pair<PenjualanEntity, List<PenjualanKayuLogDetailEntity>>>
    ) {
        deleteSyncedInRange(PenjualanJenis.KAYU.key, tglAwal, tglAkhir)
        bundles.forEach { (master, logs) ->
            val insertedMasterId = upsert(
                master.copy(
                    localId = 0L,
                    jenisPenjualan = PenjualanJenis.KAYU.key
                )
            )
            if (logs.isNotEmpty()) {
                insertKayuLogDetails(
                    logs.map { detail ->
                        detail.copy(
                            localId = 0L,
                            penjualanLocalId = insertedMasterId,
                            idJualServer = master.serverId
                        )
                    }
                )
            }
        }
    }

    @androidx.room.Transaction
    suspend fun replaceKayuLogDetailsForMaster(
        penjualanLocalId: Long,
        idJualServer: Long?,
        logs: List<PenjualanKayuLogDetailEntity>
    ) {
        deleteKayuLogDetailsForMaster(penjualanLocalId)
        if (logs.isNotEmpty()) {
            insertKayuLogDetails(
                logs.map { detail ->
                    detail.copy(
                        localId = 0L,
                        penjualanLocalId = penjualanLocalId,
                        idJualServer = idJualServer
                    )
                }
            )
        }
    }

    @Query("SELECT DISTINCT TRIM(operatorNama) FROM penjualan WHERE jenisPenjualan = :jenis AND TRIM(operatorNama) <> '' ORDER BY TRIM(operatorNama) ASC")
    suspend fun getDistinctOperatorsByJenis(jenis: String): List<String>

    @Query("SELECT TRIM(operatorNama) FROM penjualan WHERE jenisPenjualan = :jenis AND TRIM(operatorNama) <> '' ORDER BY COALESCE(serverId, 0) DESC, tanggal DESC, localId DESC LIMIT 1")
    suspend fun getLatestOperatorByJenis(jenis: String): String?

    @Query("SELECT kodeDokumen FROM penjualan WHERE jenisPenjualan = :jenis")
    suspend fun getAllKodeDokumenByJenis(jenis: String): List<String>

    @androidx.room.Transaction
    suspend fun savePenjualanKayuLocalWithDetails(
        master: PenjualanEntity,
        logs: List<PenjualanKayuLogDetailEntity>
    ): PenjualanEntity {
        val insertedId = upsert(master)
        val effectiveMasterId = if (master.localId > 0L) master.localId else insertedId
        deleteKayuLogDetailsForMaster(effectiveMasterId)
        if (logs.isNotEmpty()) {
            insertKayuLogDetails(
                logs.map { detail ->
                    detail.copy(
                        localId = 0L,
                        penjualanLocalId = effectiveMasterId,
                        idJualServer = master.serverId
                    )
                }
            )
        }
        return getById(effectiveMasterId) ?: master.copy(localId = effectiveMasterId)
    }
}

@Dao
interface GalaranDao {
    @Query(
        """
        SELECT * FROM galaran_palet
        WHERE (:tglAwal = '' OR tglPalet >= :tglAwal) AND (:tglAkhir = '' OR tglPalet <= :tglAkhir)
        ORDER BY tglPalet DESC, wk DESC, kodePalet DESC, localId DESC
        """
    )
    fun observePaletsInRange(tglAwal: String, tglAkhir: String): Flow<List<GalaranPaletEntity>>

    @Query("SELECT * FROM galaran_graji ORDER BY urutU1 ASC, kodePapan ASC, localId ASC")
    fun observeAllItems(): Flow<List<GalaranItemEntity>>

    @Query("SELECT * FROM galaran_palet WHERE localId = :localId LIMIT 1")
    suspend fun getPaletById(localId: Long): GalaranPaletEntity?

    @Query("SELECT * FROM galaran_palet WHERE serverId IS NOT NULL")
    suspend fun getAllWithServerId(): List<GalaranPaletEntity>

    @Query("SELECT * FROM galaran_palet WHERE syncStatus != 'SYNCED_LOCKED' ORDER BY updatedAtMs ASC")
    suspend fun getPendingPalets(): List<GalaranPaletEntity>

    @Query("SELECT * FROM galaran_graji WHERE paletLocalId = :paletLocalId ORDER BY urutU1 ASC, kodePapan ASC, localId ASC")
    suspend fun getItemsForPalet(paletLocalId: Long): List<GalaranItemEntity>

    @Query("SELECT kodePalet FROM galaran_palet")
    suspend fun getAllKodePalet(): List<String>

    @Query("SELECT DISTINCT admin FROM galaran_palet WHERE TRIM(admin) != '' ORDER BY admin ASC")
    suspend fun getDistinctAdmins(): List<String>

    @Query("SELECT admin FROM galaran_palet WHERE TRIM(admin) != '' ORDER BY COALESCE(serverId, localId) DESC LIMIT 1")
    suspend fun getLatestAdmin(): String?

    @Query(
        """
        SELECT p.admin FROM galaran_palet p
        INNER JOIN galaran_graji i ON i.paletLocalId = p.localId
        WHERE UPPER(TRIM(i.kayu)) = UPPER(TRIM(:kayu))
          AND TRIM(p.admin) != ''
        ORDER BY COALESCE(p.serverId, p.localId) DESC
        LIMIT 1
        """
    )
    suspend fun getLatestAdminByKayu(kayu: String): String?

    @Query("SELECT COALESCE(SUM(cbm), 0.0) FROM galaran_graji WHERE idLogServer = :idLog")
    suspend fun getSumCbmByLogId(idLog: Long): Double

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPalet(palet: GalaranPaletEntity): Long

    @Update
    suspend fun updatePalet(palet: GalaranPaletEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<GalaranItemEntity>)

    @Query("DELETE FROM galaran_graji WHERE paletLocalId = :paletLocalId")
    suspend fun deleteItemsForPalet(paletLocalId: Long)

    @Query("DELETE FROM galaran_graji WHERE paletLocalId = :paletLocalId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedItemsForPalet(paletLocalId: Long): Int

    @Query("DELETE FROM galaran_palet WHERE localId = :localId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedPalet(localId: Long): Int

    @Query("DELETE FROM galaran_graji WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedItems(): Int

    @Query("DELETE FROM galaran_palet WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedPalets(): Int

    @Query(
        """
        DELETE FROM galaran_palet
        WHERE syncStatus = 'SYNCED_LOCKED'
          AND (:tglAwal = '' OR tglPalet >= :tglAwal)
          AND (:tglAkhir = '' OR tglPalet <= :tglAkhir)
        """
    )
    suspend fun deleteSyncedPaletsInRange(
        tglAwal: String,
        tglAkhir: String
    ): Int

    @androidx.room.Transaction
    suspend fun replaceSyncedPaletsBatch(entries: List<Pair<GalaranPaletEntity, List<GalaranItemEntity>>>) {
        for ((palet, items) in entries) {
            val savedId = if (palet.localId > 0L) {
                updatePalet(palet)
                deleteItemsForPalet(palet.localId)
                palet.localId
            } else {
                insertPalet(palet)
            }
            if (items.isNotEmpty()) {
                insertItems(items.map { it.copy(localId = 0L, paletLocalId = savedId) })
            }
        }
    }

    @androidx.room.Transaction
    suspend fun replaceSyncedPaletsInRange(
        tglAwal: String,
        tglAkhir: String,
        entries: List<Pair<GalaranPaletEntity, List<GalaranItemEntity>>>
    ) {
        deleteSyncedPaletsInRange(tglAwal, tglAkhir)
        for ((palet, items) in entries) {
            val savedId = insertPalet(palet.copy(localId = 0L))
            if (items.isNotEmpty()) {
                insertItems(items.map { it.copy(localId = 0L, paletLocalId = savedId) })
            }
        }
    }
}

@Dao
interface PapanDao {
    @Query(
        """
        SELECT * FROM papan_palet
        WHERE papanType = :papanType
          AND (:tglAwal = '' OR tglFilter >= :tglAwal)
          AND (:tglAkhir = '' OR tglFilter <= :tglAkhir)
        ORDER BY tglDisplay DESC, wk DESC, kode DESC, localId DESC
        """
    )
    fun observePaletsInRange(
        papanType: String,
        tglAwal: String,
        tglAkhir: String
    ): Flow<List<PapanPaletEntity>>

    @Query("SELECT * FROM papan_graji ORDER BY urutU1 ASC, kodePapan ASC, localId ASC")
    fun observeAllItems(): Flow<List<PapanItemEntity>>

    @Query("SELECT * FROM papan_palet WHERE localId = :localId LIMIT 1")
    suspend fun getPaletById(localId: Long): PapanPaletEntity?

    @Query("SELECT * FROM papan_palet WHERE papanType = :papanType AND syncStatus != 'SYNCED_LOCKED' ORDER BY updatedAtMs ASC")
    suspend fun getPendingPalets(papanType: String): List<PapanPaletEntity>

    @Query("SELECT * FROM papan_graji WHERE paletLocalId = :paletLocalId ORDER BY urutU1 ASC, kodePapan ASC, localId ASC")
    suspend fun getItemsForPalet(paletLocalId: Long): List<PapanItemEntity>

    @Query("SELECT kode FROM papan_palet")
    suspend fun getAllKodePalet(): List<String>

    @Query("SELECT DISTINCT admin FROM papan_palet WHERE TRIM(admin) != '' ORDER BY admin ASC")
    suspend fun getDistinctAdmins(): List<String>

    @Query(
        """
        SELECT p.admin FROM papan_palet p
        INNER JOIN papan_graji i ON i.paletLocalId = p.localId
        WHERE UPPER(TRIM(i.kayu)) = UPPER(TRIM(:kayu))
          AND TRIM(p.admin) != ''
        ORDER BY COALESCE(p.serverId, p.localId) DESC
        LIMIT 1
        """
    )
    suspend fun getLatestAdminByKayu(kayu: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPalet(palet: PapanPaletEntity): Long

    @Update
    suspend fun updatePalet(palet: PapanPaletEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<PapanItemEntity>)

    @Query("DELETE FROM papan_graji WHERE paletLocalId = :paletLocalId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedItemsForPalet(paletLocalId: Long): Int

    @Query("DELETE FROM papan_palet WHERE localId = :localId AND syncStatus != 'SYNCED_LOCKED'")
    suspend fun deleteUnlockedPalet(localId: Long): Int

    @Query(
        """
        DELETE FROM papan_palet
        WHERE papanType = :papanType
          AND syncStatus = 'SYNCED_LOCKED'
          AND (:tglAwal = '' OR tglFilter >= :tglAwal)
          AND (:tglAkhir = '' OR tglFilter <= :tglAkhir)
        """
    )
    suspend fun deleteSyncedPaletsInRange(
        papanType: String,
        tglAwal: String,
        tglAkhir: String
    )

    @Query("DELETE FROM papan_graji WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedItems(): Int

    @Query("DELETE FROM papan_palet WHERE syncStatus = 'SYNCED_LOCKED'")
    suspend fun deleteAllSyncedPalets(): Int

    @androidx.room.Transaction
    suspend fun replaceSyncedPaletsInRange(
        papanType: String,
        tglAwal: String,
        tglAkhir: String,
        entries: List<Pair<PapanPaletEntity, List<PapanItemEntity>>>
    ) {
        deleteSyncedPaletsInRange(papanType, tglAwal, tglAkhir)
        for ((palet, items) in entries) {
            val savedId = insertPalet(palet.copy(localId = 0L, papanType = papanType))
            if (items.isNotEmpty()) {
                insertItems(items.map { it.copy(localId = 0L, paletLocalId = savedId) })
            }
        }
    }
}

@Dao
interface MdfTebalDao {
    @Query("SELECT * FROM mdf_tebal ORDER BY nama ASC, tebal ASC")
    fun observeAll(): Flow<List<MdfTebalEntity>>

    @Query("SELECT * FROM mdf_tebal ORDER BY nama ASC, tebal ASC")
    suspend fun getAll(): List<MdfTebalEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<MdfTebalEntity>)

    @Query("DELETE FROM mdf_tebal")
    suspend fun deleteAll()

    @androidx.room.Transaction
    suspend fun replaceAll(items: List<MdfTebalEntity>) {
        deleteAll()
        if (items.isNotEmpty()) upsertAll(items)
    }
}

@Dao
interface OvenDao {
    @Query(
        """
        SELECT * FROM oven_master
        WHERE (:tglAwal = '' OR tgl >= :tglAwal)
          AND (:tglAkhir = '' OR tgl <= :tglAkhir)
        ORDER BY tgl DESC, uNota DESC, uItem ASC, localId DESC
        """
    )
    fun observeMastersInRange(tglAwal: String, tglAkhir: String): Flow<List<OvenMasterEntity>>

    @Query("SELECT * FROM oven_detail ORDER BY idOven ASC, idPalet ASC, tValue ASC, localId ASC")
    fun observeAllDetails(): Flow<List<OvenDetailEntity>>

    @Query("SELECT * FROM oven_detail WHERE ovenLocalId = :ovenLocalId ORDER BY idPalet ASC, tValue ASC, localId ASC")
    suspend fun getDetailsForOven(ovenLocalId: Long): List<OvenDetailEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMaster(item: OvenMasterEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertDetails(items: List<OvenDetailEntity>)

    @Query(
        """
        DELETE FROM oven_master
        WHERE (:tglAwal = '' OR tgl >= :tglAwal)
          AND (:tglAkhir = '' OR tgl <= :tglAkhir)
        """
    )
    suspend fun deleteInRange(tglAwal: String, tglAkhir: String)

    @Query("DELETE FROM oven_detail")
    suspend fun deleteAllDetails(): Int

    @Query("DELETE FROM oven_master")
    suspend fun deleteAllMasters(): Int

    @androidx.room.Transaction
    suspend fun replaceInRange(
        tglAwal: String,
        tglAkhir: String,
        entries: List<Pair<OvenMasterEntity, List<OvenDetailEntity>>>
    ) {
        deleteInRange(tglAwal, tglAkhir)
        for ((master, details) in entries) {
            val savedId = insertMaster(master.copy(localId = 0L))
            if (details.isNotEmpty()) {
                insertDetails(details.map { it.copy(localId = 0L, ovenLocalId = savedId) })
            }
        }
    }
}

@Database(
    entities = [
        SessionAndConfigEntity::class,
        SupplierEntity::class,
        SepekanPeriodEntity::class,
        KayuMasukEntity::class,
        KayuLogEntity::class,
        KayuHargaEntity::class,
        KayuCbmEntity::class,
        PenerimaanEntity::class,
        PenerimaanDetailEntity::class,
        MdfTebalEntity::class,
        PenjualanEntity::class,
        PenjualanKayuLogDetailEntity::class,
        GalaranPaletEntity::class,
        GalaranItemEntity::class,
        PapanPaletEntity::class,
        PapanItemEntity::class,
        OvenMasterEntity::class,
        OvenDetailEntity::class
    ],
    version = 17,
    exportSchema = false
)
@TypeConverters(KayuTypeConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun sessionDao(): SessionDao
    abstract fun supplierDao(): SupplierDao
    abstract fun timberDao(): TimberDao
    abstract fun penerimaanDao(): PenerimaanDao
    abstract fun mdfTebalDao(): MdfTebalDao
    abstract fun penjualanDao(): PenjualanDao
    abstract fun galaranDao(): GalaranDao
    abstract fun papanDao(): PapanDao
    abstract fun ovenDao(): OvenDao

    /**
     * Menghapus seluruh cache data hasil unduhan server (baris `SYNCED_LOCKED`, master supplier,
     * periode sepekan, katalog ketebalan MDF, dan cache oven) dalam satu transaksi atomik saat
     * terjadi pergantian server (`Server Online` <-> `Lokal PC`), sambil menjaga `session_and_config`
     * dan draf lokal yang belum terkirim (`LOCAL_DRAFT` / `READY_TO_SYNC`).
     */
    suspend fun clearServerCachedData() {
        withTransaction {
            timberDao().deleteAllSyncedLogs()
            timberDao().deleteAllSyncedNotas()
            timberDao().deleteAllKayuHarga()
            timberDao().deleteAllKayuCbm()
            penerimaanDao().deleteAllSyncedDetails()
            penerimaanDao().deleteAllSyncedPenerimaan()
            penjualanDao().deleteAllSyncedKayuLogDetails()
            penjualanDao().deleteAllSyncedPenjualan()
            galaranDao().deleteAllSyncedItems()
            galaranDao().deleteAllSyncedPalets()
            papanDao().deleteAllSyncedItems()
            papanDao().deleteAllSyncedPalets()
            ovenDao().deleteAllDetails()
            ovenDao().deleteAllMasters()
            mdfTebalDao().deleteAll()
            supplierDao().clearSuppliers()
            supplierDao().clearPeriods()
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        val MIGRATION_11_12 = object : Migration(11, 12) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE kayu_log ADD COLUMN uidMatitem TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE kayu_log ADD COLUMN fcode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE kayu_log ADD COLUMN kode TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE kayu_log ADD COLUMN keterangan TEXT NOT NULL DEFAULT ''")
                db.execSQL(
                    """
                    UPDATE kayu_log
                    SET uidMatitem = CAST(COALESCE(serverId, localId) AS TEXT),
                        fcode = CASE
                            WHEN TRIM(nomerBarcode) = '' THEN ''
                            ELSE LTRIM(TRIM(nomerBarcode), '0')
                        END,
                        kode = 'KB/' || CAST(COALESCE(serverId, localId) AS TEXT),
                        keterangan = COALESCE((
                            SELECT 'Fungsi: ' || TRIM(m.namaSup) || char(10) ||
                                   'Disimpan: ' || CASE
                                       WHEN UPPER(TRIM(m.gudang)) IN ('GALARAN', 'KARANG ANYAR') THEN 'KARANG ANYAR'
                                       ELSE 'KECAPI'
                                   END || char(10) ||
                                   'Dibongkar: ' || TRIM(m.lokasi) || char(10) ||
                                   'Beli dari: ' || TRIM(m.namaSup)
                            FROM kayu_masuk m
                            WHERE m.localId = kayu_log.notaLocalId
                        ), '')
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    UPDATE kayu_masuk
                    SET jmlPcs = (SELECT COUNT(*) FROM kayu_log WHERE kayu_log.notaLocalId = kayu_masuk.localId),
                        totalCbm = COALESCE((SELECT ROUND(SUM(cbmLog), 3) FROM kayu_log WHERE kayu_log.notaLocalId = kayu_masuk.localId), 0.0),
                        totalRp = COALESCE((SELECT SUM(rpBeli) FROM kayu_log WHERE kayu_log.notaLocalId = kayu_masuk.localId), 0.0)
                    WHERE EXISTS (SELECT 1 FROM kayu_log WHERE kayu_log.notaLocalId = kayu_masuk.localId)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_12_13 = object : Migration(12, 13) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE kayu_log ADD COLUMN rpJual REAL NOT NULL DEFAULT 0.0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS kayu_harga (
                        kayu TEXT NOT NULL,
                        tipe TEXT NOT NULL,
                        hargaBeli REAL NOT NULL DEFAULT 0.0,
                        hargaJual REAL NOT NULL DEFAULT 0.0,
                        PRIMARY KEY(kayu, tipe)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_13_14 = object : Migration(13, 14) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS kayu_cbm (
                        d REAL NOT NULL,
                        p REAL NOT NULL,
                        cbm REAL NOT NULL DEFAULT 0.0,
                        PRIMARY KEY(d, p)
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_14_15 = object : Migration(14, 15) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE penjualan ADD COLUMN tglGraji TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE penjualan ADD COLUMN lokasiGraji TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE penjualan ADD COLUMN gudang TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE penjualan ADD COLUMN idPeng INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS penjualan_kayu_log (
                        localId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        serverId INTEGER,
                        penjualanLocalId INTEGER NOT NULL,
                        idJualServer INTEGER,
                        kodeLog TEXT NOT NULL,
                        diameter REAL NOT NULL,
                        panjang REAL NOT NULL,
                        cbmLog REAL NOT NULL,
                        tipeLog TEXT NOT NULL,
                        kayu TEXT NOT NULL,
                        rpJual REAL NOT NULL,
                        FOREIGN KEY(penjualanLocalId) REFERENCES penjualan(localId) ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS index_penjualan_kayu_log_penjualanLocalId ON penjualan_kayu_log(penjualanLocalId)")
                db.execSQL("CREATE INDEX IF NOT EXISTS index_penjualan_kayu_log_idJualServer ON penjualan_kayu_log(idJualServer)")
            }
        }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE kayu_log ADD COLUMN kategori TEXT NOT NULL DEFAULT '-'")
            }
        }

        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE galaran_graji ADD COLUMN idLogServer INTEGER")
                db.execSQL("ALTER TABLE galaran_graji ADD COLUMN kodeLog TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE galaran_graji ADD COLUMN pJadi REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE galaran_graji ADD COLUMN lJadi REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE galaran_graji ADD COLUMN tJadi REAL NOT NULL DEFAULT 0.0")
            }
        }

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "kayu_karanganyar.db"
                )
                    .addMigrations(
                        MIGRATION_11_12,
                        MIGRATION_12_13,
                        MIGRATION_13_14,
                        MIGRATION_14_15,
                        MIGRATION_15_16,
                        MIGRATION_16_17
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
