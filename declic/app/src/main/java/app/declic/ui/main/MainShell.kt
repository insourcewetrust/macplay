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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Tab(val label: String, val on: ImageVector, val off: ImageVector)

private val tabs = listOf(
    Tab("Aujourd'hui", Icons.Rounded.WbSunny, Icons.Outlined.WbSunny),
    Tab("Progrès", Icons.Rounded.BarChart, Icons.Outlined.BarChart),
    Tab("Règles", Icons.Rounded.Shield, Icons.Outlined.Shield),
    Tab("Moi", Icons.Rounded.Person, Icons.Outlined.Person)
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
    var stack by remember { mutableStateOf(listOf<Route>()) }
    val nav = remember { Nav(push = { r -> stack = stack + r }, pop = { stack = stack.dropLast(1) }) }
    CompositionLocalProvider(LocalNav provides nav) {
        val top = stack.lastOrNull()
        if (top != null) {
            BackHandler { nav.pop() }
            Box(Modifier.fillMaxSize().background(C.bg)) {
                AnimatedContent(targetState = stack.size to top, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(120)) }, label = "pages") { (_, r) ->
                    when (r) {
                        Route.Day -> DayDetailPage(usage) { nav.pop() }
                        is Route.App -> AppDetailPage(r.pkg, usage) { nav.pop() }
                        is Route.Cat -> CategoryDetailPage(r.cat, usage) { nav.pop() }
                    }
                }
                app.declic.ui.components.FeedbackHost()
            }
        } else Tabs(tab, { tab = it }, usage)
    }
}

@Composable
private fun Tabs(tab: Int, setTab: (Int) -> Unit, usage: DayUsage) {
    Column(Modifier.fillMaxSize().background(C.bg)) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(targetState = tab, transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) }, label = "tabs") { t ->
                when (t) {
                    0 -> TodayScreen(usage, onOpenLimits = { setTab(2) }, onOpenProgress = { setTab(1) })
                    1 -> ProgressScreen()
                    2 -> LimitsScreen(usage)
                    else -> MeScreen()
                }
            }
        }
        app.declic.ui.components.FeedbackHost()
        Box(Modifier.fillMaxWidth().height(1.dp).background(C.line))
        NavigationBar(containerColor = C.bg, tonalElevation = 0.dp) {
            tabs.forEachIndexed { i, t ->
                val sel = tab == i
                NavigationBarItem(
                    selected = sel,
                    onClick = { setTab(i) },
                    icon = { Icon(if (sel) t.on else t.off, contentDescription = t.label) },
                    label = { Text(t.label, style = MaterialTheme.typography.labelMedium) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = C.ink, selectedTextColor = C.ink, indicatorColor = C.surfaceAlt,
                        unselectedIconColor = C.inkSoft, unselectedTextColor = C.inkSoft
                    )
                )
            }
        }
    }
}
