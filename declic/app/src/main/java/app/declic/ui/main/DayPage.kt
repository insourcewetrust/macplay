package app.declic.ui.main

import androidx.compose.foundation.layout.Spacer
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import app.declic.ui.components.StatCell
import app.declic.ui.components.IconAction
import app.declic.ui.components.BarInfo
import app.declic.logic.DayFacts
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.Row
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
import app.declic.data.fmtMin
import app.declic.logic.ProgramEngine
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

/** "Aujourd'hui", "Hier", puis la date en toutes lettres. */
fun dayTitle(d: Long, today: Long): String = when (d) { today -> "Aujourd'hui"; today - 1 -> "Hier"; else -> Day.long(d) }

/** L'écart au budget, en une phrase. */
fun budgetNote(min: Int, budget: Int): String = when {
    min < budget -> "${fmtMin(budget - min)} sous ton budget de ${fmtMin(budget)}"
    min == budget -> "Pile ton budget de ${fmtMin(budget)}"
    else -> "${fmtMin(min - budget)} au-dessus de ton budget de ${fmtMin(budget)}"
}

/** Le détail d'une journée pour un graphique. [min] null : rien n'a été mesuré. */
fun dayInfo(d: Long, today: Long, min: Int?, budget: Int?): BarInfo =
    if (min == null) BarInfo(dayTitle(d, today), "Aucune mesure") else BarInfo(dayTitle(d, today), fmtMin(min), budget?.let { budgetNote(min, it) } ?: "")

/** Une journée complète, en cours ou passée. Les flèches passent d'un jour à l'autre. */
@Composable
fun DayPage(usage: DayUsage, startDay: Long?, onBack: () -> Unit) {
    val nav = LocalNav.current
    val s by Store.state.collectAsState()
    val repo = Services.usage
    val today = Day.today()
    var day by rememberSaveable { mutableLongStateOf(startDay ?: today) }
    val first = remember(s.history) { s.history.filter { it.totalMinutes > 0 || it.apps.isNotEmpty() }.minOfOrNull { it.epochDay } ?: today }
    val isToday = day == today
    val f = remember(s.history, s.settings.excluded, s.today, usage, day) { DayFacts.of(s, usage, day, today) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var allApps by rememberSaveable { mutableStateOf(false) }
    var allTips by rememberSaveable { mutableStateOf(false) }
    var hour by rememberSaveable(day) { mutableStateOf<Int?>(null) }

    Page(dayTitle(day, today), onBack, subtitle = if (day >= today - 1) Day.long(day) else null, actions = {
        Row {
            IconAction(Icons.Rounded.ChevronLeft, "Jour précédent", enabled = day > first) { day-- }
            IconAction(Icons.Rounded.ChevronRight, "Jour suivant", enabled = day < today) { day++ }
        }
    }) {
        if (f == null) {
            Text("Aucune mesure ce jour-là.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            return@Page
        }
        val apps = remember(f) {
            f.apps.filter { it.key !in repo.ignored }.map { (p, m) -> AppMin(p, repo.label(p), repo.category(p), m, f.opens[p] ?: 0) }.sortedByDescending { it.min }
        }
        val total = f.total
        val budget = f.budget
        val avg7 = ProgramEngine.last7Average(s, day)

        Text(fmtMin(total), style = MaterialTheme.typography.displayMedium, color = if (budget != null && total > budget) C.over else C.ink)
        Text(
            when {
                budget != null && (!isToday || total > budget) -> budgetNote(total, budget) + "."
                avg7 == null -> "de temps d'écran" + if (isToday) " jusqu'ici." else "."
                isToday && total > avg7 -> "Déjà ${fmtMin(total - avg7)} de plus que ta moyenne de la semaine."
                isToday -> "Ta moyenne de la semaine : ${fmtMin(avg7)}."
                else -> "de temps d'écran."
            },
            style = MaterialTheme.typography.bodyLarge, color = C.inkSoft
        )
        Spacer(Modifier.height(24.dp))

        if (isToday) {
            val tipList = remember(apps) { tips(s, apps, total, budget, f.hourly) }
            tipList.take(if (allTips) 4 else 1).forEach { t ->
                Notice(t.body, title = t.title, action = t.action, tone = C.accent, bg = C.accentSoft, onClick = t.go?.let { r -> { nav.push(r) } })
                Spacer(Modifier.height(8.dp))
            }
            if (!allTips && tipList.size > 1) MoreRow(if (tipList.size == 2) "Voir une autre idée" else "Voir ${minOf(tipList.size, 4) - 1} autres idées") { allTips = true }
            Spacer(Modifier.height(12.dp))
        }

        val tracked = s.limits.sumOf { f.opens[it.pkg] ?: 0 }
        if (tracked > 0 || f.pauses > 0) {
            Card {
                Row {
                    StatCell("$tracked", "ouvertures limitées", Modifier.weight(1f))
                    StatCell("${f.renounced}", if (f.renounced > 1) "renoncés" else "renoncé", Modifier.weight(1f))
                    if (f.hourly.size == 24) StatCell(fmtMin((21..23).sumOf { f.hourly[it] }), "après 21h", Modifier.weight(1f))
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        if (f.hourly.size == 24 && f.hourly.any { it > 0 }) {
            // Android garde le détail des visites une dizaine de jours : au-delà, l'heure reste sans nom d'app.
            val byHour by produceState(emptyMap<String, LongArray>(), day, apps) {
                value = withContext(Dispatchers.IO) {
                    val a = Day.start(day)
                    apps.take(8).associate { it.label to hourlyMs(repo.sessions(it.pkg, a, Day.start(day + 1)), a) }
                }
            }
            val peak = f.hourly.indices.maxByOrNull { f.hourly[it] } ?: 0
            val h = hour ?: peak
            val who = byHour.mapValues { (it.value[h] / 60_000L).toInt() }.filterValues { it > 0 }.entries.sortedByDescending { it.value }
            SectionTitle("Heure par heure")
            Card {
                Bars(
                    f.hourly, (0 until 24).map { if (it % 6 == 0) "${it}h" else "" }, "Temps d'écran heure par heure",
                    BarInfo("De ${h}h à ${h + 1}h" + if (hour == null) ", ton heure la plus chargée" else "", fmtMin(f.hourly[h]), who.take(3).joinToString(", ") { "${it.key}\u00A0${fmtMin(it.value)}" }),
                    hour, { hour = it }, height = 100.dp, highlight = peak, noteLines = 2
                )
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
                        val lim = f.limits[a.pkg]?.takeIf { it > 0 }
                        val sub = listOfNotNull(if (a.opens > 0) plural(a.opens, "ouverture") else null, lim?.takeIf { a.min > it }?.let { "${fmtMin(a.min - it)} de trop" }).joinToString(", ")
                        ListRow(
                            a.label, sub.replaceFirstChar { it.uppercase() }.ifEmpty { null }, leading = { AppIcon(a.pkg, a.label) },
                            value = fmtMin(a.min), valueColor = if (lim != null && a.min > lim) C.over else C.inkSoft
                        ) { nav.push(Route.App(a.pkg, day)) }
                    }
                    if (!allApps && apps.size > 6) { Gap(); MoreRow("Voir les ${apps.size} apps") { allApps = true } }
                } else {
                    apps.groupBy { it.cat }.map { (c, l) -> c to l.sumOf { it.min } }.sortedByDescending { it.second }.forEachIndexed { i, (c, m) ->
                        if (i > 0) Gap()
                        ListRow(c.label, if (total > 0) "${m * 100 / total} % de la journée" else null, leading = { IconTile(Ico.category(c)) }, value = fmtMin(m)) { nav.push(Route.Cat(c, day)) }
                    }
                }
            }
        }

        val web = f.web.entries.sortedByDescending { it.value }.mapNotNull { (k, m) -> runCatching { WebCategory.valueOf(k) }.getOrNull()?.let { it to m } }
        if (web.isNotEmpty()) Group("Dans ton navigateur") {
            web.forEachIndexed { i, (c, m) ->
                if (i > 0) Gap()
                ListRow(c.label, icon = Ico.web(c), value = fmtMin(m)) { nav.push(Route.EditSite(c)) }
            }
        }

        val notes = buildList {
            if (f.excludedMin > 0) add("${fmtMin(f.excludedMin)} d'apps qui ne comptent pas (GPS, musique...).")
            if (isToday && s.today.epochDay == today && s.today.hiddenNotifs > 0) add("${plural(s.today.hiddenNotifs, "notification")} d'apps fermées mise${if (s.today.hiddenNotifs > 1) "s" else ""} en silence.")
        }
        if (notes.isNotEmpty()) Text(notes.joinToString("\n"), style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

/** Toutes les journées mesurées, de la plus récente à la plus ancienne. */
@Composable
fun DaysPage(usage: DayUsage, onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val today = Day.today()
    var shown by rememberSaveable { mutableIntStateOf(30) }
    val past = s.history.filter { it.epochDay < today && (it.totalMinutes > 0 || it.apps.isNotEmpty()) }.sortedByDescending { it.epochDay }
    Page("Mes journées", onBack, subtitle = "Touche un jour pour revoir ses apps, ses heures et ses ouvertures.") {
        Group { ListRow("Aujourd'hui", "En cours", value = fmtMin((usage.totalMs / 60_000L).toInt())) { nav.push(Route.Day()) } }
        past.take(shown).groupBy { Day.month(it.epochDay) }.forEach { (month, days) ->
            Group(month) {
                days.forEachIndexed { i, r ->
                    if (i > 0) Gap()
                    val b = r.budget
                    val over = b != null && r.totalMinutes > b
                    ListRow(
                        if (r.epochDay == today - 1) "Hier" else Day.long(r.epochDay), b?.let { budgetNote(r.totalMinutes, it).substringBefore(" de ${fmtMin(it)}") },
                        value = fmtMin(r.totalMinutes), valueColor = if (over) C.over else C.inkSoft
                    ) { nav.push(Route.Day(r.epochDay)) }
                }
            }
        }
        if (past.size > shown) Group { MoreRow("Voir les jours d'avant") { shown += 60 } }
    }
}
