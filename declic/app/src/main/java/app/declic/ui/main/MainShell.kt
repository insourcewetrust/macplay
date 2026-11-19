package app.declic.ui.main

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Insights
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.ui.components.GlowBackground
import app.declic.ui.theme.DC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Tab(val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Aujourd'hui", Icons.Rounded.Home),
    Tab("Progrès", Icons.Rounded.Insights),
    Tab("Limites", Icons.Rounded.Shield),
    Tab("Moi", Icons.Rounded.Person)
)

/** Usage du jour, rafraîchi toutes les 30 secondes. */
@Composable
fun rememberTodayUsage(): DayUsage {
    val u by produceState(DayUsage.EMPTY) {
        while (true) {
            value = withContext(Dispatchers.IO) { Services.usage.today(force = true) }
            delay(30_000)
        }
    }
    return u
}

@Composable
fun MainShell() {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val usage = rememberTodayUsage()
    GlowBackground {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = tab,
                    transitionSpec = { fadeIn(tween(250)) togetherWith fadeOut(tween(150)) },
                    label = "tabs"
                ) { t ->
                    when (t) {
                        0 -> TodayScreen(usage, onOpenLimits = { tab = 2 })
                        1 -> ProgressScreen()
                        2 -> LimitsScreen(usage)
                        else -> MeScreen()
                    }
                }
            }
            NavigationBar(
                containerColor = DC.Surface.copy(alpha = 0.97f),
                modifier = Modifier.background(DC.Surface)
            ) {
                tabs.forEachIndexed { i, t ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i },
                        icon = { Icon(t.icon, contentDescription = t.label) },
                        label = { Text(t.label) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = DC.Text,
                            selectedTextColor = DC.Text,
                            indicatorColor = DC.Violet.copy(alpha = 0.35f),
                            unselectedIconColor = DC.TextFaint,
                            unselectedTextColor = DC.TextFaint
                        )
                    )
                }
            }
        }
    }
}
