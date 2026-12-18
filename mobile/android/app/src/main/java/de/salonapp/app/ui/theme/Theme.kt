package de.salonapp.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.salonapp.app.R

// Markenfarben der Website (termin.php / admin-dashboard.php :root)
object SaColors {
    val Black = Color(0xFF282828)
    val Surface = Color(0xFF323232)
    val SurfaceHigh = Color(0xFF3A3A3A)
    val Blue = Color(0xFF2F519F)
    val BlueLight = Color(0xFF3D6BC7)
    val BlueGlow = Color(0xFF5B85E0)
    val Red = Color(0xFFC41E3A)
    val Green = Color(0xFF3FAE6A)
    val Amber = Color(0xFFE0A020)
    val White = Color(0xFFFFFFFF)
    val Muted = Color(0xB3FFFFFF)
    val Outline = Color(0x4D2F519F)
    val BrandGradient = Brush.linearGradient(listOf(Blue, BlueLight))
}

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

val Montserrat = FontFamily(
    variable(R.font.montserrat, 400), variable(R.font.montserrat, 500),
    variable(R.font.montserrat, 600), variable(R.font.montserrat, 700),
)
val Playfair = FontFamily(variable(R.font.playfair_display, 700), variable(R.font.playfair_display, 900))

private val base = Typography()
private val SaTypography = Typography(
    displaySmall = base.displaySmall.copy(fontFamily = Playfair, fontWeight = FontWeight(900)),
    headlineLarge = base.headlineLarge.copy(fontFamily = Playfair, fontWeight = FontWeight(900)),
    headlineMedium = base.headlineMedium.copy(fontFamily = Playfair, fontWeight = FontWeight(900)),
    headlineSmall = base.headlineSmall.copy(fontFamily = Playfair, fontWeight = FontWeight(700)),
    titleLarge = base.titleLarge.copy(fontFamily = Playfair, fontWeight = FontWeight(700)),
    titleMedium = base.titleMedium.copy(fontFamily = Montserrat, fontWeight = FontWeight.SemiBold),
    titleSmall = base.titleSmall.copy(fontFamily = Montserrat, fontWeight = FontWeight.SemiBold),
    bodyLarge = base.bodyLarge.copy(fontFamily = Montserrat),
    bodyMedium = base.bodyMedium.copy(fontFamily = Montserrat),
    bodySmall = base.bodySmall.copy(fontFamily = Montserrat),
    labelLarge = base.labelLarge.copy(fontFamily = Montserrat, fontWeight = FontWeight.SemiBold, letterSpacing = 0.5.sp),
    labelMedium = base.labelMedium.copy(fontFamily = Montserrat),
    labelSmall = base.labelSmall.copy(fontFamily = Montserrat),
)

private val SaScheme = darkColorScheme(
    primary = SaColors.Blue,
    onPrimary = SaColors.White,
    primaryContainer = SaColors.Blue,
    onPrimaryContainer = SaColors.White,
    secondary = SaColors.BlueGlow,
    onSecondary = SaColors.White,
    secondaryContainer = Color(0xFF2A3A63),
    onSecondaryContainer = SaColors.White,
    tertiary = SaColors.Red,
    background = SaColors.Black,
    onBackground = SaColors.White,
    surface = SaColors.Black,
    onSurface = SaColors.White,
    surfaceVariant = SaColors.Surface,
    onSurfaceVariant = SaColors.Muted,
    surfaceContainer = SaColors.Surface,
    surfaceContainerHigh = SaColors.SurfaceHigh,
    surfaceContainerLow = Color(0xFF2E2E2E),
    error = Color(0xFFFF6B7F),
    onError = SaColors.White,
    outline = Color(0x802F519F),
    outlineVariant = Color(0x33FFFFFF),
)

@Composable
fun SalonTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SaScheme, typography = SaTypography, content = content)
}

val SectionLabel = TextStyle(fontFamily = Montserrat, fontWeight = FontWeight.SemiBold, fontSize = 12.sp, letterSpacing = 2.sp)
