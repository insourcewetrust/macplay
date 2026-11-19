package app.declic

import android.os.Bundle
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
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Services.init(this)
        enableEdgeToEdge()
        setContent { DeclicTheme { Root() } }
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
