package app.declic.data

import android.content.Context
import app.declic.logic.ProgramEngine
import app.declic.model.AppState
import app.declic.model.DayRecord

object Services {
    lateinit var usage: UsageRepository
        private set

    @Synchronized
    fun init(ctx: Context) {
        Store.init(ctx)
        if (!::usage.isInitialized) usage = UsageRepository(ctx.applicationContext)
    }
}

/**
 * Construit et maintient l'historique jour par jour (au-delà de la rétention d'Android),
 * indispensable pour suivre la progression sur des semaines et des mois.
 */
object History {
    private const val BACKFILL_DAYS = 28
    private const val KEEP_DAYS = 400

    fun snapshot() {
        val repo = Services.usage
        if (!repo.hasPermission()) return
        val today = Day.today()
        val existing = Store.value.history.associateBy { it.epochDay }
        val fresh = mutableMapOf<Long, DayRecord>()

        for (d in (today - BACKFILL_DAYS) until today) {
            val old = existing[d]
            if (old != null && !old.partial) continue
            val rec = buildRecord(d, old) ?: continue
            fresh[d] = rec
        }

        val u = repo.today(force = true)
        val s = Store.value
        val todayRec = DayRecord(
            epochDay = today,
            totalMinutes = (u.totalMs / 60_000L).toInt(),
            apps = u.appMs.mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 },
            opens = u.opens,
            hourly = u.hourlyMs.map { (it / 60_000L).toInt() },
            web = s.today.webMs.mapValues { (it.value / 60_000L).toInt() },
            budget = s.program?.let { ProgramEngine.budget(it) },
            guardOpens = if (s.today.epochDay == today) s.today.opens else emptyMap(),
            pauses = if (s.today.epochDay == today) s.today.pausesBy else emptyMap(),
            renounced = if (s.today.epochDay == today) s.today.renouncedBy else emptyMap(),
            partial = true,
            precise = true
        )
        fresh[today] = todayRec

        Store.update { st ->
            val map = st.history.associateBy { it.epochDay }.toMutableMap()
            fresh.forEach { (d, r) ->
                val prev = map[d]
                // On garde le budget et le web enregistrés pendant la journée.
                map[d] = r.copy(
                    guardOpens = r.guardOpens.ifEmpty { prev?.guardOpens ?: emptyMap() },
                    pauses = r.pauses.ifEmpty { prev?.pauses ?: emptyMap() },
                    renounced = r.renounced.ifEmpty { prev?.renounced ?: emptyMap() },
                    budget = r.budget ?: prev?.budget,
                    web = if (r.web.isEmpty()) prev?.web ?: emptyMap() else r.web
                )
            }
            val list = map.values.filter { it.epochDay > today - KEEP_DAYS }.sortedBy { it.epochDay }
            Exclusions.recount(st.copy(history = list))
        }
    }

    private fun buildRecord(d: Long, old: DayRecord?): DayRecord? {
        val repo = Services.usage
        val u = repo.day(d)
        if (u.hasData && u.totalMs > 0) {
            return DayRecord(
                epochDay = d,
                totalMinutes = (u.totalMs / 60_000L).toInt(),
                apps = u.appMs.mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 },
                opens = u.opens,
                hourly = u.hourlyMs.map { (it / 60_000L).toInt() },
                web = old?.web ?: emptyMap(),
                budget = old?.budget,
                partial = false,
                precise = true
            )
        }
        if (old != null) return old.copy(partial = false)
        val agg = repo.aggregate(Day.start(d), Day.start(d + 1))
        if (agg.isEmpty()) return null
        val total = agg.values.sum()
        // Les agrégats Android débordent parfois sur plusieurs jours : on écarte les valeurs aberrantes.
        if (total > 20L * 3_600_000L) return null
        return DayRecord(
            epochDay = d,
            totalMinutes = (total / 60_000L).toInt(),
            apps = agg.mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 },
            partial = false,
            precise = false
        )
    }
}

/** Gestion des apps utilitaires exclues du temps d'écran. */
object Exclusions {
    /** Recalcule les totaux de l'historique quand la liste des exclusions change. */
    fun recount(s: AppState): AppState {
        val ex = s.settings.excluded.toSet()
        return s.copy(history = s.history.map { r ->
            if (r.apps.isEmpty()) r else r.copy(totalMinutes = r.apps.filterKeys { it !in ex }.values.sum())
        })
    }

    fun set(list: List<String>) {
        Store.update { recount(it.copy(settings = it.settings.copy(excluded = list.distinct()))) }
        Services.usage.invalidate()
    }
}
