package com.connectus.app.ui.common

import android.content.Context
import android.text.format.DateFormat
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.connectus.app.ui.theme.ChatColors
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.accentFill
import com.connectus.app.ui.theme.fill
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun Avatar(name: String, photoPath: String?, size: Dp, modifier: Modifier = Modifier) {
    val c = LocalChatColors.current
    val file = photoPath?.let { File(it) }?.takeIf { it.exists() }
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(c.container),
        contentAlignment = Alignment.Center,
    ) {
        if (file != null) {
            AsyncImage(
                model = file,
                contentDescription = name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(size),
            )
        } else {
            Text(
                text = name.trim().firstOrNull()?.uppercase() ?: "♥",
                color = c.onContainer,
                fontWeight = FontWeight.Medium,
                fontSize = (size.value * 0.42f).sp,
            )
        }
    }
}

private val BarShape = RoundedCornerShape(22.dp)

/**
 * Top bar. In Citrus glow it floats 10 dp in from the edges with a soft shadow; in the flat
 * palettes it is a plain surface with a hairline underneath.
 */
@Composable
fun AppBar(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val c = LocalChatColors.current
    if (c.depth) {
        Row(
            modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(start = 10.dp, end = 10.dp, top = 6.dp)
                .fill(c.card, BarShape, c.barLift)
                .height(62.dp)
                .padding(start = 4.dp, end = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    } else {
        Column(
            modifier
                .fillMaxWidth()
                .background(c.surface)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .height(62.dp)
                    .padding(start = 4.dp, end = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(c.line)
            )
        }
    }
}

/** The main call to action: tangerine (or the palette's accent), glowing in Citrus glow. */
@Composable
fun AccentButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val c = LocalChatColors.current
    Box(
        modifier
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .accentFill(c, RoundedCornerShape(26.dp), glow = enabled)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = c.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
    }
}

/** A tinted square (or round) tile holding an icon, as in settings rows and banners. */
@Composable
fun IconTile(
    icon: ImageVector,
    modifier: Modifier = Modifier,
    size: Dp = 36.dp,
    shape: Shape = RoundedCornerShape(size * 0.3f),
    fill: Brush? = null,
    tint: Color? = null,
) {
    val c = LocalChatColors.current
    Box(
        modifier
            .size(size)
            .fill(fill ?: c.container, shape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = tint ?: c.primary, modifier = Modifier.size(size * 0.55f))
    }
}

val MenuShape = RoundedCornerShape(20.dp)
private val MenuItemShape = RoundedCornerShape(14.dp)

/** Shadow under menus and other floating cards: deeper in Citrus glow, faint in the dark. */
val ChatColors.menuElevation: Dp
    get() = when {
        depth -> 12.dp
        isDark -> 2.dp
        else -> 6.dp
    }

/**
 * A floating card drawn like [AppMenu] (card fill, hairline border, menu shadow), for popups that
 * aren't a plain dropdown, such as the reactions and actions that open when you hold a message.
 */
@Composable
fun MenuCard(modifier: Modifier = Modifier, shape: Shape = MenuShape, content: @Composable () -> Unit) {
    val c = LocalChatColors.current
    Surface(
        modifier,
        shape = shape,
        color = c.surface,
        shadowElevation = c.menuElevation,
        border = c.cardBorder?.let { BorderStroke(1.dp, it) },
    ) {
        Box(Modifier.background(c.card)) { content() }
    }
}

/**
 * Popup menu drawn like the app's cards: rounded, on the palette's card fill and hairline
 * border, with a soft shadow (deeper in Citrus glow). Fill it with [AppMenuItem]s.
 */
@Composable
fun AppMenu(expanded: Boolean, onDismissRequest: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val c = LocalChatColors.current
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismissRequest,
        // The card fill is a brush (a gradient in Citrus glow), so it is painted here; the menu clips it to its shape.
        modifier = Modifier
            .background(c.card)
            .widthIn(min = 200.dp)
            .padding(horizontal = 6.dp),
        shape = MenuShape,
        containerColor = c.surface,
        tonalElevation = 0.dp,
        shadowElevation = c.menuElevation,
        border = c.cardBorder?.let { BorderStroke(1.dp, it) },
        content = content,
    )
}

/** A menu row with an icon tile, like a settings row. [danger] rows are tinted red. */
@Composable
fun AppMenuItem(text: String, icon: ImageVector, onClick: () -> Unit, danger: Boolean = false) {
    val c = LocalChatColors.current
    DropdownMenuItem(
        text = {
            Text(text, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = if (danger) c.danger else c.text)
        },
        leadingIcon = {
            if (danger) IconTile(icon, size = 32.dp, fill = SolidColor(c.danger.copy(alpha = 0.16f)), tint = c.danger)
            else IconTile(icon, size = 32.dp)
        },
        onClick = onClick,
        modifier = Modifier.clip(MenuItemShape),
        contentPadding = PaddingValues(start = 8.dp, end = 18.dp),
    )
}

/** Hairline between groups of menu rows. */
@Composable
fun AppMenuDivider() {
    Box(
        Modifier
            .padding(horizontal = 10.dp, vertical = 4.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalChatColors.current.line)
    )
}

fun Context.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

object Time {
    fun clock(ctx: Context, ts: Long): String {
        val pattern = if (DateFormat.is24HourFormat(ctx)) "HH:mm" else "h:mm a"
        return SimpleDateFormat(pattern, Locale.getDefault()).format(Date(ts))
    }

    fun sameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) && ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }

    fun dayLabel(ts: Long): String {
        val now = System.currentTimeMillis()
        return when {
            sameDay(ts, now) -> "Today"
            sameDay(ts, now - 86_400_000L) -> "Yesterday"
            now - ts < 6 * 86_400_000L -> SimpleDateFormat("EEEE", Locale.getDefault()).format(Date(ts))
            else -> SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date(ts))
        }
    }

    fun lastSeen(ctx: Context, ts: Long): String {
        val now = System.currentTimeMillis()
        val time = clock(ctx, ts)
        return when {
            sameDay(ts, now) -> "last seen today at $time"
            sameDay(ts, now - 86_400_000L) -> "last seen yesterday at $time"
            else -> "last seen " + SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ts)) + " at $time"
        }
    }
}
