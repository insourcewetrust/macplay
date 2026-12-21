package app.declic.logic

import app.declic.model.AppState
import app.declic.model.DayRecord
import kotlin.math.roundToInt

/** Statistiques d'ouvertures et de renoncement, à partir des compteurs du gardien. */
object Stats {

    /**
     * Ouvertures d'une app un jour donné. Dès que le gardien a compté quelque chose ce jour-là, c'est lui
     * qui fait foi : une app absente de son compteur n'a pas été ouverte (renoncement ou blocage).
     * Il ne suit pas les apps exclues : pour elles, et sans gardien, on garde le chiffre d'Android.
     */
    fun opens(s: AppState, r: DayRecord, pkg: String): Int = count(s, r.guardOpens, r.opens, pkg)

    fun opensToday(s: AppState, androidOpens: Map<String, Int>, pkg: String, today: Long): Int =
        count(s, if (s.today.epochDay == today) s.today.opens else emptyMap(), androidOpens, pkg)

    private fun count(s: AppState, guard: Map<String, Int>, android: Map<String, Int>, pkg: String): Int =
        guard[pkg] ?: if (guard.isEmpty() || pkg in s.settings.excluded) android[pkg] ?: 0 else 0

    /** Ouvertures quotidiennes cumulées des apps données, aujourd'hui inclus (temps réel). */
    fun series(s: AppState, days: List<Long>, pkgs: Set<String>, today: Long): List<Int> {
        val byDay = s.history.associateBy { it.epochDay }
        return days.map { d ->
            if (d == today && s.today.epochDay == today) pkgs.sumOf { s.today.opens[it] ?: 0 }
            else byDay[d]?.let { r -> pkgs.sumOf { opens(s, r, it) } } ?: 0
        }
    }

    /** Moyenne par jour sur les jours complets de [from, to). null si aucun jour connu. */
    fun avgPerDay(s: AppState, pkgs: Set<String>, from: Long, to: Long): Double? {
        val days = s.history.filter { !it.partial && it.epochDay in from until to }
        if (days.isEmpty()) return null
        return days.sumOf { r -> pkgs.sumOf { opens(s, r, it) } }.toDouble() / days.size
    }

    data class Renounce(val renounced: Int, val pauses: Int) {
        val pct: Int? get() = if (pauses == 0) null else (renounced * 100.0 / pauses).roundToInt()
    }

    /** Taux de renoncement à la pause d'intention depuis [from] (aujourd'hui inclus). */
    fun renounce(s: AppState, from: Long, today: Long, pkg: String? = null): Renounce {
        var r = 0
        var p = 0
        s.history.filter { it.epochDay in from until today }.forEach { d ->
            if (pkg == null) { r += d.renounced.values.sum(); p += d.pauses.values.sum() }
            else { r += d.renounced[pkg] ?: 0; p += d.pauses[pkg] ?: 0 }
        }
        if (s.today.epochDay == today) {
            if (pkg == null) { r += s.today.renouncedBy.values.sum(); p += s.today.pausesBy.values.sum() }
            else { r += s.today.renouncedBy[pkg] ?: 0; p += s.today.pausesBy[pkg] ?: 0 }
        }
        return Renounce(r, p)
    }
}
