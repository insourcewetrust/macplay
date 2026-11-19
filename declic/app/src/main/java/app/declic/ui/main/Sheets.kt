@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package app.declic.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.declic.data.Day
import app.declic.data.InstalledApp
import app.declic.data.Services
import app.declic.data.Store
import app.declic.data.fmtClock
import app.declic.data.fmtMin
import app.declic.logic.Policy
import app.declic.logic.ProgramEngine
import app.declic.model.AppLimit
import app.declic.model.CheckIn
import app.declic.model.Schedule
import app.declic.model.WebLimit
import app.declic.model.round5
import app.declic.ui.components.AppIcon
import app.declic.ui.components.GhostButton
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.showResult
import app.declic.ui.onboarding.TimeStepper
import app.declic.ui.onboarding.sliderColors
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun DSheet(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = DC.Surface,
        contentColor = DC.Text
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 22.dp)
                .navigationBarsPadding()
                .padding(bottom = 20.dp),
            content = content
        )
    }
}

@Composable
private fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, style = Caption)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = DC.Violet, checkedThumbColor = DC.Text, uncheckedTrackColor = DC.Surface2)
        )
    }
}

@Composable
private fun Confirm(title: String, text: String, ok: String, onOk: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = DC.Surface,
        title = { Text(title) },
        text = { Text(text, color = DC.TextDim) },
        confirmButton = { TextButton(onClick = onOk) { Text(ok, color = DC.Mint, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", color = DC.TextDim) } }
    )
}

// ---------------- Focus ----------------

@Composable
fun FocusSheet(onDismiss: () -> Unit) {
    var minutes by remember { mutableIntStateOf(0) }
    DSheet(onDismiss) {
        Text("🎧 Session focus", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text("Toutes les apps et sites qui distraient sont coupés. Une fois lancée, la session ne peut pas être arrêtée.", color = DC.TextDim)
        Spacer(Modifier.height(18.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(25, 50, 90, 120, 240).forEach { m ->
                Box(
                    Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(DC.Surface2)
                        .border(1.dp, DC.Stroke, RoundedCornerShape(18.dp))
                        .clickable { minutes = m }
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) { Text(fmtMin(m), fontWeight = FontWeight.Bold, fontSize = 17.sp) }
            }
        }
    }
    if (minutes > 0) {
        Confirm(
            "Lancer ${fmtMin(minutes)} de focus ?",
            "Pas de bouton stop : c'est ce qui rend la session efficace. Appels et SMS restent possibles.",
            "C'est parti",
            onOk = { Policy.startFocus(minutes); minutes = 0; onDismiss() },
            onDismiss = { minutes = 0 }
        )
    }
}

// ---------------- Bilan du soir ----------------

@Composable
fun CheckInSheet(onDismiss: () -> Unit) {
    val today = Day.today()
    val existing = Store.value.checkins.firstOrNull { it.epochDay == today }
    var mood by remember { mutableIntStateOf(existing?.mood ?: 0) }
    var craving by remember { mutableIntStateOf(existing?.craving ?: -1) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    DSheet(onDismiss) {
        Text("📓 Bilan du jour", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(18.dp))
        Text("Comment tu te sens ?", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("😞", "😕", "😐", "🙂", "😄").forEachIndexed { i, e ->
                val sel = mood == i + 1
                Box(
                    Modifier.size(54.dp).clip(CircleShape)
                        .background(if (sel) DC.Violet.copy(alpha = 0.3f) else DC.Surface2)
                        .border(if (sel) 2.dp else 0.dp, if (sel) DC.Violet else DC.Surface2, CircleShape)
                        .clickable { mood = i + 1 },
                    contentAlignment = Alignment.Center
                ) { Text(e, fontSize = 26.sp) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Text("Les envies de scroller aujourd'hui ?", fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Aucune", "Légères", "Fortes", "Très fortes").forEachIndexed { i, t ->
                val sel = craving == i
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(14.dp))
                        .background(if (sel) DC.Violet else DC.Surface2)
                        .clickable { craving = i }
                        .padding(vertical = 12.dp),
                    contentAlignment = Alignment.Center
                ) { Text(t, fontSize = 13.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
        Spacer(Modifier.height(20.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(280) },
            placeholder = { Text("Ce que j'ai fait à la place, ce qui a été dur...") },
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = DC.Violet, unfocusedBorderColor = DC.Stroke),
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp)
        )
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Enregistrer", enabled = mood > 0 && craving >= 0) {
            Store.update { s ->
                s.copy(checkins = s.checkins.filter { it.epochDay != today } + CheckIn(today, mood, craving, note.trim()))
            }
            onDismiss()
        }
    }
}

// ---------------- Limite d'app ----------------

@Composable
fun AppLimitSheet(pkg: String, label: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val s = Store.value
    val existing = s.limits.firstOrNull { it.pkg == pkg }
    val f = ProgramEngine.factor(s.program)
    val avg7 = remember(pkg) {
        val days = s.history.filter { !it.partial && it.epochDay >= Day.today() - 7 }
        if (days.isEmpty()) 0 else days.sumOf { it.apps[pkg] ?: 0 } / days.size
    }
    val avgOpens = remember(pkg) {
        val days = s.history.filter { !it.partial && it.epochDay >= Day.today() - 7 && it.precise }
        if (days.isEmpty()) 0 else days.sumOf { it.opens[pkg] ?: 0 } / days.size
    }
    var blocked by remember { mutableStateOf(existing?.finalDaily == 0) }
    var hasTime by remember { mutableStateOf(existing?.finalDaily != null || existing == null) }
    var daily by remember { mutableFloatStateOf((existing?.finalDaily?.takeIf { it > 0 } ?: round5((avg7 * 0.6).coerceAtLeast(15.0))).toFloat()) }
    var hasOpens by remember { mutableStateOf(existing?.finalOpens != null) }
    var opens by remember { mutableFloatStateOf((existing?.finalOpens ?: (avgOpens / 2).coerceAtLeast(5)).toFloat()) }
    var weekly by remember { mutableStateOf(existing?.weeklyDays != null || existing == null) }
    var monthly by remember { mutableStateOf(existing?.monthlyDays != null || existing == null) }
    var pause by remember { mutableStateOf(existing?.intentionPause ?: true) }
    var askRemove by remember { mutableStateOf(false) }

    DSheet(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, label, 48.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(label, style = MaterialTheme.typography.headlineSmall)
                if (avg7 > 0) Text("Moyenne 7 jours : ${fmtMin(avg7)}/jour" + if (avgOpens > 0) ", $avgOpens ouvertures" else "", style = Caption)
            }
        }
        if (existing != null) {
            Spacer(Modifier.height(12.dp))
            val cur = existing.currentDaily(f)
            Text(
                "Cette semaine : " + (if (cur == 0) "bloquée" else cur?.let { fmtMin(it) + "/jour" } ?: "pas de limite de temps") +
                    (existing.currentOpens(f)?.let { ", $it ouvertures" } ?: ""),
                color = DC.Mint, fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(Modifier.height(12.dp))
        SwitchRow("⛔ Bloquer complètement", "Aucun accès pendant le programme", blocked) { blocked = it }
        if (!blocked) {
            SwitchRow("⏱️ Limite de temps quotidienne", "Objectif de fin de programme", hasTime) { hasTime = it }
            if (hasTime) {
                Text(fmtMin(daily.toInt()), fontSize = 28.sp, fontWeight = FontWeight.ExtraBold)
                Slider(daily, { daily = (it / 5).toInt() * 5f }, valueRange = 5f..240f, colors = sliderColors())
            }
            SwitchRow("🚪 Nombre d'ouvertures max", "Par jour", hasOpens) { hasOpens = it }
            if (hasOpens) {
                Text("${opens.toInt()} ouvertures", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                Slider(opens, { opens = it.toInt().toFloat() }, valueRange = 1f..80f, colors = sliderColors())
            }
            if (hasTime) {
                SwitchRow("📅 Enveloppe hebdomadaire", "6 jours de limite pour 7 jours : impose un jour léger", weekly) { weekly = it }
                SwitchRow("🗓️ Enveloppe mensuelle", "25 jours de limite pour le mois", monthly) { monthly = it }
            }
            SwitchRow("🫁 Pause avant ouverture", "Quelques secondes de respiration avant d'entrer", pause) { pause = it }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Enregistrer") {
            val final: Int? = if (blocked) 0 else if (hasTime) daily.toInt() else null
            val startD: Int? = if (final == null || final == 0) final else {
                val prev = existing?.startDaily
                when {
                    prev != null -> maxOf(prev, final)
                    avg7 > final -> round5(avg7.toDouble())
                    else -> null
                }
            }
            val new = AppLimit(
                pkg = pkg,
                label = label,
                category = Services.usage.category(pkg),
                baselineMinutes = existing?.baselineMinutes ?: avg7,
                baselineOpens = existing?.baselineOpens ?: avgOpens,
                startDaily = startD,
                finalDaily = final,
                startOpens = if (!blocked && hasOpens) (existing?.startOpens ?: avgOpens.takeIf { it > opens.toInt() }) else null,
                finalOpens = if (!blocked && hasOpens) opens.toInt() else null,
                weeklyDays = if (!blocked && hasTime && weekly) (existing?.weeklyDays ?: 6.0) else null,
                monthlyDays = if (!blocked && hasTime && monthly) (existing?.monthlyDays ?: 25.0) else null,
                intentionPause = !blocked && pause,
                reason = existing?.reason ?: "Ajoutée par toi."
            )
            showResult(ctx, Policy.submitAppLimit(new))
            onDismiss()
        }
        if (existing != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Retirer cette limite") { askRemove = true }
        }
        Spacer(Modifier.height(10.dp))
        Text("Durcir s'applique tout de suite. Assouplir passe par un délai de réflexion.", style = Caption)
    }
    if (askRemove) {
        Confirm(
            "Retirer la limite ?", "Cette demande prendra effet après ton délai de réflexion. Tu pourras l'annuler d'ici là.", "Demander",
            onOk = { showResult(ctx, Policy.submitRemoveApp(pkg, label)); askRemove = false; onDismiss() },
            onDismiss = { askRemove = false }
        )
    }
}

@Composable
fun AppPickerSheet(onPick: (InstalledApp) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<InstalledApp>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            val s = Store.value
            val days = s.history.filter { it.epochDay >= Day.today() - 7 }
            val usage = HashMap<String, Int>()
            days.forEach { d -> d.apps.forEach { (p, m) -> usage[p] = (usage[p] ?: 0) + m } }
            Services.usage.launchableApps()
                .filter { a -> s.limits.none { it.pkg == a.pkg } }
                .sortedByDescending { usage[it.pkg] ?: 0 }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = DC.Surface, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = 22.dp)) {
            Text("Ajouter une app", style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Rechercher") }, singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = DC.Violet, unfocusedBorderColor = DC.Stroke),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 520.dp).navigationBarsPadding()) {
            items(apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }, key = { it.pkg }) { a ->
                Row(
                    Modifier.fillMaxWidth().clickable { onPick(a) }.padding(horizontal = 22.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AppIcon(a.pkg, a.label, 40.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label, fontWeight = FontWeight.SemiBold)
                        Text("${a.category.emoji} ${a.category.label}", style = Caption)
                    }
                }
            }
        }
    }
}

// ---------------- Web ----------------

@Composable
fun WebLimitSheet(limit: WebLimit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(limit.enabled) }
    var blocked by remember { mutableStateOf(limit.finalDaily == 0) }
    var minutes by remember { mutableFloatStateOf(limit.finalDaily.takeIf { it > 0 }?.toFloat() ?: 20f) }
    DSheet(onDismiss) {
        Text("${limit.category.emoji} ${limit.category.label}", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            "S'applique à Chrome, Firefox, Samsung Internet, Brave, Edge, Opera, DuckDuckGo et aux autres navigateurs. Avec le filtre web actif, les sites sont aussi coupés dans toutes les apps.",
            color = DC.TextDim, style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(12.dp))
        SwitchRow("Activer pour cette catégorie", checked = enabled) { enabled = it }
        if (enabled) {
            SwitchRow("⛔ Bloquer complètement", checked = blocked) { blocked = it }
            if (!blocked) {
                Text("${fmtMin(minutes.toInt())} par jour", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold)
                Slider(minutes, { minutes = (it / 5).toInt() * 5f }, valueRange = 5f..180f, colors = sliderColors())
            }
        }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Enregistrer") {
            val final = if (blocked) 0 else minutes.toInt()
            val new = limit.copy(
                enabled = enabled,
                finalDaily = final,
                startDaily = if (final == 0) 0 else limit.startDaily?.let { maxOf(it, final) }
            )
            showResult(ctx, Policy.submitWebLimit(new))
            onDismiss()
        }
        Spacer(Modifier.height(8.dp))
        Text("Les domaines de chaque catégorie : ${app.declic.data.DomainCatalog.domains[limit.category]?.take(8)?.joinToString(", ")}...", style = Caption)
    }
}

// ---------------- Plages horaires ----------------

@Composable
fun ScheduleSheet(existing: Schedule?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var emoji by remember { mutableStateOf(existing?.emoji ?: "🌙") }
    var start by remember { mutableIntStateOf(existing?.start ?: (22 * 60)) }
    var end by remember { mutableIntStateOf(existing?.end ?: (7 * 60)) }
    var days by remember { mutableStateOf(existing?.days ?: (1..7).toList()) }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var askRemove by remember { mutableStateOf(false) }
    DSheet(onDismiss) {
        Text(if (existing == null) "Nouvelle plage sans écran" else "Plage « ${existing.name} »", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(14.dp))
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(24) },
            placeholder = { Text("Nom (ex : Dîner en famille)") }, singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = DC.Violet, unfocusedBorderColor = DC.Stroke),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("🌙", "☀️", "🍽️", "🎯", "📚", "🏃", "👨‍👩‍👧").forEach { e ->
                Box(
                    Modifier.size(42.dp).clip(CircleShape)
                        .background(if (emoji == e) DC.Violet.copy(alpha = 0.35f) else DC.Surface2)
                        .clickable { emoji = e },
                    contentAlignment = Alignment.Center
                ) { Text(e, fontSize = 20.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        TimeStepper("Début", start) { start = it }
        Spacer(Modifier.height(10.dp))
        TimeStepper("Fin", end) { end = it }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { i, d ->
                val day = i + 1
                val sel = day in days
                Box(
                    Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                        .background(if (sel) DC.Violet else DC.Surface2)
                        .clickable { days = if (sel) days - day else (days + day).sorted() }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) { Text(d, fontWeight = FontWeight.Bold) }
            }
        }
        if (existing != null) SwitchRow("Active", checked = enabled) { enabled = it }
        Spacer(Modifier.height(18.dp))
        PrimaryButton("Enregistrer", enabled = days.isNotEmpty() && start != end) {
            val sc = Schedule(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = name.ifBlank { "Plage ${fmtClock(start)}" },
                emoji = emoji, start = start, end = end, days = days, enabled = enabled
            )
            showResult(ctx, Policy.submitSchedule(sc))
            onDismiss()
        }
        if (existing != null) {
            Spacer(Modifier.height(10.dp))
            GhostButton("Supprimer cette plage") { askRemove = true }
        }
    }
    if (askRemove && existing != null) {
        Confirm(
            "Supprimer « ${existing.name} » ?", "Si elle est active, la suppression passera par ton délai de réflexion.", "Demander",
            onOk = { showResult(ctx, Policy.submitRemoveSchedule(existing)); askRemove = false; onDismiss() },
            onDismiss = { askRemove = false }
        )
    }
}

// ---------------- Mode Béton ----------------

@Composable
fun StrictSheet(onDismiss: () -> Unit) {
    var days by remember { mutableIntStateOf(0) }
    DSheet(onDismiss) {
        Text("🧱 Mode Béton", style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(8.dp))
        Text(
            "Pendant la durée choisie :\n• aucune règle ne peut être assouplie\n• les pages des réglages qui permettraient de désactiver, forcer l'arrêt ou désinstaller Déclic se ferment\n• impossible de l'arrêter avant la fin",
            color = DC.TextDim
        )
        Spacer(Modifier.height(18.dp))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(1 to "24 heures", 3 to "3 jours", 7 to "7 jours", 30 to "30 jours", 90 to "90 jours").forEach { (d, l) ->
                GhostButton(l) { days = d }
            }
        }
    }
    if (days > 0) {
        Confirm(
            "Activer le Mode Béton $days jour${if (days > 1) "s" else ""} ?",
            "Tu ne pourras pas revenir en arrière. C'est le but.",
            "Je m'engage",
            onOk = { Policy.startStrict(days); days = 0; onDismiss() },
            onDismiss = { days = 0 }
        )
    }
}
