package app.declic.logic

import app.declic.data.fmtMin
import app.declic.model.AppState
import app.declic.model.DayRecord
import app.declic.model.Program
import app.declic.model.StepLog
import app.declic.model.round5
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

data class BadgeDef(val id: String, val emoji: String, val title: String, val desc: String)

object Badges {
    val ALL = listOf(
        BadgeDef("engagement", "🤝", "Premier pas", "Tu t'es engagé dans ton programme."),
        BadgeDef("jour1", "🌱", "Première victoire", "Une journée complète sous ton budget."),
        BadgeDef("serie3", "🔥", "Sur la lancée", "3 jours de suite sous ton budget."),
        BadgeDef("serie7", "⚡", "Une semaine nette", "7 jours de suite sous ton budget."),
        BadgeDef("serie14", "🌟", "Deux semaines", "14 jours de suite sous ton budget."),
        BadgeDef("serie30", "🏆", "Un mois solide", "30 jours de suite sous ton budget."),
        BadgeDef("heure", "⏳", "Une heure regagnée", "60 minutes récupérées sur ton point de départ."),
        BadgeDef("journee", "🌍", "Une journée regagnée", "24 heures récupérées au total."),
        BadgeDef("semaine", "🚀", "Une semaine regagnée", "168 heures récupérées au total."),
        BadgeDef("renonce", "🙌", "Lâcher prise", "Tu as renoncé à ouvrir une app après la pause."),
        BadgeDef("renonce10", "🧘", "Maître de soi", "10 renoncements volontaires."),
        BadgeDef("palier", "🪜", "Palier franchi", "Tu as validé une semaine du programme."),
        BadgeDef("mi", "🏔️", "Mi-parcours", "La moitié du programme est derrière toi."),
        BadgeDef("objectif", "🎯", "Objectif atteint", "Tu as atteint ton budget final."),
        BadgeDef("journal", "📓", "Introspection", "5 bilans du soir remplis.")
    )

    fun def(id: String) = ALL.firstOrNull { it.id == id }
}

/**
 * Le programme de sevrage : comme pour arrêter de fumer, on baisse par paliers hebdomadaires.
 * Une semaine réussie (au moins 4 jours sur 7 sous le budget) fait passer au palier suivant,
 * sinon on consolide le palier actuel une semaine de plus, sans culpabiliser.
 */
object ProgramEngine {

    fun factor(p: Program?): Double {
        if (p == null) return 1.0
        return min(1.0, (p.stepIndex + 1).toDouble() / p.totalSteps)
    }

    /** Palier en vigueur un jour donné, retrouvé dans le journal du programme. */
    fun stepAt(p: Program, day: Long): Int = when {
        day >= p.stepStartEpochDay -> p.stepIndex
        else -> p.logs.firstOrNull { day >= it.startEpochDay && day < it.endEpochDay }?.stepIndex ?: 0
    }

    fun factorAt(p: Program?, day: Long): Double {
        if (p == null) return 1.0
        return min(1.0, (stepAt(p, day) + 1).toDouble() / p.totalSteps)
    }

    fun budgetForStep(p: Program, step: Int): Int {
        val f = min(1.0, (step + 1).toDouble() / p.totalSteps)
        if (p.targetMinutes >= p.baselineMinutes) return p.targetMinutes
        val v = p.baselineMinutes * (p.targetMinutes.toDouble() / p.baselineMinutes).pow(f)
        return max(p.targetMinutes, round5(v))
    }

    fun budget(p: Program): Int = budgetForStep(p, p.stepIndex)

    fun curve(p: Program): List<Int> = (0 until p.totalSteps).map { budgetForStep(p, it) }

    fun daysLeftInStep(p: Program, today: Long): Int = (p.stepStartEpochDay + 7 - today).toInt().coerceIn(0, 7)

    fun reductionPct(p: Program): Int =
        if (p.baselineMinutes <= 0) 0 else ((1.0 - budget(p).toDouble() / p.baselineMinutes) * 100).roundToInt()

    private fun under(r: DayRecord, fallback: Int): Boolean = r.totalMinutes <= (r.budget ?: fallback)

    fun streak(s: AppState, today: Long): Int {
        val p = s.program ?: return 0
        val byDay = s.history.associateBy { it.epochDay }
        var n = 0
        var d = today - 1
        while (d >= p.startEpochDay) {
            val r = byDay[d] ?: break
            if (r.partial || !under(r, budget(p))) break
            n++
            d--
        }
        return n
    }

    fun reclaimedMinutes(s: AppState): Int {
        val p = s.program ?: return 0
        return s.history.filter { it.epochDay >= p.startEpochDay && !it.partial }
            .sumOf { max(0, p.baselineMinutes - it.totalMinutes) }
    }

    fun last7Average(s: AppState, today: Long): Int? {
        val days = s.history.filter { !it.partial && it.epochDay in (today - 7) until today }
        if (days.isEmpty()) return null
        return days.sumOf { it.totalMinutes } / days.size
    }

    /** Score Déclic sur 100 : régularité, progression, constance. */
    fun score(s: AppState, today: Long): Int {
        val p = s.program ?: return 0
        val days = s.history.filter { !it.partial && it.epochDay in (today - 7) until today && it.epochDay >= p.startEpochDay }
        val adherence = if (days.isEmpty()) 0.5 else days.count { under(it, budget(p)) }.toDouble() / days.size
        val avg = last7Average(s, today)
        val reduction = if (avg == null || p.baselineMinutes <= p.targetMinutes) 0.3 else
            ((p.baselineMinutes - avg).toDouble() / (p.baselineMinutes - p.targetMinutes)).coerceIn(0.0, 1.0)
        val st = min(streak(s, today), 7) / 7.0
        return (adherence * 50 + reduction * 30 + st * 20).roundToInt().coerceIn(0, 100)
    }

    /**
     * Point de départ recalculé quand la liste des apps non comptées change. Sans ça, exclure WhatsApp
     * après coup ferait passer ses minutes pour du temps regagné, et le budget resterait trop large.
     * Toujours calculé à partir des mêmes jours : le refaire dix fois donne le même résultat.
     */
    fun rebase(s: AppState): AppState {
        val p = s.program ?: return s
        if (!p.calibrated) return s
        val full = s.history.filter { !it.partial && (it.totalMinutes > 0 || it.apps.isNotEmpty()) }.sortedBy { it.epochDay }
        val before = full.filter { it.epochDay in (p.startEpochDay - 14) until p.startEpochDay }
        val days = when {
            p.baselineDays.isNotEmpty() -> full.filter { it.epochDay in p.baselineDays }
            before.size >= 3 -> before
            else -> full.take(3)
        }
        if (days.size < 3) return s
        val base = max((days.sumOf { it.totalMinutes } / days.size.toDouble()).roundToInt(), 15)
        val target = min(s.profile.targetMinutes, base)
        if (base == p.baselineMinutes && target == p.targetMinutes) return s
        val np = p.copy(baselineMinutes = base, targetMinutes = target)
        return s.copy(program = np, history = s.history.map { r ->
            if (r.budget == null || r.epochDay < p.startEpochDay) r
            else r.copy(budget = budgetForStep(np, stepAt(np, r.epochDay)))
        })
    }

    /** Recalibre le point de départ après la période d'observation (3 jours complets). */
    fun calibrate(s: AppState, today: Long): Pair<AppState, String?> {
        val p = s.program ?: return s to null
        if (p.calibrated) return s to null
        val days = s.history.filter { !it.partial && it.epochDay < today && it.totalMinutes > 0 }.takeLast(7)
        if (days.size < 3) return s to null
        val avg = max((days.sumOf { it.totalMinutes } / days.size.toDouble()).roundToInt(), 15)
        val newTarget = min(s.profile.targetMinutes, avg)
        val steps = Recommender.stepsFor(avg, newTarget, s.profile)
        val np = p.copy(baselineMinutes = avg, targetMinutes = newTarget, totalSteps = steps, calibrated = true, baselineDays = days.map { it.epochDay })
        val limits = s.limits.map { l ->
            val m = days.sumOf { it.apps[l.pkg] ?: 0 } / days.size
            val o = days.sumOf { Stats.opens(s, it, l.pkg) } / days.size
            if (l.finalDaily == 0 || m == 0) l else l.copy(
                baselineMinutes = m,
                baselineOpens = o,
                startDaily = max(l.finalDaily ?: 0, round5(m.toDouble())),
                startOpens = if (o >= 5) max(l.finalOpens ?: 0, o) else l.startOpens
            )
        }
        return s.copy(program = np, limits = limits) to
            "Analyse terminée : ton vrai point de départ est ${fmtMin(avg)} par jour. Ton plan est recalé dessus."
    }

    /** Évalue les semaines écoulées et fait avancer (ou consolider) le programme. */
    fun evaluate(s: AppState, today: Long): Pair<AppState, List<String>> {
        var p = s.program ?: return s to emptyList()
        val msgs = mutableListOf<String>()
        var guard = 0
        while (today >= p.stepStartEpochDay + 7 && guard++ < 60) {
            val start = p.stepStartEpochDay
            val end = start + 7
            val b = budget(p)
            val days = s.history.filter { it.epochDay in start until end && !it.partial }
            val ok = days.count { under(it, b) }
            val needed = ceil(days.size * 4.0 / 7.0).toInt()
            val advance = days.size < 3 || ok >= needed
            val log = StepLog(p.stepIndex, start, end, b, ok, days.size, advance)
            p = if (advance && p.stepIndex + 1 < p.totalSteps) {
                val next = p.stepIndex + 1
                msgs += "Palier validé ($ok/${days.size} jours réussis) ! Nouveau budget : ${fmtMin(budgetForStep(p, next))} par jour."
                p.copy(stepIndex = next, stepStartEpochDay = end, logs = p.logs + log)
            } else if (advance) {
                if (!p.finished) msgs += "Tu as atteint ton objectif final. On passe en mode maintien, bravo !"
                p.copy(stepStartEpochDay = end, logs = p.logs + log, finished = true)
            } else {
                msgs += "Semaine difficile ($ok/${days.size}). On consolide ce palier une semaine de plus, tu vas y arriver."
                p.copy(stepStartEpochDay = end, logs = p.logs + log)
            }
        }
        return s.copy(program = p) to msgs
    }

    fun newBadges(s: AppState, today: Long): List<String> {
        val have = s.badges.keys
        val earned = mutableListOf<String>()
        fun check(id: String, cond: Boolean) { if (cond && id !in have) earned += id }
        val p = s.program
        check("engagement", s.settings.committedAt > 0)
        if (p != null) {
            val st = streak(s, today)
            val anyOk = s.history.any { !it.partial && it.epochDay >= p.startEpochDay && under(it, budget(p)) }
            check("jour1", anyOk)
            check("serie3", st >= 3)
            check("serie7", st >= 7)
            check("serie14", st >= 14)
            check("serie30", st >= 30)
            val rec = reclaimedMinutes(s)
            check("heure", rec >= 60)
            check("journee", rec >= 24 * 60)
            check("semaine", rec >= 168 * 60)
            check("palier", p.logs.any { it.advanced })
            check("mi", p.stepIndex + 1 >= ceil(p.totalSteps / 2.0))
            check("objectif", p.finished)
        }
        check("renonce", s.totalRenounced >= 1)
        check("renonce10", s.totalRenounced >= 10)
        check("journal", s.checkins.size >= 5)
        return earned
    }
}
