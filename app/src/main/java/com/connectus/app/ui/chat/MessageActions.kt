package com.connectus.app.ui.chat

import android.graphics.Rect
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.connectus.app.data.MessageEntity
import com.connectus.app.ui.common.AppMenuItem
import com.connectus.app.ui.common.MenuCard
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.fill
import kotlin.math.max

/** Room around the popup's cards for their shadows; it is also the gap between the bubble and the bar. */
private val Edge = 8.dp

/** How far the reaction chip hangs below a bubble, so the bar opens below it rather than over it. */
private val ChipOverhang = 16.dp

/**
 * Whether the bubble has more free screen above it than below it, so the popup can open on the
 * roomier side. Measured when the message is held, from where the bubble is now.
 */
fun moreRoomAbove(bubble: LayoutCoordinates?, view: View): Boolean {
    val b = bubble?.takeIf { it.isAttached }?.boundsInWindow() ?: return true
    val visible = Rect().also(view::getWindowVisibleDisplayFrame)
    return b.top - visible.top >= visible.bottom - b.bottom
}

/**
 * What opens when you hold a message: a bar of quick reactions right against the bubble, with Copy
 * and Edit on the far side of the bar. It opens on the side of the bubble with more room ([above]),
 * so the reactions always sit next to the message that was held, wherever it is on screen.
 * Reply and delete aren't here: they are the swipes on the message (see [MessageSwipe]).
 *
 * Holding one of the quick reactions offers to swap it for another emoji, and + reacts with any emoji.
 *
 * Tapping a message's reaction chip opens it with [reactionsOnly]: just the bar, to change or take
 * back my reaction.
 */
@Composable
fun MessageActions(
    m: MessageEntity,
    above: Boolean,
    /** Edit is offered only while there's a partner to send the change to. */
    canEdit: Boolean,
    quickReactions: List<String>,
    actions: BubbleActions,
    onDismiss: () -> Unit,
    /** Only the reaction bar, without Copy and Edit. */
    reactionsOnly: Boolean = false,
) {
    val density = LocalDensity.current
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val statusBar = WindowInsets.statusBars.getTop(density)
    val hasChip = !m.deleted && (m.myReaction != null || m.theirReaction != null)
    val position = remember(above, m.fromMe, statusBar, hasChip, density) {
        NextToBubble(
            above = above,
            mine = m.fromMe,
            edge = with(density) { Edge.roundToPx() },
            belowGap = if (hasChip) with(density) { ChipOverhang.roundToPx() } else 0,
            topInset = statusBar,
        )
    }

    Popup(popupPositionProvider = position, onDismissRequest = onDismiss, properties = PopupProperties(focusable = true)) {
        val shown = remember { MutableTransitionState(false).apply { targetState = true } }
        // Grow out of the bubble's corner: bottom when the popup is above the bubble, top when below.
        val origin = TransformOrigin(pivotFractionX = if (m.fromMe != rtl) 1f else 0f, pivotFractionY = if (above) 1f else 0f)
        AnimatedVisibility(
            visibleState = shown,
            enter = fadeIn(tween(120)) + scaleIn(tween(180), initialScale = 0.88f, transformOrigin = origin),
        ) {
            Column(
                Modifier.padding(Edge),
                horizontalAlignment = if (m.fromMe) Alignment.End else Alignment.Start,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val bar: @Composable () -> Unit = {
                    if (!m.deleted) {
                        ReactionBar(
                            quick = quickReactions,
                            mine = m.myReaction,
                            onReact = { e ->
                                actions.onReact(m, if (m.myReaction == e) null else e)
                                onDismiss()
                            },
                            onChange = { i ->
                                onDismiss()
                                actions.onChangeQuickReaction(i)
                            },
                            onMore = {
                                onDismiss()
                                actions.onMoreReactions(m)
                            },
                        )
                    }
                }
                if (reactionsOnly) {
                    bar()
                } else if (above) {
                    ActionList(m, canEdit, actions, onDismiss)
                    bar()
                } else {
                    bar()
                    ActionList(m, canEdit, actions, onDismiss)
                }
            }
        }
    }
}

/** Copy and Edit, for messages with text. Nothing at all for a photo or file without a caption. */
@Composable
private fun ActionList(m: MessageEntity, canEdit: Boolean, actions: BubbleActions, onDismiss: () -> Unit) {
    if (m.deleted || m.text.isNullOrEmpty()) return
    // Only my own messages, and only their words: a photo's caption can change, the photo can't.
    val editable = m.fromMe && canEdit
    MenuCard {
        Column(
            Modifier
                .width(IntrinsicSize.Max)
                .widthIn(min = 180.dp)
                .padding(horizontal = 6.dp, vertical = 8.dp)
        ) {
            AppMenuItem("Copy", Icons.Default.ContentCopy, onClick = { actions.onCopy(m); onDismiss() })
            if (editable) AppMenuItem("Edit", Icons.Default.Edit, onClick = { onDismiss(); actions.onEdit(m) })
        }
    }
}

/**
 * The quick reactions, then my current reaction if it isn't one of them (so it can be taken back),
 * then +. Scrolls sideways if there are more than fit on the screen.
 */
@Composable
private fun ReactionBar(
    quick: List<String>,
    mine: String?,
    onReact: (String) -> Unit,
    onChange: (Int) -> Unit,
    onMore: () -> Unit,
) {
    val c = LocalChatColors.current
    MenuCard(shape = CircleShape) {
        Row(Modifier.padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier
                    .weight(1f, fill = false)
                    .horizontalScroll(rememberScrollState())
            ) {
                quick.forEachIndexed { i, e ->
                    ReactionChoice(e, selected = e == mine, onClick = { onReact(e) }, onLongClick = { onChange(i) })
                }
                if (mine != null && mine !in quick) {
                    ReactionChoice(mine, selected = true, onClick = { onReact(mine) }, onLongClick = null)
                }
            }
            Box(
                Modifier
                    .padding(start = 2.dp, end = 2.dp)
                    .size(40.dp)
                    .fill(c.container, CircleShape)
                    .clickable(role = Role.Button, onClick = onMore),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Default.Add, "More reactions", tint = c.primary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ReactionChoice(emoji: String, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val c = LocalChatColors.current
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(if (selected) c.primary.copy(alpha = 0.22f) else Color.Transparent)
            .semantics { this.selected = selected }
            .combinedClickable(
                role = Role.Button,
                onClickLabel = if (selected) "Remove reaction" else "React",
                onLongClickLabel = if (onLongClick != null) "Swap for another emoji" else null,
                onLongClick = onLongClick,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Emoji(emoji, 26.dp)
    }
}

/**
 * Places the popup against the bubble ([anchorBounds]): above or below it, lined up with the
 * bubble's outer edge (right for my messages in a left-to-right language), and kept on screen.
 */
private class NextToBubble(
    private val above: Boolean,
    private val mine: Boolean,
    /** Padding around the popup's cards. */
    private val edge: Int,
    /** Extra room below the bubble, for its reaction chip. */
    private val belowGap: Int,
    private val topInset: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val right = mine != (layoutDirection == LayoutDirection.Rtl)
        // The cards sit [edge] inside the popup, so the popup reaches [edge] past the bubble to line them up with it.
        val x = if (right) anchorBounds.right + edge - popupContentSize.width else anchorBounds.left - edge
        val y = if (above) anchorBounds.top - popupContentSize.height else anchorBounds.bottom + belowGap
        // [windowSize] is the part of the window not under the status bar, navigation bar or keyboard.
        val maxX = windowSize.width - popupContentSize.width
        val maxY = topInset + windowSize.height - popupContentSize.height
        return IntOffset(x.coerceIn(0, max(0, maxX)), y.coerceIn(topInset, max(topInset, maxY)))
    }
}
