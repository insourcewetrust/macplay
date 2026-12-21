package app.declic.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.WbSunny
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Policy
import app.declic.service.DnsVpnService
import app.declic.service.GuardService
import app.declic.ui.components.Card
import app.declic.ui.components.Group
import app.declic.ui.components.Hairline
import app.declic.ui.components.ListRow
import app.declic.ui.components.Overline
import app.declic.ui.components.ProtectionPanel
import app.declic.ui.components.Screen
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.Tags
import app.declic.ui.components.showResult
import app.declic.ui.onboarding.TimeRow
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico

@Composable
fun MeScreen() {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    var askStop by remember { mutableStateOf(false) }
    val p = s.profile

    Screen(
        title = p.firstName.ifBlank { "Moi" },
        subtitle = if (s.settings.committedAt > 0) "Engagé depuis le ${Day.short(Day.of(s.settings.committedAt))}" else null
    ) {
        Card {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(CircleShape).background(C.accentSoft), contentAlignment = Alignment.Center) {
                    Text(p.firstName.take(1).uppercase().ifBlank { "D" }, style = MaterialTheme.typography.headlineSmall, color = C.accent)
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Overline("Objectif final")
                    Text("${fmtMin(s.program?.targetMinutes ?: p.targetMinutes)} par jour", style = MaterialTheme.typography.headlineSmall)
                    Text("Rythme ${p.pace.label.lowercase()}", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
                }
            }
            if (p.goals.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                Tags(p.goals.map { it.label })
            }
        }
        Spacer(Modifier.height(28.dp))

        Overline("Protections", Modifier.padding(start = 4.dp, bottom = 10.dp))
        ProtectionPanel()

        Group("Rendez-vous du coach") {
            TimeRow("Bilan du matin", s.settings.morningHour * 60, step = 60) { m ->
                Store.update { it.copy(settings = it.settings.copy(morningHour = (m / 60).coerceIn(5, 11))) }
            }
            Hairline()
            TimeRow("Bilan du soir", s.settings.eveningHour * 60, step = 60) { m ->
                Store.update { it.copy(settings = it.settings.copy(eveningHour = (m / 60).coerceIn(17, 23))) }
            }
        }

        Group("Diagnostic", footer = "Un site bloqué s'affiche sans message ? Envoie une capture de cette carte.") {
            ListRow("Gardien", trailingText = if (GuardService.running) "Actif" else "Inactif", trailingColor = if (GuardService.running) C.accent else C.over)
            Hairline()
            ListRow("Filtre web", trailingText = if (DnsVpnService.running) "Actif" else "Coupé", trailingColor = if (DnsVpnService.running) C.accent else C.inkSoft)
            Hairline()
            ListRow("Dernier site lu", subtitle = GuardService.lastSeen)
        }

        Group("Ce que Déclic ne peut pas faire") {
            listOf(
                "Le mode sans échec d'Android ou un ordinateur avec ADB peuvent toujours contourner Déclic. Le but est de rendre la rechute assez pénible pour que tu n'y ailles pas.",
                "Le filtre web bloque des domaines entiers, pas des pages précises.",
                "Android n'accepte qu'un VPN à la fois. Avec NordVPN ou un autre, Déclic passe en mode compatible : blocage par barre d'adresse et navigateurs non surveillés fermés.",
                "Android ne garde qu'environ une semaine d'historique détaillé. Déclic construit le reste lui-même."
            ).forEachIndexed { i, t ->
                if (i > 0) Hairline()
                Text(t, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }

        SecondaryButton("Arrêter le programme") { askStop = true }
        Spacer(Modifier.height(16.dp))
        Text("Déclic  ·  100 % local, rien ne quitte ton téléphone.", style = MaterialTheme.typography.bodySmall, color = C.inkFaint, modifier = Modifier.padding(start = 4.dp))
    }

    if (askStop) {
        Confirm(
            "Arrêter le programme ?",
            "Tes paliers et ton budget quotidien disparaîtront après ton délai de réflexion. Tes limites d'apps restent en place.",
            "Demander l'arrêt",
            onOk = { showResult(ctx, Policy.submitStopProgram()); askStop = false },
            onDismiss = { askStop = false }
        )
    }
}

