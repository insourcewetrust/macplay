package app.declic.logic

import app.declic.data.InstalledApp
import app.declic.data.fmtMin
import app.declic.model.AppCategory
import app.declic.model.AppLimit
import app.declic.model.Goal
import app.declic.model.Moment
import app.declic.model.Profile
import app.declic.model.Program
import app.declic.model.Schedule
import app.declic.model.Trigger
import app.declic.model.WebCategory
import app.declic.model.WebLimit
import app.declic.model.round5
import kotlin.math.ceil
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Suggestion<T>(val item: T, val selected: Boolean)

data class Plan(
    val program: Program,
    val limits: List<Suggestion<AppLimit>>,
    val web: List<Suggestion<WebLimit>>,
    val schedules: List<Suggestion<Schedule>>
)

/**
 * Moteur de recommandation : croise l'usage réel, les objectifs et les réponses du questionnaire
 * pour proposer des limites qui ont du sens (et pas juste "-30 % partout").
 */
object Recommender {

    private val neverLimit = setOf(AppCategory.PRODUCTIVITE, AppCategory.MUSIQUE, AppCategory.NAVIGATION)

    private fun goalBoost(goal: Goal, cat: AppCategory): Double = when (goal) {
        Goal.SOMMEIL -> when (cat) { AppCategory.VIDEO -> 1.3; AppCategory.SOCIAL -> 1.2; AppCategory.JEUX -> 1.15; else -> 1.0 }
        Goal.CONCENTRATION -> when (cat) {
            AppCategory.SOCIAL, AppCategory.ACTUS -> 1.3; AppCategory.MESSAGERIE -> 1.2
            AppCategory.VIDEO, AppCategory.JEUX -> 1.1; else -> 1.0
        }
        Goal.PROCHES -> when (cat) { AppCategory.SOCIAL, AppCategory.JEUX, AppCategory.VIDEO -> 1.2; else -> 1.0 }
        Goal.SERENITE -> when (cat) { AppCategory.ACTUS -> 1.5; AppCategory.SOCIAL, AppCategory.PARIS -> 1.3; else -> 1.0 }
        Goal.PASSION -> when (cat) { AppCategory.VIDEO -> 1.3; AppCategory.JEUX, AppCategory.SOCIAL -> 1.2; else -> 1.0 }
        Goal.ADDICTION -> when (cat) {
            AppCategory.ADULTE, AppCategory.PARIS -> 1.5; AppCategory.JEUX -> 1.3; AppCategory.SOCIAL -> 1.2; else -> 1.0
        }
    }

    private fun boost(p: Profile, cat: AppCategory): Double {
        if (p.goals.isEmpty()) return 1.0
        val main = goalBoost(p.goals.first(), cat)
        val others = p.goals.drop(1).maxOfOrNull { goalBoost(it, cat) } ?: 1.0
        return main * (1.0 + (others - 1.0) * 0.5)
    }

    fun stepsFor(baseline: Int, target: Int, p: Profile): Int {
        if (target >= baseline) return 2
        val r = ln(target.toDouble() / baseline) / ln(1 - p.pace.weeklyRate)
        return ceil(r).toInt().coerceIn(3, 16)
    }

    fun build(p: Profile, r: Report, installedAll: List<InstalledApp>, today: Long, excluded: Set<String> = emptySet()): Plan {
        val installed = installedAll.filter { it.pkg !in excluded }
        val calibrated = r.days >= 3
        val baseline = if (r.hasData) max(r.avgMinutes, 15) else p.estimatedMinutes
        val target = min(p.targetMinutes, baseline)
        val steps = stepsFor(baseline, target, p)
        val program = Program(
            startEpochDay = today,
            baselineMinutes = baseline,
            targetMinutes = target,
            totalSteps = steps,
            stepIndex = 0,
            stepStartEpochDay = today,
            calibrated = calibrated
        )
        val ratio = (target.toDouble() / baseline).coerceIn(0.05, 1.0)
        val reflexive = p.triggers.any { it == Trigger.REFLEXE || it == Trigger.ENNUI || it == Trigger.FUITE }

        val stats: List<AppStat> = if (r.hasData) r.apps else estimateFromInstalled(p, installed, baseline)

        val scored = stats
            .filter { it.category !in neverLimit && it.pkg !in excluded }
            .map { s ->
                val sink = if (s.category in p.sinks) 1.4 else 1.0
                val score = (s.avgMinutes + s.avgOpens * 0.8) * s.category.risk * boost(p, s.category) * sink
                s to score
            }
            .sortedByDescending { it.second }

        val limits = mutableListOf<Suggestion<AppLimit>>()
        for ((s, score) in scored) {
            // Messageries : on ne les limite que si tu les as toi-même citées comme un piège.
            if (s.category == AppCategory.MESSAGERIE && AppCategory.MESSAGERIE !in p.sinks) continue
            val forcedBlock = s.category == AppCategory.ADULTE ||
                (s.category == AppCategory.PARIS && (Goal.ADDICTION in p.goals || AppCategory.PARIS in p.sinks))
            if (!forcedBlock && (score < 8 || limits.size >= 8)) continue
            limits += Suggestion(limitFor(s, p, ratio, reflexive, forcedBlock, r.hasData), selected = forcedBlock || score >= 15)
        }

        // Apps à risque installées mais peu utilisées (ou sans historique) : proposées décochées.
        if (limits.size < 4) {
            installed.filter { a ->
                a.category.risk >= 0.8 && limits.none { it.item.pkg == a.pkg } && stats.none { it.pkg == a.pkg }
            }.take(4 - limits.size).forEach { a ->
                limits += Suggestion(
                    AppLimit(
                        pkg = a.pkg, label = a.label, category = a.category,
                        startDaily = 30, finalDaily = 15, intentionPause = true,
                        weeklyDays = 6.0, monthlyDays = 25.0,
                        reason = "Installée et conçue pour capter ton attention : une petite limite préventive."
                    ),
                    selected = a.category in p.sinks
                )
            }
        }

        return Plan(program, limits, webFor(p, r, ratio), schedulesFor(p))
    }

    private fun limitFor(
        s: AppStat, p: Profile, ratio: Double, reflexive: Boolean, block: Boolean, measured: Boolean
    ): AppLimit {
        if (block) {
            return AppLimit(
                pkg = s.pkg, label = s.label, category = s.category,
                baselineMinutes = s.avgMinutes, baselineOpens = s.avgOpens,
                startDaily = 0, finalDaily = 0,
                reason = "${s.category.emoji} ${s.category.label} : pas de demi-mesure, on coupe tout de suite. C'est ce qui marche le mieux pour ce type de contenu."
            )
        }
        val squeeze = when {
            s.category.risk >= 1.0 -> 0.7
            s.category.risk >= 0.8 -> 0.85
            else -> 1.0
        } * (if (s.category in p.sinks) 0.85 else 1.0)

        val start = round5(s.avgMinutes.toDouble())
        val final = if (s.avgMinutes < 10) max(5, round5(s.avgMinutes * 0.6)) else
            min(start, round5(s.avgMinutes * ratio * squeeze))

        val opensStart = s.avgOpens.takeIf { it >= 5 }
        val opensFinal = opensStart?.let {
            max(2, ceil(it * ratio.coerceAtLeast(0.25) * (if (reflexive) 0.6 else 0.8)).toInt()).coerceAtMost(it)
        }

        val pause = s.category.risk >= 0.8 && (reflexive || s.avgOpens >= 20)
        val why = buildString {
            if (measured) append("Aujourd'hui : ${fmtMin(s.avgMinutes)} par jour")
            else append("Estimation : environ ${fmtMin(s.avgMinutes)} par jour")
            if (s.avgOpens > 0) append(", ${s.avgOpens} ouvertures")
            append(". Objectif : ${fmtMin(final)}")
            if (opensFinal != null) append(" et $opensFinal ouvertures max")
            append(".")
            p.goals.firstOrNull()?.let { g ->
                if (goalBoost(g, s.category) > 1.0) append(" Prioritaire pour ton objectif «\u00A0${g.label.lowercase()}\u00A0».")
            }
            if (pause) append(" Une pause de respiration s'affichera avant chaque ouverture.")
            if (!measured) append(" Sera recalibré après 3 jours d'observation.")
        }
        return AppLimit(
            pkg = s.pkg, label = s.label, category = s.category,
            baselineMinutes = s.avgMinutes, baselineOpens = s.avgOpens,
            startDaily = start, finalDaily = final,
            startOpens = opensStart, finalOpens = opensFinal,
            weeklyDays = if (p.pace == app.declic.model.Pace.DOUX) 6.5 else 6.0,
            monthlyDays = 25.0,
            intentionPause = pause,
            reason = why
        )
    }

    private fun estimateFromInstalled(p: Profile, installed: List<InstalledApp>, baseline: Int): List<AppStat> {
        val candidates = installed.filter { it.category in p.sinks && it.category.risk >= 0.6 }
        if (candidates.isEmpty()) return emptyList()
        val each = (baseline * 0.55 / candidates.size).roundToInt().coerceAtLeast(10)
        return candidates.map { AppStat(it.pkg, it.label, it.category, each, 0, 0f) }
    }

    private fun webFor(p: Profile, r: Report, ratio: Double): List<Suggestion<WebLimit>> {
        val measured = r.web.toMap()
        return WebCategory.entries.mapNotNull { c ->
            val m = measured[c] ?: 0
            val inSinks = c.appCategory in p.sinks
            when {
                c == WebCategory.ADULTE -> Suggestion(
                    WebLimit(c, startDaily = 0, finalDaily = 0, reason = "Bloqué sur tous les navigateurs, sans limite de temps."),
                    selected = inSinks || Goal.ADDICTION in p.goals
                )
                c == WebCategory.PARIS -> Suggestion(
                    WebLimit(c, startDaily = 0, finalDaily = 0, reason = "Sites de paris et casinos bloqués partout."),
                    selected = inSinks || Goal.ADDICTION in p.goals
                )
                inSinks || m >= 15 -> {
                    val start = if (m > 0) round5(m.toDouble()) else 30
                    val final = min(start, round5(start * ratio * 0.7))
                    Suggestion(
                        WebLimit(
                            c, startDaily = start, finalDaily = final,
                            reason = if (m > 0) "Tu y passes ${fmtMin(m)} par jour dans ton navigateur. Objectif : ${fmtMin(final)}."
                            else "Tu as indiqué que ${c.label.lowercase()} te prend du temps. On limite aussi côté navigateur."
                        ),
                        selected = true
                    )
                }
                c == WebCategory.ACTUS && Goal.SERENITE in p.goals -> Suggestion(
                    WebLimit(c, startDaily = 30, finalDaily = 15, reason = "Moins d'infos anxiogènes : 15 min par jour suffisent pour rester informé."),
                    selected = true
                )
                else -> null
            }
        }
    }

    private fun schedulesFor(p: Profile): List<Suggestion<Schedule>> {
        val out = mutableListOf<Suggestion<Schedule>>()
        val night = Goal.SOMMEIL in p.goals || Moment.LIT in p.moments || Moment.SOIREE in p.moments
        out += Suggestion(
            Schedule("nuit", "Coucher", "🌙", start = (p.bedtime - 30 + 1440) % 1440, end = p.wake),
            selected = night
        )
        out += Suggestion(
            Schedule("reveil", "Réveil serein", "☀️", start = p.wake, end = (p.wake + 45) % 1440),
            selected = Moment.REVEIL in p.moments
        )
        if (Moment.REPAS in p.moments || Goal.PROCHES in p.goals) {
            out += Suggestion(Schedule("repas", "Repas", "🍽️", start = 12 * 60 + 15, end = 13 * 60 + 15), selected = Moment.REPAS in p.moments)
            out += Suggestion(Schedule("diner", "Dîner", "🕯️", start = 19 * 60 + 45, end = 20 * 60 + 45), selected = Moment.REPAS in p.moments)
        }
        if (Goal.CONCENTRATION in p.goals || Moment.TRAVAIL in p.moments) {
            out += Suggestion(
                Schedule("focus", "Focus travail", "🎯", start = 9 * 60, end = 12 * 60, days = listOf(1, 2, 3, 4, 5)),
                selected = Goal.CONCENTRATION in p.goals && Moment.TRAVAIL in p.moments
            )
        }
        return out
    }
}
