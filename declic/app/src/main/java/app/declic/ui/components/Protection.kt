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
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import app.declic.ui.theme.DC

data class PermStatus(
    val usage: Boolean,
    val accessibility: Boolean,
    val notifications: Boolean,
    val vpn: Boolean,
    val admin: Boolean
)

fun permStatus(ctx: Context): PermStatus = PermStatus(
    usage = Services.usage.hasPermission(),
    accessibility = GuardService.isEnabled(ctx),
    notifications = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
    vpn = Store.value.settings.vpnWanted && VpnService.prepare(ctx) == null,
    admin = AdminReceiver.isActive(ctx)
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

fun showResult(ctx: Context, r: EditResult) {
    val msg = when (r) {
        EditResult.Applied -> "C'est fait ✅"
        is EditResult.Scheduled -> "Assouplissement programmé pour ${Day.dateTime(r.applyAt)}. Tu peux encore l'annuler d'ici là."
        is EditResult.Refused -> r.why
    }
    Toast.makeText(ctx, msg, Toast.LENGTH_LONG).show()
}

@Composable
fun ProtectionPanel(compact: Boolean = false) {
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

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        PermRow(
            "📊", "Accès à l'utilisation",
            "Pour analyser ton historique et mesurer ton temps d'écran.",
            st.usage, required = true
        ) { openUsageSettings(ctx) }

        PermRow(
            "🛡️", "Service d'accessibilité",
            "Le gardien : applique les limites, bloque les apps et les sites. Indispensable.",
            st.accessibility, required = true,
            extra = if (!st.accessibility) "Option grisée ? Ouvre « Infos de l'appli » > menu ⋮ > « Autoriser les paramètres restreints », puis reviens ici." else null,
            extraAction = if (!st.accessibility) ({ openAppDetails(ctx) }) else null
        ) { openAccessibilitySettings(ctx) }

        PermRow(
            "🔔", "Notifications",
            "Bilans, alertes « plus que 5 min », paliers franchis.",
            st.notifications, required = false
        ) {
            if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        PermRow(
            "🌐", "Filtre web (tous navigateurs)",
            "Coupe les catégories de sites bloquées dans Chrome, Firefox, Samsung et toutes les autres apps.",
            st.vpn, required = false,
            okLabel = "Actif",
            extra = if (state.settings.vpnWanted && !st.vpn && app.declic.service.VpnWatch.otherVpnActive(ctx))
                "Mode compatible VPN : un autre VPN (NordVPN...) est actif. Les sites restent bloqués dans les navigateurs surveillés, les autres navigateurs sont fermés. Le filtre revient quand tu coupes ton VPN. Le réactiver maintenant couperait ton autre VPN."
            else null
        ) {
            if (st.vpn) {
                showResult(ctx, Policy.submitVpnOff())
            } else {
                val i = VpnService.prepare(ctx)
                if (i == null) {
                    Store.update { it.copy(settings = it.settings.copy(vpnWanted = true)) }
                    DnsVpnService.start(ctx)
                    refresh++
                } else vpnLauncher.launch(i)
            }
        }

        if (!compact || st.admin) PermRow(
            "🔒", "Anti-désinstallation",
            "Android exigera de désactiver cette protection avant de pouvoir supprimer Déclic.",
            st.admin, required = false
        ) {
            if (!st.admin) {
                val i = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(ctx))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Empêche de supprimer Déclic sur un coup de tête pendant ton programme.")
                adminLauncher.launch(i)
            }
        }
    }
}

@Composable
fun PermRow(
    emoji: String,
    title: String,
    desc: String,
    ok: Boolean,
    required: Boolean,
    okLabel: String = "Activé",
    extra: String? = null,
    extraAction: (() -> Unit)? = null,
    onClick: () -> Unit
) {
    DCard(onClick = onClick, padding = 16.dp, highlight = required && !ok) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp)).background(DC.Surface2),
                contentAlignment = Alignment.Center
            ) { Text(emoji, fontSize = 22.sp) }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, fontWeight = FontWeight.SemiBold)
                    if (required && !ok) {
                        Spacer(Modifier.width(8.dp))
                        Pill("requis", DC.Coral)
                    }
                }
                Text(desc, style = MaterialTheme.typography.bodySmall, color = DC.TextDim)
            }
            Spacer(Modifier.width(10.dp))
            if (ok) {
                Box(Modifier.size(28.dp).clip(CircleShape).background(DC.Mint), contentAlignment = Alignment.Center) {
                    Text("✓", color = DC.Bg, fontWeight = FontWeight.Black)
                }
            } else {
                Text("Activer", color = DC.Violet, fontWeight = FontWeight.Bold)
            }
        }
        if (extra != null) {
            Spacer(Modifier.height(10.dp))
            Text(
                extra,
                style = MaterialTheme.typography.bodySmall,
                color = DC.Amber,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(DC.Amber.copy(alpha = 0.08f))
                    .then(if (extraAction != null) Modifier.clickable(onClick = extraAction) else Modifier)
                    .padding(10.dp)
            )
        }
        if (ok && okLabel != "Activé") {
            Spacer(Modifier.height(4.dp))
        }
    }
}
