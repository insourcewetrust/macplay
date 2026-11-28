package app.declic.logic

import app.declic.data.UsageRepository
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.model.AppCategory
import app.declic.model.DayRecord
import app.declic.model.Profile
import app.declic.model.WebCategory
import kotlin.math.roundToInt

data class AppStat(
    val pkg: String,
    val label: String,
    val category: AppCategory,
    val avgMinutes: Int,
    val avgOpens: Int,
    val share: Float
)

data class Report(
    val days: Int,
    val avgMinutes: Int,
    val avgOpens: Int,
    val apps: List<AppStat>,
    val categories: List<Pair<AppCategory, Int>>,
    val hourly: List<Int>,
    val web: List<Pair<WebCategory, Int>>,
    val peakHour: Int?
) {
    val yearlyDays: Int get() = (avgMinutes * 365 / 60 / 24)
    val hasData: Boolean get() = days > 0

    companion object {
        val EMPTY = Report(0, 0, 0, emptyList(), emptyList(), List(24) { 0 }, emptyList(), null)
    }
}

object Analyzer {

    fun analyze(history: List<DayRecord>, repo: UsageRepository, today: Long, maxDays: Int = 14, excluded: Set<String> = emptySet()): Report {
        val days = history.filter { !it.partial && it.epochDay >= today - maxDays && it.epochDay < today && it.totalMinutes > 0 }
        if (days.isEmpty()) {
            // Pas encore d'historique complet : on se sert de la journée en cours si elle est assez remplie.
            val partial = history.firstOrNull { it.epochDay == today && it.totalMinutes >= 30 } ?: return Report.EMPTY
            return build(listOf(partial), repo, scaleToDay = true, excluded)
        }
        return build(days, repo, scaleToDay = false, excluded)
    }

    /** Total d'une journée hors apps utilitaires. */
    private fun total(d: DayRecord, ex: Set<String>): Int =
        if (d.apps.isEmpty() || ex.isEmpty()) d.totalMinutes else d.apps.filterKeys { it !in ex }.values.sum()

    private fun build(days: List<DayRecord>, repo: UsageRepository, scaleToDay: Boolean, excluded: Set<String>): Report {
        val n = days.size.toDouble()
        val scale = if (scaleToDay) {
            val h = java.time.LocalTime.now().hour.coerceAtLeast(8)
            (16.0 / (h - 7).coerceAtLeast(1)).coerceIn(1.0, 3.0)
        } else 1.0

        val total = days.sumOf { total(it, excluded) } / n * scale
        val minutesByApp = HashMap<String, Double>()
        val opensByApp = HashMap<String, Double>()
        days.forEach { d ->
            d.apps.forEach { (p, m) -> minutesByApp[p] = (minutesByApp[p] ?: 0.0) + m }
            d.opens.forEach { (p, o) -> opensByApp[p] = (opensByApp[p] ?: 0.0) + o }
        }
        val preciseDays = days.count { it.precise }.coerceAtLeast(1)
        val apps = minutesByApp.entries
            .filter { it.key !in repo.ignored && it.key !in excluded }
            .map { (p, m) ->
                val avg = m / n * scale
                AppStat(
                    pkg = p,
                    label = repo.label(p),
                    category = repo.category(p),
                    avgMinutes = avg.roundToInt(),
                    avgOpens = ((opensByApp[p] ?: 0.0) / preciseDays * scale).roundToInt(),
                    share = if (total > 0) (avg / total).toFloat() else 0f
                )
            }
            .filter { it.avgMinutes > 0 || it.avgOpens > 0 }
            .sortedByDescending { it.avgMinutes }

        val cats = apps.groupBy { it.category }
            .map { (c, l) -> c to l.sumOf { it.avgMinutes } }
            .sortedByDescending { it.second }

        val withHourly = days.filter { it.hourly.size == 24 }
        val hourly = if (withHourly.isEmpty()) List(24) { 0 } else
            (0 until 24).map { h -> (withHourly.sumOf { it.hourly[h] } / withHourly.size.toDouble()).roundToInt() }
        val peak = if (hourly.any { it > 0 }) hourly.indices.maxByOrNull { hourly[it] } else null

        val webTotals = HashMap<WebCategory, Double>()
        days.forEach { d ->
            d.web.forEach { (k, m) ->
                runCatching { WebCategory.valueOf(k) }.getOrNull()?.let { webTotals[it] = (webTotals[it] ?: 0.0) + m }
            }
        }
        val web = webTotals.map { (c, m) -> c to (m / n).roundToInt() }.filter { it.second > 0 }.sortedByDescending { it.second }

        return Report(
            days = days.size,
            avgMinutes = total.roundToInt(),
            avgOpens = apps.sumOf { it.avgOpens },
            apps = apps,
            categories = cats,
            hourly = hourly,
            web = web,
            peakHour = peak
        )
    }

    /** Phrases d'analyse "effet miroir", affichées au moment de la révélation. */
    fun insights(r: Report, p: Profile): List<String> {
        if (!r.hasData) return listOf(
            "Pas encore assez d'historique sur ce téléphone. Déclic va observer tes 3 prochains jours pour affiner ton plan, en attendant on part de ton estimation."
        )
        val out = mutableListOf<String>()
        out += "Tu passes en moyenne ${fmtMin(r.avgMinutes)} par jour sur ton téléphone, soit environ ${r.yearlyDays} jours pleins par an."
        val diff = r.avgMinutes - p.estimatedMinutes
        if (diff > 20) out += "C'est ${fmtMin(diff)} de plus que ce que tu pensais. C'est normal, presque tout le monde sous-estime."
        else if (diff < -20) out += "C'est un peu moins que ton estimation : tu pars avec un bon ressenti de ton usage."
        r.apps.firstOrNull()?.let { top ->
            out += "${top.label} est ton app n°1 : ${fmtMin(top.avgMinutes)} par jour" +
                (if (top.avgOpens > 0) ", ouverte ${top.avgOpens} fois." else ".")
        }
        if (r.avgOpens > 0) out += "Tu ouvres des apps environ ${r.avgOpens} fois par jour. Chaque ouverture est une occasion de décrocher."
        r.peakHour?.let { h -> out += "Ton pic d'utilisation se situe entre ${fmtClock(h * 60)} et ${fmtClock((h + 1) * 60)}." }
        val night = (0..5).sumOf { r.hourly.getOrElse(it) { 0 } } + r.hourly.getOrElse(23) { 0 }
        if (night >= 20) out += "Tu passes ${fmtMin(night)} par nuit sur ton écran entre 23h et 6h. Ton sommeil en paie le prix."
        val risky = r.categories.filter { it.first.risk >= 0.8 }.sumOf { it.second }
        if (risky > 0 && r.avgMinutes > 0) {
            val pct = risky * 100 / r.avgMinutes
            out += "$pct % de ton temps part dans des apps conçues pour te retenir (réseaux, vidéo, jeux)."
        }
        return out
    }
}
