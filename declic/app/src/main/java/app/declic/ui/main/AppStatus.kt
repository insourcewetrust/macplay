package app.declic.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

/** Résumé lisible d'une app : un statut, une barre, une phrase. */
data class AppSummary(
    val blocked: Boolean,
    val headline: String,
    val progress: Float,
    val line: String?,
    val warn: Boolean
)

fun summarize(s: AppState, l: AppLimit, usage: DayUsage): AppSummary {
    val appMs = usage.appMs[l.pkg] ?: 0L
    val opens = Store.opensToday(l.pkg)
    val essential = l.pkg in s.settings.essentials || l.pkg in s.settings.excluded
    val v = Policy.evaluateApp(s, l.pkg, l.category, appMs, usage.totalMs, opens, essential)
    val gauges = Policy.gauges(s, l, appMs, opens)
    val time = gauges.filter { !it.isCount }
    val opensG = gauges.firstOrNull { it.isCount }

    if (v is Verdict.Block) {
        val line = when (v.reason) {
            BlockReason.DAILY -> "Tes ${fmtMs(time.firstOrNull { it.label == "Aujourd'hui" }?.limit ?: 0)} du jour sont utilisées"
            BlockReason.OPENS -> "Tes ${opensG?.limit ?: 0} ouvertures du jour sont utilisées"
            BlockReason.WEEKLY -> "L'enveloppe de la semaine est utilisée"
            BlockReason.MONTHLY -> "L'enveloppe du mois est utilisée"
            BlockReason.BUDGET -> "Ton budget d'écran du jour est atteint"
            BlockReason.SCHEDULE -> "Plage sans écran en cours"
            BlockReason.FOCUS -> "Session focus en cours"
            BlockReason.BLOCKED_APP -> "En pause pendant tout le programme"
            else -> null
        }
        return AppSummary(true, Policy.blockedLabel(s, v.reason), 1f, line, false)
    }

    val binding = time.minByOrNull { it.leftMs }
    val remaining = (v as? Verdict.Limited)?.remainingMs
    val headline = when {
        remaining != null -> "${fmtMs(remaining)} restantes"
        opensG != null -> "${(opensG.limit - opensG.used).coerceAtLeast(0)} ouvertures"
        else -> "Libre"
    }
    val opensLeft: Int? = opensG?.let { (it.limit - it.used).coerceAtLeast(0).toInt() }
    val line = when {
        opensLeft == 0 -> "Dernière ouverture du jour en cours"
        remaining != null && (binding == null || remaining < binding.leftMs - 30_000L) -> "Limité par ton budget d'écran du jour"
        binding?.label == "Semaine" -> "Limité par l'enveloppe de la semaine"
        binding?.label == "Mois" -> "Limité par l'enveloppe du mois"
        opensLeft != null && remaining != null -> "Encore $opensLeft ouverture${if (opensLeft > 1) "s" else ""} possible${if (opensLeft > 1) "s" else ""}"
        else -> null
    }
    val progress = gauges.maxOfOrNull { it.ratio } ?: 0f
    val warn = (remaining != null && remaining < 5 * 60_000L) || opensLeft == 0
    return AppSummary(false, headline, progress, line, warn)
}

@Composable
fun AppStatusRow(s: AppState, l: AppLimit, usage: DayUsage, onClick: (() -> Unit)? = null) {
    val sum = summarize(s, l, usage)
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(l.pkg, l.label, 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(l.label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1)
                Spacer(Modifier.width(8.dp))
                if (sum.blocked) Tag(sum.headline, C.over, C.overSoft)
                else Text(sum.headline, style = MaterialTheme.typography.titleSmall, color = if (sum.warn) C.warn else C.ink)
            }
            Spacer(Modifier.height(10.dp))
            ProgressLine(sum.progress, color = if (sum.blocked) C.over else null)
            if (sum.line != null) {
                Spacer(Modifier.height(6.dp))
                Text(sum.line, style = MaterialTheme.typography.bodySmall, color = if (sum.blocked) C.inkSoft else if (sum.warn) C.warn else C.inkSoft, maxLines = 1)
            }
        }
    }
}

/** Détail complet des jauges, pour la fiche d'une app. */
@Composable
fun GaugeRows(s: AppState, l: AppLimit, usage: DayUsage) {
    val appMs = usage.appMs[l.pkg] ?: 0L
    val gauges = Policy.gauges(s, l, appMs, Store.opensToday(l.pkg))
    gauges.forEachIndexed { i, g ->
        if (i > 0) app.declic.ui.components.Hairline()
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when (g.label) { "Aujourd'hui" -> "Temps aujourd'hui"; "Ouvertures" -> "Ouvertures aujourd'hui"; "Semaine" -> "Enveloppe de la semaine"; else -> "Enveloppe du mois" },
                    style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f)
                )
                Text(
                    if (g.isCount) "${g.used} sur ${g.limit}" else "${fmtMs(g.used)} sur ${fmtMs(g.limit)}",
                    style = MaterialTheme.typography.labelMedium, color = if (g.exhausted) C.over else C.inkSoft
                )
            }
            Spacer(Modifier.height(8.dp))
            ProgressLine(g.ratio, height = 4.dp)
            Spacer(Modifier.height(6.dp))
            Text("Se recharge ${g.reset}", style = MaterialTheme.typography.bodySmall, color = C.inkFaint)
        }
    }
}
