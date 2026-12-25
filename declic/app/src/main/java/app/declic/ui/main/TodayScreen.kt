@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package app.declic.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.AppState
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.Gutter
import app.declic.ui.components.IconAction
import app.declic.ui.components.ListRow
import app.declic.ui.components.Meter
import app.declic.ui.components.Notice
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.Screen
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.SelectChip
import app.declic.ui.components.rememberPermActions
import app.declic.ui.theme.C

/** L'écran d'accueil répond à deux questions : combien de temps il reste, et qu'est-ce qui est encore ouvert. */
@Composable
fun TodayScreen(usage: DayUsage, onOpenRules: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val perms = rememberPermActions()
    val today = Day.today()
    val now = System.currentTimeMillis()
    var focus by remember { mutableStateOf(false) }

    Screen(
        title = "Aujourd'hui",
        trailing = { IconAction(Icons.Rounded.Settings, "Réglages") { nav.push(Route.Settings) } }
    ) {
        if (!perms.status.required) {
            Notice(
                if (!perms.status.accessibility) "Aucune limite n'est appliquée en ce moment." else "Déclic ne peut plus mesurer ton temps d'écran.",
                title = "La protection est coupée", tone = C.over, bg = C.overSoft, action = "Réactiver",
                onClick = { nav.push(Route.Protection) }
            )
            Spacer(Modifier.height(16.dp))
        }

        Remaining(s, usage) { nav.push(Route.Day()) }
        Spacer(Modifier.height(24.dp))

        val live = liveRows(s, now)
        if (live.isNotEmpty()) Group("En ce moment") {
            live.forEachIndexed { i, (icon, title, sub) ->
                if (i > 0) Gap()
                ListRow(title, sub, icon = icon)
            }
        }
        if (now >= s.focusUntil) {
            SecondaryButton("Me concentrer", icon = Icons.Rounded.CenterFocusStrong) { focus = true }
            Spacer(Modifier.height(20.dp))
        }

        if (Day.hour() >= s.settings.eveningHour && s.checkins.none { it.epochDay == today }) Group {
            ListRow("Comment s'est passée ta journée ?", "Ton bilan en 20 secondes", icon = Icons.Rounded.BookmarkBorder) { nav.push(Route.CheckIn) }
        }

        // Apps et sites limités, rangés par la seule chose qui compte : ouvert ou fermé.
        val rows = s.limits.sortedByDescending { usage.appMs[it.pkg] ?: 0L }.map { l ->
            val st = appStatus(s, l, usage)
            st.blocked to @Composable { AppStatusRow(l, st) { nav.push(Route.App(l.pkg)) } }
        } + s.web.filter { it.enabled && it.finalDaily > 0 }.map { w ->
            val st = siteStatus(s, w)
            st.blocked to @Composable { SiteStatusRow(w, st) { nav.push(Route.EditSite(w.category)) } }
        }
        val open = rows.filter { !it.first }
        val closed = rows.filter { it.first }
        if (open.isNotEmpty()) Group("Tu peux ouvrir") { StatusRows(open.map { it.second }) }
        if (closed.isNotEmpty()) Group("Fermé, de retour") { StatusRows(closed.map { it.second }) }
        if (rows.isEmpty()) Group("Tes apps") {
            ListRow("Limiter une première app", "Choisis celle qui te prend le plus de temps", icon = Icons.Rounded.LockOpen, onClick = onOpenRules)
        }
    }
    if (focus) FocusSheet { focus = false }
}

@Composable
private fun ColumnScope.StatusRows(rows: List<@Composable () -> Unit>) {
    rows.forEachIndexed { i, r ->
        if (i > 0) Gap()
        r()
    }
}

/** Le seul grand chiffre de l'accueil. */
@Composable
private fun Remaining(s: AppState, usage: DayUsage, onClick: () -> Unit) {
    val used = (usage.totalMs / 60_000L).toInt()
    val p = s.program
    val budget = p?.let { ProgramEngine.budget(it) }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).clickable(onClickLabel = "Voir le détail de la journée", onClick = onClick).padding(horizontal = 4.dp, vertical = 8.dp)) {
        val left = budget?.minus(used)
        Text(
            when { left == null -> "Temps d'écran"; left >= 0 -> "Il te reste"; else -> "Budget dépassé de" },
            style = MaterialTheme.typography.bodyLarge, color = C.inkSoft
        )
        Text(
            fmtMin(if (left == null) used else kotlin.math.abs(left)),
            style = MaterialTheme.typography.displayLarge, color = if (left != null && left < 0) C.over else C.ink, maxLines = 1
        )
        if (budget != null) {
            Spacer(Modifier.height(14.dp))
            Meter(used / budget.coerceAtLeast(1).toFloat(), height = 14.dp)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (budget != null) "${fmtMin(used)} sur ${fmtMin(budget)}" else "Voir le détail",
                style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, modifier = Modifier.weight(1f)
            )
            Icon(Icons.Rounded.ChevronRight, null, tint = C.inkSoft, modifier = Modifier.size(20.dp))
        }
        if (p != null && !p.calibrated) {
            Text("On observe tes 3 premiers jours, ton budget sera ajusté ensuite.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private fun liveRows(s: AppState, now: Long) = buildList {
    if (now < s.focusUntil) add(Triple(Icons.Rounded.CenterFocusStrong, "Concentration", untilText(s.focusUntil, now).replaceFirstChar { it.uppercase() }))
    Policy.activeSchedule(s, now)?.let { sc ->
        val end = Policy.blockedUntil(s, app.declic.logic.BlockReason.SCHEDULE, now)
        add(Triple(Icons.Rounded.Bedtime, sc.name, "Les apps qui distraient sont fermées" + (end?.let { " ${untilText(it, now)}" } ?: "")))
    }
    val pass = s.passPkg
    if (pass != null && now < s.passUntil) add(Triple(Icons.Rounded.LockOpen, "Pass pour ${Services.usage.label(pass)}", untilText(s.passUntil, now).replaceFirstChar { it.uppercase() }))
}

/** Petit panneau pour un choix unique et court. Tout le reste s'ouvre en pleine page. */
@Composable
fun ShortSheet(title: String, text: String, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.surface, contentColor = C.ink
    ) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Gutter).navigationBarsPadding().padding(bottom = 16.dp)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(text, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            Spacer(Modifier.height(20.dp))
            content()
        }
    }
}

@Composable
fun FocusSheet(onDismiss: () -> Unit) {
    ShortSheet("Me concentrer", "Tout ce qui distrait se ferme jusqu'à la fin. Appels et SMS passent toujours.", onDismiss) { FocusContent(onDismiss) }
}

@Composable
fun ColumnScope.FocusContent(onDismiss: () -> Unit) {
    var minutes by remember { mutableIntStateOf(25) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(25, 50, 90, 120, 240).forEach { m -> SelectChip(fmtMin(m), minutes == m) { minutes = m } }
    }
    Spacer(Modifier.height(24.dp))
    PrimaryButton("Démarrer ${fmtMin(minutes)}") { Policy.startFocus(minutes); onDismiss() }
    Spacer(Modifier.height(8.dp))
    Text("Une fois lancée, la session va au bout.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.align(Alignment.CenterHorizontally))
}

/** Statut des 7 jours de l'étape en cours. */
fun weekDots(s: AppState, today: Long): List<Pair<String, app.declic.ui.components.DotState>> {
    val p = s.program ?: return emptyList()
    val byDay = s.history.associateBy { it.epochDay }
    val b = ProgramEngine.budget(p)
    return (0 until 7).map { i ->
        val d = p.stepStartEpochDay + i
        val r = byDay[d]
        Day.dow(d).replaceFirstChar { it.uppercase() } to when {
            d == today -> app.declic.ui.components.DotState.TODAY
            d > today -> app.declic.ui.components.DotState.FUTURE
            r == null || r.partial -> app.declic.ui.components.DotState.NONE
            r.totalMinutes <= (r.budget ?: b) -> app.declic.ui.components.DotState.DONE
            else -> app.declic.ui.components.DotState.MISSED
        }
    }
}
