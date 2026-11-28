package app.declic.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import app.declic.data.DayUsage
import app.declic.data.Store
import app.declic.data.fmtMs
import app.declic.logic.BlockReason
import app.declic.logic.Policy
import app.declic.logic.Verdict
import app.declic.model.AppLimit
import app.declic.model.AppState
import app.declic.ui.components.AppIcon
import app.declic.ui.components.ProgressLine
import app.declic.ui.components.Tag
import app.declic.ui.theme.C

/**
 * Statut précis d'une app limitée, calculé par les mêmes règles que le gardien :
 * ce qui bloque, jusqu'à quand, et toutes les jauges (jour, ouvertures, semaine, mois).
 */
@Composable
fun AppStatusRow(s: AppState, l: AppLimit, usage: DayUsage, onClick: (() -> Unit)? = null) {
    val appMs = usage.appMs[l.pkg] ?: 0L
    val opens = Store.opensToday(l.pkg)
    val essential = l.pkg in s.settings.essentials || l.pkg in s.settings.excluded
    val v = Policy.evaluateApp(s, l.pkg, l.category, appMs, usage.totalMs, opens, essential)
    val gauges = Policy.gauges(s, l, appMs, opens)
    val main = gauges.maxByOrNull { it.ratio }
    val timeLeft = gauges.filter { !it.isCount }.minOfOrNull { it.leftMs }

    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(l.pkg, l.label, 40.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                when (v) {
                    is Verdict.Block -> Tag(Policy.blockedLabel(s, v.reason), C.over, C.overSoft)
                    is Verdict.Limited -> Text("reste ${fmtMs(v.remainingMs)}", style = MaterialTheme.typography.labelMedium, color = if (v.remainingMs < 5 * 60_000L) C.warn else C.inkSoft)
                    Verdict.Allow -> Text("libre", style = MaterialTheme.typography.labelMedium, color = C.inkSoft)
                }
            }
            if (v is Verdict.Block || main != null) {
                Spacer(Modifier.height(8.dp))
                ProgressLine(if (v is Verdict.Block) 1f else main!!.ratio, color = if (v is Verdict.Block) C.over else null)
            }
            if (gauges.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                val soft = C.inkSoft
                val over = C.over
                Text(
                    buildAnnotatedString {
                        gauges.forEachIndexed { i, g ->
                            if (i > 0) withStyle(SpanStyle(color = soft)) { append("  ·  ") }
                            val txt = if (g.isCount) "${g.used}/${g.limit} ouvertures" else "${g.label} ${fmtMs(g.used)} / ${fmtMs(g.limit)}"
                            withStyle(if (g.exhausted) SpanStyle(color = over, fontWeight = FontWeight.SemiBold) else SpanStyle(color = soft)) { append(txt) }
                        }
                    },
                    style = MaterialTheme.typography.bodySmall
                )
            }
            // Ce qui bloque ou limite sans être une jauge de l'app (budget global, plage, focus, blocage total).
            val extra = when {
                v is Verdict.Block && v.reason in setOf(BlockReason.BUDGET, BlockReason.SCHEDULE, BlockReason.FOCUS, BlockReason.BLOCKED_APP) -> v.detail
                v is Verdict.Limited && (timeLeft == null || v.remainingMs < timeLeft - 30_000L) -> "Limité par ton budget d'écran du jour."
                else -> null
            }
            if (extra != null) {
                Spacer(Modifier.height(4.dp))
                Text(extra, style = MaterialTheme.typography.bodySmall, color = if (v is Verdict.Block) C.over else C.inkSoft, maxLines = 2)
            }
        }
        if (onClick != null) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = C.inkFaint, modifier = Modifier.size(20.dp))
        }
    }
}
