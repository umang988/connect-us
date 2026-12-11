package com.connectus.app.ui.chat

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.connectus.app.data.MessageEntity
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.accentFill
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/** Pull a message this far, then let go, to act on it. */
private val ActAt = 56.dp

/** The message slows down as it nears this distance and never goes past it. */
private val MaxPull = 100.dp

/**
 * The swipes on a message, as in other chat apps:
 * - toward the end of the row (right, in a left-to-right language) to reply to it;
 * - toward the start (left) to delete it, after asking for me or for everyone.
 *
 * Replying is off when [canReply] is false and for deleted messages; deleting is always on.
 * [askDelete] is hoisted so the bubble's TalkBack Delete action can open the same confirmation.
 */
@Composable
fun MessageSwipe(
    m: MessageEntity,
    partnerName: String,
    canReply: Boolean,
    actions: BubbleActions,
    askDelete: Boolean,
    onAskDelete: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    SwipeActions(
        onReply = if (canReply && !m.deleted) ({ actions.onReply(m) }) else null,
        onDelete = { onAskDelete(true) },
        modifier = modifier,
        content = content,
    )
    if (askDelete) DeleteDialog(m, partnerName, actions, onDismiss = { onAskDelete(false) })
}

/**
 * A row that can be pulled either way. An icon fades in on the side the row leaves behind. Once the
 * pull has gone far enough the icon fills with its color and the phone ticks, and letting go then
 * runs that side's action. Letting go sooner, or scrolling the list instead, springs the row back.
 * A null action turns that side off.
 */
@Composable
private fun SwipeActions(
    onReply: (() -> Unit)?,
    onDelete: (() -> Unit)?,
    modifier: Modifier,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val actAt = with(density) { ActAt.toPx() }
    val maxPull = with(density) { MaxPull.toPx() }
    // Finger movement toward the end of the row is positive.
    val forward = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1f else 1f
    val haptics = LocalHapticFeedback.current
    val reply by rememberUpdatedState(onReply)
    val delete by rememberUpdatedState(onDelete)
    val scope = rememberCoroutineScope()
    // In px. Positive pulls the row toward the end (reply), negative toward the start (delete).
    var pull by remember { mutableFloatStateOf(0f) }
    val replyArmed by remember(actAt) { derivedStateOf { pull >= actAt } }
    val deleteArmed by remember(actAt) { derivedStateOf { pull <= -actAt } }

    Box(
        modifier.pointerInput(forward, actAt, maxPull) {
            var settle: Job? = null
            awaitEachGesture {
                // The bubble's own tap and long-press handling consumes the down, so don't require it unconsumed.
                val down = awaitFirstDown(requireUnconsumed = false)
                var side = 0f
                var overSlop = 0f
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                    // Start only toward a side that has an action. Leaving the change unconsumed keeps waiting,
                    // and the list's vertical scroll still wins when the finger moves up or down first.
                    val s = sign(over * forward)
                    if ((s > 0 && reply != null) || (s < 0 && delete != null)) {
                        change.consume()
                        side = s
                        overSlop = abs(over)
                    }
                } ?: return@awaitEachGesture
                settle?.cancel()

                // How far out on the chosen side. One swipe never crosses over to the other side.
                var amount = (pull * side).coerceAtLeast(0f)
                var passed = amount >= actAt
                fun pullBy(delta: Float) {
                    // Rubber band: the further out, the less the row follows the finger.
                    amount = (amount + delta * (1f - amount / maxPull)).coerceIn(0f, maxPull)
                    pull = amount * side
                    val now = amount >= actAt
                    if (now && !passed) haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                    passed = now
                }
                pullBy(overSlop)
                val released = horizontalDrag(start.id) { change ->
                    pullBy(change.positionChange().x * forward * side)
                    change.consume()
                }
                if (released && passed) (if (side > 0) reply else delete)?.invoke()
                settle = scope.launch {
                    animate(pull, 0f, animationSpec = spring(stiffness = Spring.StiffnessMedium)) { value, _ -> pull = value }
                }
            }
        }
    ) {
        val c = LocalChatColors.current
        SwipeHint(
            Icons.AutoMirrored.Filled.Reply,
            armed = replyArmed,
            armedFill = Modifier.accentFill(c, CircleShape, glow = false),
            armedTint = c.onAccent,
            modifier = Modifier
                .align(Alignment.CenterStart)
                .padding(start = 16.dp)
                .graphicsLayer { reveal(pull / actAt) },
        )
        SwipeHint(
            Icons.Default.Delete,
            armed = deleteArmed,
            armedFill = Modifier.background(MaterialTheme.colorScheme.error, CircleShape),
            armedTint = MaterialTheme.colorScheme.onError,
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp)
                .graphicsLayer { reveal(-pull / actAt) },
        )
        // offset {} follows the layout direction, so a positive x moves toward the end of the row.
        Box(Modifier.offset { IntOffset(pull.roundToInt(), 0) }) { content() }
    }
}

/** Fades and grows a hint in as [progress] goes from 0 to 1. */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.reveal(progress: Float) {
    val shown = progress.coerceIn(0f, 1f)
    alpha = shown
    scaleX = 0.5f + 0.5f * shown
    scaleY = scaleX
}

@Composable
private fun SwipeHint(icon: ImageVector, armed: Boolean, armedFill: Modifier, armedTint: Color, modifier: Modifier) {
    val c = LocalChatColors.current
    Box(
        modifier
            .size(34.dp)
            .then(if (armed) armedFill else Modifier.background(c.chip, CircleShape)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = if (armed) armedTint else c.onChip, modifier = Modifier.size(20.dp))
    }
}

/** Asks before deleting: a swipe is easy to make by accident, and a delete can't be undone. */
@Composable
private fun DeleteDialog(m: MessageEntity, partnerName: String, actions: BubbleActions, onDismiss: () -> Unit) {
    val danger = MaterialTheme.colorScheme.error
    val forEveryone = m.fromMe && !m.deleted
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete message?") },
        text = {
            Text(
                if (forEveryone) "Delete for everyone also removes it from $partnerName's phone."
                else "It will be deleted from this phone. $partnerName's copy is not affected."
            )
        },
        confirmButton = {
            if (forEveryone) {
                // Three choices don't fit side by side, so they stack, as in other chat apps.
                Column(horizontalAlignment = Alignment.End) {
                    TextButton(onClick = { onDismiss(); actions.onDeleteForEveryone(m) }) {
                        Text("Delete for everyone", color = danger)
                    }
                    TextButton(onClick = { onDismiss(); actions.onDeleteForMe(m) }) {
                        Text("Delete for me", color = danger)
                    }
                    TextButton(onClick = onDismiss) { Text("Cancel") }
                }
            } else {
                TextButton(onClick = { onDismiss(); actions.onDeleteForMe(m) }) {
                    Text("Delete for me", color = danger)
                }
            }
        },
        dismissButton = if (forEveryone) null else ({ TextButton(onClick = onDismiss) { Text("Cancel") } }),
    )
}
