package app.declic.ui.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import app.declic.MainActivity
import app.declic.R
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.BlockReason
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.logic.Verdict

/**
 * Widget d'écran d'accueil : on voit d'un coup d'œil quelles apps sont encore ouvrables,
 * combien de temps il reste, et lesquelles sont fermées pour aujourd'hui.
 * (Android ne permet pas de modifier l'icône des autres apps, d'où ce widget.)
 */
class StatusWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        refresh(context)
    }

    companion object {
        private const val MAX_ROWS = 6
        @Volatile
        private var last = 0L

        private val ROWS = intArrayOf(R.id.row1, R.id.row2, R.id.row3, R.id.row4, R.id.row5, R.id.row6)
        private val ICONS = intArrayOf(R.id.icon1, R.id.icon2, R.id.icon3, R.id.icon4, R.id.icon5, R.id.icon6)
        private val NAMES = intArrayOf(R.id.name1, R.id.name2, R.id.name3, R.id.name4, R.id.name5, R.id.name6)
        private val STATUS = intArrayOf(R.id.status1, R.id.status2, R.id.status3, R.id.status4, R.id.status5, R.id.status6)

        private const val RED = 0xFFE5826A.toInt()
        private const val AMBER = 0xFFE2A957.toInt()
        private const val MINT = 0xFF7DC59E.toInt()

        private fun short(r: BlockReason): String = when (r) {
            BlockReason.DAILY -> "fini aujourd'hui"
            BlockReason.OPENS -> "plus d'ouverture"
            BlockReason.WEEKLY -> "jusqu'à lundi"
            BlockReason.MONTHLY -> "jusqu'au mois pro"
            BlockReason.BUDGET -> "budget épuisé"
            BlockReason.SCHEDULE, BlockReason.FOCUS -> "en pause"
            else -> "bloquée"
        }

        fun refresh(ctx: Context, force: Boolean = true) {
            val now = System.currentTimeMillis()
            if (!force && now - last < 60_000) return
            last = now
            runCatching { update(ctx.applicationContext) }
        }

        private fun update(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, StatusWidget::class.java))
            if (ids.isEmpty()) return
            Services.init(ctx)
            val s = Store.value
            val repo = Services.usage
            val u = repo.today()
            val f = ProgramEngine.factor(s.program)
            val views = RemoteViews(ctx.packageName, R.layout.widget_status)

            val sched = Policy.activeSchedule(s, System.currentTimeMillis())
            val header = when {
                System.currentTimeMillis() < s.focusUntil -> "🎧 Session focus en cours"
                sched != null -> "${sched.emoji} ${sched.name} jusqu'à ${fmtClock(sched.end)}"
                else -> "Ce que tu peux encore ouvrir aujourd'hui"
            }
            views.setTextViewText(R.id.header, header)
            val p = s.program
            if (p != null) {
                val left = ProgramEngine.budget(p) - (u.totalMs / 60_000L).toInt()
                views.setTextViewText(R.id.budget, if (left >= 0) "reste ${fmtMin(left)}" else "budget dépassé")
                views.setTextColor(R.id.budget, if (left >= 0) MINT else RED)
            } else views.setTextViewText(R.id.budget, "")

            data class Row(val pkg: String, val label: String, val status: String, val color: Int, val rank: Int)
            val rows = s.limits.map { l ->
                val opens = Store.opensToday(l.pkg)
                val essential = l.pkg in s.settings.essentials || l.pkg in s.settings.excluded
                val v = Policy.evaluateApp(s, l.pkg, l.category, u.appMs[l.pkg] ?: 0L, u.totalMs, opens, essential)
                val opensLeft = l.currentOpens(f)?.let { (it - opens).coerceAtLeast(0) }
                when (v) {
                    is Verdict.Block -> Row(l.pkg, l.label, Policy.blockedLabel(s, v.reason), RED, 0)
                    is Verdict.Limited -> {
                        val txt = fmtMs(v.remainingMs) + (opensLeft?.let { " · $it ouv." } ?: "")
                        Row(l.pkg, l.label, txt, if (v.remainingMs < 5 * 60_000L || opensLeft == 1) AMBER else MINT, 1)
                    }
                    Verdict.Allow -> Row(l.pkg, l.label, opensLeft?.let { "$it ouv." } ?: "libre", MINT, 2)
                }
            }.sortedWith(compareBy<Row> { it.rank }.thenBy { it.label.lowercase() })

            for (i in 0 until MAX_ROWS) {
                val r = rows.getOrNull(i)
                if (r == null) {
                    views.setViewVisibility(ROWS[i], View.GONE)
                    continue
                }
                views.setViewVisibility(ROWS[i], View.VISIBLE)
                views.setTextViewText(NAMES[i], r.label)
                views.setTextViewText(STATUS[i], r.status)
                views.setTextColor(STATUS[i], r.color)
                runCatching { ctx.packageManager.getApplicationIcon(r.pkg).toBitmap(64, 64) }.getOrNull()
                    ?.let { views.setImageViewBitmap(ICONS[i], it) }
            }
            views.setViewVisibility(R.id.empty, if (rows.isEmpty()) View.VISIBLE else View.GONE)

            val open = PendingIntent.getActivity(
                ctx, 10, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
            views.setOnClickPendingIntent(R.id.widget_root, open)
            mgr.updateAppWidget(ids, views)
        }
    }
}
