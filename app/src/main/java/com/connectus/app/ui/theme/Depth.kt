package com.connectus.app.ui.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.draw.innerShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/*
 * Depth, as drawn on the design canvas: Citrus glow lifts surfaces off the page with soft
 * midnight shadows, puts a tangerine glow under things you tap, and lights the top edge of
 * raised surfaces with a 1 dp line. Flat palettes pass null lifts, so these draw nothing extra.
 */

/** Soft shadow (or colored glow) under [shape]. */
fun Modifier.lifted(lift: Lift?, shape: Shape): Modifier =
    if (lift == null) this else dropShadow(shape) {
        radius = lift.blur.toPx()
        color = lift.color
        offset = Offset(0f, lift.y.toPx())
    }

/** 1 dp of light along the top inside edge of [shape]. */
private fun Modifier.edgeLight(lift: Lift?, shape: Shape): Modifier =
    if (lift == null || lift.highlight.alpha == 0f) this else innerShadow(shape) {
        radius = 1f
        color = lift.highlight
        offset = Offset(0f, 1.dp.toPx())
    }

/** Shadow or glow below, [fill] clipped to [shape], top-edge light, and an optional hairline [border]. */
fun Modifier.fill(fill: Brush, shape: Shape, lift: Lift? = null, border: Brush? = null): Modifier =
    lifted(lift, shape)
        .clip(shape)
        .background(fill)
        .edgeLight(lift, shape)
        .then(if (border != null) Modifier.border(1.dp, border, shape) else Modifier)

/** Top bar, message box, banners and settings groups. */
fun Modifier.card(c: ChatColors, shape: Shape): Modifier = fill(c.card, shape, c.cardLift, c.cardBorder)

/** Send, mic, the photo badge and main buttons, glowing in Citrus glow. */
fun Modifier.accentFill(c: ChatColors, shape: Shape, glow: Boolean = true): Modifier =
    fill(c.accent, shape, if (glow) c.accentLift else null)

/** The page: [ChatColors.wall] with its soft ambient lights. */
fun Modifier.page(c: ChatColors, ambient: List<Ambient> = c.ambient): Modifier = drawBehind {
    drawRect(c.wall)
    ambient.forEach { a ->
        drawRect(
            Brush.radialGradient(
                0f to a.color,
                0.7f to a.color.copy(alpha = 0f),
                center = Offset(size.width * a.x, size.height * a.y),
                radius = size.width * a.radius,
            )
        )
    }
}
