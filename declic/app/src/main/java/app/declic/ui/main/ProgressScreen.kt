@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.SentimentNeutral
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.SentimentVeryDissatisfied
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Badges
import app.declic.logic.ProgramEngine
import app.declic.logic.Stats
import app.declic.model.CheckIn
import app.declic.model.Program
import app.declic.ui.components.AppIcon
import app.declic.ui.components.BarInfo
import app.declic.ui.components.Bars
import app.declic.ui.components.Card
import app.declic.ui.components.DotState
import app.declic.ui.components.Feedback
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.ListRow
import app.declic.ui.components.Page
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.Screen
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.Segmented
import app.declic.ui.components.SelectChip
import app.declic.ui.components.StatCell
import app.declic.ui.components.StepChart
import app.declic.ui.components.WeekStrip
import app.declic.ui.components.textFieldColors
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico

private fun signed(pct: Int): String = if (pct <= 0) "−${-pct} %" else "+$pct %"

/** Une étape du programme : ce qui s'est passé, ou ce qui vient. */
private fun stepInfo(p: Program, i: Int): BarInfo {
    val logs = p.logs.filter { it.stepIndex == i }
    val note = when {
        i == p.stepIndex -> if (logs.isEmpty()) "En cours" else "En cours, ${logs.size + 1}e essai"
        i > p.stepIndex -> if (i == p.totalSteps - 1) "Ton objectif" else "À venir"
        logs.isEmpty() -> "Terminée"
        else -> logs.last().let { "${it.successDays} jours réussis sur ${it.totalDays}, du ${Day.short(it.startEpochDay)} au ${Day.short(it.endEpochDay - 1)}" }
    }
    return BarInfo("Semaine ${i + 1}", "${fmtMin(ProgramEngine.budgetForStep(p, i))} / jour", note)
}

/** Une seule réponse en haut (est-ce que ça baisse ?), puis la semaine, puis le détail. */
@Composable
fun ProgressScreen() {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val today = Day.today()
    val p = s.program
    var rangeIdx by rememberSaveable { mutableIntStateOf(0) }

    Screen("Progrès") {
        val avg = ProgramEngine.last7Average(s, today)
        Column(Modifier.padding(horizontal = 4.dp)) {
            if (p != null && avg != null && p.baselineMinutes > 0) {
                val pct = Math.round((avg.toFloat() / p.baselineMinutes - 1) * 100)
                Text(signed(pct), style = MaterialTheme.typography.displayLarge, color = if (pct <= 0) C.accent else C.over)
                Text("${fmtMin(avg)} par jour cette semaine, contre ${fmtMin(p.baselineMinutes)} au départ.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            } else if (avg != null) {
                Text(fmtMin(avg), style = MaterialTheme.typography.displayLarge)
                Text("par jour en moyenne cette semaine.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            } else {
                Text("Premiers résultats demain", style = MaterialTheme.typography.headlineMedium)
                Text("Il faut une journée complète pour comparer.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            }
        }
        Spacer(Modifier.height(24.dp))

        if (p != null) {
            SectionTitle(if (p.finished) "Objectif atteint" else "Semaine ${p.stepIndex + 1} sur ${p.totalSteps}")
            Card {
                val dots = weekDots(s, today)
                val ok = dots.count { it.second == DotState.DONE }
                WeekStrip(dots) { nav.push(Route.Day(p.stepStartEpochDay + it)) }
                Spacer(Modifier.height(16.dp))
                Text(
                    when {
                        p.finished -> "Tu gardes ton budget de ${fmtMin(p.targetMinutes)} par jour."
                        ok >= 4 -> "Semaine réussie. La suivante démarre dans ${plural(ProgramEngine.daysLeftInStep(p, today), "jour")}."
                        else -> "Encore ${plural(4 - ok, "jour")} sous ${fmtMin(ProgramEngine.budget(p))} pour réussir la semaine."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
                if (!p.finished && p.totalSteps > 1) {
                    Spacer(Modifier.height(20.dp))
                    var step by rememberSaveable { mutableStateOf<Int?>(null) }
                    StepChart(ProgramEngine.curve(p), p.baselineMinutes, p.stepIndex, stepInfo(p, step ?: p.stepIndex), step, { step = it }, height = 72.dp)
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        SectionTitle("Temps d'écran")
        Card {
            Segmented(listOf("7 jours", "30 jours"), rangeIdx) { rangeIdx = it }
            Spacer(Modifier.height(20.dp))
            val range = if (rangeIdx == 0) 7 else 30
            // Jours terminés uniquement : comparer une journée en cours fausserait la lecture.
            val days = ((today - range) until today).toList()
            val byDay = s.history.associateBy { it.epochDay }
            val values = days.map { byDay[it]?.totalMinutes ?: 0 }
            val budgets = days.map { byDay[it]?.budget }
            val judged = days.indices.filter { budgets[it] != null && values[it] > 0 }
            var sel by rememberSaveable(range) { mutableStateOf<Int?>(null) }
            val i = sel
            val info = if (i != null) dayInfo(days[i], today, byDay[days[i]]?.totalMinutes, budgets[i])
            else BarInfo(
                "Moyenne par jour", values.filter { it > 0 }.let { if (it.isEmpty()) "Pas encore de mesure" else fmtMin(it.sum() / it.size) },
                if (judged.isEmpty()) "" else "${judged.count { values[it] <= budgets[it]!! }} jours sur ${judged.size} sous ton budget"
            )
            Bars(
                values, dayLabels(days, if (range == 7) 1 else 5), "Temps d'écran par jour sur $range jours", info, i, { sel = it }, budgets = budgets,
                onOpen = if (i != null && byDay[days[i]] != null) ({ nav.push(Route.Day(days[i])) }) else null
            )
            Spacer(Modifier.height(14.dp))
            Text(
                "Touche une barre pour voir le jour." + if (judged.isNotEmpty()) " En pointillés, ton budget." else "",
                style = MaterialTheme.typography.bodySmall, color = C.inkSoft
            )
        }
        Spacer(Modifier.height(20.dp))

        val tracked = s.limits.map { it.pkg }.toSet()
        Group {
            ListRow("Toutes mes journées", icon = Icons.Rounded.CalendarMonth) { nav.push(Route.Days) }
            Gap()
            if (tracked.isNotEmpty()) {
                val a = Stats.avgPerDay(s, tracked, today - 7, today)
                ListRow("Ouvertures", "De tes apps limitées", icon = Icons.Rounded.TouchApp, value = a?.let { "${Math.round(it)} / jour" }) { nav.push(Route.Opens) }
                Gap()
            }
            ListRow("Temps regagné", icon = Icons.Rounded.HourglassBottom, value = fmtMin(ProgramEngine.reclaimedMinutes(s))) { nav.push(Route.Rewards) }
            Gap()
            ListRow("Badges", icon = Icons.Rounded.EmojiEvents, value = "${s.badges.size} sur ${Badges.ALL.size}") { nav.push(Route.Rewards) }
            Gap()
            ListRow("Journal", icon = Icons.Rounded.BookmarkBorder) { nav.push(Route.Journal) }
        }
    }
}

@Composable
fun OpensPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val today = Day.today()
    val tracked = s.limits.map { it.pkg }.toSet()
    val avg = Stats.avgPerDay(s, tracked, today - 7, today)
    val base = s.limits.sumOf { it.baselineOpens }
    val ren = Stats.renounce(s, today - 6, today)
    Page("Ouvertures", onBack, subtitle = "Combien de fois tu ouvres tes apps limitées.") {
        Card {
            Row {
                StatCell(avg?.let { "${Math.round(it)}" } ?: "0", "par jour", Modifier.weight(1f))
                if (avg != null && base > 0) {
                    val d = Math.round((avg / base - 1) * 100).toInt()
                    StatCell(signed(d), "depuis le départ", Modifier.weight(1f), color = if (d <= 0) C.accent else C.over)
                }
                StatCell(ren.pct?.let { "$it %" } ?: "0 %", "renoncés", Modifier.weight(1f))
            }
            Spacer(Modifier.height(20.dp))
            val days = ((today - 13)..today).toList()
            val series = Stats.series(s, days, tracked, today)
            var sel by rememberSaveable { mutableIntStateOf(13) }
            val d = days[sel]
            val top = s.limits.map { it.label to Stats.series(s, listOf(d), setOf(it.pkg), today).first() }.filter { it.second > 0 }.sortedByDescending { it.second }
            Bars(
                series, dayLabels(days, 3), "Ouvertures par jour sur 14 jours",
                BarInfo(dayTitle(d, today), plural(series[sel], "ouverture"), top.take(3).joinToString(", ") { "${it.first} ${it.second}" }),
                sel, { sel = it ?: 13 }, onOpen = if (d == today || s.history.any { it.epochDay == d }) ({ nav.push(Route.Day(d)) }) else null
            )
            if (ren.pauses > 0) {
                Spacer(Modifier.height(14.dp))
                Text("Cette semaine, tu as renoncé ${ren.renounced} fois sur ${ren.pauses} devant la pause.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
        Spacer(Modifier.height(20.dp))
        Group("Par app") {
            s.limits.map { l -> l to (Stats.avgPerDay(s, setOf(l.pkg), today - 7, today) ?: 0.0) }.sortedByDescending { it.second }.forEachIndexed { i, (l, a) ->
                if (i > 0) Gap()
                val r = Stats.renounce(s, today - 6, today, l.pkg)
                ListRow(
                    l.label, listOfNotNull(if (l.baselineOpens > 0) "${l.baselineOpens} au départ" else null, r.pct?.let { "renonce $it %" }).joinToString(", ").ifEmpty { null },
                    leading = { AppIcon(l.pkg, l.label) }, value = "${Math.round(a)} / jour"
                ) { nav.push(Route.App(l.pkg)) }
            }
        }
    }
}

@Composable
fun RewardsPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val rec = ProgramEngine.reclaimedMinutes(s)
    val streak = ProgramEngine.streak(s, Day.today())
    Page("Ce que tu as gagné", onBack) {
        Text(fmtMin(rec), style = MaterialTheme.typography.displayMedium, color = C.accent)
        Text(
            when {
                rec >= 720 -> "regagnées depuis le départ. De quoi lire ${rec / 360} livres ou marcher ${rec / 12} km."
                rec >= 110 -> "regagnées depuis le départ. De quoi voir ${plural(rec / 110, "film")} ou marcher ${rec / 12} km."
                else -> "regagnées depuis le départ. Chaque jour sous ton point de départ s'ajoute ici."
            },
            style = MaterialTheme.typography.bodyLarge, color = C.inkSoft
        )
        Spacer(Modifier.height(24.dp))
        Card {
            Row {
                StatCell("$streak", if (streak > 1) "jours de suite" else "jour de suite", Modifier.weight(1f))
                StatCell("${s.totalRenounced}", "renoncés", Modifier.weight(1f))
                StatCell("${s.totalBlocks}", "blocages", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(20.dp))
        Group("Badges") {
            Badges.ALL.sortedByDescending { it.id in s.badges }.forEachIndexed { i, b ->
                if (i > 0) Gap()
                val got = b.id in s.badges
                ListRow(b.title, b.desc, titleColor = if (got) C.ink else C.inkSoft, leading = {
                    Box(Modifier.size(44.dp).clip(CircleShape).background(if (got) C.accentSoft else C.surfaceAlt), contentAlignment = Alignment.Center) {
                        Icon(if (got) Ico.badge(b.id) else Icons.Rounded.Lock, if (got) "Obtenu" else "À débloquer", tint = if (got) C.accent else C.inkFaint, modifier = Modifier.size(22.dp))
                    }
                })
            }
        }
    }
}

// ---------------------------------------------------------------- Journal

private val MOODS = listOf(
    Icons.Rounded.SentimentVeryDissatisfied to "Très mal", Icons.Rounded.SentimentDissatisfied to "Pas terrible", Icons.Rounded.SentimentNeutral to "Moyen",
    Icons.Rounded.SentimentSatisfied to "Bien", Icons.Rounded.SentimentVerySatisfied to "Très bien"
)
private val CRAVINGS = listOf("Aucune", "Légère", "Forte", "Très forte")

@Composable
fun JournalPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val done = s.checkins.any { it.epochDay == Day.today() }
    Page("Journal", onBack, bottom = { PrimaryButton(if (done) "Modifier mon bilan du jour" else "Faire mon bilan du jour") { nav.push(Route.CheckIn) } }) {
        if (s.checkins.isEmpty()) Text("Note chaque soir comment tu te sens. Au bout de quelques jours, tu verras le lien avec ton temps d'écran.", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
        else Group {
            s.checkins.sortedByDescending { it.epochDay }.take(30).forEachIndexed { i, c ->
                if (i > 0) Gap()
                val (icon, mood) = MOODS.getOrElse(c.mood - 1) { MOODS[2] }
                ListRow(Day.long(c.epochDay), "$mood, envie ${CRAVINGS.getOrElse(c.craving) { "?" }.lowercase()}" + if (c.note.isNotBlank()) "\n${c.note}" else "", icon = icon)
            }
        }
    }
}

@Composable
fun CheckInPage(onDone: () -> Unit) {
    val today = Day.today()
    val old = remember { Store.value.checkins.firstOrNull { it.epochDay == today } }
    var mood by remember { mutableIntStateOf(old?.mood ?: 0) }
    var craving by remember { mutableIntStateOf(old?.craving ?: -1) }
    var note by remember { mutableStateOf(old?.note ?: "") }
    Page("Ta journée", onDone, close = true, bottom = {
        PrimaryButton("Enregistrer", enabled = mood > 0 && craving >= 0) {
            Store.update { s -> s.copy(checkins = s.checkins.filter { it.epochDay != today } + CheckIn(today, mood, craving, note.trim())) }
            Feedback.say("Bilan enregistré")
            onDone()
        }
    }) {
        SectionTitle("Comment tu te sens ?")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MOODS.forEachIndexed { i, (icon, label) ->
                val sel = mood == i + 1
                Box(
                    Modifier.size(60.dp).clip(CircleShape).background(if (sel) C.ink else C.surface)
                        .selectable(sel, role = Role.RadioButton) { mood = i + 1 }.semantics { contentDescription = label },
                    contentAlignment = Alignment.Center
                ) { Icon(icon, null, tint = if (sel) C.bg else C.inkSoft, modifier = Modifier.size(32.dp)) }
            }
        }
        Text(MOODS.getOrNull(mood - 1)?.second ?: " ", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))
        Spacer(Modifier.height(20.dp))
        SectionTitle("Ton envie de scroller")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CRAVINGS.forEachIndexed { i, t -> SelectChip(t, craving == i) { craving = i } }
        }
        Spacer(Modifier.height(24.dp))
        SectionTitle("Une note, si tu veux")
        OutlinedTextField(
            value = note, onValueChange = { note = it.take(280) }, placeholder = { Text("Ce que tu as fait à la place...", color = C.inkSoft) },
            shape = RoundedCornerShape(20.dp), colors = textFieldColors(), textStyle = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
        )
    }
}
