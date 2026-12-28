package com.metrolist.music.ui.component
import org.jetbrains.skia.Paint as SkiaPaint

import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.nativeCanvas
import org.jetbrains.skia.FilterBlurMode
import org.jetbrains.skia.Font
import org.jetbrains.skia.FontMgr
import org.jetbrains.skia.FontStyle
import org.jetbrains.skia.MaskFilter
import org.jetbrains.skia.Paint

private val boldTypeface by lazy { FontMgr.default.matchFamilyStyle(null, FontStyle.BOLD) }

// DESKTOP: reuse Paint, Font, and quantized MaskFilter per thread instead of allocating native Skia objects per glowing character per frame.
private class GlowDrawCache {
    val paint = Paint().apply { isAntiAlias = true }
    var font: Font? = null
    var fontSize = -1f
    var fontBold = false
    var maskFilter: MaskFilter? = null
    var blurKey = -1f
}

private val glowCache = ThreadLocal.withInitial { GlowDrawCache() }

actual fun Canvas.drawGlowText(text: String, x: Float, y: Float, style: GlowTextStyle) {
    val cache = glowCache.get()
    val size = style.textSize.coerceAtLeast(12f)
    val font = cache.font?.takeIf { cache.fontSize == size && cache.fontBold == style.bold }
        ?: Font(if (style.bold) boldTypeface else null, size).also {
            cache.font = it
            cache.fontSize = size
            cache.fontBold = style.bold
        }
    val paint = cache.paint
    paint.color = style.color
    if (style.blurRadius > 0f) {
        val quantized = (style.blurRadius * 2f).toInt() / 2f
        if (cache.blurKey != quantized || cache.maskFilter == null) {
            cache.blurKey = quantized
            cache.maskFilter = if (quantized > 0f) MaskFilter.makeBlur(FilterBlurMode.NORMAL, quantized / 2f) else null
        }
        paint.maskFilter = cache.maskFilter
    } else {
        paint.maskFilter = null
    }
    nativeCanvas.drawString(text, x, y, font, paint)
}
