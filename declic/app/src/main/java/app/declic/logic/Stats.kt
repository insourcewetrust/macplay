package app.declic.logic

import app.declic.model.AppState
import app.declic.model.DayRecord
import kotlin.math.roundToInt

/** Statistiques d'ouvertures et de renoncement, à partir des compteurs du gardien. */
object Stats {

    /** Ouvertures d'une app un jour donné : compteur du gardien si dispo (renoncements exclus), sinon Android. */
    fun opens(r: DayRecord, pkg: String): Int = r.guardOpens[pkg] ?: r.opens[pkg] ?: 0

    /** Ouvertures quotidiennes cumulées des apps données, aujourd'hui inclus (temps réel). */
    fun series(s: AppState, days: List<Long>, pkgs: Set<String>, today: Long): List<Int> {
        val byDay = s.history.associateBy { it.epochDay }
        return days.map { d ->
            if (d == today && s.today.epochDay == today) pkgs.sumOf { s.today.opens[it] ?: 0 }
            else byDay[d]?.let { r -> pkgs.sumOf { opens(r, it) } } ?: 0
        }
    }

    /** Moyenne par jour sur les jours complets de [from, to). null si aucun jour connu. */
    fun avgPerDay(s: AppState, pkgs: Set<String>, from: Long, to: Long): Double? {
        val days = s.history.filter { !it.partial && it.epochDay in from until to }
        if (days.isEmpty()) return null
        return days.sumOf { r -> pkgs.sumOf { opens(r, it) } }.toDouble() / days.size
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
