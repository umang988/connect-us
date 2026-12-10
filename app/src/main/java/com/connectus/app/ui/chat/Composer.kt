package com.connectus.app.ui.chat

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.connectus.app.chat.MediaInfo
import com.connectus.app.data.MessageEntity
import com.connectus.app.ui.theme.LocalChatColors

@Composable
fun ReplyPreview(m: MessageEntity, partnerName: String, onCancel: () -> Unit) {
    val c = LocalChatColors.current
    Surface(
        color = c.inputBg,
        shape = RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 60.dp),
    ) {
        Row(
            Modifier
                .padding(6.dp)
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(8.dp))
                .background(c.quoteIn),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val bar = if (m.fromMe) c.accent else Color(0xFF7F66FF)
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(bar)
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(8.dp)
            ) {
                Text(if (m.fromMe) "You" else partnerName, color = bar, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                Text(previewText(m), color = c.textSecondary, fontSize = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onCancel) { Icon(Icons.Default.Close, "Cancel reply", tint = c.textSecondary) }
        }
    }
}

@Composable
fun Composer(
    text: String,
    onTextChange: (String) -> Unit,
    recordingMs: Long?,
    onSend: () -> Unit,
    onAttach: () -> Unit,
    onCamera: () -> Unit,
    onMicTap: () -> Unit,
    onRecordCancel: () -> Unit,
    onRecordSend: () -> Unit,
) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 6.dp, end = 6.dp, top = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        Surface(
            color = c.inputBg,
            shape = RoundedCornerShape(24.dp),
            shadowElevation = 1.dp,
            modifier = Modifier.weight(1f),
        ) {
            if (recordingMs != null) {
                RecordingBar(recordingMs, onRecordCancel)
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Spacer(Modifier.width(16.dp))
                    Box(
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        if (text.isEmpty()) Text("Message", color = c.textSecondary, fontSize = 16.5.sp)
                        BasicTextField(
                            value = text,
                            onValueChange = onTextChange,
                            textStyle = TextStyle(color = c.text, fontSize = 16.5.sp),
                            cursorBrush = SolidColor(c.accent),
                            maxLines = 6,
                            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                    IconButton(onClick = onAttach) {
                        Icon(Icons.Default.AttachFile, "Attach", tint = c.textSecondary)
                    }
                    if (text.isEmpty()) {
                        IconButton(onClick = onCamera) {
                            Icon(Icons.Default.CameraAlt, "Camera", tint = c.textSecondary)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.width(6.dp))
        val sendMode = text.isNotBlank() || recordingMs != null
        Surface(
            color = c.accent,
            shape = CircleShape,
            shadowElevation = 1.dp,
            onClick = {
                when {
                    recordingMs != null -> onRecordSend()
                    text.isNotBlank() -> onSend()
                    else -> onMicTap()
                }
            },
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    if (sendMode) Icons.AutoMirrored.Filled.Send else Icons.Default.Mic,
                    contentDescription = if (sendMode) "Send" else "Record voice message",
                    tint = Color.White,
                )
            }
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
            .heightIn(min = 48.dp)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onCancel) { Icon(Icons.Default.Delete, "Discard", tint = c.missed) }
        Box(
            Modifier
                .size(10.dp)
                .alpha(alpha.value)
                .background(c.missed, CircleShape)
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
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(start = 16.dp, end = 16.dp, bottom = 28.dp, top = 4.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
        ) {
            AttachItem(Icons.Default.PhotoLibrary, "Gallery", Color(0xFFBF59CF)) { onDismiss(); onGallery() }
            AttachItem(Icons.Default.CameraAlt, "Camera", Color(0xFFD3396D)) { onDismiss(); onCamera() }
            AttachItem(Icons.AutoMirrored.Filled.InsertDriveFile, "Document", Color(0xFF5157AE)) { onDismiss(); onDocument() }
            AttachItem(Icons.Default.Headphones, "Audio", Color(0xFFF96533)) { onDismiss(); onAudio() }
        }
    }
}

@Composable
private fun AttachItem(icon: ImageVector, label: String, color: Color, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(color = color, shape = CircleShape, onClick = onClick, modifier = Modifier.size(56.dp)) {
            Box(contentAlignment = Alignment.Center) { Icon(icon, label, tint = Color.White, modifier = Modifier.size(26.dp)) }
        }
        Spacer(Modifier.height(6.dp))
        Text(label, fontSize = 13.sp)
    }
}
