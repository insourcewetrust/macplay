package app.declic.ui.main

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.declic.data.Day
import app.declic.data.DayUsage
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtDuration
import app.declic.data.fmtMin
import app.declic.data.fmtMs
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.Schedule
import app.declic.model.WebCategory
import app.declic.model.WebLimit
import app.declic.ui.components.AppIcon
import app.declic.ui.components.DCard
import app.declic.ui.components.GhostButton
import app.declic.ui.components.Pill
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.showResult
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC

@Composable
fun LimitsScreen(usage: DayUsage) {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val f = ProgramEngine.factor(s.program)
    var editApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    var picking by remember { mutableStateOf(false) }
    var editWeb by remember { mutableStateOf<WebLimit?>(null) }
    var editSched by remember { mutableStateOf<Schedule?>(null) }
    var newSched by remember { mutableStateOf(false) }
    var strict by remember { mutableStateOf(false) }
    var essentials by remember { mutableStateOf(false) }
    var excludedOpen by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
    ) {
        Spacer(Modifier.height(16.dp))
        Text("Tes règles", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(4.dp))
        Text("Durcir : immédiat. Assouplir : après ${delayLabel(s.profile.pace.increaseDelayHours)} de réflexion.", style = Caption)
        Spacer(Modifier.height(16.dp))

        // Mode Béton
        if (Policy.isStrict(s, now)) {
            DCard(highlight = true) {
                Text("🧱 Mode Béton actif", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Encore ${fmtDuration(s.settings.strictUntil - now)}, jusqu'au ${Day.dateTime(s.settings.strictUntil)}. Tes règles ne peuvent que se durcir.", color = DC.TextDim)
                Spacer(Modifier.height(10.dp))
                GhostButton("Prolonger") { strict = true }
            }
        } else {
            DCard(onClick = { strict = true }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("🧱", fontSize = 28.sp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Activer le Mode Béton", fontWeight = FontWeight.Bold)
                        Text("Plus aucun retour en arrière possible pendant une durée choisie.", style = Caption)
                    }
                }
            }
        }

        // Changements en attente
        if (s.pending.isNotEmpty()) {
            SectionTitle("⏳ En attente", Modifier.padding(top = 14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                s.pending.sortedBy { it.applyAt }.forEach { c ->
                    DCard(padding = 14.dp) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(c.title, fontWeight = FontWeight.SemiBold)
                                Text("S'appliquera dans ${fmtDuration(c.applyAt - now)}", style = Caption)
                            }
                            Text("Annuler", color = DC.Mint, fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(8.dp).then(Modifier.clickableNoRipple { Policy.cancelPending(c.id) }))
                        }
                    }
                }
            }
        }

        // Budget global
        SectionTitle("🎯 Budget quotidien total", Modifier.padding(top = 14.dp))
        DCard {
            val p = s.program
            if (p != null) {
                Text("${fmtMin(ProgramEngine.budget(p))} par jour cette semaine", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Text("Il baisse automatiquement chaque semaine réussie jusqu'à ${fmtMin(p.targetMinutes)}.", style = Caption)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Bloquer les apps qui distraient une fois le budget atteint", fontWeight = FontWeight.SemiBold)
                        Text("Les apps essentielles restent accessibles", style = Caption)
                    }
                    Switch(
                        checked = s.settings.totalBudgetEnforced,
                        onCheckedChange = { showResult(ctx, Policy.submitTotalBudget(it)) },
                        colors = SwitchDefaults.colors(checkedTrackColor = DC.Violet, uncheckedTrackColor = DC.Surface2)
                    )
                }
            } else {
                Text("Pas de programme en cours.", color = DC.TextDim)
            }
        }

        // Apps
        SectionTitle("📱 Apps", Modifier.padding(top = 14.dp), action = "+ Ajouter", onAction = { picking = true })
        if (s.limits.isEmpty()) Text("Aucune app limitée pour l'instant.", color = DC.TextDim)
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            s.limits.sortedBy { it.label.lowercase() }.forEach { l ->
                DCard(padding = 14.dp, onClick = { editApp = l.pkg to l.label }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(l.pkg, l.label, 42.dp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(l.label, fontWeight = FontWeight.SemiBold)
                            val d = l.currentDaily(f)
                            val parts = buildList {
                                when (d) {
                                    0 -> add("⛔ bloquée")
                                    null -> {}
                                    else -> add("${fmtMin(d)}/j")
                                }
                                l.currentOpens(f)?.let { add("$it ouv.") }
                                l.currentWeekly(f)?.let { if (d != 0) add("${fmtMin(it)}/sem") }
                                if (l.intentionPause) add("🫁")
                            }
                            Text(parts.joinToString("  ·  "), style = Caption)
                            if (l.finalDaily != null && l.finalDaily > 0 && d != null && d > l.finalDaily) {
                                Text("Objectif final : ${fmtMin(l.finalDaily)}/j", style = Caption, color = DC.Mint)
                            }
                        }
                        Text(fmtMs(usage.appMs[l.pkg] ?: 0L), style = Caption)
                    }
                }
            }
        }

        // Web
        SectionTitle("🌐 Sites web", Modifier.padding(top = 14.dp))
        DCard {
            WebCategory.entries.forEachIndexed { i, c ->
                val w = s.web.firstOrNull { it.category == c }
                Row(
                    Modifier.fillMaxWidth().padding(vertical = 8.dp).then(Modifier.clickableNoRipple { editWeb = w ?: WebLimit(c, finalDaily = 30, enabled = false) }),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(c.emoji, fontSize = 22.sp)
                    Spacer(Modifier.width(12.dp))
                    Text(c.label, modifier = Modifier.weight(1f), fontWeight = FontWeight.Medium)
                    when {
                        w == null || !w.enabled -> Text("libre", style = Caption)
                        w.current(f) == 0 -> Pill("bloqué", DC.Coral)
                        else -> Pill("${fmtMin(w.current(f))}/j", DC.Mint)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                if (s.settings.vpnWanted) "Filtre web actif : blocage dans tous les navigateurs et toutes les apps."
                else "Astuce : active le filtre web dans l'onglet Moi pour bloquer ces sites partout, même hors navigateur.",
                style = Caption
            )
        }

        // Plages
        SectionTitle("🕰️ Plages sans écran", Modifier.padding(top = 14.dp), action = "+ Ajouter", onAction = { newSched = true })
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            s.schedules.forEach { sc ->
                DCard(padding = 14.dp, onClick = { editSched = sc }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(sc.emoji, fontSize = 24.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sc.name, fontWeight = FontWeight.SemiBold)
                            Text("${fmtClock(sc.start)} → ${fmtClock(sc.end)}  ·  ${daysLabel(sc.days)}", style = Caption)
                        }
                        Switch(
                            checked = sc.enabled,
                            onCheckedChange = { showResult(ctx, Policy.submitSchedule(sc.copy(enabled = it))) },
                            colors = SwitchDefaults.colors(checkedTrackColor = DC.Violet, uncheckedTrackColor = DC.Surface2)
                        )
                    }
                }
            }
        }

        // Utilitaires exclues du temps d'écran
        SectionTitle("🧭 Ne comptent pas", Modifier.padding(top = 14.dp), action = "Gérer", onAction = { excludedOpen = true })
        DCard(onClick = { excludedOpen = true }) {
            Text(
                s.settings.excluded.take(8).joinToString(", ") { Services.usage.label(it) }.ifBlank { "Aucune app exclue" } +
                    if (s.settings.excluded.size > 8) "..." else "",
                color = DC.TextDim
            )
            Spacer(Modifier.height(4.dp))
            Text("GPS, musique, appels... : ni comptées dans ton temps d'écran, ni bloquées.", style = Caption)
        }

        // Essentielles
        SectionTitle("✅ Toujours accessibles", Modifier.padding(top = 14.dp), action = "Gérer", onAction = { essentials = true })
        DCard {
            Text(
                s.settings.essentials.take(8).joinToString(", ") { Services.usage.label(it) }.ifBlank { "Aucune" } +
                    if (s.settings.essentials.size > 8) "..." else "",
                color = DC.TextDim
            )
            Spacer(Modifier.height(4.dp))
            Text("Jamais bloquées, même pendant une plage sans écran ou une session focus.", style = Caption)
        }
        Spacer(Modifier.height(28.dp))
    }

    editApp?.let { (pkg, label) -> AppLimitSheet(pkg, label) { editApp = null } }
    if (picking) AppPickerSheet(onPick = { picking = false; editApp = it.pkg to it.label }, onDismiss = { picking = false })
    editWeb?.let { WebLimitSheet(it) { editWeb = null } }
    editSched?.let { ScheduleSheet(it) { editSched = null } }
    if (newSched) ScheduleSheet(null) { newSched = false }
    if (strict) StrictSheet { strict = false }
    if (essentials) EssentialsSheet { essentials = false }
    if (excludedOpen) ExcludedSheet { excludedOpen = false }
}

fun delayLabel(h: Int) = if (h >= 48) "${h / 24} jours" else "$h h"

fun daysLabel(days: List<Int>): String = when {
    days.size == 7 -> "tous les jours"
    days == listOf(1, 2, 3, 4, 5) -> "en semaine"
    days == listOf(6, 7) -> "le week-end"
    else -> days.joinToString(" ") { listOf("lun", "mar", "mer", "jeu", "ven", "sam", "dim")[it - 1] }
}

@Composable
fun Modifier.clickableNoRipple(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    return this.clickable(interactionSource = src, indication = null, onClick = onClick)
}

@Composable
private fun EssentialsSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    DSheet(onDismiss) {
        Text("✅ Apps toujours accessibles", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Les apps à risque (réseaux, vidéo, jeux...) ne peuvent y être ajoutées qu'après ton délai de réflexion.", style = Caption)
        Spacer(Modifier.height(12.dp))
        s.settings.essentials.forEach { pkg ->
            val label = Services.usage.label(pkg)
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, label, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(label, modifier = Modifier.weight(1f))
                Text("Retirer", color = DC.Coral, modifier = Modifier.clickableNoRipple { showResult(ctx, Policy.submitRemoveEssential(pkg, label)) })
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Ajouter une app") { adding = true }
    }
    if (adding) AppPickerSheet(
        onPick = { a -> adding = false; showResult(ctx, Policy.submitAddEssential(a.pkg, a.label)) },
        onDismiss = { adding = false }
    )
}

@Composable
private fun ExcludedSheet(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s by Store.state.collectAsStateWithLifecycle()
    var adding by remember { mutableStateOf(false) }
    val suggestions by androidx.compose.runtime.produceState<List<app.declic.data.InstalledApp>>(emptyList(), s.settings.excluded) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Services.usage.launchableApps().filter { a ->
                a.pkg !in s.settings.excluded && s.limits.none { it.pkg == a.pkg } &&
                    app.declic.data.Utilities.isUtility(a.pkg, a.category)
            }
        }
    }
    DSheet(onDismiss) {
        Text("🧭 Apps qui ne comptent pas", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Elles ne sont ni comptées dans ton temps d'écran, ni bloquées. Exclure une app à risque passe par ton délai de réflexion.", style = Caption)
        if (suggestions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            Text("✨ Suggestions", fontWeight = FontWeight.Bold)
            suggestions.forEach { a ->
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(a.pkg, a.label, 36.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label)
                        Text(app.declic.data.Utilities.reason(a.pkg, a.category), style = Caption)
                    }
                    Text("Exclure", color = DC.Mint, fontWeight = FontWeight.Bold,
                        modifier = Modifier.clickableNoRipple { showResult(ctx, Policy.submitExclude(a.pkg, a.label)) })
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Text("Exclues", fontWeight = FontWeight.Bold)
        if (s.settings.excluded.isEmpty()) Text("Aucune pour l'instant.", style = Caption)
        s.settings.excluded.forEach { pkg ->
            val label = Services.usage.label(pkg)
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AppIcon(pkg, label, 36.dp)
                Spacer(Modifier.width(12.dp))
                Text(label, modifier = Modifier.weight(1f))
                Text("Recompter", color = DC.Coral, modifier = Modifier.clickableNoRipple { showResult(ctx, Policy.submitInclude(pkg)) })
            }
        }
        Spacer(Modifier.height(12.dp))
        PrimaryButton("Ajouter une autre app") { adding = true }
    }
    if (adding) AppPickerSheet(
        onPick = { a -> adding = false; showResult(ctx, Policy.submitExclude(a.pkg, a.label)) },
        onDismiss = { adding = false }
    )
}
