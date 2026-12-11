package com.connectus.app.ui.chat

import android.util.Patterns
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.AsyncImage
import com.connectus.app.chat.MediaInfo
import com.connectus.app.chat.VoicePlayer
import com.connectus.app.data.Kind
import com.connectus.app.data.MessageEntity
import com.connectus.app.data.Status
import com.connectus.app.ui.common.Time
import com.connectus.app.ui.theme.ChatColors
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.fill
import java.io.File
import kotlin.math.max

/**
 * Colors for what sits inside one bubble. My bubbles can be a strong color (tangerine, plum,
 * navy), so their text, quotes and ticks need different colors from their bubbles.
 */
@Immutable
private class Ink(
    val text: Color,
    val secondary: Color,
    /** Links, the voice-note bar and mic, file icons. */
    val strong: Color,
    /** Sender name in quotes. */
    val name: Color,
    val quote: Color,
    val tickIdle: Color,
    val tickRead: Color,
    val playBg: Brush,
    val playFg: Color,
)

private val LocalInk = staticCompositionLocalOf<Ink?> { null }

private fun inkFor(c: ChatColors, mine: Boolean): Ink = if (mine) {
    Ink(
        text = c.onBubbleOut,
        secondary = c.metaOut,
        strong = c.tick,
        name = c.onBubbleOut,
        quote = c.onBubbleOut.copy(alpha = 0.10f),
        // When "read" is drawn in the text color (Midnight citrus), fade the other states so they differ.
        tickIdle = if (c.tick == c.onBubbleOut) c.metaOut.copy(alpha = 0.6f) else c.metaOut,
        tickRead = c.tick,
        playBg = SolidColor(c.playBg),
        playFg = c.playFg,
    )
} else {
    Ink(
        text = c.text,
        secondary = c.textSecondary,
        strong = c.primary,
        name = c.primary,
        quote = c.quoteIn,
        tickIdle = c.textSecondary,
        tickRead = c.tick,
        playBg = c.accent,
        playFg = c.onAccent,
    )
}

@Composable
private fun ink(): Ink = LocalInk.current ?: inkFor(LocalChatColors.current, mine = false)

class BubbleActions(
    val onOpenImage: (String) -> Unit,
    val onOpenFile: (MessageEntity) -> Unit,
    val onQuoteClick: (String) -> Unit,
    val onReply: (MessageEntity) -> Unit,
    val onReact: (MessageEntity, String?) -> Unit,
    /** The reaction bar's +: react with any emoji. */
    val onMoreReactions: (MessageEntity) -> Unit,
    /** A quick reaction held on the bar: swap it for another emoji. */
    val onChangeQuickReaction: (Int) -> Unit,
    val onCopy: (MessageEntity) -> Unit,
    /** Change the text of one of my messages, in the composer. */
    val onEdit: (MessageEntity) -> Unit,
    val onDeleteForMe: (MessageEntity) -> Unit,
    val onDeleteForEveryone: (MessageEntity) -> Unit,
    val onCallBack: (Boolean) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MessageRow(
    m: MessageEntity,
    quoted: MessageEntity?,
    partnerName: String,
    grouped: Boolean,
    highlighted: Boolean,
    maxWidth: Dp,
    canReply: Boolean,
    quickReactions: List<String>,
    actions: BubbleActions,
) {
    if (m.kind == Kind.CALL) {
        CallRow(m, actions.onCallBack)
        return
    }
    val c = LocalChatColors.current
    val view = LocalView.current
    // Held: the reactions and actions are open, above the bubble (true) or below it (false).
    var menuAbove by remember { mutableStateOf<Boolean?>(null) }
    // Opened by tapping the reaction chip: just the reactions, to change mine. Reset when it closes.
    var reactionsOnly by remember { mutableStateOf(false) }
    // The delete confirmation is open, from the left swipe or from TalkBack's Delete action.
    var askDelete by remember { mutableStateOf(false) }
    // Goes up each time a double tap adds the heart, to play HeartPop.
    var hearts by remember { mutableIntStateOf(0) }
    // Where the bubble is, read only when it's held. Not state: moving it needn't redraw anything.
    val bubble = remember { arrayOfNulls<LayoutCoordinates>(1) }
    val shape = if (m.fromMe) {
        RoundedCornerShape(topStart = 18.dp, topEnd = if (grouped) 18.dp else 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    } else {
        RoundedCornerShape(topStart = if (grouped) 18.dp else 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
    }
    val complete = m.progress >= 100
    val hasReactions = !m.deleted && (m.myReaction != null || m.theirReaction != null)
    val ink = remember(c, m.fromMe) { inkFor(c, m.fromMe) }

    MessageSwipe(
        m = m,
        partnerName = partnerName,
        canReply = canReply,
        actions = actions,
        askDelete = askDelete,
        onAskDelete = { askDelete = it },
        modifier = Modifier
            .fillMaxWidth()
            // Also tinted while held, tying the open reactions and actions to their message.
            .background(if (highlighted || menuAbove != null) c.primary.copy(alpha = 0.16f) else Color.Transparent),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = if (grouped) 2.dp else 8.dp, bottom = if (hasReactions) 16.dp else 2.dp),
            horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start,
        ) {
            Box {
                Box(
                    Modifier
                        .widthIn(min = 64.dp, max = maxWidth)
                        .fill(
                            if (m.fromMe) c.bubbleOut else c.bubbleIn,
                            shape,
                            if (m.fromMe) c.bubbleOutLift else c.bubbleInLift,
                        )
                        .onPlaced { bubble[0] = it }
                        // Reply and delete are swipes, which TalkBack can't make: offer them as actions here,
                        // on the node TalkBack focuses.
                        .semantics {
                            customActions = listOfNotNull(
                                if (canReply && !m.deleted) CustomAccessibilityAction("Reply") { actions.onReply(m); true } else null,
                                CustomAccessibilityAction("Delete") { askDelete = true; true },
                            )
                        }
                        .combinedClickable(
                            onClick = {
                                if (m.deleted) return@combinedClickable
                                when (m.kind) {
                                    Kind.IMAGE -> if (complete) m.filePath?.let(actions.onOpenImage)
                                    Kind.VIDEO, Kind.FILE -> if (complete) actions.onOpenFile(m)
                                }
                            },
                            // A deleted message has nothing to react to, copy or edit.
                            onLongClickLabel = if (m.deleted) null else "Reactions and actions",
                            onLongClick = if (m.deleted) null else ({ menuAbove = moreRoomAbove(bubble[0], view) }),
                            // Deleted messages can't be reacted to; leaving this off also keeps their taps instant.
                            onDoubleClick = if (m.deleted) null else ({
                                val adding = m.myReaction != DOUBLE_TAP_REACTION
                                actions.onReact(m, if (adding) DOUBLE_TAP_REACTION else null)
                                if (adding) hearts++
                            }),
                        ),
                ) {
                    CompositionLocalProvider(LocalInk provides ink) {
                        BubbleContent(m, quoted, partnerName, actions, onHold = { menuAbove = moreRoomAbove(bubble[0], view) })
                    }
                }
                if (hasReactions) {
                    Surface(
                        color = c.surface,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(2.dp, c.wall),
                        shadowElevation = 1.dp,
                        modifier = Modifier
                            .align(if (m.fromMe) Alignment.BottomEnd else Alignment.BottomStart)
                            .offset(x = if (m.fromMe) (-10).dp else 10.dp, y = 16.dp),
                    ) {
                        Text(
                            listOfNotNull(m.theirReaction, m.myReaction).distinct().joinToString(""),
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clickable(onClickLabel = "Change reaction", role = Role.Button) {
                                    reactionsOnly = true
                                    menuAbove = moreRoomAbove(bubble[0], view)
                                }
                                .padding(horizontal = 6.dp, vertical = 1.dp),
                        )
                    }
                }
                HeartPop(hearts, Modifier.matchParentSize())
                menuAbove?.let { above ->
                    MessageActions(
                        m, above, canEdit = canReply, quickReactions = quickReactions, actions = actions,
                        onDismiss = { menuAbove = null; reactionsOnly = false },
                        reactionsOnly = reactionsOnly,
                    )
                }
            }
        }
    }
}

@Composable
private fun BubbleContent(
    m: MessageEntity,
    quoted: MessageEntity?,
    partnerName: String,
    actions: BubbleActions,
    /** Holding the quote opens the message's reactions and actions, like holding the rest of the bubble. */
    onHold: () -> Unit,
) {
    val ink = ink()
    val media = !m.deleted && (m.kind == Kind.IMAGE || m.kind == Kind.VIDEO)
    Column(Modifier.padding(if (media) 4.dp else 0.dp)) {
        if (m.replyToId != null && !m.deleted) {
            Box(Modifier.padding(start = if (media) 0.dp else 5.dp, end = if (media) 0.dp else 5.dp, top = if (media) 0.dp else 5.dp)) {
                Quote(quoted, partnerName, onClick = { actions.onQuoteClick(m.replyToId) }, onLongClick = onHold)
            }
        }
        when {
            m.deleted -> Box(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                TextWithMeta(
                    text = AnnotatedString(if (m.fromMe) "You deleted this message" else "This message was deleted"),
                    meta = { Meta(m) },
                    italic = true,
                    color = ink.secondary,
                    leading = { Icon(Icons.Default.Block, null, tint = ink.secondary, modifier = Modifier.size(16.dp)) },
                )
            }

            m.kind == Kind.TEXT -> Box(Modifier.padding(horizontal = 12.dp, vertical = 7.dp)) {
                val text = m.text.orEmpty()
                TextWithMeta(
                    text = linkify(text, ink.strong),
                    meta = { Meta(m) },
                    big = isBigEmoji(text),
                )
            }

            m.kind == Kind.IMAGE -> ImageContent(m)
            m.kind == Kind.VIDEO -> VideoContent(m)
            m.kind == Kind.AUDIO -> AudioContent(m)
            else -> FileContent(m)
        }
        if (media && !m.text.isNullOrEmpty()) {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 5.dp)) {
                TextWithMeta(text = linkify(m.text, ink.strong), meta = { Meta(m) })
            }
        }
    }
}

@Composable
private fun Quote(q: MessageEntity?, partnerName: String, onClick: () -> Unit, onLongClick: () -> Unit) {
    val ink = ink()
    Row(
        Modifier
            .widthIn(min = 140.dp)
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(13.dp))
            .background(ink.quote)
            .combinedClickable(
                onClickLabel = "Show original message",
                onLongClickLabel = "Reactions and actions",
                onLongClick = onLongClick,
                onClick = onClick,
            ),
    ) {
        Column(
            Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                when {
                    q == null -> "Message"
                    q.fromMe -> "You"
                    else -> partnerName
                },
                color = ink.name, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Text(
                q?.let { previewText(it) } ?: "Original message not available",
                color = ink.secondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
        }
        val thumb = when (q?.kind) {
            Kind.IMAGE -> q.filePath
            Kind.VIDEO -> q.thumbPath
            else -> null
        }
        if (thumb != null && q?.deleted == false) {
            AsyncImage(
                model = File(thumb), contentDescription = null, contentScale = ContentScale.Crop,
                modifier = Modifier
                    .width(48.dp)
                    .fillMaxHeight()
            )
        }
    }
}

fun previewText(m: MessageEntity): String = when {
    m.deleted -> "Deleted message"
    m.kind == Kind.TEXT -> m.text.orEmpty()
    m.kind == Kind.IMAGE -> "📷 " + (m.text ?: "Photo")
    m.kind == Kind.VIDEO -> "🎥 " + (m.text ?: "Video")
    m.kind == Kind.AUDIO -> if (m.fileName?.startsWith("Voice") == true) "🎤 Voice message (${MediaInfo.duration(m.durationMs)})" else "🎵 ${m.fileName ?: "Audio"}"
    m.kind == Kind.FILE -> "📄 ${m.fileName ?: "Document"}"
    else -> ""
}

@Composable
private fun Meta(m: MessageEntity, onDark: Boolean = false) {
    val ink = ink()
    val ctx = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (m.edited && !m.deleted) {
            Text("edited", fontSize = 11.5.sp, color = if (onDark) Color.White else ink.secondary)
            Spacer(Modifier.width(4.dp))
        }
        Text(Time.clock(ctx, m.ts), fontSize = 11.5.sp, color = if (onDark) Color.White else ink.secondary)
        if (m.fromMe && !m.deleted) {
            Spacer(Modifier.width(3.dp))
            if (onDark) StatusIcon(m.status, Color.White, ReadOnPhoto)
            else StatusIcon(m.status, ink.tickIdle, ink.tickRead)
        }
    }
}

/** "Read" ticks over a photo, where the bubble colors don't apply. */
private val ReadOnPhoto = Color(0xFF7FD3FF)

@Composable
fun StatusIcon(status: Int, normal: Color, read: Color) {
    val (icon, tint) = when (status) {
        Status.PENDING -> Icons.Default.Schedule to normal
        Status.SENT -> Icons.Default.Done to normal
        Status.DELIVERED -> Icons.Default.DoneAll to normal
        else -> Icons.Default.DoneAll to read
    }
    val label = when (status) {
        Status.PENDING -> "Waiting to send"
        Status.SENT -> "Sent"
        Status.DELIVERED -> "Delivered"
        else -> "Read"
    }
    Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(if (status == Status.PENDING) 13.dp else 16.dp))
}

/**
 * Text with the time/ticks tucked into the last line when there's room (or on a new line when not).
 */
@Composable
private fun TextWithMeta(
    text: AnnotatedString,
    meta: @Composable () -> Unit,
    italic: Boolean = false,
    big: Boolean = false,
    color: Color = ink().text,
    leading: (@Composable () -> Unit)? = null,
) {
    val layoutRef = remember { arrayOfNulls<TextLayoutResult>(1) }
    Layout(
        content = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) {
                    leading()
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    text,
                    color = color,
                    fontSize = if (big) 34.sp else 15.5.sp,
                    lineHeight = if (big) 40.sp else 21.sp,
                    fontStyle = if (italic) FontStyle.Italic else FontStyle.Normal,
                    onTextLayout = { layoutRef[0] = it },
                )
            }
            meta()
        }
    ) { measurables, constraints ->
        val textP = measurables[0].measure(constraints.copy(minWidth = 0))
        val metaP = measurables[1].measure(Constraints())
        val gap = 6.dp.roundToPx()
        val l = layoutRef[0]
        val leadingWidth = if (l != null) textP.width - l.size.width else 0
        val lastLineWidth = if (l != null && l.lineCount > 0) {
            leadingWidth + (l.getLineRight(l.lineCount - 1) - l.getLineLeft(l.lineCount - 1)).toInt()
        } else textP.width
        val inline = lastLineWidth + gap + metaP.width <= constraints.maxWidth
        val width: Int
        val height: Int
        if (inline) {
            width = max(textP.width, lastLineWidth + gap + metaP.width)
            height = max(textP.height, metaP.height)
        } else {
            width = max(textP.width, metaP.width)
            height = textP.height + metaP.height
        }
        layout(width, height) {
            textP.place(0, 0)
            metaP.place(width - metaP.width, height - metaP.height)
        }
    }
}

private fun linkify(text: String, linkColor: Color): AnnotatedString {
    val matcher = Patterns.WEB_URL.matcher(text)
    if (!matcher.find()) return AnnotatedString(text)
    matcher.reset()
    return buildAnnotatedString {
        var last = 0
        while (matcher.find()) {
            append(text.substring(last, matcher.start()))
            val raw = matcher.group()
            val url = if (raw.startsWith("http://") || raw.startsWith("https://")) raw else "https://$raw"
            withLink(
                LinkAnnotation.Url(
                    url,
                    TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
                )
            ) { append(raw) }
            last = matcher.end()
        }
        append(text.substring(last))
    }
}

private fun isBigEmoji(text: String): Boolean {
    val t = text.trim()
    if (t.isEmpty() || t.length > 16) return false
    var count = 0
    var i = 0
    while (i < t.length) {
        val cp = t.codePointAt(i)
        i += Character.charCount(cp)
        when {
            cp == 0x200D || cp == 0xFE0F || cp in 0x1F3FB..0x1F3FF -> Unit // joiners / modifiers
            cp in 0x1F000..0x1FAFF || cp in 0x2600..0x27BF || cp in 0x2190..0x21FF ||
                cp == 0x2764 || cp in 0x2B00..0x2BFF -> count++
            else -> return false
        }
    }
    return count in 1..3
}

@Composable
private fun ImageContent(m: MessageEntity) {
    val ratio = if (m.width > 0 && m.height > 0) (m.width.toFloat() / m.height).coerceIn(0.6f, 1.9f) else 1f
    Box(
        Modifier
            .width(260.dp)
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Black.copy(alpha = 0.08f))
    ) {
        val path = m.filePath
        if (path != null && (m.progress >= 100 || m.fromMe)) {
            AsyncImage(
                model = File(path), contentDescription = "Photo", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        TransferOverlay(m)
        if (m.text.isNullOrEmpty()) MetaOnScrim(m, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun VideoContent(m: MessageEntity) {
    val ratio = if (m.width > 0 && m.height > 0) (m.width.toFloat() / m.height).coerceIn(0.6f, 1.9f) else 16f / 9f
    Box(
        Modifier
            .width(260.dp)
            .aspectRatio(ratio)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF1B2328))
    ) {
        m.thumbPath?.let {
            AsyncImage(
                model = File(it), contentDescription = "Video", contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (m.progress >= 100) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(52.dp)
                    .background(Color.Black.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.PlayArrow, "Play", tint = Color.White, modifier = Modifier.size(34.dp)) }
        }
        TransferOverlay(m)
        Row(
            Modifier
                .align(Alignment.BottomStart)
                .padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Videocam, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(3.dp))
            Text(MediaInfo.duration(m.durationMs), color = Color.White, fontSize = 11.sp)
        }
        if (m.text.isNullOrEmpty()) MetaOnScrim(m, Modifier.align(Alignment.BottomEnd))
    }
}

@Composable
private fun MetaOnScrim(m: MessageEntity, modifier: Modifier) {
    Box(
        modifier
            .padding(5.dp)
            .background(Color.Black.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) { Meta(m, onDark = true) }
}

@Composable
private fun TransferOverlay(m: MessageEntity) {
    if (m.progress >= 100) return
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        TransferBadge(m)
    }
}

@Composable
private fun TransferBadge(m: MessageEntity, dark: Boolean = true) {
    val fg = if (dark) Color.White else ink().secondary
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(contentAlignment = Alignment.Center) {
            if (m.fromMe && m.status == Status.PENDING && m.progress == 0) {
                Icon(Icons.Default.Schedule, null, tint = fg, modifier = Modifier.size(30.dp))
            } else if (m.progress == 0) {
                CircularProgressIndicator(color = fg, strokeWidth = 3.dp, modifier = Modifier.size(40.dp))
            } else {
                CircularProgressIndicator(
                    progress = { m.progress / 100f }, color = fg, strokeWidth = 3.dp,
                    trackColor = fg.copy(alpha = 0.25f), modifier = Modifier.size(40.dp),
                )
                Text("${m.progress}%", color = fg, fontSize = 10.sp)
            }
        }
        if (dark) {
            Spacer(Modifier.height(4.dp))
            Text(MediaInfo.humanSize(m.size), color = fg, fontSize = 11.sp)
        }
    }
}

@Composable
private fun AudioContent(m: MessageEntity) {
    val ink = ink()
    val vp by VoicePlayer.state.collectAsStateWithLifecycle()
    val isThis = vp.id == m.id
    val voice = m.fileName?.startsWith("Voice") == true
    Column(
        Modifier
            .width(260.dp)
            .padding(start = 7.dp, end = 10.dp, top = 7.dp, bottom = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (m.progress < 100) {
                Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { TransferBadge(m, dark = false) }
            } else {
                val playing = isThis && vp.playing
                Box(
                    Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(ink.playBg)
                        .clickable(onClickLabel = if (playing) "Pause" else "Play", role = Role.Button) {
                            m.filePath?.let { VoicePlayer.toggle(m.id, it) }
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        if (playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (playing) "Pause" else "Play",
                        tint = ink.playFg,
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
            val fraction = if (isThis && vp.durationMs > 0) vp.positionMs.toFloat() / vp.durationMs else 0f
            Slider(
                value = fraction,
                onValueChange = { if (isThis) VoicePlayer.seek(m.id, it) },
                colors = SliderDefaults.colors(
                    thumbColor = ink.strong,
                    activeTrackColor = ink.strong,
                    inactiveTrackColor = ink.secondary.copy(alpha = 0.35f),
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 6.dp),
            )
            if (voice) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.Mic, null, tint = ink.strong, modifier = Modifier.size(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            val shown = if (isThis && vp.positionMs > 0) vp.positionMs.toLong() else m.durationMs
            Text(
                if (voice) MediaInfo.duration(shown) else (m.fileName ?: "Audio") + " · " + MediaInfo.duration(shown),
                color = ink.secondary, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Meta(m)
        }
    }
}

@Composable
private fun FileContent(m: MessageEntity) {
    val ink = ink()
    Column(Modifier.padding(5.dp)) {
        Row(
            Modifier
                .width(260.dp)
                .clip(RoundedCornerShape(13.dp))
                .background(ink.quote)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = ink.strong, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    m.fileName ?: "Document", color = ink.text, fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    MediaInfo.humanSize(m.size) + " · " + (m.fileName?.substringAfterLast('.', "")?.uppercase()?.ifEmpty { null } ?: "FILE"),
                    color = ink.secondary, fontSize = 12.sp,
                )
            }
            if (m.progress < 100) TransferBadge(m, dark = false)
        }
        Box(Modifier.align(Alignment.End).padding(top = 3.dp, end = 6.dp)) { Meta(m) }
    }
}

@Composable
private fun CallRow(m: MessageEntity, onCallBack: (Boolean) -> Unit) {
    val c = LocalChatColors.current
    val ctx = LocalContext.current
    val missed = !m.fromMe && m.callStatus == "missed"
    val label = when (m.callStatus) {
        "answered" -> (if (m.callVideo) "Video call" else "Voice call") + " · " + MediaInfo.duration(m.durationMs)
        "missed" -> if (m.fromMe) "No answer" else if (m.callVideo) "Missed video call" else "Missed voice call"
        "declined" -> if (m.fromMe) "Call declined" else "You declined a call"
        "no_answer" -> "No answer"
        "cancelled" -> "Cancelled call"
        "busy" -> "Busy on another call"
        "failed" -> "Call couldn't connect"
        else -> "Call"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(
            color = c.chip,
            shape = RoundedCornerShape(12.dp),
            onClick = { onCallBack(m.callVideo) },
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (m.callVideo) Icons.Default.Videocam else Icons.Default.Call, null,
                    tint = if (missed) c.danger else c.primary, modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    label, color = if (missed) c.danger else c.onChip, fontSize = 13.sp,
                    fontWeight = if (missed) FontWeight.Medium else FontWeight.Normal,
                )
                Spacer(Modifier.width(8.dp))
                Text(Time.clock(ctx, m.ts), color = c.onChip, fontSize = 11.5.sp)
            }
        }
    }
}

@Composable
fun DateChip(label: String) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(color = c.chip, shape = RoundedCornerShape(10.dp)) {
            Text(
                label, color = c.onChip, fontSize = 12.5.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
            )
        }
    }
}

@Composable
fun EncryptionNotice() {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        Surface(color = c.chip, shape = RoundedCornerShape(12.dp)) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Lock, null, tint = c.onChip, modifier = Modifier.size(14.dp).offset(y = 2.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Messages and calls travel directly between your two phones, end-to-end encrypted. Nothing is stored on any server.",
                    color = c.onChip, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 17.sp,
                )
            }
        }
    }
}
