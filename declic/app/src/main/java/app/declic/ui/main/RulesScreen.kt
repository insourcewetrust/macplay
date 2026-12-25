package app.declic.ui.main

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtDuration
import app.declic.data.fmtMin
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.Screen
import app.declic.ui.components.TextAction
import app.declic.ui.components.Toggle
import app.declic.ui.components.showResult
import app.declic.ui.theme.Ico

/** Toutes les règles, une ligne chacune. Toucher une ligne ouvre sa page. */
@Composable
fun RulesScreen() {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val now = System.currentTimeMillis()
    val f = ProgramEngine.factor(s.program)
    val strict = Policy.isStrict(s, now)

    Screen("Règles") {
        if (s.pending.isNotEmpty()) Group("En attente") {
            s.pending.sortedBy { it.applyAt }.forEachIndexed { i, c ->
                if (i > 0) Gap()
                ListRow(c.title, "Dans ${fmtDuration(Policy.effectiveAt(s, c) - now)}", trailing = { TextAction("Annuler") { Policy.cancelPending(c.id) } })
            }
        }

        Group("Apps", action = "Ajouter", onAction = { nav.push(Route.PickApp) }) {
            if (s.limits.isEmpty()) ListRow("Limiter une app", icon = Icons.Rounded.Add) { nav.push(Route.PickApp) }
            s.limits.sortedBy { it.label.lowercase() }.forEachIndexed { i, l ->
                if (i > 0) Gap()
                ListRow(l.label, leading = { AppIcon(l.pkg, l.label, 36.dp) }, value = limitLabel(s, l)) { nav.push(Route.App(l.pkg)) }
            }
        }

        val web = s.web.filter { it.enabled }
        Group("Sites web", action = "Ajouter", onAction = { nav.push(Route.PickSite) }) {
            if (web.isEmpty()) ListRow("Limiter des sites", icon = Icons.Rounded.Add) { nav.push(Route.PickSite) }
            web.forEachIndexed { i, w ->
                if (i > 0) Gap()
                val m = w.current(f)
                ListRow(w.category.label, leading = { IconTile(Ico.web(w.category), size = 36.dp) }, value = if (m == 0) "Bloqués" else "${fmtMin(m)} / jour") {
                    nav.push(Route.EditSite(w.category))
                }
            }
        }

        Group("Horaires sans écran", action = "Ajouter", onAction = { nav.push(Route.EditSchedule(null)) }) {
            if (s.schedules.isEmpty()) ListRow("Protéger un moment", "La nuit, les repas, le réveil...", icon = Icons.Rounded.Add) { nav.push(Route.EditSchedule(null)) }
            s.schedules.forEachIndexed { i, sc ->
                if (i > 0) Gap()
                ListRow(
                    sc.name, "${fmtClock(sc.start)} à ${fmtClock(sc.end)}" + if (sc.days.size < 7) ", ${daysLabel(sc.days)}" else "",
                    leading = { IconTile(Ico.schedule(sc.emoji), size = 36.dp) },
                    trailing = { Toggle(sc.enabled) { showResult(Policy.submitSchedule(sc.copy(enabled = it)), if (it) "Activé" else "Désactivé") } }
                ) { nav.push(Route.EditSchedule(sc.id)) }
            }
        }

        val free = (s.settings.excluded + s.settings.essentials).distinct().size
        Group("Général", footer = "Durcir une règle est immédiat. L'assouplir prend ${delayLabel(s.profile.pace.increaseDelayHours)}.") {
            s.program?.let { p ->
                ListRow("Budget total", icon = Icons.Rounded.Timer, value = "${fmtMin(ProgramEngine.budget(p))} / jour") { nav.push(Route.Budget) }
                Gap()
            }
            ListRow("Apps toujours libres", icon = Icons.Rounded.AllInclusive, value = "$free") { nav.push(Route.FreeApps) }
            Gap()
            ListRow("Mode Béton", icon = Icons.Rounded.Lock, value = if (strict) "Encore ${fmtDuration(s.settings.strictUntil - now)}" else "Inactif") { nav.push(Route.Strict) }
        }
    }
}
