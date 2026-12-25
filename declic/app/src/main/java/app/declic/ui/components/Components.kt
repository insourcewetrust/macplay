@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.declic.data.fmtClock
import app.declic.ui.theme.C
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Marge latérale unique de toute l'app. */
val Gutter = 20.dp
private val CardShape = RoundedCornerShape(24.dp)
private val Pill = RoundedCornerShape(50)

// ---------------------------------------------------------------- Structure

/** Écran principal (onglet) : un titre, éventuellement une action à droite, du contenu qui défile. */
@Composable
fun Screen(title: String, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxSize().background(C.bg).statusBarsPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = Gutter)
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp).heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.weight(1f))
            trailing?.invoke()
        }
        content()
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * Page de détail ou de réglage : retour en haut à gauche, contenu qui défile, et l'action
 * principale ([bottom]) fixée en bas, toujours visible et à portée de pouce.
 */
@Composable
fun Page(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    close: Boolean = false,
    actions: (@Composable () -> Unit)? = null,
    bottom: (@Composable ColumnScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxSize().background(C.bg).statusBarsPadding().navigationBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
            IconAction(if (close) Icons.Rounded.Close else Icons.AutoMirrored.Rounded.ArrowBack, if (close) "Fermer" else "Retour", onClick = onBack)
            if (actions != null) { Spacer(Modifier.weight(1f)); actions() }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Gutter)) {
            if (title.isNotEmpty()) {
                Text(title, style = MaterialTheme.typography.headlineLarge, modifier = Modifier.padding(top = 4.dp))
                if (subtitle != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = C.inkSoft)
                }
                Spacer(Modifier.height(24.dp))
            }
            content()
            Spacer(Modifier.height(24.dp))
        }
        if (bottom != null) Column(Modifier.fillMaxWidth().padding(horizontal = Gutter, vertical = 12.dp), content = bottom)
    }
}

/** Bouton icône, zone tactile de 48 dp. */
@Composable
fun IconAction(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = if (enabled) C.ink else C.inkFaint) }
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    padding: Dp = 20.dp,
    color: Color = C.surface,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier.fillMaxWidth().clip(CardShape).background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

/** Titre de section, avec au plus une action. */
@Composable
fun SectionTitle(text: String, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = 40.dp).padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = C.inkSoft, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) TextAction(action, onClick = onAction)
    }
}

/** Liste groupée : titre, lignes dans un même bloc, note de bas. Séparer les lignes avec [Gap]. */
@Composable
fun Group(
    title: String? = null,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        if (title != null) SectionTitle(title, action, onAction)
        Card(padding = 0.dp, content = content)
        if (footer != null) {
            Text(footer, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
        }
    }
}

/** Séparation entre deux lignes d'un [Group] : un mince espace, pas un trait. */
@Composable
fun Gap() {
    Box(Modifier.fillMaxWidth().height(2.dp).background(C.bg))
}

@Composable
fun IconTile(icon: ImageVector, tint: Color = C.ink, bg: Color = C.surfaceAlt, size: Dp = 44.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.27f)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.5f))
    }
}

/** La ligne de liste de toute l'app : repère à gauche, texte, valeur ou contrôle à droite. */
@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    leading: (@Composable () -> Unit)? = null,
    value: String? = null,
    valueColor: Color = C.inkSoft,
    trailing: (@Composable () -> Unit)? = null,
    titleColor: Color = C.ink,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier.fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            leading != null -> { leading(); Spacer(Modifier.width(14.dp)) }
            icon != null -> { Icon(icon, null, tint = C.ink, modifier = Modifier.size(24.dp)); Spacer(Modifier.width(16.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = titleColor, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
        }
        if (value != null) {
            Spacer(Modifier.width(12.dp))
            Text(value, style = MaterialTheme.typography.titleMedium, color = valueColor, textAlign = TextAlign.End)
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        } else if (onClick != null) {
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = C.inkFaint, modifier = Modifier.size(20.dp))
        }
    }
}

/** Ligne avec interrupteur : toute la ligne est cliquable. */
@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 64.dp).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
        }
        Spacer(Modifier.width(12.dp))
        Toggle(checked, null)
    }
}

/** Ligne qui déplie la suite. */
@Composable
fun MoreRow(text: String, onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 52.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = C.accent)
    }
}

// ---------------------------------------------------------------- Actions

/** L'action principale de l'écran. Une seule par écran. */
@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    val bg by animateColorAsState(if (enabled) C.ink else C.surfaceAlt, label = "btn")
    ButtonBase(text, modifier, enabled, icon, bg, if (enabled) C.bg else C.inkSoft, onClick)
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) =
    ButtonBase(text, modifier, enabled, icon, C.surfaceAlt, if (enabled) C.ink else C.inkSoft, onClick)

@Composable
private fun ButtonBase(text: String, modifier: Modifier, enabled: Boolean, icon: ImageVector?, bg: Color, fg: Color, onClick: () -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Pill).background(bg)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(10.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, color = fg, textAlign = TextAlign.Center)
    }
}

@Composable
fun TextAction(text: String, modifier: Modifier = Modifier, color: Color = C.accent, onClick: () -> Unit) {
    Box(
        modifier.clip(Pill).clickable(role = Role.Button, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.titleSmall, color = color, textAlign = TextAlign.Center) }
}

@Composable
fun Toggle(checked: Boolean, onChange: ((Boolean) -> Unit)?) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = C.surface, checkedTrackColor = C.accent, checkedBorderColor = C.accent,
            uncheckedThumbColor = C.inkSoft, uncheckedTrackColor = C.surfaceAlt, uncheckedBorderColor = C.surfaceAlt
        )
    )
}

/** Puce de choix court (durées, humeurs...). */
@Composable
fun SelectChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(Pill).background(if (selected) C.ink else C.surfaceAlt)
            .selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, style = MaterialTheme.typography.titleSmall, color = if (selected) C.bg else C.ink) }
}

/** Choix exclusif entre 2 ou 3 états, tous visibles. */
@Composable
fun Segmented(options: List<String>, selected: Int, modifier: Modifier = Modifier, onSelect: (Int) -> Unit) {
    Row(modifier.fillMaxWidth().clip(Pill).background(C.surfaceAlt).padding(4.dp)) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier.weight(1f).clip(Pill).background(if (sel) C.surface else Color.Transparent)
                    .selectable(sel, role = Role.RadioButton) { onSelect(i) }.heightIn(min = 44.dp).padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center
            ) { Text(o, style = MaterialTheme.typography.titleSmall, color = if (sel) C.ink else C.inkSoft, maxLines = 1) }
        }
    }
}

/** Réponse d'une question à choix. */
@Composable
fun OptionRow(title: String, subtitle: String? = null, icon: ImageVector? = null, selected: Boolean, multi: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(C.surface)
            .border(2.dp, if (selected) C.ink else Color.Transparent, shape)
            .selectable(selected, role = if (multi) Role.Checkbox else Role.RadioButton, onClick = onClick)
            .heightIn(min = 64.dp).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            Icon(icon, null, tint = C.ink, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
        }
        Spacer(Modifier.width(12.dp))
        Checkmark(selected)
    }
}

@Composable
fun Checkmark(selected: Boolean) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).background(if (selected) C.ink else Color.Transparent)
            .border(2.dp, if (selected) C.ink else C.inkFaint, CircleShape),
        contentAlignment = Alignment.Center
    ) { if (selected) Icon(Icons.Rounded.Check, null, tint = C.bg, modifier = Modifier.size(16.dp)) }
}

@Composable
fun RoundButton(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(C.surfaceAlt).clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) { Icon(icon, label, tint = if (enabled) C.ink else C.inkFaint, modifier = Modifier.size(22.dp)) }
}

/** Réglage d'une valeur : le curseur pour aller vite, les boutons pour être précis. */
@Composable
fun ValuePicker(value: Int, onChange: (Int) -> Unit, min: Int, max: Int, step: Int, format: (Int) -> String, caption: String? = null) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.Rounded.Remove, "Moins", value > min) { onChange((value - step).coerceAtLeast(min)) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(format(value), style = MaterialTheme.typography.displaySmall, maxLines = 1)
                if (caption != null) Text(caption, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
            RoundButton(Icons.Rounded.Add, "Plus", value < max) { onChange((value + step).coerceAtMost(max)) }
        }
        Spacer(Modifier.height(8.dp))
        Slider(
            value.toFloat().coerceIn(min.toFloat(), max.toFloat()),
            { onChange((min + ((it - min) / step).roundToInt() * step).coerceIn(min, max)) },
            valueRange = min.toFloat()..max.toFloat(), colors = sliderColors()
        )
    }
}

@Composable
fun sliderColors() = SliderDefaults.colors(thumbColor = C.ink, activeTrackColor = C.ink, inactiveTrackColor = C.surfaceAlt)

@Composable
fun textFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = C.ink, unfocusedBorderColor = C.surface,
    focusedContainerColor = C.surface, unfocusedContainerColor = C.surface,
    cursorColor = C.accent, focusedTextColor = C.ink, unfocusedTextColor = C.ink
)

/** Ligne de réglage d'heure, par pas de [step] minutes. */
@Composable
fun TimeRow(label: String, minute: Int, step: Int = 15, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        RoundButton(Icons.Rounded.Remove, "$label plus tôt") { onChange((minute - step + 1440) % 1440) }
        Text(fmtClock(minute), style = MaterialTheme.typography.titleLarge, modifier = Modifier.width(76.dp), textAlign = TextAlign.Center)
        RoundButton(Icons.Rounded.Add, "$label plus tard") { onChange((minute + step) % 1440) }
    }
}

// ---------------------------------------------------------------- Données

/** Barre de progression. Fine dans les listes, épaisse quand c'est l'info principale. */
@Composable
fun Meter(progress: Float, modifier: Modifier = Modifier, height: Dp = 6.dp, color: Color? = null, track: Color = C.surfaceAlt) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700, easing = FastOutSlowInEasing), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(Pill).background(track)) {
        Box(Modifier.fillMaxWidth(anim).fillMaxHeight().clip(Pill).background(color ?: C.gauge(progress)))
    }
}

@Composable
fun StatCell(value: String, label: String, modifier: Modifier = Modifier, color: Color = C.ink) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color, maxLines = 1)
        Text(label, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
    }
}

enum class DotState(val spoken: String) {
    DONE("réussi"), MISSED("dépassé"), TODAY("aujourd'hui"), FUTURE("à venir"), NONE("sans donnée")
}

/** Les 7 jours de l'étape en cours : réussi, dépassé, aujourd'hui, à venir. Toucher un jour l'ouvre. */
@Composable
fun WeekStrip(days: List<Pair<String, DotState>>, onClick: ((Int) -> Unit)? = null) {
    Row(Modifier.fillMaxWidth()) {
        days.forEachIndexed { i, (label, st) ->
            val open = onClick != null && st != DotState.FUTURE && st != DotState.NONE
            Column(
                Modifier.weight(1f).clip(RoundedCornerShape(16.dp)).then(if (open) Modifier.clickable(role = Role.Button) { onClick?.invoke(i) } else Modifier)
                    .padding(vertical = 4.dp).semantics(mergeDescendants = true) { contentDescription = "$label : ${st.spoken}" },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val bg = when (st) { DotState.DONE -> C.accent; DotState.MISSED -> C.overSoft; else -> Color.Transparent }
                val border = when (st) { DotState.DONE -> C.accent; DotState.MISSED -> C.overSoft; DotState.TODAY -> C.ink; else -> C.line }
                Box(Modifier.size(36.dp).clip(CircleShape).background(bg).border(2.dp, border, CircleShape), contentAlignment = Alignment.Center) {
                    when (st) {
                        DotState.DONE -> Icon(Icons.Rounded.Check, null, tint = C.onAccent, modifier = Modifier.size(18.dp))
                        DotState.MISSED -> Icon(Icons.Rounded.Close, null, tint = C.over, modifier = Modifier.size(16.dp))
                        else -> {}
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (st == DotState.TODAY) C.ink else C.inkSoft)
            }
        }
    }
}

/** Ce que dit un graphique : le total par défaut, ou la barre touchée. */
data class BarInfo(val title: String, val value: String, val note: String = "")

/** Toucher ou glisser à l'horizontale choisit une colonne ; toucher à nouveau la même désélectionne. */
@Composable
private fun Modifier.scrub(n: Int, selected: Int?, onSelect: (Int?) -> Unit): Modifier {
    val haptic = LocalHapticFeedback.current
    val now by rememberUpdatedState(selected)
    val act by rememberUpdatedState(onSelect)
    fun pick(i: Int?) { if (i != now) { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); act(i) } }
    fun at(x: Float, w: Int) = (x / w.coerceAtLeast(1) * n).toInt().coerceIn(0, (n - 1).coerceAtLeast(0))
    return this
        .pointerInput(n) { detectTapGestures { o -> at(o.x, size.width).let { pick(if (it == now) null else it) } } }
        // Seul un geste horizontal est capté : la page défile normalement par-dessus le graphique.
        .pointerInput(n) { detectHorizontalDragGestures(onDragStart = { pick(at(it.x, size.width)) }) { c, _ -> c.consume(); pick(at(c.position.x, size.width)) } }
}

/** Pour un lecteur d'écran, un graphique se parcourt comme un curseur. */
private fun Modifier.chartSemantics(description: String, info: BarInfo, n: Int, selected: Int?, onSelect: (Int?) -> Unit): Modifier = clearAndSetSemantics {
    contentDescription = description
    stateDescription = listOf(info.title, info.value, info.note).filter { it.isNotEmpty() }.joinToString(", ")
    if (n > 1) {
        progressBarRangeInfo = ProgressBarRangeInfo((selected ?: (n - 1)).toFloat(), 0f..(n - 1).toFloat(), n - 2)
        setProgress { v -> onSelect(v.roundToInt().coerceIn(0, n - 1)); true }
    }
}

/**
 * Histogramme sobre : vert sous la limite, rouge au-dessus, gris sans limite. La limite est en pointillés.
 * [info] s'affiche au-dessus, à hauteur fixe pour que rien ne saute. [onOpen] mène au détail de la barre choisie.
 */
@Composable
fun Bars(
    values: List<Int>, labels: List<String>, description: String, info: BarInfo, selected: Int?, onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier, budgets: List<Int?> = emptyList(), height: Dp = 140.dp, highlight: Int? = null, noteLines: Int = 1, onOpen: (() -> Unit)? = null
) {
    val max = ((values + budgets.filterNotNull()).maxOrNull() ?: 1).coerceAtLeast(1).toFloat() * 1.08f
    val anim = remember { Animatable(0f) }
    LaunchedEffect(description) { anim.snapTo(0f); anim.animateTo(1f, tween(600, easing = FastOutSlowInEasing)) }
    val accent = C.accent
    val over = C.over
    val faint = C.inkFaint
    val ink = C.ink
    val line = C.line
    val dash = C.inkSoft
    Column(modifier) {
        // Hauteur fixe, avec ou sans bouton : le graphique ne bouge pas sous le doigt.
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(info.title, style = MaterialTheme.typography.bodyMedium, color = C.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(info.value, style = MaterialTheme.typography.headlineMedium, maxLines = 1)
            }
            if (onOpen != null) {
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.clip(Pill).background(C.surfaceAlt).clickable(role = Role.Button, onClickLabel = "Ouvrir ${info.title}", onClick = onOpen)
                        .padding(start = 16.dp, end = 10.dp, top = 12.dp, bottom = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Détail", style = MaterialTheme.typography.titleSmall)
                        Icon(Icons.Rounded.ChevronRight, null, modifier = Modifier.size(20.dp))
                    }
                }
            }
        }
        Text(info.note, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, minLines = noteLines, maxLines = noteLines, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.chartSemantics(description, info, values.size, selected, onSelect).scrub(values.size, selected, onSelect)) {
            Canvas(Modifier.fillMaxWidth().height(height)) {
                val n = values.size.coerceAtLeast(1)
                val slot = size.width / n
                val bw = (slot * 0.62f).coerceAtMost(30.dp.toPx())
                val r = CornerRadius((bw / 2).coerceAtMost(8.dp.toPx()))
                drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                values.forEachIndexed { i, v ->
                    val b = budgets.getOrNull(i)
                    val h = (size.height * (v / max) * anim.value).coerceAtLeast(if (v > 0) 4.dp.toPx() else 0f)
                    val color = when {
                        b != null -> if (v <= b) accent else over
                        i == (selected ?: highlight) -> ink
                        else -> faint
                    }
                    if (h > 0) drawRoundRect(color, Offset(i * slot + (slot - bw) / 2, size.height - h), Size(bw, h), r, alpha = if (selected != null && i != selected) 0.35f else 1f)
                }
                budgets.forEachIndexed { i, b ->
                    if (b == null) return@forEachIndexed
                    val y = size.height - size.height * (b / max)
                    drawLine(
                        dash, Offset(i * slot, y), Offset((i + 1) * slot, y), 1.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), i * slot % 8.dp.toPx())
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            // Chaque étiquette peut déborder sur ses voisines vides : jamais coupée, même sur 30 jours.
            Row(Modifier.fillMaxWidth()) {
                labels.forEachIndexed { i, l ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (l.isNotEmpty()) Text(
                            l, style = MaterialTheme.typography.labelSmall, color = if (i == selected) C.ink else C.inkSoft,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Visible
                        )
                    }
                }
            }
        }
    }
}

/** Le programme en escalier : une marche par semaine, la marche en cours en couleur. Toucher une marche la choisit. */
@Composable
fun StepChart(
    budgets: List<Int>, baseline: Int, current: Int, info: BarInfo, selected: Int?, onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier, height: Dp = 96.dp
) {
    val accent = C.accent
    val ink = C.ink
    val faint = C.surfaceAlt
    val max = (listOf(baseline) + budgets).max().coerceAtLeast(1).toFloat()
    Column(modifier) {
        Canvas(
            Modifier.fillMaxWidth().height(height).chartSemantics("Programme, étape par étape", info, budgets.size, selected, onSelect)
                .scrub(budgets.size, selected, onSelect)
        ) {
            if (budgets.isEmpty()) return@Canvas
            val gap = 4.dp.toPx()
            val w = (size.width - gap * (budgets.size - 1)) / budgets.size
            budgets.forEachIndexed { i, v ->
                val h = size.height * (v / max)
                val color = when { i == current -> accent; i < current -> ink; else -> faint }
                val o = Offset(i * (w + gap), size.height - h)
                val r = CornerRadius(6.dp.toPx().coerceAtMost(w / 2))
                drawRoundRect(color, o, Size(w, h), r, alpha = if (selected != null && i != selected && i <= current) 0.35f else 1f)
                if (i == selected && i > current) drawRoundRect(ink, o, Size(w, h), r, style = Stroke(2.dp.toPx()))
            }
        }
        Spacer(Modifier.height(10.dp))
        Row {
            Text(info.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            Text(info.value, style = MaterialTheme.typography.titleSmall)
        }
        Text(info.note, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

// ---------------------------------------------------------------- Gestes et animations

/** Maintenir pour confirmer : réservé aux décisions qui engagent. */
@Composable
fun HoldButton(text: String, modifier: Modifier = Modifier, holdMs: Int = 1500, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var done by remember { mutableStateOf(false) }
    fun finish() {
        if (done) return
        done = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onDone()
    }
    Box(
        modifier.fillMaxWidth().height(60.dp).clip(Pill).background(C.accentSoft)
            // Un lecteur d'écran ne sait pas "maintenir" : pour lui, une activation suffit.
            .semantics { onClick(text) { finish(); true } }
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (done) return@detectTapGestures
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val job = scope.launch {
                        progress.animateTo(1f, tween(((1f - progress.value) * holdMs).toInt(), easing = LinearEasing))
                        finish()
                    }
                    tryAwaitRelease()
                    if (!done) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(250)) }
                    }
                })
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(C.accent))
        Text(
            if (done) "C'est noté" else text, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge, color = if (progress.value > 0.5f) C.onAccent else C.ink
        )
    }
}

/** Respiration : un disque qui grandit (inspire) puis se rétracte (expire). */
@Composable
fun Breathing(modifier: Modifier = Modifier, size: Dp = 200.dp, center: (@Composable () -> Unit)? = null) {
    val t = rememberInfiniteTransition(label = "breath")
    val s by t.animateFloat(0.72f, 1f, infiniteRepeatable(tween(3500, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val soft = C.accentSoft
    val ring = C.accent.copy(alpha = 0.16f)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(soft, r * s)
            drawCircle(ring, r * s * 0.76f)
        }
        center?.invoke()
    }
}

/** Bandeau d'information. Avec [onClick], il mène à la solution. */
@Composable
fun Notice(text: String, title: String? = null, tone: Color = C.ink, bg: Color = C.surfaceAlt, action: String? = null, onClick: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(16.dp)
    ) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tone)
            Spacer(Modifier.height(2.dp))
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = C.ink)
        if (action != null) {
            Spacer(Modifier.height(10.dp))
            Text(action, style = MaterialTheme.typography.titleSmall, color = tone)
        }
    }
}
