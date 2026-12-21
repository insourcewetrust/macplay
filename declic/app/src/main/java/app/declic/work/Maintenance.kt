package app.declic.work

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.declic.MainActivity
import app.declic.R
import app.declic.data.Day
import app.declic.data.History
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtMin
import app.declic.logic.Badges
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.service.DnsVpnService
import java.util.concurrent.TimeUnit

object Notifier {
    private const val COACH = "coach"
    private const val ALERTS = "alerts"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(COACH, "Coach Déclic", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Bilan du matin, bilan du soir, paliers et badges"
        })
        nm.createNotificationChannel(NotificationChannel(ALERTS, "Alertes de limite", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Préviens quand il reste peu de temps sur une app"
        })
    }

    private fun can(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun open(ctx: Context): PendingIntent = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    private fun post(ctx: Context, channel: String, id: Int, title: String, text: String) {
        if (!can(ctx)) return
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open(ctx))
            .setAutoCancel(true)
            .build()
        runCatching { NotificationManagerCompat.from(ctx).notify(id, n) }
    }

    fun coach(ctx: Context, id: Int, title: String, text: String) = post(ctx, COACH, id, title, text)
    fun alert(ctx: Context, id: Int, title: String, text: String) = post(ctx, ALERTS, id, title, text)
}

object Maintenance {
    fun schedule(ctx: Context) {
        val req = PeriodicWorkRequestBuilder<MaintenanceWorker>(1, TimeUnit.HOURS).build()
        WorkManager.getInstance(ctx).enqueueUniquePeriodicWork("declic-maintenance", ExistingPeriodicWorkPolicy.KEEP, req)
    }

    /** Tâche de fond : historique, paliers, changements en attente, badges, bilans. */
    @Synchronized
    fun run(ctx: Context, notify: Boolean) {
        Services.init(ctx)
        if (!Store.value.settings.onboardingDone) return
        val before = Store.value.program
        History.snapshot()
        val today = Day.today()
        val msgs = mutableListOf<String>()
        Store.update { s0 ->
            var s = Policy.applyDue(s0, System.currentTimeMillis())
            val (s1, calib) = ProgramEngine.calibrate(s, today)
            s = s1
            calib?.let { msgs += it }
            val (s2, evalMsgs) = ProgramEngine.evaluate(s, today)
            s = s2
            msgs += evalMsgs
            val earned = ProgramEngine.newBadges(s, today)
            if (earned.isNotEmpty()) {
                val now = System.currentTimeMillis()
                s = s.copy(badges = s.badges + earned.associateWith { now })
                earned.mapNotNull { Badges.def(it) }.forEach { msgs += "Nouveau badge ${it.emoji} ${it.title} : ${it.desc}" }
            }
            s
        }

        val s = Store.value
        val after = s.program
        if (before?.calibrated == true && after != null && after.baselineMinutes != before.baselineMinutes) {
            msgs += "Ton point de départ tient maintenant compte des apps que tu as exclues : ${fmtMin(after.baselineMinutes)} par jour. " +
                "Ton budget actuel est de ${fmtMin(ProgramEngine.budget(after))}."
        }
        if (s.settings.vpnWanted && !DnsVpnService.running && VpnService.prepare(ctx) == null) {
            DnsVpnService.start(ctx)
        } else if (s.settings.vpnWanted && !DnsVpnService.running) {
            app.declic.service.VpnWatch.restore(ctx)
        } else if (!s.settings.vpnWanted && DnsVpnService.running) {
            DnsVpnService.stop(ctx)
        }
        msgs.forEachIndexed { i, m -> Notifier.coach(ctx, 2000 + i, "Déclic", m) }
        app.declic.ui.widget.StatusWidget.refresh(ctx)
        if (!notify) return

        val hour = Day.hour()
        val p = s.program
        if (p != null && hour >= s.settings.morningHour && hour < 12 && s.settings.lastMorningDay != today) {
            val y = s.history.firstOrNull { it.epochDay == today - 1 }
            val b = ProgramEngine.budget(p)
            val txt = buildString {
                append("Budget du jour : ${fmtMin(b)}.")
                if (y != null) {
                    append(" Hier : ${fmtMin(y.totalMinutes)}")
                    append(if (y.totalMinutes <= (y.budget ?: b)) ", objectif tenu 💪" else ", on fait mieux aujourd'hui.")
                }
                val st = ProgramEngine.streak(s, today)
                if (st >= 2) append(" Série en cours : $st jours 🔥")
            }
            Notifier.coach(ctx, 1001, "Bonjour${if (s.profile.firstName.isNotBlank()) " ${s.profile.firstName}" else ""} ☀️", txt)
            Store.update { it.copy(settings = it.settings.copy(lastMorningDay = today)) }
        }
        if (hour >= s.settings.eveningHour && s.settings.lastEveningDay != today && s.checkins.none { it.epochDay == today }) {
            Notifier.coach(ctx, 1002, "Ton bilan du soir 🌙", "30 secondes pour noter ta journée. C'est comme ça qu'on voit le chemin parcouru.")
            Store.update { it.copy(settings = it.settings.copy(lastEveningDay = today)) }
        }
    }
}

class MaintenanceWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        runCatching { Maintenance.run(applicationContext, notify = true) }
        return Result.success()
    }
}
