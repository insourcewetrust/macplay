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
    private var nextCheck: Runnable? = null

    private val tick = object : Runnable {
        override fun run() {
            flushWeb()
            currentPkg?.let {
                check(it, newOpen = false)
                if (it in URL_BARS) checkWeb(it)
            }
            sweepPip()
            app.declic.ui.widget.StatusWidget.refresh(this@GuardService, force = false)
            handler.postDelayed(this, 20_000)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Services.init(this)
        running = true
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, 20_000)
    }

    override fun onDestroy() {
        running = false
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val e = event ?: return
        val pkg = e.packageName?.toString() ?: return
        if (!Store.value.settings.onboardingDone) return
        when (e.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> {
                if (isTransparent(pkg)) return
                if (pkg != currentPkg) onForeground(pkg)
                inspect(pkg, force = true)
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                if (pkg == currentPkg) inspect(pkg, force = false)
            }
        }
    }

    private fun isTransparent(pkg: String): Boolean {
        if (pkg == "com.android.systemui" || pkg == "android") return true
        val ign = Services.usage.ignored
        // Les claviers sont "transparents" ; le launcher, lui, marque bien une sortie d'app.
        return pkg in ign && pkg != packageName && !isLauncher(pkg)
    }

    private val launchers: Set<String> by lazy {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        packageManager.queryIntentActivities(home, 0).map { it.activityInfo.packageName }.toSet()
    }

    private fun isLauncher(pkg: String) = pkg in launchers

    private fun onForeground(pkg: String) {
        flushWeb()
        webCat = null
        webHost = null
        val prev = currentPkg
        currentPkg = pkg
        nextCheck?.let { handler.removeCallbacks(it) }
        if (pkg == packageName || isLauncher(pkg)) return

        val returningFromPause = prev == packageName && Gate.consume(pkg)
        if (returningFromPause) {
            sessionPassed = pkg
            check(pkg, newOpen = false)
            return
        }
        sessionPassed = null
        if (pkg in Store.value.settings.excluded) return
        Store.addOpen(pkg, 1)
        check(pkg, newOpen = true)
    }

    private fun isEssential(pkg: String): Boolean {
        val s = Store.value
        return pkg in s.settings.essentials || pkg in s.settings.excluded || pkg == packageName || isLauncher(pkg) ||
            pkg == "com.android.settings"
    }

    private fun check(pkg: String, newOpen: Boolean) {
        if (pkg == packageName || isLauncher(pkg)) return
        val s = Store.value
        val repo = Services.usage
        val usage = repo.today()
        val cat = repo.category(pkg)
        val essential = isEssential(pkg)
        val opens = Store.opensToday(pkg)
        val verdict = Policy.evaluateApp(
            s, pkg, cat,
            appMsToday = usage.appMs[pkg] ?: 0L,
            totalMsToday = usage.totalMs,
            opensToday = opens,
            essential = essential
        )
        when (verdict) {
            is Verdict.Block -> {
                if (newOpen) Store.addOpen(pkg, -1)
                block(pkg, verdict.reason, verdict.detail)
            }
            is Verdict.Limited -> {
                scheduleRecheck(pkg, verdict.remainingMs)
                warnIfClose(pkg, verdict.remainingMs)
                if (newOpen) maybePause(pkg, verdict.remainingMs)
            }
            Verdict.Allow -> Unit
        }
    }

    private fun maybePause(pkg: String, remainingMs: Long) {
        val s = Store.value
        val limit = s.limits.firstOrNull { it.pkg == pkg } ?: return
        if (!limit.intentionPause || sessionPassed == pkg) return
        val f = ProgramEngine.factor(s.program)
        val opensMax = limit.currentOpens(f)
        val opensLeft = opensMax?.let { (it - Store.opensToday(pkg)).coerceAtLeast(0) }
        val i = Intent(this, IntentionActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(IntentionActivity.EXTRA_PKG, pkg)
            .putExtra(IntentionActivity.EXTRA_LABEL, limit.label)
            .putExtra(IntentionActivity.EXTRA_REMAINING, remainingMs)
            .putExtra(IntentionActivity.EXTRA_OPENS_LEFT, opensLeft ?: -1)
        runCatching { startActivity(i) }
    }

    private fun scheduleRecheck(pkg: String, remainingMs: Long) {
        nextCheck?.let { handler.removeCallbacks(it) }
        val r = Runnable { if (currentPkg == pkg) check(pkg, newOpen = false) }
        nextCheck = r
        handler.postDelayed(r, (remainingMs + 1_000).coerceIn(1_000, 20_000))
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
        if (back) performGlobalAction(GLOBAL_ACTION_BACK)
        Store.countBlock()
        val i = Intent(this, BlockActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(BlockActivity.EXTRA_REASON, reason.name)
            .putExtra(BlockActivity.EXTRA_DETAIL, detail)
            .putExtra(BlockActivity.EXTRA_LABEL, if (reason == BlockReason.WEB || reason == BlockReason.PROTECTION) "" else Services.usage.label(pkg))
        handler.postDelayed({ runCatching { startActivity(i) } }, if (back) 50 else 0)
        handler.postDelayed({ sweepPip() }, 800)
        app.declic.ui.widget.StatusWidget.refresh(this)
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
        if (pkg in URL_BARS) {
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

    private fun readHost(pkg: String): String? {
        val root = rootInActiveWindow ?: return null
        for (id in URL_BARS[pkg].orEmpty()) {
            val node = root.findAccessibilityNodeInfosByViewId(id)?.firstOrNull() ?: continue
            if (node.isFocused) return null // l'utilisateur est en train de taper
            return DomainCatalog.hostFromUrlBar(node.text?.toString())
        }
        return null
    }

    private fun onHost(pkg: String, host: String) {
        val cat = DomainCatalog.categoryOf(host)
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
        if (v is Verdict.Block) {
            flushWeb()
            webCat = null
            webHost = null
            block(pkg, v.reason, v.detail, back = true)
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
