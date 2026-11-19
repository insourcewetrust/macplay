package app.declic.ui.block

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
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
import app.declic.ui.components.BreathingCircle
import app.declic.ui.components.GhostButton
import app.declic.ui.components.GlowBackground
import app.declic.ui.components.PrimaryButton
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC
import app.declic.ui.theme.DeclicTheme
import kotlinx.coroutines.delay

/** La pause d'intention : quelques secondes pour choisir consciemment d'ouvrir (ou pas) une app piégeuse. */
class IntentionActivity : ComponentActivity() {
    companion object {
        const val EXTRA_PKG = "pkg"
        const val EXTRA_LABEL = "label"
        const val EXTRA_REMAINING = "remaining"
        const val EXTRA_OPENS_LEFT = "opens_left"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        val pkg = intent.getStringExtra(EXTRA_PKG) ?: run { finish(); return }
        val label = intent.getStringExtra(EXTRA_LABEL) ?: ""
        val remaining = intent.getLongExtra(EXTRA_REMAINING, 0L)
        val opensLeft = intent.getIntExtra(EXTRA_OPENS_LEFT, -1)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = renounce()
        })
        setContent {
            DeclicTheme {
                IntentionScreen(pkg, label, remaining, opensLeft, onRenounce = { renounce() }, onContinue = {
                    Gate.grant(pkg)
                    finishAndRemoveTask()
                })
            }
        }
    }

    private fun renounce() {
        Store.countRenounce()
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(home) }
        finishAndRemoveTask()
    }
}

@Composable
private fun IntentionScreen(
    pkg: String,
    label: String,
    remainingMs: Long,
    opensLeft: Int,
    onRenounce: () -> Unit,
    onContinue: () -> Unit
) {
    var countdown by remember { mutableIntStateOf(8) }
    LaunchedEffect(Unit) { while (countdown > 0) { delay(1000); countdown-- } }
    GlowBackground {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.5f))
            AppIcon(pkg, label, 64.dp)
            Spacer(Modifier.height(16.dp))
            Text("Tu ouvres $label.", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(6.dp))
            Text("Est-ce un choix, ou un réflexe ?", color = DC.TextDim, style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(32.dp))
            BreathingCircle(size = 200.dp)
            Spacer(Modifier.height(28.dp))
            Text(
                buildString {
                    if (remainingMs in 1 until Long.MAX_VALUE / 2) append("Il te reste ${fmtMs(remainingMs)} aujourd'hui")
                    if (opensLeft >= 0) {
                        if (isNotEmpty()) append(" et ") else append("Il te reste ")
                        append("$opensLeft ouverture${if (opensLeft > 1) "s" else ""}")
                    }
                    if (isNotEmpty()) append(".")
                },
                style = Caption,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.weight(1f))
            PrimaryButton("Je laisse tomber 🙌", onClick = onRenounce)
            Spacer(Modifier.height(10.dp))
            GhostButton(if (countdown > 0) "Continuer dans $countdown s" else "Continuer vers $label", enabled = countdown == 0, onClick = onContinue)
        }
    }
}
