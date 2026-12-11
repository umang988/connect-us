package com.connectus.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The color palettes people can pick in Settings. [Glow] is the default. */
enum class Palette(val id: String, val label: String) {
    Glow("glow", "Citrus glow"),
    Citrus("citrus", "Midnight citrus"),
    Rose("rose", "Rose"),
    Iris("iris", "Iris"),
    Terracotta("terracotta", "Terracotta"),
    Plum("plum", "Plum + peach"),
    Navy("navy", "Navy + marigold");

    companion object {
        val Default = Glow
        fun of(id: String?): Palette = entries.firstOrNull { it.id == id } ?: Default
    }
}

/** Light or dark, picked in Settings. [System], the default, follows the phone's setting. */
enum class ThemeMode(val id: String, val label: String) {
    System("system", "System"),
    Light("light", "Light"),
    Dark("dark", "Dark");

    fun isDark(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }

    companion object {
        val Default = System
        fun of(id: String?): ThemeMode = entries.firstOrNull { it.id == id } ?: Default
    }
}

/**
 * A soft light painted over the page (Citrus glow). [x] and [y] place its center as a
 * fraction of the page; [radius] is a fraction of the page width.
 */
@Immutable
data class Ambient(val color: Color, val x: Float, val y: Float, val radius: Float)

/**
 * How a surface sits above the page: a soft shadow (or a colored glow) [y] below it,
 * blurred by [blur], plus an optional 1 dp [highlight] along its top edge.
 */
@Immutable
data class Lift(val color: Color, val blur: Dp, val y: Dp, val highlight: Color = Color.Transparent)

@Immutable
data class ChatColors(
    val palette: Palette,
    val isDark: Boolean,
    /** Floating top bar, raised cards and glows. Only Citrus glow has depth; the others are flat. */
    val depth: Boolean,

    val primary: Color,
    val onPrimary: Color,
    /** Avatar without a photo, icon tiles. */
    val container: Brush,
    val containerSolid: Color,
    val onContainer: Color,

    /** Page color, with [ambient] lights painted over it. */
    val wall: Color,
    val ambient: List<Ambient>,
    /** Faint love doodles drawn over the chat wallpaper. */
    val doodle: Color,

    /** Menus, dialogs and sheets. */
    val surface: Color,
    val alt: Color,
    val line: Color,
    /** Top bar, message box, banners and settings groups. */
    val card: Brush,
    val cardBorder: Brush?,

    val text: Color,
    val textSecondary: Color,
    /** Day, call and encryption notices. */
    val chip: Color,
    val onChip: Color,

    /** Send, mic, the photo badge and main buttons. */
    val accent: Brush,
    val onAccent: Color,

    val bubbleIn: Brush,
    val bubbleOut: Brush,
    val onBubbleOut: Color,
    /** Time and secondary text on my bubbles. */
    val metaOut: Color,
    /** Quote box inside their bubbles. */
    val quoteIn: Color,
    /** Read ticks and the voice-note bar on my bubbles. */
    val tick: Color,
    /** Voice-note play button on my bubbles. */
    val playBg: Color,
    val playFg: Color,

    val online: Color,
    val danger: Color,

    val bubbleInLift: Lift?,
    val bubbleOutLift: Lift?,
    /** Glow under pressable accent things: send, mic, main buttons. */
    val accentLift: Lift?,
    /** The floating top bar. */
    val barLift: Lift?,
    val cardLift: Lift?,
)

private fun doodleOn(wall: Color, text: Color, dark: Boolean) = lerp(wall, text, if (dark) 0.07f else 0.08f)

/**
 * A flat palette, in the same terms as the design canvas: anything left out falls back
 * the way the canvas does (their bubble is white or [alt], mine is [container], and so on).
 */
private fun flat(
    palette: Palette,
    dark: Boolean,
    primary: Long, onPrimary: Long, container: Long, onContainer: Long,
    wall: Long, surface: Long, alt: Long, text: Long, text2: Long,
    chip: Long, onChip: Long, line: Long, quote: Long,
    accent: Long? = null, onAccent: Long? = null,
    bubbleOut: Long? = null, onBubbleOut: Long? = null, metaOut: Long? = null,
): ChatColors {
    val accentColor = Color(accent ?: primary)
    val onAccentColor = Color(onAccent ?: onPrimary)
    val subtle = if (dark) null else Lift(Color(0x14000000), 2.dp, 1.dp)
    return ChatColors(
        palette = palette,
        isDark = dark,
        depth = false,
        primary = Color(primary),
        onPrimary = Color(onPrimary),
        container = SolidColor(Color(container)),
        containerSolid = Color(container),
        onContainer = Color(onContainer),
        wall = Color(wall),
        ambient = emptyList(),
        doodle = doodleOn(Color(wall), Color(text), dark),
        surface = Color(surface),
        alt = Color(alt),
        line = Color(line),
        card = SolidColor(Color(surface)),
        cardBorder = SolidColor(Color(line)),
        text = Color(text),
        textSecondary = Color(text2),
        chip = Color(chip),
        onChip = Color(onChip),
        accent = SolidColor(accentColor),
        onAccent = onAccentColor,
        bubbleIn = SolidColor(if (dark) Color(alt) else Color.White),
        bubbleOut = SolidColor(Color(bubbleOut ?: container)),
        onBubbleOut = Color(onBubbleOut ?: text),
        metaOut = Color(metaOut ?: text2),
        quoteIn = Color(quote),
        tick = accentColor,
        playBg = accentColor,
        playFg = onAccentColor,
        online = Color(if (dark) 0xFF4ADE80 else 0xFF1E9E5A),
        danger = Color(if (dark) 0xFFF2B8B5 else 0xFFB3261E),
        bubbleInLift = subtle,
        bubbleOutLift = subtle,
        accentLift = null,
        barLift = null,
        cardLift = null,
    )
}

// ---- Rose, Iris, Terracotta: one color ----

private val RoseLight = flat(
    Palette.Rose, false,
    primary = 0xFFC2255C, onPrimary = 0xFFFFFFFF, container = 0xFFFFE1EA, onContainer = 0xFF5A0F2C,
    wall = 0xFFFBF6F7, surface = 0xFFFFFFFF, alt = 0xFFF4EDEF, text = 0xFF1F1A1C, text2 = 0xFF6B5F63,
    chip = 0xFFEFE6E9, onChip = 0xFF5E5256, line = 0xFFEADDE1, quote = 0xFFF4EDEF,
)
private val RoseDark = flat(
    Palette.Rose, true,
    primary = 0xFFF58AB0, onPrimary = 0xFF3E0A1E, container = 0xFF5C1A35, onContainer = 0xFFFFE1EA,
    wall = 0xFF141013, surface = 0xFF1E191C, alt = 0xFF2A2327, text = 0xFFF2EBEE, text2 = 0xFFA8999F,
    chip = 0xFF2A2327, onChip = 0xFFC9BCC1, line = 0xFF3A3034, quote = 0xFF352C31, metaOut = 0xFFE8C3D1,
)
private val IrisLight = flat(
    Palette.Iris, false,
    primary = 0xFF5440D8, onPrimary = 0xFFFFFFFF, container = 0xFFE7E3FF, onContainer = 0xFF1F1660,
    wall = 0xFFF6F6FB, surface = 0xFFFFFFFF, alt = 0xFFEFEEF6, text = 0xFF1B1A22, text2 = 0xFF62606F,
    chip = 0xFFECEBF3, onChip = 0xFF55536A, line = 0xFFE2E0EC, quote = 0xFFEFEEF6,
)
private val IrisDark = flat(
    Palette.Iris, true,
    primary = 0xFFA99CFF, onPrimary = 0xFF1C1259, container = 0xFF3A2F86, onContainer = 0xFFE7E3FF,
    wall = 0xFF111117, surface = 0xFF1B1B22, alt = 0xFF26252F, text = 0xFFEDECF3, text2 = 0xFF9E9CAD,
    chip = 0xFF26252F, onChip = 0xFFBDBBCB, line = 0xFF33323D, quote = 0xFF302F3A, metaOut = 0xFFCFC8F5,
)
private val TerracottaLight = flat(
    Palette.Terracotta, false,
    primary = 0xFFB33D1B, onPrimary = 0xFFFFFFFF, container = 0xFFFFE4D9, onContainer = 0xFF4A1606,
    wall = 0xFFFBF7F4, surface = 0xFFFFFFFF, alt = 0xFFF4EEEA, text = 0xFF1F1B19, text2 = 0xFF6A605B,
    chip = 0xFFEFE8E3, onChip = 0xFF5D534E, line = 0xFFEADFD8, quote = 0xFFF4EEEA,
)
private val TerracottaDark = flat(
    Palette.Terracotta, true,
    primary = 0xFFFF9A76, onPrimary = 0xFF3F1203, container = 0xFF5E2412, onContainer = 0xFFFFE4D9,
    wall = 0xFF14110F, surface = 0xFF1E1A18, alt = 0xFF2A2421, text = 0xFFF3EDEA, text2 = 0xFFA89D97,
    chip = 0xFF2A2421, onChip = 0xFFC8BDB7, line = 0xFF3A322E, quote = 0xFF352E2B, metaOut = 0xFFEBC8B9,
)

// ---- Plum + peach, Navy + marigold: primary plus one accent ----

private val PlumLight = flat(
    Palette.Plum, false,
    primary = 0xFF4B2A75, onPrimary = 0xFFFFFFFF, container = 0xFFEDE5F6, onContainer = 0xFF2A1445,
    wall = 0xFFF8F6FA, surface = 0xFFFFFFFF, alt = 0xFFF1EDF5, text = 0xFF1D1A21, text2 = 0xFF645E6C,
    chip = 0xFFECE8F0, onChip = 0xFF57515F, line = 0xFFE4DEEA, quote = 0xFFF1EDF5,
    accent = 0xFFFF8F70, onAccent = 0xFF4B2A75, bubbleOut = 0xFF4B2A75, onBubbleOut = 0xFFFFFFFF, metaOut = 0xFFD9CCEA,
)
private val PlumDark = flat(
    Palette.Plum, true,
    primary = 0xFFCDB6F0, onPrimary = 0xFF2A1445, container = 0xFF3E2A5A, onContainer = 0xFFEDE3FA,
    wall = 0xFF130F17, surface = 0xFF1C1721, alt = 0xFF27202E, text = 0xFFF0ECF4, text2 = 0xFFA59CAE,
    chip = 0xFF27202E, onChip = 0xFFC6BDCF, line = 0xFF352D3D, quote = 0xFF322A3A,
    accent = 0xFFFF8F70, onAccent = 0xFF4B2A75, bubbleOut = 0xFF563283, onBubbleOut = 0xFFFFFFFF, metaOut = 0xFFDCCDF0,
)
private val NavyLight = flat(
    Palette.Navy, false,
    primary = 0xFF1F2E5A, onPrimary = 0xFFFFFFFF, container = 0xFFE3E8F6, onContainer = 0xFF121C3D,
    wall = 0xFFF6F7FA, surface = 0xFFFFFFFF, alt = 0xFFEEF0F5, text = 0xFF191B22, text2 = 0xFF5D6170,
    chip = 0xFFE9EBF1, onChip = 0xFF50545F, line = 0xFFE0E3EB, quote = 0xFFEEF0F5,
    accent = 0xFFF5A524, onAccent = 0xFF1F2E5A, bubbleOut = 0xFF1F2E5A, onBubbleOut = 0xFFFFFFFF, metaOut = 0xFFC5CCE0,
)
private val NavyDark = flat(
    Palette.Navy, true,
    primary = 0xFFA9B9F2, onPrimary = 0xFF10183A, container = 0xFF26355F, onContainer = 0xFFDCE3FF,
    wall = 0xFF0F121A, surface = 0xFF181C26, alt = 0xFF222736, text = 0xFFECEEF4, text2 = 0xFF9CA3B5,
    chip = 0xFF222736, onChip = 0xFFBEC4D2, line = 0xFF2C3242, quote = 0xFF2A3040,
    accent = 0xFFF5A524, onAccent = 0xFF1F2E5A, bubbleOut = 0xFF283B70, onBubbleOut = 0xFFFFFFFF, metaOut = 0xFFC9D2EE,
)

// ---- Midnight citrus: midnight blues, one tangerine-to-amber accent ----

private val Midnight = Color(0xFF161B36)
private val Tangerine = Brush.linearGradient(listOf(Color(0xFFFF8A3D), Color(0xFFFFC247)))
private val TangerineSoft = Brush.linearGradient(listOf(Color(0xFFFF9440), Color(0xFFFFBE4A)))

private val CitrusLight = flat(
    Palette.Citrus, false,
    primary = 0xFF2F3A80, onPrimary = 0xFFFFFFFF, container = 0xFFE4E7F7, onContainer = 0xFF161B36,
    wall = 0xFFF3F4FA, surface = 0xFFFFFFFF, alt = 0xFFECEEF6, text = 0xFF161B36, text2 = 0xFF5B6180,
    chip = 0xFFE6E8F2, onChip = 0xFF4E5474, line = 0xFFE0E3EE, quote = 0xFFECEEF6,
    onAccent = 0xFF161B36, onBubbleOut = 0xFF161B36, metaOut = 0xFF343A66,
).copy(
    accent = Tangerine,
    bubbleOut = TangerineSoft,
    tick = Midnight,
    playBg = Midnight,
    playFg = Color(0xFFFFB84D),
    online = Color(0xFF0E9C80),
    danger = Color(0xFFB8233A),
    bubbleInLift = Lift(Color(0x1A161B36), 14.dp, 4.dp),
    bubbleOutLift = null,
)
private val CitrusDark = flat(
    Palette.Citrus, true,
    primary = 0xFFFFB84D, onPrimary = 0xFF161B36, container = 0xFF2D3566, onContainer = 0xFFEEF0FF,
    wall = 0xFF161B36, surface = 0xFF1F2549, alt = 0xFF272E58, text = 0xFFEEF0FF, text2 = 0xFFA3AACF,
    chip = 0xFF232A52, onChip = 0xFFC3C8E6, line = 0xFF2E3563, quote = 0xFF323A6B,
    onAccent = 0xFF161B36, onBubbleOut = 0xFF161B36, metaOut = 0xFF343A66,
).copy(
    accent = Tangerine,
    bubbleOut = TangerineSoft,
    tick = Midnight,
    playBg = Midnight,
    playFg = Color(0xFFFFB84D),
    online = Color(0xFF2BD9B0),
    danger = Color(0xFFFF6B7D),
    bubbleInLift = Lift(Color(0x73040718), 18.dp, 6.dp),
)

// ---- Citrus glow: Midnight citrus with depth (floating bars, raised cards, glows) ----

private val GlowLight = CitrusLight.copy(
    palette = Palette.Glow,
    depth = true,
    container = Brush.linearGradient(listOf(Color(0xFFEEF0FB), Color(0xFFDDE2F5))),
    wall = Color(0xFFF1F2F9),
    ambient = listOf(
        Ambient(Color(0x242BD9B0), x = 1f, y = 0f, radius = 0.95f),
        Ambient(Color(0x1AFF8A3D), x = 0f, y = 1f, radius = 0.85f),
    ),
    doodle = doodleOn(Color(0xFFF1F2F9), Midnight, dark = false),
    chip = Color(0xBFFFFFFF),
    line = Color(0xFFE8EAF2),
    quoteIn = Color(0xFFEEF0F8),
    bubbleOut = Tangerine,
    card = SolidColor(Color.White),
    cardBorder = SolidColor(Color(0x0A161B36)),
    bubbleInLift = Lift(Color(0x14161B36), 20.dp, 8.dp),
    bubbleOutLift = Lift(Color(0x4DFF8A3D), 22.dp, 10.dp, highlight = Color(0x66FFFFFF)),
    accentLift = Lift(Color(0x66FF8A3D), 20.dp, 8.dp, highlight = Color(0x66FFFFFF)),
    barLift = Lift(Color(0x1A161B36), 26.dp, 10.dp),
    cardLift = Lift(Color(0x14161B36), 24.dp, 10.dp),
)
private val GlowDark = CitrusDark.copy(
    palette = Palette.Glow,
    depth = true,
    container = Brush.linearGradient(listOf(Color(0xFF39437F), Color(0xFF283063))),
    ambient = listOf(
        Ambient(Color(0x292BD9B0), x = 1f, y = 0f, radius = 0.95f),
        Ambient(Color(0x1FFF8A3D), x = 0f, y = 1f, radius = 0.85f),
    ),
    chip = Color(0xCC272E58),
    quoteIn = Color(0x730E1228),
    bubbleIn = Brush.verticalGradient(listOf(Color(0xFF2E3768), Color(0xFF232A52))),
    bubbleOut = Tangerine,
    card = Brush.verticalGradient(listOf(Color(0xFF283062), Color(0xFF1E2449))),
    cardBorder = SolidColor(Color(0x0FFFFFFF)),
    bubbleInLift = Lift(Color(0x73030616), 22.dp, 10.dp, highlight = Color(0x0FFFFFFF)),
    bubbleOutLift = Lift(Color(0x59FF8A3D), 24.dp, 10.dp, highlight = Color(0x59FFFFFF)),
    accentLift = Lift(Color(0x80FF8A3D), 22.dp, 8.dp, highlight = Color(0x59FFFFFF)),
    barLift = Lift(Color(0x8C030616), 28.dp, 12.dp, highlight = Color(0x12FFFFFF)),
    cardLift = Lift(Color(0x80030616), 28.dp, 12.dp, highlight = Color(0x0FFFFFFF)),
)

fun chatColors(palette: Palette, dark: Boolean): ChatColors = when (palette) {
    Palette.Glow -> if (dark) GlowDark else GlowLight
    Palette.Citrus -> if (dark) CitrusDark else CitrusLight
    Palette.Rose -> if (dark) RoseDark else RoseLight
    Palette.Iris -> if (dark) IrisDark else IrisLight
    Palette.Terracotta -> if (dark) TerracottaDark else TerracottaLight
    Palette.Plum -> if (dark) PlumDark else PlumLight
    Palette.Navy -> if (dark) NavyDark else NavyLight
}

val LocalChatColors = staticCompositionLocalOf { chatColors(Palette.Default, dark = false) }

/** Material colors for menus, dialogs, sheets, switches and text fields, from the same palette. */
private fun ChatColors.materialScheme() = if (isDark) {
    darkColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = containerSolid, onPrimaryContainer = onContainer,
        secondary = primary, onSecondary = onPrimary,
        secondaryContainer = containerSolid, onSecondaryContainer = onContainer,
        tertiary = primary, onTertiary = onPrimary,
        background = wall, onBackground = text,
        surface = surface, onSurface = text,
        surfaceVariant = alt, onSurfaceVariant = textSecondary,
        surfaceContainerLowest = wall, surfaceContainerLow = surface, surfaceContainer = surface,
        surfaceContainerHigh = surface, surfaceContainerHighest = alt,
        surfaceBright = alt, surfaceDim = wall,
        inverseSurface = text, inverseOnSurface = surface, inversePrimary = containerSolid,
        outline = textSecondary, outlineVariant = line,
        error = danger, onError = wall,
    )
} else {
    lightColorScheme(
        primary = primary, onPrimary = onPrimary,
        primaryContainer = containerSolid, onPrimaryContainer = onContainer,
        secondary = primary, onSecondary = onPrimary,
        secondaryContainer = containerSolid, onSecondaryContainer = onContainer,
        tertiary = primary, onTertiary = onPrimary,
        background = wall, onBackground = text,
        surface = surface, onSurface = text,
        surfaceVariant = alt, onSurfaceVariant = textSecondary,
        surfaceContainerLowest = surface, surfaceContainerLow = surface, surfaceContainer = surface,
        surfaceContainerHigh = surface, surfaceContainerHighest = alt,
        surfaceBright = surface, surfaceDim = alt,
        inverseSurface = text, inverseOnSurface = surface, inversePrimary = containerSolid,
        outline = textSecondary, outlineVariant = line,
        error = danger, onError = Color.White,
    )
}

@Composable
fun ConnectUsTheme(
    palette: Palette = Palette.Default,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colors = chatColors(palette, darkTheme)
    val scheme = remember(colors) { colors.materialScheme() }
    CompositionLocalProvider(LocalChatColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
