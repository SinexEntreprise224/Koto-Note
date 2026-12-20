package com.example.ui.theme

import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.ColorUtils
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Couleur d'ambiance dérivée de la pochette (moyenne pondérée par la saturation sur une
 * miniature 24×24), ramenée à une luminosité compatible avec un fond sombre.
 * Retourne `null` sans pochette ou en cas d'échec : l'appelant retombe sur l'accent du thème.
 */
@Composable
fun rememberCoverAccent(localPath: String?, remoteUrl: String?): Color? {
    val context = LocalContext.current
    val data: Any? = remember(localPath, remoteUrl) {
        localPath?.takeIf { it.isNotBlank() }?.let { File(it) } ?: remoteUrl?.takeIf { it.isNotBlank() }
    }
    val state = produceState<Color?>(initialValue = null, data) {
        value = if (data == null) null else runCatching {
            withContext(Dispatchers.IO) {
                val request = ImageRequest.Builder(context)
                    .data(data)
                    .size(24)
                    .allowHardware(false)
                    .build()
                val result = context.imageLoader.execute(request) as? SuccessResult
                val bitmap = (result?.drawable as? BitmapDrawable)?.bitmap
                bitmap?.let { dominantAccent(it) }
            }
        }.getOrNull()
    }
    return state.value
}

internal fun dominantAccent(bitmap: Bitmap): Color? {
    val w = bitmap.width
    val h = bitmap.height
    if (w <= 0 || h <= 0) return null
    var r = 0.0
    var g = 0.0
    var b = 0.0
    var weightSum = 0.0
    val hsl = FloatArray(3)
    for (y in 0 until h) {
        for (x in 0 until w) {
            val px = bitmap.getPixel(x, y)
            ColorUtils.colorToHSL(px, hsl)
            val weight = 0.05 + hsl[1] * (1.0 - kotlin.math.abs(hsl[2] * 2.0 - 1.0))
            r += ((px shr 16) and 0xFF) * weight
            g += ((px shr 8) and 0xFF) * weight
            b += (px and 0xFF) * weight
            weightSum += weight
        }
    }
    if (weightSum <= 0.0) return null
    val avg = android.graphics.Color.rgb((r / weightSum).toInt(), (g / weightSum).toInt(), (b / weightSum).toInt())
    ColorUtils.colorToHSL(avg, hsl)
    hsl[1] = hsl[1].coerceIn(0.35f, 0.85f)
    hsl[2] = hsl[2].coerceIn(0.38f, 0.58f)
    return Color(ColorUtils.HSLToColor(hsl))
}
