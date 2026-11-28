package app.declic.ui.block

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.declic.data.Day
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.BlockReason
import app.declic.logic.ProgramEngine
import app.declic.ui.components.BreathingCircle
import app.declic.ui.components.DCard
import app.declic.ui.components.GlowBackground
import app.declic.ui.components.PrimaryButton
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC
import app.declic.ui.theme.DeclicTheme
import kotlinx.coroutines.delay

private val QUOTES = listOf(
    "L'envie passe en moins de 3 minutes. Respire, elle est déjà en train de partir.",
    "Ce n'est pas un échec de bloquer. C'est exactement ton plan qui fonctionne.",
    "Chaque fois que tu tiens, ton cerveau apprend qu'il n'a pas besoin de ça.",
    "Le scroll ne te rendra pas cette heure. Toi, tu peux la reprendre.",
    "Tu ne te prives de rien. Tu te rends du temps.",
    "Un jour à la fois. Celui-ci compte.",
    "Ton futur toi te remercie déjà."
)

private val ALTERNATIVES = listOf(
    "🚶 Marcher 10 minutes", "💧 Boire un grand verre d'eau", "📞 Appeler un proche",
    "📖 Lire 5 pages", "🧘 3 minutes de respiration", "✍️ Noter ce que tu ressens",
    "🎧 Écouter un album en entier", "💪 10 pompes ou squats", "🍳 Préparer quelque chose à manger"
)

class BlockActivity : ComponentActivity() {
    companion object {
        const val EXTRA_REASON = "reason"
        const val EXTRA_DETAIL = "detail"
        const val EXTRA_LABEL = "label"
    }

    private var reason by mutableStateOf(BlockReason.DAILY)
    private var detail by mutableStateOf("")
    private var label by mutableStateOf("")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        read(intent)
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() = goHome()
        })
        setContent { DeclicTheme { BlockScreen(reason, detail, label) { goHome() } } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        read(intent)
    }

    private fun read(i: Intent?) {
        reason = runCatching { BlockReason.valueOf(i?.getStringExtra(EXTRA_REASON) ?: "") }.getOrDefault(BlockReason.DAILY)
        detail = i?.getStringExtra(EXTRA_DETAIL) ?: ""
        label = i?.getStringExtra(EXTRA_LABEL) ?: ""
    }

    private fun goHome() {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { startActivity(home) }
        finishAndRemoveTask()
    }
}

@Composable
private fun BlockScreen(reason: BlockReason, detail: String, label: String, onHome: () -> Unit) {
    val s = Store.value
    val quote = remember { QUOTES.random() }
    val alts = remember { ALTERNATIVES.shuffled().take(3) }
    var visible by remember { mutableStateOf(false) }
    var countdown by remember { mutableIntStateOf(5) }
    LaunchedEffect(Unit) {
        visible = true
        while (countdown > 0) { delay(1000); countdown-- }
    }
    val warm = reason != BlockReason.SCHEDULE && reason != BlockReason.FOCUS
    GlowBackground(warm = warm) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.weight(0.6f))
            Text(reason.emoji, fontSize = 56.sp)
            Spacer(Modifier.height(12.dp))
            Text(
                if (label.isNotBlank() && reason == BlockReason.DAILY) "Fini pour aujourd'hui sur $label" else reason.title,
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            val parts = detail.split("\n\n", limit = 2)
            if (reason == BlockReason.WEB && parts.size == 2 && parts[0].isNotBlank()) {
                Text(parts[0], fontWeight = FontWeight.Bold, fontSize = 18.sp, color = DC.Coral, textAlign = TextAlign.Center)
                Spacer(Modifier.height(8.dp))
                Text(parts[1], color = DC.TextDim, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(detail.trim(), color = DC.TextDim, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
            }
            Spacer(Modifier.height(28.dp))
            BreathingCircle(size = 170.dp, warm = warm)
            Spacer(Modifier.height(24.dp))
            AnimatedVisibility(visible, enter = fadeIn(tween(800))) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("« $quote »", textAlign = TextAlign.Center, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(18.dp))
                    DCard(padding = 16.dp) {
                        Text("Plutôt que ça :", style = Caption)
                        Spacer(Modifier.height(6.dp))
                        alts.forEach { Text(it, modifier = Modifier.padding(vertical = 3.dp)) }
                    }
                    Spacer(Modifier.height(12.dp))
                    val st = ProgramEngine.streak(s, Day.today())
                    Text(
                        buildString {
                            append("Tentatives bloquées aujourd'hui : ${s.today.blocks}")
                            if (st > 0) append("  ·  série : $st j 🔥")
                        },
                        style = Caption
                    )
                }
            }
            Spacer(Modifier.weight(1f))
            PrimaryButton(if (countdown > 0) "Respire... $countdown" else "Retour à l'accueil", enabled = countdown == 0, warm = warm, onClick = onHome)
            Spacer(Modifier.height(8.dp))
            Text("Pas de rallonge possible. C'est ce qui rend ton plan efficace.", style = Caption, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
        }
    }
}
