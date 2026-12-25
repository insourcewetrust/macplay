package app.declic.logic

import app.declic.data.DayUsage
import app.declic.model.AppState

/**
 * Tout ce qu'on sait d'une journée, en cours ou passée, sous une même forme.
 * Les apps qui ne comptent pas sont mises à part dans [excludedMin].
 */
data class DayFacts(
    val day: Long,
    val total: Int,
    val apps: Map<String, Int>,
    val opens: Map<String, Int>,
    val hourly: List<Int>,
    val web: Map<String, Int>,
    val budget: Int?,
    val limits: Map<String, Int>,
    val excludedMin: Int,
    val pauses: Int,
    val renounced: Int
) {
    companion object {
        /** null : aucune mesure ce jour-là. */
        fun of(s: AppState, usage: DayUsage, day: Long, today: Long): DayFacts? {
            val ex = s.settings.excluded.toSet()
            if (day == today) {
                val t = s.today.takeIf { it.epochDay == today }
                val all = usage.appMs.mapValues { (it.value / 60_000L).toInt() }
                return DayFacts(
                    day, (usage.totalMs / 60_000L).toInt(), all.filter { it.key !in ex && it.value > 0 },
                    (all.keys + t?.opens.orEmpty().keys).associateWith { Stats.opensToday(s, usage.opens, it, today) },
                    usage.hourlyMs.map { (it / 60_000L).toInt() }, t?.webMs.orEmpty().mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 },
                    s.program?.let { ProgramEngine.budget(it) }, Policy.dailyLimits(s), (usage.appMs.filterKeys { it in ex }.values.sum() / 60_000L).toInt(),
                    t?.pausesBy.orEmpty().values.sum(), t?.renouncedBy.orEmpty().values.sum()
                )
            }
            val r = s.history.firstOrNull { it.epochDay == day }?.takeIf { it.totalMinutes > 0 || it.apps.isNotEmpty() } ?: return null
            return DayFacts(
                day, r.totalMinutes, r.apps.filter { it.key !in ex && it.value > 0 },
                (r.apps.keys + r.guardOpens.keys).associateWith { Stats.opens(s, r, it) },
                r.hourly, r.web.filterValues { it > 0 }, r.budget, r.limits.orEmpty(), r.apps.filterKeys { it in ex }.values.sum(),
                r.pauses.values.sum(), r.renounced.values.sum()
            )
        }
    }
}
