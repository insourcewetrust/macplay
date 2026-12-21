package app.declic.service

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import app.declic.data.DomainCatalog
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtMs
import app.declic.logic.BlockReason
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.logic.Verdict
import app.declic.model.WebCategory
import app.declic.ui.block.BlockActivity
import app.declic.ui.block.IntentionActivity
import app.declic.work.Notifier
import java.util.concurrent.ConcurrentHashMap

/** Laissez-passer temporaires après la pause d'intention. */
object Gate {
    private val passes = ConcurrentHashMap<String, Long>()
    fun grant(pkg: String) { passes[pkg] = System.currentTimeMillis() + 15_000 }
    fun consume(pkg: String): Boolean {
        val until = passes.remove(pkg) ?: return false
        return System.currentTimeMillis() < until
    }
}

/**
 * Le gardien. Il voit quelle app passe au premier plan, compte les ouvertures,
 * applique les limites, lit l'adresse des sites dans les navigateurs, et en Mode Béton,
 * empêche d'aller désactiver Déclic dans les réglages.
 */
class GuardService : AccessibilityService() {

    companion object {
        @Volatile
        var running = false
            private set

        /** App au premier plan (lue par le filtre DNS). */
        @Volatile
        var foreground: String? = null
            private set

        /** Diagnostic : dernier site lu dans un navigateur. */
        @Volatile
        var lastSeen: String = "aucun site lu pour l'instant"
            private set

        @Volatile
        private var instance: GuardService? = null

        /** Appelé par le filtre DNS quand il coupe un domaine. */
        fun onDnsBlocked(host: String, cat: WebCategory) {
            instance?.let { g -> g.handler.post { g.showDnsBlock(host, cat) } }
        }

        fun isEnabled(ctx: Context): Boolean {
            val enabled = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
            val cn = ComponentName(ctx, GuardService::class.java)
            return enabled.split(':').any {
                it.equals(cn.flattenToString(), true) || it.equals(cn.flattenToShortString(), true)
            }
        }

        /** Barres d'adresse des navigateurs les plus courants. */
        val URL_BARS: Map<String, List<String>> = mapOf(
            "com.android.chrome" to listOf("com.android.chrome:id/url_bar"),
            "com.chrome.beta" to listOf("com.chrome.beta:id/url_bar"),
            "org.mozilla.firefox" to listOf("org.mozilla.firefox:id/mozac_browser_toolbar_url_view", "org.mozilla.firefox:id/url_bar_title"),
            "org.mozilla.firefox_beta" to listOf("org.mozilla.firefox_beta:id/mozac_browser_toolbar_url_view"),
            "org.mozilla.focus" to listOf("org.mozilla.focus:id/mozac_browser_toolbar_url_view", "org.mozilla.focus:id/display_url"),
            "com.sec.android.app.sbrowser" to listOf("com.sec.android.app.sbrowser:id/location_bar_edit_text", "com.sec.android.app.sbrowser:id/custom_tab_toolbar_url_bar_text"),
            "com.brave.browser" to listOf("com.brave.browser:id/url_bar"),
            "com.microsoft.emmx" to listOf("com.microsoft.emmx:id/url_bar"),
            "com.opera.browser" to listOf("com.opera.browser:id/url_field"),
            "com.opera.mini.native" to listOf("com.opera.mini.native:id/url_field"),
            "com.duckduckgo.mobile.android" to listOf("com.duckduckgo.mobile.android:id/omnibarTextInput"),
            "com.vivaldi.browser" to listOf("com.vivaldi.browser:id/url_bar"),
            "com.kiwibrowser.browser" to listOf("com.kiwibrowser.browser:id/url_bar"),
            "com.ecosia.android" to listOf("com.ecosia.android:id/url_bar"),
            "com.yandex.browser" to listOf("com.yandex.browser:id/bro_omnibar_address_title_text"),
            "mark.via.gp" to listOf("mark.via.gp:id/am")
        )

        private val PROTECTED_PKGS = setOf(
            "com.android.settings", "com.google.android.packageinstaller", "com.android.packageinstaller",
            "com.samsung.android.packageinstaller", "com.miui.securitycenter", "com.android.vpndialogs",
            "com.samsung.android.lool", "com.coloros.safecenter", "com.huawei.systemmanager"
        )

        private val DANGER_WORDS = listOf(
            "désinstaller", "uninstall", "forcer l'arrêt", "forcer l’arrêt", "force stop", "arrêt forcé",
            "désactiver", "deactivate", "turn off", "administrat", "admin", "accessibilit", "vider le stockage",
            "clear storage", "effacer les données", "clear data", "supprimer", "vpn", "paramètres restreints"
        )
    }

    private val handler = Handler(Looper.getMainLooper())
    private var currentPkg: String? = null
    private var sessionPassed: String? = null
    private val warned = HashMap<String, Int>()

    private var webCat: WebCategory? = null
    private var webHost: String? = null
    private var webSince = 0L
    private var lastUrlScan = 0L
    private var lastProtectScan = 0L
    private var webHostForMsg: String? = null

    // ---------------- Moteur d'application des règles ----------------
    // Les événements d'accessibilité ne sont plus que des déclencheurs : l'app réellement au premier
    // plan est lue dans l'historique d'utilisation d'Android, insensible aux animations, au mode
    // réduit, à la rotation et au multitâche. Le contrôle tourne aussi en continu toutes les 2 s
    // écran allumé : revenir par le multitâche ne permet plus de passer entre les mailles.

    private var screenOn = true
    /** Dernière fois qu'on est passé par l'accueil ou un écran Déclic (marque la fin d'une visite). */
    private var homeAt = 0L
    /** Quand chaque app a été quittée pour la dernière fois. */
    private val lastLeft = HashMap<String, Long>()
    /** App dont le blocage a déjà été compté pour la visite en cours. */
    private var blockedSession: String? = null
    private var lastLaunch = 0L

    private val ticker = object : Runnable {
        override fun run() {
            if (screenOn) {
                evaluate()
                // Temps web et limites web : toutes les 10 s suffisent.
                if (++webTick % 5 == 0) {
                    flushWeb()
                    currentPkg?.let { if (isBrowserPkg(it)) checkWeb(it) }
                }
                app.declic.ui.widget.StatusWidget.refresh(this@GuardService, force = false)
            }
            handler.postDelayed(this, 2_000)
        }
    }

    private var webTick = 0
    private var lastWebBlockHost: String? = null
    private var lastWebBlockAt = 0L

    private val evalSoon = Runnable { evaluate() }

    private fun trigger() {
        handler.removeCallbacks(evalSoon)
        handler.postDelayed(evalSoon, 250)
    }

    private val screenReceiver = object : android.content.BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.action) {
                Intent.ACTION_SCREEN_OFF -> { screenOn = false; flushWeb() }
                Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> { screenOn = true; trigger() }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Services.init(this)
        running = true
        instance = this
        runCatching {
            val f = android.content.IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF); addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT)
            }
            androidx.core.content.ContextCompat.registerReceiver(this, screenReceiver, f, androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onDestroy() {
        running = false
        instance = null
        runCatching { unregisterReceiver(screenReceiver) }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        if (!Store.value.settings.onboardingDone) return
        when (e.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED, AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                trigger()
                val pkg = e.packageName?.toString() ?: return
                if (pkg == currentPkg) inspect(pkg, force = true)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val pkg = e.packageName?.toString() ?: return
                if (pkg == currentPkg) inspect(pkg, force = false)
            }
        }
    }

    /** Vérifie l'app réellement au premier plan et applique les règles. */
    private fun evaluate() {
        if (!Store.value.settings.onboardingDone) return
        val fg = Services.usage.foregroundNow() ?: return
        if (fg != currentPkg) onForegroundChanged(fg)
        else if (isRealApp(fg)) check(fg, newOpen = false)
    }

    private fun isRealApp(pkg: String) = pkg != packageName && !isLauncher(pkg) && !isTransparent(pkg)

    private fun onForegroundChanged(fg: String) {
        val now = System.currentTimeMillis()
        flushWeb()
        webCat = null
        webHost = null
        currentPkg?.let { lastLeft[it] = now }
        currentPkg = fg
        foreground = fg
        if (fg != blockedSession && fg != packageName) blockedSession = null
        if (fg == packageName || isLauncher(fg)) {
            homeAt = now
            return
        }
        if (isTransparent(fg)) return
        inspect(fg, force = true)

        // Retour après « Continuer » sur la pause : l'ouverture a déjà été comptée par l'écran de pause.
        if (Gate.consume(fg)) {
            sessionPassed = fg
            check(fg, newOpen = false)
            return
        }
        // Revenir dans une app moins de 30 s après l'avoir quittée, sans être passé par l'accueil
        // ni par un écran Déclic (partage, lien, permission, autre app un instant), c'est la même visite.
        val left = lastLeft[fg] ?: 0L
        if (now - left < 30_000 && homeAt < left) {
            check(fg, newOpen = false)
            return
        }
        sessionPassed = null
        if (fg in Store.value.settings.excluded) return
        check(fg, newOpen = true)
    }

    private fun isTransparent(pkg: String): Boolean {
        if (pkg == "com.android.systemui" || pkg == "android") return true
        val ign = Services.usage.ignored
        // Les claviers sont "transparents" ; le launcher, lui, marque bien une sortie d'app.
        if (pkg in ign && pkg != packageName && !isLauncher(pkg)) return true
        // Fenêtres système sans icône d'app (bouton de rotation, panneau latéral, services Google,
        // surcouches du fabricant...) : elles passent par-dessus l'app sans qu'on la quitte.
        return pkg != packageName && !isLauncher(pkg) && pkg !in PROTECTED_PKGS && !isLaunchable(pkg)
    }

    private val launchable = HashMap<String, Boolean>()

    private fun isLaunchable(pkg: String): Boolean = launchable.getOrPut(pkg) {
        runCatching { packageManager.getLaunchIntentForPackage(pkg) != null }.getOrDefault(true)
    }

    private val launchers: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun isLauncher(pkg: String) = pkg in launchers

    private fun isEssential(pkg: String): Boolean {
        val s = Store.value
        return pkg in s.settings.essentials || pkg in s.settings.excluded || pkg == packageName || isLauncher(pkg) ||
            pkg == "com.android.settings"
    }

    private fun check(pkg: String, newOpen: Boolean) {
        if (!isRealApp(pkg)) return
        val s = Store.value
        val repo = Services.usage
        // Mode compatible VPN : si le filtre web est coupé (NordVPN...), seuls les navigateurs
        // dont Déclic sait lire l'adresse restent utilisables, sinon ce serait une porte de sortie.
        if (s.settings.vpnWanted && !DnsVpnService.running && repo.isBrowser(pkg) && pkg !in URL_BARS && !isEssential(pkg)) {
            block(pkg, BlockReason.PROTECTION, "Ton filtre web est coupé (un autre VPN est sans doute actif). Dans ce mode, seuls les navigateurs que Déclic sait surveiller restent ouverts : Chrome, Firefox, Samsung Internet, Brave, Edge, Opera, DuckDuckGo...")
            return
        }
        val usage = repo.today()
        val cat = repo.category(pkg)
        val essential = isEssential(pkg)
        // Une nouvelle ouverture est évaluée comme si elle était déjà comptée, mais n'est enregistrée
        // qu'une fois acceptée (pas bloquée, pas abandonnée à la pause).
        val opens = Store.opensToday(pkg) + if (newOpen) 1 else 0
        val verdict = Policy.evaluateApp(
            s, pkg, cat,
            appMsToday = usage.appMs[pkg] ?: 0L,
            totalMsToday = usage.totalMs,
            opensToday = opens,
            essential = essential
        )
        when (verdict) {
            is Verdict.Block -> block(pkg, verdict.reason, verdict.detail)
            is Verdict.Limited -> {
                warnIfClose(pkg, verdict.remainingMs)
                if (newOpen && !maybePause(pkg, verdict.remainingMs)) Store.addOpen(pkg, 1)
            }
            Verdict.Allow -> if (newOpen && !maybePause(pkg, -1)) Store.addOpen(pkg, 1)
        }
    }

    /** Affiche la pause d'intention si l'app en a une. Retourne true si la pause est affichée. */
    private fun maybePause(pkg: String, remainingMs: Long): Boolean {
        val s = Store.value
        val limit = s.limits.firstOrNull { it.pkg == pkg } ?: return false
        if (!limit.intentionPause || sessionPassed == pkg) return false
        val f = ProgramEngine.factor(s.program)
        val i = Intent(this, IntentionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(IntentionActivity.EXTRA_PKG, pkg)
            .putExtra(IntentionActivity.EXTRA_LABEL, limit.label)
            .putExtra(IntentionActivity.EXTRA_REMAINING, remainingMs)
            .putExtra(IntentionActivity.EXTRA_OPEN_N, Store.opensToday(pkg) + 1)
            .putExtra(IntentionActivity.EXTRA_OPEN_MAX, limit.currentOpens(f) ?: -1)
        val ok = runCatching { startActivity(i) }.isSuccess
        if (ok) Store.countPause(pkg)
        return ok
    }

    private fun warnIfClose(pkg: String, remainingMs: Long) {
        val label = Services.usage.label(pkg)
        val level = when {
            remainingMs <= 60_000 -> 1
            remainingMs <= 5 * 60_000 -> 5
            else -> return
        }
        val key = "$pkg-${Store.value.today.epochDay}"
        if ((warned[key] ?: Int.MAX_VALUE) <= level) return
        warned[key] = level
        Notifier.alert(this, pkg.hashCode(), "Plus que ${fmtMs(remainingMs.coerceAtLeast(60_000))} sur $label", "Prépare-toi à décrocher. Pas de rallonge possible, c'est le deal.")
    }

    private fun block(pkg: String, reason: BlockReason, detail: String, back: Boolean = false) {
        // Pas de retour à l'accueil pour les apps : ça déclencherait le mode réduit (PiP) de YouTube & co.
        // On recouvre l'app directement, sans "action utilisateur", ce qui empêche l'entrée en PiP.
        val now = System.currentTimeMillis()
        // Un blocage compté par visite, mais toujours réappliqué (contrôle continu toutes les 2 s).
        if (blockedSession != pkg) {
            blockedSession = pkg
            Store.countBlock()
            handler.post { NotifService.sweep() }
            app.declic.ui.widget.StatusWidget.refresh(this)
        }
        if (now - lastLaunch < 700) return // évite les relances en rafale pendant l'ouverture de l'écran
        lastLaunch = now
        if (back) performGlobalAction(GLOBAL_ACTION_BACK)
        val i = Intent(this, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(BlockActivity.EXTRA_REASON, reason.name)
            .putExtra(BlockActivity.EXTRA_PKG, pkg)
            .putExtra(BlockActivity.EXTRA_DETAIL, detail)
            .putExtra(BlockActivity.EXTRA_LABEL, if (reason == BlockReason.WEB || reason == BlockReason.PROTECTION) "" else Services.usage.label(pkg))
        handler.postDelayed({ runCatching { startActivity(i) } }, if (back) 50 else 0)
        handler.postDelayed({ sweepPip() }, 800)
    }

    /** Si une app bloquée tourne quand même en mode réduit (PiP), on tente de fermer la fenêtre. */
    private fun sweepPip() {
        val list = runCatching { windows }.getOrNull() ?: return
        for (w in list) {
            if (!w.isInPictureInPictureMode) continue
            val root = w.root ?: continue
            val pkg = root.packageName?.toString() ?: continue
            if (!isBlockedNow(pkg)) continue
            if (root.performAction(AccessibilityNodeInfo.ACTION_DISMISS)) continue
            // Plan B : ouvrir le menu PiP puis appuyer sur "Fermer".
            root.performAction(AccessibilityNodeInfo.ACTION_CLICK)
            handler.postDelayed({ clickPipClose() }, 450)
        }
    }

    private fun clickPipClose() {
        val list = runCatching { windows }.getOrNull() ?: return
        val words = listOf("fermer", "close", "ignorer", "dismiss", "quitter")
        for (w in list) {
            val root = w.root ?: continue
            val queue = ArrayDeque<AccessibilityNodeInfo>()
            queue.add(root)
            var n = 0
            while (queue.isNotEmpty() && n++ < 200) {
                val node = queue.removeFirst()
                val label = ((node.contentDescription ?: node.text) ?: "").toString().lowercase()
                if (node.isClickable && words.any { label.contains(it) }) {
                    node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                    return
                }
                for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
            }
        }
    }

    private fun isBlockedNow(pkg: String): Boolean {
        if (isEssential(pkg) || pkg == packageName) return false
        val s = Store.value
        val repo = Services.usage
        val u = repo.today()
        val v = Policy.evaluateApp(s, pkg, repo.category(pkg), u.appMs[pkg] ?: 0L, u.totalMs, Store.opensToday(pkg), false)
        return v is Verdict.Block
    }

    // ---------------- Navigateurs et réglages ----------------

    private fun inspect(pkg: String, force: Boolean) {
        val now = System.currentTimeMillis()
        if (isBrowserPkg(pkg)) {
            if (!force && now - lastUrlScan < 700) return
            lastUrlScan = now
            readHost(pkg)?.let { onHost(pkg, it) }
        } else if (pkg in PROTECTED_PKGS && Policy.isStrict(Store.value)) {
            if (!force && now - lastProtectScan < 500) return
            lastProtectScan = now
            if (touchesDeclic()) {
                block(pkg, BlockReason.PROTECTION, "Cette page permettrait de désactiver Déclic. En Mode Béton, elle reste fermée jusqu'à la fin de ton engagement.")
            }
        }
    }

    private fun isBrowserPkg(pkg: String) = pkg in URL_BARS || Services.usage.isBrowser(pkg)

    private val URL_HINTS = listOf("url", "omnibox", "location", "address", "addressbar", "toolbar_title", "display_url")

    /**
     * Lit le domaine affiché dans la barre d'adresse. 1) identifiants connus, 2) recherche générique
     * d'un champ "url/omnibox/location" (navigateurs inconnus, identifiants renommés par une mise à jour).
     */
    /** État de la barre d'adresse : domaine lu, et si l'utilisateur est en train de la modifier. */
    private data class Bar(val host: String?, val editing: Boolean, val found: Boolean)

    private fun readBar(pkg: String): Bar {
        val root = rootInActiveWindow ?: return Bar(null, false, false)
        for (id in URL_BARS[pkg].orEmpty()) {
            val node = root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull() ?: continue
            return Bar(DomainCatalog.hostFromUrlBar(node.text?.toString()), node.isFocused, true)
        }
        // Navigateur connu dont la barre n'est pas à l'écran (cachée pendant le défilement) :
        // on ne fouille pas la page, un élément du site pourrait être pris pour une adresse.
        if (pkg in URL_BARS) return Bar(null, false, false)
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var n = 0
        while (queue.isNotEmpty() && n++ < 250) {
            val node = queue.removeFirst()
            val id = node.viewIdResourceName?.lowercase() ?: ""
            if (id.isNotEmpty() && URL_HINTS.any { id.contains(it) }) {
                val h = DomainCatalog.hostFromUrlBar(node.text?.toString())
                if (h != null || node.isFocused) return Bar(h, node.isFocused, true)
            }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        return Bar(null, false, false)
    }

    /** Domaine du site réellement ouvert. null pendant la frappe : ce que tu tapes n'est pas encore une visite. */
    private fun readHost(pkg: String): String? {
        val b = readBar(pkg)
        return if (b.editing) null else b.host
    }

    /** Dernière adresse lue dans chaque navigateur : où tu es, même quand la barre est cachée. */
    private var lastBarPkg: String? = null
    private var lastBarHost: String? = null

    private var lastDnsBlock = 0L
    private val dnsBlockedAt = HashMap<String, Long>()

    /** Le filtre DNS a coupé un domaine : si l'utilisateur est dans un navigateur, on lui dit pourquoi. */
    private fun showDnsBlock(host: String, cat: WebCategory, attempt: Int = 0) {
        val fg = foreground ?: return
        if (!isBrowserPkg(fg)) return
        val now = System.currentTimeMillis()
        val base = host.removePrefix("www.")
        if (now - lastDnsBlock < 6_000 || now - (dnsBlockedAt[base] ?: 0L) < 20_000) return
        val bar = readBar(fg)
        // Pendant la frappe, le navigateur précharge déjà les adresses : ce n'est pas une visite.
        // On attend que tu valides (la barre n'est plus en édition) avant de décider.
        if (bar.editing) {
            if (attempt < 5) handler.postDelayed({ showDnsBlock(host, cat, attempt + 1) }, 1_500)
            return
        }
        // Le site affiché doit être lui-même dans la catégorie bloquée. Barre cachée (défilement) :
        // on se fie à la dernière adresse lue. Sans aucune preuve, coupure silencieuse, jamais d'écran :
        // les traceurs et pubs (Facebook, TikTok, YouTube...) intégrés aux pages ne doivent rien déclencher.
        val shown = bar.host ?: if (lastBarPkg == fg) lastBarHost else null
        if (shown == null) {
            if (attempt == 0) handler.postDelayed({ showDnsBlock(host, cat, 1) }, 1_200)
            return
        }
        if (DomainCatalog.categoryOf(shown) != cat) return
        lastDnsBlock = now
        dnsBlockedAt[base] = now
        val v = Policy.webVerdict(Store.value, cat, Store.webMsToday(cat))
        val detail = (if (v is Verdict.Block) v.detail else "Les sites « ${cat.label} » sont coupés pour le moment.")
        lastBarHost = null // après le retour arrière, on relira l'adresse réelle
        block(fg, BlockReason.WEB, "$base\n\n$detail", back = true)
    }

    private fun onHost(pkg: String, host: String) {
        lastBarPkg = pkg
        lastBarHost = host
        val cat = DomainCatalog.categoryOf(host)
        lastSeen = "$host" + (cat?.let { " (${it.label})" } ?: "") + " dans ${Services.usage.label(pkg)}"
        if (host != webHost) {
            flushWeb()
            webHost = host
            webCat = cat
            webSince = System.currentTimeMillis()
        }
        checkWeb(pkg)
    }

    private fun checkWeb(pkg: String) {
        val cat = webCat ?: return
        val running = if (webSince > 0) System.currentTimeMillis() - webSince else 0L
        val v = Policy.webVerdict(Store.value, cat, Store.webMsToday(cat) + running)
        webHostForMsg = webHost
        if (v is Verdict.Block) {
            // Même site encore affiché juste après un blocage : on laisse le temps au retour arrière.
            val now = System.currentTimeMillis()
            if (webHost == lastWebBlockHost && now - lastWebBlockAt < 3_000) return
            lastWebBlockHost = webHost
            lastWebBlockAt = now
            flushWeb()
            webCat = null
            webHost = null
            lastBarHost = null
            block(pkg, v.reason, "${webHostForMsg ?: ""}\n\n${v.detail}".trim(), back = true)
        }
    }

    private fun flushWeb() {
        val host = webHost ?: return
        if (webSince <= 0) return
        val now = System.currentTimeMillis()
        val ms = now - webSince
        webSince = now
        if (ms in 1..(10 * 60_000L)) Store.addWeb(webCat, host, ms)
    }

    private fun touchesDeclic(): Boolean {
        val root = rootInActiveWindow ?: return false
        val label = getString(app.declic.R.string.app_name).lowercase()
        val sb = StringBuilder()
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        var n = 0
        while (queue.isNotEmpty() && n < 500) {
            val node = queue.removeFirst()
            n++
            node.text?.let { sb.append(it).append(' ') }
            node.contentDescription?.let { sb.append(it).append(' ') }
            for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it) }
        }
        val text = sb.toString().lowercase()
        if (!text.contains(label) && !text.contains("declic")) return false
        return DANGER_WORDS.any { text.contains(it) }
    }
}
