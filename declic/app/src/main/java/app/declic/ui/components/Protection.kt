package app.declic.ui.components

import android.Manifest
import android.app.Activity
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.EditResult
import app.declic.logic.Policy
import app.declic.service.AdminReceiver
import app.declic.service.DnsVpnService
import app.declic.service.GuardService
import app.declic.service.VpnWatch
import app.declic.ui.theme.C

data class PermStatus(
    val usage: Boolean,
    val accessibility: Boolean,
    val notifications: Boolean,
    val vpn: Boolean,
    val admin: Boolean,
    val notifListener: Boolean
)

fun permStatus(ctx: Context): PermStatus = PermStatus(
    usage = Services.usage.hasPermission(),
    accessibility = GuardService.isEnabled(ctx),
    notifications = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    vpn = Store.value.settings.vpnWanted && VpnService.prepare(ctx) == null,
    admin = AdminReceiver.isActive(ctx),
    notifListener = app.declic.service.NotifService.isEnabled(ctx)
)

fun openUsageSettings(ctx: Context) {
    runCatching { ctx.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun openAccessibilitySettings(ctx: Context) {
    runCatching { ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

fun openAppDetails(ctx: Context) {
    runCatching {
        ctx.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/** Message important à afficher en entier (fenêtre de dialogue, pas une notification tronquée). */
object Feedback {
    val message = kotlinx.coroutines.flow.MutableStateFlow<Pair<String, String>?>(null)
}

fun showResult(ctx: Context, r: EditResult) {
    when (r) {
        EditResult.Applied -> Toast.makeText(ctx, "C'est enregistré", Toast.LENGTH_SHORT).show()
        is EditResult.Scheduled -> Feedback.message.value = "C'est programmé" to
            "Ce changement assouplit tes règles, il s'appliquera donc après ton délai de réflexion : le ${Day.dateTime(r.applyAt)}.\n\nD'ici là, tu peux l'annuler dans Règles, section « En attente ». En cas de besoin immédiat, le pass d'urgence est sur l'écran de blocage."
        is EditResult.Refused -> Feedback.message.value = "Pas possible pour l'instant" to r.why
    }
}

@Composable
fun FeedbackHost() {
    val m by Feedback.message.collectAsStateWithLifecycle()
    val msg = m ?: return
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { Feedback.message.value = null },
        containerColor = C.surface,
        titleContentColor = C.ink,
        textContentColor = C.inkSoft,
        shape = androidx.compose.foundation.shape.RoundedCornerShape(26.dp),
        title = { androidx.compose.material3.Text(msg.first, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall) },
        text = { androidx.compose.material3.Text(msg.second, style = androidx.compose.material3.MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            androidx.compose.material3.TextButton(onClick = { Feedback.message.value = null }) {
                androidx.compose.material3.Text("Compris", style = androidx.compose.material3.MaterialTheme.typography.labelLarge, color = C.accent)
            }
        }
    )
}

@Composable
fun ProtectionPanel(showAdmin: Boolean = true) {
    val ctx = LocalContext.current
    val resume = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val state by Store.state.collectAsStateWithLifecycle()
    val st = remember(resume, refresh, state.settings.vpnWanted) { permStatus(ctx) }

    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val vpnLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) {
            Store.update { it.copy(settings = it.settings.copy(vpnWanted = true)) }
            DnsVpnService.start(ctx)
        }
        refresh++
    }
    val adminLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    val otherVpn = remember(resume, refresh) { VpnWatch.otherVpnActive(ctx) }
    val compat = state.settings.vpnWanted && !st.vpn && otherVpn

    Column {
        Group(footer = if (!st.accessibility || !st.notifListener) "Option grisée ? Infos de l'appli Déclic, menu en haut à droite, « Autoriser les paramètres restreints »." else null) {
            PermRow(Icons.Rounded.Accessibility, "Gardien Déclic", "Applique tes limites et bloque apps et sites", st.accessibility, required = true) {
                openAccessibilitySettings(ctx)
            }
            Hairline(68.dp)
            PermRow(Icons.Rounded.BarChart, "Accès à l'utilisation", "Mesure ton temps d'écran", st.usage, required = true) {
                openUsageSettings(ctx)
            }
            Hairline(68.dp)
            PermRow(Icons.Rounded.Notifications, "Notifications", "Bilans et alertes de fin de temps", st.notifications) {
                if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            Hairline(68.dp)
            PermRow(Icons.Rounded.NotificationsOff, "Notifications des apps bloquées", "Mises en sommeil jusqu'à ce que l'app soit de nouveau accessible", st.notifListener) {
                runCatching {
                    ctx.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            }
            Hairline(68.dp)
            PermRow(
                Icons.Rounded.Public, "Filtre web",
                if (compat) "En pause : un autre VPN est actif" else "Coupe les sites bloqués dans tous les navigateurs",
                st.vpn
            ) {
                if (st.vpn) showResult(ctx, Policy.submitVpnOff())
                else {
                    val i = VpnService.prepare(ctx)
                    if (i == null) {
                        Store.update { it.copy(settings = it.settings.copy(vpnWanted = true)) }
                        DnsVpnService.start(ctx)
                        refresh++
                    } else vpnLauncher.launch(i)
                }
            }
            if (showAdmin) {
                Hairline(68.dp)
                PermRow(Icons.Rounded.AdminPanelSettings, "Anti-désinstallation", "Empêche de supprimer Déclic sur un coup de tête", st.admin) {
                    if (!st.admin) {
                        adminLauncher.launch(
                            Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                                .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(ctx))
                                .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Empêche de supprimer Déclic sur un coup de tête pendant ton programme.")
                        )
                    }
                }
            }
        }
        if (!st.accessibility) {
            TextAction("Ouvrir les infos de l'appli", modifier = Modifier.padding(bottom = 16.dp)) { openAppDetails(ctx) }
        }
        if (compat) {
            Notice(
                "NordVPN ou un autre VPN est actif. Les sites restent bloqués dans les navigateurs que Déclic surveille, les autres navigateurs sont fermés. Le filtre revient tout seul quand tu coupes ton VPN.",
                title = "Mode compatible VPN", tone = C.accent, bg = C.accentSoft
            )
        }
    }
}

@Composable
private fun PermRow(icon: ImageVector, title: String, desc: String, ok: Boolean, required: Boolean = false, onClick: () -> Unit) {
    ListRow(
        title = title,
        subtitle = desc,
        icon = icon,
        iconTint = if (ok) C.accent else if (required) C.over else C.inkSoft,
        iconBg = if (ok) C.accentSoft else if (required) C.overSoft else C.surfaceAlt,
        trailing = {
            if (ok) Icon(Icons.Rounded.CheckCircle, null, tint = C.accent)
            else TextAction(if (required) "Activer" else "Ajouter", color = if (required) C.over else C.accent, onClick = onClick)
        },
        onClick = onClick
    )
}
