package app.declic.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.LocalFireDepartment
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtDuration
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.AppState
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Card
import app.declic.ui.components.DotState
import app.declic.ui.components.Group
import app.declic.ui.components.Hairline
import app.declic.ui.components.IconTile
import app.declic.ui.components.Notice
import app.declic.ui.components.Overline
import app.declic.ui.components.ProgressLine
import app.declic.ui.components.Ring
import app.declic.ui.components.Screen
import app.declic.ui.components.StatCell
import app.declic.ui.components.Tag
import app.declic.ui.components.WeekStrip
import app.declic.ui.components.openAccessibilitySettings
import app.declic.ui.components.permStatus
import app.declic.ui.components.rememberResumeTick
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico

@Composable
fun TodayScreen(usage: DayUsage, onOpenLimits: () -> Unit, onOpenProgress: () -> Unit) {
    val s by Store.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val tick = rememberResumeTick()
    val perms = remember(tick) { permStatus(ctx) }
    val today = Day.today()
    val p = s.program
    val budget = p?.let { ProgramEngine.budget(it) }
    val usedMin = (usage.totalMs / 60_000L).toInt()
    var showFocus by remember { mutableStateOf(false) }
    var showCheckin by remember { mutableStateOf(false) }
    val streak = ProgramEngine.streak(s, today)
    val hour = Day.hour()
    val hello = when {
        hour < 6 -> "Bonne nuit"
        hour < 12 -> "Bonjour"
        hour < 18 -> "Bon après-midi"
        else -> "Bonsoir"
    }

    Screen(
        title = hello + if (s.profile.firstName.isNotBlank()) ", ${s.profile.firstName}" else "",
        overline = Day.long(today),
        trailing = {
            if (streak > 0) Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.LocalFireDepartment, null, tint = C.warn, modifier = Modifier.padding(end = 4.dp))
                Text("$streak", style = MaterialTheme.typography.titleLarge)
            }
        }
    ) {
        if (!perms.accessibility) {
            Notice(
                "Le gardien est désactivé : aucune limite n'est appliquée en ce moment. Touche pour le réactiver.",
                title = "Protection coupée", tone = C.over, bg = C.overSoft,
                onClick = { openAccessibilitySettings(ctx) }
            )
            Spacer(Modifier.height(16.dp))
        }

        // Héros : le budget du jour
        Card(padding = 24.dp) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val prog = if (budget != null && budget > 0) usedMin / budget.toFloat() else 0f
                Ring(progress = prog, size = 216.dp, stroke = 10.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(fmtMin(usedMin), style = MaterialTheme.typography.displayMedium)
                        if (budget != null) Text("sur ${fmtMin(budget)}", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
                    }
                }
            }
            if (budget != null) {
                Spacer(Modifier.height(20.dp))
                val left = budget - usedMin
                Text(
                    if (left >= 0) "Il te reste ${fmtMin(left)} aujourd'hui" else "Budget dépassé de ${fmtMin(-left)}",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (left >= 0) C.ink else C.over,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                )
                if (p != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        if (p.finished) "Objectif atteint, mode maintien" else "Semaine ${p.stepIndex + 1} sur ${p.totalSteps}, déjà ${ProgramEngine.reductionPct(p)} % de moins qu'au départ",
                        style = MaterialTheme.typography.bodySmall, color = C.inkSoft,
                        modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center
                    )
                }
            }
        }
        Spacer(Modifier.height(12.dp))

        // Semaine en cours
        if (p != null) {
            Card(onClick = onOpenProgress) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Overline("Cette semaine", Modifier.weight(1f))
                    Text("${ProgramEngine.daysLeftInStep(p, today)} j avant le bilan", style = MaterialTheme.typography.labelMedium, color = C.inkSoft)
                }
                Spacer(Modifier.height(14.dp))
                WeekStrip(weekDots(s, today))
            }
            Spacer(Modifier.height(12.dp))
        }

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Card(Modifier.weight(1f), padding = 16.dp) {
                StatCell("${usage.opens.filterKeys { it !in s.settings.excluded }.values.sum()}", "ouvertures aujourd'hui")
            }
            Card(Modifier.weight(1f), padding = 16.dp) {
                StatCell(fmtMin(ProgramEngine.reclaimedMinutes(s)), "regagnées depuis le début", color = C.accent)
            }
        }
        Spacer(Modifier.height(24.dp))

        StatusLine(s)
        CoachLine(s, usedMin, budget)

        if (s.limits.isNotEmpty()) {
            val f = ProgramEngine.factor(p)
            Group("Tes apps", action = "Gérer", onAction = onOpenLimits, footer = "Ajoute le widget Déclic sur ton écran d'accueil pour voir ce qui reste ouvrable avant de lancer une app.") {
                s.limits.sortedByDescending { usage.appMs[it.pkg] ?: 0L }.forEachIndexed { i, l ->
                    if (i > 0) Hairline(70.dp)
                    val used = usage.appMs[l.pkg] ?: 0L
                    val daily = l.currentDaily(f)
                    val opensMax = l.currentOpens(f)
                    val opens = Store.opensToday(l.pkg)
                    val done = daily == 0 || (daily != null && used >= daily * 60_000L) || (opensMax != null && opens >= opensMax)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(l.pkg, l.label, 40.dp)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(l.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                                when {
                                    daily == 0 -> Tag("Bloquée", C.over, C.overSoft)
                                    done -> Tag("Fini pour aujourd'hui", C.over, C.overSoft)
                                    daily != null -> Text("reste ${fmtMs(daily * 60_000L - used)}", style = MaterialTheme.typography.labelMedium, color = C.inkSoft)
                                }
                            }
                            if (daily != null && daily > 0) {
                                Spacer(Modifier.height(8.dp))
                                ProgressLine(used / (daily * 60_000f))
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                buildString {
                                    append(fmtMs(used))
                                    if (daily != null && daily > 0) append(" sur ${fmtMin(daily)}")
                                    if (opensMax != null) append(", $opens/$opensMax ouvertures")
                                },
                                style = MaterialTheme.typography.bodySmall, color = C.inkSoft
                            )
                        }
                    }
                }
            }
        }

        val webOn = s.web.filter { it.enabled }
        if (webOn.isNotEmpty()) {
            val f = ProgramEngine.factor(p)
            Group("Sur le web") {
                webOn.forEachIndexed { i, w ->
                    if (i > 0) Hairline(66.dp)
                    val lim = w.current(f)
                    val used = s.today.webMs[w.category.name] ?: 0L
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconTile(Ico.web(w.category), C.ink, C.surfaceAlt)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Row {
                                Text(w.category.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                Text(if (lim == 0) "Bloqué" else "${fmtMs(used)} sur ${fmtMin(lim)}", style = MaterialTheme.typography.labelMedium, color = if (lim == 0) C.over else C.inkSoft)
                            }
                            if (lim > 0) {
                                Spacer(Modifier.height(8.dp))
                                ProgressLine(used / (lim * 60_000f), height = 4.dp)
                            }
                        }
                    }
                }
            }
        }

        val done = s.checkins.any { it.epochDay == today }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ActionCard(Modifier.weight(1f), Icons.Rounded.Headphones, "Session focus", "Coupe tout ce qui distrait") { showFocus = true }
            ActionCard(Modifier.weight(1f), Icons.Rounded.EditNote, "Bilan du jour", if (done) "Fait, bravo" else "30 secondes") { showCheckin = true }
        }
    }

    if (showFocus) FocusSheet { showFocus = false }
    if (showCheckin) CheckInSheet { showCheckin = false }
}

@Composable
private fun ActionCard(modifier: Modifier, icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Card(modifier, onClick = onClick, padding = 16.dp) {
        IconTile(icon, C.ink, C.surfaceAlt)
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(sub, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
    }
}

/** Statut des 7 jours du palier en cours. */
fun weekDots(s: AppState, today: Long): List<Pair<String, DotState>> {
    val p = s.program ?: return emptyList()
    val byDay = s.history.associateBy { it.epochDay }
    val b = ProgramEngine.budget(p)
    return (0 until 7).map { i ->
        val d = p.stepStartEpochDay + i
        val label = Day.dow(d).take(1).uppercase()
        val r = byDay[d]
        val state = when {
            d == today -> DotState.TODAY
            d > today -> DotState.FUTURE
            r == null || r.partial -> DotState.NONE
            r.totalMinutes <= (r.budget ?: b) -> DotState.DONE
            else -> DotState.MISSED
        }
        label to state
    }
}

@Composable
private fun StatusLine(s: AppState) {
    val now = System.currentTimeMillis()
    val sched = Policy.activeSchedule(s, now)
    val items = buildList {
        if (now < s.focusUntil) add("Session focus jusqu'à ${Day.dateTime(s.focusUntil).substringAfter("à ")}")
        if (sched != null) add("${sched.name} jusqu'à ${fmtClock(sched.end)}")
        if (Policy.isStrict(s, now)) add("Mode Béton encore ${fmtDuration(s.settings.strictUntil - now)}")
        if (s.pending.isNotEmpty()) add("${s.pending.size} assouplissement${if (s.pending.size > 1) "s" else ""} en attente")
    }
    if (items.isEmpty()) return
    Group("En cours") {
        items.forEachIndexed { i, t ->
            if (i > 0) Hairline()
            Text(t, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp))
        }
    }
}

@Composable
private fun CoachLine(s: AppState, usedMin: Int, budget: Int?) {
    val today = Day.today()
    val yesterday = s.history.firstOrNull { it.epochDay == today - 1 && !it.partial }
    val msg = remember(today, usedMin / 10, budget) {
        val hour = Day.hour()
        when {
            s.program?.calibrated == false -> "On observe encore ton usage pour caler ton plan au plus juste. Vis normalement, Déclic prend des notes."
            budget != null && usedMin > budget -> "Budget dépassé. Ce qui compte, c'est la tendance sur la semaine. Et si tu posais le téléphone pour la soirée ?"
            budget != null && usedMin > budget * 0.8 -> "Tu approches de ton budget. Bon moment pour une vraie pause : un verre d'eau, quelques pas, un message à un proche."
            yesterday != null && yesterday.budget != null && yesterday.totalMinutes <= yesterday.budget -> "Hier, objectif tenu avec ${fmtMin(yesterday.totalMinutes)}. Continue comme ça."
            hour < 10 -> "Le matin donne le ton de la journée. Et si tu commençais par vingt minutes sans écran ?"
            hour >= 21 -> "La lumière des écrans retarde l'endormissement. Ce soir, laisse ton téléphone hors de la chambre."
            else -> listOf(
                "Une envie de scroller passe en moins de trois minutes. Laisse-la passer.",
                "Ton téléphone dans une autre pièce pendant que tu travailles : effet garanti.",
                "Coupe les notifications non essentielles : moins de sollicitations, moins d'ouvertures.",
                "Remplace le scroll par une micro-habitude : cinq pages d'un livre, un appel, quelques étirements."
            )[(today % 4).toInt()]
        }
    }
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 28.dp)) {
        Overline("Le mot du coach")
        Spacer(Modifier.height(8.dp))
        Text(msg, style = MaterialTheme.typography.headlineSmall)
    }
}
