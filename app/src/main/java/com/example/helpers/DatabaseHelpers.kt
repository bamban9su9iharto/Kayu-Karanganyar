package com.example.helpers

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.util.Log
import com.example.data.local.SessionDao
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.ConnectException
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Proxy
import java.net.Socket
import java.net.SocketTimeoutException
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.Statement

/**
 * ============================================================================
 * KATEGORI 1: HELPER DATABASE & KONEKSI SMART LAN/WAN + PORT KNOCKING
 * Seluruh fungsi koneksi, query tunggal (selQr), query multi-kolom (selQry),
 * eksekusi SQL (execSql), transaksi, dan manajemen tiket Mikrotik 8 jam
 * dikumpulkan di sini agar dapat dipakai bersama di seluruh modul project.
 * ============================================================================
 */
object DatabaseHelpers {

    private const val TAG = "DatabaseHelpers"

    // Kredensial & alamat server MySQL PT Pijar Sukma
    private const val DB_USER = "a1"
    private const val DB_PASS = "lorelab"

    private const val LAN_HOST = "192.168.0.1"
    private const val LAN_PORT = 3306
    private const val LAN_SUBNET_PREFIX = "192.168.0."

    private const val WAN_HOST = "210.87.88.182"
    private const val WAN_PORT = 12321
    private val KNOCK_PORTS = listOf(7000, 8000, 9000)

    // Masa berlaku tiket akses jaringan Mikrotik = 8 jam; diperbarui otomatis pada 7 jam 30 menit (30 menit sebelum habis)
    const val KNOCK_TICKET_VALIDITY_MS: Long = 8L * 60L * 60L * 1000L
    const val KNOCK_RENEWAL_THRESHOLD_MS: Long = (7L * 60L + 30L) * 60L * 1000L

    enum class NetworkRouteMode {
        LAN_DIRECT,
        WAN_KNOCKED,
        OFFLINE
    }

    data class ConnectionProbeResult(
        val routeMode: NetworkRouteMode = NetworkRouteMode.OFFLINE,
        val activeIpAddress: String? = null,
        val knockTicketRemainingMs: Long = 0L,
        val detailMessage: String = "Offline",
        val knockDiagnosticLog: String = ""
    )

    data class DbOpenResult(
        val connection: Connection?,
        val routeMode: NetworkRouteMode,
        val errorMessage: String? = null
    )

    data class ExecResult(
        val success: Boolean,
        val affectedRows: Int = 0,
        val generatedId: Long? = null,
        val errorMessage: String? = null
    )

    // Mutex untuk menjamin port knocking 7000 -> 8000 -> 9000 selalu berjalan berurutan (tidak paralel)
    private val knockMutex = Mutex()

    @Volatile
    private var lastKnockDiagnosticLog: String = "Belum ada aktivitas Port Knocking."

    /**
     * Memeriksa apakah perangkat memiliki akses internet / jaringan aktif.
     */
    fun hasActiveNetwork(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
    }

    /**
     * Mengambil IPv4 aktif perangkat saat ini untuk mendeteksi subnet lokal 192.168.0.x.
     */
    fun getDeviceIpv4Address(): String? {
        return try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        if (ip.startsWith(LAN_SUBNET_PREFIX)) return ip
                    }
                }
            }
            // Fallback ke IPv4 non-loopback pertama jika bukan subnet 192.168.0.x
            val retryInterfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            for (intf in retryInterfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        } catch (e: Exception) {
            Log.w(TAG, "Gagal membaca IP perangkat: ${e.message}")
            null
        }
    }

    /**
     * Tahap 1 Pengujian LAN: memeriksa keterjangkauan socket 192.168.0.1:3306.
     * Diuji apabila perangkat berada di subnet 192.168.0.x ATAU menggunakan IP emulator NAT (10.0.2.x)
     * yang mungkin berada di PC jaringan pabrik. Tidak membuang waktu jika hanya data seluler.
     */
    suspend fun isLanDatabaseReachable(context: Context? = null): Boolean = withContext(Dispatchers.IO) {
        val localIp = getDeviceIpv4Address()
        val isCellularOnly = context?.let { ctx ->
            val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            val caps = cm?.getNetworkCapabilities(cm.activeNetwork)
            caps != null &&
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                !caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        } ?: false

        val shouldProbeLanSocket = localIp?.startsWith(LAN_SUBNET_PREFIX) == true ||
            (!isCellularOnly && localIp?.startsWith("10.0.2.") == true)

        if (!shouldProbeLanSocket) {
            return@withContext false
        }
        return@withContext try {
            Socket(Proxy.NO_PROXY).use { socket ->
                socket.connect(InetSocketAddress(LAN_HOST, LAN_PORT), 700)
                true
            }
        } catch (e: Exception) {
            Log.d(TAG, "LAN 192.168.0.1:3306 tidak terjangkau (${e.message}), failover ke WAN.")
            false
        }
    }

    /**
     * Mengeksekusi Mikrotik Port Knocking secara berurutan ke port 7000 -> 8000 -> 9000
     * menggunakan socket TCP langsung (Proxy.NO_PROXY) dengan timeout 1 detik per port
     * (setara `curl -m 1 http://210.87.88.182:7000` dst), plus jeda antar port agar rule Mikrotik
     * menerima urutan paket secara akurat.
     */
    suspend fun performWanPortKnocking(): Boolean = withContext(Dispatchers.IO) {
        val logBuilder = StringBuilder()
        var reachedNetwork = false

        for ((index, port) in KNOCK_PORTS.withIndex()) {
            val startMs = System.currentTimeMillis()
            try {
                Socket(Proxy.NO_PROXY).use { socket ->
                    socket.connect(InetSocketAddress(WAN_HOST, port), 1000)
                    // Jika firewall/server merespons ACK, kirim HTTP GET ringan seperti curl
                    runCatching {
                        socket.soTimeout = 400
                        val req = "GET / HTTP/1.0\r\nHost: $WAN_HOST:$port\r\nConnection: close\r\n\r\n"
                        socket.getOutputStream().write(req.toByteArray(Charsets.US_ASCII))
                        socket.getOutputStream().flush()
                    }
                }
                reachedNetwork = true
                logBuilder.append("Port $port: ACK (${System.currentTimeMillis() - startMs}ms)")
            } catch (e: SocketTimeoutException) {
                // Firewall Mikrotik umumnya DROP paket knock -> SYN terkirim dan timeout 1000ms adalah normal
                reachedNetwork = true
                logBuilder.append("Port $port: SYN terkirim / drop timeout (${System.currentTimeMillis() - startMs}ms)")
            } catch (e: ConnectException) {
                // RST dari router -> paket SYN tetap sampai ke tujuan
                reachedNetwork = true
                logBuilder.append("Port $port: SYN terkirim / RST (${System.currentTimeMillis() - startMs}ms)")
            } catch (e: IOException) {
                logBuilder.append("Port $port: GAGAL (${e.javaClass.simpleName}: ${e.message})")
            }
            if (index < KNOCK_PORTS.lastIndex) {
                logBuilder.append(" | ")
                delay(150L)
            }
        }

        if (reachedNetwork) {
            // Beri waktu Mikrotik menuliskan IP sumber ke address-list sebelum membuka port 12321
            delay(350L)
        }
        lastKnockDiagnosticLog = logBuilder.toString()
        Log.i(TAG, "Hasil Port Knocking: $lastKnockDiagnosticLog")
        reachedNetwork
    }

    /**
     * Memastikan tiket komunikasi WAN MySQL (berlaku 8 jam) masih aktif.
     * Dijaga dengan `knockMutex` sehingga dua coroutine tidak pernah mengetuk port bersamaan.
     */
    suspend fun ensureWanKnockTicket(
        sessionDao: SessionDao,
        forceKnock: Boolean = false
    ): Long = knockMutex.withLock {
        withContext(Dispatchers.IO) {
            val config = sessionDao.getConfig()
            val lastKnock = config?.lastWanKnockEpochMs ?: 0L
            val now = System.currentTimeMillis()
            val elapsed = now - lastKnock

            if (forceKnock || lastKnock == 0L || elapsed >= KNOCK_RENEWAL_THRESHOLD_MS) {
                Log.i(TAG, "Mengeksekusi Port Knocking 7000 -> 8000 -> 9000 (force=$forceKnock)...")
                val ok = performWanPortKnocking()
                if (ok) {
                    val finishedAt = System.currentTimeMillis()
                    sessionDao.updateWanKnockTimestamp(finishedAt)
                    return@withContext KNOCK_TICKET_VALIDITY_MS
                }
                return@withContext 0L
            }

            val remaining = (KNOCK_TICKET_VALIDITY_MS - elapsed).coerceAtLeast(0L)
            return@withContext remaining
        }
    }

    /**
     * Menghitung sisa waktu (ms) menuju jadwal perpanjangan akses otomatis sebelum batas 8 jam.
     * Jika <= 0, sistem wajib langsung menjalankan perpanjangan secara transparan di latar belakang.
     */
    suspend fun millisUntilNextWanRenewal(sessionDao: SessionDao): Long = withContext(Dispatchers.IO) {
        val lastKnock = sessionDao.getConfig()?.lastWanKnockEpochMs ?: 0L
        if (lastKnock <= 0L) return@withContext 0L
        val elapsed = System.currentTimeMillis() - lastKnock
        (KNOCK_RENEWAL_THRESHOLD_MS - elapsed).coerceAtLeast(0L)
    }

    /**
     * Menguji jalur koneksi optimal dan mengembalikan status ramah pengguna (tanpa istilah teknis).
     */
    suspend fun probeNetworkRoute(
        context: Context,
        sessionDao: SessionDao
    ): ConnectionProbeResult = withContext(Dispatchers.IO) {
        val ip = getDeviceIpv4Address()
        if (!hasActiveNetwork(context)) {
            return@withContext ConnectionProbeResult(
                routeMode = NetworkRouteMode.OFFLINE,
                activeIpAddress = ip,
                knockTicketRemainingMs = 0L,
                detailMessage = "Offline",
                knockDiagnosticLog = lastKnockDiagnosticLog
            )
        }

        if (isLanDatabaseReachable(context)) {
            return@withContext ConnectionProbeResult(
                routeMode = NetworkRouteMode.LAN_DIRECT,
                activeIpAddress = ip,
                knockTicketRemainingMs = KNOCK_TICKET_VALIDITY_MS,
                detailMessage = "Jaringan Kantor",
                knockDiagnosticLog = "Jalur kantor aktif"
            )
        }

        val remaining = ensureWanKnockTicket(sessionDao, forceKnock = false)
        return@withContext ConnectionProbeResult(
            routeMode = NetworkRouteMode.WAN_KNOCKED,
            activeIpAddress = ip,
            knockTicketRemainingMs = remaining,
            detailMessage = "Terhubung Online",
            knockDiagnosticLog = lastKnockDiagnosticLog
        )
    }

    /**
     * Helper `openDB`: Membuka koneksi database server secara pintar.
     * Prioritas 1 -> Jaringan lokal kantor.
     * Prioritas 2 -> Jaringan luar setelah memastikan akses 8 jam aktif dan diperpanjang otomatis sebelum habis.
     */
    suspend fun openDB(
        context: Context,
        sessionDao: SessionDao,
        databaseName: String = "produksi"
    ): DbOpenResult = withContext(Dispatchers.IO) {
        if (!hasActiveNetwork(context)) {
            return@withContext DbOpenResult(
                connection = null,
                routeMode = NetworkRouteMode.OFFLINE,
                errorMessage = "Perangkat sedang offline. Data tetap tersimpan aman di perangkat."
            )
        }

        return@withContext try {
            Class.forName("com.mysql.jdbc.Driver")
            DriverManager.setLoginTimeout(8)

            val useLan = isLanDatabaseReachable(context)
            val routeMode = if (useLan) NetworkRouteMode.LAN_DIRECT else NetworkRouteMode.WAN_KNOCKED
            val host = if (useLan) LAN_HOST else WAN_HOST
            val port = if (useLan) LAN_PORT else WAN_PORT

            if (!useLan) {
                ensureWanKnockTicket(sessionDao, forceKnock = false)
            }

            val jdbcUrl =
                "jdbc:mysql://$host:$port/$databaseName" +
                    "?useSSL=false&verifyServerCertificate=false&zeroDateTimeBehavior=convertToNull&connectTimeout=6000&socketTimeout=10000&useUnicode=true&characterEncoding=UTF-8&autoReconnect=false"

            val conn = try {
                DriverManager.getConnection(jdbcUrl, DB_USER, DB_PASS)
            } catch (firstEx: Exception) {
                if (firstEx is CancellationException) throw firstEx
                if (!useLan) {
                    Log.w(TAG, "Koneksi gagal (${firstEx.message}), memperbarui akses jaringan secara otomatis.")
                    ensureWanKnockTicket(sessionDao, forceKnock = true)
                    DriverManager.getConnection(jdbcUrl, DB_USER, DB_PASS)
                } else {
                    throw firstEx
                }
            }

            DbOpenResult(connection = conn, routeMode = routeMode)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "openDB gagal untuk database=$databaseName: ${e.message} | Knock=$lastKnockDiagnosticLog", e)
            DbOpenResult(
                connection = null,
                routeMode = NetworkRouteMode.OFFLINE,
                errorMessage = "Tidak dapat terhubung ke server perusahaan. Periksa koneksi internet Anda."
            )
        }
    }

    /**
     * Helper `selQr`: Menjalankan query SQL dan mengembalikan nilai kolom tunggal (baris 1 kolom 1)
     * sebagai String, atau null jika data tidak ditemukan / koneksi gagal.
     */
    suspend fun selQr(
        context: Context,
        sessionDao: SessionDao,
        databaseName: String,
        sql: String,
        params: List<Any?> = emptyList()
    ): String? = withContext(Dispatchers.IO) {
        val dbResult = openDB(context, sessionDao, databaseName)
        val conn = dbResult.connection ?: return@withContext null
        try {
            conn.use { c ->
                c.prepareStatement(sql).use { stmt ->
                    bindParameters(stmt, params)
                    stmt.executeQuery().use { rs ->
                        if (rs.next()) rs.getString(1) else null
                    }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "selQr error: ${e.message}", e)
            null
        }
    }

    /**
     * Helper `selQry`: Menjalankan query SQL dan mengembalikan daftar baris multi-kolom
     * dengan format `List<Map<String, String>>` berdasarkan alias kolom (`columnLabel`).
     */
    suspend fun selQry(
        context: Context,
        sessionDao: SessionDao,
        databaseName: String,
        sql: String,
        params: List<Any?> = emptyList()
    ): Result<List<Map<String, String>>> = withContext(Dispatchers.IO) {
        val dbResult = openDB(context, sessionDao, databaseName)
        val conn = dbResult.connection
            ?: return@withContext Result.failure(IllegalStateException(dbResult.errorMessage ?: "Offline"))

        return@withContext try {
            val rows = mutableListOf<Map<String, String>>()
            conn.use { c ->
                c.prepareStatement(sql).use { stmt ->
                    bindParameters(stmt, params)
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
            }
            Result.success(rows)
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "selQry error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Helper `execSql`: Mengeksekusi perintah INSERT, UPDATE, atau DELETE secara terparameterisasi.
     * Mengembalikan jumlah baris terdampak dan `generatedId` (jika AUTO_INCREMENT).
     */
    suspend fun execSql(
        context: Context,
        sessionDao: SessionDao,
        databaseName: String,
        sql: String,
        params: List<Any?> = emptyList()
    ): ExecResult = withContext(Dispatchers.IO) {
        val dbResult = openDB(context, sessionDao, databaseName)
        val conn = dbResult.connection
            ?: return@withContext ExecResult(false, errorMessage = dbResult.errorMessage ?: "Offline")

        return@withContext try {
            conn.use { c ->
                c.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS).use { stmt ->
                    bindParameters(stmt, params)
                    val count = stmt.executeUpdate()
                    val genId = stmt.generatedKeys.use { keys ->
                        if (keys.next()) keys.getLong(1) else null
                    }
                    ExecResult(success = true, affectedRows = count, generatedId = genId)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "execSql error: ${e.message}", e)
            ExecResult(success = false, errorMessage = e.localizedMessage ?: "Eksekusi SQL gagal")
        }
    }

    /**
     * Helper `execTransaction`: Membungkus rangkaian INSERT/DELETE master-detail dalam satu transaksi atomik.
     */
    suspend fun <T> execTransaction(
        context: Context,
        sessionDao: SessionDao,
        databaseName: String,
        block: (Connection) -> T
    ): Result<T> = withContext(Dispatchers.IO) {
        val dbResult = openDB(context, sessionDao, databaseName)
        val conn = dbResult.connection
            ?: return@withContext Result.failure(IllegalStateException(dbResult.errorMessage ?: "Offline"))

        return@withContext try {
            conn.use { c ->
                c.autoCommit = false
                try {
                    val result = block(c)
                    c.commit()
                    Result.success(result)
                } catch (inner: Exception) {
                    if (inner is CancellationException) throw inner
                    runCatching { c.rollback() }
                    throw inner
                } finally {
                    runCatching { c.autoCommit = true }
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.e(TAG, "execTransaction error: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Mengisi parameter PreparedStatement secara aman untuk mencegah SQL Injection.
     */
    fun bindParameters(stmt: PreparedStatement, params: List<Any?>) {
        params.forEachIndexed { index, value ->
            val pos = index + 1
            when (value) {
                null -> stmt.setObject(pos, null)
                is Int -> stmt.setInt(pos, value)
                is Long -> stmt.setLong(pos, value)
                is Double -> stmt.setDouble(pos, value)
                is Float -> stmt.setFloat(pos, value)
                is Boolean -> stmt.setBoolean(pos, value)
                else -> stmt.setString(pos, value.toString())
            }
        }
    }
}
