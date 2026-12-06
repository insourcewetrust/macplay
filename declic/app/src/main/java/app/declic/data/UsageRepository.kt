package app.declic.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Process
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager
import app.declic.model.AppCategory
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min

data class InstalledApp(val pkg: String, val label: String, val category: AppCategory)

class DayUsage(
    val totalMs: Long,
    val appMs: Map<String, Long>,
    val opens: Map<String, Int>,
    val hourlyMs: LongArray,
    val hasData: Boolean
) {
    companion object {
        val EMPTY = DayUsage(0, emptyMap(), emptyMap(), LongArray(24), false)
    }
}

/**
 * Lecture de l'historique d'utilisation via UsageStatsManager.
 * Les événements détaillés (ouvertures, heures) sont conservés par Android environ 7 à 10 jours,
 * au-delà on se rabat sur les statistiques agrégées journalières.
 */
class UsageRepository(private val ctx: Context) {
    private val usm = ctx.getSystemService(UsageStatsManager::class.java)
    private val pm: PackageManager = ctx.packageManager
    private val labels = ConcurrentHashMap<String, String>()
    private val categories = ConcurrentHashMap<String, AppCategory>()

    @Volatile
    private var cache: Pair<Long, DayUsage>? = null

    /** Packages jamais comptés comme "app utilisée" : launcher, interface système, claviers, Déclic. */
    val ignored: Set<String> by lazy {
        val s = mutableSetOf(ctx.packageName, "com.android.systemui", "android")
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        pm.queryIntentActivities(home, 0).forEach { s += it.activityInfo.packageName }
        runCatching {
            ctx.getSystemService(InputMethodManager::class.java).enabledInputMethodList.forEach { s += it.packageName }
        }
        s
    }

    /** Apps toujours autorisées par défaut : téléphone, SMS, horloge, cartes, réglages. */
    fun defaultEssentials(): List<String> {
        val s = linkedSetOf<String>()
        runCatching { ctx.getSystemService(TelecomManager::class.java).defaultDialerPackage?.let { s += it } }
        runCatching { Telephony.Sms.getDefaultSmsPackage(ctx)?.let { s += it } }
        s += listOf(
            "com.google.android.dialer", "com.samsung.android.dialer", "com.android.dialer",
            "com.google.android.apps.messaging", "com.samsung.android.messaging",
            "com.google.android.deskclock", "com.sec.android.app.clockpackage", "com.android.deskclock",
            "com.google.android.apps.maps", "com.waze", "com.android.settings",
            "com.google.android.calendar", "com.samsung.android.calendar",
            "com.google.android.GoogleCamera", "com.sec.android.app.camera"
        )
        return s.filter { isInstalled(it) }
    }

    fun isInstalled(pkg: String): Boolean = runCatching { pm.getApplicationInfo(pkg, 0); true }.getOrDefault(false)

    fun hasPermission(): Boolean {
        val ops = ctx.getSystemService(AppOpsManager::class.java)
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun label(pkg: String): String = labels.getOrPut(pkg) {
        runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }.getOrDefault(pkg.substringAfterLast('.'))
    }

    fun category(pkg: String): AppCategory = categories.getOrPut(pkg) {
        val info: ApplicationInfo? = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
        if (isBrowser(pkg)) AppCategory.NAVIGATEUR else KnownApps.categoryOf(pkg, info)
    }

    private val browsers: Set<String> by lazy {
        val i = Intent(Intent.ACTION_VIEW, android.net.Uri.parse("http://example.com"))
        pm.queryIntentActivities(i, PackageManager.MATCH_ALL).map { it.activityInfo.packageName }.toSet()
    }

    fun isBrowser(pkg: String): Boolean = pkg in browsers

    fun launchableApps(): List<InstalledApp> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .map { it.activityInfo.packageName }
            .distinct()
            .filter { it != ctx.packageName }
            .map { InstalledApp(it, label(it), category(it)) }
            .sortedBy { it.label.lowercase() }
    }

    fun today(force: Boolean = false): DayUsage {
        val now = System.currentTimeMillis()
        val c = cache
        if (!force && c != null && now - c.first < 5_000 && Day.of(c.first) == Day.today()) return c.second
        val u = compute(Day.start(Day.today()), now)
        cache = now to u
        return u
    }

    fun invalidate() { cache = null }

    // ---- App réellement au premier plan, lue dans l'historique d'Android (source fiable) ----
    private var fgPkg: String? = null
    private var fgPaused = false
    private var screenOff = false
    private var locked = false
    private var fgQueryAt = 0L

    /**
     * L'app au premier plan en ce moment, ou null si l'écran est éteint, verrouillé,
     * ou en pleine transition (une app vient de passer en arrière-plan sans qu'une autre ait pris la main).
     * Lecture incrémentale : seuls les événements depuis la dernière lecture sont parcourus.
     */
    @Synchronized
    fun foregroundNow(): String? {
        if (!hasPermission()) return null
        val now = System.currentTimeMillis()
        val from = if (fgQueryAt == 0L) now - 3 * 3_600_000L else fgQueryAt - 2_000
        val events = runCatching { usm.queryEvents(from, now) }.getOrNull()
        if (events != null) {
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                @Suppress("DEPRECATION")
                when (e.eventType) {
                    UsageEvents.Event.MOVE_TO_FOREGROUND -> { fgPkg = e.packageName; fgPaused = false }
                    UsageEvents.Event.MOVE_TO_BACKGROUND -> if (e.packageName == fgPkg) fgPaused = true
                    SCREEN_INTERACTIVE -> screenOff = false
                    SCREEN_NON_INTERACTIVE -> screenOff = true
                    KEYGUARD_SHOWN -> locked = true
                    KEYGUARD_HIDDEN -> locked = false
                }
            }
            fgQueryAt = now
        }
        return if (screenOff || locked || fgPaused) null else fgPkg
    }

    fun day(epochDay: Long): DayUsage = compute(Day.start(epochDay), Day.start(epochDay + 1))

    /**
     * Reconstitue les sessions d'utilisation à partir des événements bruts :
     * temps passé par app, nombre d'ouvertures, répartition par heure.
     */
    fun compute(start: Long, end: Long): DayUsage {
        if (!hasPermission()) return DayUsage.EMPTY
        val now = System.currentTimeMillis()
        val realEnd = min(end, now)
        val events = runCatching { usm.queryEvents(start - 3 * 3_600_000L, realEnd) }.getOrNull()
            ?: return DayUsage.EMPTY
        val excluded = Store.value.settings.excluded.toSet()
        val appMs = HashMap<String, Long>()
        val opens = HashMap<String, Int>()
        val hourly = LongArray(24)
        var hasData = false

        var cur: String? = null
        var curStart = 0L
        var lastPaused: String? = null
        var lastPausedAt = 0L

        fun addTime(pkg: String, s0: Long, e0: Long) {
            val s = max(s0, start)
            val e = min(e0, realEnd)
            if (e <= s) return
            appMs[pkg] = (appMs[pkg] ?: 0L) + (e - s)
            if (pkg in excluded) return
            var t = s
            while (t < e) {
                val hourIdx = (((t - start) / 3_600_000L) % 24).toInt().coerceIn(0, 23)
                val hourEnd = start + ((t - start) / 3_600_000L + 1) * 3_600_000L
                val pieceEnd = min(e, hourEnd)
                hourly[hourIdx] += pieceEnd - t
                t = pieceEnd
            }
        }

        fun close(at: Long) {
            val p = cur ?: return
            addTime(p, curStart, at)
            cur = null
        }

        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val pkg = e.packageName ?: continue
            val t = e.timeStamp
            @Suppress("DEPRECATION")
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (t >= start) hasData = true
                    if (pkg in ignored) {
                        close(t)
                        lastPaused = null
                        continue
                    }
                    if (cur == pkg) continue
                    close(t)
                    val continuation = lastPaused == pkg && t - lastPausedAt < 3_000
                    if (!continuation && t >= start) opens[pkg] = (opens[pkg] ?: 0) + 1
                    cur = pkg
                    curStart = t
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    if (pkg == cur) {
                        close(t)
                        lastPaused = pkg
                        lastPausedAt = t
                    }
                }
                SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, DEVICE_SHUTDOWN -> {
                    close(t)
                    lastPaused = null
                }
            }
        }
        if (cur != null) close(realEnd)
        val total = appMs.filterKeys { it !in excluded }.values.sum()
        return DayUsage(total, appMs, opens, hourly, hasData)
    }

    /** Une visite d'une app : de son ouverture à sa sortie (les allers-retours de moins de 3 s sont fusionnés). */
    data class Session(val start: Long, val end: Long) {
        val ms: Long get() = end - start
    }

    fun sessions(pkg: String, start: Long, end: Long): List<Session> {
        if (!hasPermission()) return emptyList()
        val realEnd = min(end, System.currentTimeMillis())
        val events = runCatching { usm.queryEvents(start - 3 * 3_600_000L, realEnd) }.getOrNull() ?: return emptyList()
        val out = ArrayList<Session>()
        var openAt: Long? = null
        var lastEnd = 0L
        fun close(at: Long) {
            val s0 = openAt ?: return
            openAt = null
            lastEnd = at
            val a = max(s0, start)
            val b = min(at, realEnd)
            if (b - a >= 1_000) out += Session(a, b)
        }
        val e = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(e)
            val p = e.packageName ?: continue
            val t = e.timeStamp
            @Suppress("DEPRECATION")
            when (e.eventType) {
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    if (p == pkg) {
                        if (openAt == null) {
                            if (out.isNotEmpty() && t - lastEnd < 3_000 && out.last().end >= lastEnd - 1) openAt = out.removeAt(out.size - 1).start
                            else openAt = t
                        }
                    } else close(t)
                }
                UsageEvents.Event.MOVE_TO_BACKGROUND -> if (p == pkg) close(t)
                SCREEN_NON_INTERACTIVE, KEYGUARD_SHOWN, DEVICE_SHUTDOWN -> close(t)
            }
        }
        close(realEnd)
        return out
    }

    /** Agrégat approximatif (sans ouvertures) pour les jours trop anciens pour les événements détaillés. */
    fun aggregate(start: Long, end: Long): Map<String, Long> {
        if (!hasPermission()) return emptyMap()
        val stats = runCatching { usm.queryAndAggregateUsageStats(start, end) }.getOrNull() ?: return emptyMap()
        return stats.filter { it.key !in ignored && it.value.totalTimeInForeground > 0 }
            .mapValues { it.value.totalTimeInForeground }
    }

    companion object {
        const val SCREEN_NON_INTERACTIVE = 16
        const val SCREEN_INTERACTIVE = 15
        const val KEYGUARD_SHOWN = 17
        const val KEYGUARD_HIDDEN = 18
        const val DEVICE_SHUTDOWN = 26
    }
}
