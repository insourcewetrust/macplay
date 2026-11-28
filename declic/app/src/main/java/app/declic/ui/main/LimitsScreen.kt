package app.declic.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.InstalledApp
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.Utilities
import app.declic.data.fmtClock
import app.declic.data.fmtDuration
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.Schedule
import app.declic.model.WebCategory
import app.declic.model.WebLimit
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Group
import app.declic.ui.components.Hairline
import app.declic.ui.components.ListRow
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.Screen
import app.declic.ui.components.TextAction
import app.declic.ui.components.Toggle
import app.declic.ui.components.showResult
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun LimitsScreen(usage: DayUsage) {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val f = ProgramEngine.factor(s.program)
    var editApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var editWeb by remember { mutableStateOf<WebLimit?>(null) }
    var editSched by remember { mutableStateOf<Schedule?>(null) }
    var newSched by remember { mutableStateOf(false) }
    var strict by remember { mutableStateOf(false) }
    var essentials by remember { mutableStateOf(false) }
    var excludedOpen by remember { mutableStateOf(false) }

    Screen("Règles", subtitle = "Durcir est immédiat. Assouplir demande ${delayLabel(s.profile.pace.increaseDelayHours)} de réflexion.") {
        val strictOn = Policy.isStrict(s, now)
        Group {
            ListRow(
                title = if (strictOn) "Mode Béton actif" else "Mode Béton",
                subtitle = if (strictOn) "Encore ${fmtDuration(s.settings.strictUntil - now)}. Tes règles ne peuvent que se durcir."
                else "Plus aucun retour en arrière pendant une durée choisie",
                icon = if (strictOn) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                iconTint = if (strictOn) C.onAccent else C.ink,
                iconBg = if (strictOn) C.accent else C.surfaceAlt,
                trailingText = if (strictOn) "Prolonger" else "Activer",
                trailingColor = C.accent,
                onClick = { strict = true }
            )
        }

        if (s.pending.isNotEmpty()) {
            Group("En attente", footer = "Annuler un assouplissement est toujours possible.") {
                s.pending.sortedBy { it.applyAt }.forEachIndexed { i, c ->
                    if (i > 0) Hairline()
                    ListRow(
                        title = c.title,
                        subtitle = "S'appliquera dans ${fmtDuration(c.applyAt - now)}",
                        trailing = { TextAction("Annuler") { Policy.cancelPending(c.id) } }
                    )
                }
            }
        }

        val p = s.program
        if (p != null) {
            Group("Budget du jour", footer = "Il baisse à chaque semaine réussie, jusqu'à ${fmtMin(p.targetMinutes)}.") {
                ListRow(
                    title = "${fmtMin(ProgramEngine.budget(p))} par jour cette semaine",
                    icon = Icons.Rounded.Timer, iconTint = C.ink, iconBg = C.surfaceAlt
                )
                Hairline(66.dp)
                ListRow(
                    title = "Bloquer une fois le budget atteint",
                    subtitle = "Les apps qui distraient se ferment, les essentielles restent ouvertes",
                    trailing = { Toggle(s.settings.totalBudgetEnforced) { showResult(ctx, Policy.submitTotalBudget(it)) } }
                )
            }
        }

        Group("Apps limitées", action = "Ajouter", onAction = { picking = true }) {
            if (s.limits.isEmpty()) {
                ListRow("Ajouter une app", icon = Icons.Rounded.Add, onClick = { picking = true })
            }
            s.limits.sortedBy { it.label.lowercase() }.forEachIndexed { i, l ->
                if (i > 0) Hairline(70.dp)
                val d = l.currentDaily(f)
                val parts = buildList {
                    when (d) {
                        0 -> add("Bloquée")
                        null -> {}
                        else -> add("${fmtMin(d)} par jour")
                    }
                    l.currentOpens(f)?.let { add("$it ouvertures") }
                    if (l.intentionPause) add("pause")
                }
                ListRow(
                    title = l.label,
                    subtitle = parts.joinToString(", ") + if (l.finalDaily != null && l.finalDaily > 0 && d != null && d > l.finalDaily) ". Objectif ${fmtMin(l.finalDaily)}" else "",
                    leading = { AppIcon(l.pkg, l.label, 40.dp) },
                    trailingText = fmtMs(usage.appMs[l.pkg] ?: 0L),
                    chevron = true,
                    onClick = { editApp = l.pkg to l.label }
                )
            }
        }

        Group(
            "Sites web",
            footer = if (s.settings.vpnWanted) "Filtre web actif : blocage dans tous les navigateurs et toutes les apps."
            else "Active le filtre web dans Moi pour couper ces sites partout, même hors navigateur."
        ) {
            WebCategory.entries.forEachIndexed { i, c ->
                if (i > 0) Hairline(66.dp)
                val w = s.web.firstOrNull { it.category == c }
                val txt = when {
                    w == null || !w.enabled -> "Libre"
                    w.current(f) == 0 -> "Bloqué"
                    else -> "${fmtMin(w.current(f))} par jour"
                }
                ListRow(
                    title = c.label, icon = Ico.web(c), iconTint = C.ink, iconBg = C.surfaceAlt,
                    trailingText = txt, trailingColor = if (txt == "Bloqué") C.over else C.inkSoft,
                    chevron = true,
                    onClick = { editWeb = w ?: WebLimit(c, finalDaily = 30, enabled = false) }
                )
            }
        }

        Group("Plages sans écran", action = "Ajouter", onAction = { newSched = true }) {
            if (s.schedules.isEmpty()) ListRow("Ajouter une plage", icon = Icons.Rounded.Add, onClick = { newSched = true })
            s.schedules.forEachIndexed { i, sc ->
                if (i > 0) Hairline(66.dp)
                ListRow(
                    title = sc.name,
                    subtitle = "${fmtClock(sc.start)} à ${fmtClock(sc.end)}, ${daysLabel(sc.days)}",
                    icon = Ico.schedule(sc.emoji), iconTint = C.ink, iconBg = C.surfaceAlt,
                    trailing = { Toggle(sc.enabled) { showResult(ctx, Policy.submitSchedule(sc.copy(enabled = it))) } },
                    onClick = { editSched = sc }
                )
            }
        }

        Group("Exceptions") {
            ListRow(
                title = "Ne comptent pas",
                subtitle = if (s.settings.excluded.isEmpty()) "GPS, musique, appels... ni comptés, ni bloqués" else s.settings.excluded.take(4).joinToString(", ") { Services.usage.label(it) } + if (s.settings.excluded.size > 4) "..." else "",
                icon = Icons.Rounded.Navigation, iconTint = C.ink, iconBg = C.surfaceAlt,
                trailingText = "${s.settings.excluded.size}", chevron = true,
                onClick = { excludedOpen = true }
            )
            Hairline(66.dp)
            ListRow(
                title = "Toujours accessibles",
                subtitle = "Jamais bloquées, mais comptées dans ton temps",
                icon = Icons.Rounded.TaskAlt, iconTint = C.ink, iconBg = C.surfaceAlt,
                trailingText = "${s.settings.essentials.size}", chevron = true,
                onClick = { essentials = true }
            )
        }
    }

    editApp?.let { (pkg, label) -> AppLimitSheet(pkg, label) { editApp = null } }
    if (picking) AppPickerSheet(onPick = { picking = false; editApp = it.pkg to it.label }, onDismiss = { picking = false }, title = "Limiter une app")
    editWeb?.let { WebLimitSheet(it) { editWeb = null } }
    editSched?.let { ScheduleSheet(it) { editSched = null } }
    if (newSched) ScheduleSheet(null) { newSched = false }
    if (strict) StrictSheet { strict = false }
    if (essentials) EssentialsSheet { essentials = false }
    if (excludedOpen) ExcludedSheet { excludedOpen = false }
}

fun delayLabel(h: Int) = if (h >= 48) "${h / 24} jours" else "$h h"

fun daysLabel(days: List<Int>): String = when {
    days.size == 7 -> "tous les jours"
    days == listOf(1, 2, 3, 4, 5) -> "en semaine"
    days == listOf(6, 7) -> "le week-end"
    else -> days.joinToString(" ") { listOf("lun", "mar", "mer", "jeu", "ven", "sam", "dim")[it - 1] }
}

@Composable
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    return this.clickable(interactionSource = src, indication = null, onClick = onClick)
}

@Composable
private fun EssentialsSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    DSheet(onDismiss, "Toujours accessibles", "Jamais bloquées, même pendant une plage sans écran. Ajouter une app à risque passe par ton délai de réflexion.") {
        Group {
            s.settings.essentials.forEachIndexed { i, pkg ->
                if (i > 0) Hairline(70.dp)
                val label = Services.usage.label(pkg)
                ListRow(
                    title = label, leading = { AppIcon(pkg, label, 36.dp) },
                    trailing = { TextAction("Retirer", C.over) { showResult(ctx, Policy.submitRemoveEssential(pkg, label)) } }
                )
            }
            if (s.settings.essentials.isEmpty()) ListRow("Aucune app")
        }
        PrimaryButton("Ajouter une app") { adding = true }
    }
    if (adding) AppPickerSheet(
        onPick = { a -> adding = false; showResult(ctx, Policy.submitAddEssential(a.pkg, a.label)) },
        onDismiss = { adding = false }
    )
}

@Composable
private fun ExcludedSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val suggestions by produceState<List<InstalledApp>>(emptyList(), s.settings.excluded) {
        value = withContext(Dispatchers.IO) {
            Services.usage.launchableApps().filter { a ->
                a.pkg !in s.settings.excluded && s.limits.none { it.pkg == a.pkg } && Utilities.isUtility(a.pkg, a.category)
            }
        }
    }
    DSheet(onDismiss, "Ne comptent pas", "Ni comptées dans ton temps d'écran, ni bloquées. Exclure une app à risque passe par ton délai de réflexion.") {
        if (suggestions.isNotEmpty()) {
            Group("Suggestions") {
                suggestions.forEachIndexed { i, a ->
                    if (i > 0) Hairline(70.dp)
                    ListRow(
                        title = a.label, subtitle = Utilities.reason(a.pkg, a.category),
                        leading = { AppIcon(a.pkg, a.label, 36.dp) },
                        trailing = { TextAction("Exclure") { showResult(ctx, Policy.submitExclude(a.pkg, a.label)) } }
                    )
                }
            }
        }
        Group("Exclues") {
            if (s.settings.excluded.isEmpty()) ListRow("Aucune pour l'instant")
            s.settings.excluded.forEachIndexed { i, pkg ->
                if (i > 0) Hairline(70.dp)
                val label = Services.usage.label(pkg)
                ListRow(
                    title = label, leading = { AppIcon(pkg, label, 36.dp) },
                    trailing = { TextAction("Recompter", C.over) { showResult(ctx, Policy.submitInclude(pkg)) } }
                )
            }
        }
        PrimaryButton("Ajouter une autre app") { adding = true }
        Spacer(Modifier.height(4.dp))
    }
    if (adding) AppPickerSheet(
        onPick = { a -> adding = false; showResult(ctx, Policy.submitExclude(a.pkg, a.label)) },
        onDismiss = { adding = false }
    )
}

