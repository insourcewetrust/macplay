package app.declic.ui.theme

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Casino
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.DoorFront
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.HourglassBottom
import androidx.compose.material.icons.rounded.Hotel
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Newspaper
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.People
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.SentimentNeutral
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Train
import androidx.compose.material.icons.rounded.TrendingDown
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.VolunteerActivism
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Weekend
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.vector.ImageVector
import app.declic.logic.BlockReason
import app.declic.model.AppCategory
import app.declic.model.Goal
import app.declic.model.Moment
import app.declic.model.Pace
import app.declic.model.Trigger
import app.declic.model.WebCategory

/** Icônes cohérentes (Material Rounded) à la place des emojis. */
object Ico {
    fun goal(g: Goal): ImageVector = when (g) {
        Goal.SOMMEIL -> Icons.Rounded.Bedtime
        Goal.CONCENTRATION -> Icons.Rounded.CenterFocusStrong
        Goal.PROCHES -> Icons.Rounded.People
        Goal.SERENITE -> Icons.Rounded.Spa
        Goal.PASSION -> Icons.Rounded.Brush
        Goal.ADDICTION -> Icons.Rounded.LinkOff
    }

    fun moment(m: Moment): ImageVector = when (m) {
        Moment.REVEIL -> Icons.Rounded.WbSunny
        Moment.TRAVAIL -> Icons.Rounded.Work
        Moment.REPAS -> Icons.Rounded.Restaurant
        Moment.TRANSPORTS -> Icons.Rounded.Train
        Moment.SOIREE -> Icons.Rounded.Weekend
        Moment.LIT -> Icons.Rounded.Hotel
    }

    fun trigger(t: Trigger): ImageVector = when (t) {
        Trigger.REFLEXE -> Icons.Rounded.SmartToy
        Trigger.ENNUI -> Icons.Rounded.SentimentNeutral
        Trigger.NOTIFS -> Icons.Rounded.NotificationsActive
        Trigger.FUITE -> Icons.Rounded.DirectionsRun
        Trigger.BESOIN -> Icons.Rounded.TaskAlt
    }

    fun pace(p: Pace): ImageVector = when (p) {
        Pace.DOUX -> Icons.Rounded.Spa
        Pace.EQUILIBRE -> Icons.Rounded.Tune
        Pace.INTENSE -> Icons.Rounded.Bolt
    }

    fun category(c: AppCategory): ImageVector = when (c) {
        AppCategory.SOCIAL -> Icons.Rounded.Forum
        AppCategory.VIDEO -> Icons.Rounded.SmartDisplay
        AppCategory.JEUX -> Icons.Rounded.SportsEsports
        AppCategory.ADULTE -> Icons.Rounded.Block
        AppCategory.PARIS -> Icons.Rounded.Casino
        AppCategory.RENCONTRES -> Icons.Rounded.Favorite
        AppCategory.SHOPPING -> Icons.Rounded.ShoppingBag
        AppCategory.ACTUS -> Icons.Rounded.Newspaper
        AppCategory.NAVIGATEUR -> Icons.Rounded.Public
        AppCategory.MESSAGERIE -> Icons.Rounded.Chat
        AppCategory.MUSIQUE -> Icons.Rounded.MusicNote
        AppCategory.NAVIGATION -> Icons.Rounded.Navigation
        AppCategory.PRODUCTIVITE -> Icons.Rounded.Work
        AppCategory.AUTRE -> Icons.Rounded.Apps
    }

    fun web(w: WebCategory): ImageVector = category(w.appCategory)

    fun reason(r: BlockReason): ImageVector = when (r) {
        BlockReason.DAILY -> Icons.Rounded.HourglassBottom
        BlockReason.OPENS -> Icons.Rounded.DoorFront
        BlockReason.WEEKLY, BlockReason.MONTHLY -> Icons.Rounded.CalendarMonth
        BlockReason.BUDGET -> Icons.Rounded.Timer
        BlockReason.SCHEDULE -> Icons.Rounded.Bedtime
        BlockReason.FOCUS -> Icons.Rounded.Headphones
        BlockReason.BLOCKED_APP -> Icons.Rounded.Block
        BlockReason.WEB -> Icons.Rounded.Public
        BlockReason.PROTECTION -> Icons.Rounded.Shield
    }

    /** Les plages horaires gardent leur "emoji" en base, on le traduit en icône. */
    fun schedule(key: String): ImageVector = when (key) {
        "🌙" -> Icons.Rounded.Bedtime
        "☀️" -> Icons.Rounded.WbSunny
        "🍽️", "🕯️" -> Icons.Rounded.Restaurant
        "🎯" -> Icons.Rounded.CenterFocusStrong
        "📚" -> Icons.Rounded.MenuBook
        "🏃" -> Icons.Rounded.DirectionsRun
        "👨‍👩‍👧" -> Icons.Rounded.People
        else -> Icons.Rounded.Schedule
    }

    val scheduleKeys = listOf("🌙", "☀️", "🍽️", "🎯", "📚", "🏃", "👨‍👩‍👧")

    fun badge(id: String): ImageVector = when {
        id == "engagement" -> Icons.Rounded.VolunteerActivism
        id == "jour1" -> Icons.Rounded.Spa
        id.startsWith("serie") -> Icons.Rounded.LocalFireDepartment
        id in setOf("heure", "journee", "semaine") -> Icons.Rounded.HourglassBottom
        id.startsWith("renonce") -> Icons.Rounded.SelfImprovement
        id == "palier" -> Icons.Rounded.TrendingDown
        id == "mi" -> Icons.Rounded.Flag
        id == "objectif" -> Icons.Rounded.EmojiEvents
        id == "journal" -> Icons.Rounded.MenuBook
        else -> Icons.Rounded.Lock
    }
}
