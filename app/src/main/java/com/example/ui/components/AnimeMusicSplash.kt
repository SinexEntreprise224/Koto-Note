package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.SoraFontFamily

/**
 * Écran de démarrage : l'icône apparaît, puis « Anime Music » se dévoile de gauche à droite
 * avec un trait de lumière verte qui balaie le nom, avant un fondu vers l'application.
 */
@Composable
fun AnimeMusicSplash(onFinished: () -> Unit) {
    val iconIn = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    val fadeOut = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        iconIn.animateTo(1f, tween(450, easing = FastOutSlowInEasing))
        reveal.animateTo(1f, tween(1100, easing = LinearEasing))
        kotlinx.coroutines.delay(350)
        fadeOut.animateTo(1f, tween(350))
        onFinished()
    }

    val green = Color(0xFF1FE05A)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .alpha(1f - fadeOut.value)
            .background(Color(0xFF020A04))
            .semantics { contentDescription = "Anime Music" },
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Image(
                painter = painterResource(R.drawable.splash_icon),
                contentDescription = null,
                modifier = Modifier
                    .size(132.dp)
                    .scale(0.82f + 0.18f * iconIn.value)
                    .alpha(iconIn.value)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(30.dp))
            )
            Spacer(Modifier.height(28.dp))
            var textWidthPx = remember { floatArrayOf(0f) }
            Text(
                text = "Anime Music",
                style = TextStyle(
                    fontFamily = SoraFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontStyle = FontStyle.Italic,
                    fontSize = 40.sp,
                    color = Color.White,
                    shadow = androidx.compose.ui.graphics.Shadow(green.copy(alpha = 0.8f), Offset.Zero, 22f)
                ),
                modifier = Modifier
                    .onSizeChanged { textWidthPx[0] = it.width.toFloat() }
                    .drawWithContent {
                        val x = size.width * reveal.value
                        clipRect(0f, 0f, x, size.height) { this@drawWithContent.drawContent() }
                        if (reveal.value in 0.01f..0.99f) {
                            drawRect(
                                brush = Brush.horizontalGradient(
                                    listOf(Color.Transparent, green.copy(alpha = 0.85f), Color.Transparent),
                                    startX = x - 40f, endX = x + 40f
                                ),
                                topLeft = Offset(x - 40f, 0f),
                                size = androidx.compose.ui.geometry.Size(80f, size.height)
                            )
                        }
                    }
            )
        }
    }
}
