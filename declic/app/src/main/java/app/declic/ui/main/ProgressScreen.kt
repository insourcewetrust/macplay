@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Badges
import app.declic.logic.ProgramEngine
import app.declic.ui.components.DCard
import app.declic.ui.components.DayBars
import app.declic.ui.components.Pill
import app.declic.ui.components.ProgramCurve
import app.declic.ui.components.Ring
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.Stat
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC

@Composable
fun ProgressScreen() {
    val s by Store.state.collectAsStateWithLifecycle()
    val today = Day.today()
    val p = s.program
    var range by remember { mutableIntStateOf(14) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text("Tes progrès", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(16.dp))

        // Score et tendance
        DCard(highlight = true) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val score = ProgramEngine.score(s, today)
                Ring(score / 100f, size = 110.dp, stroke = 12.dp) {
                    Text("$score", fontSize = 30.sp, fontWeight = FontWeight.Black)
                }
                Spacer(Modifier.width(18.dp))
                Column {
                    Text("Score Déclic", style = Caption)
                    val avg = ProgramEngine.last7Average(s, today)
                    if (p != null && avg != null) {
                        val pct = ((1.0 - avg.toDouble() / p.baselineMinutes) * 100).toInt()
                        Text(
                            if (pct >= 0) "-$pct %" else "+${-pct} %",
                            fontSize = 34.sp, fontWeight = FontWeight.Black,
                            color = if (pct >= 0) DC.Mint else DC.Coral
                        )
                        Text("sur 7 jours vs ton point de départ (${fmtMin(p.baselineMinutes)})", style = Caption)
                    } else {
                        Text("Reviens demain", fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Il faut au moins une journée complète.", style = Caption)
                    }
                }
            }
        }

        // Historique quotidien
        SectionTitle("Jour après jour", Modifier.padding(top = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7, 14, 30).forEach { r ->
                Box(
                    Modifier.clip(RoundedCornerShape(50))
                        .background(if (range == r) DC.Violet else DC.Surface2)
                        .clickable { range = r }
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) { Text("$r j", fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        DCard {
            val byDay = s.history.associateBy { it.epochDay }
            val days = ((today - range + 1)..today).toList()
            val values = days.map { byDay[it]?.totalMinutes ?: 0 }
            val budgets = days.map { d -> byDay[d]?.budget ?: if (p != null && d >= p.startEpochDay) ProgramEngine.budget(p) else null }
            val step = if (range <= 7) 1 else if (range <= 14) 2 else 5
            DayBars(values, budgets, days.mapIndexed { i, d -> if ((days.size - 1 - i) % step == 0) Day.dow(d) else "" })
            Spacer(Modifier.height(10.dp))
            Row {
                Legend(DC.Mint, "sous le budget")
                Spacer(Modifier.width(14.dp))
                Legend(DC.Coral, "au-dessus")
                Spacer(Modifier.width(14.dp))
                Text("- - budget", style = Caption)
            }
        }

        // Programme
        if (p != null) {
            SectionTitle("Ton programme", Modifier.padding(top = 16.dp))
            DCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text("Palier actuel", style = Caption)
                        Text(fmtMin(ProgramEngine.budget(p)) + " / jour", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("Objectif", style = Caption)
                        Text(fmtMin(p.targetMinutes), fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = DC.Mint)
                    }
                }
                Spacer(Modifier.height(12.dp))
                ProgramCurve(ProgramEngine.curve(p), p.baselineMinutes, p.stepIndex)
                Spacer(Modifier.height(10.dp))
                Text(
                    if (p.finished) "Objectif atteint. Tu es en mode maintien : on garde le cap."
                    else "Semaine ${p.stepIndex + 1}/${p.totalSteps}. Prochain bilan dans ${ProgramEngine.daysLeftInStep(p, today)} jour(s). " +
                        "Réussis 4 jours sur 7 pour passer au palier suivant.",
                    color = DC.TextDim, style = MaterialTheme.typography.bodyMedium
                )
                if (p.logs.isNotEmpty()) {
                    Spacer(Modifier.height(12.dp))
                    p.logs.takeLast(6).reversed().forEach { l ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(if (l.advanced) "✅" else "🔁")
                            Spacer(Modifier.width(10.dp))
                            Text("Semaine du ${Day.short(l.startEpochDay)}", modifier = Modifier.weight(1f))
                            Text("${l.successDays}/${l.totalDays} jours · ${fmtMin(l.budget)}", style = Caption)
                        }
                    }
                }
            }
        }

        // Temps regagné
        val rec = ProgramEngine.reclaimedMinutes(s)
        SectionTitle("Temps regagné", Modifier.padding(top = 16.dp))
        DCard {
            Text(fmtMin(rec), fontSize = 36.sp, fontWeight = FontWeight.Black, color = DC.Mint)
            Text("récupérées depuis le début du programme", style = Caption)
            Spacer(Modifier.height(14.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Equivalent("📚", "${rec / 360}", "livres lus")
                Equivalent("🎬", "${rec / 110}", "films")
                Equivalent("🚶", "${rec / 12}", "km de marche")
                Equivalent("😴", "${rec / 480}", "nuits complètes")
            }
        }

        // Badges
        SectionTitle("Badges (${s.badges.size}/${Badges.ALL.size})", Modifier.padding(top = 16.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 3) {
            Badges.ALL.forEach { b ->
                val got = b.id in s.badges
                DCard(Modifier.weight(1f).alpha(if (got) 1f else 0.35f), padding = 12.dp) {
                    Text(if (got) b.emoji else "🔒", fontSize = 26.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center)
                    Spacer(Modifier.height(4.dp))
                    Text(b.title, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 2)
                }
            }
        }

        // Journal
        if (s.checkins.isNotEmpty()) {
            SectionTitle("Ton journal", Modifier.padding(top = 16.dp))
            DCard {
                s.checkins.takeLast(7).reversed().forEach { c ->
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.Top) {
                        Text(listOf("😞", "😕", "😐", "🙂", "😄").getOrElse(c.mood - 1) { "🙂" }, fontSize = 22.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(Day.long(c.epochDay), fontWeight = FontWeight.SemiBold)
                            Text("Envies : " + listOf("aucune", "légères", "fortes", "très fortes").getOrElse(c.craving) { "?" }, style = Caption)
                            if (c.note.isNotBlank()) Text(c.note, color = DC.TextDim, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        // Résistances
        SectionTitle("Ta force", Modifier.padding(top = 16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DCard(Modifier.weight(1f), padding = 14.dp) { Stat("${s.totalRenounced}", "renoncements volontaires", color = DC.Mint) }
            DCard(Modifier.weight(1f), padding = 14.dp) { Stat("${s.totalBlocks}", "tentatives bloquées", color = DC.Coral) }
        }
        Spacer(Modifier.height(28.dp))
    }
}

@Composable
private fun Legend(c: androidx.compose.ui.graphics.Color, t: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(c))
        Spacer(Modifier.width(6.dp))
        Text(t, style = Caption)
    }
}

@Composable
private fun Equivalent(emoji: String, value: String, label: String) {
    Column(
        Modifier.clip(RoundedCornerShape(18.dp)).background(DC.Surface2).padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text("$emoji $value", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, style = Caption)
    }
}
