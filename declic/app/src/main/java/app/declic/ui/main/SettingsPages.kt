package app.declic.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.declic.data.InstalledApp
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.Utilities
import app.declic.data.fmtDuration
import app.declic.data.fmtMin
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.AppCategory
import app.declic.service.DnsVpnService
import app.declic.service.GuardService
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.HoldButton
import app.declic.ui.components.ListRow
import app.declic.ui.components.OptionRow
import app.declic.ui.components.Page
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.ProtectionPanel
import app.declic.ui.components.Segmented
import app.declic.ui.components.SwitchRow
import app.declic.ui.components.TextAction
import app.declic.ui.components.TimeRow
import app.declic.ui.components.rememberPermActions
import app.declic.ui.components.showResult
import app.declic.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun SettingsPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val nav = LocalNav.current
    val perms = rememberPermActions().status
    var askStop by remember { mutableStateOf(false) }
    Page("Réglages", onBack) {
        Group {
            ListRow(
                "Protection",
                when {
                    !perms.required -> "Coupée, à réactiver"
                    perms.optionalMissing == 0 -> "Complète"
                    else -> "Active, ${plural(perms.optionalMissing, "option")} à ajouter"
                },
                icon = Icons.Rounded.Shield
            ) { nav.push(Route.Protection) }
            Gap()
            ListRow("Aide et limites connues", icon = Icons.Rounded.HelpOutline) { nav.push(Route.Help) }
        }
        Group("Mes bilans") {
            TimeRow("Matin", s.settings.morningHour * 60, step = 60) { m ->
                Store.update { it.copy(settings = it.settings.copy(morningHour = (m / 60).coerceIn(5, 11))) }
            }
            Gap()
            TimeRow("Soir", s.settings.eveningHour * 60, step = 60) { m ->
                Store.update { it.copy(settings = it.settings.copy(eveningHour = (m / 60).coerceIn(17, 23))) }
            }
        }
        s.program?.let { p ->
            Group("Mon programme") {
                ListRow("Objectif", "Rythme ${s.profile.pace.label.lowercase()}", icon = Icons.Rounded.Flag, value = "${fmtMin(p.targetMinutes)} / jour")
            }
            TextAction("Arrêter le programme", color = C.over, modifier = Modifier.align(Alignment.CenterHorizontally)) { askStop = true }
        }
        Spacer(Modifier.height(12.dp))
        Text("Aucun compte. Rien ne quitte ton téléphone.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.align(Alignment.CenterHorizontally))
    }
    if (askStop) Confirm(
        "Arrêter le programme ?",
        "Dans ${delayLabel(s.profile.pace.increaseDelayHours)}, ton budget du jour disparaît. Tes limites d'apps restent où elles en sont.",
        "Arrêter", onOk = { showResult(Policy.submitStopProgram()); askStop = false }, onDismiss = { askStop = false }
    )
}

@Composable
fun ProtectionPage(onBack: () -> Unit) = Page("Protection", onBack, subtitle = "Ce qui permet à tes limites de tenir.") { ProtectionPanel() }

@Composable
fun HelpPage(onBack: () -> Unit) = Page("Aide", onBack) {
    Group("Bon à savoir") {
        listOf(
            "Le widget" to "Ajoute le widget Déclic à ton écran d'accueil pour voir ce qui est ouvert avant de lancer une app.",
            "Avec NordVPN ou un autre VPN" to "Android n'en accepte qu'un à la fois. Déclic surveille alors l'adresse affichée par tes navigateurs, et ferme ceux qu'il ne sait pas lire.",
            "Les sites" to "Le filtre bloque des sites entiers, pas des pages précises.",
            "Ce qui peut contourner Déclic" to "Le mode sans échec d'Android, ou un ordinateur branché au téléphone. Le but est de rendre la rechute assez pénible pour ne pas y aller."
        ).forEachIndexed { i, (t, d) ->
            if (i > 0) Gap()
            ListRow(t, d)
        }
    }
    Group("Diagnostic", footer = "Un blocage te paraît faux ? Envoie une capture de cette page.") {
        ListRow("Surveillance des apps", value = if (GuardService.running) "Active" else "Inactive", valueColor = if (GuardService.running) C.accent else C.over)
        Gap()
        ListRow("Filtre web", value = if (DnsVpnService.running) "Actif" else "Inactif", valueColor = if (DnsVpnService.running) C.accent else C.inkSoft)
        Gap()
        ListRow("Dernier site lu", GuardService.lastSeen)
    }
}

/** Le budget total du jour : à quoi il sert, et ce qui se passe quand il est atteint. */
@Composable
fun BudgetPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val p = s.program ?: return Page("Budget total", onBack) { Text("Aucun programme en cours.", color = C.inkSoft) }
    Page("Budget total", onBack, subtitle = "Le temps d'écran que tu t'autorises par jour, toutes apps confondues.") {
        Text(fmtMin(ProgramEngine.budget(p)), style = MaterialTheme.typography.displayMedium)
        Text(
            if (p.finished) "par jour. Tu as atteint ton objectif." else "par jour cette semaine. Il baisse à chaque semaine réussie, jusqu'à ${fmtMin(p.targetMinutes)}.",
            style = MaterialTheme.typography.bodyLarge, color = C.inkSoft
        )
        Spacer(Modifier.height(24.dp))
        Group {
            SwitchRow("Fermer les apps une fois atteint", "Seulement celles qui distraient. Appels, messages et outils restent ouverts.", s.settings.totalBudgetEnforced) {
                showResult(Policy.submitTotalBudget(it))
            }
        }
    }
}

@Composable
fun StrictPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    val left = s.settings.strictUntil - System.currentTimeMillis()
    var days by remember { mutableIntStateOf(0) }
    Page(
        "Mode Béton", onBack,
        subtitle = if (left > 0) "Actif encore ${fmtDuration(left)}. Tu peux seulement le prolonger." else "Pour les moments où tu ne te fais pas confiance.",
        bottom = {
            if (days == 0) PrimaryButton("Choisis une durée", enabled = false) {}
            else HoldButton("Maintiens pour verrouiller") { Policy.startStrict(days); onBack() }
        }
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1 to "24 heures", 3 to "3 jours", 7 to "7 jours", 30 to "30 jours", 90 to "90 jours").filter { it.first * 86_400_000L > left }.forEach { (d, l) ->
                OptionRow(l, selected = days == d, multi = false) { days = d }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Jusqu'à la fin : aucune règle ne s'assouplit, pas de pass d'urgence, et Déclic ne peut être ni désactivé ni désinstallé depuis les réglages. Aucun retour en arrière.",
            style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp)
        )
    }
}

/** Les apps que Déclic ne bloque jamais : non comptées (outils) ou comptées (essentielles). */
@Composable
fun FreeAppsPage(onBack: () -> Unit) {
    val s by Store.state.collectAsState()
    var tab by rememberSaveable { mutableIntStateOf(0) }
    var adding by remember { mutableStateOf(false) }
    val excluded = s.settings.excluded
    if (adding) {
        androidx.activity.compose.BackHandler { adding = false }
        return PickAppPage(if (tab == 0) "Ne plus compter..." else "Laisser ouverte...", { adding = false }, exclude = (if (tab == 0) excluded else s.settings.essentials).toSet()) { a ->
            adding = false
            showResult(if (tab == 0) Policy.submitExclude(a.pkg, a.label) else Policy.submitAddEssential(a.pkg, a.label), "${a.label} ajoutée")
        }
    }
    val suggestions by produceState<List<InstalledApp>>(emptyList(), excluded) {
        value = withContext(Dispatchers.IO) {
            Services.usage.launchableApps().filter { a ->
                a.pkg !in excluded && (
                    (s.limits.none { it.pkg == a.pkg } && Utilities.isUtility(a.pkg, a.category)) ||
                        (a.category == AppCategory.MESSAGERIE && AppCategory.MESSAGERIE !in s.profile.sinks))
            }
        }
    }
    Page("Apps toujours libres", onBack, bottom = { PrimaryButton("Ajouter une app") { adding = true } }) {
        Segmented(listOf("Non comptées", "Comptées"), tab) { tab = it }
        Spacer(Modifier.height(12.dp))
        Text(
            if (tab == 0) "Jamais fermées, et leur temps ne compte pas : GPS, musique, messages..."
            else "Jamais fermées, même la nuit ou en concentration, mais leur temps compte.",
            style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp)
        )
        Spacer(Modifier.height(20.dp))
        val list = if (tab == 0) excluded else s.settings.essentials
        Group {
            if (list.isEmpty()) ListRow("Aucune app pour l'instant")
            list.forEachIndexed { i, pkg ->
                if (i > 0) Gap()
                val label = Services.usage.label(pkg)
                ListRow(label, leading = { AppIcon(pkg, label) }, trailing = {
                    TextAction("Retirer", color = C.inkSoft) {
                        showResult(if (tab == 0) Policy.submitInclude(pkg) else Policy.submitRemoveEssential(pkg, label), "$label retirée")
                    }
                })
            }
        }
        if (tab == 0 && suggestions.isNotEmpty()) Group("Suggestions") {
            suggestions.take(8).forEachIndexed { i, a ->
                if (i > 0) Gap()
                ListRow(a.label, leading = { AppIcon(a.pkg, a.label) }, trailing = {
                    TextAction("Ajouter") { showResult(Policy.submitExclude(a.pkg, a.label), "${a.label} ajoutée") }
                })
            }
        }
    }
}
