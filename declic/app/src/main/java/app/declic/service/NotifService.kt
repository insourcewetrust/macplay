package app.declic.service

import android.content.ComponentName
import android.content.Context
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import app.declic.data.Services
import app.declic.data.Store
import app.declic.logic.Policy
import app.declic.logic.Verdict

/**
 * Met en sommeil les notifications des apps bloquées : pas de tentation inutile.
 * Elles reviennent d'elles-mêmes quand l'app redevient accessible (demain, lundi,
 * fin de la plage sans écran...). Pour une app bloquée tout le programme, elles sont retirées.
 */
class NotifService : NotificationListenerService() {

    companion object {
        @Volatile
        private var instance: NotifService? = null

        fun isEnabled(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        fun component(ctx: Context) = ComponentName(ctx, NotifService::class.java)

        /** À appeler quand un blocage commence : range les notifications déjà affichées. */
        fun sweep() {
            instance?.let { svc -> runCatching { svc.activeNotifications?.forEach { svc.handle(it) } } }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        Services.init(this)
        instance = this
        sweep()
    }

    override fun onListenerDisconnected() {
        instance = null
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let { handle(it) }
    }

    private fun handle(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg == packageName || sbn.isOngoing) return
        val s = Store.value
        if (!s.settings.onboardingDone) return
        if (pkg in s.settings.essentials || pkg in s.settings.excluded) return
        val repo = Services.usage
        // Toutes les apps qui distraient (pas seulement celles avec une limite) : budget du jour,
        // plage sans écran ou focus peuvent aussi les bloquer.
        val u = repo.today()
        // Une notification pousse à une nouvelle ouverture : on évalue cette ouverture-là.
        val v = Policy.evaluateApp(s, pkg, repo.category(pkg), u.appMs[pkg] ?: 0L, u.totalMs, Store.opensToday(pkg) + 1, false)
        if (v !is Verdict.Block) return
        val now = System.currentTimeMillis()
        val until = Policy.blockedUntil(s, v.reason, now)
        runCatching {
            if (until != null && until > now) snoozeNotification(sbn.key, until - now + 60_000L)
            else cancelNotification(sbn.key)
        }
        Store.update { st -> st.copy(today = st.today.copy(hiddenNotifs = st.today.hiddenNotifs + 1)) }
    }
}
