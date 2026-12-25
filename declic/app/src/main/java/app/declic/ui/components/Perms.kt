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
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.Policy
import app.declic.service.AdminReceiver
import app.declic.service.DnsVpnService
import app.declic.service.GuardService
import app.declic.service.NotifService
import app.declic.service.VpnWatch

/** État des autorisations Android dont Déclic a besoin. */
data class PermStatus(
    val usage: Boolean,
    val accessibility: Boolean,
    val notifications: Boolean,
    val vpn: Boolean,
    val admin: Boolean,
    val notifListener: Boolean,
    /** Le filtre web est voulu mais un autre VPN occupe la place. */
    val vpnCompat: Boolean = false
) {
    val required: Boolean get() = usage && accessibility
    val optionalMissing: Int get() = listOf(notifications, vpn || vpnCompat, admin, notifListener).count { !it }
}

fun permStatus(ctx: Context): PermStatus {
    val vpn = Store.value.settings.vpnWanted && VpnService.prepare(ctx) == null
    return PermStatus(
        usage = Services.usage.hasPermission(),
        accessibility = GuardService.isEnabled(ctx),
        notifications = Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        vpn = vpn,
        admin = AdminReceiver.isActive(ctx),
        notifListener = NotifService.isEnabled(ctx),
        vpnCompat = Store.value.settings.vpnWanted && !vpn && VpnWatch.otherVpnActive(ctx)
    )
}

private fun open(ctx: Context, action: String, data: Uri? = null) {
    runCatching { ctx.startActivity(Intent(action, data).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

/** Les gestes possibles depuis la page Protection. */
class PermActions(
    val status: PermStatus,
    val openUsage: () -> Unit,
    val openAccessibility: () -> Unit,
    val openAppInfo: () -> Unit,
    val askNotifications: () -> Unit,
    val openNotifListener: () -> Unit,
    val toggleWebFilter: () -> Unit,
    val askAdmin: () -> Unit
)

@Composable
fun rememberPermActions(): PermActions {
    val ctx = LocalContext.current
    val resume = rememberResumeTick()
    var refresh by remember { mutableIntStateOf(0) }
    val state by Store.state.collectAsStateWithLifecycle()
    val st = remember(resume, refresh, state.settings.vpnWanted) { permStatus(ctx) }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh++ }
    val vpn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) startFilter(ctx)
        refresh++
    }
    val admin = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { refresh++ }
    return PermActions(
        status = st,
        openUsage = { open(ctx, Settings.ACTION_USAGE_ACCESS_SETTINGS) },
        openAccessibility = { open(ctx, Settings.ACTION_ACCESSIBILITY_SETTINGS) },
        openAppInfo = { open(ctx, Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${ctx.packageName}")) },
        askNotifications = { if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS) },
        openNotifListener = { open(ctx, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) },
        toggleWebFilter = {
            if (st.vpn) showResult(Policy.submitVpnOff())
            else {
                val i = VpnService.prepare(ctx)
                if (i == null) startFilter(ctx) else vpn.launch(i)
                refresh++
            }
        },
        askAdmin = {
            if (!st.admin) admin.launch(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, AdminReceiver.component(ctx))
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Empêche de supprimer Déclic sur un coup de tête pendant ton programme.")
            )
        }
    )
}

private fun startFilter(ctx: Context) {
    Store.update { it.copy(settings = it.settings.copy(vpnWanted = true)) }
    DnsVpnService.start(ctx)
}

/** Incrémente à chaque retour au premier plan (pour rafraîchir l'état des permissions). */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}
