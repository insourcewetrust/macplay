package app.declic.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.declic.ui.theme.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object IconCache {
    private val cache = LruCache<String, ImageBitmap>(120)
    fun peek(pkg: String): ImageBitmap? = cache.get(pkg)
    fun get(ctx: Context, pkg: String): ImageBitmap? {
        cache.get(pkg)?.let { return it }
        val bmp = runCatching { ctx.packageManager.getApplicationIcon(pkg).toBitmap(144, 144).asImageBitmap() }.getOrNull()
        if (bmp != null) cache.put(pkg, bmp)
        return bmp
    }
}

/** Icône d'une app. [dimmed] : estompée, pour une app fermée en ce moment. */
@Composable
fun AppIcon(pkg: String, label: String, size: Dp = 44.dp, dimmed: Boolean = false) {
    val ctx = LocalContext.current
    val bmp by produceState(IconCache.peek(pkg), pkg) {
        value = withContext(Dispatchers.IO) { IconCache.get(ctx, pkg) }
    }
    val b = bmp
    val shape = RoundedCornerShape(size * 0.27f)
    val m = Modifier.size(size).alpha(if (dimmed) 0.4f else 1f).clip(shape)
    // Le nom est toujours écrit à côté : l'icône est décorative pour un lecteur d'écran.
    if (b != null) Image(b, contentDescription = null, modifier = m)
    else Box(m.background(C.surfaceAlt), contentAlignment = Alignment.Center) {
        Text(label.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = C.inkSoft)
    }
}
