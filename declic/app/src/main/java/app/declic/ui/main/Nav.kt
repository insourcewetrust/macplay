package app.declic.ui.main

import androidx.compose.runtime.compositionLocalOf
import app.declic.model.AppCategory
import app.declic.model.WebCategory

/** Pages empilées par-dessus les onglets. Une chose = une page, toujours la même, d'où qu'on vienne. */
sealed class Route {
    /** [day] null : aujourd'hui. */
    data class Day(val day: Long? = null) : Route()
    data object Days : Route()
    data class App(val pkg: String, val day: Long? = null) : Route()
    data class Cat(val cat: AppCategory, val day: Long? = null) : Route()
    data class EditApp(val pkg: String) : Route()
    data object PickApp : Route()
    data object PickSite : Route()
    data class EditSite(val cat: WebCategory) : Route()
    /** null : nouvel horaire. */
    data class EditSchedule(val id: String?) : Route()
    data object Budget : Route()
    data object Strict : Route()
    data object FreeApps : Route()
    data object Opens : Route()
    data object Rewards : Route()
    data object Journal : Route()
    data object CheckIn : Route()
    data object Settings : Route()
    data object Protection : Route()
    data object Help : Route()
}

class Nav(val push: (Route) -> Unit, val pop: () -> Unit, val replace: (Route) -> Unit)

val LocalNav = compositionLocalOf { Nav({}, {}, {}) }
