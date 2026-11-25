package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class WmsSemanticColors(
    val inbound: Color,
    val inboundContainer: Color,
    val outbound: Color,
    val outboundContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val danger: Color,
    val dangerContainer: Color,
    val stocktake: Color,
    val stocktakeContainer: Color,
    val heroStart: Color,
    val heroEnd: Color
)

private val LightWmsSemanticColors = WmsSemanticColors(
    inbound = InboundGreenLight,
    inboundContainer = InboundGreenContainerLight,
    outbound = OutboundOrangeLight,
    outboundContainer = OutboundOrangeContainerLight,
    warning = WarningAmberLight,
    warningContainer = WarningAmberContainerLight,
    danger = DangerRedLight,
    dangerContainer = DangerRedContainerLight,
    stocktake = StocktakeIndigoLight,
    stocktakeContainer = StocktakeIndigoContainerLight,
    heroStart = Color(0xFF0A4741),
    heroEnd = Color(0xFF136F63)
)

private val DarkWmsSemanticColors = WmsSemanticColors(
    inbound = InboundGreenDark,
    inboundContainer = InboundGreenContainerDark,
    outbound = OutboundOrangeDark,
    outboundContainer = OutboundOrangeContainerDark,
    warning = WarningAmberDark,
    warningContainer = WarningAmberContainerDark,
    danger = DangerRedDark,
    dangerContainer = DangerRedContainerDark,
    stocktake = StocktakeIndigoDark,
    stocktakeContainer = StocktakeIndigoContainerDark,
    heroStart = Color(0xFF072E2A),
    heroEnd = Color(0xFF0E4D45)
)

val LocalWmsColors = staticCompositionLocalOf { LightWmsSemanticColors }

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimaryLight,
    onPrimary = OnEmeraldPrimaryLight,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = OnEmeraldContainerLight,
    secondary = AmberSecondaryLight,
    onSecondary = OnAmberSecondaryLight,
    secondaryContainer = AmberContainerLight,
    onSecondaryContainer = OnAmberContainerLight,
    tertiary = IndigoTertiaryLight,
    onTertiary = OnIndigoTertiaryLight,
    tertiaryContainer = IndigoContainerLight,
    onTertiaryContainer = OnIndigoContainerLight,
    background = BackgroundLight,
    onBackground = OnSurfaceLight,
    surface = SurfaceLight,
    onSurface = OnSurfaceLight,
    surfaceVariant = SurfaceVariantLight,
    onSurfaceVariant = OnSurfaceVariantLight,
    outline = OutlineLight,
    outlineVariant = OutlineVariantLight,
    error = DangerRedLight,
    errorContainer = DangerRedContainerLight
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldPrimaryDark,
    onPrimary = OnEmeraldPrimaryDark,
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = OnEmeraldContainerDark,
    secondary = AmberSecondaryDark,
    onSecondary = OnAmberSecondaryDark,
    secondaryContainer = AmberContainerDark,
    onSecondaryContainer = OnAmberContainerDark,
    tertiary = IndigoTertiaryDark,
    onTertiary = OnIndigoTertiaryDark,
    tertiaryContainer = IndigoContainerDark,
    onTertiaryContainer = OnIndigoContainerDark,
    background = BackgroundDark,
    onBackground = OnSurfaceDark,
    surface = SurfaceDark,
    onSurface = OnSurfaceDark,
    surfaceVariant = SurfaceVariantDark,
    onSurfaceVariant = OnSurfaceVariantDark,
    outline = OutlineDark,
    outlineVariant = OutlineVariantDark,
    error = DangerRedDark,
    errorContainer = DangerRedContainerDark
)

val WmsShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SupermarketWmsTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkWmsSemanticColors else LightWmsSemanticColors

    CompositionLocalProvider(LocalWmsColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = WmsTypography,
            shapes = WmsShapes,
            content = content
        )
    }
}
