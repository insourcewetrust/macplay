package app.declic.ui.main

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.ui.components.FeedbackHost
import app.declic.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class Tab(val label: String, val on: ImageVector, val off: ImageVector)

private val tabs = listOf(
    Tab("Aujourd'hui", Icons.Rounded.Timer, Icons.Outlined.Timer),
    Tab("Règles", Icons.Rounded.Shield, Icons.Outlined.Shield),
    Tab("Progrès", Icons.Rounded.BarChart, Icons.Rounded.BarChart)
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
    // Garde la position de défilement de chaque écran : on revient exactement là où on était.
    val holder = rememberSaveableStateHolder()
    fun keyOf(depth: Int, r: Route) = "$depth:$r"
    val nav = remember {
        Nav(
            push = { r -> holder.removeState(keyOf(stack.size + 1, r)); if (stack.lastOrNull() != r) stack = stack + r },
            pop = { stack = stack.dropLast(1) },
            replace = { r -> stack = stack.dropLast(1) + r }
        )
    }
    BackHandler(enabled = stack.isNotEmpty() || tab != 0) { if (stack.isNotEmpty()) nav.pop() else tab = 0 }

    CompositionLocalProvider(LocalNav provides nav) {
        Box(Modifier.fillMaxSize().background(C.bg)) {
            AnimatedContent(
                targetState = stack,
                transitionSpec = {
                    val dir = if (targetState.size >= initialState.size) 1 else -1
                    (slideInHorizontally(tween(260)) { it * dir / 6 } + fadeIn(tween(220))) togetherWith
                        (slideOutHorizontally(tween(200)) { -it * dir / 8 } + fadeOut(tween(140)))
                },
                label = "pages"
            ) { st ->
                val r = st.lastOrNull()
                holder.SaveableStateProvider(if (r == null) "tabs" else keyOf(st.size, r)) {
                    if (r == null) Tabs(tab, { tab = it }, usage) else RoutePage(r, usage, nav)
                }
            }
            FeedbackHost()
        }
    }
}

@Composable
fun RoutePage(r: Route, usage: DayUsage, nav: Nav) {
    val back = nav.pop
    when (r) {
        is Route.Day -> DayPage(usage, r.day, back)
        Route.Days -> DaysPage(usage, back)
        is Route.App -> AppPage(r.pkg, usage, r.day, back)
        is Route.Cat -> CategoryPage(r.cat, usage, r.day, back)
        is Route.EditApp -> EditAppPage(r.pkg, back)
        Route.PickApp -> PickAppPage("Quelle app ?", back, exclude = app.declic.data.Store.value.limits.map { it.pkg }.toSet()) { nav.replace(Route.EditApp(it.pkg)) }
        Route.PickSite -> PickSitePage(back) { nav.replace(Route.EditSite(it)) }
        is Route.EditSite -> EditSitePage(r.cat, back)
        is Route.EditSchedule -> EditSchedulePage(r.id, back)
        Route.Budget -> BudgetPage(back)
        Route.Strict -> StrictPage(back)
        Route.FreeApps -> FreeAppsPage(back)
        Route.Opens -> OpensPage(back)
        Route.Rewards -> RewardsPage(back)
        Route.Journal -> JournalPage(back)
        Route.CheckIn -> CheckInPage(back)
        Route.Settings -> SettingsPage(back)
        Route.Protection -> ProtectionPage(back)
        Route.Help -> HelpPage(back)
    }
}

@Composable
fun Tabs(tab: Int, setTab: (Int) -> Unit, usage: DayUsage) {
    val holder = rememberSaveableStateHolder()
    Column(Modifier.fillMaxSize().background(C.bg)) {
        Box(Modifier.weight(1f)) {
            AnimatedContent(targetState = tab, transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(100)) }, label = "tabs") { t ->
                holder.SaveableStateProvider("tab$t") {
                    when (t) {
                        0 -> TodayScreen(usage, onOpenRules = { setTab(1) })
                        1 -> RulesScreen()
                        else -> ProgressScreen()
                    }
                }
            }
        }
        NavigationBar(containerColor = C.surface, tonalElevation = 0.dp) {
            tabs.forEachIndexed { i, t ->
                val sel = tab == i
                NavigationBarItem(
                    selected = sel, onClick = { setTab(i) },
                    icon = { Icon(if (sel) t.on else t.off, contentDescription = null) },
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
