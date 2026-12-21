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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.unit.dp
import app.declic.data.Day
import app.declic.data.DomainCatalog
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
import app.declic.ui.components.Group
import app.declic.ui.components.Gutter
import app.declic.ui.components.Hairline
import app.declic.ui.components.IconTile
import app.declic.ui.components.ListRow
import app.declic.ui.components.Notice
import app.declic.ui.components.OptionRow
import app.declic.ui.components.Overline
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.SecondaryButton
import app.declic.ui.components.SelectChip
import app.declic.ui.components.Toggle
import app.declic.ui.components.showResult
import app.declic.ui.onboarding.TimeRow
import app.declic.ui.onboarding.sliderColors
import app.declic.ui.onboarding.textFieldColors
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun DSheet(onDismiss: () -> Unit, title: String? = null, subtitle: String? = null, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = C.bg,
        contentColor = C.ink,
        dragHandle = {
            Box(Modifier.padding(top = 10.dp, bottom = 6.dp).size(36.dp, 4.dp).clip(RoundedCornerShape(50)).background(C.line))
        }
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Gutter).navigationBarsPadding().padding(bottom = 16.dp)
        ) {
            if (title != null) {
                Spacer(Modifier.height(8.dp))
                Text(title, style = MaterialTheme.typography.headlineSmall)
                if (subtitle != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
                }
                Spacer(Modifier.height(20.dp))
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListRow(title = title, subtitle = sub, trailing = { Toggle(checked, onChange) }, onClick = { onChange(!checked) })
}

@Composable
fun Confirm(title: String, text: String, ok: String, onOk: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = C.surface,
        titleContentColor = C.ink,
        textContentColor = C.inkSoft,
        shape = RoundedCornerShape(26.dp),
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = { TextButton(onClick = onOk) { Text(ok, style = MaterialTheme.typography.labelLarge, color = C.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", style = MaterialTheme.typography.labelLarge, color = C.inkSoft) } }
    )
}

@Composable
private fun BigNumber(text: String) {
    Text(text, style = MaterialTheme.typography.displaySmall, modifier = Modifier.padding(start = 4.dp, top = 4.dp))
}

// ---------------------------------------------------------------- Focus

@Composable
fun FocusSheet(onDismiss: () -> Unit) {
    var minutes by remember { mutableIntStateOf(0) }
    DSheet(onDismiss, "Session focus", "Les apps et sites qui distraient sont coupés. Une fois lancée, la session ne s'arrête pas avant la fin.") {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(25, 50, 90, 120, 240).forEach { m -> SelectChip(fmtMin(m), minutes == m) { minutes = m } }
        }
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Lancer la session", enabled = minutes > 0) { Policy.startFocus(minutes); onDismiss() }
        Spacer(Modifier.height(8.dp))
        Text("Appels et SMS restent possibles.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
    }
}

// ---------------------------------------------------------------- Bilan du soir

@Composable
fun CheckInSheet(onDismiss: () -> Unit) {
    val today = Day.today()
    val existing = Store.value.checkins.firstOrNull { it.epochDay == today }
    var mood by remember { mutableIntStateOf(existing?.mood ?: 0) }
    var craving by remember { mutableIntStateOf(existing?.craving ?: -1) }
    var note by remember { mutableStateOf(existing?.note ?: "") }
    DSheet(onDismiss, "Ton bilan du jour") {
        Overline("Comment tu te sens ?")
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            MoodIcons.forEachIndexed { i, icon ->
                val sel = mood == i + 1
                Box(
                    Modifier.size(56.dp).clip(CircleShape)
                        .background(if (sel) C.accent else C.surface)
                        .border(1.dp, if (sel) C.accent else C.line, CircleShape)
                        .clickable { mood = i + 1 },
                    contentAlignment = Alignment.Center
                ) { Icon(icon, null, tint = if (sel) C.onAccent else C.inkSoft, modifier = Modifier.size(28.dp)) }
            }
        }
        Spacer(Modifier.height(24.dp))
        Overline("L'envie de scroller aujourd'hui")
        Spacer(Modifier.height(12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Aucune", "Légère", "Forte", "Très forte").forEachIndexed { i, t -> SelectChip(t, craving == i) { craving = i } }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(280) },
            placeholder = { Text("Ce que tu as fait à la place, ce qui a été dur...", color = C.inkFaint) },
            shape = RoundedCornerShape(18.dp),
            colors = textFieldColors(),
            textStyle = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.fillMaxWidth().heightIn(min = 110.dp)
        )
        Spacer(Modifier.height(24.dp))
        PrimaryButton("Enregistrer", enabled = mood > 0 && craving >= 0) {
            Store.update { s -> s.copy(checkins = s.checkins.filter { it.epochDay != today } + CheckIn(today, mood, craving, note.trim())) }
            onDismiss()
        }
    }
}

// ---------------------------------------------------------------- Limite d'app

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
        if (days.isEmpty()) 0 else days.sumOf { app.declic.logic.Stats.opens(s, it, pkg) } / days.size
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
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, label, 52.dp)
            Spacer(Modifier.width(14.dp))
            Column {
                Text(label, style = MaterialTheme.typography.headlineSmall)
                if (avg7 > 0) Text("${fmtMin(avg7)} par jour en moyenne" + if (avgOpens > 0) ", $avgOpens ouvertures" else "", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
        if (existing != null) {
            Spacer(Modifier.height(20.dp))
            val today = remember { Services.usage.today() }
            Group("Où tu en es") { GaugeRows(s, existing, today) }
            val cur = existing.currentDaily(f)
            Notice(
                "Cette semaine : " + (if (cur == 0) "bloquée" else cur?.let { fmtMin(it) + " par jour" } ?: "pas de limite de temps") +
                    (existing.currentOpens(f)?.let { ", $it ouvertures" } ?: "") + ". Les réglages ci-dessous sont ton objectif de fin de programme.",
                tone = C.accent, bg = C.accentSoft
            )
        }
        Spacer(Modifier.height(20.dp))
        Group {
            SwitchRow("Bloquer complètement", "Aucun accès pendant le programme", blocked) { blocked = it }
        }
        if (!blocked) {
            Group(footer = if (hasTime) "Objectif final. La limite descend vers lui palier après palier." else null) {
                SwitchRow("Limite de temps par jour", checked = hasTime) { hasTime = it }
                if (hasTime) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        BigNumber(fmtMin(daily.toInt()))
                        Slider(daily, { daily = (it / 5).toInt() * 5f }, valueRange = 5f..240f, colors = sliderColors())
                    }
                }
            }
            Group {
                SwitchRow("Nombre d'ouvertures maximum", "Par jour", hasOpens) { hasOpens = it }
                if (hasOpens) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        BigNumber("${opens.toInt()} ouvertures")
                        Slider(opens, { opens = it.toInt().toFloat() }, valueRange = 1f..80f, colors = sliderColors())
                    }
                }
            }
            Group {
                if (hasTime) {
                    SwitchRow("Enveloppe hebdomadaire", "6 jours de limite pour 7 : un jour léger imposé", weekly) { weekly = it }
                    Hairline()
                    SwitchRow("Enveloppe mensuelle", "Environ un jour léger par semaine, sur tout le mois", monthly) { monthly = it }
                    Hairline()
                }
                SwitchRow("Pause avant d'ouvrir", "Quelques secondes de respiration", pause) { pause = it }
            }
        }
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
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Retirer cette limite") { askRemove = true }
        }
        Spacer(Modifier.height(12.dp))
        Text("Durcir s'applique tout de suite. Assouplir passe par un délai de réflexion.", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
    }
    if (askRemove) {
        Confirm(
            "Retirer la limite ?", "La demande prendra effet après ton délai de réflexion. Tu pourras l'annuler d'ici là.", "Demander",
            onOk = { showResult(ctx, Policy.submitRemoveApp(pkg, label)); askRemove = false; onDismiss() },
            onDismiss = { askRemove = false }
        )
    }
}

@Composable
fun AppPickerSheet(onPick: (InstalledApp) -> Unit, onDismiss: () -> Unit, title: String = "Choisir une app", includeLimited: Boolean = false) {
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<InstalledApp>>(emptyList()) {
        value = withContext(Dispatchers.IO) {
            val s = Store.value
            val usage = HashMap<String, Int>()
            s.history.filter { it.epochDay >= Day.today() - 7 }.forEach { d -> d.apps.forEach { (p, m) -> usage[p] = (usage[p] ?: 0) + m } }
            Services.usage.launchableApps()
                .filter { a -> includeLimited || s.limits.none { it.pkg == a.pkg } }
                .sortedByDescending { usage[it.pkg] ?: 0 }
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = C.bg, contentColor = C.ink,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(Modifier.padding(horizontal = Gutter)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                placeholder = { Text("Rechercher", color = C.inkFaint) }, singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, null, tint = C.inkSoft) },
                shape = RoundedCornerShape(50), colors = textFieldColors(),
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(8.dp))
        }
        LazyColumn(Modifier.fillMaxWidth().heightIn(max = 540.dp).navigationBarsPadding()) {
            items(apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }, key = { it.pkg }) { a ->
                Box(Modifier.padding(horizontal = 4.dp)) {
                    ListRow(title = a.label, subtitle = a.category.label + if (Store.value.limits.any { it.pkg == a.pkg }) ", limitée en ce moment" else "", leading = { AppIcon(a.pkg, a.label, 40.dp) }, onClick = { onPick(a) })
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Web

@Composable
fun WebLimitSheet(limit: WebLimit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(limit.enabled) }
    var blocked by remember { mutableStateOf(limit.finalDaily == 0) }
    var minutes by remember { mutableFloatStateOf(limit.finalDaily.takeIf { it > 0 }?.toFloat() ?: 20f) }
    DSheet(onDismiss) {
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(Ico.web(limit.category), C.ink, C.surfaceAlt, 48.dp)
            Spacer(Modifier.width(14.dp))
            Text(limit.category.label, style = MaterialTheme.typography.headlineSmall)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Chrome, Firefox, Samsung Internet, Brave, Edge, Opera, DuckDuckGo et les autres. Avec le filtre web, aussi dans les apps que tu n'as ni limitées, ni exclues.",
            style = MaterialTheme.typography.bodyMedium, color = C.inkSoft
        )
        Spacer(Modifier.height(20.dp))
        Group {
            SwitchRow("Activer pour cette catégorie", checked = enabled) { enabled = it }
            if (enabled) {
                Hairline()
                SwitchRow("Bloquer complètement", checked = blocked) { blocked = it }
                if (!blocked) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        BigNumber("${fmtMin(minutes.toInt())} par jour")
                        Slider(minutes, { minutes = (it / 5).toInt() * 5f }, valueRange = 5f..180f, colors = sliderColors())
                    }
                }
            }
        }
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
        Spacer(Modifier.height(12.dp))
        Text("Exemples : ${DomainCatalog.domains[limit.category]?.take(6)?.joinToString(", ")}...", style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
    }
}

// ---------------------------------------------------------------- Plages horaires

@Composable
fun ScheduleSheet(existing: Schedule?, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var key by remember { mutableStateOf(existing?.emoji ?: "🌙") }
    var start by remember { mutableIntStateOf(existing?.start ?: (22 * 60)) }
    var end by remember { mutableIntStateOf(existing?.end ?: (7 * 60)) }
    var days by remember { mutableStateOf(existing?.days ?: (1..7).toList()) }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var askRemove by remember { mutableStateOf(false) }
    DSheet(onDismiss, if (existing == null) "Nouvelle plage sans écran" else existing.name) {
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(24) },
            placeholder = { Text("Nom, par exemple Dîner en famille", color = C.inkFaint) }, singleLine = true,
            shape = RoundedCornerShape(18.dp), colors = textFieldColors(),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Ico.scheduleKeys.forEach { k ->
                val sel = key == k
                Box(
                    Modifier.size(42.dp).clip(CircleShape).background(if (sel) C.ink else C.surface).border(1.dp, if (sel) C.ink else C.line, CircleShape).clickable { key = k },
                    contentAlignment = Alignment.Center
                ) { Icon(Ico.schedule(k), null, tint = if (sel) C.bg else C.inkSoft, modifier = Modifier.size(20.dp)) }
            }
        }
        Spacer(Modifier.height(20.dp))
        Group {
            TimeRow("Début", start) { start = it }
            Hairline()
            TimeRow("Fin", end) { end = it }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf("L", "M", "M", "J", "V", "S", "D").forEachIndexed { i, d ->
                val day = i + 1
                val sel = day in days
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(if (sel) C.ink else C.surface).border(1.dp, if (sel) C.ink else C.line, CircleShape)
                        .clickable { days = if (sel) days - day else (days + day).sorted() },
                    contentAlignment = Alignment.Center
                ) { Text(d, style = MaterialTheme.typography.titleSmall, color = if (sel) C.bg else C.ink) }
            }
        }
        Spacer(Modifier.height(20.dp))
        if (existing != null) Group { SwitchRow("Active", checked = enabled) { enabled = it } }
        PrimaryButton("Enregistrer", enabled = days.isNotEmpty() && start != end) {
            val sc = Schedule(
                id = existing?.id ?: UUID.randomUUID().toString(),
                name = name.ifBlank { "Plage de ${fmtClock(start)}" },
                emoji = key, start = start, end = end, days = days, enabled = enabled
            )
            showResult(ctx, Policy.submitSchedule(sc))
            onDismiss()
        }
        if (existing != null) {
            Spacer(Modifier.height(8.dp))
            SecondaryButton("Supprimer cette plage") { askRemove = true }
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

// ---------------------------------------------------------------- Mode Béton

@Composable
fun StrictSheet(onDismiss: () -> Unit) {
    var days by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf(false) }
    DSheet(
        onDismiss, "Mode Béton",
        "Pendant la durée choisie, aucune règle ne peut être assouplie et les réglages qui permettraient de désactiver ou désinstaller Déclic se ferment. Impossible de l'arrêter avant la fin."
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf(1 to "24 heures", 3 to "3 jours", 7 to "7 jours", 30 to "30 jours", 90 to "90 jours").forEach { (d, l) ->
                OptionRow(l, selected = days == d, multi = false) { days = d }
            }
        }
        Spacer(Modifier.height(20.dp))
        PrimaryButton("Activer", enabled = days > 0) { confirm = true }
    }
    if (confirm) {
        Confirm(
            "Activer le Mode Béton ?", "Tu ne pourras pas revenir en arrière avant la fin. C'est tout l'intérêt.", "Je m'engage",
            onOk = { Policy.startStrict(days); confirm = false; onDismiss() },
            onDismiss = { confirm = false }
        )
    }
}
