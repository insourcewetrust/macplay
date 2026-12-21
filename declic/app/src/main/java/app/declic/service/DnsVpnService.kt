package app.declic.service

import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.DnsResolver
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import androidx.annotation.RequiresApi
import app.declic.data.DomainCatalog
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.Policy
import app.declic.model.WebCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * Filtre web local, sans serveur à nous ni service tiers : un "VPN" qui n'intercepte que les requêtes DNS.
 * Les domaines des catégories bloquées (ou dont la limite du jour est atteinte) répondent
 * "n'existe pas". Les autres requêtes sont confiées à Android, qui les résout comme il l'aurait fait
 * sans Déclic (ta box, ton opérateur ou ton DNS privé). Le reste du trafic ne passe jamais par Déclic.
 *
 * Les apps déjà gérées par Déclic (limitées, exclues, essentielles, pass en cours) sont laissées
 * en dehors du filtre, sauf les navigateurs : voir [Policy.appsOutsideFilter].
 */
class DnsVpnService : VpnService() {

    companion object {
        private const val ACTION_STOP = "app.declic.vpn.STOP"
        private const val VPN_ADDR = "10.111.222.1"
        private const val DNS_ADDR = "10.111.222.2"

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

    /**
     * Un tunnel et son lecteur. Le lecteur attend à la fois un paquet et un signal d'arrêt, et c'est lui
     * seul qui ferme le tunnel : on peut donc en ouvrir un nouveau et fermer l'ancien sans risque.
     */
    private inner class Tunnel(private val pfd: ParcelFileDescriptor) {
        private val stopPipe = Os.pipe()
        private val out = FileOutputStream(pfd.fileDescriptor)
        private var closed = false

        fun start() = Thread({ loop() }, "declic-dns").start()

        /** Demande l'arrêt : le lecteur se réveille, sort de sa boucle et ferme tout. */
        @Synchronized
        fun stop() {
            if (!closed) runCatching { Os.write(stopPipe[1], byteArrayOf(1), 0, 1) }
        }

        @Synchronized
        fun write(packet: ByteArray) {
            if (!closed) runCatching { out.write(packet) }
        }

        private fun loop() {
            val input = FileInputStream(pfd.fileDescriptor)
            val buf = ByteArray(32_767)
            val tun = StructPollfd().apply { fd = pfd.fileDescriptor; events = OsConstants.POLLIN.toShort() }
            val stop = StructPollfd().apply { fd = stopPipe[0]; events = OsConstants.POLLIN.toShort() }
            try {
                while (true) {
                    Os.poll(arrayOf(tun, stop), -1)
                    if (stop.revents.toInt() != 0) break
                    if (tun.revents.toInt() and OsConstants.POLLIN == 0) {
                        if (tun.revents.toInt() != 0) break // tunnel fermé par Android
                        continue
                    }
                    val n = input.read(buf)
                    if (n > 0) runCatching { handle(this, buf.copyOf(n)) }
                }
            } catch (_: Exception) {
                // tunnel coupé par Android (autre VPN, autorisation retirée)
            } finally {
                close()
                ended(this)
            }
        }

        @Synchronized
        private fun close() {
            closed = true
            runCatching { pfd.close() }
            runCatching { Os.close(stopPipe[0]) }
            runCatching { Os.close(stopPipe[1]) }
        }
    }

    private var tunnel: Tunnel? = null
    /** Apps laissées hors du filtre dans le tunnel en cours. */
    private var outside: Set<String> = emptySet()

    private val pool = Executors.newFixedThreadPool(4)
    /** Une réponse peut arriver après l'arrêt du service : on l'ignore au lieu de planter. */
    private val safePool = Executor { r -> runCatching { pool.execute { runCatching { r.run() } } } }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var watcher: Job? = null

    @Volatile
    private var blockedCache: Pair<Long, Set<WebCategory>> = 0L to emptySet()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        Services.init(this)
        if (intent?.action == ACTION_STOP) {
            shutdown()
            stopSelf()
            return START_NOT_STICKY
        }
        establish(force = false)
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
        scope.cancel()
        pool.shutdownNow()
        super.onDestroy()
    }

    private fun appsOutside(): Set<String> = Policy.appsOutsideFilter(Store.value, { Services.usage.isBrowser(it) || it in GuardService.URL_BARS })

    /** Ouvre le tunnel. [force] : le remplace s'il existe déjà (la liste des apps à filtrer a changé). */
    @Synchronized
    private fun establish(force: Boolean) {
        if (tunnel != null && !force) return
        val free = appsOutside()
        val builder = Builder()
            .setSession("Déclic, filtre web")
            .addAddress(VPN_ADDR, 32)
            .addDnsServer(DNS_ADDR)
            .addRoute(DNS_ADDR, 32)
            .setBlocking(true)
        // Une app désinstallée entre-temps ne doit pas empêcher le filtre de démarrer.
        (free + packageName).forEach { p -> runCatching { builder.addDisallowedApplication(p) } }
        val next = runCatching { builder.establish()?.let { Tunnel(it) } }.getOrNull() ?: return
        // Android bascule sur le nouveau tunnel, on peut alors fermer l'ancien sans trou dans le filtre.
        val old = tunnel
        tunnel = next
        outside = free
        running = true
        next.start()
        old?.stop()
        watch()
    }

    /** Suit les réglages : limiter ou exclure une app, ou utiliser un pass, change ce que le filtre doit couvrir. */
    private fun watch() {
        if (watcher != null) return
        watcher = scope.launch {
            Store.state
                .map { listOf(it.limits.map { l -> l.pkg }, it.settings.excluded, it.settings.essentials, it.passPkg, it.passUntil) }
                .distinctUntilChanged()
                .collectLatest {
                    refresh()
                    val left = Store.value.passUntil - System.currentTimeMillis()
                    if (left > 0) {
                        delay(left + 500)
                        refresh()
                    }
                }
        }
    }

    @Synchronized
    private fun refresh() {
        if (tunnel != null && appsOutside() != outside) establish(force = true)
    }

    /** Un tunnel s'est fermé. Si c'était celui en service, le filtre ne tourne plus et doit le dire. */
    @Synchronized
    private fun ended(t: Tunnel) {
        if (tunnel !== t) return
        tunnel = null
        running = false
    }

    @Synchronized
    private fun shutdown() {
        running = false
        watcher?.cancel()
        watcher = null
        tunnel?.stop()
        tunnel = null
    }

    private fun blocked(): Set<WebCategory> {
        val now = System.currentTimeMillis()
        val c = blockedCache
        if (now - c.first < 3_000) return c.second
        val set = Policy.blockedWebCategories(Store.value, now)
        blockedCache = now to set
        return set
    }

    private fun handle(from: Tunnel, pkt: ByteArray) {
        if (pkt.size < 28) return
        if ((pkt[0].toInt() shr 4) != 4) return // IPv4 uniquement
        val ihl = (pkt[0].toInt() and 0x0F) * 4
        if (pkt[9].toInt() != 17) return // UDP
        if (pkt.size < ihl + 8) return
        val dstPort = ((pkt[ihl + 2].toInt() and 0xFF) shl 8) or (pkt[ihl + 3].toInt() and 0xFF)
        if (dstPort != 53) return
        val query = pkt.copyOfRange(ihl + 8, pkt.size)
        if (query.size < 12) return
        val name = Dns.queryName(query)
        val cat = DomainCatalog.categoryOf(name)
        if (cat != null && cat in blocked()) {
            from.write(Dns.udpReply(pkt, ihl, Dns.nxdomain(query)))
            if (name != null) GuardService.onDnsBlocked(name, cat)
            return
        }
        val reply = { answer: ByteArray -> from.write(Dns.udpReply(pkt, ihl, Dns.withIdOf(answer, query))) }
        if (Build.VERSION.SDK_INT >= 29) askAndroid(query, reply)
        else safePool.execute { askNetwork(query, reply) }
    }

    /**
     * Confie la question à Android. Déclic étant hors de son propre tunnel, elle part sur le vrai réseau,
     * avec ses serveurs habituels, et respecte le DNS privé si tu en as réglé un.
     */
    @RequiresApi(29)
    private fun askAndroid(query: ByteArray, reply: (ByteArray) -> Unit) {
        val callback = object : DnsResolver.Callback<ByteArray> {
            override fun onAnswer(answer: ByteArray, rcode: Int) = reply(answer)
            override fun onError(error: DnsResolver.DnsException) = safePool.execute { askNetwork(query, reply) }
        }
        runCatching { DnsResolver.getInstance().rawQuery(null, query, DnsResolver.FLAG_EMPTY, safePool, null, callback) }
            .onFailure { safePool.execute { askNetwork(query, reply) } }
    }

    /** Secours (et Android 8 et 9) : on interroge directement les serveurs DNS du réseau en cours. */
    private fun askNetwork(query: ByteArray, reply: (ByteArray) -> Unit) {
        val cm = getSystemService(ConnectivityManager::class.java)
        val network = cm.activeNetwork
        val link = network?.let { cm.getLinkProperties(it) }
        // DNS privé imposé par l'utilisateur : on ne le contourne pas avec une question en clair.
        val strictPrivate = Build.VERSION.SDK_INT >= 28 && link?.privateDnsServerName != null
        if (network != null && link != null && !strictPrivate) {
            for (server in link.dnsServers.take(3)) {
                val answer = runCatching {
                    DatagramSocket().use { sock ->
                        protect(sock)
                        network.bindSocket(sock)
                        sock.soTimeout = 3_000
                        sock.send(DatagramPacket(query, query.size, server, 53))
                        val packet = DatagramPacket(ByteArray(4_096), 4_096)
                        sock.receive(packet)
                        packet.data.copyOf(packet.length)
                    }
                }.getOrNull() ?: continue
                reply(answer)
                return
            }
        }
        reply(Dns.servfail(query))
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

    /** Réponse "domaine inexistant" : c'est ainsi qu'un site bloqué est coupé. */
    fun nxdomain(q: ByteArray): ByteArray = error(q, 3)

    /** Réponse "échec du serveur" : l'app sait tout de suite qu'il faut réessayer, au lieu d'attendre. */
    fun servfail(q: ByteArray): ByteArray = error(q, 2)

    /** Chaque réponse doit porter le numéro de sa question, qu'Android peut avoir changé en route. */
    fun withIdOf(answer: ByteArray, query: ByteArray): ByteArray =
        if (answer.size < 2 || query.size < 2) answer else answer.copyOf().also { it[0] = query[0]; it[1] = query[1] }

    private fun error(q: ByteArray, code: Int): ByteArray {
        var i = 12
        while (i < q.size && (q[i].toInt() and 0xFF) != 0) i += 1 + (q[i].toInt() and 0xFF)
        val end = minOf(q.size, i + 1 + 4)
        val r = q.copyOf(end)
        r[2] = (0x80 or (q[2].toInt() and 0x79)).toByte() // QR=1, opcode et RD recopiés
        r[3] = (0x80 or code).toByte() // RA=1, puis le code d'erreur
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
