package com.shululutechhub.netgrid.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

// NetGrid Dark Surfaces
val NgBackground = Color(0xFF111318)
val NgSurface = Color(0xFF191D26)
val NgElevated = Color(0xFF202633)
val NgBorder = Color(0xFF2A3140)

// Text Colors
val NgTextPrimary = Color(0xFFF4F6FA)
val NgTextSecondary = Color(0xFFA7AFBC)
val NgTextMuted = Color(0xFF778191)

// Official 5-Color Network Quality Palette
val NgQualityExcellent = Color(0xFF3B82F6) // Blue
val NgQualityGood = Color(0xFF4ADE80)      // Light Green
val NgQualityFair = Color(0xFFFACC15)      // Yellow
val NgQualityWeak = Color(0xFFFB923C)      // Orange
val NgQualityPoor = Color(0xFFEF4444)      // Red (Poor / Blocked)

private val NetGridDarkScheme = darkColorScheme(
    primary = NgQualityExcellent,
    onPrimary = Color.White,
    secondary = NgQualityGood,
    onSecondary = Color.Black,
    tertiary = NgQualityFair,
    background = NgBackground,
    onBackground = NgTextPrimary,
    surface = NgSurface,
    onSurface = NgTextPrimary,
    surfaceVariant = NgElevated,
    onSurfaceVariant = NgTextSecondary,
    outline = NgBorder,
    error = NgQualityPoor,
    onError = Color.White
)

private val NetGridTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 22.sp,
        color = NgTextPrimary
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 16.sp,
        color = NgTextPrimary
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        color = NgTextPrimary
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        color = NgTextSecondary
    )
)

@Composable
fun NetGridTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NetGridDarkScheme,
        typography = NetGridTypography,
        content = content
    )
}
