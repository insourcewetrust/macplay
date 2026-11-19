package app.declic.service

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.VpnService
import app.declic.data.Services
import app.declic.data.Store
import app.declic.work.Maintenance

/** Administrateur de l'appareil : Android exige de le désactiver avant toute désinstallation. */
class AdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Désactiver cette protection, c'est rompre ton engagement envers toi-même. Tu es sûr ?"

    companion object {
        fun component(ctx: Context) = ComponentName(ctx, AdminReceiver::class.java)
        fun isActive(ctx: Context): Boolean =
            ctx.getSystemService(DevicePolicyManager::class.java).isAdminActive(component(ctx))
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        Services.init(context)
        if (Store.value.settings.vpnWanted && VpnService.prepare(context) == null) {
            DnsVpnService.start(context)
        }
        Maintenance.schedule(context)
    }
}
