package app.declic.ui.main

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.BlockReason
import app.declic.logic.Policy
import app.declic.logic.Verdict
import app.declic.model.AppLimit
import app.declic.model.AppState
import app.declic.model.WebLimit
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Gap
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.Meter
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico

/** L'état d'une app ou d'un site en deux infos : [value] (combien il reste, ou quand ça rouvre) et [line] (pourquoi). */
data class Status(val blocked: Boolean, val value: String, val line: String?, val warn: Boolean = false)

/** Quand ça rouvre, dit simplement : "à 15h40", "demain", "lundi", "1 janv.". */
fun backAt(until: Long, now: Long = System.currentTimeMillis()): String {
    val today = Day.of(now)
    val d = Day.of(until)
    val minute = Day.minuteOf(until)
    return when {
        d == today -> "à ${fmtClock(minute)}"
        d == today + 1 && minute == 0 -> "demain"
        d == today + 1 -> "demain à ${fmtClock(minute)}"
        d <= today + 7 -> Day.long(d).substringBefore(' ').lowercase()
        else -> "le ${Day.short(d)}"
    }
}

/** "jusqu'à 15h40", "jusqu'à demain", "jusqu'au 1 janv.". */
fun untilText(until: Long, now: Long = System.currentTimeMillis()): String = backAt(until, now).let {
    if (it.startsWith("à ")) "jusqu'$it" else if (it.startsWith("le ")) "jusqu'au ${it.drop(3)}" else "jusqu'à $it"
}

fun plural(n: Int, word: String): String = "$n $word" + if (n > 1) "s" else ""

/** Pourquoi c'est fermé, en quelques mots. */
fun whyBlocked(s: AppState, r: BlockReason): String = when (r) {
    BlockReason.DAILY -> "Temps du jour utilisé"
    BlockReason.OPENS -> "Ouvertures du jour utilisées"
    BlockReason.WEEKLY -> "Temps de la semaine utilisé"
    BlockReason.MONTHLY -> "Temps du mois utilisé"
    BlockReason.BUDGET -> "Budget total du jour atteint"
    BlockReason.SCHEDULE -> Policy.activeSchedule(s)?.name ?: "Horaire sans écran"
    BlockReason.FOCUS -> "Concentration en cours"
    BlockReason.BLOCKED_APP -> "Pendant tout le programme"
    BlockReason.WEB -> "Temps du jour utilisé"
    BlockReason.PROTECTION -> "Mode Béton"
}

fun appStatus(s: AppState, l: AppLimit, usage: DayUsage): Status {
    val appMs = usage.appMs[l.pkg] ?: 0L
    val opens = Store.opensToday(l.pkg)
    val free = l.pkg in s.settings.essentials || l.pkg in s.settings.excluded
    val v = Policy.evaluateApp(s, l.pkg, l.category, appMs, usage.totalMs, opens, free)
    if (v is Verdict.Block) {
        val until = Policy.blockedUntil(s, v.reason)
        return Status(true, until?.let { backAt(it).replaceFirstChar { c -> c.uppercase() } } ?: "Bloquée", whyBlocked(s, v.reason))
    }
    if (free) return Status(false, "Libre", "Toujours accessible")
    val now = System.currentTimeMillis()
    val remaining = (v as? Verdict.Limited)?.remainingMs
    if (s.passPkg == l.pkg && now < s.passUntil) return Status(false, fmtMs(s.passUntil - now), "Pass d'urgence en cours", true)

    val gauges = Policy.gauges(s, l, appMs, opens)
    val opensLeft = gauges.firstOrNull { it.isCount }?.let { (it.limit - it.used).coerceAtLeast(0).toInt() }
    val tightest = gauges.filter { !it.isCount }.minByOrNull { it.leftMs }
    val line = when {
        opensLeft == 0 -> "Dernière ouverture du jour"
        remaining != null && (tightest == null || remaining < tightest.leftMs - 30_000L) -> "Selon ton budget total du jour"
        tightest?.label == "Semaine" -> "Pour le reste de la semaine"
        tightest?.label == "Mois" -> "Pour le reste du mois"
        opensLeft != null && remaining != null -> if (opensLeft > 1) "Encore $opensLeft ouvertures" else "Encore 1 ouverture"
        else -> null
    }
    val value = when {
        remaining != null -> fmtMs(remaining)
        opensLeft != null -> plural(opensLeft, "ouverture")
        else -> "Libre"
    }
    return Status(false, value, line, (remaining != null && remaining < 5 * 60_000L) || opensLeft == 0)
}

fun siteStatus(s: AppState, w: WebLimit): Status {
    val used = if (s.today.epochDay == Day.today()) s.today.webMs[w.category.name] ?: 0L else 0L
    return when (val v = Policy.webVerdict(s, w.category, used)) {
        is Verdict.Block -> {
            val lim = w.current(app.declic.logic.ProgramEngine.factor(s.program))
            val until = when {
                v.reason != BlockReason.WEB -> Policy.blockedUntil(s, v.reason)
                lim > 0 -> Day.start(Day.today() + 1)
                else -> null
            }
            Status(true, until?.let { backAt(it).replaceFirstChar { c -> c.uppercase() } } ?: "Bloqués", if (until == null) "En permanence" else whyBlocked(s, v.reason))
        }
        is Verdict.Limited -> Status(false, fmtMs(v.remainingMs), "Dans tes navigateurs", v.remainingMs < 5 * 60_000L)
        Verdict.Allow -> Status(false, "Libre", null)
    }
}

@Composable
fun AppStatusRow(l: AppLimit, st: Status, onClick: () -> Unit) = ListRow(
    title = l.label, subtitle = st.line, leading = { AppIcon(l.pkg, l.label, dimmed = st.blocked) },
    value = st.value, valueColor = if (st.blocked) C.inkSoft else if (st.warn) C.warn else C.ink, onClick = onClick
)

@Composable
fun SiteStatusRow(w: WebLimit, st: Status, onClick: () -> Unit) = ListRow(
    title = "Sites : ${w.category.label.lowercase()}", subtitle = st.line,
    leading = { IconTile(Ico.web(w.category), tint = if (st.blocked) C.inkSoft else C.ink) },
    value = st.value, valueColor = if (st.blocked) C.inkSoft else if (st.warn) C.warn else C.ink, onClick = onClick
)

/** Toutes les jauges d'une app : temps, ouvertures, semaine, mois. */
@Composable
fun GaugeRows(s: AppState, l: AppLimit, usage: DayUsage) {
    Policy.gauges(s, l, usage.appMs[l.pkg] ?: 0L, Store.opensToday(l.pkg)).forEachIndexed { i, g ->
        if (i > 0) Gap()
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (g.label) { "Aujourd'hui" -> "Temps du jour"; "Ouvertures" -> "Ouvertures du jour"; "Semaine" -> "Temps de la semaine"; else -> "Temps du mois" },
                    style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f)
                )
                Text(
                    if (g.isCount) "${g.used} sur ${g.limit}" else "${fmtMs(g.used)} sur ${fmtMs(g.limit)}",
                    style = MaterialTheme.typography.bodySmall, color = if (g.exhausted) C.over else C.inkSoft
                )
            }
            Spacer(Modifier.height(10.dp))
            Meter(g.ratio)
        }
    }
}

fun delayLabel(h: Int) = if (h >= 48) "${h / 24} jours" else "$h heures"

fun daysLabel(days: List<Int>): String = when {
    days.size == 7 -> "tous les jours"
    days == listOf(1, 2, 3, 4, 5) -> "en semaine"
    days == listOf(6, 7) -> "le week-end"
    else -> days.joinToString(" ") { listOf("lun", "mar", "mer", "jeu", "ven", "sam", "dim")[it - 1] }
}

/** La limite d'une app en quelques mots, pour les listes. */
fun limitLabel(s: AppState, l: AppLimit): String {
    val f = app.declic.logic.ProgramEngine.factor(s.program)
    val d = l.currentDaily(f)
    val o = l.currentOpens(f)
    return when {
        d == 0 -> "Bloquée"
        d != null -> "${fmtMin(d)} / jour"
        o != null -> "$o ouv. / jour"
        else -> "Pause avant"
    }
}
