package com.connectus.app.ui.settings

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddReaction
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Screenshot
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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
import com.connectus.app.core.QuickReactions
import com.connectus.app.ui.chat.Emoji
import com.connectus.app.ui.chat.QuickReactionSheet
import com.connectus.app.ui.common.AppBar
import com.connectus.app.ui.common.Avatar
import com.connectus.app.ui.common.IconTile
import com.connectus.app.ui.common.PhoneAccess
import com.connectus.app.ui.common.Reminder
import com.connectus.app.ui.common.toast
import com.connectus.app.ui.theme.ChatColors
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.Lift
import com.connectus.app.ui.theme.Palette
import com.connectus.app.ui.theme.ThemeMode
import com.connectus.app.ui.theme.accentFill
import com.connectus.app.ui.theme.card
import com.connectus.app.ui.theme.chatColors
import com.connectus.app.ui.theme.fill
import com.connectus.app.ui.theme.lifted
import com.connectus.app.ui.theme.page
import com.connectus.app.update.Release
import com.connectus.app.update.UpdateState
import com.connectus.app.update.isMajorUpgrade
import com.connectus.app.update.readableNotes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

private enum class Dialog { MyName, PartnerName, Quality, Turn, Safety, Clear, Unpair }

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val c = LocalChatColors.current
    val prefs = Graph.prefs
    val scope = rememberCoroutineScope()
    val version by prefs.changes.collectAsStateWithLifecycle()
    var dialog by remember { mutableStateOf<Dialog?>(null) }
    var quickSlot by remember { mutableStateOf<QuickSlot?>(null) }
    var resumeTick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { resumeTick++ }

    val partnerName = remember(version) { prefs.partnerDisplayName }
    val photo = remember(version) { prefs.partnerPhotoPath }
    val backgroundOk = remember(resumeTick) { PhoneAccess.background(ctx) }
    val notificationsOk = remember(resumeTick) { PhoneAccess.notifications(ctx) }
    val fullScreenOk = remember(resumeTick) { PhoneAccess.fullScreenAlerts(ctx) }
    val hiddenReminders = remember(version) { prefs.hiddenReminders.mapNotNull(Reminder::of).sorted() }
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

    val changePhoto = { pickPhoto.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }

    Column(
        Modifier
            .fillMaxSize()
            .page(c)
    ) {
        AppBar {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = c.text) }
            Text("Settings", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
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
                    .padding(top = 24.dp, bottom = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    Avatar(
                        partnerName, photo, 104.dp,
                        Modifier
                            .lifted(c.cardLift, CircleShape)
                            .clip(CircleShape)
                            .clickable(onClickLabel = "Change photo", onClick = changePhoto),
                    )
                    Box(
                        Modifier
                            .align(Alignment.BottomEnd)
                            .offset(x = 6.dp, y = 6.dp)
                            .size(44.dp)
                            .accentFill(c, CircleShape)
                            .border(4.dp, c.wall, CircleShape)
                            .clickable(role = Role.Button, onClick = changePhoto),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(Icons.Default.CameraAlt, "Change photo", tint = c.onAccent, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.height(14.dp))
                Text(partnerName, color = c.text, fontSize = 24.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .background(c.chip, RoundedCornerShape(14.dp))
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Default.Lock, null, tint = c.onChip, modifier = Modifier.size(13.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Paired · end-to-end encrypted · direct", color = c.onChip, fontSize = 13.sp)
                }
            }

            Section("Profile")
            Group {
                Item(Icons.Default.Person, "Your name", prefs.myName.ifBlank { "Not set" }) { dialog = Dialog.MyName }
                RowDivider()
                Item(Icons.Default.Favorite, "Partner's name", "$partnerName · only shown on this phone") { dialog = Dialog.PartnerName }
            }

            Section("Colors")
            Group {
                ThemeModePicker(
                    current = remember(version) { ThemeMode.of(prefs.themeModeId) },
                    onPick = { prefs.themeModeId = it.id },
                )
                PalettePicker(
                    current = remember(version) { Palette.of(prefs.paletteId) },
                    onPick = { prefs.paletteId = it.id },
                )
            }

            Section("Reactions")
            Group {
                QuickReactionsEditor(
                    list = remember(version) { prefs.quickReactions },
                    onEdit = { quickSlot = QuickSlot(it) },
                    onAdd = { quickSlot = QuickSlot(null) },
                    onReset = { prefs.quickReactions = QuickReactions.Default },
                )
            }

            Section("Privacy & security")
            Group {
                Toggle(
                    Icons.Default.Fingerprint, "App lock", "Ask for fingerprint, face or screen lock to open",
                    remember(version) { prefs.appLock },
                ) { on ->
                    if (on) AppForeground.unlock()
                    prefs.appLock = on
                }
                RowDivider()
                Toggle(
                    Icons.Default.Screenshot, "Block screenshots", "Also hides the chat in the recent apps screen",
                    remember(version) { prefs.blockScreenshots },
                ) { prefs.blockScreenshots = it }
                RowDivider()
                Toggle(
                    Icons.Default.VisibilityOff, "Hide message text in notifications", "Shows \"New message\" instead",
                    remember(version) { prefs.hideNotificationContent },
                ) { prefs.hideNotificationContent = it }
                RowDivider()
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
                RowDivider()
                Item(Icons.Default.Security, "Security code", "Compare with your partner's phone to confirm no one is in between") {
                    dialog = Dialog.Safety
                }
            }

            Section("Calls")
            Group {
                Item(
                    Icons.Default.HighQuality, "Video quality",
                    when (remember(version) { prefs.videoQuality }) {
                        1080 -> "Full HD 1080p (best)"
                        720 -> "HD 720p"
                        else -> "Data saver 480p"
                    },
                ) { dialog = Dialog.Quality }
                RowDivider()
                Item(
                    Icons.Default.Router, "TURN relay",
                    remember(version) { prefs.turnUrl }.ifBlank { "Not set: only needed if calls can't connect on some networks" },
                ) { dialog = Dialog.Turn }
                RowDivider()
                Toggle(
                    Icons.Default.Wifi, "Relay-only calls",
                    if (remember(version) { prefs.turnUrl.isNotBlank() }) "Route calls through your TURN relay to hide your IP address"
                    else "Set a TURN relay first",
                    remember(version) { prefs.relayOnly },
                    enabled = remember(version) { prefs.turnUrl.isNotBlank() },
                ) { prefs.relayOnly = it }
            }

            Section("Reliability")
            Group {
                Item(
                    Icons.Default.BatteryChargingFull, "Background activity",
                    if (backgroundOk) "Allowed: calls ring even when the app is closed" else "Restricted: tap to allow, so calls can reach you",
                ) { PhoneAccess.openBackground(ctx) }
                RowDivider()
                Item(
                    Icons.Default.Notifications, "Notifications",
                    if (notificationsOk) "On: sounds, pop-ups and call alerts" else "Off: tap to turn on, so you don't miss messages or calls",
                ) { PhoneAccess.openNotifications(ctx) }
                if (Build.VERSION.SDK_INT >= 34) {
                    RowDivider()
                    Item(
                        Icons.Default.PhoneInTalk, "Full-screen call alerts",
                        if (fullScreenOk) "Allowed: incoming calls ring like a phone call"
                        else "Not allowed: tap to allow, so incoming calls fill the screen",
                    ) { PhoneAccess.openFullScreenAlerts(ctx) }
                }
                if (hiddenReminders.isNotEmpty()) {
                    RowDivider()
                    Item(
                        Icons.Default.Visibility, "Hidden chat reminders",
                        hiddenReminders.joinToString { it.label } + " · tap to show them in the chat again",
                    ) {
                        prefs.hiddenReminders = emptySet()
                        ctx.toast("Reminders will show in the chat again when something needs allowing")
                    }
                }
                RowDivider()
                Item(
                    Icons.Default.NotificationsOff, "Doorbell server", prefs.brokerUrl.removePrefix("ssl://") +
                        " · only carries encrypted \"knock\" messages, never chats or calls",
                    onClick = null,
                )
            }

            Section("Storage")
            Group {
                Item(Icons.Default.SdStorage, "Media on this phone", storage, onClick = null)
                RowDivider()
                Item(Icons.Default.DeleteSweep, "Clear chat", "Delete all messages and files from this phone") { dialog = Dialog.Clear }
                RowDivider()
                Item(
                    Icons.Default.DeleteForever, "Unpair and erase everything",
                    "Removes the connection, keys, messages and files", danger = true,
                ) { dialog = Dialog.Unpair }
            }

            Section("About")
            Group {
                if (BuildConfig.SELF_UPDATE) {
                    val updates = Graph.updates
                    androidx.compose.runtime.LaunchedEffect(Unit) { updates.refresh() }
                    val update by updates.state.collectAsStateWithLifecycle()
                    UpdateRow(update, onClick = updates::onTap)
                    RowDivider()
                }
                HowItWorks()
            }
            Spacer(Modifier.height(32.dp))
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
    quickSlot?.let { QuickReactionSheet(it.index, onDismiss = { quickSlot = null }) }
}

/** The quick reaction being changed in its picker, or a new one when [index] is null. */
private data class QuickSlot(val index: Int?)

/**
 * The emojis on the bar that opens when you hold a message. Tapping one opens the picker to swap
 * or remove it; + adds another, up to [QuickReactions.MAX].
 */
@Composable
private fun QuickReactionsEditor(list: List<String>, onEdit: (Int) -> Unit, onAdd: () -> Unit, onReset: () -> Unit) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(Icons.Default.AddReaction)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text("Quick reactions", fontSize = 16.sp, lineHeight = 22.sp, color = c.text)
            Text(
                "Shown when you hold a message. Tap one to change or remove it.",
                fontSize = 13.5.sp, color = c.textSecondary, lineHeight = 19.sp,
            )
        }
        if (list != QuickReactions.Default) {
            TextButton(onClick = onReset) { Text("Reset", color = c.primary, fontWeight = FontWeight.SemiBold) }
        }
    }
    FlowRow(
        Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val slot = RoundedCornerShape(14.dp)
        list.forEachIndexed { i, e ->
            Box(
                Modifier
                    .size(48.dp)
                    .clip(slot)
                    .background(c.alt)
                    .clickable(onClickLabel = "Change or remove", role = Role.Button) { onEdit(i) },
                contentAlignment = Alignment.Center,
            ) { Emoji(e, 26.dp) }
        }
        if (list.size < QuickReactions.MAX) {
            Box(
                Modifier
                    .size(48.dp)
                    .clip(slot)
                    .border(1.dp, c.line, slot)
                    .clickable(role = Role.Button, onClick = onAdd),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Default.Add, "Add a quick reaction", tint = c.primary, modifier = Modifier.size(22.dp)) }
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(
        title,
        color = LocalChatColors.current.primary,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .semantics { heading() }
            .padding(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 8.dp),
    )
}

/** One rounded card holding a section's rows. */
@Composable
private fun Group(content: @Composable ColumnScope.() -> Unit) {
    val c = LocalChatColors.current
    Column(
        Modifier
            .padding(horizontal = 16.dp)
            .fillMaxWidth()
            .card(c, RoundedCornerShape(20.dp)),
        content = content,
    )
}

@Composable
private fun RowDivider() {
    Box(
        Modifier
            .padding(start = 66.dp)
            .fillMaxWidth()
            .height(1.dp)
            .background(LocalChatColors.current.line)
    )
}

@Composable
private fun Item(icon: ImageVector, title: String, subtitle: String, danger: Boolean = false, onClick: (() -> Unit)?) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (danger) IconTile(icon, fill = SolidColor(c.danger.copy(alpha = 0.16f)), tint = c.danger)
        else IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 16.sp, lineHeight = 22.sp,
                color = if (danger) c.danger else c.text,
                fontWeight = if (danger) FontWeight.Medium else FontWeight.Normal,
            )
            Text(subtitle, fontSize = 13.5.sp, color = c.textSecondary, lineHeight = 19.sp)
        }
        if (onClick != null) {
            Spacer(Modifier.width(8.dp))
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = c.textSecondary, modifier = Modifier.size(20.dp))
        }
    }
}

/**
 * Looking for a new version, and fetching it, as one short line: tapping the row does the next thing (check,
 * download, install), and the "i" opens the details and what's new.
 */
@Composable
private fun UpdateRow(state: UpdateState, onClick: () -> Unit) {
    val c = LocalChatColors.current
    val current = BuildConfig.VERSION_NAME
    var open by rememberSaveable { mutableStateOf(false) }
    val release = when (state) {
        is UpdateState.Available -> state.release
        is UpdateState.Downloading -> state.release
        is UpdateState.Downloaded -> state.release
        is UpdateState.Failed -> state.release
        UpdateState.Checking, UpdateState.UpToDate -> null
    }
    val size = release?.let(::megabytes)
    val (title, subtitle, detail) = when (state) {
        UpdateState.Checking ->
            Triple("Checking for updates", "Version $current", "Looking on GitHub for a newer version…")
        UpdateState.UpToDate ->
            Triple("Check for updates", "Up to date · $current", "You have the latest version, $current.")
        is UpdateState.Available -> {
            val v = state.release.version
            val major = isMajorUpgrade(v, current)
            Triple(
                "Update available",
                if (major) "$v · both phones need it" else "Tap to update to $v",
                "Version $v is ready${size?.let { " ($it)" }.orEmpty()}. You have $current. " +
                    "Your chats and pairing stay as they are." +
                    if (major) " Your partner needs this version too, or your phones can't talk." else "",
            )
        }
        is UpdateState.Downloading -> Triple(
            "Downloading update",
            (state.progress?.let { "${(it * 100).roundToInt()}%" } ?: "Starting") + size?.let { " of $it" }.orEmpty(),
            "Getting version ${state.release.version}. Your chats and pairing stay as they are.",
        )
        is UpdateState.Downloaded -> Triple(
            "Ready to install",
            "Tap to install ${state.release.version}",
            "Tap Update on the screen Android shows. If it closed, tap Ready to install.",
        )
        is UpdateState.Failed -> Triple(
            if (state.release != null) "Update didn't download" else "Couldn't check for updates",
            "Tap to try again",
            state.message,
        )
    }
    val working = state is UpdateState.Checking || state is UpdateState.Downloading
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(enabled = !working, onClick = onClick)
            .padding(start = 16.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(Icons.Default.SystemUpdate)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                title, fontSize = 16.sp, lineHeight = 22.sp, color = c.text,
                fontWeight = if (state is UpdateState.Available) FontWeight.SemiBold else FontWeight.Normal,
            )
            Text(
                subtitle, fontSize = 13.5.sp, lineHeight = 19.sp, maxLines = 2, overflow = TextOverflow.Ellipsis,
                color = if (state is UpdateState.Failed) c.danger else c.textSecondary,
            )
        }
        if (working) {
            Spacer(Modifier.width(8.dp))
            CircularProgressIndicator(Modifier.size(18.dp), color = c.primary, strokeWidth = 2.dp)
        }
        IconButton(onClick = { open = !open }) {
            Icon(
                if (open) Icons.Filled.Info else Icons.Outlined.Info,
                if (open) "Hide update details" else "Show update details",
                tint = if (open) c.primary else c.textSecondary,
                modifier = Modifier.size(22.dp),
            )
        }
    }
    Expandable(open) {
        Text(detail, color = c.textSecondary, fontSize = 13.sp, lineHeight = 18.sp)
        if (release != null && release.notes.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("What's new", color = c.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(
                readableNotes(release.notes),
                color = c.textSecondary, fontSize = 13.sp, lineHeight = 18.sp,
                maxLines = 12, overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.height(10.dp))
        Text(
            "Updates come from the app's GitHub page. Nothing about you or your chats is sent.",
            color = c.textSecondary, fontSize = 12.sp, lineHeight = 17.sp,
        )
    }
}

/** One row that opens to explain how the app works. */
@Composable
private fun HowItWorks() {
    val c = LocalChatColors.current
    var open by rememberSaveable { mutableStateOf(false) }
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "arrow")
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .clickable(onClickLabel = if (open) "Hide" else "Show") { open = !open }
            .semantics { stateDescription = if (open) "Expanded" else "Collapsed" }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(Icons.Default.Info)
        Spacer(Modifier.width(14.dp))
        Text("How it works", fontSize = 16.sp, lineHeight = 22.sp, color = c.text, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Icon(
            Icons.Default.KeyboardArrowDown, null, tint = c.textSecondary,
            modifier = Modifier.size(22.dp).rotate(turn),
        )
    }
    Expandable(open) {
        Text(
            "Your phones talk to each other directly using WebRTC. Messages, photos, voice notes and calls are " +
                "encrypted on your phone and decrypted only on your partner's phone (DTLS / SRTP).\n\n" +
                "To find each other, the phones send tiny encrypted \"knock\" messages through a public " +
                "relay (the doorbell server). It can't read them and keeps nothing.\n\n" +
                "Because nothing is stored on a server, messages sent while your partner is offline wait on " +
                "your phone (clock icon) and are delivered the moment both phones are online.\n\n" +
                "Version ${BuildConfig.VERSION_NAME}",
            color = c.textSecondary, fontSize = 13.sp, lineHeight = 19.sp,
        )
    }
}

/** The part of a row that slides open beneath it, lined up with the row's title. */
@Composable
private fun Expandable(open: Boolean, content: @Composable ColumnScope.() -> Unit) {
    AnimatedVisibility(
        visible = open,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        Column(Modifier.padding(start = 66.dp, end = 16.dp, bottom = 16.dp), content = content)
    }
}

/** "1.6 MB", or null when GitHub did not give the size. */
private fun megabytes(release: Release): String? =
    release.apkSize.takeIf { it > 0 }?.let { String.format(Locale.ROOT, "%.1f MB", it / 1_048_576.0) }

@Composable
private fun Toggle(
    icon: ImageVector, title: String, subtitle: String, checked: Boolean,
    enabled: Boolean = true, onChange: (Boolean) -> Unit,
) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .alpha(if (enabled) 1f else 0.5f)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 16.sp, lineHeight = 22.sp, color = c.text)
            Text(subtitle, fontSize = 13.5.sp, color = c.textSecondary, lineHeight = 19.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

/** System, Light or Dark as three segments, the chosen one filled like the app's main buttons. */
@Composable
private fun ThemeModePicker(current: ThemeMode, onPick: (ThemeMode) -> Unit) {
    val c = LocalChatColors.current
    Row(
        Modifier
            .padding(start = 16.dp, end = 16.dp, top = 16.dp)
            .fillMaxWidth()
            .border(1.dp, c.line, ModeTrack)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        ThemeMode.entries.forEach { mode ->
            val selected = mode == current
            val tint = if (selected) c.onAccent else c.textSecondary
            Row(
                Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(if (selected) Modifier.accentFill(c, ModeThumb, glow = false) else Modifier.clip(ModeThumb))
                    .selectable(selected = selected, role = Role.RadioButton, onClick = { onPick(mode) })
                    .padding(horizontal = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    when (mode) {
                        ThemeMode.System -> Icons.Default.BrightnessAuto
                        ThemeMode.Light -> Icons.Default.LightMode
                        ThemeMode.Dark -> Icons.Default.DarkMode
                    },
                    null, tint = tint, modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    mode.label,
                    color = if (selected) c.onAccent else c.text,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private val ModeTrack = RoundedCornerShape(16.dp)
private val ModeThumb = RoundedCornerShape(12.dp)

/** A row of small chat previews, one per palette, drawn in each palette's own colors. */
@Composable
private fun PalettePicker(current: Palette, onPick: (Palette) -> Unit) {
    val dark = LocalChatColors.current.isDark
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .selectableGroup()
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Palette.entries.forEach { p ->
            PaletteTile(p.label, chatColors(p, dark), selected = p == current) { onPick(p) }
        }
    }
}

@Composable
private fun PaletteTile(label: String, p: ChatColors, selected: Boolean, onClick: () -> Unit) {
    val c = LocalChatColors.current
    Column(
        Modifier
            .width(80.dp)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(width = 80.dp, height = 108.dp)
                .border(2.dp, if (selected) c.primary else Color.Transparent, RoundedCornerShape(20.dp))
                .padding(4.dp)
                .clip(RoundedCornerShape(16.dp))
                .page(p)
                .border(1.dp, c.line, RoundedCornerShape(16.dp)),
        ) {
            // A tiny chat: their bubble, mine, theirs, then the message box and the mic button.
            val small = if (p.depth) Lift(p.bubbleInLift?.color ?: Color.Transparent, 6.dp, 2.dp) else null
            val glow = if (p.depth) Lift(p.accentLift?.color ?: Color.Transparent, 8.dp, 2.dp) else null
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Box(Modifier.size(38.dp, 13.dp).fill(p.bubbleIn, MiniBubbleIn, small))
                Box(Modifier.align(Alignment.End).size(42.dp, 13.dp).fill(p.bubbleOut, MiniBubbleOut, glow))
                Box(Modifier.size(28.dp, 13.dp).fill(p.bubbleIn, MiniBubbleIn, small))
            }
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(start = 6.dp, end = 6.dp, bottom = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.weight(1f).height(14.dp).fill(p.card, CircleShape, null, p.cardBorder))
                Spacer(Modifier.width(4.dp))
                Box(Modifier.size(16.dp).fill(p.accent, CircleShape, glow))
            }
            if (selected) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                        .size(18.dp)
                        .background(c.primary, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Icon(Icons.Default.Check, null, tint = c.onPrimary, modifier = Modifier.size(13.dp)) }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            color = if (selected) c.text else c.textSecondary,
            fontSize = 12.sp, lineHeight = 15.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            textAlign = TextAlign.Center, maxLines = 2,
        )
    }
}

private val MiniBubbleIn = RoundedCornerShape(topStart = 2.dp, topEnd = 7.dp, bottomEnd = 7.dp, bottomStart = 7.dp)
private val MiniBubbleOut = RoundedCornerShape(topStart = 7.dp, topEnd = 2.dp, bottomEnd = 7.dp, bottomStart = 7.dp)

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
