package app.declic.ui.main

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.logic.ProgramEngine
import app.declic.logic.Stats
import app.declic.model.AppCategory
import app.declic.model.AppState
import app.declic.model.WebCategory
import app.declic.model.round5
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Bars
import app.declic.ui.components.Card
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.MoreRow
import app.declic.ui.components.Notice
import app.declic.ui.components.Page
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.Segmented
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlin.math.abs

private data class AppMin(val pkg: String, val label: String, val cat: AppCategory, val min: Int, val opens: Int)

/** Une idée concrète, avec au plus une action. */
private data class Tip(val title: String, val body: String, val action: String? = null, val go: Route? = null)

/** Pistes calculées sur la journée réelle, la plus utile d'abord. */
private fun tips(s: AppState, apps: List<AppMin>, total: Int, budget: Int?, hourly: List<Int>): List<Tip> {
    val out = mutableListOf<Tip>()
    val limited = s.limits.map { it.pkg }.toSet()
    fun act(a: AppMin) = if (a.pkg in limited) "Ajuster ${a.label}" else "Limiter ${a.label}"

    if (budget != null && total > budget && apps.isNotEmpty()) {
        val over = total - budget
        val a = apps.firstOrNull { it.cat.risk >= 0.6 && it.min >= over } ?: apps.first()
        out += Tip("Ce qui a fait déborder", "${fmtMin(over)} de moins sur ${a.label} (${fmtMin(a.min)} aujourd'hui) et ton budget était tenu.", act(a), Route.EditApp(a.pkg))
    }
    apps.filter { it.pkg !in limited && it.cat.risk >= 0.6 && it.min >= 15 }.take(2).forEach { a ->
        out += Tip("${a.label} n'a pas de limite", "${fmtMin(a.min)} aujourd'hui. ${fmtMin(round5(a.min * 0.6))} par jour serait un bon début.", act(a), Route.EditApp(a.pkg))
    }
    apps.firstOrNull { it.opens >= 20 && it.min > 0 && it.min.toFloat() / it.opens < 2f }?.let { a ->
        out += Tip("${a.label}, par réflexe ?", "${a.opens} ouvertures de moins de 2 minutes. Limiter le nombre d'ouvertures aide beaucoup.", act(a), Route.EditApp(a.pkg))
    }
    val night = (22..23).sumOf { hourly.getOrElse(it) { 0 } } + (0..5).sumOf { hourly.getOrElse(it) { 0 } }
    if (night >= 20) {
        val sc = s.schedules.firstOrNull { it.enabled && (it.start >= 20 * 60 || it.start < 2 * 60) }
        out += Tip(
            "La nuit pèse lourd", "${fmtMin(night)} d'écran entre 22h et 6h. C'est le temps qui coûte le plus au sommeil.",
            if (sc == null) "Protéger mes soirées" else "Avancer «\u00A0${sc.name}\u00A0»", Route.EditSchedule(sc?.id)
        )
    }
    apps.groupBy { it.cat }.mapValues { e -> e.value.sumOf { it.min } }.maxByOrNull { it.value }?.let { (cat, m) ->
        if (total > 0 && m * 100 / total >= 40 && cat.risk >= 0.6)
            out += Tip("${cat.label} : ${m * 100 / total} % de ta journée", "15 minutes de moins par jour, c'est ${fmtMin(15 * 7)} de gagnées par semaine.", "Voir ces apps", Route.Cat(cat))
    }
    return out
}

@Composable
fun DayPage(usage: DayUsage, onBack: () -> Unit) {
    val nav = LocalNav.current
    val s by Store.state.collectAsState()
    val repo = Services.usage
    val today = Day.today()
    val excluded = s.settings.excluded.toSet()
    var view by rememberSaveable { mutableIntStateOf(0) }
    var allApps by rememberSaveable { mutableStateOf(false) }
    var allTips by rememberSaveable { mutableStateOf(false) }

    val apps = remember(usage, s.settings.excluded) {
        usage.appMs.filter { it.key !in excluded && it.key !in repo.ignored && it.value >= 60_000L }
            .map { (p, ms) -> AppMin(p, repo.label(p), repo.category(p), (ms / 60_000L).toInt(), Stats.opensToday(s, usage.opens, p, today)) }
            .sortedByDescending { it.min }
    }
    val total = (usage.totalMs / 60_000L).toInt()
    val excludedMin = (usage.appMs.filterKeys { it in excluded }.values.sum() / 60_000L).toInt()
    val budget = s.program?.let { ProgramEngine.budget(it) }
    val hourly = usage.hourlyMs.map { (it / 60_000L).toInt() }
    val avg7 = ProgramEngine.last7Average(s, today)

    Page(Day.long(today), onBack) {
        Text(fmtMin(total), style = MaterialTheme.typography.displayMedium, color = if (budget != null && total > budget) C.over else C.ink)
        Text(
            when {
                avg7 == null -> "de temps d'écran jusqu'ici."
                total > avg7 -> "Déjà ${fmtMin(total - avg7)} de plus que ta moyenne de la semaine."
                else -> "Ta moyenne de la semaine : ${fmtMin(avg7)}."
            },
            style = MaterialTheme.typography.bodyLarge, color = C.inkSoft
        )
        Spacer(Modifier.height(24.dp))

        val tipList = remember(apps) { tips(s, apps, total, budget, hourly) }
        tipList.take(if (allTips) 4 else 1).forEach { t ->
            Notice(t.body, title = t.title, action = t.action, tone = C.accent, bg = C.accentSoft, onClick = t.go?.let { r -> { nav.push(r) } })
            Spacer(Modifier.height(8.dp))
        }
        if (!allTips && tipList.size > 1) MoreRow(if (tipList.size == 2) "Voir une autre idée" else "Voir ${minOf(tipList.size, 4) - 1} autres idées") { allTips = true }
        Spacer(Modifier.height(12.dp))

        if (hourly.any { it > 0 }) {
            SectionTitle("Heure par heure")
            Card {
                val peak = hourly.indices.maxByOrNull { hourly[it] } ?: 0
                Bars(hourly, (0 until 24).map { if (it % 6 == 0) "${it}h" else "" }, "Temps d'écran heure par heure", height = 100.dp, highlight = peak)
                Spacer(Modifier.height(14.dp))
                Text("Le plus chargé : ${fmtClock(peak * 60)} à ${fmtClock((peak + 1) * 60)}, avec ${fmtMin(hourly[peak])}.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
            Spacer(Modifier.height(20.dp))
        }

        if (apps.isNotEmpty()) {
            Segmented(listOf("Par app", "Par type"), view) { view = it }
            Spacer(Modifier.height(12.dp))
            Group {
                if (view == 0) {
                    apps.take(if (allApps) apps.size else 6).forEachIndexed { i, a ->
                        if (i > 0) Gap()
                        ListRow(a.label, if (a.opens > 0) plural(a.opens, "ouverture") else null, leading = { AppIcon(a.pkg, a.label) }, value = fmtMin(a.min)) { nav.push(Route.App(a.pkg)) }
                    }
                    if (!allApps && apps.size > 6) { Gap(); MoreRow("Voir les ${apps.size} apps") { allApps = true } }
                } else {
                    apps.groupBy { it.cat }.map { (c, l) -> c to l.sumOf { it.min } }.sortedByDescending { it.second }.forEachIndexed { i, (c, m) ->
                        if (i > 0) Gap()
                        ListRow(c.label, if (total > 0) "${m * 100 / total} % de la journée" else null, leading = { IconTile(Ico.category(c)) }, value = fmtMin(m)) { nav.push(Route.Cat(c)) }
                    }
                }
            }
        }

        val web = s.today.webMs.mapValues { (it.value / 60_000L).toInt() }.filterValues { it > 0 }.entries.sortedByDescending { it.value }
            .mapNotNull { (k, m) -> runCatching { WebCategory.valueOf(k) }.getOrNull()?.let { it to m } }
        if (web.isNotEmpty() && s.today.epochDay == today) Group("Dans ton navigateur") {
            web.forEachIndexed { i, (c, m) ->
                if (i > 0) Gap()
                ListRow(c.label, icon = Ico.web(c), value = fmtMin(m)) { nav.push(Route.EditSite(c)) }
            }
        }

        val notes = buildList {
            if (excludedMin > 0) add("${fmtMin(excludedMin)} d'apps qui ne comptent pas (GPS, musique...).")
            if (s.today.epochDay == today && s.today.hiddenNotifs > 0) add("${plural(s.today.hiddenNotifs, "notification")} d'apps fermées mise${if (s.today.hiddenNotifs > 1) "s" else ""} en silence.")
        }
        if (notes.isNotEmpty()) Text(notes.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp))
    }
}
