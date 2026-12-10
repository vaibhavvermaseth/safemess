package com.safemess.app.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = md_theme_light_primary,
    onPrimary = md_theme_light_onPrimary,
    primaryContainer = md_theme_light_primaryContainer,
    onPrimaryContainer = md_theme_light_onPrimaryContainer,
    secondary = md_theme_light_secondary,
    onSecondary = md_theme_light_onSecondary,
    secondaryContainer = md_theme_light_secondaryContainer,
    onSecondaryContainer = md_theme_light_onSecondaryContainer,
    tertiary = md_theme_light_tertiary,
    onTertiary = md_theme_light_onTertiary,
    tertiaryContainer = md_theme_light_tertiaryContainer,
    onTertiaryContainer = md_theme_light_onTertiaryContainer,
    error = md_theme_light_error,
    onError = md_theme_light_onError,
    errorContainer = md_theme_light_errorContainer,
    onErrorContainer = md_theme_light_onErrorContainer,
    background = md_theme_light_background,
    onBackground = md_theme_light_onBackground,
    surface = md_theme_light_surface,
    onSurface = md_theme_light_onSurface,
    surfaceVariant = md_theme_light_surfaceVariant,
    onSurfaceVariant = md_theme_light_onSurfaceVariant,
    outline = md_theme_light_outline,
    outlineVariant = md_theme_light_outlineVariant,
    surfaceContainerLowest = md_theme_light_surfaceContainerLowest,
    surfaceContainerLow = md_theme_light_surfaceContainerLow,
    surfaceContainer = md_theme_light_surfaceContainer,
    surfaceContainerHigh = md_theme_light_surfaceContainerHigh,
    surfaceContainerHighest = md_theme_light_surfaceContainerHighest
)

private val DarkColorScheme = darkColorScheme(
    primary = md_theme_dark_primary,
    onPrimary = md_theme_dark_onPrimary,
    primaryContainer = md_theme_dark_primaryContainer,
    onPrimaryContainer = md_theme_dark_onPrimaryContainer,
    secondary = md_theme_dark_secondary,
    onSecondary = md_theme_dark_onSecondary,
    secondaryContainer = md_theme_dark_secondaryContainer,
    onSecondaryContainer = md_theme_dark_onSecondaryContainer,
    tertiary = md_theme_dark_tertiary,
    onTertiary = md_theme_dark_onTertiary,
    tertiaryContainer = md_theme_dark_tertiaryContainer,
    onTertiaryContainer = md_theme_dark_onTertiaryContainer,
    error = md_theme_dark_error,
    onError = md_theme_dark_onError,
    errorContainer = md_theme_dark_errorContainer,
    onErrorContainer = md_theme_dark_onErrorContainer,
    background = md_theme_dark_background,
    onBackground = md_theme_dark_onBackground,
    surface = md_theme_dark_surface,
    onSurface = md_theme_dark_onSurface,
    surfaceVariant = md_theme_dark_surfaceVariant,
    onSurfaceVariant = md_theme_dark_onSurfaceVariant,
    outline = md_theme_dark_outline,
    outlineVariant = md_theme_dark_outlineVariant,
    surfaceContainerLowest = md_theme_dark_surfaceContainerLowest,
    surfaceContainerLow = md_theme_dark_surfaceContainerLow,
    surfaceContainer = md_theme_dark_surfaceContainer,
    surfaceContainerHigh = md_theme_dark_surfaceContainerHigh,
    surfaceContainerHighest = md_theme_dark_surfaceContainerHighest
)

@Immutable
data class MessengerColors(
    val isDark: Boolean,
    val chatCanvas: Color,
    val outgoingBubble: Color,
    val onOutgoingBubble: Color,
    val outgoingMeta: Color,
    val incomingBubble: Color,
    val onIncomingBubble: Color,
    val incomingMeta: Color,
    val readTick: Color,
    val onlineDot: Color,
    val onlineText: Color,
    val hairlineDivider: Color,
    val codeSpanBg: Color,
    val datePillBg: Color,
    val datePillText: Color
)

val LocalMessengerColors = compositionLocalOf {
    MessengerColors(
        isDark = false,
        chatCanvas = Color(0xFFEBF0F6),
        outgoingBubble = md_theme_light_primaryContainer,
        onOutgoingBubble = md_theme_light_onPrimaryContainer,
        outgoingMeta = Color(0xFF163D6B),
        incomingBubble = Color.White,
        onIncomingBubble = md_theme_light_onSurface,
        incomingMeta = md_theme_light_onSurfaceVariant,
        readTick = md_theme_light_primary,
        onlineDot = OnlineSignalGreenLight,
        onlineText = OnlineSignalTextLight,
        hairlineDivider = Color(0xFFE1E6EE),
        codeSpanBg = Color(0x14000000),
        datePillBg = Color(0x240F172A),
        datePillText = Color(0xFFFFFFFF)
    )
}

@Composable
fun SafeMessTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = true,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val messengerColors = if (darkTheme) {
        val canvas = lerp(colorScheme.surfaceContainerLowest, colorScheme.primary, 0.04f)
        val outgoing = lerp(colorScheme.primaryContainer, colorScheme.primary, 0.14f)
        val onOutgoing = colorScheme.onPrimaryContainer
        val incoming = colorScheme.surfaceContainerHigh
        MessengerColors(
            isDark = true,
            chatCanvas = canvas,
            outgoingBubble = outgoing,
            onOutgoingBubble = onOutgoing,
            outgoingMeta = lerp(onOutgoing, outgoing, 0.18f),
            incomingBubble = incoming,
            onIncomingBubble = colorScheme.onSurface,
            incomingMeta = colorScheme.onSurfaceVariant,
            readTick = colorScheme.primary,
            onlineDot = OnlineSignalGreenDark,
            onlineText = OnlineSignalTextDark,
            hairlineDivider = colorScheme.outlineVariant.copy(alpha = 0.5f),
            codeSpanBg = Color.White.copy(alpha = 0.10f),
            datePillBg = colorScheme.surfaceContainerHighest.copy(alpha = 0.85f),
            datePillText = colorScheme.onSurfaceVariant
        )
    } else {
        val canvas = lerp(colorScheme.surfaceContainer, colorScheme.primary, 0.04f)
        val outgoing = colorScheme.primaryContainer
        val onOutgoing = colorScheme.onPrimaryContainer
        val incoming = colorScheme.surfaceContainerLowest
        MessengerColors(
            isDark = false,
            chatCanvas = canvas,
            outgoingBubble = outgoing,
            onOutgoingBubble = onOutgoing,
            outgoingMeta = lerp(onOutgoing, outgoing, 0.18f),
            incomingBubble = incoming,
            onIncomingBubble = colorScheme.onSurface,
            incomingMeta = colorScheme.onSurfaceVariant,
            readTick = colorScheme.primary,
            onlineDot = OnlineSignalGreenLight,
            onlineText = OnlineSignalTextLight,
            hairlineDivider = colorScheme.outlineVariant.copy(alpha = 0.5f),
            codeSpanBg = Color.Black.copy(alpha = 0.07f),
            datePillBg = colorScheme.onSurface.copy(alpha = 0.12f),
            datePillText = colorScheme.onSurface
        )
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                val controller = WindowCompat.getInsetsController(window, view)
                controller.isAppearanceLightStatusBars = !darkTheme
                controller.isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }

    CompositionLocalProvider(LocalMessengerColors provides messengerColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = SafeMessTypography,
            content = content
        )
    }
}
