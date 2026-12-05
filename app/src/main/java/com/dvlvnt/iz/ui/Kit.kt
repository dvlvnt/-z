package com.dvlvnt.iz.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/** Saniye cinsinden akan zaman; animasyonlu çizimler için. */
@Composable
fun clock(): Float {
    val t by produceState(0f) {
        var start = -1L
        while (true) {
            androidx.compose.runtime.withFrameNanos { n ->
                if (start < 0) start = n
                value = (n - start) / 1_000_000_000f
            }
        }
    }
    return t
}

@Composable
fun Bean(color: Color, size: Dp, modifier: Modifier = Modifier, mood: Int = BeanArt.HAPPY, hop: Boolean = false) {
    val t = clock()
    Canvas(modifier.size(size)) {
        val rad = this.size.minDimension * 0.36f
        val jump = if (hop) (kotlin.math.abs(sin(t * 3.2f)) * rad * 0.22f) else 0f
        val squash = if (hop) ((1f - kotlin.math.abs(sin(t * 3.2f))).let { if (it > 0.85f) (it - 0.85f) * 0.6f else 0f }) else 0f
        drawIntoCanvas {
            BeanArt.draw(it.nativeCanvas, center.x, center.y + rad * 0.1f - jump, rad, color.toArgb(), t, mood, squash = squash)
        }
    }
}

/** Uyuyan fasulyenin üstünde süzülen z harfleri. */
@Composable
fun Zzz(modifier: Modifier = Modifier, color: Color = C.Soft) {
    val t = clock()
    Box(modifier.size(60.dp)) {
        for (i in 0..2) {
            val ph = ((t * 0.5f + i / 3f) % 1f)
            Text(
                "z", style = T.h3.copy(color = color.copy(alpha = 1f - ph)),
                modifier = Modifier.offset(x = (8 + i * 10 + ph * 10).dp, y = (40 - ph * 40).dp).scale(0.7f + ph * 0.6f),
            )
        }
    }
}

/**
 * Şeker düğme: altında koyu bir taban, basınca içine gömülür.
 */
@Composable
fun Candy(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    color: Color = C.Gum,
    dark: Color = C.GumD,
    textColor: Color = Color.White,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    height: Dp = 56.dp,
    style: TextStyle = T.button,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val depth = 5.dp
    val push by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.5f, stiffness = 900f), label = "push")
    val haptic = LocalHapticFeedback.current
    val face = if (enabled) color else C.Line
    val base = if (enabled) dark else Color(0xFFD5C7E8)
    Box(
        modifier
            .defaultMinSize(minHeight = height + depth)
            .clickable(src, null, enabled = enabled, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick()
            },
        propagateMinConstraints = true,
    ) {
        Box(
            Modifier.matchParentSize().padding(top = depth)
                .background(base, RoundedCornerShape(height / 2)),
        )
        Row(
            Modifier
                .padding(bottom = depth)
                .graphicsLayer { translationY = push * depth.toPx() }
                .defaultMinSize(minHeight = height)
                .background(face, RoundedCornerShape(height / 2))
                .padding(horizontal = 22.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) {
                Icon(icon, null, tint = if (enabled) textColor else C.Soft, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(text, style = style.copy(color = if (enabled) textColor else C.Soft), textAlign = TextAlign.Center)
        }
    }
}

/** Yuvarlak çıkartma düğme (harita üstünde). */
@Composable
fun RoundSticker(
    icon: ImageVector,
    desc: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    size: Dp = 52.dp,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val s by animateFloatAsState(if (pressed) 0.9f else 1f, spring(dampingRatio = 0.45f, stiffness = 700f), label = "s")
    Box(
        modifier
            .size(size)
            .scale(s)
            .drawBehind {
                drawCircle(C.Ink.copy(alpha = 0.16f), radius = this.size.minDimension / 2, center = Offset(center.x, center.y + 4.dp.toPx()))
            }
            .clip(CircleShape)
            .background(Color.White)
            .padding(3.dp)
            .clip(CircleShape)
            .background(if (active) C.Gum else Color.White)
            .clickable(src, null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, desc, tint = if (active) Color.White else C.Ink, modifier = Modifier.size(24.dp))
    }
}

/** Beyaz kenarlı, altı yumuşak gölgeli kart. */
fun Modifier.sticker(color: Color = C.Card, radius: Dp = 28.dp, lift: Dp = 5.dp): Modifier = this
    .drawBehind {
        drawRoundRect(
            C.Ink.copy(alpha = 0.13f), topLeft = Offset(0f, lift.toPx()), size = size,
            cornerRadius = CornerRadius(radius.toPx()),
        )
    }
    .clip(RoundedCornerShape(radius))
    .background(Color.White)
    .padding(3.dp)
    .clip(RoundedCornerShape(radius - 3.dp))
    .background(color)

@Composable
fun Pill(text: String, bg: Color, fg: Color, modifier: Modifier = Modifier, dot: Color? = null, icon: ImageVector? = null) {
    Row(
        modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (dot != null) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(6.dp))
        }
        if (icon != null) {
            Icon(icon, null, tint = fg, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(5.dp))
        }
        Text(text, style = T.tiny.copy(color = fg))
    }
}

/** Kalpler patlar: eşleşme anı için. */
@Composable
fun HeartBurst(modifier: Modifier = Modifier, key: Any) {
    val prog = remember(key) { Animatable(0f) }
    val seeds = remember(key) { List(18) { Triple(Random.nextFloat() * 2 * PI.toFloat(), 0.55f + Random.nextFloat() * 0.6f, Random.nextInt(3)) } }
    LaunchedEffect(key) { prog.snapTo(0f); prog.animateTo(1f, tween(1500)) }
    val paint = remember { android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG) }
    Canvas(modifier.fillMaxSize()) {
        val v = prog.value
        if (v <= 0f || v >= 1f) return@Canvas
        val cols = listOf(C.Gum, C.Sun, C.Mint)
        drawIntoCanvas { cv ->
            seeds.forEach { (a, sp, ci) ->
                val d = size.minDimension * 0.45f * sp * (1f - (1f - v) * (1f - v))
                val x = center.x + cos(a) * d
                val y = center.y + sin(a) * d - v * 40f
                paint.color = cols[ci].copy(alpha = (1f - v)).toArgb()
                BeanArt.heart(cv.nativeCanvas, x, y, 10.dp.toPx() * (1f - v * 0.4f), paint)
            }
        }
    }
}

@Composable
fun Dots(color: Color = C.Soft) {
    var on by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(380); on = (on + 1) % 4 } }
    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        repeat(3) { i ->
            Box(Modifier.size(8.dp).clip(CircleShape).background(color.copy(alpha = if (i < on) 1f else 0.25f)))
        }
    }
}

@Composable
fun Screen(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier.fillMaxSize().background(C.Bg).drawBehind {
            // arka planda yumuşak ayak izleri
            val pp = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = C.Bg2.toArgb() }
            drawIntoCanvas { cv ->
                val n = cv.nativeCanvas
                val step = 46.dp.toPx()
                var i = 0
                var y = size.height * 0.92f
                var x = size.width * 0.08f
                while (y > size.height * 0.55f && i < 12) {
                    val side = if (i % 2 == 0) -1 else 1
                    n.save()
                    n.translate(x + side * 9.dp.toPx(), y)
                    n.rotate(28f)
                    n.drawOval(-6.dp.toPx(), -9.dp.toPx(), 6.dp.toPx(), 9.dp.toPx(), pp)
                    n.drawCircle(0f, -14.dp.toPx(), 3.5f.dp.toPx(), pp)
                    n.restore()
                    x += step * 0.5f; y -= step * 0.85f; i++
                }
            }
        },
    ) { content() }
}

@Composable
fun Gap(h: Dp) = Spacer(Modifier.height(h))

@Composable
fun Field(label: String, content: @Composable () -> Unit) {
    Column {
        Text(label, style = T.small.copy(color = C.Ink))
        Gap(8.dp)
        content()
    }
}

fun Modifier.ring(color: Color, w: Dp = 3.dp) = this.border(w, color, CircleShape)
