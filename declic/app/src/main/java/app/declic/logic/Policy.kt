package app.declic.logic

import app.declic.data.Day
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.model.AppCategory
import app.declic.model.AppLimit
import app.declic.model.AppState
import app.declic.model.PendingChange
import app.declic.model.Schedule
import app.declic.model.WebCategory
import app.declic.model.WebLimit
import java.util.UUID
import kotlin.math.min

enum class BlockReason(val emoji: String, val title: String) {
    DAILY("⏰", "Temps écoulé"),
    OPENS("🚪", "Plus d'ouvertures aujourd'hui"),
    WEEKLY("📅", "Limite de la semaine atteinte"),
    MONTHLY("🗓️", "Limite du mois atteinte"),
    BUDGET("🎯", "Budget du jour épuisé"),
    SCHEDULE("🌙", "Plage sans écran"),
    FOCUS("🎧", "Session focus en cours"),
    BLOCKED_APP("⛔", "App bloquée"),
    WEB("🌐", "Site bloqué"),
    PROTECTION("🛡️", "Mode Béton actif")
}

sealed class Verdict {
    data object Allow : Verdict()
    data class Limited(val remainingMs: Long) : Verdict()
    data class Block(val reason: BlockReason, val detail: String) : Verdict()
}

sealed class EditResult {
    data object Applied : EditResult()
    data class Scheduled(val applyAt: Long) : EditResult()
    data class Refused(val why: String) : EditResult()
}

/**
 * Les règles du jeu. Deux principes :
 * 1. Quand une limite est atteinte, c'est fini pour la journée : pas de bouton "+15 min".
 * 2. Durcir ses règles est immédiat, les assouplir demande un délai (ou est impossible en Mode Béton).
 */
object Policy {

    /** Apps VPN connues : en lancer une coupe le filtre DNS de Déclic. */
    val VPN_APPS = setOf(
        "com.nordvpn.android", "com.expressvpn.vpn", "ch.protonvpn.android", "com.surfshark.vpnclient.android",
        "de.mobileconcepts.cyberghost", "free.vpn.unblock.proxy.turbovpn", "com.cloudflare.onedotonedotone",
        "hotspotshield.android.vpn", "com.privateinternetaccess.android", "net.mullvad.mullvadvpn",
        "com.tunnelbear.android", "org.torproject.android", "org.torproject.torbrowser", "com.windscribe.vpn",
        "com.psiphon3", "com.psiphon3.subscription", "com.ixolit.ipvanish", "com.avast.android.secureline",
        "com.atlasvpn.free.android.proxy.secure", "com.vpn.free.hotspot.secure.vpnify", "com.zaz.vpn",
        "com.fast.free.unblock.secure.vpn", "com.kaspersky.secure.connection", "com.norton.vpn"
    )

    fun isStrict(s: AppState, now: Long = System.currentTimeMillis()) = now < s.settings.strictUntil

    /** Moment où un blocage se lève (null = pas de fin pendant le programme). */
    fun blockedUntil(s: AppState, r: BlockReason, now: Long = System.currentTimeMillis()): Long? {
        val today = Day.of(now)
        return when (r) {
            BlockReason.DAILY, BlockReason.OPENS, BlockReason.BUDGET -> Day.start(today + 1)
            BlockReason.WEEKLY -> Day.start(Day.weekStart(today) + 7)
            BlockReason.MONTHLY -> Day.start(java.time.LocalDate.ofEpochDay(today).plusMonths(1).withDayOfMonth(1).toEpochDay())
            BlockReason.FOCUS -> s.focusUntil
            BlockReason.SCHEDULE -> activeSchedule(s, now)?.let { sc ->
                val endToday = Day.start(today) + sc.end * 60_000L
                if (endToday > now) endToday else endToday + 86_400_000L
            }
            else -> null
        }
    }

    private fun covers(sc: Schedule, minute: Int, dow: Int, prevDow: Int): Boolean {
        if (!sc.enabled || sc.start == sc.end) return false
        return if (sc.start < sc.end) minute in sc.start until sc.end && dow in sc.days
        else (minute >= sc.start && dow in sc.days) || (minute < sc.end && prevDow in sc.days)
    }

    /**
     * Plage sans écran en cours. Les plages qui s'enchaînent (Coucher jusqu'à 8h puis Réveil serein
     * jusqu'à 8h45) sont fusionnées : on annonce directement la vraie heure de fin.
     */
    fun activeSchedule(s: AppState, now: Long = System.currentTimeMillis()): Schedule? {
        val minute = Day.minuteOfDay()
        val today = Day.of(now)
        val first = s.schedules.firstOrNull { covers(it, minute, Day.dayOfWeek(today), Day.dayOfWeek(today - 1)) } ?: return null
        var merged = first
        val used = mutableSetOf(first.id)
        repeat(4) {
            val end = merged.end
            val endDay = if (end > minute) today else today + 1
            val next = s.schedules.firstOrNull {
                it.id !in used && covers(it, end, Day.dayOfWeek(endDay), Day.dayOfWeek(endDay - 1))
            } ?: return merged
            used += next.id
            merged = merged.copy(name = "${merged.name} puis ${next.name}", end = next.end)
        }
        return merged
    }

    fun isDistracting(s: AppState, pkg: String, cat: AppCategory): Boolean =
        s.limits.any { it.pkg == pkg } || cat.risk >= 0.6

    private fun usedInRange(s: AppState, pkg: String, fromDay: Long, today: Long): Long =
        s.history.filter { it.epochDay in fromDay until today }.sumOf { (it.apps[pkg] ?: 0).toLong() } * 60_000L

    /** Les enveloppes ne comptent jamais l'usage d'avant l'engagement. */
    private fun countFrom(s: AppState, periodStart: Long): Long {
        val c = if (s.settings.committedAt > 0) Day.of(s.settings.committedAt) else periodStart
        return maxOf(periodStart, c)
    }

    data class Envelope(val usedMs: Long, val limitMs: Long, val prorated: Boolean)

    /** Enveloppe de la semaine, au prorata des jours restants si l'engagement date de cette semaine. */
    fun weekEnvelope(s: AppState, l: AppLimit, f: Double, today: Long, appMsToday: Long): Envelope? {
        val w = l.currentWeekly(f) ?: return null
        val ws = Day.weekStart(today)
        val from = countFrom(s, ws)
        val active = (ws + 7 - from).coerceIn(1, 7)
        return Envelope(usedInRange(s, l.pkg, from, today) + appMsToday, w * 60_000L * active / 7, active < 7)
    }

    fun monthEnvelope(s: AppState, l: AppLimit, f: Double, today: Long, appMsToday: Long): Envelope? {
        val m = l.currentMonthly(f) ?: return null
        val ms = Day.monthStart(today)
        val len = java.time.LocalDate.ofEpochDay(today).lengthOfMonth().toLong()
        val from = countFrom(s, ms)
        val active = (ms + len - from).coerceIn(1, len)
        return Envelope(usedInRange(s, l.pkg, from, today) + appMsToday, m * 60_000L * active / len, active < len)
    }

    /** Une jauge affichable : ce qui est consommé, la limite, et quand ça se recharge. */
    data class Gauge(val label: String, val used: Long, val limit: Long, val isCount: Boolean, val reset: String) {
        val ratio: Float get() = if (limit <= 0) 1f else used.toFloat() / limit
        val exhausted: Boolean get() = used >= limit
        val leftMs: Long get() = limit - used
    }

    fun gauges(s: AppState, l: AppLimit, appMsToday: Long, opensToday: Int, today: Long = Day.today()): List<Gauge> {
        val f = ProgramEngine.factor(s.program)
        val out = mutableListOf<Gauge>()
        l.currentDaily(f)?.takeIf { it > 0 }?.let { out += Gauge("Aujourd'hui", appMsToday, it * 60_000L, false, "demain") }
        l.currentOpens(f)?.let { out += Gauge("Ouvertures", opensToday.toLong(), it.toLong(), true, "demain") }
        if (l.currentDaily(f) != 0) {
            weekEnvelope(s, l, f, today, appMsToday)?.let { out += Gauge("Semaine", it.usedMs, it.limitMs, false, "lundi") }
            monthEnvelope(s, l, f, today, appMsToday)?.let { out += Gauge("Mois", it.usedMs, it.limitMs, false, "le 1er") }
        }
        return out
    }

    /** Statut court et précis pour un blocage : "Bloquée jusqu'à lundi"... */
    fun blockedLabel(s: AppState, r: BlockReason, now: Long = System.currentTimeMillis()): String = when (r) {
        BlockReason.DAILY -> "Fini pour aujourd'hui"
        BlockReason.OPENS -> "Plus d'ouvertures aujourd'hui"
        BlockReason.WEEKLY -> "Bloquée jusqu'à lundi"
        BlockReason.MONTHLY -> "Bloquée jusqu'au 1er"
        BlockReason.BUDGET -> "Budget du jour atteint"
        BlockReason.SCHEDULE -> activeSchedule(s, now)?.let { "En pause jusqu'à ${fmtClock(it.end)}" } ?: "En pause"
        BlockReason.FOCUS -> "Focus jusqu'à ${Day.dateTime(s.focusUntil).substringAfter("à ")}"
        BlockReason.BLOCKED_APP -> "Bloquée"
        BlockReason.WEB -> "Bloqué"
        BlockReason.PROTECTION -> "Fermée"
    }

    fun evaluateApp(
        s: AppState,
        pkg: String,
        cat: AppCategory,
        appMsToday: Long,
        totalMsToday: Long,
        opensToday: Int,
        essential: Boolean,
        now: Long = System.currentTimeMillis()
    ): Verdict {
        if (essential) return Verdict.Allow
        // Pass d'urgence en cours : accès temporaire, le temps compte quand même.
        if (s.passPkg == pkg && now < s.passUntil) return Verdict.Limited(s.passUntil - now)
        val limit = s.limits.firstOrNull { it.pkg == pkg }
        val f = ProgramEngine.factor(s.program)
        val distracting = limit != null || cat.risk >= 0.6
        val today = Day.of(now)

        if (distracting) {
            if (now < s.focusUntil) {
                return Verdict.Block(BlockReason.FOCUS, "Ta session focus se termine à ${Day.dateTime(s.focusUntil).substringAfter("à ")}. Tiens bon, c'est presque fini.")
            }
            activeSchedule(s, now)?.let { sc ->
                return Verdict.Block(BlockReason.SCHEDULE, "${sc.name} jusqu'à ${fmtClock(sc.end)}. Ton téléphone se repose, toi aussi.")
            }
        }

        var remaining = Long.MAX_VALUE
        if (limit != null) {
            val daily = limit.currentDaily(f)
            if (daily != null) {
                if (daily == 0) return Verdict.Block(BlockReason.BLOCKED_APP, "${limit.label} est bloquée pendant tout ton programme.")
                val left = daily * 60_000L - appMsToday
                if (left <= 0) return Verdict.Block(BlockReason.DAILY, "Tu as utilisé tes ${fmtMin(daily)} de ${limit.label} aujourd'hui. Rendez-vous demain !")
                remaining = min(remaining, left)
            }
            limit.currentOpens(f)?.let { max ->
                if (opensToday > max) return Verdict.Block(BlockReason.OPENS, "Tu as ouvert ${limit.label} $max fois aujourd'hui, c'était ton maximum.")
            }
            weekEnvelope(s, limit, f, today, appMsToday)?.let { e ->
                val left = e.limitMs - e.usedMs
                if (left <= 0) return Verdict.Block(
                    BlockReason.WEEKLY,
                    "Tu as utilisé ${fmtMs(e.usedMs)} de ${limit.label} cette semaine, ton enveloppe était de ${fmtMs(e.limitMs)}" +
                        (if (e.prorated) " (calculée sur les jours depuis ton engagement)" else "") + ". Elle se recharge lundi."
                )
                remaining = min(remaining, left)
            }
            monthEnvelope(s, limit, f, today, appMsToday)?.let { e ->
                val left = e.limitMs - e.usedMs
                if (left <= 0) return Verdict.Block(
                    BlockReason.MONTHLY,
                    "Tu as utilisé ${fmtMs(e.usedMs)} de ${limit.label} ce mois-ci, ton enveloppe était de ${fmtMs(e.limitMs)}. Elle se recharge le 1er."
                )
                remaining = min(remaining, left)
            }
        }

        val p = s.program
        if (distracting && p != null && s.settings.totalBudgetEnforced && p.calibrated) {
            val b = ProgramEngine.budget(p)
            val left = b * 60_000L - totalMsToday
            if (left <= 0) return Verdict.Block(BlockReason.BUDGET, "Tu as atteint ton budget de ${fmtMin(b)} d'écran pour aujourd'hui. Les apps essentielles restent accessibles.")
            remaining = min(remaining, left)
        }
        return if (remaining == Long.MAX_VALUE) Verdict.Allow else Verdict.Limited(remaining)
    }

    fun webVerdict(s: AppState, cat: WebCategory, msToday: Long, now: Long = System.currentTimeMillis()): Verdict {
        if (now < s.focusUntil) return Verdict.Block(BlockReason.FOCUS, "${cat.label} : en pause pendant ta session focus.")
        activeSchedule(s, now)?.let { sc ->
            return Verdict.Block(BlockReason.SCHEDULE, "${cat.label} : en pause pendant « ${sc.name} » jusqu'à ${fmtClock(sc.end)}.")
        }
        val l = s.web.firstOrNull { it.category == cat && it.enabled } ?: return Verdict.Allow
        val lim = l.current(ProgramEngine.factor(s.program))
        if (lim == 0) return Verdict.Block(BlockReason.WEB, "Les sites « ${cat.label} » sont bloqués sur tous tes navigateurs.")
        val left = lim * 60_000L - msToday
        if (left <= 0) return Verdict.Block(BlockReason.WEB, "Tu as utilisé tes ${fmtMin(lim)} de ${cat.label.lowercase()} sur le web aujourd'hui.")
        return Verdict.Limited(left)
    }

    /** Catégories à couper au niveau DNS (tous navigateurs et toutes apps). */
    fun blockedWebCategories(s: AppState, now: Long = System.currentTimeMillis()): Set<WebCategory> {
        if (now < s.focusUntil || activeSchedule(s, now) != null) {
            return WebCategory.entries.filter { it != WebCategory.ACTUS }.toSet()
        }
        val f = ProgramEngine.factor(s.program)
        val today = Day.of(now)
        return s.web.filter { it.enabled }.filter { l ->
            val lim = l.current(f)
            val used = if (s.today.epochDay == today) s.today.webMs[l.category.name] ?: 0L else 0L
            lim == 0 || used >= lim * 60_000L
        }.map { it.category }.toSet()
    }

    // ---------------- Modifications des règles ----------------

    private fun le(a: Int?, b: Int?): Boolean = when {
        a == null -> b == null
        b == null -> true
        else -> a <= b
    }

    private fun leD(a: Double?, b: Double?): Boolean = when {
        a == null -> b == null
        b == null -> true
        else -> a <= b
    }

    fun isStricter(new: AppLimit, old: AppLimit?): Boolean {
        if (old == null) return true
        return le(new.finalDaily, old.finalDaily) && le(new.finalOpens, old.finalOpens) &&
            leD(new.weeklyDays, old.weeklyDays) && leD(new.monthlyDays, old.monthlyDays) &&
            (new.intentionPause || !old.intentionPause)
    }

    private fun loosen(title: String, build: (PendingChange) -> PendingChange): EditResult {
        val s = Store.value
        val now = System.currentTimeMillis()
        if (isStrict(s, now)) {
            return EditResult.Refused("Mode Béton actif jusqu'au ${Day.dateTime(s.settings.strictUntil)}. Tes règles ne peuvent que se durcir d'ici là.")
        }
        val applyAt = now + s.profile.pace.increaseDelayHours * 3_600_000L
        val change = build(PendingChange(UUID.randomUUID().toString(), now, applyAt, title))
        Store.update { it.copy(pending = it.pending + change) }
        return EditResult.Scheduled(applyAt)
    }

    fun submitAppLimit(new: AppLimit): EditResult {
        val old = Store.value.limits.firstOrNull { it.pkg == new.pkg }
        if (isStricter(new, old)) {
            Store.update { s -> s.copy(limits = s.limits.filter { it.pkg != new.pkg } + new) }
            return EditResult.Applied
        }
        return loosen("Assouplir ${new.label}") { it.copy(appLimit = new) }
    }

    fun submitRemoveApp(pkg: String, label: String): EditResult =
        loosen("Retirer la limite de $label") { it.copy(removePkg = pkg) }

    fun submitWebLimit(new: WebLimit): EditResult {
        val old = Store.value.web.firstOrNull { it.category == new.category }
        val stricter = old == null || !old.enabled ||
            (new.enabled && new.finalDaily <= old.finalDaily)
        if (stricter) {
            Store.update { s -> s.copy(web = s.web.filter { it.category != new.category } + new) }
            return EditResult.Applied
        }
        return loosen("Assouplir ${new.category.label} (web)") { it.copy(webLimit = new) }
    }

    fun submitSchedule(new: Schedule): EditResult {
        val old = Store.value.schedules.firstOrNull { it.id == new.id }
        val stricter = old == null || (new.enabled && new.copy(enabled = true) == old.copy(enabled = true))
        if (stricter) {
            Store.update { s -> s.copy(schedules = s.schedules.filter { it.id != new.id } + new) }
            return EditResult.Applied
        }
        return loosen("Modifier « ${new.name} »") { it.copy(schedule = new) }
    }

    fun submitRemoveSchedule(sc: Schedule): EditResult {
        if (!sc.enabled) {
            Store.update { s -> s.copy(schedules = s.schedules.filter { it.id != sc.id }) }
            return EditResult.Applied
        }
        return loosen("Supprimer « ${sc.name} »") { it.copy(removeScheduleId = sc.id) }
    }

    fun submitTotalBudget(enforced: Boolean): EditResult {
        if (enforced) {
            Store.update { it.copy(settings = it.settings.copy(totalBudgetEnforced = true)) }
            return EditResult.Applied
        }
        return loosen("Ne plus bloquer au-delà du budget du jour") { it.copy(totalBudgetEnforced = false) }
    }

    fun submitRemoveEssential(pkg: String, label: String): EditResult {
        // Retirer une app des essentielles la rend limitable : c'est plus strict.
        Store.update { s -> s.copy(settings = s.settings.copy(essentials = s.settings.essentials - pkg)) }
        return EditResult.Applied
    }

    fun submitAddEssential(pkg: String, label: String): EditResult {
        val s = Store.value
        val cat = app.declic.data.Services.usage.category(pkg)
        if ((cat.risk < 0.6 && s.limits.none { it.pkg == pkg }) || (cat == AppCategory.MESSAGERIE && !isStrict(s))) {
            Store.update {
                it.copy(
                    limits = it.limits.filter { l -> l.pkg != pkg },
                    settings = it.settings.copy(essentials = (it.settings.essentials + pkg).distinct())
                )
            }
            return EditResult.Applied
        }
        val limited = s.limits.any { it.pkg == pkg }
        return loosen(if (limited) "Ne plus limiter $label et la rendre toujours accessible" else "Rendre $label toujours accessible") {
            it.copy(addEssential = pkg, removePkg = if (limited) pkg else null)
        }
    }

    fun submitVpnOff(): EditResult = loosen("Couper le filtre web") { it.copy(vpnOff = true) }

    /** Exclure une app du temps d'écran : immédiat pour une app utilitaire, délai de réflexion sinon. */
    fun submitExclude(pkg: String, label: String): EditResult {
        val s = Store.value
        val cat = app.declic.data.Services.usage.category(pkg)
        val limited = s.limits.any { it.pkg == pkg }
        val safe = ((app.declic.data.Utilities.isUtility(pkg, cat) || cat.risk < 0.6) && !limited) ||
            (cat == AppCategory.MESSAGERIE && !isStrict(s))
        if (safe) {
            if (limited) Store.update { st -> st.copy(limits = st.limits.filter { it.pkg != pkg }) }
            app.declic.data.Exclusions.set(s.settings.excluded + pkg)
            return EditResult.Applied
        }
        // App limitée : l'exclure retire aussi sa limite, c'est un assouplissement.
        return loosen(if (limited) "Ne plus limiter ni compter $label" else "Ne plus compter $label dans le temps d'écran") {
            it.copy(addExcluded = pkg, removePkg = if (limited) pkg else null)
        }
    }

    /** Recompter une app est plus strict : toujours immédiat. */
    fun submitInclude(pkg: String): EditResult {
        app.declic.data.Exclusions.set(Store.value.settings.excluded - pkg)
        return EditResult.Applied
    }

    // ---------------- Pass d'urgence ----------------

    fun passesPerWeek(s: AppState): Int = when (s.profile.pace) {
        app.declic.model.Pace.DOUX -> 3
        app.declic.model.Pace.EQUILIBRE -> 2
        app.declic.model.Pace.INTENSE -> 1
    }

    fun passesLeft(s: AppState, today: Long = Day.today()): Int =
        (passesPerWeek(s) - s.passes.count { it.epochDay >= Day.weekStart(today) }).coerceAtLeast(0)

    /** null si un pass est possible, sinon la raison. */
    fun passRefusal(s: AppState, reason: BlockReason, now: Long = System.currentTimeMillis()): String? = when {
        reason == BlockReason.BLOCKED_APP || reason == BlockReason.PROTECTION || reason == BlockReason.WEB -> "Pas de pass pour une app bloquée pendant tout le programme."
        isStrict(s, now) -> "Pas de pass d'urgence en Mode Béton : c'est tout son principe."
        passesLeft(s) == 0 -> "Plus de pass d'urgence cette semaine. Ils se rechargent lundi."
        else -> null
    }

    fun usePass(pkg: String, label: String, minutes: Int, reason: String) = Store.update { s ->
        val now = System.currentTimeMillis()
        s.copy(
            passes = s.passes + app.declic.model.PassUse(now, Day.of(now), pkg, label, minutes, reason),
            passPkg = pkg,
            passUntil = now + minutes * 60_000L
        )
    }

    fun submitStopProgram(): EditResult = loosen("Arrêter le programme") { it.copy(stopProgram = true) }

    fun startStrict(days: Int) = Store.update { s ->
        val until = System.currentTimeMillis() + days * 86_400_000L
        s.copy(settings = s.settings.copy(strictUntil = maxOf(s.settings.strictUntil, until)))
    }

    fun startFocus(minutes: Int) = Store.update { s ->
        val until = System.currentTimeMillis() + minutes * 60_000L
        s.copy(focusUntil = maxOf(s.focusUntil, until))
    }

    /** Annuler un assouplissement en attente est toujours permis (c'est plus strict). */
    fun cancelPending(id: String) = Store.update { s -> s.copy(pending = s.pending.filter { it.id != id }) }

    /** Messageries : communiquer n'est pas le problème, on peut les libérer sans délai (hors Mode Béton). */
    private fun isMessaging(pkg: String?): Boolean =
        pkg != null && runCatching { app.declic.data.Services.usage.category(pkg) == AppCategory.MESSAGERIE }.getOrDefault(false)

    private fun isMessagingChange(c: PendingChange): Boolean {
        val pkgs = listOfNotNull(c.addExcluded, c.addEssential, c.removePkg)
        val onlyThat = c.appLimit == null && c.webLimit == null && c.schedule == null && c.removeScheduleId == null &&
            c.totalBudgetEnforced == null && !c.stopProgram && !c.vpnOff
        return onlyThat && pkgs.isNotEmpty() && pkgs.all { isMessaging(it) }
    }

    fun applyDue(s: AppState, now: Long): AppState {
        val (due, rest) = s.pending.partition { it.applyAt <= now || isMessagingChange(it) }
        if (due.isEmpty()) return s
        var st = s.copy(pending = rest)
        for (c in due) {
            c.appLimit?.let { l -> st = st.copy(limits = st.limits.filter { it.pkg != l.pkg } + l) }
            c.removePkg?.let { p -> st = st.copy(limits = st.limits.filter { it.pkg != p }) }
            c.webLimit?.let { w -> st = st.copy(web = st.web.filter { it.category != w.category } + w) }
            c.schedule?.let { sc -> st = st.copy(schedules = st.schedules.filter { it.id != sc.id } + sc) }
            c.removeScheduleId?.let { id -> st = st.copy(schedules = st.schedules.filter { it.id != id }) }
            c.totalBudgetEnforced?.let { b -> st = st.copy(settings = st.settings.copy(totalBudgetEnforced = b)) }
            c.addEssential?.let { p ->
                st = st.copy(settings = st.settings.copy(essentials = (st.settings.essentials + p).distinct()))
            }
            if (c.vpnOff) st = st.copy(settings = st.settings.copy(vpnWanted = false))
            c.addExcluded?.let { p ->
                st = app.declic.data.Exclusions.recount(
                    st.copy(settings = st.settings.copy(excluded = (st.settings.excluded + p).distinct()))
                )
            }
            if (c.stopProgram) st = st.copy(program = null)
        }
        return st
    }
}
