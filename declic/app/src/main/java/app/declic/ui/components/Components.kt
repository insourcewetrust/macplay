@file:OptIn(ExperimentalLayoutApi::class)

package app.declic.ui.components

import android.content.Context
import android.util.LruCache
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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.declic.ui.theme.Caption
import app.declic.ui.theme.DC
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Fond sombre avec deux halos de couleur, pour donner de la profondeur. */
@Composable
fun GlowBackground(modifier: Modifier = Modifier, warm: Boolean = false, content: @Composable BoxScope.() -> Unit) {
    val t = rememberInfiniteTransition(label = "glow")
    val shift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing), RepeatMode.Reverse), label = "s")
    val a = if (warm) DC.Coral else DC.Violet
    val b = if (warm) DC.Pink else DC.Mint
    Box(
        modifier
            .fillMaxSize()
            .background(DC.Bg)
            .drawBehind {
                drawCircle(
                    Brush.radialGradient(listOf(a.copy(alpha = 0.28f), Color.Transparent), center = Offset(size.width * (0.15f + 0.2f * shift), size.height * 0.08f), radius = size.width * 0.9f),
                    radius = size.width * 0.9f, center = Offset(size.width * (0.15f + 0.2f * shift), size.height * 0.08f)
                )
                drawCircle(
                    Brush.radialGradient(listOf(b.copy(alpha = 0.16f), Color.Transparent), center = Offset(size.width * (0.95f - 0.2f * shift), size.height * 0.75f), radius = size.width),
                    radius = size.width, center = Offset(size.width * (0.95f - 0.2f * shift), size.height * 0.75f)
                )
            },
        content = content
    )
}

@Composable
fun DCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    highlight: Boolean = false,
    padding: Dp = 18.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(26.dp)
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(DC.Surface.copy(alpha = 0.92f))
            .border(1.dp, if (highlight) Brush.linearGradient(DC.brandColors) else Brush.linearGradient(listOf(DC.Stroke, DC.Stroke)), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(padding),
        content = content
    )
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, warm: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(58.dp)
            .clip(shape)
            .background(if (enabled) (if (warm) DC.warm else DC.brand) else Brush.linearGradient(listOf(DC.Surface2, DC.Surface2)))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) Color.White else DC.TextFaint, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(shape)
            .border(1.dp, DC.Stroke, shape)
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = if (enabled) DC.Text else DC.TextFaint, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
    }
}

@Composable
fun Pill(text: String, color: Color = DC.Violet, modifier: Modifier = Modifier) {
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(text, color = color, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        if (action != null && onAction != null) {
            Text(action, color = DC.Violet, fontWeight = FontWeight.SemiBold, modifier = Modifier.clickable(onClick = onAction).padding(6.dp))
        }
    }
}

/** Anneau de progression animé, avec dégradé. */
@Composable
fun Ring(
    progress: Float,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    stroke: Dp = 18.dp,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1.25f), tween(1200, easing = FastOutSlowInEasing), label = "ring")
    val over = progress >= 1f
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val sw = stroke.toPx()
            val inset = sw / 2
            val arcSize = Size(this.size.width - sw, this.size.height - sw)
            drawArc(DC.Surface2, 135f, 270f, false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
            val brush = if (over) Brush.sweepGradient(listOf(DC.Coral, DC.Pink, DC.Coral))
            else Brush.sweepGradient(listOf(DC.Mint, DC.Violet, DC.Blue, DC.Mint))
            drawArc(brush, 135f, 270f * anim.coerceAtMost(1f), false, Offset(inset, inset), arcSize, style = Stroke(sw, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Bar(progress: Float, modifier: Modifier = Modifier, height: Dp = 8.dp, color: Color? = null) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), tween(900), label = "bar")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(DC.Surface2)
    ) {
        Box(
            Modifier
                .fillMaxWidth(anim)
                .fillMaxHeight()
                .clip(RoundedCornerShape(50))
                .background(color ?: DC.gauge(progress))
        )
    }
}

@Composable
fun Stat(value: String, label: String, modifier: Modifier = Modifier, color: Color = DC.Text) {
    Column(modifier) {
        Text(value, color = color, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
        Text(label, style = Caption)
    }
}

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
fun AppIcon(pkg: String, label: String, size: Dp = 42.dp) {
    val ctx = LocalContext.current
    val bmp by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) { IconCache.get(ctx, pkg) }
    }
    val b = bmp
    if (b != null) {
        Image(b, contentDescription = label, modifier = Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)))
    } else {
        Box(
            Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(DC.Surface2),
            contentAlignment = Alignment.Center
        ) {
            Text(label.take(1).uppercase(), fontWeight = FontWeight.Bold, color = DC.TextDim)
        }
    }
}

/** Carte de choix utilisée dans le questionnaire. */
@Composable
fun OptionCard(emoji: String, title: String, subtitle: String? = null, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val scale by animateFloatAsState(if (selected) 1f else 0.985f, label = "opt")
    Row(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) DC.Violet.copy(alpha = 0.14f) else DC.Surface)
            .border(if (selected) 2.dp else 1.dp, if (selected) Brush.linearGradient(DC.brandColors) else Brush.linearGradient(listOf(DC.Stroke, DC.Stroke)), shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = (16 * scale).dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(emoji, fontSize = 26.sp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = DC.TextDim)
        }
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(if (selected) DC.Mint else Color.Transparent)
                .border(2.dp, if (selected) DC.Mint else DC.Stroke, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (selected) Text("✓", color = DC.Bg, fontWeight = FontWeight.Black, fontSize = 14.sp)
        }
    }
}

/** Bouton "maintenir pour s'engager" : un vrai geste d'engagement, pas un simple tap. */
@Composable
fun HoldButton(text: String, holdMs: Int = 2500, modifier: Modifier = Modifier, onDone: () -> Unit) {
    val progress = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    var done by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier
            .fillMaxWidth()
            .height(68.dp)
            .clip(shape)
            .background(DC.Surface2)
            .pointerInput(Unit) {
                detectTapGestures(onPress = {
                    if (done) return@detectTapGestures
                    val job = scope.launch {
                        progress.animateTo(1f, tween(((1f - progress.value) * holdMs).toInt(), easing = LinearEasing))
                        done = true
                        onDone()
                    }
                    tryAwaitRelease()
                    if (!done) {
                        job.cancel()
                        scope.launch { progress.animateTo(0f, tween(300)) }
                    }
                })
            },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(progress.value).background(DC.brand))
        Text(
            if (done) "Engagement pris ✨" else text,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.Center,
            fontWeight = FontWeight.Bold,
            fontSize = 17.sp,
            color = Color.White
        )
    }
}

/** Histogramme quotidien avec ligne de budget. */
@Composable
fun DayBars(values: List<Int>, budgets: List<Int?>, labels: List<String>, modifier: Modifier = Modifier, height: Dp = 160.dp) {
    val max = ((values + budgets.filterNotNull()).maxOrNull() ?: 1).coerceAtLeast(1).toFloat() * 1.1f
    val anim = remember { Animatable(0f) }
    LaunchedEffect(values) { anim.snapTo(0f); anim.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val n = values.size.coerceAtLeast(1)
            val slot = size.width / n
            val bw = slot * 0.58f
            values.forEachIndexed { i, v ->
                val b = budgets.getOrNull(i)
                val h = size.height * (v / max) * anim.value
                val color = when {
                    b == null -> DC.Violet
                    v <= b -> DC.Mint
                    else -> DC.Coral
                }
                val x = i * slot + (slot - bw) / 2
                drawRoundRect(
                    Brush.verticalGradient(listOf(color, color.copy(alpha = 0.45f)), startY = size.height - h, endY = size.height),
                    topLeft = Offset(x, size.height - h),
                    size = Size(bw, h.coerceAtLeast(2f)),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(bw / 3, bw / 3)
                )
                if (b != null) {
                    val y = size.height - size.height * (b / max)
                    drawLine(DC.Text.copy(alpha = 0.5f), Offset(i * slot + 2, y), Offset((i + 1) * slot - 2, y), strokeWidth = 3f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth()) {
            labels.forEach { l ->
                Text(l, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = Caption, maxLines = 1)
            }
        }
    }
}

/** Courbe du programme : du point de départ à l'objectif, palier par palier. */
@Composable
fun ProgramCurve(budgets: List<Int>, baseline: Int, current: Int, modifier: Modifier = Modifier, height: Dp = 140.dp) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(budgets) { anim.snapTo(0f); anim.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (budgets.isEmpty()) return@Canvas
        val pts = listOf(baseline) + budgets
        val max = pts.max().toFloat() * 1.08f
        val min = (pts.min() * 0.75f)
        val dx = size.width / (pts.size - 1).coerceAtLeast(1)
        fun y(v: Int) = size.height - (v - min) / (max - min) * size.height
        val path = androidx.compose.ui.graphics.Path()
        pts.forEachIndexed { i, v ->
            val x = i * dx
            if (i == 0) path.moveTo(x, y(v)) else {
                val px = (i - 1) * dx
                path.cubicTo(px + dx / 2, y(pts[i - 1]), px + dx / 2, y(v), x, y(v))
            }
        }
        val visibleW = size.width * anim.value
        clipRect(0f, 0f, visibleW, size.height) {
            drawPath(path, Brush.horizontalGradient(listOf(DC.Coral, DC.Violet, DC.Mint)), style = Stroke(6f, cap = StrokeCap.Round))
        }
        pts.forEachIndexed { i, v ->
            val x = i * dx
            if (x > visibleW) return@forEachIndexed
            val isCurrent = i == current + 1
            drawCircle(if (i <= current + 1) DC.Mint else DC.Surface2, radius = if (isCurrent) 11f else 6f, center = Offset(x.coerceIn(8f, size.width - 8f), y(v)))
            if (isCurrent) drawCircle(DC.Mint.copy(alpha = 0.25f), radius = 22f, center = Offset(x.coerceIn(8f, size.width - 8f), y(v)))
        }
    }
}

/** Cercle de respiration (4 s inspire, 4 s expire). */
@Composable
fun BreathingCircle(modifier: Modifier = Modifier, size: Dp = 200.dp, warm: Boolean = false) {
    val t = rememberInfiniteTransition(label = "breath")
    val s by t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(4000, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "b")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2 * s
            val c = if (warm) listOf(DC.Coral, DC.Pink) else listOf(DC.Violet, DC.Mint)
            drawCircle(Brush.radialGradient(listOf(c[1].copy(alpha = 0.35f), Color.Transparent), radius = r * 1.4f), radius = r * 1.4f)
            drawCircle(Brush.linearGradient(c), radius = r, alpha = 0.85f)
        }
        Text(if (s > 0.78f) "expire" else "inspire", color = Color.White.copy(alpha = 0.9f), fontWeight = FontWeight.SemiBold)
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

@Composable
fun Chips(items: List<String>, modifier: Modifier = Modifier) {
    androidx.compose.foundation.layout.FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { Pill(it, DC.TextDim) }
    }
}
