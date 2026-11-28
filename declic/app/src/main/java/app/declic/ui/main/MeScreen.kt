package app.declic.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Policy
import app.declic.ui.components.Chips
import app.declic.ui.components.DCard
import app.declic.ui.components.GhostButton
import app.declic.ui.components.ProtectionPanel
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.showResult
import app.declic.ui.onboarding.TimeStepper
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC

@Composable
fun MeScreen() {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    var askStop by remember { mutableStateOf(false) }
    val p = s.profile

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text(if (p.firstName.isNotBlank()) p.firstName else "Moi", style = MaterialTheme.typography.headlineMedium)
        if (s.settings.committedAt > 0) Text("Engagé depuis le ${Day.short(Day.of(s.settings.committedAt))}", style = Caption)
        Spacer(Modifier.height(16.dp))

        DCard {
            Text("Mes objectifs", style = Caption)
            Spacer(Modifier.height(6.dp))
            Chips(p.goals.map { "${it.emoji} ${it.label}" })
            Spacer(Modifier.height(12.dp))
            Row {
                Column(Modifier.weight(1f)) {
                    Text("Objectif final", style = Caption)
                    Text(fmtMin(s.program?.targetMinutes ?: p.targetMinutes) + " / jour", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
                Column(Modifier.weight(1f)) {
                    Text("Rythme", style = Caption)
                    Text("${p.pace.emoji} ${p.pace.label}", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                }
            }
        }

        SectionTitle("🛡️ Protections", Modifier.padding(top = 14.dp))
        ProtectionPanel()

        SectionTitle("🔔 Rendez-vous du coach", Modifier.padding(top = 14.dp))
        TimeStepper("☀️ Bilan du matin", s.settings.morningHour * 60) { m ->
            Store.update { it.copy(settings = it.settings.copy(morningHour = (m / 60).coerceIn(5, 11))) }
        }
        Spacer(Modifier.height(10.dp))
        TimeStepper("🌙 Bilan du soir", s.settings.eveningHour * 60) { m ->
            Store.update { it.copy(settings = it.settings.copy(eveningHour = (m / 60).coerceIn(17, 23))) }
        }

        SectionTitle("🤝 Ce que Déclic ne peut pas faire", Modifier.padding(top = 14.dp))
        DCard {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Honest("Le mode sans échec d'Android et un ordinateur avec ADB peuvent toujours contourner Déclic. Le but n'est pas d'être une prison, c'est de rendre la rechute assez pénible pour que tu n'y ailles pas.")
                Honest("Le filtre web bloque des domaines entiers, pas des pages précises (pas de « YouTube oui, Shorts non »).")
                Honest("Si un navigateur utilise un DNS chiffré personnalisé, seul le blocage par barre d'adresse fonctionne pour lui.")
                Honest("Android n'accepte qu'un VPN à la fois. Avec NordVPN ou autre, Déclic passe en mode compatible : blocage par barre d'adresse dans les navigateurs surveillés, autres navigateurs fermés, filtre réactivé quand ton VPN se coupe.")
                Honest("Android ne garde qu'environ une semaine d'historique détaillé : Déclic construit le reste lui-même, jour après jour.")
            }
        }

        SectionTitle("🔧 Diagnostic", Modifier.padding(top = 14.dp))
        DCard {
            Text("Gardien : " + if (app.declic.service.GuardService.running) "actif ✅" else "inactif ⚠️", style = MaterialTheme.typography.bodySmall)
            Text("Filtre web : " + if (app.declic.service.DnsVpnService.running) "actif ✅" else "coupé", style = MaterialTheme.typography.bodySmall)
            Text("Dernier site lu : ${app.declic.service.GuardService.lastSeen}", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
            Text("Si un site bloqué s'affiche sans message, envoie une capture de cette carte.", style = Caption)
        }

        SectionTitle("⚙️ Programme", Modifier.padding(top = 14.dp))
        GhostButton("Arrêter le programme") { askStop = true }
        Spacer(Modifier.height(8.dp))
        Text("Déclic 0.1.0  ·  100 % local, aucune donnée ne quitte ton téléphone.", style = Caption)
        Spacer(Modifier.height(28.dp))
    }

    if (askStop) {
        AlertDialog(
            onDismissRequest = { askStop = false },
            containerColor = DC.Surface,
            title = { Text("Arrêter le programme ?") },
            text = { Text("Tes paliers et ton budget quotidien disparaîtront après ton délai de réflexion. Tes limites d'apps restent en place.", color = DC.TextDim) },
            confirmButton = {
                TextButton(onClick = { showResult(ctx, Policy.submitStopProgram()); askStop = false }) {
                    Text("Demander l'arrêt", color = DC.Coral)
                }
            },
            dismissButton = { TextButton(onClick = { askStop = false }) { Text("Je continue 💪", color = DC.Mint, fontWeight = FontWeight.Bold) } }
        )
    }
}

@Composable
private fun Honest(t: String) {
    Row(verticalAlignment = Alignment.Top) {
        Text("•", color = DC.TextDim)
        Spacer(Modifier.width(8.dp))
        Text(t, color = DC.TextDim, style = MaterialTheme.typography.bodySmall)
    }
}
