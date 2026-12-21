package app.declic.data

import android.content.Context
import app.declic.logic.Policy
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

    fun invalidateUsage() {
        if (::usage.isInitialized) usage.invalidate()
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
        // Juste après minuit : les derniers compteurs de la veille d'abord, la journée finalisée ensuite.
        Store.roll()
        val today = Day.today()
        val existing = Store.value.history.associateBy { it.epochDay }
        val fresh = mutableMapOf<Long, DayRecord>()

        for (d in (today - BACKFILL_DAYS) until today) {
            val old = existing[d]
            if (old != null && !old.partial) continue
            val rec = finish(d, repo.day(d), old) { repo.aggregate(Day.start(d), Day.start(d + 1)) } ?: continue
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
            web = if (s.today.epochDay == today) s.today.webMs.mapValues { (it.value / 60_000L).toInt() } else emptyMap(),
            budget = s.program?.let { ProgramEngine.budget(it) },
            limits = Policy.dailyLimits(s),
            guardOpens = if (s.today.epochDay == today) s.today.opens else emptyMap(),
            pauses = if (s.today.epochDay == today) s.today.pausesBy else emptyMap(),
            renounced = if (s.today.epochDay == today) s.today.renouncedBy else emptyMap(),
            partial = true,
            precise = true
        )
        fresh[today] = todayRec

        Store.update { st ->
            val map = st.history.associateBy { it.epochDay }.toMutableMap()
            fresh.forEach { (d, r) -> map[d] = merge(map[d], r) }
            val list = map.values.filter { it.epochDay > today - KEEP_DAYS }.sortedBy { it.epochDay }
            Exclusions.recount(st.copy(history = list))
        }
    }

    /** On garde ce qui n'a été mesuré que pendant la journée : budget, limites, web, compteurs du gardien. */
    internal fun merge(prev: DayRecord?, r: DayRecord): DayRecord {
        if (prev == null) return r
        // Limite durcie en cours de journée : c'est la plus large du jour qui compte pour l'enveloppe.
        // Mais au changement de palier (budget différent), la nouvelle remplace l'ancienne.
        val a = prev.limits
        val b = r.limits
        val limits = if (a == null || b == null || prev.budget != r.budget) b ?: a
        else b.mapValues { (k, v) -> maxOf(v, a[k] ?: 0) }
        return r.copy(
            guardOpens = r.guardOpens.ifEmpty { prev.guardOpens },
            pauses = r.pauses.ifEmpty { prev.pauses },
            renounced = r.renounced.ifEmpty { prev.renounced },
            budget = r.budget ?: prev.budget,
            limits = limits,
            web = r.web.ifEmpty { prev.web }
        )
    }

    /** Enregistrement définitif d'une journée terminée, ou null si on ne sait rien du temps passé. */
    internal fun finish(d: Long, u: DayUsage, old: DayRecord?, aggregate: () -> Map<String, Long>): DayRecord? {
        if (u.hasData && u.totalMs > 0) {
            return DayRecord(
                epochDay = d,
                totalMinutes = (u.totalMs / 60_000L).toInt(),
                apps = u.appMs.mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 },
                opens = u.opens,
                hourly = u.hourlyMs.map { (it / 60_000L).toInt() },
                partial = false,
                precise = true
            )
        }
        // Une journée sans aucune mesure de temps reste incomplète : ce n'est pas un succès à 0 minute.
        if (old != null && (old.totalMinutes > 0 || old.apps.isNotEmpty())) return old.copy(partial = false)
        val agg = aggregate()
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
    /** Recalcule les totaux de l'historique et le point de départ quand la liste des exclusions change. */
    fun recount(s: AppState): AppState {
        val ex = s.settings.excluded.toSet()
        return ProgramEngine.rebase(s.copy(history = s.history.map { r ->
            if (r.apps.isEmpty()) r else r.copy(totalMinutes = r.apps.filterKeys { it !in ex }.values.sum())
        }))
    }

    fun set(list: List<String>) {
        Store.update { recount(it.copy(settings = it.settings.copy(excluded = list.distinct()))) }
        Services.invalidateUsage()
    }
}
