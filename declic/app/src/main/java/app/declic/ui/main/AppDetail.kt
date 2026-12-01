package app.declic.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.UsageRepository
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.Stats
import app.declic.model.AppCategory
import app.declic.model.AppState
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Bars
import app.declic.ui.components.Card
import app.declic.ui.components.Group
import app.declic.ui.components.Hairline
import app.declic.ui.components.IconTile
import app.declic.ui.components.Overline
import app.declic.ui.components.ProgressLine
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.StatCell
import app.declic.ui.components.Tag
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

private fun clockOf(ms: Long): String {
    val t = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    return fmtClock(t.hour * 60 + t.minute)
}

private fun fmtSec(ms: Long): String = if (ms < 60_000L) "${ms / 1000} s" else fmtMs(ms)

/** Minutes par heure, à partir des visites. */
private fun hourlyOf(sessions: List<UsageRepository.Session>, dayStart: Long): List<Int> {
    val h = LongArray(24)
    sessions.forEach { s ->
        var t = s.start
        while (t < s.end) {
            val idx = ((t - dayStart) / 3_600_000L).toInt().coerceIn(0, 23)
            val hourEnd = dayStart + (idx + 1) * 3_600_000L
            val pieceEnd = minOf(s.end, hourEnd)
            h[idx] += pieceEnd - t
            t = if (pieceEnd > t) pieceEnd else s.end
        }
    }
    return h.map { (it / 60_000L).toInt() }
}

/** Lecture comportementale de l'usage d'une app aujourd'hui. */
private fun behavior(s: AppState, pkg: String, sessions: List<UsageRepository.Session>, hourly: List<Int>, today: Long): List<String> {
    val out = mutableListOf<String>()
    if (sessions.isEmpty()) return listOf("Pas encore utilisée aujourd'hui. Ça, c'est une bonne journée pour cette app.")
    val n = sessions.size
    val total = sessions.sumOf { it.ms }
    val avg = total / n
    when {
        avg < 60_000L -> out += "Tes visites durent en moyenne ${fmtSec(avg)} : des consultations éclair, typiques d'un réflexe (vérifier une notification, scroller un instant)."
        avg < 5 * 60_000L -> out += "Visites courtes (${fmtSec(avg)} en moyenne) mais répétées : l'app te happe souvent, sans te garder longtemps. La pause avant ouverture est la meilleure parade."
        avg >= 10 * 60_000L -> out += "De longues visites, ${fmtMs(avg)} en moyenne : une fois dedans, tu as du mal à en sortir. Une limite de temps marche mieux ici qu'une limite d'ouvertures."
        else -> out += "Tes visites durent en moyenne ${fmtMs(avg)}."
    }
    val short = sessions.count { it.ms < 60_000L }
    if (n >= 5 && short * 100 / n >= 40) out += "${short * 100 / n} % de tes visites durent moins d'une minute."
    if (n >= 5) {
        val span = sessions.last().end - sessions.first().start
        if (span > 0) out += "Tu y es revenu en moyenne toutes les ${fmtMs(span / n)}, entre ${clockOf(sessions.first().start)} et ${clockOf(sessions.last().end)}."
    }
    sessions.maxByOrNull { it.ms }?.let { l -> if (l.ms >= 15 * 60_000L) out += "Ta plus longue visite : ${fmtMs(l.ms)}, à partir de ${clockOf(l.start)}." }
    val peak = hourly.indices.maxByOrNull { hourly[it] }
    if (peak != null && hourly[peak] > 0) out += "C'est entre ${fmtClock(peak * 60)} et ${fmtClock((peak + 1) * 60)} que tu y passes le plus de temps (${fmtMin(hourly[peak])})."
    val evening = (21..23).sumOf { hourly[it] }
    val totMin = hourly.sum()
    if (totMin > 0 && evening * 100 / totMin >= 30) out += "${evening * 100 / totMin} % de ton temps sur cette app est après 21h."
    val past = s.history.filter { !it.partial && it.epochDay in (today - 7) until today }
    if (past.isNotEmpty()) {
        val avg7 = past.sumOf { it.apps[pkg] ?: 0 } / past.size
        val d = totMin - avg7
        if (avg7 > 0 && kotlin.math.abs(d) >= 5) out += if (d > 0) "${fmtMin(d)} de plus que ta moyenne des 7 derniers jours (${fmtMin(avg7)})." else "${fmtMin(-d)} de moins que ta moyenne des 7 derniers jours (${fmtMin(avg7)})."
    }
    val r = Stats.renounce(s, today - 6, today, pkg)
    r.pct?.let { out += "Quand la pause s'affiche, tu laisses tomber dans $it % des cas (${r.renounced} sur ${r.pauses}, 7 jours)." }
    return out
}

@Composable
fun AppDetailPage(pkg: String, usage: DayUsage, onBack: () -> Unit) {
    val s by Store.state.collectAsStateWithLifecycle()
    val repo = Services.usage
    val label = remember(pkg) { repo.label(pkg) }
    val cat: AppCategory = remember(pkg) { repo.category(pkg) }
    val today = Day.today()
    val dayStart = Day.start(today)
    val sessions by produceState(emptyList<UsageRepository.Session>(), pkg, usage) {
        value = withContext(Dispatchers.IO) { repo.sessions(pkg, dayStart, Day.start(today + 1)) }
    }
    val limit = s.limits.firstOrNull { it.pkg == pkg }
    var edit by remember { mutableStateOf(false) }
    val hourly = hourlyOf(sessions, dayStart)
    val minutes = ((usage.appMs[pkg] ?: sessions.sumOf { it.ms }) / 60_000L).toInt()
    val guardOpens = Store.opensToday(pkg)
    val opens = if (guardOpens > 0) guardOpens else sessions.size

    Page(label, overline = cat.label, onBack = onBack) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, label, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                if (limit != null) {
                    val sum = summarize(s, limit, usage)
                    if (sum.blocked) Tag(sum.headline, C.over, C.overSoft) else Text(sum.headline, style = MaterialTheme.typography.titleMedium)
                    sum.line?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = C.inkSoft) }
                } else {
                    Text("Aucune limite", style = MaterialTheme.typography.titleMedium)
                    Text(if (pkg in s.settings.excluded) "Ne compte pas dans ton temps d'écran" else "Comptée dans ton temps d'écran", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        SecondaryButton(if (limit != null) "Régler la limite" else "Limiter cette app") { edit = true }
        Spacer(Modifier.height(24.dp))

        Overline("Aujourd'hui", Modifier.padding(start = 4.dp, bottom = 10.dp))
        Card {
            Row {
                StatCell(fmtMin(minutes), "de temps", Modifier.weight(1f))
                StatCell("$opens", "ouvertures", Modifier.weight(1f))
                StatCell(if (sessions.isNotEmpty()) fmtSec(sessions.sumOf { it.ms } / sessions.size) else "-", "par visite", Modifier.weight(1f))
            }
            if (sessions.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Row {
                    StatCell(fmtSec(sessions.maxOf { it.ms }), "plus longue visite", Modifier.weight(1f))
                    StatCell(clockOf(sessions.first().start), "première", Modifier.weight(1f))
                    StatCell(clockOf(sessions.last().start), "dernière", Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(24.dp))

        Group("Analyse de ton comportement") {
            behavior(s, pkg, sessions, hourly, today).forEachIndexed { i, t ->
                if (i > 0) Hairline()
                Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }

        if (hourly.any { it > 0 }) {
            Overline("Heure par heure", Modifier.padding(start = 4.dp, bottom = 10.dp))
            Card {
                Bars(hourly, List(24) { null }, (0 until 24).map { if (it % 6 == 0) "${it}h" else "" }, height = 90.dp, neutral = true)
            }
            Spacer(Modifier.height(24.dp))
        }

        // 14 derniers jours
        val days = ((today - 13)..today).toList()
        val byDay = s.history.associateBy { it.epochDay }
        val mins = days.map { d -> if (d == today) minutes else byDay[d]?.apps?.get(pkg) ?: 0 }
        val opensSeries = days.map { d -> if (d == today) opens else byDay[d]?.let { Stats.opens(it, pkg) } ?: 0 }
        if (mins.any { it > 0 }) {
            Overline("14 derniers jours", Modifier.padding(start = 4.dp, bottom = 10.dp))
            Card {
                Text("Temps par jour", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                val lim = limit?.currentDaily(app.declic.logic.ProgramEngine.factor(s.program))?.takeIf { it > 0 }
                Bars(mins, List(days.size) { if (lim != null) lim else null }, days.mapIndexed { i, d -> if ((days.size - 1 - i) % 3 == 0) Day.dow(d).take(3) else "" }, height = 110.dp, neutral = lim == null)
                Spacer(Modifier.height(18.dp))
                Text("Ouvertures par jour", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(10.dp))
                Bars(opensSeries, List(days.size) { null }, days.mapIndexed { i, d -> if ((days.size - 1 - i) % 3 == 0) Day.dow(d).take(3) else "" }, height = 80.dp, neutral = true)
            }
            Spacer(Modifier.height(24.dp))
        }

        if (sessions.isNotEmpty()) {
            Group("Tes visites aujourd'hui") {
                sessions.reversed().take(40).forEachIndexed { i, v ->
                    if (i > 0) Hairline()
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(clockOf(v.start), style = MaterialTheme.typography.titleSmall, modifier = Modifier.width(64.dp))
                        ProgressLine((v.ms / (sessions.maxOf { it.ms }.toFloat())).coerceIn(0.02f, 1f), Modifier.weight(1f), height = 4.dp, color = if (v.ms < 60_000L) C.warn else C.inkSoft)
                        Spacer(Modifier.width(12.dp))
                        Text(fmtSec(v.ms), style = MaterialTheme.typography.labelMedium, color = C.inkSoft, modifier = Modifier.width(56.dp))
                    }
                }
            }
        }

        if (limit != null) {
            Group("Tes limites") { GaugeRows(s, limit, usage) }
        }
    }
    if (edit) AppLimitSheet(pkg, label) { edit = false }
}

@Composable
fun CategoryDetailPage(cat: AppCategory, usage: DayUsage, onBack: () -> Unit) {
    val s by Store.state.collectAsStateWithLifecycle()
    val nav = LocalNav.current
    val repo = Services.usage
    val today = Day.today()
    val excluded = s.settings.excluded.toSet()
    val apps = usage.appMs.filter { it.key !in excluded && it.key !in repo.ignored && it.value >= 60_000L && repo.category(it.key) == cat }
        .map { it.key to (it.value / 60_000L).toInt() }.sortedByDescending { it.second }
    val total = apps.sumOf { it.second }
    val dayTotal = (usage.totalMs / 60_000L).toInt()

    Page(cat.label, overline = "Type d'apps", onBack = onBack) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(Ico.category(cat), C.ink, C.surfaceAlt, 44.dp)
                Spacer(Modifier.width(14.dp))
                StatCell(fmtMin(total), "aujourd'hui, ${if (dayTotal > 0) total * 100 / dayTotal else 0} % de ta journée", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(24.dp))

        Group("Apps de ce type", footer = "Touche une app pour voir son comportement.") {
            if (apps.isEmpty()) Text("Aucune app de ce type utilisée aujourd'hui.", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, modifier = Modifier.padding(16.dp))
            val max = apps.firstOrNull()?.second?.coerceAtLeast(1) ?: 1
            apps.forEachIndexed { i, (pkg, m) ->
                if (i > 0) Hairline(70.dp)
                val label = repo.label(pkg)
                Row(
                    Modifier.fillMaxWidth().clickable { nav.push(Route.App(pkg)) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(pkg, label, 36.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Row {
                            Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
                            Text(fmtMin(m), style = MaterialTheme.typography.labelMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        ProgressLine(m / max.toFloat(), height = 4.dp, color = C.inkSoft)
                    }
                    Icon(Icons.Rounded.ChevronRight, null, tint = C.inkFaint)
                }
            }
        }

        val days = ((today - 6)..today).toList()
        val byDay = s.history.associateBy { it.epochDay }
        val series = days.map { d ->
            if (d == today) total
            else byDay[d]?.apps?.filterKeys { it !in excluded && repo.category(it) == cat }?.values?.sum() ?: 0
        }
        if (series.any { it > 0 }) {
            Overline("7 derniers jours", Modifier.padding(start = 4.dp, bottom = 10.dp))
            Card {
                Bars(series, List(7) { null }, days.map { Day.dow(it).take(3) }, height = 110.dp, neutral = true)
                Spacer(Modifier.height(12.dp))
                Text("Moyenne : ${fmtMin(series.sum() / series.count { it > 0 }.coerceAtLeast(1))} par jour.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
    }
}
