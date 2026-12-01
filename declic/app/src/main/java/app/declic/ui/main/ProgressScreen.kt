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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.SentimentDissatisfied
import androidx.compose.material.icons.rounded.SentimentNeutral
import androidx.compose.material.icons.rounded.SentimentSatisfied
import androidx.compose.material.icons.rounded.SentimentVeryDissatisfied
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Badges
import app.declic.logic.ProgramEngine
import app.declic.logic.Stats
import app.declic.ui.components.AppIcon
import app.declic.ui.components.ListRow
import app.declic.ui.components.Bars
import app.declic.ui.components.Card
import app.declic.ui.components.Group
import app.declic.ui.components.Hairline
import app.declic.ui.components.Overline
import app.declic.ui.components.Ring
import app.declic.ui.components.Screen
import app.declic.ui.components.Segmented
import app.declic.ui.components.StatCell
import app.declic.ui.components.StepChart
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico

val MoodIcons: List<ImageVector> = listOf(
    Icons.Rounded.SentimentVeryDissatisfied, Icons.Rounded.SentimentDissatisfied, Icons.Rounded.SentimentNeutral,
    Icons.Rounded.SentimentSatisfied, Icons.Rounded.SentimentVerySatisfied
)

@Composable
fun ProgressScreen() {
    val s by Store.state.collectAsStateWithLifecycle()
    val today = Day.today()
    val p = s.program
    var rangeIdx by rememberSaveable { mutableIntStateOf(1) }
    val range = listOf(7, 14, 30)[rangeIdx]

    Screen(title = "Progrès", subtitle = "Ta trajectoire, jour après jour.") {
        // Score et tendance
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val score = ProgramEngine.score(s, today)
                Ring(score / 100f, size = 96.dp, stroke = 8.dp, color = C.accent) {
                    Text("$score", style = MaterialTheme.typography.headlineMedium)
                }
                Spacer(Modifier.width(20.dp))
                Column {
                    Overline("Score Déclic")
                    Spacer(Modifier.height(4.dp))
                    val avg = ProgramEngine.last7Average(s, today)
                    if (p != null && avg != null && p.baselineMinutes > 0) {
                        val pct = ((1.0 - avg.toDouble() / p.baselineMinutes) * 100).toInt()
                        Text(if (pct >= 0) "−$pct %" else "+${-pct} %", style = MaterialTheme.typography.displaySmall, color = if (pct >= 0) C.accent else C.over)
                        Text("en moyenne sur 7 jours, par rapport à ton départ (${fmtMin(p.baselineMinutes)})", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                    } else {
                        Text("Bientôt", style = MaterialTheme.typography.headlineSmall)
                        Text("Il faut au moins une journée complète.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))

        // Historique
        Overline("Jour après jour", Modifier.padding(start = 4.dp, bottom = 10.dp))
        Card {
            Segmented(listOf("7 jours", "14 jours", "30 jours"), rangeIdx) { rangeIdx = it }
            Spacer(Modifier.height(20.dp))
            val byDay = s.history.associateBy { it.epochDay }
            val days = ((today - range + 1)..today).toList()
            val values = days.map { byDay[it]?.totalMinutes ?: 0 }
            val budgets = days.map { d -> byDay[d]?.budget ?: if (p != null && d >= p.startEpochDay) ProgramEngine.budget(p) else null }
            val step = when (range) { 7 -> 1; 14 -> 2; else -> 5 }
            Bars(values, budgets, days.mapIndexed { i, d -> if ((days.size - 1 - i) % step == 0) Day.dow(d).take(3) else "" })
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Legend(C.accent, "Sous le budget")
                Spacer(Modifier.width(16.dp))
                Legend(C.over, "Au-dessus")
            }
            val valid = values.filter { it > 0 }
            if (valid.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Hairline(0.dp)
                Spacer(Modifier.height(16.dp))
                Row {
                    StatCell(fmtMin(valid.average().toInt()), "moyenne", Modifier.weight(1f))
                    StatCell(fmtMin(valid.min()), "meilleur jour", Modifier.weight(1f), color = C.accent)
                    val ok = days.indices.count { i -> budgets[i] != null && values[i] > 0 && values[i] <= budgets[i]!! }
                    StatCell("$ok", "jours réussis", Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(28.dp))

        // Ouvertures
        val tracked = s.limits.map { it.pkg }.toSet()
        if (tracked.isNotEmpty()) {
            Overline("Ouvertures des apps limitées", Modifier.padding(start = 4.dp, bottom = 10.dp))
            Card {
                val avg7 = Stats.avgPerDay(s, tracked, today - 7, today)
                val prev7 = Stats.avgPerDay(s, tracked, today - 14, today - 7)
                val base = s.limits.sumOf { it.baselineOpens }
                val ren = Stats.renounce(s, today - 6, today)
                Row {
                    StatCell(avg7?.let { "%.0f".format(it) } ?: "-", "par jour en moyenne (7 j)", Modifier.weight(1f))
                    val trend = when {
                        avg7 != null && base > 0 -> ((avg7 / base - 1) * 100).toInt() to "vs ton départ ($base)"
                        avg7 != null && prev7 != null && prev7 > 0 -> ((avg7 / prev7 - 1) * 100).toInt() to "vs semaine d'avant"
                        else -> null
                    }
                    StatCell(
                        trend?.let { (v, _) -> if (v <= 0) "−${-v} %" else "+$v %" } ?: "-",
                        trend?.second ?: "évolution",
                        Modifier.weight(1f),
                        color = if ((trend?.first ?: 0) <= 0) C.accent else C.over
                    )
                    StatCell(ren.pct?.let { "$it %" } ?: "-", "de renoncements à la pause (7 j)", Modifier.weight(1f), color = C.accent)
                }
                Spacer(Modifier.height(20.dp))
                val oDays = ((today - range + 1)..today).toList()
                val oVals = Stats.series(s, oDays, tracked, today)
                val oStep = when (range) { 7 -> 1; 14 -> 2; else -> 5 }
                Bars(oVals, List(oVals.size) { null }, oDays.mapIndexed { i, d -> if ((oDays.size - 1 - i) % oStep == 0) Day.dow(d).take(3) else "" }, height = 110.dp, neutral = true)
                if (ren.pauses > 0) {
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "Sur 7 jours, la pause s'est affichée ${ren.pauses} fois et tu as laissé tomber ${ren.renounced} fois. Les renoncements ne comptent pas comme des ouvertures.",
                        style = MaterialTheme.typography.bodySmall, color = C.inkSoft
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            Group(footer = "Moyenne sur 7 jours, comparée à ton point de départ.") {
                s.limits.sortedBy { it.label.lowercase() }.forEachIndexed { i, l ->
                    if (i > 0) Hairline(70.dp)
                    val a = Stats.avgPerDay(s, setOf(l.pkg), today - 7, today)
                    val todayN = if (s.today.epochDay == today) s.today.opens[l.pkg] ?: 0 else 0
                    val r = Stats.renounce(s, today - 6, today, l.pkg)
                    val sub = buildString {
                        append("Aujourd'hui $todayN")
                        if (a != null) append(", moyenne ${"%.1f".format(a)} par jour")
                        if (l.baselineOpens > 0) append(", départ ${l.baselineOpens}")
                        r.pct?.let { append(". Renonce $it %") }
                    }
                    val delta = if (a != null && l.baselineOpens > 0) ((a / l.baselineOpens - 1) * 100).toInt() else null
                    ListRow(
                        title = l.label, subtitle = sub,
                        leading = { AppIcon(l.pkg, l.label, 36.dp) },
                        trailingText = delta?.let { if (it <= 0) "−${-it} %" else "+$it %" },
                        trailingColor = if ((delta ?: 0) <= 0) C.accent else C.over
                    )
                }
            }
        }

        // Programme
        if (p != null) {
            Overline("Ton programme", Modifier.padding(start = 4.dp, bottom = 10.dp))
            Card {
                Row(verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text("Cette semaine", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                        Text("${fmtMin(ProgramEngine.budget(p))} / jour", style = MaterialTheme.typography.headlineSmall)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Objectif", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                        Text(fmtMin(p.targetMinutes), style = MaterialTheme.typography.headlineSmall, color = C.accent)
                    }
                }
                Spacer(Modifier.height(20.dp))
                StepChart(ProgramEngine.curve(p), p.baselineMinutes, p.stepIndex)
                Spacer(Modifier.height(16.dp))
                Text(
                    if (p.finished) "Objectif atteint. Tu es en mode maintien."
                    else "Semaine ${p.stepIndex + 1} sur ${p.totalSteps}. Bilan dans ${ProgramEngine.daysLeftInStep(p, today)} jour(s) : 4 jours sur 7 sous le budget pour passer à la marche suivante.",
                    style = MaterialTheme.typography.bodyMedium, color = C.inkSoft
                )
            }
            if (p.logs.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Group {
                    p.logs.takeLast(8).reversed().forEachIndexed { i, l ->
                        if (i > 0) Hairline()
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(if (l.advanced) C.accent else C.warn))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Semaine du ${Day.short(l.startEpochDay)}", style = MaterialTheme.typography.titleSmall)
                                Text(if (l.advanced) "Validée" else "Consolidée", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                            }
                            Text("${l.successDays}/${l.totalDays} j, ${fmtMin(l.budget)}", style = MaterialTheme.typography.labelMedium, color = C.inkSoft)
                        }
                    }
                }
            } else Spacer(Modifier.height(28.dp))
        }

        // Temps regagné
        val rec = ProgramEngine.reclaimedMinutes(s)
        Overline("Temps regagné", Modifier.padding(start = 4.dp, bottom = 10.dp))
        Card {
            Text(fmtMin(rec), style = MaterialTheme.typography.displayMedium, color = C.accent)
            Text("récupérées sur ton point de départ", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
            Spacer(Modifier.height(20.dp))
            Row {
                StatCell("${rec / 360}", "livres", Modifier.weight(1f))
                StatCell("${rec / 110}", "films", Modifier.weight(1f))
                StatCell("${rec / 12}", "km à pied", Modifier.weight(1f))
                StatCell("${rec / 480}", "nuits", Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(28.dp))

        // Badges
        Overline("Badges, ${s.badges.size} sur ${Badges.ALL.size}", Modifier.padding(start = 4.dp, bottom = 10.dp))
        Card {
            FlowRow(horizontalArrangement = Arrangement.SpaceBetween, verticalArrangement = Arrangement.spacedBy(18.dp), maxItemsInEachRow = 4) {
                Badges.ALL.forEach { b ->
                    val got = b.id in s.badges
                    Column(Modifier.width(72.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            Modifier.size(52.dp).clip(CircleShape).background(if (got) C.accentSoft else C.surfaceAlt),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(if (got) Ico.badge(b.id) else Icons.Rounded.Lock, null, tint = if (got) C.accent else C.inkFaint)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(b.title, style = MaterialTheme.typography.bodySmall, color = if (got) C.ink else C.inkFaint, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
        Spacer(Modifier.height(28.dp))

        // Journal
        if (s.checkins.isNotEmpty()) {
            Group("Ton journal") {
                s.checkins.takeLast(7).reversed().forEachIndexed { i, c ->
                    if (i > 0) Hairline(56.dp)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.Top) {
                        Icon(MoodIcons.getOrElse(c.mood - 1) { MoodIcons[2] }, null, tint = C.accent, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Day.long(c.epochDay), style = MaterialTheme.typography.titleSmall)
                            Text("Envies : " + listOf("aucune", "légères", "fortes", "très fortes").getOrElse(c.craving) { "?" }, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                            if (c.note.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(c.note, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(Modifier.weight(1f), padding = 16.dp) { StatCell("${s.totalRenounced}", "fois où tu as renoncé de toi-même", color = C.accent) }
            Card(Modifier.weight(1f), padding = 16.dp) { StatCell("${s.totalBlocks}", "tentatives bloquées") }
            Card(Modifier.weight(1f), padding = 16.dp) { StatCell("${s.passes.size}", "pass d'urgence utilisés") }
        }
    }
}

@Composable
private fun Legend(c: Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c))
        Spacer(Modifier.width(6.dp))
        Text(t, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
    }
}
