package app.declic.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtDuration
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.AppState
import app.declic.model.WebCategory
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Bar
import app.declic.ui.components.DCard
import app.declic.ui.components.Pill
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.Ring
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.Stat
import app.declic.ui.components.openAccessibilitySettings
import app.declic.ui.components.permStatus
import app.declic.ui.components.rememberResumeTick
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC

@Composable
fun TodayScreen(usage: DayUsage, onOpenLimits: () -> Unit) {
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

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Day.long(today), style = Caption)
                Text(
                    "Salut${if (s.profile.firstName.isNotBlank()) " ${s.profile.firstName}" else ""} 👋",
                    style = MaterialTheme.typography.headlineSmall
                )
            }
            val streak = ProgramEngine.streak(s, today)
            Pill("🔥 $streak jour${if (streak > 1) "s" else ""}", DC.Amber)
        }

        if (!perms.accessibility) {
            Spacer(Modifier.height(16.dp))
            DCard(onClick = { openAccessibilitySettings(ctx) }, highlight = true) {
                Text("⚠️ Protection désactivée", fontWeight = FontWeight.Bold, color = DC.Coral)
                Text("Le service d'accessibilité de Déclic est coupé : aucune limite n'est appliquée. Touche ici pour le réactiver.", color = DC.TextDim)
            }
        }

        Spacer(Modifier.height(18.dp))
        DCard(highlight = true) {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                val prog = if (budget != null && budget > 0) usedMin / budget.toFloat() else 0f
                Ring(progress = prog, size = 230.dp) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Aujourd'hui", style = Caption)
                        Text(fmtMin(usedMin), fontSize = 40.sp, fontWeight = FontWeight.Black)
                        if (budget != null) Text("sur ${fmtMin(budget)}", color = DC.TextDim)
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            if (budget != null) {
                val left = budget - usedMin
                Text(
                    if (left >= 0) "Il te reste ${fmtMin(left)} de budget aujourd'hui" else "Budget dépassé de ${fmtMin(-left)}",
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    fontWeight = FontWeight.SemiBold,
                    color = if (left >= 0) DC.Mint else DC.Coral
                )
            }
            if (p != null) {
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Pill(
                        if (p.finished) "🏁 Mode maintien" else "Semaine ${p.stepIndex + 1} sur ${p.totalSteps}",
                        DC.Violet
                    )
                    Spacer(Modifier.width(8.dp))
                    Pill("-${ProgramEngine.reductionPct(p)} % vs départ", DC.Mint)
                    if (!p.calibrated) {
                        Spacer(Modifier.width(8.dp))
                        Pill("🔭 calibrage", DC.Amber)
                    }
                }
            }
        }

        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DCard(Modifier.weight(1f), padding = 14.dp) {
                Stat("${usage.opens.filterKeys { it !in s.settings.excluded }.values.sum()}", "ouvertures")
            }
            DCard(Modifier.weight(1f), padding = 14.dp) {
                Stat(fmtMin(ProgramEngine.reclaimedMinutes(s)), "regagnées", color = DC.Mint)
            }
            DCard(Modifier.weight(1f), padding = 14.dp) {
                Stat("${ProgramEngine.score(s, today)}", "score Déclic", color = DC.Violet)
            }
        }

        StatusBanner(s)

        CoachCard(s, usedMin, budget)

        val limited = s.limits
        if (limited.isNotEmpty()) {
            SectionTitle("Sous contrôle", Modifier.padding(top = 14.dp), action = "Gérer", onAction = onOpenLimits)
            Text("Astuce : ajoute le widget Déclic sur ton écran d'accueil pour voir quelles apps sont encore ouvrables avant de les lancer.", style = Caption)
            Spacer(Modifier.height(10.dp))
            val f = ProgramEngine.factor(p)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                limited.sortedByDescending { usage.appMs[it.pkg] ?: 0L }.forEach { l ->
                    val used = usage.appMs[l.pkg] ?: 0L
                    val daily = l.currentDaily(f)
                    val opensMax = l.currentOpens(f)
                    val opens = Store.opensToday(l.pkg)
                    DCard(padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(l.pkg, l.label, 40.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(l.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                                    val status = when {
                                        daily == 0 -> "⛔ bloquée"
                                        daily != null && used >= daily * 60_000L -> "terminé"
                                        daily != null -> "reste ${fmtMs(daily * 60_000L - used)}"
                                        else -> fmtMs(used)
                                    }
                                    Text(status, style = Caption, color = if (status.startsWith("reste")) DC.TextDim else DC.Coral)
                                }
                                Spacer(Modifier.height(6.dp))
                                if (daily != null && daily > 0) Bar(used / (daily * 60_000f))
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    buildString {
                                        append(fmtMs(used))
                                        if (daily != null && daily > 0) append(" / ${fmtMin(daily)}")
                                        if (opensMax != null) append("  ·  $opens/$opensMax ouvertures")
                                    },
                                    style = Caption
                                )
                            }
                        }
                    }
                }
            }
        }

        val webOn = s.web.filter { it.enabled }
        if (webOn.isNotEmpty()) {
            SectionTitle("Sur le web", Modifier.padding(top = 14.dp))
            DCard {
                val f = ProgramEngine.factor(p)
                webOn.forEachIndexed { i, w ->
                    val lim = w.current(f)
                    val used = s.today.webMs[w.category.name] ?: 0L
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(w.category.emoji, fontSize = 20.sp)
                        Spacer(Modifier.width(10.dp))
                        Text(w.category.label, modifier = Modifier.weight(1f))
                        Text(if (lim == 0) "bloqué" else "${fmtMs(used)} / ${fmtMin(lim)}", style = Caption)
                    }
                    if (lim > 0) {
                        Spacer(Modifier.height(6.dp))
                        Bar(used / (lim * 60_000f), height = 6.dp)
                    }
                    if (i < webOn.size - 1) Spacer(Modifier.height(12.dp))
                }
            }
        }

        SectionTitle("Actions", Modifier.padding(top = 14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DCard(Modifier.weight(1f), onClick = { showFocus = true }) {
                Text("🎧", fontSize = 26.sp)
                Spacer(Modifier.height(6.dp))
                Text("Session focus", fontWeight = FontWeight.Bold)
                Text("Tout ce qui distrait est coupé", style = Caption)
            }
            val done = s.checkins.any { it.epochDay == today }
            DCard(Modifier.weight(1f), onClick = { showCheckin = true }) {
                Text(if (done) "✅" else "📓", fontSize = 26.sp)
                Spacer(Modifier.height(6.dp))
                Text("Bilan du jour", fontWeight = FontWeight.Bold)
                Text(if (done) "Fait, bravo" else "30 secondes", style = Caption)
            }
        }
        Spacer(Modifier.height(28.dp))
    }

    if (showFocus) FocusSheet { showFocus = false }
    if (showCheckin) CheckInSheet { showCheckin = false }
}

@Composable
private fun StatusBanner(s: AppState) {
    val now = System.currentTimeMillis()
    val sched = Policy.activeSchedule(s, now)
    val items = buildList {
        if (now < s.focusUntil) add("🎧 Session focus jusqu'à ${Day.dateTime(s.focusUntil).substringAfter("à ")}")
        if (sched != null) add("${sched.emoji} ${sched.name} jusqu'à ${fmtClock(sched.end)}")
        if (Policy.isStrict(s, now)) add("🧱 Mode Béton encore ${fmtDuration(s.settings.strictUntil - now)}")
        if (s.pending.isNotEmpty()) add("⏳ ${s.pending.size} assouplissement${if (s.pending.size > 1) "s" else ""} en attente")
    }
    if (items.isEmpty()) return
    Spacer(Modifier.height(14.dp))
    DCard(padding = 14.dp) {
        items.forEach { Text(it, modifier = Modifier.padding(vertical = 3.dp), fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun CoachCard(s: AppState, usedMin: Int, budget: Int?) {
    val today = Day.today()
    val yesterday = s.history.firstOrNull { it.epochDay == today - 1 && !it.partial }
    val msg = remember(today, usedMin / 10, budget) {
        val hour = Day.hour()
        when {
            s.program?.calibrated == false -> "On observe encore ton usage pour caler ton plan au plus juste. Vis normalement, Déclic prend des notes."
            budget != null && usedMin > budget -> "Budget dépassé. Ce n'est pas grave, ce qui compte c'est la tendance. Pose le téléphone pour le reste de la soirée ?"
            budget != null && usedMin > budget * 0.8 -> "Tu approches de ton budget. Moment idéal pour une pause : un verre d'eau, quelques pas, un message à un proche."
            yesterday != null && yesterday.budget != null && yesterday.totalMinutes <= yesterday.budget -> "Hier : objectif tenu avec ${fmtMin(yesterday.totalMinutes)}. Continue sur cette lancée !"
            hour < 10 -> "Le matin donne le ton de la journée. Et si tu commençais par 20 minutes sans écran ?"
            hour >= 21 -> "Fin de journée : la lumière des écrans retarde l'endormissement. Range ton téléphone hors de la chambre ce soir."
            else -> listOf(
                "Chaque ouverture évitée renforce ton cerveau. Les envies passent en moins de 3 minutes.",
                "Mets ton téléphone dans une autre pièce pendant que tu travailles : effet garanti.",
                "Désactive les notifications non essentielles : moins de sollicitations, moins d'ouvertures.",
                "Remplace le scroll par une micro-habitude : 5 pages d'un livre, 10 pompes, 1 appel."
            )[(today % 4).toInt()]
        }
    }
    Spacer(Modifier.height(14.dp))
    DCard(padding = 16.dp) {
        Row {
            Box(
                Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .background(DC.Violet.copy(alpha = 0.2f))
                    .padding(8.dp)
            ) { Text("🧭", fontSize = 18.sp) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Ton coach", style = Caption)
                Text(msg, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}
