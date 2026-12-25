package app.declic.ui.main

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import app.declic.ui.components.BarInfo
import app.declic.logic.DayFacts
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableLongStateOf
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

/** Durée par heure, à partir des visites. */
internal fun hourlyMs(sessions: List<UsageRepository.Session>, dayStart: Long): LongArray {
    val h = LongArray(24)
    sessions.forEach { s ->
        var t = s.start
        while (t < s.end) {
            val idx = ((t - dayStart) / 3_600_000L).toInt().coerceIn(0, 23)
            val pieceEnd = minOf(s.end, dayStart + (idx + 1) * 3_600_000L)
            h[idx] += (if (pieceEnd > t) pieceEnd else s.end) - t
            t = if (pieceEnd > t) pieceEnd else s.end
        }
    }
    return h
}

/** Ce que l'usage du jour [day] raconte, du plus utile au plus anecdotique. */
private fun behavior(s: AppState, pkg: String, sessions: List<UsageRepository.Session>, hourly: List<Int>, day: Long, today: Long): List<String> {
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
    val past = s.history.filter { !it.partial && it.epochDay in (day - 7) until day }
    if (past.isNotEmpty()) {
        val avg7 = past.sumOf { it.apps[pkg] ?: 0 } / past.size
        val d = totMin - avg7
        if (avg7 > 0 && kotlin.math.abs(d) >= 5) out += "${fmtMin(kotlin.math.abs(d))} de ${if (d > 0) "plus" else "moins"} que ta moyenne des 7 jours d'avant."
    }
    if (day == today) Stats.renounce(s, today - 6, today, pkg).let { r -> r.pct?.let { out += "Devant la pause, tu renonces $it % du temps (${r.renounced} fois sur ${r.pauses} cette semaine)." } }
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

/** La page d'une app : son état, ses limites, puis le jour choisi sur le graphique. */
@Composable
fun AppPage(pkg: String, usage: DayUsage, startDay: Long?, onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val repo = Services.usage
    val label = remember(pkg) { repo.label(pkg) }
    val today = Day.today()
    var day by rememberSaveable { mutableLongStateOf(startDay ?: today) }
    // La fenêtre de 14 jours suit le jour demandé s'il est plus ancien.
    val last = remember { if (day > today - 14) today else minOf(today, day + 6) }
    val days = ((last - 13)..last).toList()
    val sessions by produceState<List<UsageRepository.Session>?>(null, pkg, usage, day) {
        value = withContext(Dispatchers.IO) { repo.sessions(pkg, Day.start(day), Day.start(day + 1)) }
    }
    val visits = sessions.orEmpty()
    val limit = s.limits.firstOrNull { it.pkg == pkg }
    val excluded = pkg in s.settings.excluded
    val byDay = remember(s.history) { s.history.associateBy { it.epochDay } }
    fun minutesOn(d: Long) = if (d == today) ((usage.appMs[pkg] ?: 0L) / 60_000L).toInt() else byDay[d]?.apps?.get(pkg) ?: 0
    fun opensOn(d: Long) = if (d == today) Stats.opensToday(s, usage.opens, pkg, today) else byDay[d]?.let { Stats.opens(s, it, pkg) } ?: 0
    val minutes = minutesOn(day)
    val opens = opensOn(day)
    var metric by rememberSaveable { mutableIntStateOf(0) }
    var allNotes by rememberSaveable { mutableStateOf(false) }
    var allVisits by rememberSaveable { mutableStateOf(false) }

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

        SectionTitle(if (last == today) "14 derniers jours" else "Du ${Day.short(days.first())} au ${Day.short(last)}")
        Card {
            Segmented(listOf("Temps", "Ouvertures"), metric) { metric = it }
            Spacer(Modifier.height(20.dp))
            val now = limit?.currentDaily(ProgramEngine.factor(s.program))
            // La limite de chaque jour est celle qui s'appliquait ce jour-là, quand elle est connue.
            val limits = days.map { d -> (if (d == today) now else byDay[d]?.limits?.let { it[pkg] } ?: now)?.takeIf { it > 0 } }
            val series = days.map { if (metric == 0) minutesOn(it) else opensOn(it) }
            val full = days.indices.filter { byDay[days[it]]?.partial == false }
            val avg = if (full.isEmpty()) null else full.sumOf { series[it] } / full.size
            val i = days.indexOf(day).coerceAtLeast(0)
            val lim = limits[i]
            Bars(
                series, dayLabels(days, 3), if (metric == 0) "Temps par jour sur 14 jours" else "Ouvertures par jour sur 14 jours",
                BarInfo(
                    dayTitle(day, today), if (metric == 0) fmtMin(minutes) else plural(opens, "ouverture"),
                    if (metric == 0 && lim != null) (if (minutes > lim) "${fmtMin(minutes - lim)} au-dessus de ta limite de ${fmtMin(lim)}" else "Limite de ${fmtMin(lim)}")
                    else avg?.let { "Moyenne : ${if (metric == 0) fmtMin(it) else plural(it, "ouverture")} par jour" } ?: ""
                ),
                i, { day = it?.let { k -> days[k] } ?: last }, budgets = if (metric == 0) limits else emptyList()
            )
        }
        Spacer(Modifier.height(20.dp))

        SectionTitle(dayTitle(day, today))
        Card {
            Row {
                StatCell(fmtMin(minutes), "de temps", Modifier.weight(1f))
                StatCell("$opens", if (opens > 1) "ouvertures" else "ouverture", Modifier.weight(1f))
                val per = if (visits.isNotEmpty()) fmtSec(visits.sumOf { it.ms } / visits.size) else if (opens > 0) fmtMin(minutes / opens) else "0\u00A0min"
                StatCell(per, "par visite", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(20.dp))

        val notes = behavior(s, pkg, visits, hourlyMs(visits, Day.start(day)).map { (it / 60_000L).toInt() }, day, today)
        if (notes.isNotEmpty()) Group("Ce qu'on remarque") {
            notes.take(if (allNotes) notes.size else 2).forEachIndexed { i, t ->
                if (i > 0) Gap()
                Text(t, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
            if (!allNotes && notes.size > 2) { Gap(); MoreRow("Voir plus") { allNotes = true } }
        }

        if (visits.isNotEmpty()) Group("Visites") {
            if (!allVisits) ListRow(
                "De ${clockOf(visits.first().start)} à ${clockOf(visits.last().end)}", value = "${visits.size}"
            ) { allVisits = true }
            else visits.reversed().take(40).forEachIndexed { i, v ->
                if (i > 0) Gap()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(clockOf(v.start), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                    Text(fmtSec(v.ms), style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
                }
            }
        } else if (sessions != null && minutes > 0) {
            Text(
                "L'heure des visites n'est plus disponible : Android ne la garde qu'une dizaine de jours.",
                style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp)
            )
            Spacer(Modifier.height(20.dp))
        }

        Group {
            SwitchRow("Compter dans mon temps d'écran", "Désactive pour un outil : GPS, musique, messages...", !excluded) { on ->
                showResult(if (on) Policy.submitInclude(pkg) else Policy.submitExclude(pkg, label), if (on) "$label compte à nouveau" else "$label ne compte plus")
            }
        }
    }
}

/** Les apps d'un même type, le jour choisi sur le graphique. */
@Composable
fun CategoryPage(cat: AppCategory, usage: DayUsage, startDay: Long?, onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val repo = Services.usage
    val today = Day.today()
    var day by rememberSaveable { mutableLongStateOf(startDay ?: today) }
    val last = remember { if (day > today - 7) today else minOf(today, day + 3) }
    val days = ((last - 6)..last).toList()
    val facts = remember(s.history, s.settings.excluded, usage) { days.associateWith { DayFacts.of(s, usage, it, today) } }
    fun appsOn(d: Long) = facts[d]?.apps.orEmpty().filter { it.key !in repo.ignored && repo.category(it.key) == cat }.toList().sortedByDescending { it.second }
    val series = days.map { d -> appsOn(d).sumOf { it.second } }
    val apps = appsOn(day)
    val total = apps.sumOf { it.second }
    val dayTotal = facts[day]?.total ?: 0

    Page(cat.label, onBack) {
        Card {
            Bars(
                series, dayLabels(days, 1), "Temps par jour sur 7 jours",
                BarInfo(dayTitle(day, today), fmtMin(total), if (dayTotal > 0) "${total * 100 / dayTotal} % de la journée" else ""),
                days.indexOf(day), { day = it?.let { k -> days[k] } ?: last }
            )
        }
        Spacer(Modifier.height(20.dp))
        Group("Apps") {
            if (apps.isEmpty()) ListRow("Rien ce jour-là")
            apps.forEachIndexed { i, (pkg, m) ->
                if (i > 0) Gap()
                val label = repo.label(pkg)
                ListRow(label, leading = { AppIcon(pkg, label) }, value = fmtMin(m)) { nav.push(Route.App(pkg, day)) }
            }
        }
    }
}
