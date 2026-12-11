package com.connectus.app.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AttachFile
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connectus.app.chat.MediaInfo
import com.connectus.app.data.MessageEntity
import com.connectus.app.ui.common.IconTile
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.accentFill
import com.connectus.app.ui.theme.fill

private val PillShape = RoundedCornerShape(25.dp)

@Composable
fun ReplyPreview(m: MessageEntity, partnerName: String, onCancel: () -> Unit) {
    val c = LocalChatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 66.dp)
            .fill(c.card, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), border = c.cardBorder)
            .padding(6.dp)
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(c.quoteIn),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 12.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Text(if (m.fromMe) "You" else partnerName, color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(previewText(m), color = c.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel reply", tint = c.textSecondary) }
        }
    }
}

/** Above the composer while one of my messages is being edited: what it said before, and a way out. */
@Composable
fun EditPreview(m: MessageEntity, onCancel: () -> Unit) {
    val c = LocalChatColors.current
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 66.dp)
            .fill(c.card, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp), border = c.cardBorder)
            .padding(6.dp)
    ) {
        Row(
            Modifier
                .clip(RoundedCornerShape(14.dp))
                .background(c.quoteIn),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Default.Edit, null, tint = c.primary, modifier = Modifier.padding(start = 12.dp).size(18.dp))
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 10.dp, top = 8.dp, bottom = 8.dp)
            ) {
                Text("Edit message", color = c.primary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(previewText(m), color = c.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel editing", tint = c.textSecondary) }
        }
    }
}

/**
 * The message field and its buttons. While [editing], it holds the text of one of my messages:
 * attachments, the camera and voice notes are put away, and the round button saves the change.
 */
@Composable
fun Composer(
    text: TextFieldValue,
    onTextChange: (TextFieldValue) -> Unit,
    focusRequester: FocusRequester,
    editing: Boolean,
    recordingMs: Long?,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onCamera: () -> Unit,
    onMicTap: () -> Unit,
    onRecordCancel: () -> Unit,
    onRecordSend: () -> Unit,
) {
    val c = LocalChatColors.current
    val empty = text.text.isEmpty()
    val blank = text.text.isBlank()
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 50.dp)
                .fill(c.card, PillShape, c.cardLift, c.cardBorder)
        ) {
            if (recordingMs != null) {
                RecordingBar(recordingMs, onRecordCancel)
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Spacer(Modifier.width(18.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 50.dp)
                            .padding(vertical = 14.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (empty) Text("Message", color = c.textSecondary, fontSize = 16.5.sp)
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChange,
                            textStyle = TextStyle(color = c.text, fontSize = 16.5.sp),
                            cursorBrush = SolidColor(c.primary),
                            maxLines = 6,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier
                                .fillMaxWidth()
                                .focusRequester(focusRequester),
                        )
                    }
                    if (editing) {
                        Spacer(Modifier.width(14.dp))
                    } else {
                        IconButton(onClick = onAttach, modifier = Modifier.padding(bottom = 1.dp)) {
                            Icon(Icons.Default.AttachFile, "Attach", tint = c.textSecondary)
                        }
                    }
                    if (empty && !editing) {
                        IconButton(onClick = onCamera, modifier = Modifier.padding(bottom = 1.dp)) {
                            Icon(Icons.Default.CameraAlt, "Camera", tint = c.textSecondary)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(8.dp))
        val saveMode = editing && recordingMs == null
        val sendMode = !blank || recordingMs != null
        Box(
            Modifier
                .size(50.dp)
                // A message can't be edited down to nothing: the check stays dim until there's text.
                .alpha(if (saveMode && blank) 0.45f else 1f)
                .accentFill(c, CircleShape)
                .clickable(role = Role.Button, enabled = !(saveMode && blank)) {
                    when {
                        recordingMs != null -> onRecordSend()
                        !blank -> onSend()
                        else -> onMicTap()
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                when {
                    saveMode -> Icons.Default.Check
                    sendMode -> Icons.AutoMirrored.Filled.Send
                    else -> Icons.Default.Mic
                },
                contentDescription = when {
                    saveMode -> "Save edit"
                    sendMode -> "Send"
                    else -> "Record voice message"
                },
                tint = c.onAccent,
            )
        }
    }
}

@Composable
private fun RecordingBar(ms: Long, onCancel: () -> Unit) {
    val c = LocalChatColors.current
    val pulse = rememberInfiniteTransition(label = "rec")
    val alpha = pulse.animateFloat(1f, 0.2f, infiniteRepeatable(tween(700), RepeatMode.Reverse), label = "dot")
    Row(
        Modifier
            .heightIn(min = 50.dp)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) { Icon(Icons.Default.Delete, "Discard", tint = c.danger) }
        Box(
            Modifier
                .size(10.dp)
                .alpha(alpha.value)
                .background(c.danger, CircleShape)
        )
        Spacer(Modifier.width(8.dp))
        Text(MediaInfo.duration(ms), color = c.text, fontSize = 16.sp)
        Spacer(Modifier.width(12.dp))
        Text("Recording…", color = c.textSecondary, fontSize = 14.sp)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AttachSheet(
    onDismiss: () -> Unit,
    onGallery: () -> Unit,
    onCamera: () -> Unit,
    onDocument: () -> Unit,
    onAudio: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = LocalChatColors.current.surface) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 28.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            AttachItem(Icons.Default.PhotoLibrary, "Gallery") { onDismiss(); onGallery() }
            AttachItem(Icons.Default.CameraAlt, "Camera") { onDismiss(); onCamera() }
            AttachItem(Icons.AutoMirrored.Filled.InsertDriveFile, "Document") { onDismiss(); onDocument() }
            AttachItem(Icons.Default.Headphones, "Audio") { onDismiss(); onAudio() }
        }
    }
}

@Composable
private fun AttachItem(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = LocalChatColors.current
    Column(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconTile(icon, size = 56.dp, shape = CircleShape)
        Spacer(Modifier.height(6.dp))
        Text(label, color = c.text, fontSize = 13.sp)
    }
}
