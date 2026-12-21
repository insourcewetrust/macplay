package app.declic.ui.block

import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtMs
import app.declic.service.Gate
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Breathing
import app.declic.ui.components.Gutter
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.SecondaryButton
import app.declic.ui.theme.C
import app.declic.ui.theme.DeclicTheme
import kotlinx.coroutines.delay

/** La pause d'intention : quelques secondes pour choisir consciemment d'ouvrir (ou pas) une app piégeuse. */
class IntentionActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_LABEL = "label"
        const val EXTRA_REMAINING = "remaining"
        const val EXTRA_OPEN_N = "open_n"
        const val EXTRA_OPEN_MAX = "open_max"
    }

    /** Une demande d'ouverture. [seq] change à chaque nouvelle demande : le compte à rebours repart de zéro. */
    private data class Ask(val seq: Int, val pkg: String, val label: String, val remaining: Long, val openN: Int, val openMax: Int)

    private var ask by mutableStateOf<Ask?>(null)
    private var decided = false
    private var shownAt = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        if (!read(intent)) { decided = true; finish(); return }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = renounce()
        })
        setContent {
            DeclicTheme {
                ask?.let { a ->
                    key(a.seq) {
                        IntentionScreen(a.pkg, a.label, a.remaining, a.openN, a.openMax, onRenounce = { renounce() }, onContinue = { proceed() })
                    }
                }
            }
        }
    }

    /** Une pause était déjà affichée : elle doit maintenant parler de la nouvelle app, pas de l'ancienne. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val previous = ask
        if (previous != null && !decided) {
            if (previous.pkg == intent.getStringExtra(EXTRA_PKG)) Store.uncountPause(previous.pkg) else Store.countRenounce(previous.pkg)
        }
        if (read(intent)) setIntent(intent)
    }

    /**
     * Tu es parti sans choisir (accueil, multitâche, autre app) : c'est un renoncement, et la pause se ferme.
     * Sinon elle resterait en attente et pourrait réapparaître plus tard à la place d'une autre app.
     */
    override fun onStop() {
        super.onStop()
        val a = ask ?: return
        if (decided || isFinishing || isChangingConfigurations) return
        // Écran simplement éteint : on te retrouve sur la pause en le rallumant.
        if (getSystemService(PowerManager::class.java)?.isInteractive == false) return
        decided = true
        // Recouverte aussitôt affichée (l'app finissait de se lancer) : tu n'as pas eu le temps de choisir.
        if (SystemClock.elapsedRealtime() - shownAt < 1_500) Store.uncountPause(a.pkg) else Store.countRenounce(a.pkg)
        finishAndRemoveTask()
    }

    private fun read(i: Intent): Boolean {
        val pkg = i.getStringExtra(EXTRA_PKG) ?: return false
        ask = Ask(
            (ask?.seq ?: 0) + 1, pkg, i.getStringExtra(EXTRA_LABEL) ?: "", i.getLongExtra(EXTRA_REMAINING, 0L),
            i.getIntExtra(EXTRA_OPEN_N, -1), i.getIntExtra(EXTRA_OPEN_MAX, -1)
        )
        decided = false
        shownAt = SystemClock.elapsedRealtime()
        return true
    }

    private fun proceed() {
        val a = ask ?: return
        if (decided) return
        decided = true
        // L'ouverture compte ici, au moment où tu choisis de continuer.
        Store.addOpen(a.pkg, 1)
        Gate.grant(a.pkg)
        finishAndRemoveTask()
    }

    private fun renounce() {
        val a = ask ?: return
        if (decided) return
        decided = true
        Store.countRenounce(a.pkg)
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(home) }
        finishAndRemoveTask()
    }
}

@Composable
private fun IntentionScreen(pkg: String, label: String, remainingMs: Long, openN: Int, openMax: Int, onRenounce: () -> Unit, onContinue: () -> Unit) {
    var countdown by remember { mutableIntStateOf(3) }
    LaunchedEffect(Unit) { while (countdown > 0) { delay(1000); countdown-- } }
    val info = buildString {
        if (openMax > 0) append("Ce serait ton ouverture $openN sur $openMax aujourd'hui.")
        else if (openN > 0) append("Ce serait ta ${openN}e ouverture aujourd'hui.")
        if (remainingMs in 1 until Long.MAX_VALUE / 2) {
            if (isNotEmpty()) append("\n")
            append("Il te reste ${fmtMs(remainingMs)} de temps.")
        }
    }
    Column(
        Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().padding(horizontal = Gutter),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(56.dp))
        AppIcon(pkg, label, 56.dp)
        Spacer(Modifier.height(20.dp))
        Text("Tu ouvres $label.", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text("Un choix, ou un réflexe ?", style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            Breathing(size = 230.dp)
        }
        if (info.isNotEmpty()) {
            Text(info, style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
        }
        PrimaryButton("Je laisse tomber", onClick = onRenounce)
        Spacer(Modifier.height(8.dp))
        SecondaryButton(if (countdown > 0) "Continuer dans $countdown s" else "Continuer vers $label", enabled = countdown == 0, onClick = onContinue)
        Spacer(Modifier.height(16.dp))
    }
}
