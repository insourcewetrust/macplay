@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.block

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.declic.data.Store
import app.declic.data.deLabel
import app.declic.data.fmtMs
import app.declic.logic.BlockReason
import app.declic.logic.Policy
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Breathing
import app.declic.ui.components.Gutter
import app.declic.ui.components.HoldButton
import app.declic.ui.components.IconTile
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.SelectChip
import app.declic.ui.components.TextAction
import app.declic.ui.main.ShortSheet
import app.declic.ui.main.backAt
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlinx.coroutines.delay

private val INSTEAD = listOf(
    "marcher dix minutes", "boire un grand verre d'eau", "appeler un proche", "lire cinq pages", "t'étirer un peu", "écouter un album en entier"
)

private fun headline(reason: BlockReason): String = when (reason) {
    BlockReason.DAILY, BlockReason.OPENS, BlockReason.BUDGET -> "C'est fini pour aujourd'hui"
    BlockReason.WEEKLY -> "C'est fini pour cette semaine"
    BlockReason.MONTHLY -> "C'est fini pour ce mois-ci"
    BlockReason.SCHEDULE -> "Moment sans écran"
    BlockReason.FOCUS -> "Tu te concentres"
    BlockReason.BLOCKED_APP -> "Cette app est bloquée"
    BlockReason.WEB -> "Ce site est fermé"
    BlockReason.PROTECTION -> "Cette page reste fermée"
}

/**
 * L'écran de blocage dit trois choses : quoi, pourquoi, et quand ça rouvre.
 * La sortie est active tout de suite, et toujours visible en bas.
 */
@Composable
fun BlockScreen(
    reason: BlockReason, detail: String, label: String, pkg: String, web: Boolean,
    onHome: () -> Unit, onOtherPage: () -> Unit, onPassUsed: () -> Unit
) {
    val s = Store.value
    var pass by remember { mutableStateOf(false) }
    val instead = remember { INSTEAD.random() }
    val parts = detail.split("\n\n", limit = 2)
    val host = if (web && parts.size == 2) parts[0].trim().ifEmpty { null } else null
    val body = (if (web && parts.size == 2) parts[1] else detail).trim()
    val showApp = pkg.isNotBlank() && !web && reason != BlockReason.PROTECTION
    val until = remember { Policy.blockedUntil(s, reason) }

    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = Gutter)) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Box {
                if (showApp) {
                    AppIcon(pkg, label, 88.dp)
                    Box(Modifier.offset(64.dp, 64.dp).size(36.dp).clip(CircleShape).background(C.ink), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Lock, null, tint = C.bg, modifier = Modifier.size(18.dp))
                    }
                } else IconTile(Ico.reason(reason), size = 88.dp)
            }
            Spacer(Modifier.height(32.dp))
            Text(host ?: label.takeIf { showApp } ?: "", style = MaterialTheme.typography.titleMedium, color = C.inkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(6.dp))
            Text(headline(reason), style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft, textAlign = TextAlign.Center)
            if (until != null) {
                Spacer(Modifier.height(20.dp))
                Box(Modifier.clip(CircleShape).background(C.surfaceAlt).padding(horizontal = 18.dp, vertical = 10.dp)) {
                    Text("De retour ${backAt(until)}", style = MaterialTheme.typography.titleSmall)
                }
            }
        }
        if (reason != BlockReason.PROTECTION) {
            Text("Et si tu en profitais pour $instead ?", style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
        }
        if (web && pkg.isNotBlank()) {
            PrimaryButton("Aller sur une autre page", onClick = onOtherPage)
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Quitter le navigateur", onClick = onHome)
        } else {
            PrimaryButton("Retour à l'accueil", onClick = onHome)
            if (pkg.isNotBlank() && reason != BlockReason.PROTECTION && reason != BlockReason.BLOCKED_APP && reason != BlockReason.WEB) {
                val refusal = Policy.passRefusal(s, reason)
                if (refusal == null) TextAction("J'en ai vraiment besoin", color = C.inkSoft, modifier = Modifier.align(Alignment.CenterHorizontally)) { pass = true }
                else Text(refusal, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 14.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
    if (pass) {
        val n = Policy.passesLeft(s)
        ShortSheet("Pass d'urgence", "Pour une vraie tâche. Il t'en reste $n cette semaine.", { pass = false }) { PassContent(pkg, label, onPassUsed) }
    }
}

/** Une sortie de secours limitée et réfléchie. */
@Composable
fun ColumnScope.PassContent(pkg: String, label: String, onUsed: () -> Unit) {
    var why by remember { mutableStateOf<String?>(null) }
    var minutes by remember { mutableIntStateOf(5) }
    SectionTitle("Pour quoi faire ?")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf("Une tâche pratique", "Le travail", "Une urgence").forEach { r -> SelectChip(r, why == r) { why = r } }
    }
    Spacer(Modifier.height(16.dp))
    SectionTitle("Combien de temps ?")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(5, 10, 15).forEach { m -> SelectChip("$m min", minutes == m) { minutes = m } }
    }
    Spacer(Modifier.height(24.dp))
    val reason = why
    if (reason == null) PrimaryButton("Choisis une raison", enabled = false) {}
    else HoldButton("Maintiens pour ouvrir $minutes min") { Policy.usePass(pkg, label, minutes, reason); onUsed() }
}

/** La pause avant d'ouvrir : trois secondes pour choisir. Renoncer est l'action principale. */
@Composable
fun IntentionScreen(pkg: String, label: String, remainingMs: Long, openN: Int, openMax: Int, onRenounce: () -> Unit, onContinue: () -> Unit) {
    var countdown by remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) { while (countdown > 0) { delay(1000); countdown-- } }
    val info = listOfNotNull(
        if (remainingMs in 1 until Long.MAX_VALUE / 2) "Il te reste ${fmtMs(remainingMs)}" else null,
        if (openMax > 0) "ouverture $openN sur $openMax" else if (openN > 1) "${openN}e ouverture du jour" else null
    ).joinToString(", ").replaceFirstChar { it.uppercase() }
    Column(
        Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = Gutter),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
        ) {
            Breathing(size = 240.dp) { AppIcon(pkg, label, 72.dp) }
            Spacer(Modifier.height(32.dp))
            Text("As-tu vraiment besoin ${deLabel(label)} ?", style = MaterialTheme.typography.headlineLarge, textAlign = TextAlign.Center)
            if (info.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text(info, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft, textAlign = TextAlign.Center)
            }
        }
        PrimaryButton("Non, je laisse tomber", onClick = onRenounce)
        Spacer(Modifier.height(8.dp))
        SecondaryButton(if (countdown > 0) "Ouvrir dans $countdown s" else "Ouvrir $label", enabled = countdown == 0, onClick = onContinue)
        Spacer(Modifier.height(12.dp))
    }
}
