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
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.logic.ProgramEngine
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
import app.declic.ui.components.StatCell
import app.declic.ui.components.TextAction
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlin.math.roundToInt

private data class AppMin(val pkg: String, val label: String, val cat: AppCategory, val min: Int, val opens: Int)

private data class Tip(val title: String, val body: String, val action: String? = null, val pkg: String? = null, val label: String? = null)

/** Pistes d'amélioration calculées sur la journée réelle. */
private fun tips(s: AppState, apps: List<AppMin>, total: Int, budget: Int?, hourly: List<Int>, avg7: Int?): List<Tip> {
    val out = mutableListOf<Tip>()
    val limited = s.limits.map { it.pkg }.toSet()

    if (budget != null && total > budget && apps.isNotEmpty()) {
        val over = total - budget
        val culprit = apps.firstOrNull { it.cat.risk >= 0.6 && it.min >= over } ?: apps.first()
        out += Tip(
            "Ce qui a fait déborder la journée",
            "Tu as dépassé ton budget de ${fmtMin(over)}. ${culprit.min.coerceAtLeast(over).let { "Il aurait suffi de ${fmtMin(over)} de moins sur ${culprit.label} (${fmtMin(culprit.min)} aujourd'hui) pour le tenir." }}",
            if (culprit.pkg !in limited) "Limiter ${culprit.label}" else "Ajuster ${culprit.label}", culprit.pkg, culprit.label
        )
    }

    apps.filter { it.pkg !in limited && it.cat.risk >= 0.6 && it.min >= 15 }.take(2).forEach { a ->
        out += Tip(
            "${a.label} n'a aucune limite",
            "${fmtMin(a.min)} aujourd'hui${if (a.opens > 0) " en ${a.opens} ouvertures" else ""}. C'est une app ${a.cat.label.lowercase()}, conçue pour te retenir. Une limite à ${fmtMin(((a.min * 0.6) / 5).roundToInt().coerceAtLeast(1) * 5)} serait un bon début.",
            "Limiter ${a.label}", a.pkg, a.label
        )
    }

    apps.filter { it.opens >= 20 && it.min > 0 && it.min.toFloat() / it.opens < 2f }.take(1).forEach { a ->
        out += Tip(
            "Des ouvertures par réflexe sur ${a.label}",
            "${a.opens} ouvertures pour ${fmtMin(a.min)}, soit moins de 2 minutes à chaque fois. C'est le signe d'un geste automatique : la pause avant ouverture et un nombre d'ouvertures maximum sont très efficaces ici.",
            if (a.pkg in limited) "Ajuster ${a.label}" else "Limiter ${a.label}", a.pkg, a.label
        )
    }

    val night = (22..23).sumOf { hourly.getOrElse(it) { 0 } } + (0..5).sumOf { hourly.getOrElse(it) { 0 } }
    if (night >= 20) {
        val hasNight = s.schedules.any { it.enabled && (it.start >= 20 * 60 || it.start < 2 * 60) }
        out += Tip(
            "La fin de soirée pèse lourd",
            "${fmtMin(night)} d'écran après 22h. C'est le temps qui coûte le plus au sommeil." +
                if (hasNight) " Ta plage du soir est active : avance-la de 30 minutes dans Règles." else " Crée une plage sans écran le soir dans Règles."
        )
    }

    val cats = apps.groupBy { it.cat }.mapValues { e -> e.value.sumOf { it.min } }.entries.sortedByDescending { it.value }
    cats.firstOrNull()?.let { (cat, m) ->
        if (total > 0 && m * 100 / total >= 40 && cat.risk >= 0.6) {
            out += Tip(
                "${cat.label} : ${m * 100 / total} % de ta journée",
                "Une seule catégorie prend presque la moitié de ton temps d'écran. Si tu en enlèves 15 minutes par jour, c'est ${fmtMin(15 * 7)} de gagnées par semaine."
            )
        }
    }

    if (avg7 != null && avg7 > 0) {
        val diff = total - avg7
        if (diff > 20) out += Tip("Plus que d'habitude", "${fmtMin(diff)} de plus que ta moyenne des 7 derniers jours (${fmtMin(avg7)}). Une journée chargée arrive, l'important est de ne pas en faire une habitude.")
        else if (diff < -20) out += Tip("Mieux que d'habitude", "${fmtMin(-diff)} de moins que ta moyenne des 7 derniers jours (${fmtMin(avg7)}). Continue comme ça.")
    }
    return out
}

@Composable
fun DayDetailPage(usage: DayUsage, onBack: () -> Unit) {
    val nav = LocalNav.current
    val s = Store.value
    val repo = Services.usage
    val today = Day.today()
    val excluded = s.settings.excluded.toSet()
    var editApp by remember { mutableStateOf<Pair<String, String>?>(null) }

    val apps = remember(usage) {
        usage.appMs.filter { it.key !in excluded && it.key !in repo.ignored && it.value >= 60_000L }
            .map { (p, ms) -> AppMin(p, repo.label(p), repo.category(p), (ms / 60_000L).toInt(), Store.opensToday(p).takeIf { it > 0 } ?: (usage.opens[p] ?: 0)) }
            .sortedByDescending { it.min }
    }
    val total = (usage.totalMs / 60_000L).toInt()
    val excludedMin = usage.appMs.filterKeys { it in excluded }.values.sum().let { (it / 60_000L).toInt() }
    val budget = s.program?.let { ProgramEngine.budget(it) }
    val hourly = usage.hourlyMs.map { (it / 60_000L).toInt() }
    val avg7 = ProgramEngine.last7Average(s, today)
    val yesterday = s.history.firstOrNull { it.epochDay == today - 1 && !it.partial }?.totalMinutes
    val cats = apps.groupBy { it.cat }.map { (c, l) -> c to l.sumOf { it.min } }.sortedByDescending { it.second }
    val tipList = remember(usage) { tips(s, apps, total, budget, hourly, avg7) }

    Page("Ta journée en détail", overline = Day.long(today), onBack = onBack) {
        Card(color = C.surface) {
            Row {
                StatCell(fmtMin(total), if (budget != null) "sur ${fmtMin(budget)} de budget" else "d'écran", Modifier.weight(1f), color = if (budget != null && total > budget) C.over else C.ink)
                yesterday?.let { y ->
                    val d = total - y
                    StatCell((if (d > 0) "+" else "−") + fmtMin(kotlin.math.abs(d)), "vs hier", Modifier.weight(1f), color = if (d > 0) C.over else C.accent)
                }
                avg7?.let { a ->
                    val d = total - a
                    StatCell((if (d > 0) "+" else "−") + fmtMin(kotlin.math.abs(d)), "vs moyenne 7 j", Modifier.weight(1f), color = if (d > 0) C.over else C.accent)
                }
            }
            if (excludedMin > 0) {
                Spacer(Modifier.height(12.dp))
                Text("Hors décompte : ${fmtMin(excludedMin)} d'apps utilitaires (GPS, musique...).", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
        Spacer(Modifier.height(24.dp))

        if (tipList.isNotEmpty()) {
            Group("Pistes d'amélioration") {
                tipList.forEachIndexed { i, t ->
                    if (i > 0) Hairline()
                    Column(Modifier.fillMaxWidth().padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Lightbulb, null, tint = C.warn, modifier = Modifier.padding(end = 8.dp))
                            Text(t.title, style = MaterialTheme.typography.titleSmall)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(t.body, style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
                        if (t.action != null && t.pkg != null) {
                            TextAction(t.action, modifier = Modifier.padding(top = 4.dp)) { editApp = t.pkg to (t.label ?: t.pkg) }
                        }
                    }
                }
            }
        }

        if (cats.isNotEmpty()) {
            Group("Par type", footer = "Touche un type pour voir les apps qu'il contient.") {
                val max = cats.first().second.coerceAtLeast(1)
                cats.forEachIndexed { i, (c, m) ->
                    if (i > 0) Hairline(66.dp)
                    Row(Modifier.fillMaxWidth().clickable { nav.push(Route.Cat(c)) }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Ico.category(c), C.ink, C.surfaceAlt)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(c.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                Text("${fmtMin(m)}  ·  ${if (total > 0) m * 100 / total else 0} %", style = MaterialTheme.typography.labelMedium, color = C.inkSoft)
                            }
                            Spacer(Modifier.height(8.dp))
                            ProgressLine(m / max.toFloat(), height = 4.dp, color = if (c.risk >= 0.8) C.over else if (c.risk >= 0.6) C.warn else C.inkSoft)
                        }
                    }
                }
            }
        }

        if (hourly.any { it > 0 }) {
            Overline("Heure par heure", Modifier.padding(start = 4.dp, bottom = 10.dp))
            Card {
                val upTo = Day.hour()
                Bars(hourly.take(upTo + 1) + List(23 - upTo) { 0 }, List(24) { null }, (0 until 24).map { if (it % 6 == 0) "${it}h" else "" }, height = 90.dp, neutral = true)
                val peak = hourly.indices.maxByOrNull { hourly[it] }
                if (peak != null && hourly[peak] > 0) {
                    Spacer(Modifier.height(12.dp))
                    Text("Pic entre ${fmtClock(peak * 60)} et ${fmtClock((peak + 1) * 60)} : ${fmtMin(hourly[peak])}.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                }
            }
            Spacer(Modifier.height(24.dp))
        }

        if (apps.isNotEmpty()) {
            Group("Par app", footer = "Touche une app pour voir son comportement.") {
                apps.take(15).forEachIndexed { i, a ->
                    if (i > 0) Hairline(70.dp)
                    val limited = s.limits.any { it.pkg == a.pkg }
                    Row(
                        Modifier.fillMaxWidth().clickable { nav.push(Route.App(a.pkg)) }.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AppIcon(a.pkg, a.label, 36.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(a.label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f), maxLines = 1)
                                Text(fmtMin(a.min), style = MaterialTheme.typography.labelMedium)
                            }
                            Text(
                                a.cat.label + (if (a.opens > 0) ", ${a.opens} ouverture${if (a.opens > 1) "s" else ""}" else "") + if (limited) ", limitée" else "",
                                style = MaterialTheme.typography.bodySmall, color = C.inkSoft
                            )
                        }
                        androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Rounded.ChevronRight, null, tint = C.inkFaint)
                    }
                }
            }
        }

        val webMin = s.today.webMs.mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 }
        if (webMin.isNotEmpty()) {
            Group("Sur le web") {
                webMin.entries.sortedByDescending { it.value }.forEachIndexed { i, (k, m) ->
                    if (i > 0) Hairline()
                    val label = runCatching { app.declic.model.WebCategory.valueOf(k).label }.getOrDefault(k)
                    Row(Modifier.fillMaxWidth().padding(16.dp)) {
                        Text(label, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(fmtMin(m), style = MaterialTheme.typography.labelMedium, color = C.inkSoft)
                    }
                }
            }
        }
    }

    editApp?.let { (pkg, label) -> AppLimitSheet(pkg, label) { editApp = null } }
}
