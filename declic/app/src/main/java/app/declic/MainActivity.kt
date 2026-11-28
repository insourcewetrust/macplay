package app.declic

import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.result.contract.ActivityResultContracts
import app.declic.service.DnsVpnService
import app.declic.service.VpnWatch
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.declic.data.Services
import app.declic.data.Store
import app.declic.ui.main.MainShell
import app.declic.ui.onboarding.OnboardingFlow
import app.declic.ui.theme.DeclicTheme
import app.declic.work.Maintenance
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vpnConsent = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == RESULT_OK) DnsVpnService.start(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        setContent { DeclicTheme { Root() } }
        handleVpnIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleVpnIntent(intent)
    }

    /** Ouvert depuis la notification "réactiver le filtre web". */
    private fun handleVpnIntent(i: Intent?) {
        if (i?.getBooleanExtra(VpnWatch.EXTRA_ENABLE_VPN, false) != true) return
        i.removeExtra(VpnWatch.EXTRA_ENABLE_VPN)
        val consent = VpnService.prepare(this)
        if (consent == null) DnsVpnService.start(this) else vpnConsent.launch(consent)
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { Maintenance.run(applicationContext, notify = false) }
        }
    }
}

@Composable
private fun Root() {
    val s by Store.state.collectAsStateWithLifecycle()
    if (!s.settings.onboardingDone) OnboardingFlow() else MainShell()
}
