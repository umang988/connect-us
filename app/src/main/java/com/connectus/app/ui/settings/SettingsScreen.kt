package com.connectus.app.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connectus.app.BuildConfig
import com.connectus.app.Engine
import com.connectus.app.Graph
import com.connectus.app.chat.MediaInfo
import com.connectus.app.core.AppForeground
import com.connectus.app.core.Crypto
import com.connectus.app.ui.common.Avatar
import com.connectus.app.ui.common.toast
import com.connectus.app.ui.theme.LocalChatColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

private enum class Dialog { MyName, PartnerName, Quality, Turn, Safety, Clear, Unpair }

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalChatColors.current
    val prefs = Graph.prefs
    val scope = rememberCoroutineScope()
    val version by prefs.changes.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }

    val partnerName = remember(version) { prefs.partnerDisplayName }
    val photo = remember(version) { prefs.partnerPhotoPath }
    val batteryOk = remember(resumeTick) {
        ctx.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(ctx.packageName)
    }
    var storage by remember { mutableStateOf("…") }
    androidx.compose.runtime.LaunchedEffect(version) {
        storage = withContext(Dispatchers.IO) {
            MediaInfo.humanSize(File(ctx.filesDir, "media").walkBottomUp().filter { it.isFile }.sumOf { it.length() })
        }
    }

    val pickPhoto = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch {
            val path = withContext(Dispatchers.IO) { savePartnerPhoto(ctx, uri) }
            if (path != null) {
                prefs.partnerPhotoPath?.let { old -> if (old != path) File(old).delete() }
                prefs.partnerPhotoPath = path
            } else ctx.toast("Couldn't use that photo")
        }
    }

    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = c.topBar, shadowElevation = 2.dp) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .height(60.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.onTopBar) }
                    Text("Settings", color = c.onTopBar, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
            ) {
                // ---- partner card ----
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box {
                        Avatar(partnerName, photo, 112.dp, Modifier.clickable {
                            pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        })
                        Surface(
                            color = c.accent, shape = CircleShape,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .size(34.dp),
                            onClick = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.CameraAlt, "Change photo", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(partnerName, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Paired · end-to-end encrypted · direct",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp,
                    )
                }
                HorizontalDivider()

                Section("Profile")
                Item(Icons.Default.Person, "Your name", prefs.myName.ifBlank { "Not set" }) { dialog = Dialog.MyName }
                Item(Icons.Default.Favorite, "Partner's name", "$partnerName · only shown on this phone") { dialog = Dialog.PartnerName }

                Section("Privacy & security")
                Toggle(
                    Icons.Default.Fingerprint, "App lock", "Ask for fingerprint, face or screen lock to open",
                    remember(version) { prefs.appLock },
                ) { on ->
                    if (on) AppForeground.unlock()
                    prefs.appLock = on
                }
                Toggle(
                    Icons.Default.Screenshot, "Block screenshots", "Also hides the chat in the recent apps screen",
                    remember(version) { prefs.blockScreenshots },
                ) { prefs.blockScreenshots = it }
                Toggle(
                    Icons.Default.VisibilityOff, "Hide message text in notifications", "Shows \"New message\" instead",
                    remember(version) { prefs.hideNotificationContent },
                ) { prefs.hideNotificationContent = it }
                val serviceHidden = remember(resumeTick) { Graph.notifier.isServiceNotificationHidden() }
                Toggle(
                    Icons.Default.NotificationsOff, "Hide the always-on notification",
                    if (serviceHidden) "Hidden. Messages and calls still arrive"
                    else "Tap, then turn off \"Background connection\". Messages and calls still arrive",
                    serviceHidden,
                ) {
                    runCatching { ctx.startActivity(Graph.notifier.serviceChannelSettingsIntent()) }
                        .onFailure {
                            ctx.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                            )
                        }
                }
                Item(Icons.Default.Security, "Security code", "Compare with your partner's phone to confirm no one is in between") {
                    dialog = Dialog.Safety
                }

                Section("Calls")
                Item(
                    Icons.Default.HighQuality, "Video quality",
                    when (remember(version) { prefs.videoQuality }) {
                        1080 -> "Full HD 1080p (best)"
                        720 -> "HD 720p"
                        else -> "Data saver 480p"
                    },
                ) { dialog = Dialog.Quality }
                Item(
                    Icons.Default.Router, "TURN relay",
                    remember(version) { prefs.turnUrl }.ifBlank { "Not set: only needed if calls can't connect on some networks" },
                ) { dialog = Dialog.Turn }
                Toggle(
                    Icons.Default.Wifi, "Relay-only calls",
                    if (remember(version) { prefs.turnUrl.isNotBlank() }) "Route calls through your TURN relay to hide your IP address"
                    else "Set a TURN relay first",
                    remember(version) { prefs.relayOnly },
                    enabled = remember(version) { prefs.turnUrl.isNotBlank() },
                ) { prefs.relayOnly = it }

                Section("Reliability")
                Item(
                    Icons.Default.BatteryChargingFull, "Background activity",
                    if (batteryOk) "Allowed: calls ring even when the app is closed" else "Restricted: tap to allow, so calls can reach you",
                ) {
                    runCatching {
                        if (!batteryOk) ctx.startActivity(
                            Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${ctx.packageName}"))
                        ) else ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
                Item(Icons.Default.Notifications, "Notifications", "Sounds, pop-ups and call alerts") {
                    ctx.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    )
                }
                Item(
                    Icons.Default.NotificationsOff, "Doorbell server", prefs.brokerUrl.removePrefix("ssl://") +
                        " · only carries encrypted \"knock\" messages, never chats or calls",
                ) {}

                Section("Storage")
                Item(Icons.Default.SdStorage, "Media on this phone", storage) {}
                Item(Icons.Default.DeleteSweep, "Clear chat", "Delete all messages and files from this phone") { dialog = Dialog.Clear }
                Item(
                    Icons.Default.DeleteForever, "Unpair and erase everything",
                    "Removes the connection, keys, messages and files", danger = true,
                ) { dialog = Dialog.Unpair }

                Section("How it works")
                Row(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                    Icon(Icons.Default.Info, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(16.dp))
                    Text(
                        "Your phones talk to each other directly using WebRTC. Messages, photos, voice notes and calls are " +
                            "encrypted on your phone and decrypted only on your partner's phone (DTLS / SRTP).\n\n" +
                            "To find each other, the phones send tiny encrypted \"knock\" messages through a public " +
                            "relay (the doorbell server). It can't read them and keeps nothing.\n\n" +
                            "Because nothing is stored on a server, messages sent while your partner is offline wait on " +
                            "your phone (clock icon) and are delivered the moment both phones are online.\n\n" +
                            "Version ${BuildConfig.VERSION_NAME}",
                        color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp, lineHeight = 19.sp,
                    )
                }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    when (dialog) {
        Dialog.MyName -> TextDialog("Your name", prefs.myName, onDismiss = { dialog = null }) {
            if (it.isNotBlank()) prefs.myName = it
        }
        Dialog.PartnerName -> TextDialog("Partner's name", prefs.partnerName.ifBlank { prefs.partnerSelfName }, onDismiss = { dialog = null }) {
            prefs.partnerName = it
        }
        Dialog.Quality -> QualityDialog(prefs.videoQuality, onDismiss = { dialog = null }) { prefs.videoQuality = it }
        Dialog.Turn -> TurnDialog(onDismiss = { dialog = null })
        Dialog.Safety -> SafetyDialog(onDismiss = { dialog = null })
        Dialog.Clear -> ConfirmDialog(
            "Clear this chat?", "All messages, photos and files will be deleted from this phone.", "Clear",
            onDismiss = { dialog = null },
        ) { Graph.chat.clearChat() }
        Dialog.Unpair -> ConfirmDialog(
            "Unpair and erase everything?",
            "This removes the connection with $partnerName and erases every message, photo and key on this phone. You'll need to pair again with the QR code.",
            "Erase",
            onDismiss = { dialog = null },
        ) { Engine.unpairAndWipe(ctx) }
        null -> Unit
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        color = LocalChatColors.current.accent,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 6.dp),
    )
}

@Composable
private fun Item(icon: ImageVector, title: String, subtitle: String, danger: Boolean = false, onClick: () -> Unit) {
    val tint = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
        }
    }
}

@Composable
private fun Toggle(
    icon: ImageVector, title: String, subtitle: String, checked: Boolean,
    enabled: Boolean = true, onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled) { onChange(!checked) }
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(20.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp)
            Text(subtitle, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, lineHeight = 17.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked, onCheckedChange = onChange, enabled = enabled,
            colors = SwitchDefaults.colors(checkedTrackColor = LocalChatColors.current.accent),
        )
    }
}

@Composable
private fun TextDialog(title: String, initial: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var value by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(value = value, onValueChange = { value = it.take(40) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        },
        confirmButton = { TextButton(onClick = { onSave(value.trim()); onDismiss() }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun QualityDialog(current: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val options = listOf(
        1080 to "Full HD 1080p (best quality)",
        720 to "HD 720p (uses less data)",
        480 to "Data saver 480p",
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Video call quality") },
        text = {
            Column {
                options.forEach { (q, label) ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = current == q) { onPick(q); onDismiss() }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == q, onClick = { onPick(q); onDismiss() })
                        Text(label)
                    }
                }
                Text(
                    "The call automatically adapts if the network gets slow.",
                    fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun TurnDialog(onDismiss: () -> Unit) {
    val prefs = Graph.prefs
    var url by remember { mutableStateOf(prefs.turnUrl) }
    var user by remember { mutableStateOf(prefs.turnUser) }
    var pass by remember { mutableStateOf(prefs.turnPass) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("TURN relay") },
        text = {
            Column {
                Text(
                    "Most of the time your phones connect directly. Some mobile networks block that; a TURN relay then " +
                        "forwards the already-encrypted call and message data (it can't decrypt or store it). " +
                        "Use your own server (e.g. coturn) or a TURN service. Set the same relay on both phones.",
                    fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(url, { url = it }, label = { Text("turn:host:3478 (comma-separate several)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(user, { user = it }, label = { Text("Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(pass, { pass = it }, label = { Text("Password") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            TextButton(onClick = {
                prefs.turnUrl = url
                prefs.turnUser = user
                prefs.turnPass = pass
                if (url.isBlank()) prefs.relayOnly = false
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun SafetyDialog(onDismiss: () -> Unit) {
    val prefs = Graph.prefs
    val mine = prefs.myPublicKey
    val theirs = prefs.partnerPublicKey
    val code = remember { if (mine != null && theirs != null) Crypto.safetyNumber(mine, theirs) else null }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Security code") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "If this code matches the one on ${prefs.partnerDisplayName}'s phone, your connection is end-to-end encrypted with no one in between.",
                    fontSize = 13.sp, lineHeight = 18.sp,
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    code ?: "Not available",
                    fontFamily = FontFamily.Monospace, fontSize = 18.sp, lineHeight = 28.sp,
                    textAlign = TextAlign.Center, letterSpacing = 1.sp,
                )
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
    )
}

@Composable
private fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = {
            TextButton(onClick = { onDismiss(); onConfirm() }) { Text(action, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** Downscale to 512px, apply EXIF rotation, store privately. */
private fun savePartnerPhoto(ctx: Context, uri: Uri): String? = runCatching {
    val dir = File(ctx.filesDir, "profile").apply { mkdirs() }
    val tmp = File(dir, "tmp")
    ctx.contentResolver.openInputStream(uri)?.use { input -> tmp.outputStream().use { input.copyTo(it) } } ?: return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(tmp.absolutePath, bounds)
    var sample = 1
    while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 512) sample *= 2
    var bmp = BitmapFactory.decodeFile(tmp.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
    val rotation = when (ExifInterface(tmp.absolutePath).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
        else -> 0f
    }
    if (rotation != 0f) {
        bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(rotation) }, true)
    }
    val out = File(dir, "partner_${System.currentTimeMillis()}.jpg")
    out.outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 90, it) }
    tmp.delete()
    out.absolutePath
}.getOrNull()
