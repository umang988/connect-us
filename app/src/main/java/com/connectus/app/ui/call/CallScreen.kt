package com.connectus.app.ui.call

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.CallEnd
import androidx.compose.material.icons.filled.Cameraswitch
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connectus.app.Graph
import com.connectus.app.chat.MediaInfo
import com.connectus.app.rtc.CallManager.Phase
import com.connectus.app.ui.common.Avatar
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

private val Red = Color(0xFFEA0038)
private val Green = Color(0xFF00A884)

@Composable
fun CallScreen(inPip: Boolean, onAccept: () -> Unit, onDecline: () -> Unit) {
    val calls = Graph.calls
    val ui by calls.ui.collectAsStateWithLifecycle()
    val local by calls.localVideo.collectAsStateWithLifecycle()
    val remote by calls.remoteVideo.collectAsStateWithLifecycle()
    val prefs = Graph.prefs
    val name = remember { prefs.partnerDisplayName }
    val photo = remember { prefs.partnerPhotoPath }

    var swapped by remember { mutableStateOf(false) }
    var controls by remember { mutableStateOf(true) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ui.connectedAt) {
        while (ui.connectedAt > 0) {
            now = System.currentTimeMillis()
            delay(500)
        }
    }
    // Auto-hide controls during a video call.
    LaunchedEffect(controls, ui.phase) {
        if (controls && ui.video && ui.phase == Phase.ACTIVE) {
            delay(6_000)
            controls = false
        }
    }

    val remoteVisible = ui.video && remote != null && ui.remoteCameraOn &&
        (ui.phase == Phase.ACTIVE || ui.phase == Phase.RECONNECTING)
    val localVisible = ui.video && local != null && ui.cameraOn && ui.phase != Phase.ENDED

    val big = when {
        remoteVisible && localVisible && swapped -> local
        remoteVisible -> remote
        localVisible && !inPip -> local // preview while ringing
        else -> null
    }
    val small = when {
        inPip -> null
        big === remote && localVisible -> local
        big === local && remoteVisible -> remote
        else -> null
    }

    val status = when (ui.phase) {
        Phase.OUTGOING -> if (ui.ringing) "Ringing…" else "Calling…"
        Phase.INCOMING -> if (ui.video) "Incoming video call" else "Incoming voice call"
        Phase.CONNECTING -> "Connecting…"
        Phase.ACTIVE -> MediaInfo.duration(if (ui.connectedAt > 0) now - ui.connectedAt else 0)
        Phase.RECONNECTING -> "Reconnecting…"
        Phase.ENDED -> ui.endReason ?: "Call ended"
        Phase.IDLE -> ""
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF0B3D36), Color(0xFF0B141A), Color(0xFF0B141A))))
    ) {
        if (big != null) {
            VideoRenderer(
                track = big,
                mirror = big === local && ui.frontCamera,
                overlay = false,
                modifier = Modifier
                    .fillMaxSize()
                    .clickable { controls = !controls },
            )
        }

        if (inPip) {
            if (big == null) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Avatar(name, photo, 64.dp) }
            }
            return@Box
        }

        // ---- header ----
        val showHeader = big == null || controls || ui.phase != Phase.ACTIVE
        if (showHeader) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(
                        if (big != null) Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.55f), Color.Transparent))
                        else Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                    )
                    .statusBarsPadding()
                    .padding(top = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Lock, null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("End-to-end encrypted · direct", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
                }
                if (big == null) {
                    Spacer(Modifier.height(48.dp))
                    Avatar(name, photo, 132.dp)
                    Spacer(Modifier.height(20.dp))
                } else Spacer(Modifier.height(8.dp))
                Text(name, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                Text(status, color = Color.White.copy(alpha = 0.85f), fontSize = 15.sp)
                if (ui.remoteMuted && ui.phase == Phase.ACTIVE) {
                    Spacer(Modifier.height(8.dp))
                    Row(
                        Modifier
                            .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.MicOff, null, tint = Color.White, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("$name muted", color = Color.White, fontSize = 12.sp)
                    }
                }
                if (ui.video && !ui.remoteCameraOn && ui.phase == Phase.ACTIVE) {
                    Spacer(Modifier.height(6.dp))
                    Text("Camera off", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
                }
            }
        }

        // ---- self view (draggable, tap to swap) ----
        if (small != null) {
            var drag by remember { mutableStateOf(Offset.Zero) }
            VideoRenderer(
                track = small,
                mirror = small === local && ui.frontCamera,
                overlay = true,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 12.dp, end = 12.dp)
                    .offset { IntOffset(drag.x.roundToInt(), drag.y.roundToInt()) }
                    .size(width = 108.dp, height = 168.dp)
                    .pointerInput(Unit) { detectDragGestures { change, amount -> change.consume(); drag += amount } }
                    .clickable { swapped = !swapped },
            )
        }

        // ---- controls ----
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(bottom = 28.dp)
        ) {
            if (ui.phase == Phase.INCOMING) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    LabeledButton(Icons.Default.CallEnd, "Decline", Red, size = 72, onClick = onDecline)
                    LabeledButton(
                        if (ui.video) Icons.Default.Videocam else Icons.Default.Call, "Accept", Green,
                        size = 72, onClick = onAccept,
                    )
                }
            } else if (ui.phase != Phase.ENDED && (controls || !ui.video || big == null)) {
                Surface(
                    color = Color(0xFF1F2C34).copy(alpha = 0.92f),
                    shape = RoundedCornerShape(28.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 16.dp),
                ) {
                    Row(
                        Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RoundToggle(Icons.AutoMirrored.Filled.VolumeUp, "Speaker", ui.speakerOn) { calls.toggleSpeaker() }
                        if (ui.video) {
                            RoundToggle(
                                if (ui.cameraOn) Icons.Default.Videocam else Icons.Default.VideocamOff,
                                "Camera", !ui.cameraOn,
                            ) { calls.toggleCamera() }
                            RoundToggle(Icons.Default.Cameraswitch, "Flip camera", false) { calls.switchCamera() }
                        }
                        RoundToggle(if (ui.muted) Icons.Default.MicOff else Icons.Default.Mic, "Mute", ui.muted) {
                            calls.toggleMute()
                        }
                        Surface(color = Red, shape = CircleShape, onClick = { calls.hangup() }, modifier = Modifier.size(56.dp)) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CallEnd, "End call", tint = Color.White, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundToggle(icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Surface(
        color = if (active) Color.White else Color.White.copy(alpha = 0.14f),
        shape = CircleShape,
        onClick = onClick,
        modifier = Modifier.size(52.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, label, tint = if (active) Color(0xFF111B21) else Color.White, modifier = Modifier.size(26.dp))
        }
    }
}

@Composable
private fun LabeledButton(icon: ImageVector, label: String, color: Color, size: Int, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Surface(color = color, shape = CircleShape, onClick = onClick, modifier = Modifier.size(size.dp)) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, label, tint = Color.White, modifier = Modifier.size((size * 0.45).dp))
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(label, color = Color.White, fontSize = 14.sp)
    }
}
