package com.dvlvnt.iz.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.dvlvnt.iz.R

/** Şeker dükkânı paleti: leylak zemin, mürdüm mürekkep, sakız pembesi. */
object C {
    val Bg = Color(0xFFF5EFFF)
    val Bg2 = Color(0xFFEDE3FF)
    val Ink = Color(0xFF3A2346)
    val Soft = Color(0xFF85739A)
    val Line = Color(0xFFE6DAF6)
    val Card = Color.White
    val Gum = Color(0xFFFF6FA3)
    val GumD = Color(0xFFD94E84)
    val GumL = Color(0xFFFFE1EC)
    val Mint = Color(0xFF2FC49A)
    val MintD = Color(0xFF1E9A78)
    val MintL = Color(0xFFD8F7EC)
    val Sun = Color(0xFFFFC145)
    val SunD = Color(0xFFDB9A1C)
    val SunL = Color(0xFFFFF1CF)
    val Tomato = Color(0xFFFF5A5F)
    val TomatoD = Color(0xFFD23C44)
    val TomatoL = Color(0xFFFFE0E1)
    val Grape = Color(0xFF8E6BF0)
    val GrapeD = Color(0xFF6C4BD0)
}

/** Fasulye renkleri: kişi kendi rengini seçer. */
val Beans = listOf(
    Color(0xFFFF6FA3), Color(0xFF2FC49A), Color(0xFF5AA9FF), Color(0xFFFFB238), Color(0xFF9B7BFF),
)
val BeanNames = listOf("Sakız", "Nane", "Gökyüzü", "Bal", "Lavanta")

fun bean(i: Int) = Beans[i.coerceIn(0, Beans.size - 1)]

val Baloo = FontFamily(
    Font(R.font.baloo_600, FontWeight.SemiBold),
    Font(R.font.baloo_700, FontWeight.Bold),
    Font(R.font.baloo_800, FontWeight.ExtraBold),
)
val Nunito = FontFamily(
    Font(R.font.nunito_500, FontWeight.Medium),
    Font(R.font.nunito_600, FontWeight.SemiBold),
    Font(R.font.nunito_700, FontWeight.Bold),
    Font(R.font.nunito_800, FontWeight.ExtraBold),
)

object T {
    val hero = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 44.sp, color = C.Ink)
    val h1 = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, lineHeight = 34.sp, color = C.Ink)
    val h2 = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.Bold, fontSize = 23.sp, lineHeight = 27.sp, color = C.Ink)
    val h3 = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 22.sp, color = C.Ink)
    val body = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Medium, fontSize = 16.sp, lineHeight = 23.sp, color = C.Ink)
    val bodyB = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 16.sp, lineHeight = 22.sp, color = C.Ink)
    val small = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp, color = C.Soft)
    val tiny = TextStyle(fontFamily = Nunito, fontWeight = FontWeight.Bold, fontSize = 12.sp, lineHeight = 15.sp, color = C.Soft)
    val button = TextStyle(fontFamily = Baloo, fontWeight = FontWeight.Bold, fontSize = 18.sp, lineHeight = 20.sp)
}

@Composable
fun IzTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = C.Gum, onPrimary = Color.White, secondary = C.Mint, background = C.Bg, surface = C.Card,
            onSurface = C.Ink, onBackground = C.Ink, surfaceContainerLow = C.Card, surfaceContainer = C.Card,
            surfaceContainerHigh = C.Card, outline = C.Line,
        ),
        typography = Typography(
            bodyLarge = T.body, bodyMedium = T.body, labelLarge = T.button,
            titleLarge = T.h2, headlineSmall = T.h2,
        ),
        content = content,
    )
}
