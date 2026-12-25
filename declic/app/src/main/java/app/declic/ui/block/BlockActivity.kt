@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.block

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import app.declic.logic.Policy
import app.declic.ui.components.HoldButton
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.SelectChip
import app.declic.ui.components.TextAction
import app.declic.ui.main.DSheet
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.FitnessCenter
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LocalDrink
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.BlockReason
import app.declic.logic.ProgramEngine
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Group
import app.declic.ui.components.Gutter
import app.declic.ui.components.Hairline
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.Overline
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.Tag
import app.declic.ui.theme.C
import app.declic.ui.theme.DeclicTheme
import app.declic.ui.theme.Ico
import kotlinx.coroutines.delay

private val QUOTES = listOf(
    "L'envie passe en moins de trois minutes. Elle est déjà en train de partir.",
    "Bloquer, ce n'est pas échouer. C'est ton plan qui fonctionne.",
    "Chaque fois que tu tiens, ton cerveau apprend qu'il n'en a pas besoin.",
    "Le scroll ne te rendra pas cette heure. Toi, tu peux la reprendre.",
    "Tu ne te prives de rien. Tu te rends du temps.",
    "Un jour à la fois. Celui-ci compte."
)

private val ALTERNATIVES: List<Pair<ImageVector, String>> = listOf(
    Icons.Rounded.DirectionsWalk to "Marcher dix minutes",
    Icons.Rounded.LocalDrink to "Boire un grand verre d'eau",
    Icons.Rounded.Call to "Appeler un proche",
    Icons.Rounded.MenuBook to "Lire cinq pages",
    Icons.Rounded.SelfImprovement to "Trois minutes de respiration",
    Icons.Rounded.EditNote to "Écrire ce que tu ressens",
    Icons.Rounded.Headphones to "Écouter un album en entier",
    Icons.Rounded.FitnessCenter to "Quelques étirements",
    Icons.Rounded.Restaurant to "Préparer quelque chose à manger"
)

class BlockActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REASON = "reason"
        const val EXTRA_DETAIL = "detail"
        const val EXTRA_LABEL = "label"
        const val EXTRA_PKG = "pkg"
        /** C'est un site qui est bloqué, pas le navigateur ([EXTRA_PKG]) qui l'affiche. */
        const val EXTRA_WEB = "web"
        private const val NEUTRAL_PAGE = "https://www.google.com/"
    }

    private var reason by mutableStateOf(BlockReason.DAILY)
    private var detail by mutableStateOf("")
    private var label by mutableStateOf("")
    private var pkg by mutableStateOf("")
    private var web by mutableStateOf(false)
    /** Change à chaque nouveau blocage : l'écran repart de zéro (compte à rebours, fenêtre du pass fermée). */
    private var seq by mutableIntStateOf(0)
    private var stopped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        read(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent { DeclicTheme { key(seq) { BlockScreen(reason, detail, label, pkg, web, onHome = { goHome() }, onOtherPage = { otherPage() }, onPassUsed = { reopen() }) } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val before = reason to pkg
        read(intent)
        if (stopped || before != reason to pkg) seq++
        stopped = false
    }

    override fun onStop() {
        super.onStop()
        stopped = true
    }

    private fun read(i: Intent?) {
        reason = runCatching { BlockReason.valueOf(i?.getStringExtra(EXTRA_REASON) ?: "") }.getOrDefault(BlockReason.DAILY)
        detail = i?.getStringExtra(EXTRA_DETAIL) ?: ""
        label = i?.getStringExtra(EXTRA_LABEL) ?: ""
        pkg = i?.getStringExtra(EXTRA_PKG) ?: ""
        web = i?.getBooleanExtra(EXTRA_WEB, false) ?: false
    }

    /**
     * Sort le navigateur de la page bloquée en lui faisant ouvrir une page neutre. Se présenter sous son
     * propre identifiant lui demande de remplacer l'onglet affiché ; sinon il en ouvre un nouveau.
     */
    private fun otherPage() {
        app.declic.service.Gate.grant(pkg)
        app.declic.service.GuardService.onEscape()
        val i = Intent(Intent.ACTION_VIEW, android.net.Uri.parse(NEUTRAL_PAGE))
            .setPackage(pkg)
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(android.provider.Browser.EXTRA_APPLICATION_ID, pkg)
        if (runCatching { startActivity(i) }.isSuccess) finishAndRemoveTask() else goHome()
    }

    /** Pass utilisé : on rouvre l'app là où elle en était. */
    private fun reopen() {
        // L'app rouverte après un pass ne doit pas redéclencher la pause : c'est la même visite.
        app.declic.service.Gate.grant(pkg)
        val i = packageManager.getLaunchIntentForPackage(pkg)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (i != null) runCatching { startActivity(i) }
        finishAndRemoveTask()
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(home) }
        finishAndRemoveTask()
    }
}

private fun headline(reason: BlockReason, label: String): String = when (reason) {
    BlockReason.DAILY -> if (label.isNotBlank()) "C'est fini pour aujourd'hui sur $label." else "C'est fini pour aujourd'hui."
    BlockReason.OPENS -> "Plus d'ouvertures aujourd'hui."
    BlockReason.WEEKLY -> "Ton enveloppe de la semaine est vide."
    BlockReason.MONTHLY -> "Ton enveloppe du mois est vide."
    BlockReason.BUDGET -> "Ton budget du jour est atteint."
    BlockReason.SCHEDULE -> "Ton téléphone se repose."
    BlockReason.FOCUS -> "Tu es en session focus."
    BlockReason.BLOCKED_APP -> "Cette app est en pause pour toute la durée du programme."
    BlockReason.WEB -> "Ce site est bloqué."
    BlockReason.PROTECTION -> "Cette page reste fermée."
}

@Composable
private fun BlockScreen(
    reason: BlockReason, detail: String, label: String, pkg: String, web: Boolean,
    onHome: () -> Unit, onOtherPage: () -> Unit, onPassUsed: () -> Unit
) {
    val s = Store.value
    var showPass by remember { mutableStateOf(false) }
    val quote = remember { QUOTES.random() }
    val alts = remember { ALTERNATIVES.shuffled().take(3) }
    var visible by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(4) }
    LaunchedEffect(Unit) {
        visible = true
        while (countdown > 0) { delay(1000); countdown-- }
    }
    val parts = detail.split("\n\n", limit = 2)
    val host = if (web && parts.size == 2) parts[0].trim() else null
    val body = (if (host != null) parts[1] else detail).trim()
    val showApp = pkg.isNotBlank() && !web && reason != BlockReason.PROTECTION

    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding()) {
        // Contenu défilable : le bouton de sortie reste TOUJOURS visible en bas, quelle que soit la taille de l'écran.
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter)) {
            Spacer(Modifier.height(32.dp))
            Box {
                if (showApp) AppIcon(pkg, label, 56.dp) else IconTile(Ico.reason(reason), C.ink, C.surfaceAlt, 56.dp)
                if (showApp) {
                    Box(
                        Modifier.offset(x = 40.dp, y = 40.dp).size(26.dp).clip(CircleShape).background(C.ink),
                        contentAlignment = Alignment.Center
                    ) { Icon(Icons.Rounded.Lock, null, tint = C.bg, modifier = Modifier.size(14.dp)) }
                }
            }
            Spacer(Modifier.height(24.dp))
            Overline(reason.title)
            Spacer(Modifier.height(8.dp))
            Text(headline(reason, label), style = MaterialTheme.typography.headlineMedium)
            if (host != null) {
                Spacer(Modifier.height(12.dp))
                Tag(host, C.over, C.overSoft)
            }
            Spacer(Modifier.height(12.dp))
            Text(body, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
            Spacer(Modifier.height(28.dp))
            AnimatedVisibility(visible, enter = fadeIn(tween(600)) + slideInVertically(tween(600)) { it / 6 }) {
                Column {
                    Group("Plutôt que ça") {
                        alts.forEachIndexed { i, (icon, t) ->
                            if (i > 0) Hairline(66.dp)
                            ListRow(t, icon = icon, iconTint = C.accent, iconBg = C.accentSoft)
                        }
                    }
                    Text("« $quote »", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp))
                    Spacer(Modifier.height(16.dp))
                }
            }
        }
        Column(Modifier.padding(horizontal = Gutter, vertical = 12.dp)) {
            val st = ProgramEngine.streak(s, Day.today())
            Text(
                buildString {
                    append("${s.today.blocks} tentative${if (s.today.blocks > 1) "s" else ""} bloquée${if (s.today.blocks > 1) "s" else ""} aujourd'hui")
                    if (st > 0) append(", série de $st jour${if (st > 1) "s" else ""}")
                },
                style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(start = 4.dp, bottom = 10.dp)
            )
            PrimaryButton(if (countdown > 0) "Respire  ·  $countdown" else "Retour à l'accueil", enabled = countdown == 0, onClick = onHome)
            if (web && pkg.isNotBlank()) {
                Spacer(Modifier.height(8.dp))
                SecondaryButton("Aller sur une autre page", enabled = countdown == 0, onClick = onOtherPage)
            } else if (pkg.isNotBlank()) {
                val refusal = Policy.passRefusal(s, reason)
                if (refusal == null) {
                    TextAction(
                        "Vraie urgence ? Utiliser un pass (${Policy.passesLeft(s)} restant${if (Policy.passesLeft(s) > 1) "s" else ""})",
                        color = C.inkSoft,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)
                    ) { showPass = true }
                } else if (reason != BlockReason.WEB && reason != BlockReason.PROTECTION) {
                    Text(refusal, style = MaterialTheme.typography.bodySmall, color = C.inkFaint, modifier = Modifier.padding(start = 4.dp, top = 10.dp))
                }
            }
        }
    }
    if (showPass) PassSheet(pkg, label, onDismiss = { showPass = false }, onUsed = onPassUsed)
}

/** Pass d'urgence : une sortie de secours limitée, réfléchie et tracée. */
@Composable
private fun PassSheet(pkg: String, label: String, onDismiss: () -> Unit, onUsed: () -> Unit) {
    val s = Store.value
    var why by remember { mutableStateOf<String?>(null) }
    var minutes by remember { mutableIntStateOf(0) }
    DSheet(
        onDismiss, "Pass d'urgence",
        "Pour une vraie tâche : vendre un objet, payer, répondre au travail. Il te reste ${Policy.passesLeft(s)} pass cette semaine. Le temps passé compte quand même dans ton écran."
    ) {
        Overline("Pour quoi faire ?")
        Spacer(Modifier.height(10.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Une tâche pratique", "Le travail", "Une vraie urgence").forEach { r -> SelectChip(r, why == r) { why = r } }
        }
        Spacer(Modifier.height(20.dp))
        Overline("Combien de temps ?")
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(5, 10, 15).forEach { m -> SelectChip("$m min", minutes == m) { minutes = m } }
        }
        Spacer(Modifier.height(24.dp))
        val reason = why
        if (reason != null && minutes > 0) {
            HoldButton("Maintiens pour utiliser 1 pass") {
                Policy.usePass(pkg, label, minutes, reason)
                onUsed()
            }
        } else {
            SecondaryButton("Choisis une raison et une durée", enabled = false) {}
        }
    }
}
