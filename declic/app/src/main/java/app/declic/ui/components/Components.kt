@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.components

import android.content.Context
import android.util.LruCache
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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.declic.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val Gutter = 20.dp
private val CardShape = RoundedCornerShape(22.dp)

// ---------------------------------------------------------------- Structure

/** Écran à défilement avec grand titre éditorial, à la manière des apps iOS / Material de référence. */
@Composable
fun Screen(
    title: String,
    subtitle: String? = null,
    overline: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(C.bg)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Gutter)
    ) {
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (overline != null) {
                    Overline(overline)
                    Spacer(Modifier.height(6.dp))
                }
                Text(title, style = MaterialTheme.typography.headlineLarge)
            }
            trailing?.invoke()
        }
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = C.inkSoft)
        }
        Spacer(Modifier.height(24.dp))
        content()
        Spacer(Modifier.height(40.dp))
    }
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
        modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(color)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

/** Petit titre de section en capitales espacées. */
@Composable
fun Overline(text: String, modifier: Modifier = Modifier, color: Color = C.inkSoft) {
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = color, modifier = modifier)
}

/** Liste groupée : titre, carte contenant des lignes séparées, note de bas. */
@Composable
fun Group(
    title: String? = null,
    modifier: Modifier = Modifier,
    action: String? = null,
    onAction: (() -> Unit)? = null,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(modifier.fillMaxWidth().padding(bottom = 24.dp)) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Overline(title, Modifier.weight(1f))
                if (action != null && onAction != null) {
                    Text(action, style = MaterialTheme.typography.labelMedium, color = C.accent, modifier = Modifier.clickable(onClick = onAction))
                }
            }
        }
        Card(padding = 0.dp, content = content)
        if (footer != null) {
            Text(footer, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, modifier = Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
        }
    }
}

@Composable
fun Hairline(inset: Dp = 16.dp) {
    Box(Modifier.padding(start = inset).fillMaxWidth().height(1.dp).background(C.line))
}

@Composable
fun IconTile(icon: ImageVector, tint: Color = C.accent, bg: Color = C.accentSoft, size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(bg), contentAlignment = Alignment.Center) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.55f))
    }
}

@Composable
fun ListRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    iconTint: Color = C.accent,
    iconBg: Color = C.accentSoft,
    leading: (@Composable () -> Unit)? = null,
    trailingText: String? = null,
    trailingColor: Color = C.inkSoft,
    trailing: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        when {
            leading != null -> { leading(); Spacer(Modifier.width(14.dp)) }
            icon != null -> { IconTile(icon, iconTint, iconBg); Spacer(Modifier.width(14.dp)) }
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
        if (trailingText != null) {
            Spacer(Modifier.width(10.dp))
            Text(trailingText, style = MaterialTheme.typography.labelMedium, color = trailingColor)
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
        if (chevron) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Rounded.ChevronRight, null, tint = C.inkFaint, modifier = Modifier.size(20.dp))
        }
    }
}

// ---------------------------------------------------------------- Actions

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val bg by animateColorAsState(if (enabled) C.ink else C.surfaceAlt, label = "btn")
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) C.bg else C.inkFaint)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    Box(
        modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(50))
            .background(C.surfaceAlt)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (enabled) C.ink else C.inkFaint)
    }
}

@Composable
fun TextAction(text: String, color: Color = C.accent, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Text(
        text, style = MaterialTheme.typography.labelLarge, color = color,
        modifier = modifier.clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 8.dp)
    )
}

@Composable
fun Toggle(checked: Boolean, onChange: (Boolean) -> Unit) {
    Switch(
        checked = checked, onCheckedChange = onChange,
        colors = SwitchDefaults.colors(
            checkedThumbColor = C.surface, checkedTrackColor = C.accent, checkedBorderColor = C.accent,
            uncheckedThumbColor = C.inkFaint, uncheckedTrackColor = C.surfaceAlt, uncheckedBorderColor = C.line
        )
    )
}

/** Puce de sélection (filtres, durées...). */
@Composable
fun SelectChip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) C.ink else C.surface)
            .border(1.dp, if (selected) C.ink else C.line, RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) C.bg else C.ink)
    }
}

/** Contrôle segmenté (7 j / 14 j / 30 j). */
@Composable
fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(50)).background(C.surfaceAlt).padding(4.dp)
    ) {
        options.forEachIndexed { i, o ->
            val sel = i == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(50))
                    .background(if (sel) C.surface else Color.Transparent)
                    .clickable { onSelect(i) }
                    .padding(vertical = 9.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(o, style = MaterialTheme.typography.labelMedium, color = if (sel) C.ink else C.inkSoft)
            }
        }
    }
}

/** Ligne de choix du questionnaire. */
@Composable
fun OptionRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    selected: Boolean,
    multi: Boolean = true,
    badge: String? = null,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(C.surface)
            .border(if (selected) 1.5.dp else 1.dp, if (selected) C.ink else C.line, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (icon != null) {
            IconTile(icon, if (selected) C.onAccent else C.ink, if (selected) C.accent else C.surfaceAlt, 40.dp)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (badge != null) {
                    Spacer(Modifier.width(8.dp))
                    Tag(badge, C.accent, C.accentSoft)
                }
            }
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = C.inkSoft)
            }
        }
        Spacer(Modifier.width(12.dp))
        Checkmark(selected, round = !multi)
    }
}

@Composable
fun Checkmark(selected: Boolean, round: Boolean = true) {
    val shape = if (round) CircleShape else RoundedCornerShape(7.dp)
    Box(
        Modifier
            .size(24.dp)
            .clip(shape)
            .background(if (selected) C.ink else Color.Transparent)
            .border(1.5.dp, if (selected) C.ink else C.inkFaint, shape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Icon(Icons.Rounded.Check, null, tint = C.bg, modifier = Modifier.size(16.dp))
    }
}

@Composable
fun Tag(text: String, color: Color = C.inkSoft, bg: Color = C.surfaceAlt, modifier: Modifier = Modifier) {
    Box(modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 4.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = color, maxLines = 1)
    }
}

@Composable
fun Tags(items: List<String>, modifier: Modifier = Modifier) {
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { Tag(it) }
    }
}

// ---------------------------------------------------------------- Données

@Composable
fun ProgressLine(progress: Float, modifier: Modifier = Modifier, height: Dp = 6.dp, color: Color? = null) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(700), label = "bar")
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(C.surfaceAlt)) {
        Box(Modifier.fillMaxWidth(anim).fillMaxHeight().clip(RoundedCornerShape(50)).background(color ?: C.gauge(progress)))
    }
}

/** Anneau fin, une seule couleur, départ en haut. */
@Composable
fun Ring(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    stroke: Dp = 12.dp,
    color: Color? = null,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(1100, easing = FastOutSlowInEasing), label = "ring")
    val track = C.surfaceAlt
    val fill = color ?: C.gauge(progress)
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val tl = Offset(sw / 2, sw / 2)
            val s = Size(this.size.width - sw, this.size.height - sw)
            drawArc(track, -90f, 360f, false, tl, s, style = Stroke(sw))
            if (anim > 0f) drawArc(fill, -90f, 360f * anim, false, tl, s, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun StatCell(value: String, label: String, modifier: Modifier = Modifier, color: Color = C.ink) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.headlineSmall, color = color, maxLines = 1)
        Spacer(Modifier.height(2.dp))
        Text(label, style = MaterialTheme.typography.bodySmall, color = C.inkSoft, maxLines = 2)
    }
}

enum class DotState { DONE, MISSED, TODAY, FUTURE, NONE }

/** Bande de la semaine façon tracker d'habitudes : réussi, raté, aujourd'hui, à venir. */
@Composable
fun WeekStrip(days: List<Pair<String, DotState>>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        days.forEach { (label, st) ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = if (st == DotState.TODAY) C.ink else C.inkSoft)
                Spacer(Modifier.height(8.dp))
                val (bg, border) = when (st) {
                    DotState.DONE -> C.accent to C.accent
                    DotState.MISSED -> C.overSoft to C.overSoft
                    DotState.TODAY -> Color.Transparent to C.ink
                    DotState.FUTURE, DotState.NONE -> Color.Transparent to C.line
                }
                Box(
                    Modifier.size(34.dp).clip(CircleShape).background(bg).border(1.5.dp, border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    when (st) {
                        DotState.DONE -> Icon(Icons.Rounded.Check, null, tint = C.onAccent, modifier = Modifier.size(18.dp))
                        DotState.MISSED -> Box(Modifier.size(6.dp).clip(CircleShape).background(C.over))
                        else -> {}
                    }
                }
            }
        }
    }
}

/** Histogramme sobre : barres neutres, accent sous le budget, brique au-dessus, budget en pointillés. */
@Composable
fun Bars(values: List<Int>, budgets: List<Int?>, labels: List<String>, modifier: Modifier = Modifier, height: Dp = 150.dp, neutral: Boolean = false) {
    val max = ((values + budgets.filterNotNull()).maxOrNull() ?: 1).coerceAtLeast(1).toFloat() * 1.12f
    val anim = remember { Animatable(0f) }
    LaunchedEffect(values) { anim.snapTo(0f); anim.animateTo(1f, tween(800, easing = FastOutSlowInEasing)) }
    val accent = C.accent
    val over = C.over
    val faint = C.inkFaint
    val track = C.surfaceAlt
    val inkSoft = C.inkSoft
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = (slot * 0.56f).coerceAtMost(28.dp.toPx())
            values.forEachIndexed { i, v ->
                val b = budgets.getOrNull(i)
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(track, Offset(x, 0f), Size(bw, size.height), CornerRadius(bw / 2, bw / 2))
                val h = (size.height * (v / max) * anim.value).coerceAtLeast(if (v > 0) bw else 0f)
                val color = when {
                    neutral || b == null -> faint
                    v <= b -> accent
                    else -> over
                }
                if (h > 0) drawRoundRect(color, Offset(x, size.height - h), Size(bw, h), CornerRadius(bw / 2, bw / 2))
            }
            val firstBudget = budgets.indexOfFirst { it != null }
            if (firstBudget >= 0) {
                var prev: Offset? = null
                budgets.forEachIndexed { i, b ->
                    if (b == null) { prev = null; return@forEachIndexed }
                    val y = size.height - size.height * (b / max)
                    val p0 = Offset(i * slot + 2, y)
                    val p1 = Offset((i + 1) * slot - 2, y)
                    drawLine(inkSoft, p0, p1, strokeWidth = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
                    prev = p1
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Text(l, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = C.inkSoft, maxLines = 1)
            }
        }
    }
}

/** Le programme en escalier : chaque marche est une semaine, la marche courante est mise en avant. */
@Composable
fun StepChart(budgets: List<Int>, baseline: Int, current: Int, modifier: Modifier = Modifier, height: Dp = 120.dp) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(budgets) { anim.snapTo(0f); anim.animateTo(1f, tween(1000, easing = FastOutSlowInEasing)) }
    val ink = C.ink
    val accent = C.accent
    val faint = C.inkFaint
    val line = C.line
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (budgets.isEmpty()) return@Canvas
        val pts = listOf(baseline) + budgets
        val max = pts.max().toFloat()
        val min = pts.min() * 0.7f
        fun y(v: Int) = 8.dp.toPx() + (1f - (v - min) / (max - min).coerceAtLeast(1f)) * (size.height - 16.dp.toPx())
        val w = size.width / pts.size
        drawLine(line, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        pts.forEachIndexed { i, v ->
            if (i.toFloat() / pts.size > anim.value) return@forEachIndexed
            val x0 = i * w
            val x1 = x0 + w
            val step = i - 1 // i = 0 : point de départ
            val color = when {
                step == current -> accent
                step < current -> ink
                else -> faint
            }
            val sw = if (step == current) 5.dp.toPx() else 3.dp.toPx()
            drawLine(color, Offset(x0 + 3, y(v)), Offset(x1 - 3, y(v)), sw, cap = StrokeCap.Round,
                pathEffect = if (step > current) PathEffect.dashPathEffect(floatArrayOf(8f, 8f)) else null)
            if (i > 0) {
                drawLine(line, Offset(x0, y(pts[i - 1])), Offset(x0, y(v)), 1.dp.toPx())
            }
            if (step == current) drawCircle(accent, 6.dp.toPx(), Offset((x0 + x1) / 2, y(v)))
        }
    }
}

// ---------------------------------------------------------------- Gestes et animations

/** "Maintenir pour s'engager" : un vrai geste, avec retour haptique. */
@Composable
fun HoldButton(text: String, holdMs: Int = 2200, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var done by remember { mutableStateOf(false) }
    Box(
        modifier
            .fillMaxWidth()
            .height(60.dp)
            .clip(RoundedCornerShape(50))
            .background(C.surfaceAlt)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (done) return@detectTapGestures
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val job = scope.launch {
                        progress.animateTo(1f, tween(((1f - progress.value) * holdMs).toInt(), easing = LinearEasing))
                        done = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        onDone()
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
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(C.ink))
        Text(
            if (done) "C'est noté" else text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.labelLarge,
            color = if (progress.value > 0.5f) C.bg else C.ink
        )
    }
}

/** Respiration : un disque qui grandit (inspire, 4 s) puis se rétracte (expire, 4 s). */
@Composable
fun Breathing(modifier: Modifier = Modifier, size: Dp = 200.dp) {
    val t = rememberInfiniteTransition(label = "breath")
    val s by t.animateFloat(0.6f, 1f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    val soft = C.accentSoft
    val accent = C.accent
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2
            drawCircle(soft, r * s)
            drawCircle(accent.copy(alpha = 0.18f), r * s * 0.72f)
            drawCircle(accent, r * 0.18f)
        }
        Text(
            if (s > 0.8f) "Expire" else "Inspire",
            style = MaterialTheme.typography.headlineSmall,
            color = C.ink,
            modifier = Modifier.padding(top = size * 0.42f)
        )
    }
}

// ---------------------------------------------------------------- Divers

object IconCache {
    private val cache = LruCache<String, ImageBitmap>(120)
    fun get(ctx: Context, pkg: String): ImageBitmap? {
        cache.get(pkg)?.let { return it }
        val bmp = runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(108, 108).asImageBitmap() }.getOrNull()
        if (bmp != null) cache.put(pkg, bmp)
        return bmp
    }
}

@Composable
fun AppIcon(pkg: String, label: String, size: Dp = 40.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) { IconCache.get(ctx, pkg) }
    }
    val b = bmp
    if (b != null) {
        Image(b, contentDescription = label, modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.26f)))
    } else {
        Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.26f)).background(C.surfaceAlt), contentAlignment = Alignment.Center) {
            Text(label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = C.inkSoft)
        }
    }
}

/** Incrémente à chaque retour au premier plan (pour rafraîchir l'état des permissions). */
@Composable
fun rememberResumeTick(): Int {
    val owner = LocalLifecycleOwner.current
    var tick by remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_RESUME) tick++ }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    return tick
}

/** Bandeau d'information discret (avertissement, astuce). */
@Composable
fun Notice(text: String, title: String? = null, tone: Color = C.warn, bg: Color = C.warnSoft, onClick: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp)
    ) {
        if (title != null) {
            Text(title, style = MaterialTheme.typography.titleSmall, color = tone)
            Spacer(Modifier.height(2.dp))
        }
        Text(text, style = MaterialTheme.typography.bodySmall, color = if (title != null) C.ink else tone)
    }
}
