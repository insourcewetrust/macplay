package app.declic.service

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.VpnService
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.declic.MainActivity
import app.declic.R
import app.declic.data.Store

/**
 * Cohabitation avec un autre VPN (NordVPN, Proton...). Android n'accepte qu'un VPN à la fois :
 * - quand l'autre VPN démarre, Déclic passe en "mode compatible" (barre d'adresse uniquement,
 *   navigateurs non surveillables bloqués) ;
 * - quand l'autre VPN s'arrête, Déclic relance son filtre tout seul si Android le permet,
 *   sinon il propose de le réactiver en un geste.
 */
object VpnWatch {
    const val EXTRA_ENABLE_VPN = "enable_vpn"
    private const val NOTIF_ID = 3002
    private var registered = false

    fun otherVpnActive(ctx: Context): Boolean {
        if (DnsVpnService.running) return false
        val cm = ctx.getSystemService(ConnectivityManager::class.java)
        return cm.allNetworks.any { n -> cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true }
    }

    fun register(ctx: Context) {
        if (registered) return
        registered = true
        val app = ctx.applicationContext
        val cm = app.getSystemService(ConnectivityManager::class.java)
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_VPN)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_NOT_VPN)
            .build()
        runCatching {
            cm.registerNetworkCallback(req, object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) {
                    // Laisse le temps au système de finir la déconnexion.
                    Handler(Looper.getMainLooper()).postDelayed({ restore(app) }, 1_500)
                }
            })
        }
    }

    fun restore(ctx: Context) {
        if (!Store.value.settings.vpnWanted || DnsVpnService.running || otherVpnActive(ctx)) return
        if (VpnService.prepare(ctx) == null) {
            DnsVpnService.start(ctx)
            NotificationManagerCompat.from(ctx).cancel(NOTIF_ID)
            return
        }
        val pi = PendingIntent.getActivity(
            ctx, 31,
            Intent(ctx, MainActivity::class.java).putExtra(EXTRA_ENABLE_VPN, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val n = NotificationCompat.Builder(ctx, "alerts")
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("Ton autre VPN est coupé")
            .setContentText("Touche ici pour réactiver le filtre web de Déclic.")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(NOTIF_ID, n) }
    }
}
