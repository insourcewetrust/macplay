package app.declic.ui.main

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.UsageRepository
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.logic.Stats
import app.declic.model.AppCategory
import app.declic.model.AppState
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Bars
import app.declic.ui.components.Card
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.ListRow
import app.declic.ui.components.MoreRow
import app.declic.ui.components.Page
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.Segmented
import app.declic.ui.components.StatCell
import app.declic.ui.components.SwitchRow
import app.declic.ui.components.showResult
import app.declic.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

private fun clockOf(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).let { fmtClock(it.hour * 60 + it.minute) }

private fun fmtSec(ms: Long): String = if (ms < 60_000L) "${ms / 1000} s" else fmtMs(ms)

/** Étiquettes des jours : une sur [every], la dernière étant aujourd'hui. */
fun dayLabels(days: List<Long>, every: Int): List<String> =
    days.mapIndexed { i, d -> if ((days.size - 1 - i) % every == 0) Day.dow(d).replaceFirstChar { it.uppercase() } else "" }

/** Minutes par heure, à partir des visites. */
private fun hourlyOf(sessions: List<UsageRepository.Session>, dayStart: Long): List<Int> {
    val h = LongArray(24)
    sessions.forEach { s ->
        var t = s.start
        while (t < s.end) {
            val idx = ((t - dayStart) / 3_600_000L).toInt().coerceIn(0, 23)
            val pieceEnd = minOf(s.end, dayStart + (idx + 1) * 3_600_000L)
            h[idx] += pieceEnd - t
            t = if (pieceEnd > t) pieceEnd else s.end
        }
    }
    return h.map { (it / 60_000L).toInt() }
}

/** Ce que l'usage du jour raconte, du plus utile au plus anecdotique. */
private fun behavior(s: AppState, pkg: String, sessions: List<UsageRepository.Session>, hourly: List<Int>, today: Long): List<String> {
    val out = mutableListOf<String>()
    if (sessions.isEmpty()) return out
    val n = sessions.size
    val avg = sessions.sumOf { it.ms } / n
    out += when {
        avg < 60_000L -> "Des visites éclair, ${fmtSec(avg)} en moyenne : souvent un réflexe. Limiter les ouvertures aide le plus."
        avg < 5 * 60_000L -> "Des visites courtes mais répétées, ${fmtSec(avg)} en moyenne. La pause avant d'ouvrir est la meilleure parade."
        avg >= 10 * 60_000L -> "De longues visites, ${fmtMs(avg)} en moyenne. Une limite de temps marche mieux ici qu'une limite d'ouvertures."
        else -> "Tes visites durent ${fmtMs(avg)} en moyenne."
    }
    val totMin = hourly.sum()
    val past = s.history.filter { !it.partial && it.epochDay in (today - 7) until today }
    if (past.isNotEmpty()) {
        val avg7 = past.sumOf { it.apps[pkg] ?: 0 } / past.size
        val d = totMin - avg7
        if (avg7 > 0 && kotlin.math.abs(d) >= 5) out += "${fmtMin(kotlin.math.abs(d))} de ${if (d > 0) "plus" else "moins"} que ta moyenne de la semaine."
    }
    Stats.renounce(s, today - 6, today, pkg).let { r -> r.pct?.let { out += "Devant la pause, tu renonces $it % du temps (${r.renounced} fois sur ${r.pauses} cette semaine)." } }
    val peak = hourly.indices.maxByOrNull { hourly[it] }
    if (peak != null && hourly[peak] > 0) out += "Ton heure la plus chargée : ${fmtClock(peak * 60)} à ${fmtClock((peak + 1) * 60)}, avec ${fmtMin(hourly[peak])}."
    val evening = (21..23).sumOf { hourly[it] }
    if (totMin > 0 && evening * 100 / totMin >= 30) out += "${evening * 100 / totMin} % de ton temps se passe après 21h."
    sessions.maxByOrNull { it.ms }?.let { l -> if (l.ms >= 15 * 60_000L) out += "Ta plus longue visite : ${fmtMs(l.ms)}, à partir de ${clockOf(l.start)}." }
    if (n >= 5) {
        val span = sessions.last().end - sessions.first().start
        if (span > 0) out += "Tu y reviens toutes les ${fmtMs(span / n)} en moyenne."
    }
    return out
}

/** La page d'une app : son état, l'action principale, puis les chiffres. */
@Composable
fun AppPage(pkg: String, usage: DayUsage, onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val repo = Services.usage
    val label = remember(pkg) { repo.label(pkg) }
    val cat = remember(pkg) { repo.category(pkg) }
    val today = Day.today()
    val dayStart = Day.start(today)
    val sessions by produceState(emptyList<UsageRepository.Session>(), pkg, usage) {
        value = withContext(Dispatchers.IO) { repo.sessions(pkg, dayStart, Day.start(today + 1)) }
    }
    val limit = s.limits.firstOrNull { it.pkg == pkg }
    val hourly = hourlyOf(sessions, dayStart)
    val minutes = ((usage.appMs[pkg] ?: sessions.sumOf { it.ms }) / 60_000L).toInt()
    val opens = Stats.opensToday(s, mapOf(pkg to sessions.size), pkg, today)
    val excluded = pkg in s.settings.excluded
    var metric by remember { mutableIntStateOf(0) }
    var allNotes by remember { mutableStateOf(false) }
    var allVisits by remember { mutableStateOf(false) }

    Page("", onBack, bottom = {
        PrimaryButton(if (limit != null) "Modifier la limite" else "Limiter cette app") { nav.push(Route.EditApp(pkg)) }
    }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, label, 64.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(label, style = MaterialTheme.typography.headlineLarge)
                val st = limit?.let { appStatus(s, it, usage) }
                Text(
                    when {
                        st == null -> if (excluded) "Ne compte pas dans ton temps d'écran" else "Aucune limite"
                        st.blocked && limit.currentDaily(ProgramEngine.factor(s.program)) == 0 -> "Bloquée pendant tout le programme"
                        st.blocked -> "Fermée, de retour ${st.value.replaceFirstChar { it.lowercase() }}"
                        else -> "Reste ${st.value.replaceFirstChar { it.lowercase() }}"
                    },
                    style = MaterialTheme.typography.bodyLarge, color = if (st?.blocked == true) C.over else if (st?.warn == true) C.warn else C.inkSoft
                )
            }
        }
        Spacer(Modifier.height(24.dp))

        if (limit != null && limit.finalDaily != 0) Group("Tes limites") { GaugeRows(s, limit, usage) }

        SectionTitle("Aujourd'hui")
        Card {
            Row {
                StatCell(fmtMin(minutes), "de temps", Modifier.weight(1f))
                StatCell("$opens", if (opens > 1) "ouvertures" else "ouverture", Modifier.weight(1f))
                StatCell(if (sessions.isNotEmpty()) fmtSec(sessions.sumOf { it.ms } / sessions.size) else "0 min", "par visite", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(20.dp))

        val days = ((today - 13)..today).toList()
        val byDay = s.history.associateBy { it.epochDay }
        val mins = days.map { d -> if (d == today) minutes else byDay[d]?.apps?.get(pkg) ?: 0 }
        val opensSeries = days.map { d -> if (d == today) opens else byDay[d]?.let { Stats.opens(s, it, pkg) } ?: 0 }
        if (mins.any { it > 0 } || opensSeries.any { it > 0 }) {
            SectionTitle("14 derniers jours")
            Card {
                Segmented(listOf("Temps", "Ouvertures"), metric) { metric = it }
                Spacer(Modifier.height(20.dp))
                val lim = limit?.currentDaily(ProgramEngine.factor(s.program))?.takeIf { it > 0 }
                val series = if (metric == 0) mins else opensSeries
                val avg = series.dropLast(1).filterIndexed { i, _ -> byDay[days[i]]?.partial == false }.let { if (it.isEmpty()) null else it.sum() / it.size }
                Bars(
                    series, dayLabels(days, 3), if (metric == 0) "Temps par jour sur 14 jours" else "Ouvertures par jour sur 14 jours",
                    budgets = if (metric == 0 && lim != null) List(days.size) { lim } else emptyList(), highlight = days.size - 1
                )
                if (avg != null) {
                    Spacer(Modifier.height(14.dp))
                    Text(
                        "En moyenne " + (if (metric == 0) fmtMin(avg) else plural(avg, "ouverture")) + " par jour" + if (metric == 0 && lim != null) ". En pointillés, ta limite." else ".",
                        style = MaterialTheme.typography.bodySmall, color = C.inkSoft
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        val notes = behavior(s, pkg, sessions, hourly, today)
        if (notes.isNotEmpty()) Group("Ce qu'on remarque") {
            notes.take(if (allNotes) notes.size else 2).forEachIndexed { i, t ->
                if (i > 0) Gap()
                Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
            if (!allNotes && notes.size > 2) { Gap(); MoreRow("Voir plus") { allNotes = true } }
        }

        if (sessions.isNotEmpty()) Group("Tes visites") {
            if (!allVisits) ListRow(
                "De ${clockOf(sessions.first().start)} à ${clockOf(sessions.last().end)}", value = "${sessions.size}"
            ) { allVisits = true }
            else sessions.reversed().take(40).forEachIndexed { i, v ->
                if (i > 0) Gap()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(clockOf(v.start), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(fmtSec(v.ms), style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
                }
            }
        }

        Group {
            SwitchRow("Compter dans mon temps d'écran", "Désactive pour un outil : GPS, musique, messages...", !excluded) { on ->
                showResult(if (on) Policy.submitInclude(pkg) else Policy.submitExclude(pkg, label), if (on) "$label compte à nouveau" else "$label ne compte plus")
            }
        }
    }
}

/** Les apps d'un même type, et leur évolution sur la semaine. */
@Composable
fun CategoryPage(cat: AppCategory, usage: DayUsage, onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val repo = Services.usage
    val today = Day.today()
    val excluded = s.settings.excluded.toSet()
    val apps = usage.appMs.filter { it.key !in excluded && it.key !in repo.ignored && it.value >= 60_000L && repo.category(it.key) == cat }
        .map { it.key to (it.value / 60_000L).toInt() }.sortedByDescending { it.second }
    val total = apps.sumOf { it.second }
    val dayTotal = (usage.totalMs / 60_000L).toInt()

    Page(cat.label, onBack, subtitle = "${fmtMin(total)} aujourd'hui" + if (dayTotal > 0) ", soit ${total * 100 / dayTotal} % de ta journée." else ".") {
        Group("Apps") {
            if (apps.isEmpty()) ListRow("Rien aujourd'hui")
            apps.forEachIndexed { i, (pkg, m) ->
                if (i > 0) Gap()
                val label = repo.label(pkg)
                ListRow(label, leading = { AppIcon(pkg, label) }, value = fmtMin(m)) { nav.push(Route.App(pkg)) }
            }
        }
        val days = ((today - 6)..today).toList()
        val byDay = s.history.associateBy { it.epochDay }
        val series = days.map { d ->
            if (d == today) total else byDay[d]?.apps?.filterKeys { it !in excluded && repo.category(it) == cat }?.values?.sum() ?: 0
        }
        if (series.any { it > 0 }) {
            SectionTitle("7 derniers jours")
            Card {
                Bars(series, dayLabels(days, 1), "Temps par jour sur 7 jours", highlight = 6)
                Spacer(Modifier.height(14.dp))
                Text("En moyenne ${fmtMin(series.sum() / series.count { it > 0 })} par jour.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
    }
}
