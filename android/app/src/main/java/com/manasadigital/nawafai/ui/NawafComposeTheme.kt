package com.manasadigital.nawafai.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.manasadigital.nawafai.R

object ManasaColors {
    val Red = Color(0xFFE31E24)
    val RedDark = Color(0xFFB9171C)
    val Ink = Color(0xFF111111)
    val White = Color(0xFFFFFFFF)
    val SoftPink = Color(0xFFFDECEC)
    // Darkened for WCAG AA >= 4.5:1 contrast on both White and SoftPink (#FDECEC) surfaces
    val Muted = Color(0xFF4B5563)
    val Hairline = Color(0x1A111111)
}

val CairoFont = FontFamily(Font(R.font.cairo_bold, FontWeight.Bold))
val AlmaraiFont = FontFamily(
    Font(R.font.almarai_regular, FontWeight.Normal),
    Font(R.font.almarai_bold, FontWeight.Bold),
)

private val NawafColorScheme = lightColorScheme(
    primary = ManasaColors.Red,
    onPrimary = ManasaColors.White,
    secondary = ManasaColors.Ink,
    onSecondary = ManasaColors.White,
    background = ManasaColors.White,
    onBackground = ManasaColors.Ink,
    surface = ManasaColors.White,
    onSurface = ManasaColors.Ink,
    surfaceVariant = ManasaColors.SoftPink,
    onSurfaceVariant = ManasaColors.Muted,
    outline = ManasaColors.Hairline,
)

private val NawafTypography = Typography(
    displaySmall = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 42.sp, color = ManasaColors.Ink),
    headlineSmall = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 24.sp, lineHeight = 32.sp, color = ManasaColors.Ink),
    titleMedium = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 17.sp, lineHeight = 24.sp, color = ManasaColors.Ink),
    bodyLarge = TextStyle(fontFamily = AlmaraiFont, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp, color = ManasaColors.Ink),
    bodyMedium = TextStyle(fontFamily = AlmaraiFont, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp, color = ManasaColors.Muted),
    labelLarge = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = ManasaColors.White),
    labelSmall = TextStyle(fontFamily = CairoFont, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = ManasaColors.Muted),
)

@Composable
fun NawafComposeTheme(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        MaterialTheme(
            colorScheme = NawafColorScheme,
            typography = NawafTypography,
            content = content,
        )
    }
}

/** Brand-new crisp geometric noaf.ai emblem (Manasa Red tile + white N + soft pink spark). */
@Composable
fun NoafBrandMark(size: Dp = 64.dp, modifier: Modifier = Modifier) {
    Canvas(modifier = modifier.size(size)) {
        val s = this.size.minDimension
        val r = s * 0.24f
        drawRoundRect(
            color = ManasaColors.Red,
            topLeft = Offset.Zero,
            size = Size(s, s),
            cornerRadius = CornerRadius(r, r),
        )
        val nPath = Path().apply {
            moveTo(s * 0.27f, s * 0.74f)
            lineTo(s * 0.27f, s * 0.26f)
            lineTo(s * 0.39f, s * 0.26f)
            lineTo(s * 0.61f, s * 0.58f)
            lineTo(s * 0.61f, s * 0.26f)
            lineTo(s * 0.73f, s * 0.26f)
            lineTo(s * 0.73f, s * 0.74f)
            lineTo(s * 0.61f, s * 0.74f)
            lineTo(s * 0.39f, s * 0.42f)
            lineTo(s * 0.39f, s * 0.74f)
            close()
        }
        drawPath(nPath, color = ManasaColors.White)

        val spark = Path().apply {
            moveTo(s * 0.80f, s * 0.14f)
            lineTo(s * 0.825f, s * 0.20f)
            lineTo(s * 0.885f, s * 0.225f)
            lineTo(s * 0.825f, s * 0.25f)
            lineTo(s * 0.80f, s * 0.31f)
            lineTo(s * 0.775f, s * 0.25f)
            lineTo(s * 0.715f, s * 0.225f)
            lineTo(s * 0.775f, s * 0.20f)
            close()
        }
        drawPath(spark, color = ManasaColors.SoftPink)
    }
}
