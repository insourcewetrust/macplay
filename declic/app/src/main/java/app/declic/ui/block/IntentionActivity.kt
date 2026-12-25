package app.declic.ui.block

import android.content.Intent
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.declic.data.Services
import app.declic.data.Store
import app.declic.service.Gate
import app.declic.ui.theme.DeclicTheme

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
