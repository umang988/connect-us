package com.connectus.app.ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

/**
 * Chat wallpaper: faint hand-drawn love doodles (hearts, a love letter, a ring, a rose…).
 * The doodles are drawn once into a small tile, which then repeats as a shader, so
 * scrolling the chat costs nothing extra. Use it as `Modifier.background(rememberLoveDoodles(color))`.
 */
@Composable
fun rememberLoveDoodles(color: Color): Brush {
    val density = LocalDensity.current
    return remember(color, density) {
        ShaderBrush(ImageShader(loveDoodleTile(color, density), TileMode.Repeated, TileMode.Repeated))
    }
}

/** One repeat of the wallpaper (transparent, doodles only). */
internal fun loveDoodleTile(color: Color, density: Density): ImageBitmap {
    val tile = ImageBitmap((TILE_W * density.density).roundToInt(), (TILE_H * density.density).roundToInt())
    CanvasDrawScope().draw(
        density, LayoutDirection.Ltr, Canvas(tile), Size(tile.width.toFloat(), tile.height.toFloat()),
    ) { drawTile(color, density.density) }
    return tile
}

private class Place(val shape: Int, val x: Float, val y: Float, val size: Float, val rotation: Float)

private class Part(val kind: Char, val path: Path)

private val parsedShapes: List<List<Part>> by lazy {
    SHAPES.map { parts -> parts.map { (kind, d) -> Part(kind, PathParser().parsePathString(d).toPath()) } }
}

private const val STROKE_DP = 1.3f

private fun DrawScope.drawTile(color: Color, dp: Float) {
    val w = size.width
    val h = size.height
    val kx = w / TILE_W
    val ky = h / TILE_H
    for (p in PLACEMENTS) {
        val parts = parsedShapes[p.shape]
        val scale = p.size * dp / 24f
        val stroke = Stroke(width = STROKE_DP * dp / scale, cap = StrokeCap.Round, join = StrokeJoin.Round)
        val reach = p.size * dp
        // Doodles near an edge are also drawn on the opposite side, so the tile repeats seamlessly.
        for (dx in -1..1) for (dy in -1..1) {
            val cx = p.x * kx + dx * w
            val cy = p.y * ky + dy * h
            if (cx + reach < 0 || cx - reach > w || cy + reach < 0 || cy - reach > h) continue
            withTransform({
                translate(cx, cy)
                rotate(p.rotation, Offset.Zero)
                scale(scale, scale, Offset.Zero)
                translate(-12f, -12f)
            }) {
                for (part in parts) when (part.kind) {
                    'S' -> drawPath(part.path, color, style = stroke)
                    'F' -> drawPath(part.path, color)
                    // Clear what's underneath (e.g. the arrow behind the heart) before the outline is drawn.
                    else -> drawPath(part.path, Color.Black, blendMode = BlendMode.Clear)
                }
            }
        }
    }
}

// ---- doodle shapes, drawn on a 24x24 grid ----
private const val HEART = 0
private const val HEART_ARROW = 1
private const val LETTER = 2
private const val RING = 3
private const val ROSE = 4
private const val INFINITY = 5
private const val BUBBLE = 6
private const val BALLOON = 7
private const val LOCK = 8
private const val SPARKLE = 9
private const val XO = 10
private const val MOON = 11
private const val TWO_HEARTS = 12
private const val NOTES = 13
private const val MUG = 14
private const val TINY_HEART = 15
private const val DOT = 16
private const val TWINKLE = 17

private val SHAPES: List<List<Pair<Char, String>>> = listOf(
    // HEART
    listOf(
        'S' to "M12.00 20.20C12.00 20.20 3.20 14.12 3.20 9.48C3.20 5.16 5.81 4.20 7.95 4.20C9.89 4.20 11.47 6.12 12.00 6.92C12.53 6.12 14.11 4.20 16.05 4.20C18.19 4.20 20.80 5.16 20.80 9.48C20.80 14.12 12.00 20.20 12.00 20.20Z",
    ),
    // HEART_ARROW
    listOf(
        'S' to "M2.5 20.5L21.5 3.5",
        'S' to "M17.6 4.1L21.5 3.5L20.6 7.3",
        'S' to "M4.4 18.8L2.0 18.7M4.4 18.8L4.3 21.2M6.1 17.3L3.7 17.2M6.1 17.3L6.0 19.7",
        'E' to "M12.00 17.60C12.00 17.60 6.20 13.50 6.20 10.36C6.20 7.45 7.92 6.80 9.33 6.80C10.61 6.80 11.65 8.10 12.00 8.64C12.35 8.10 13.39 6.80 14.67 6.80C16.08 6.80 17.80 7.45 17.80 10.36C17.80 13.50 12.00 17.60 12.00 17.60Z",
        'S' to "M12.00 17.60C12.00 17.60 6.20 13.50 6.20 10.36C6.20 7.45 7.92 6.80 9.33 6.80C10.61 6.80 11.65 8.10 12.00 8.64C12.35 8.10 13.39 6.80 14.67 6.80C16.08 6.80 17.80 7.45 17.80 10.36C17.80 13.50 12.00 17.60 12.00 17.60Z",
    ),
    // LETTER
    listOf(
        'S' to "M3.5 6.5H20.5A1.5 1.5 0 0 1 22 8V17.5A1.5 1.5 0 0 1 20.5 19H3.5A1.5 1.5 0 0 1 2 17.5V8A1.5 1.5 0 0 1 3.5 6.5Z",
        'S' to "M2.4 7.4L12 13.6L21.6 7.4",
        'F' to "M12.00 16.40C12.00 16.40 9.30 14.50 9.30 13.05C9.30 11.70 10.10 11.40 10.76 11.40C11.35 11.40 11.84 12.00 12.00 12.25C12.16 12.00 12.65 11.40 13.24 11.40C13.90 11.40 14.70 11.70 14.70 13.05C14.70 14.50 12.00 16.40 12.00 16.40Z",
    ),
    // RING
    listOf(
        'S' to "M17.60 15.40A5.6 5.6 0 1 1 6.40 15.40A5.6 5.6 0 1 1 17.60 15.40Z",
        'E' to "M9.6 3.2H14.4L16.6 6L12 10.8L7.4 6Z",
        'S' to "M9.6 3.2H14.4L16.6 6L12 10.8L7.4 6Z",
        'S' to "M7.4 6H16.6M10.4 6L12 10.8L13.6 6",
        'S' to "M19.8 2.4V5M18.5 3.7H21.1",
    ),
    // ROSE
    listOf(
        'S' to "M12 9.2C12.9 9.2 13.3 8.6 13.3 8C13.3 7.1 12.5 6.5 11.6 6.5C10.4 6.5 9.6 7.5 9.6 8.6C9.6 10 10.8 11 12.2 11C13.9 11 15.2 9.7 15.2 7.9C15.2 5.9 13.6 4.3 11.6 4.3C9.3 4.3 7.5 6.1 7.5 8.6C7.5 11.2 9.5 13.2 12.1 13.2C14.6 13.2 16.6 11.3 16.9 8.8",
        'S' to "M12.1 13.2C12.1 15.5 11.6 18 11.2 21.2",
        'S' to "M11.8 17.2C13.6 17.4 15.4 16.3 16 14.4C14 14.3 12.4 15.4 11.8 17.2Z",
        'S' to "M11.5 18.8C10 18.5 8.4 17.3 8.2 15.8C9.8 15.8 11.1 16.9 11.5 18.8Z",
    ),
    // INFINITY
    listOf(
        'S' to "M12 12C10.2 9.6 8.4 8.4 6.6 8.4C4.6 8.4 3 10 3 12C3 14 4.6 15.6 6.6 15.6C8.4 15.6 10.2 14.4 12 12C13.8 9.6 15.6 8.4 17.4 8.4C19.4 8.4 21 10 21 12C21 14 19.4 15.6 17.4 15.6C15.6 15.6 13.8 14.4 12 12Z",
    ),
    // BUBBLE
    listOf(
        'S' to "M5 4.5H19A2.5 2.5 0 0 1 21.5 7V14A2.5 2.5 0 0 1 19 16.5H10.5L6.5 20V16.5H5A2.5 2.5 0 0 1 2.5 14V7A2.5 2.5 0 0 1 5 4.5Z",
        'F' to "M12.00 14.00C12.00 14.00 8.30 11.49 8.30 9.58C8.30 7.80 9.40 7.40 10.30 7.40C11.11 7.40 11.78 8.19 12.00 8.52C12.22 8.19 12.89 7.40 13.70 7.40C14.60 7.40 15.70 7.80 15.70 9.58C15.70 11.49 12.00 14.00 12.00 14.00Z",
    ),
    // BALLOON
    listOf(
        'S' to "M12.00 15.00C12.00 15.00 5.20 10.44 5.20 6.96C5.20 3.72 7.22 3.00 8.87 3.00C10.37 3.00 11.59 4.44 12.00 5.04C12.41 4.44 13.63 3.00 15.13 3.00C16.78 3.00 18.80 3.72 18.80 6.96C18.80 10.44 12.00 15.00 12.00 15.00Z",
        'S' to "M7.7 6.6C7.8 5.8 8.3 5.2 9.1 5.1",
        'S' to "M11.2 16.3L12 15.1L12.8 16.3Z",
        'S' to "M12 16.3C10.8 17.5 13.2 18.7 12 19.9C11.2 20.7 12 21.5 12.6 21.9",
    ),
    // LOCK
    listOf(
        'S' to "M8.2 10.5V7.8C8.2 5.7 9.9 4 12 4C14.1 4 15.8 5.7 15.8 7.8V10.5",
        'S' to "M6.5 10.5H17.5A1.5 1.5 0 0 1 19 12V19A1.5 1.5 0 0 1 17.5 20.5H6.5A1.5 1.5 0 0 1 5 19V12A1.5 1.5 0 0 1 6.5 10.5Z",
        'F' to "M12.00 18.20C12.00 18.20 9.20 16.30 9.20 14.85C9.20 13.50 10.03 13.20 10.71 13.20C11.33 13.20 11.83 13.80 12.00 14.05C12.17 13.80 12.67 13.20 13.29 13.20C13.97 13.20 14.80 13.50 14.80 14.85C14.80 16.30 12.00 18.20 12.00 18.20Z",
    ),
    // SPARKLE
    listOf(
        'S' to "M11 3C11.5 8.2 12.8 9.5 18 10C12.8 10.5 11.5 11.8 11 17C10.5 11.8 9.2 10.5 4 10C9.2 9.5 10.5 8.2 11 3Z",
        'S' to "M18.5 15.5V20.5M16 18H21",
    ),
    // XO
    listOf(
        'S' to "M3.5 8.5L9.5 15.5M9.5 8.5L3.5 15.5",
        'S' to "M20.30 12.00A3.7 3.7 0 1 1 12.90 12.00A3.7 3.7 0 1 1 20.30 12.00Z",
    ),
    // MOON
    listOf(
        'S' to "M13.5 4.2A8 8 0 1 0 20.2 15.6A6.4 6.4 0 0 1 13.5 4.2Z",
        'F' to "M18.60 8.40C18.60 8.40 16.50 6.88 16.50 5.72C16.50 4.64 17.12 4.40 17.63 4.40C18.10 4.40 18.47 4.88 18.60 5.08C18.73 4.88 19.10 4.40 19.57 4.40C20.08 4.40 20.70 4.64 20.70 5.72C20.70 6.88 18.60 8.40 18.60 8.40Z",
    ),
    // TWO_HEARTS
    listOf(
        'S' to "M9.60 20.20C9.60 20.20 2.90 15.49 2.90 11.89C2.90 8.54 4.89 7.80 6.52 7.80C7.99 7.80 9.20 9.29 9.60 9.91C10.00 9.29 11.21 7.80 12.68 7.80C14.31 7.80 16.30 8.54 16.30 11.89C16.30 15.49 9.60 20.20 9.60 20.20Z",
        'E' to "M16.40 13.60C16.40 13.60 11.80 9.88 11.80 7.03C11.80 4.39 13.17 3.80 14.28 3.80C15.30 3.80 16.12 4.98 16.40 5.47C16.68 4.98 17.50 3.80 18.52 3.80C19.63 3.80 21.00 4.39 21.00 7.03C21.00 9.88 16.40 13.60 16.40 13.60Z",
        'S' to "M16.40 13.60C16.40 13.60 11.80 9.88 11.80 7.03C11.80 4.39 13.17 3.80 14.28 3.80C15.30 3.80 16.12 4.98 16.40 5.47C16.68 4.98 17.50 3.80 18.52 3.80C19.63 3.80 21.00 4.39 21.00 7.03C21.00 9.88 16.40 13.60 16.40 13.60Z",
    ),
    // NOTES
    listOf(
        'S' to "M9 17.5V6.5L19 4.5V15.5M9 9.4L19 7.4",
        'F' to "M9.00 17.50A1.9 1.9 0 1 1 5.20 17.50A1.9 1.9 0 1 1 9.00 17.50Z",
        'F' to "M19.00 15.50A1.9 1.9 0 1 1 15.20 15.50A1.9 1.9 0 1 1 19.00 15.50Z",
    ),
    // MUG
    listOf(
        'S' to "M5 9.5H16V15.5C16 18 14 20 11.5 20H9.5C7 20 5 18 5 15.5Z",
        'S' to "M16 11.2H17.3C18.7 11.2 19.8 12.3 19.8 13.7C19.8 15.1 18.7 16.2 17.3 16.2H16",
        'S' to "M10.50 7.40C10.50 7.40 8.20 5.80 8.20 4.59C8.20 3.45 8.88 3.20 9.44 3.20C9.95 3.20 10.36 3.70 10.50 3.91C10.64 3.70 11.05 3.20 11.56 3.20C12.12 3.20 12.80 3.45 12.80 4.59C12.80 5.80 10.50 7.40 10.50 7.40Z",
    ),
    // TINY_HEART
    listOf(
        'F' to "M12.00 20.20C12.00 20.20 3.20 14.12 3.20 9.48C3.20 5.16 5.81 4.20 7.95 4.20C9.89 4.20 11.47 6.12 12.00 6.92C12.53 6.12 14.11 4.20 16.05 4.20C18.19 4.20 20.80 5.16 20.80 9.48C20.80 14.12 12.00 20.20 12.00 20.20Z",
    ),
    // DOT
    listOf(
        'F' to "M16.00 12.00A4 4 0 1 1 8.00 12.00A4 4 0 1 1 16.00 12.00Z",
    ),
    // TWINKLE
    listOf(
        'S' to "M12 4V20M4 12H20",
    ),
)

private const val TILE_W = 320f
private const val TILE_H = 336f

/** Where each doodle sits in the tile (dp): shape, centre x, centre y, size, rotation in degrees. */
private val PLACEMENTS = listOf(
    Place(BUBBLE, 27.9f, 30.0f, 27f, -19f),
    Place(INFINITY, 89.9f, 32.4f, 30f, 17f),
    Place(HEART, 161.8f, 33.3f, 28f, -16f),
    Place(SPARKLE, 222.7f, 32.7f, 26f, 17f),
    Place(XO, 281.6f, 29.8f, 28f, -13f),
    Place(BALLOON, 61.2f, 80.7f, 27f, -18f),
    Place(TWO_HEARTS, 133.1f, 83.4f, 28f, -7f),
    Place(XO, 185.4f, 78.4f, 30f, -12f),
    Place(MOON, 257.6f, 79.3f, 30f, 2f),
    Place(TWO_HEARTS, 4.1f, 88.7f, 28f, -9f),
    Place(MOON, 27.4f, 134.5f, 27f, -3f),
    Place(SPARKLE, 100.3f, 142.2f, 27f, 11f),
    Place(INFINITY, 159.1f, 136.2f, 29f, -6f),
    Place(BUBBLE, 218.0f, 141.1f, 26f, 0f),
    Place(RING, 294.0f, 139.3f, 29f, -5f),
    Place(HEART, 67.0f, 200.1f, 29f, 9f),
    Place(LETTER, 125.2f, 197.0f, 30f, 17f),
    Place(NOTES, 198.5f, 201.6f, 30f, -9f),
    Place(MUG, 259.7f, 190.2f, 27f, 1f),
    Place(ROSE, 319.1f, 198.0f, 30f, -12f),
    Place(NOTES, 28.2f, 254.2f, 26f, -3f),
    Place(LOCK, 100.8f, 255.7f, 27f, -15f),
    Place(ROSE, 157.2f, 247.4f, 28f, 8f),
    Place(RING, 229.0f, 251.5f, 27f, 18f),
    Place(HEART_ARROW, 282.0f, 249.7f, 28f, -13f),
    Place(MUG, 60.0f, 310.3f, 29f, -3f),
    Place(HEART_ARROW, 123.4f, 312.8f, 27f, -5f),
    Place(BALLOON, 186.6f, 310.6f, 30f, 5f),
    Place(LETTER, 260.9f, 313.7f, 28f, 14f),
    Place(LOCK, 5.0f, 304.0f, 28f, 10f),
    Place(TINY_HEART, 74.2f, 258.3f, 10f, 1f),
    Place(TWINKLE, 301.9f, 53.0f, 8f, 14f),
    Place(DOT, 98.3f, 4.9f, 6f, -18f),
    Place(TINY_HEART, 40.8f, 207.9f, 10f, -24f),
    Place(TWINKLE, 223.3f, 178.6f, 8f, 16f),
    Place(TINY_HEART, 282.0f, 116.7f, 9f, -22f),
    Place(TWINKLE, 40.3f, 88.2f, 8f, 5f),
    Place(DOT, 180.2f, 185.3f, 6f, -23f),
    Place(TINY_HEART, 248.2f, 122.3f, 9f, 14f),
    Place(DOT, 132.0f, 275.6f, 6f, 8f),
    Place(DOT, 236.4f, 55.4f, 6f, 13f),
    Place(TINY_HEART, 8.3f, 40.5f, 8f, -11f),
    Place(TINY_HEART, 89.5f, 93.9f, 9f, 18f),
    Place(TWINKLE, 199.0f, 36.2f, 8f, -16f),
)
