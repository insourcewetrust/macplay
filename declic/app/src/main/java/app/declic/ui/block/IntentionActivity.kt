package app.declic.ui.block

import android.content.Intent
import android.os.Bundle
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
import androidx.compose.runtime.mutableIntStateOf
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }
        val label = intent.getStringExtra(EXTRA_LABEL) ?: ""
        val remaining = intent.getLongExtra(EXTRA_REMAINING, 0L)
        val openN = intent.getIntExtra(EXTRA_OPEN_N, -1)
        val openMax = intent.getIntExtra(EXTRA_OPEN_MAX, -1)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = renounce(pkg)
        })
        setContent {
            DeclicTheme {
                IntentionScreen(pkg, label, remaining, openN, openMax, onRenounce = { renounce(pkg) }, onContinue = {
                    // L'ouverture compte ici, au moment où tu choisis de continuer.
                    Store.addOpen(pkg, 1)
                    Gate.grant(pkg)
                    finishAndRemoveTask()
                })
            }
        }
    }

    private fun renounce(pkg: String) {
        Store.countRenounce(pkg)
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
