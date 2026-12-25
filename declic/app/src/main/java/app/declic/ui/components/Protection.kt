package app.declic.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.logic.EditResult
import app.declic.ui.theme.C
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Retour après chaque action. Un simple mot quand c'est fait ([toast]),
 * une fenêtre à lire quand il se passe autre chose que ce qui était attendu ([message]).
 */
object Feedback {
    val message = MutableStateFlow<Pair<String, String>?>(null)
    val toast = MutableStateFlow<Pair<Long, String>?>(null)
    fun say(text: String) { toast.value = System.nanoTime() to text }
}

fun showResult(r: EditResult, done: String = "C'est enregistré") {
    when (r) {
        EditResult.Applied -> Feedback.say(done)
        is EditResult.Scheduled -> Feedback.message.value = "Ce sera fait ${Day.dateTime(r.applyAt)}" to
            "Assouplir une règle prend toujours un peu de temps, pour que ce ne soit pas un coup de tête. Tu peux annuler d'ici là dans l'onglet Règles."
        is EditResult.Refused -> Feedback.message.value = "Pas possible pour l'instant" to r.why
    }
}

@Composable
fun FeedbackHost() {
    val m by Feedback.message.collectAsState()
    m?.let { (title, text) ->
        AlertDialog(
            onDismissRequest = { Feedback.message.value = null },
            containerColor = C.surface, titleContentColor = C.ink, textContentColor = C.inkSoft, shape = RoundedCornerShape(28.dp),
            title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
            text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = { Feedback.message.value = null }) { Text("Compris", style = MaterialTheme.typography.labelLarge, color = C.accent) }
            }
        )
    }
    val t by Feedback.toast.collectAsState()
    var last by remember { mutableStateOf("") }
    LaunchedEffect(t) {
        val now = t ?: return@LaunchedEffect
        last = now.second
        delay(2200)
        if (Feedback.toast.value == now) Feedback.toast.value = null
    }
    Box(Modifier.fillMaxSize().navigationBarsPadding().padding(bottom = 96.dp), contentAlignment = Alignment.BottomCenter) {
        AnimatedVisibility(t != null, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
            Row(
                Modifier.clip(RoundedCornerShape(50)).background(C.ink).padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.CheckCircle, null, tint = C.bg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(t?.second ?: last, style = MaterialTheme.typography.titleSmall, color = C.bg)
            }
        }
    }
}

/** Les autorisations, en deux blocs : ce qui est indispensable, puis ce qui renforce. */
@Composable
fun ProtectionPanel(optional: Boolean = true) {
    val a = rememberPermActions()
    val st = a.status
    Group(if (optional) "Indispensable" else null) {
        PermRow(Icons.Rounded.BarChart, "Mesurer ton temps", "Lit combien de temps tu passes sur chaque app", st.usage, a.openUsage)
        Gap()
        PermRow(Icons.Rounded.Accessibility, "Bloquer les apps et les sites", "Dans Accessibilité, active «\u00A0Déclic\u00A0»", st.accessibility, a.openAccessibility)
    }
    if (!st.accessibility) {
        Notice(
            "Ouvre les infos de l'appli, touche le menu en haut à droite, puis «\u00A0Autoriser les paramètres restreints\u00A0».",
            title = "Le réglage est grisé ?", action = "Ouvrir les infos de l'appli", onClick = a.openAppInfo
        )
        Spacer(Modifier.height(20.dp))
    }
    if (!optional) return
    Group("Pour aller plus loin") {
        PermRow(
            Icons.Rounded.Public, "Filtre web",
            if (st.vpnCompat) "En pause tant que ton autre VPN est actif. Tes navigateurs restent surveillés." else "Bloque les sites dans tous les navigateurs",
            st.vpn, a.toggleWebFilter
        )
        Gap()
        PermRow(Icons.Rounded.NotificationsOff, "Silence des apps fermées", "Cache leurs notifications jusqu'à la réouverture", st.notifListener, a.openNotifListener)
        Gap()
        PermRow(Icons.Rounded.Notifications, "Rappels", "Bilans et fin de temps proche", st.notifications, a.askNotifications)
        Gap()
        PermRow(Icons.Rounded.AdminPanelSettings, "Anti-désinstallation", "Évite de supprimer Déclic sur un coup de tête", st.admin, a.askAdmin)
    }
}

@Composable
private fun PermRow(icon: ImageVector, title: String, desc: String, ok: Boolean, onClick: () -> Unit) {
    ListRow(
        title = title, subtitle = desc, icon = icon,
        trailing = {
            if (ok) Icon(Icons.Rounded.CheckCircle, "Activé", tint = C.accent)
            else Text("Activer", style = MaterialTheme.typography.titleSmall, color = C.accent)
        },
        onClick = onClick
    )
}
