package de.dailydose.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private val light = lightColorScheme(
    primary = Color(0xFF15684F), onPrimary = Color.White,
    primaryContainer = Color(0xFFD9EEDD), onPrimaryContainer = Color(0xFF14392C),
    secondary = Color(0xFF4A6358), secondaryContainer = Color(0xFFE0EBE0),
    onSecondaryContainer = Color(0xFF263A2F),
    tertiary = Color(0xFF865008), tertiaryContainer = Color(0xFFFFE6C2),
    onTertiaryContainer = Color(0xFF4C2B04),
    background = Color(0xFFF8F8EF), onBackground = Color(0xFF16241D),
    surface = Color(0xFFFCFCF6), onSurface = Color(0xFF16241D),
    surfaceContainer = Color(0xFFECEEE3), surfaceContainerLow = Color(0xFFF2F3E9),
    surfaceContainerHigh = Color(0xFFE6EADE), surfaceVariant = Color(0xFFE1E8DD),
    onSurfaceVariant = Color(0xFF485A50), outline = Color(0xFF6B7A70),
    outlineVariant = Color(0xFFD0D9CF)
)
private val dark = darkColorScheme(
    primary = Color(0xFF9ADDBC), onPrimary = Color(0xFF123829),
    primaryContainer = Color(0xFF214736), onPrimaryContainer = Color(0xFFD5F5E2),
    secondary = Color(0xFFBBCFC0), secondaryContainer = Color(0xFF293D33),
    onSecondaryContainer = Color(0xFFDBEDE0),
    tertiary = Color(0xFFF9BD72), tertiaryContainer = Color(0xFF54370F),
    onTertiaryContainer = Color(0xFFFFE5C2),
    background = Color(0xFF101A16), onBackground = Color(0xFFECF2E9),
    surface = Color(0xFF17221D), onSurface = Color(0xFFECF2E9),
    surfaceContainer = Color(0xFF223028), surfaceContainerLow = Color(0xFF1B2820),
    surfaceContainerHigh = Color(0xFF29392F), surfaceVariant = Color(0xFF324439),
    onSurfaceVariant = Color(0xFFBBCAC0), outline = Color(0xFF95A69B),
    outlineVariant = Color(0xFF3D4D44)
)

private val typography = Typography(
    displaySmall = TextStyle(fontFamily = FontFamily.Serif, fontSize = 39.sp, lineHeight = 44.sp,
        fontWeight = FontWeight.Normal, letterSpacing = (-1.3).sp),
    headlineMedium = TextStyle(fontFamily = FontFamily.Serif, fontSize = 32.sp, lineHeight = 37.sp,
        letterSpacing = (-0.7).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 22.sp, lineHeight = 27.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 21.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp)
)

@Composable
fun DailyDoseTheme(darkMode: Boolean, content: @Composable () -> Unit) =
    MaterialTheme(colorScheme = if (darkMode) dark else light, typography = typography, content = content)

val Hero = Color(0xFF143B31)
val HeroInk = Color(0xFFF8FAED)
val HeroAccent = Color(0xFFDDF2AE)
val HeroMuted = Color(0xFFC2D6CC)

@Composable
fun prepColors(index: Int): Pair<Color, Color> = when (index) {
    1 -> MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    2 -> Color(0xFFDFE5F8) to Color(0xFF344B81)
    3 -> Color(0xFFF0DAED) to Color(0xFF714068)
    else -> MaterialTheme.colorScheme.primaryContainer to MaterialTheme.colorScheme.onPrimaryContainer
}
