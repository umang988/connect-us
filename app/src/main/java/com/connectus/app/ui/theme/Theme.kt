package com.connectus.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class ChatColors(
    val topBar: Color,
    val onTopBar: Color,
    val onTopBarSecondary: Color,
    val background: Color,
    val bubbleOut: Color,
    val bubbleIn: Color,
    val text: Color,
    val textSecondary: Color,
    val tickRead: Color,
    val accent: Color,
    val inputBg: Color,
    val systemBubble: Color,
    val onSystemBubble: Color,
    val quoteOut: Color,
    val quoteIn: Color,
    val missed: Color,
)

private val LightChat = ChatColors(
    topBar = Color(0xFF008069),
    onTopBar = Color.White,
    onTopBarSecondary = Color(0xDDFFFFFF),
    background = Color(0xFFEFEAE2),
    bubbleOut = Color(0xFFD9FDD3),
    bubbleIn = Color.White,
    text = Color(0xFF111B21),
    textSecondary = Color(0xFF667781),
    tickRead = Color(0xFF53BDEB),
    accent = Color(0xFF00A884),
    inputBg = Color.White,
    systemBubble = Color(0xFFFFF5C4),
    onSystemBubble = Color(0xFF54656F),
    quoteOut = Color(0xFFD1F4CC),
    quoteIn = Color(0xFFF5F6F6),
    missed = Color(0xFFEA0038),
)

private val DarkChat = ChatColors(
    topBar = Color(0xFF1F2C34),
    onTopBar = Color(0xFFE9EDEF),
    onTopBarSecondary = Color(0xFF8696A0),
    background = Color(0xFF0B141A),
    bubbleOut = Color(0xFF005C4B),
    bubbleIn = Color(0xFF1F2C34),
    text = Color(0xFFE9EDEF),
    textSecondary = Color(0xFF8696A0),
    tickRead = Color(0xFF53BDEB),
    accent = Color(0xFF00A884),
    inputBg = Color(0xFF1F2C34),
    systemBubble = Color(0xFF182229),
    onSystemBubble = Color(0xFFFFD279),
    quoteOut = Color(0xFF025144),
    quoteIn = Color(0xFF1D282F),
    missed = Color(0xFFF15C6D),
)

val LocalChatColors = staticCompositionLocalOf { LightChat }

@Composable
fun ConnectUsTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = Color(0xFF00A884),
            onPrimary = Color(0xFF0B141A),
            primaryContainer = Color(0xFF005C4B),
            onPrimaryContainer = Color(0xFFE9EDEF),
            secondary = Color(0xFF00A884),
            background = Color(0xFF111B21),
            onBackground = Color(0xFFE9EDEF),
            surface = Color(0xFF111B21),
            onSurface = Color(0xFFE9EDEF),
            surfaceVariant = Color(0xFF202C33),
            onSurfaceVariant = Color(0xFF8696A0),
            surfaceContainer = Color(0xFF1F2C34),
            surfaceContainerHigh = Color(0xFF233138),
            error = Color(0xFFF15C6D),
        )
    } else {
        lightColorScheme(
            primary = Color(0xFF008069),
            onPrimary = Color.White,
            primaryContainer = Color(0xFFD9FDD3),
            onPrimaryContainer = Color(0xFF111B21),
            secondary = Color(0xFF00A884),
            background = Color.White,
            onBackground = Color(0xFF111B21),
            surface = Color.White,
            onSurface = Color(0xFF111B21),
            surfaceVariant = Color(0xFFF0F2F5),
            onSurfaceVariant = Color(0xFF667781),
            surfaceContainer = Color.White,
            surfaceContainerHigh = Color.White,
            error = Color(0xFFEA0038),
        )
    }
    CompositionLocalProvider(LocalChatColors provides if (darkTheme) DarkChat else LightChat) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
