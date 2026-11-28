package app.declic.service

import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.ParcelFileDescriptor
import app.declic.data.DomainCatalog
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.Policy
import app.declic.model.WebCategory
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * Filtre web local, sans serveur externe : un "VPN" qui n'intercepte que les requêtes DNS.
 * Les domaines des catégories bloquées (ou dont la limite du jour est atteinte) répondent
 * "n'existe pas", dans tous les navigateurs et toutes les apps. Le reste du trafic ne passe
 * jamais par Déclic.
 */
class DnsVpnService : VpnService() {

    companion object {
        private const val ACTION_STOP = "app.declic.vpn.STOP"
        private const val VPN_ADDR = "10.111.222.1"
        private const val DNS_ADDR = "10.111.222.2"
        private val UPSTREAMS = listOf("1.1.1.1", "8.8.8.8")

        @Volatile
        var running = false
            private set

        fun start(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, DnsVpnService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.startService(Intent(ctx, DnsVpnService::class.java).setAction(ACTION_STOP)) }
        }
    }

    private var iface: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var pool: ExecutorService? = null
    private var out: FileOutputStream? = null

    @Volatile
    private var blockedCache: Pair<Long, Set<WebCategory>> = 0L to emptySet()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Services.init(this)
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        if (iface == null) establish()
        return START_STICKY
    }

    override fun onRevoke() {
        shutdown()
        // Un autre VPN (NordVPN, etc.) a pris la place : Android n'en autorise qu'un à la fois.
        app.declic.work.Notifier.alert(
            this, 3001, "Filtre web coupé",
            "Un autre VPN a pris la place du filtre (Android n'en accepte qu'un). Déclic passe en mode compatible : les sites restent bloqués dans les navigateurs, et le filtre se réactivera quand ton autre VPN sera coupé."
        )
        super.onRevoke()
    }

    override fun onDestroy() {
        shutdown()
        super.onDestroy()
    }

    private fun establish() {
        val builder = Builder()
            .setSession("Déclic, filtre web")
            .addAddress(VPN_ADDR, 32)
            .addDnsServer(DNS_ADDR)
            .addRoute(DNS_ADDR, 32)
            .setBlocking(true)
        runCatching { builder.addDisallowedApplication(packageName) }
        val pfd = runCatching { builder.establish() }.getOrNull() ?: return
        iface = pfd
        out = FileOutputStream(pfd.fileDescriptor)
        pool = Executors.newFixedThreadPool(4)
        running = true
        reader = Thread({ loop(pfd) }, "declic-dns").also { it.start() }
    }

    private fun shutdown() {
        running = false
        runCatching { iface?.close() }
        iface = null
        reader?.interrupt()
        reader = null
        pool?.shutdownNow()
        pool = null
        out = null
    }

    private fun loop(pfd: ParcelFileDescriptor) {
        val input = FileInputStream(pfd.fileDescriptor)
        val buf = ByteArray(32_767)
        while (running) {
            val n = try {
                input.read(buf)
            } catch (e: Exception) {
                break
            }
            if (n <= 0) continue
            runCatching { handle(buf.copyOf(n)) }
        }
    }

    private fun blocked(): Set<WebCategory> {
        val now = System.currentTimeMillis()
        val c = blockedCache
        if (now - c.first < 3_000) return c.second
        val set = Policy.blockedWebCategories(Store.value, now)
        blockedCache = now to set
        return set
    }

    private fun handle(pkt: ByteArray) {
        if (pkt.size < 28) return
        if ((pkt[0].toInt() shr 4) != 4) return // IPv4 uniquement
        val ihl = (pkt[0].toInt() and 0x0F) * 4
        if (pkt[9].toInt() != 17) return // UDP
        if (pkt.size < ihl + 8) return
        val dstPort = ((pkt[ihl + 2].toInt() and 0xFF) shl 8) or (pkt[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return
        val dns = pkt.copyOfRange(ihl + 8, pkt.size)
        val name = Dns.queryName(dns)
        val cat = DomainCatalog.categoryOf(name)
        if (cat != null && cat in blocked()) {
            write(Dns.udpReply(pkt, ihl, Dns.nxdomain(dns)))
            if (name != null) GuardService.onDnsBlocked(name, cat)
            return
        }
        pool?.execute { forward(pkt, ihl, dns) }
    }

    private fun forward(pkt: ByteArray, ihl: Int, dns: ByteArray) {
        for (up in UPSTREAMS) {
            try {
                DatagramSocket().use { sock ->
                    protect(sock)
                    sock.soTimeout = 4_000
                    sock.send(DatagramPacket(dns, dns.size, InetAddress.getByName(up), 53))
                    val rb = ByteArray(4_096)
                    val rp = DatagramPacket(rb, rb.size)
                    sock.receive(rp)
                    write(Dns.udpReply(pkt, ihl, rb.copyOf(rp.length)))
                }
                return
            } catch (_: Exception) {
                // on essaie le serveur suivant
            }
        }
    }

    private fun write(packet: ByteArray) {
        val o = out ?: return
        synchronized(o) { runCatching { o.write(packet) } }
    }
}

object Dns {
    fun queryName(dns: ByteArray): String? {
        if (dns.size < 13) return null
        val sb = StringBuilder()
        var i = 12
        var guard = 0
        while (i < dns.size && guard++ < 64) {
            val len = dns[i].toInt() and 0xFF
            if (len == 0) break
            if (len and 0xC0 != 0) return null
            if (i + 1 + len > dns.size) return null
            if (sb.isNotEmpty()) sb.append('.')
            sb.append(String(dns, i + 1, len, Charsets.US_ASCII))
            i += 1 + len
        }
        return sb.toString().lowercase().ifEmpty { null }
    }

    /** Réponse "domaine inexistant" construite à partir de la question. */
    fun nxdomain(q: ByteArray): ByteArray {
        var i = 12
        while (i < q.size && (q[i].toInt() and 0xFF) != 0) i += 1 + (q[i].toInt() and 0xFF)
        val end = minOf(q.size, i + 1 + 4)
        val r = q.copyOf(end)
        r[2] = (0x80 or (q[2].toInt() and 0x79)).toByte() // QR=1, opcode et RD recopiés
        r[3] = 0x83.toByte() // RA=1, RCODE=3 (NXDOMAIN)
        r[4] = 0; r[5] = 1 // 1 question
        for (k in 6..11) r[k] = 0
        return r
    }

    /** Emballe une réponse DNS dans un paquet IPv4/UDP inverse de la requête. */
    fun udpReply(orig: ByteArray, ihl: Int, payload: ByteArray): ByteArray {
        val total = 20 + 8 + payload.size
        val o = ByteArray(total)
        o[0] = 0x45
        o[1] = 0
        o[2] = (total shr 8).toByte(); o[3] = total.toByte()
        o[4] = orig[4]; o[5] = orig[5]
        o[6] = 0x40; o[7] = 0
        o[8] = 64
        o[9] = 17
        System.arraycopy(orig, 16, o, 12, 4) // src = ancienne destination
        System.arraycopy(orig, 12, o, 16, 4) // dst = ancienne source
        val cs = checksum(o, 0, 20)
        o[10] = (cs shr 8).toByte(); o[11] = cs.toByte()
        o[20] = orig[ihl + 2]; o[21] = orig[ihl + 3] // port source = 53
        o[22] = orig[ihl]; o[23] = orig[ihl + 1]     // port destination = port client
        val udpLen = 8 + payload.size
        o[24] = (udpLen shr 8).toByte(); o[25] = udpLen.toByte()
        o[26] = 0; o[27] = 0 // checksum UDP facultatif en IPv4
        System.arraycopy(payload, 0, o, 28, payload.size)
        return o
    }

    private fun checksum(b: ByteArray, off: Int, len: Int): Int {
        var sum = 0L
        var i = off
        while (i < off + len) {
            val word = ((b[i].toInt() and 0xFF) shl 8) or (b[i + 1].toInt() and 0xFF)
            sum += word
            i += 2
        }
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }
}
