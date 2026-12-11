package com.connectus.app.ui.chat

import android.view.ContextThemeWrapper
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.emoji2.emojipicker.EmojiPickerView
import com.connectus.app.Graph
import com.connectus.app.R
import com.connectus.app.core.QuickReactions
import com.connectus.app.ui.theme.LocalChatColors
import kotlinx.coroutines.launch

/**
 * A sheet with every emoji (by category, with recently used ones first and skin tones on a long
 * press). Picking one calls [onPick] once and closes the sheet. [actionLabel] adds a button
 * beside the title, such as "Remove".
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmojiPickerSheet(
    title: String,
    onDismiss: () -> Unit,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    onPick: (String) -> Unit,
) {
    val c = LocalChatColors.current
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    val pick by rememberUpdatedState(onPick)
    val dismiss by rememberUpdatedState(onDismiss)
    // A second tap while the sheet slides away must not pick again.
    val done = remember { booleanArrayOf(false) }
    fun close() {
        done[0] = true
        scope.launch { state.hide() }.invokeOnCompletion { dismiss() }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = c.surface) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 20.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() },
            )
            if (actionLabel != null) {
                TextButton(onClick = { if (!done[0]) { onAction(); close() } }) {
                    Text(actionLabel, color = c.danger, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        // The picker is a classic View: it takes its colors from a light or dark theme, made again if that changes.
        val dark = c.isDark
        key(dark) {
            AndroidView(
                factory = { ctx ->
                    EmojiPickerView(ContextThemeWrapper(ctx, if (dark) R.style.EmojiPicker_Dark else R.style.EmojiPicker_Light)).apply {
                        emojiGridColumns = 8
                        setOnEmojiPickedListener { item ->
                            if (!done[0]) {
                                pick(item.emoji)
                                close()
                            }
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 6.dp)
                    .height(380.dp),
            )
        }
    }
}

/**
 * Change one of the quick reactions ([index]), or add one when [index] is null. Picking an emoji
 * that is already on the bar swaps the two. Shared by Settings and by holding a reaction on the bar.
 */
@Composable
fun QuickReactionSheet(index: Int?, onDismiss: () -> Unit) {
    val prefs = Graph.prefs
    val list = remember { prefs.quickReactions }
    val current = index?.let { list.getOrNull(it) }
    if (index != null && current == null) {
        LaunchedEffect(Unit) { onDismiss() }
        return
    }
    EmojiPickerSheet(
        title = if (current != null) "Swap $current for…" else "Add a quick reaction",
        onDismiss = onDismiss,
        actionLabel = if (current != null && list.size > 1) "Remove" else null,
        onAction = { if (index != null) prefs.quickReactions = QuickReactions.remove(prefs.quickReactions, index) },
        onPick = { e ->
            val now = prefs.quickReactions
            prefs.quickReactions = if (index != null) QuickReactions.replace(now, index, e) else QuickReactions.add(now, e)
        },
    )
}

/** An emoji drawn at a fixed size: like an icon, it doesn't grow with the phone's font size. */
@Composable
fun Emoji(emoji: String, size: Dp, modifier: Modifier = Modifier) {
    val sp = with(LocalDensity.current) { size.toSp() }
    Text(emoji, fontSize = sp, lineHeight = sp * 1.2f, modifier = modifier)
}
