package com.connectus.app.ui.chat

import android.util.Patterns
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
import androidx.compose.material.icons.automirrored.filled.Reply
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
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
import com.connectus.app.ui.theme.LocalChatColors
import java.io.File
import kotlin.math.max

val REACTIONS = listOf("❤️", "😂", "😮", "😢", "🙏", "👍")

class BubbleActions(
    val onOpenImage: (String) -> Unit,
    val onOpenFile: (MessageEntity) -> Unit,
    val onQuoteClick: (String) -> Unit,
    val onReply: (MessageEntity) -> Unit,
    val onReact: (MessageEntity, String?) -> Unit,
    val onCopy: (MessageEntity) -> Unit,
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
    actions: BubbleActions,
) {
    if (m.kind == Kind.CALL) {
        CallRow(m, actions.onCallBack)
        return
    }
    val c = LocalChatColors.current
    var menu by remember { mutableStateOf(false) }
    val bubbleColor = if (m.fromMe) c.bubbleOut else c.bubbleIn
    val shape = if (m.fromMe) {
        RoundedCornerShape(topStart = 10.dp, topEnd = if (grouped) 10.dp else 2.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    } else {
        RoundedCornerShape(topStart = if (grouped) 10.dp else 2.dp, topEnd = 10.dp, bottomStart = 10.dp, bottomEnd = 10.dp)
    }
    val complete = m.progress >= 100
    val hasReactions = !m.deleted && (m.myReaction != null || m.theirReaction != null)

    Row(
        Modifier
            .fillMaxWidth()
            .background(if (highlighted) c.accent.copy(alpha = 0.18f) else Color.Transparent)
            .padding(start = 8.dp, end = 8.dp, top = if (grouped) 1.dp else 6.dp, bottom = if (hasReactions) 14.dp else 1.dp),
        horizontalArrangement = if (m.fromMe) Arrangement.End else Arrangement.Start,
    ) {
        Box {
            Surface(
                color = bubbleColor,
                shape = shape,
                shadowElevation = 0.6.dp,
                modifier = Modifier
                    .widthIn(min = 64.dp, max = maxWidth)
                    .clip(shape)
                    .combinedClickable(
                        onClick = {
                            if (m.deleted) return@combinedClickable
                            when (m.kind) {
                                Kind.IMAGE -> if (complete) m.filePath?.let(actions.onOpenImage)
                                Kind.VIDEO, Kind.FILE -> if (complete) actions.onOpenFile(m)
                            }
                        },
                        onLongClick = { menu = true },
                    ),
            ) {
                BubbleContent(m, quoted, partnerName, actions)
            }
            if (hasReactions) {
                Surface(
                    color = c.inputBg,
                    shape = RoundedCornerShape(12.dp),
                    shadowElevation = 1.dp,
                    modifier = Modifier
                        .align(if (m.fromMe) Alignment.BottomEnd else Alignment.BottomStart)
                        .offset(x = if (m.fromMe) (-10).dp else 10.dp, y = 16.dp),
                ) {
                    Text(
                        listOfNotNull(m.theirReaction, m.myReaction).distinct().joinToString(""),
                        fontSize = 14.sp,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
            MessageMenu(m, menu, onDismiss = { menu = false }, actions)
        }
    }
}

@Composable
private fun MessageMenu(m: MessageEntity, expanded: Boolean, onDismiss: () -> Unit, actions: BubbleActions) {
    val c = LocalChatColors.current
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        if (!m.deleted) {
            Row(Modifier.padding(horizontal = 8.dp)) {
                REACTIONS.forEach { e ->
                    Text(
                        e,
                        fontSize = 24.sp,
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (m.myReaction == e) c.accent.copy(alpha = 0.25f) else Color.Transparent)
                            .clickable {
                                actions.onReact(m, if (m.myReaction == e) null else e)
                                onDismiss()
                            }
                            .padding(6.dp),
                    )
                }
            }
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text("Reply") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.Reply, null) },
                onClick = { actions.onReply(m); onDismiss() },
            )
            if (!m.text.isNullOrEmpty()) {
                DropdownMenuItem(
                    text = { Text("Copy") },
                    leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                    onClick = { actions.onCopy(m); onDismiss() },
                )
            }
        }
        DropdownMenuItem(
            text = { Text("Delete for me") },
            leadingIcon = { Icon(Icons.Default.Delete, null) },
            onClick = { actions.onDeleteForMe(m); onDismiss() },
        )
        if (m.fromMe && !m.deleted) {
            DropdownMenuItem(
                text = { Text("Delete for everyone") },
                leadingIcon = { Icon(Icons.Default.DeleteForever, null) },
                onClick = { actions.onDeleteForEveryone(m); onDismiss() },
            )
        }
    }
}

@Composable
private fun BubbleContent(m: MessageEntity, quoted: MessageEntity?, partnerName: String, actions: BubbleActions) {
    val c = LocalChatColors.current
    val media = !m.deleted && (m.kind == Kind.IMAGE || m.kind == Kind.VIDEO)
    Column(Modifier.padding(if (media) 3.dp else 0.dp)) {
        if (m.replyToId != null && !m.deleted) {
            Box(Modifier.padding(start = if (media) 0.dp else 4.dp, end = if (media) 0.dp else 4.dp, top = if (media) 0.dp else 4.dp)) {
                Quote(quoted, m.fromMe, partnerName, onClick = { actions.onQuoteClick(m.replyToId) })
            }
        }
        when {
            m.deleted -> Box(Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
                TextWithMeta(
                    text = AnnotatedString(if (m.fromMe) "You deleted this message" else "This message was deleted"),
                    meta = { Meta(m) },
                    italic = true,
                    color = c.textSecondary,
                    leading = { Icon(Icons.Default.Block, null, tint = c.textSecondary, modifier = Modifier.size(16.dp)) },
                )
            }

            m.kind == Kind.TEXT -> Box(Modifier.padding(horizontal = 9.dp, vertical = 6.dp)) {
                val text = m.text.orEmpty()
                TextWithMeta(
                    text = linkify(text, c.tickRead),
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
            Box(Modifier.padding(horizontal = 6.dp, vertical = 4.dp)) {
                TextWithMeta(text = linkify(m.text, c.tickRead), meta = { Meta(m) })
            }
        }
    }
}

@Composable
private fun Quote(q: MessageEntity?, inOutgoing: Boolean, partnerName: String, onClick: () -> Unit) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .widthIn(min = 140.dp)
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(7.dp))
            .background(if (inOutgoing) c.quoteOut else c.quoteIn)
            .clickable(onClick = onClick),
    ) {
        val barColor = if (q?.fromMe == true) c.accent else Color(0xFF7F66FF)
        Box(
            Modifier
                .width(4.dp)
                .fillMaxHeight()
                .background(barColor)
        )
        Column(
            Modifier
                .weight(1f, fill = false)
                .padding(horizontal = 8.dp, vertical = 5.dp)
        ) {
            Text(
                when {
                    q == null -> "Message"
                    q.fromMe -> "You"
                    else -> partnerName
                },
                color = barColor, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            )
            Text(
                q?.let { previewText(it) } ?: "Original message not available",
                color = c.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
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
    val c = LocalChatColors.current
    val ctx = LocalContext.current
    val color = if (onDark) Color.White else c.textSecondary
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(Time.clock(ctx, m.ts), fontSize = 11.sp, color = color)
        if (m.fromMe && !m.deleted) {
            Spacer(Modifier.width(3.dp))
            StatusIcon(m.status, if (onDark) Color.White else c.textSecondary, c.tickRead)
        }
    }
}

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
    color: Color = LocalChatColors.current.text,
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
    val fg = if (dark) Color.White else LocalChatColors.current.textSecondary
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
    val c = LocalChatColors.current
    val vp by VoicePlayer.state.collectAsStateWithLifecycle()
    val isThis = vp.id == m.id
    val voice = m.fileName?.startsWith("Voice") == true
    Column(
        Modifier
            .width(260.dp)
            .padding(start = 4.dp, end = 8.dp, top = 4.dp, bottom = 5.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (m.progress < 100) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) { TransferBadge(m, dark = false) }
            } else {
                IconButton(onClick = { m.filePath?.let { VoicePlayer.toggle(m.id, it) } }) {
                    Icon(
                        if (isThis && vp.playing) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isThis && vp.playing) "Pause" else "Play",
                        tint = c.textSecondary,
                        modifier = Modifier.size(34.dp),
                    )
                }
            }
            val fraction = if (isThis && vp.durationMs > 0) vp.positionMs.toFloat() / vp.durationMs else 0f
            Slider(
                value = fraction,
                onValueChange = { if (isThis) VoicePlayer.seek(m.id, it) },
                colors = SliderDefaults.colors(
                    thumbColor = if (voice) c.accent else c.textSecondary,
                    activeTrackColor = c.accent,
                    inactiveTrackColor = c.textSecondary.copy(alpha = 0.3f),
                ),
                modifier = Modifier.weight(1f),
            )
            if (voice) {
                Spacer(Modifier.width(4.dp))
                Icon(Icons.Default.Mic, null, tint = c.accent, modifier = Modifier.size(20.dp))
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            val shown = if (isThis && vp.positionMs > 0) vp.positionMs.toLong() else m.durationMs
            Text(
                if (voice) MediaInfo.duration(shown) else (m.fileName ?: "Audio") + " · " + MediaInfo.duration(shown),
                color = c.textSecondary, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Meta(m)
        }
    }
}

@Composable
private fun FileContent(m: MessageEntity) {
    val c = LocalChatColors.current
    Column(Modifier.padding(4.dp)) {
        Row(
            Modifier
                .width(260.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(if (m.fromMe) c.quoteOut else c.quoteIn)
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.AutoMirrored.Filled.InsertDriveFile, null, tint = c.accent, modifier = Modifier.size(34.dp))
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    m.fileName ?: "Document", color = c.text, fontSize = 14.sp,
                    maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                Text(
                    MediaInfo.humanSize(m.size) + " · " + (m.fileName?.substringAfterLast('.', "")?.uppercase()?.ifEmpty { null } ?: "FILE"),
                    color = c.textSecondary, fontSize = 12.sp,
                )
            }
            if (m.progress < 100) TransferBadge(m, dark = false)
        }
        Box(Modifier.align(Alignment.End).padding(top = 3.dp, end = 4.dp)) { Meta(m) }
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
            color = c.systemBubble,
            shape = RoundedCornerShape(10.dp),
            shadowElevation = 0.5.dp,
            onClick = { onCallBack(m.callVideo) },
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (m.callVideo) Icons.Default.Videocam else Icons.Default.Call, null,
                    tint = if (missed) c.missed else c.accent, modifier = Modifier.size(16.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(label, color = if (missed) c.missed else c.onSystemBubble, fontSize = 13.sp)
                Spacer(Modifier.width(8.dp))
                Text(Time.clock(ctx, m.ts), color = c.textSecondary, fontSize = 11.sp)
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
        Surface(color = c.systemBubble, shape = RoundedCornerShape(8.dp), shadowElevation = 0.5.dp) {
            Text(
                label, color = c.onSystemBubble, fontSize = 12.5.sp,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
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
        Surface(color = c.systemBubble, shape = RoundedCornerShape(8.dp), shadowElevation = 0.5.dp) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.Top) {
                Icon(Icons.Default.Lock, null, tint = c.onSystemBubble, modifier = Modifier.size(14.dp).offset(y = 2.dp))
                Spacer(Modifier.width(6.dp))
                Text(
                    "Messages and calls travel directly between your two phones, end-to-end encrypted. Nothing is stored on any server.",
                    color = c.onSystemBubble, fontSize = 12.5.sp, textAlign = TextAlign.Center, lineHeight = 17.sp,
                )
            }
        }
    }
}
