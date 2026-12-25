package app.declic.ui.block

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.declic.data.Services
import app.declic.logic.BlockReason
import app.declic.ui.theme.DeclicTheme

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
