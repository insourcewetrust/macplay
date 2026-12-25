package app.declic.ui.main

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
import app.declic.logic.Stats
import app.declic.model.AppLimit
import app.declic.model.Schedule
import app.declic.model.WebCategory
import app.declic.model.WebLimit
import app.declic.model.round5
import app.declic.ui.components.AppIcon
import app.declic.ui.components.Gap
import app.declic.ui.components.Group
import app.declic.ui.components.Gutter
import app.declic.ui.components.IconAction
import app.declic.ui.components.ListRow
import app.declic.ui.components.MoreRow
import app.declic.ui.components.Notice
import app.declic.ui.components.Page
import app.declic.ui.components.PrimaryButton
import app.declic.ui.components.Segmented
import app.declic.ui.components.SectionTitle
import app.declic.ui.components.SwitchRow
import app.declic.ui.components.TextAction
import app.declic.ui.components.TimeRow
import app.declic.ui.components.ValuePicker
import app.declic.ui.components.showResult
import app.declic.ui.components.textFieldColors
import app.declic.ui.theme.C
import app.declic.ui.theme.Ico
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.UUID

@Composable
fun Confirm(title: String, text: String, ok: String, onOk: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss, containerColor = C.surface, titleContentColor = C.ink, textContentColor = C.inkSoft, shape = RoundedCornerShape(28.dp),
        title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
        text = { Text(text, style = MaterialTheme.typography.bodyLarge) },
        confirmButton = { TextButton(onClick = onOk) { Text(ok, style = MaterialTheme.typography.labelLarge, color = C.accent) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler", style = MaterialTheme.typography.labelLarge, color = C.inkSoft) } }
    )
}

/**
 * Bouton d'enregistrement commun à tous les réglages. Il annonce AVANT d'appuyer ce qui va se passer :
 * tout de suite si on durcit, après le délai si on assouplit, impossible en Mode Béton.
 */
@Composable
private fun SaveButton(stricter: Boolean, changed: Boolean = true, onSave: () -> Unit) {
    val s = Store.value
    when {
        !changed -> PrimaryButton("Aucun changement", enabled = false) {}
        stricter -> PrimaryButton("Enregistrer", onClick = onSave)
        Policy.isStrict(s) -> PrimaryButton("Mode Béton : tu peux seulement durcir", enabled = false) {}
        else -> PrimaryButton("Demander, effet dans ${delayLabel(s.profile.pace.increaseDelayHours)}", onClick = onSave)
    }
}

/** Libre, limité ou bloqué : le même choix pour une app et pour des sites. */
private const val FREE = 0
private const val LIMITED = 1
private const val BLOCKED = 2

// ---------------------------------------------------------------- Une app

@Composable
fun EditAppPage(pkg: String, onDone: () -> Unit) {
    val s = Store.value
    val label = remember(pkg) { Services.usage.label(pkg) }
    val old = remember(pkg) { s.limits.firstOrNull { it.pkg == pkg } }
    val f = ProgramEngine.factor(s.program)
    val recent = remember(pkg) { s.history.filter { !it.partial && it.epochDay >= Day.today() - 7 } }
    val avg = remember(pkg) { if (recent.isEmpty()) 0 else recent.sumOf { it.apps[pkg] ?: 0 } / recent.size }
    val avgOpens = remember(pkg) { recent.filter { it.precise }.let { d -> if (d.isEmpty()) 0 else d.sumOf { Stats.opens(s, it, pkg) } / d.size } }

    var mode by remember { mutableIntStateOf(if (old?.finalDaily == 0) BLOCKED else LIMITED) }
    var hasTime by remember { mutableStateOf(old == null || old.finalDaily != null) }
    var daily by remember { mutableIntStateOf(old?.finalDaily?.takeIf { it > 0 } ?: round5((avg * 0.6).coerceIn(15.0, 240.0))) }
    var hasOpens by remember { mutableStateOf(old?.finalOpens != null) }
    var opens by remember { mutableIntStateOf(old?.finalOpens ?: (avgOpens / 2).coerceIn(5, 80)) }
    var weekly by remember { mutableStateOf(old == null || old.weeklyDays != null) }
    var monthly by remember { mutableStateOf(old == null || old.monthlyDays != null) }
    var pause by remember { mutableStateOf(old?.intentionPause ?: true) }
    var more by remember { mutableStateOf(false) }

    val final: Int? = when { mode == BLOCKED -> 0; hasTime -> daily; else -> null }
    val limited = mode == LIMITED
    val new = AppLimit(
        pkg = pkg, label = label, category = old?.category ?: Services.usage.category(pkg),
        baselineMinutes = old?.baselineMinutes ?: avg, baselineOpens = old?.baselineOpens ?: avgOpens,
        startDaily = if (final == null || final == 0) final else old?.startDaily?.let { maxOf(it, final) } ?: if (avg > final) round5(avg.toDouble()) else null,
        finalDaily = final,
        startOpens = if (limited && hasOpens) (old?.startOpens ?: avgOpens.takeIf { it > opens }) else null,
        finalOpens = if (limited && hasOpens) opens else null,
        weeklyDays = if (limited && hasTime && weekly) (old?.weeklyDays ?: 6.0) else null,
        monthlyDays = if (limited && hasTime && monthly) (old?.monthlyDays ?: 25.0) else null,
        intentionPause = limited && pause,
        reason = old?.reason ?: "Ajoutée par toi."
    )
    val changed = if (mode == FREE) old != null else old == null || new != old

    Page(
        label, onDone, close = true,
        subtitle = if (avg > 0) "En moyenne ${fmtMin(avg)} par jour" + (if (avgOpens > 0) " et ${plural(avgOpens, "ouverture")}" else "") + "." else null,
        bottom = {
            SaveButton(mode != FREE && Policy.isStricter(new, old), changed) {
                showResult(if (mode == FREE) Policy.submitRemoveApp(pkg, label) else Policy.submitAppLimit(new))
                onDone()
            }
        }
    ) {
        Segmented(listOf("Libre", "Limitée", "Bloquée"), mode) { mode = it }
        Spacer(Modifier.height(20.dp))
        when (mode) {
            FREE -> Hint("Aucune limite sur $label. Son temps compte toujours dans ton budget du jour.")
            BLOCKED -> Hint("$label ne s'ouvre plus du tout pendant ton programme.")
            else -> {
                Group {
                    if (hasTime) {
                        val now = new.currentDaily(f)
                        ValuePicker(daily, { daily = it }, 5, 240, 5, ::fmtMin, if (now != null && now > daily) "par jour, à terme" else "par jour")
                        if (now != null && now > daily) Text(
                            "Cette semaine : ${fmtMin(now)} par jour. Ça baisse un peu chaque semaine jusqu'à ${fmtMin(daily)}.",
                            style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                        )
                        Gap()
                    }
                    SwitchRow("Limiter aussi les ouvertures", checked = hasOpens) { hasOpens = it; if (!it) hasTime = true }
                    if (hasOpens) ValuePicker(opens, { opens = it }, 1, 80, 1, { "$it" }, "ouvertures par jour")
                }
                Group {
                    if (!more) MoreRow("Plus d'options") { more = true }
                    else {
                        SwitchRow("Pause avant d'ouvrir", "3 secondes pour choisir", pause) { pause = it }
                        if (hasOpens || !hasTime) { Gap(); SwitchRow("Limite de temps", "Sinon, seules les ouvertures comptent", hasTime) { hasTime = it || !hasOpens } }
                        if (hasTime) {
                            Gap()
                            SwitchRow("Limite de la semaine", "Un jour plus léger sur 7", weekly) { weekly = it }
                            Gap()
                            SwitchRow("Limite du mois", "Rattrape les dépassements", monthly) { monthly = it }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp))

// ---------------------------------------------------------------- Des sites

@Composable
fun EditSitePage(cat: WebCategory, onDone: () -> Unit) {
    val s = Store.value
    val old = remember(cat) { s.web.firstOrNull { it.category == cat } }
    var mode by remember { mutableIntStateOf(if (old == null || !old.enabled) LIMITED else if (old.finalDaily == 0) BLOCKED else LIMITED) }
    var minutes by remember { mutableIntStateOf(old?.finalDaily?.takeIf { it > 0 } ?: 20) }
    val final = if (mode == BLOCKED) 0 else minutes
    val base = old ?: WebLimit(cat)
    val new = if (mode == FREE) base.copy(enabled = false)
    else base.copy(enabled = true, finalDaily = final, startDaily = if (final == 0) 0 else base.startDaily?.takeIf { it > 0 }?.let { maxOf(it, final) })
    val now = new.current(ProgramEngine.factor(s.program))

    Page(
        cat.label, onDone, close = true, subtitle = "Dans Chrome, Samsung Internet, Firefox et tes autres navigateurs.",
        bottom = {
            SaveButton(Policy.isStricter(new, old), changed = if (mode == FREE) old?.enabled == true else new != old) {
                showResult(Policy.submitWebLimit(new)); onDone()
            }
        }
    ) {
        Segmented(listOf("Libres", "Limités", "Bloqués"), mode) { mode = it }
        Spacer(Modifier.height(20.dp))
        when (mode) {
            FREE -> Hint("Aucune limite sur ces sites.")
            BLOCKED -> Hint("Ces sites ne s'ouvrent plus du tout.")
            else -> Group {
                ValuePicker(minutes, { minutes = it }, 5, 180, 5, ::fmtMin, if (now > minutes) "par jour, à terme" else "par jour")
                if (now > minutes) Text(
                    "Cette semaine : ${fmtMin(now)} par jour. Ça baisse un peu chaque semaine jusqu'à ${fmtMin(minutes)}.",
                    style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                )
            }
        }
        val examples = DomainCatalog.domains[cat]?.take(5)?.joinToString(", ")
        if (examples != null) {
            Spacer(Modifier.height(16.dp))
            Text("Par exemple : $examples...", style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(horizontal = 4.dp))
        }
    }
}

@Composable
fun PickSitePage(onBack: () -> Unit, onPick: (WebCategory) -> Unit) {
    val on = Store.value.web.filter { it.enabled }.map { it.category }.toSet()
    Page("Quels sites ?", onBack) {
        Group {
            WebCategory.entries.filter { it !in on }.forEachIndexed { i, c ->
                if (i > 0) Gap()
                ListRow(c.label, icon = Ico.web(c)) { onPick(c) }
            }
            if (on.size == WebCategory.entries.size) ListRow("Tous les types de sites ont déjà une règle")
        }
    }
}

// ---------------------------------------------------------------- Un horaire

private val DAY_NAMES = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")

@Composable
fun EditSchedulePage(id: String?, onDone: () -> Unit) {
    val s = Store.value
    val old = remember(id) { s.schedules.firstOrNull { it.id == id } }
    val newId = remember { old?.id ?: UUID.randomUUID().toString() }
    var name by remember { mutableStateOf(old?.name ?: "") }
    var key by remember { mutableStateOf(old?.emoji ?: "🌙") }
    var start by remember { mutableIntStateOf(old?.start ?: (22 * 60)) }
    var end by remember { mutableIntStateOf(old?.end ?: (7 * 60)) }
    var days by remember { mutableStateOf(old?.days ?: (1..7).toList()) }
    var askRemove by remember { mutableStateOf(false) }
    val new = Schedule(newId, name.ifBlank { "Pause de ${fmtClock(start)}" }, key, start, end, days, old?.enabled ?: true)

    Page(
        if (old == null) "Nouvel horaire" else old.name, onDone, close = true,
        subtitle = "Les apps et sites qui distraient se ferment. Appels, SMS et GPS restent ouverts.",
        bottom = {
            if (days.isEmpty()) PrimaryButton("Choisis au moins un jour", enabled = false) {}
            else if (start == end) PrimaryButton("Le début et la fin sont identiques", enabled = false) {}
            else SaveButton(Policy.isStricter(new, old), changed = new != old) { showResult(Policy.submitSchedule(new)); onDone() }
        }
    ) {
        Group {
            TimeRow("Début", start) { start = it }
            Gap()
            TimeRow("Fin", end) { end = it }
        }
        SectionTitle("Jours")
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            DAY_NAMES.forEachIndexed { i, d ->
                val day = i + 1
                val sel = day in days
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(if (sel) C.ink else C.surfaceAlt)
                        .toggleable(sel, role = Role.Checkbox) { days = if (sel) days - day else (days + day).sorted() }
                        .semantics { contentDescription = d },
                    contentAlignment = Alignment.Center
                ) { Text(d.take(1), style = MaterialTheme.typography.titleSmall, color = if (sel) C.bg else C.ink) }
            }
        }
        Spacer(Modifier.height(20.dp))
        SectionTitle("Nom")
        OutlinedTextField(
            value = name, onValueChange = { name = it.take(24) }, singleLine = true,
            placeholder = { Text("Par exemple : dîner en famille", color = C.inkSoft) },
            shape = RoundedCornerShape(20.dp), colors = textFieldColors(), textStyle = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Ico.scheduleKeys.forEachIndexed { i, k ->
                val sel = Ico.schedule(key) == Ico.schedule(k)
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(if (sel) C.ink else C.surfaceAlt)
                        .selectable(sel, role = Role.RadioButton) { key = k }.semantics { contentDescription = "Icône ${i + 1}" },
                    contentAlignment = Alignment.Center
                ) { Icon(Ico.schedule(k), null, tint = if (sel) C.bg else C.ink, modifier = Modifier.size(20.dp)) }
            }
        }
        if (old != null) {
            Spacer(Modifier.height(16.dp))
            TextAction("Supprimer cet horaire", color = C.over, modifier = Modifier.align(Alignment.CenterHorizontally)) { askRemove = true }
        }
    }
    if (askRemove && old != null) Confirm(
        "Supprimer «\u00A0${old.name}\u00A0» ?",
        if (old.enabled) "La suppression prendra effet dans ${delayLabel(s.profile.pace.increaseDelayHours)}." else "Cet horaire est désactivé, il sera supprimé tout de suite.",
        "Supprimer", onOk = { askRemove = false; showResult(Policy.submitRemoveSchedule(old), "Supprimé"); onDone() }, onDismiss = { askRemove = false }
    )
}

// ---------------------------------------------------------------- Choisir une app

@Composable
fun PickAppPage(title: String, onBack: () -> Unit, exclude: Set<String> = emptySet(), onPick: (InstalledApp) -> Unit) {
    var query by remember { mutableStateOf("") }
    val apps by produceState<List<Pair<InstalledApp, Int>>?>(null) {
        value = withContext(Dispatchers.IO) {
            val days = Store.value.history.filter { !it.partial && it.epochDay >= Day.today() - 7 }
            val n = days.size.coerceAtLeast(1)
            Services.usage.launchableApps().filter { it.pkg !in exclude }
                .map { a -> a to days.sumOf { it.apps[a.pkg] ?: 0 } / n }.sortedByDescending { it.second }
        }
    }
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) { IconAction(Icons.AutoMirrored.Rounded.ArrowBack, "Retour", onClick = onBack) }
        Column(Modifier.padding(horizontal = Gutter)) {
            Text(title, style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(16.dp))
            OutlinedTextField(
                value = query, onValueChange = { query = it }, singleLine = true,
                placeholder = { Text("Rechercher", color = C.inkSoft) }, leadingIcon = { Icon(Icons.Rounded.Search, null, tint = C.inkSoft) },
                shape = RoundedCornerShape(50), colors = textFieldColors(), modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
        }
        val shown = apps?.filter { query.isBlank() || it.first.label.contains(query.trim(), ignoreCase = true) }
        LazyColumn(Modifier.fillMaxSize().navigationBarsPadding().padding(horizontal = 4.dp)) {
            if (shown != null) items(shown, key = { it.first.pkg }) { (a, m) ->
                ListRow(a.label, leading = { AppIcon(a.pkg, a.label, 40.dp) }, value = if (m > 0) "${fmtMin(m)} / jour" else null) { onPick(a) }
            }
            if (shown != null && shown.isEmpty()) item { Hint("Aucune app ne s'appelle comme ça.") }
        }
    }
}
