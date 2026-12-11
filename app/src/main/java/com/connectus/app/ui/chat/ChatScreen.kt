package com.connectus.app.ui.chat

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryAlert
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PhoneInTalk
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.connectus.app.Engine
import com.connectus.app.Graph
import com.connectus.app.chat.MediaInfo
import com.connectus.app.chat.VoicePlayer
import com.connectus.app.chat.VoiceRecorder
import com.connectus.app.data.MessageEntity
import com.connectus.app.net.Signaling
import com.connectus.app.ui.call.CallActivity
import com.connectus.app.ui.common.AppBar
import com.connectus.app.ui.common.AppMenu
import com.connectus.app.ui.common.AppMenuDivider
import com.connectus.app.ui.common.AppMenuItem
import com.connectus.app.ui.common.Avatar
import com.connectus.app.ui.common.IconTile
import com.connectus.app.ui.common.PhoneAccess
import com.connectus.app.ui.common.Reminder
import com.connectus.app.ui.common.Time
import com.connectus.app.ui.common.toast
import com.connectus.app.ui.theme.LocalChatColors
import com.connectus.app.ui.theme.card
import com.connectus.app.ui.theme.page
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.abs
import kotlin.math.sign

private sealed interface Item {
    val key: String

    data class Msg(val m: MessageEntity, val grouped: Boolean) : Item {
        override val key get() = m.id
    }

    data class Day(val label: String, val after: String) : Item {
        override val key get() = "day-$after"
    }

    data object Notice : Item {
        override val key get() = "notice"
    }
}

/** The emoji picker opened from a held message's reaction bar. */
private sealed interface EmojiSheet {
    /** + on the bar: react to [m] with any emoji. */
    data class React(val m: MessageEntity) : EmojiSheet

    /** A quick reaction held on the bar: swap it for another. */
    data class Swap(val index: Int) : EmojiSheet
}

private var askedNotificationPermission = false

private fun Context.granted(p: String) =
    ContextCompat.checkSelfPermission(this, p) == PackageManager.PERMISSION_GRANTED

@Composable
fun ChatScreen(onOpenSettings: () -> Unit, onOpenImage: (String) -> Unit) {
    val ctx = LocalContext.current
    val c = LocalChatColors.current
    val chat = Graph.chat
    val prefs = Graph.prefs
    val presence = Graph.presence
    val scope = rememberCoroutineScope()

    val version by prefs.changes.collectAsStateWithLifecycle()
    val partnerName = remember(version) { prefs.partnerDisplayName }
    val partnerPhoto = remember(version) { prefs.partnerPhotoPath }
    val partnerUnpaired = remember(version) { prefs.partnerUnpaired }
    val quickReactions = remember(version) { prefs.quickReactions }

    var limit by remember { mutableIntStateOf(400) }
    val messagesFlow = remember(limit) { Graph.db.messages().observeRecent(limit) }
    val messages by messagesFlow.collectAsStateWithLifecycle(emptyList())
    val byId = remember(messages) { messages.associateBy { it.id } }
    val items = remember(messages) { buildItems(messages) }

    val typing by presence.partnerTyping.collectAsStateWithLifecycle()
    val active by presence.partnerActive.collectAsStateWithLifecycle()
    val lastSeen by presence.partnerLastSeen.collectAsStateWithLifecycle()
    val sig by Graph.signaling.state.collectAsStateWithLifecycle()
    val failures by Graph.link.failures.collectAsStateWithLifecycle()

    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var replyTo by remember { mutableStateOf<MessageEntity?>(null) }
    // Editing one of my messages: the composer holds its text until it's saved or cancelled.
    // What was being typed before is put aside and comes back afterwards.
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }
    var textBeforeEdit by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue()) }
    var replyBeforeEdit by remember { mutableStateOf<MessageEntity?>(null) }
    var highlighted by remember { mutableStateOf<String?>(null) }
    var showAttach by remember { mutableStateOf(false) }
    var emojiSheet by remember { mutableStateOf<EmojiSheet?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var confirmRepair by remember { mutableStateOf(false) }
    var resumeTick by remember { mutableIntStateOf(0) }
    val listState = rememberLazyListState()

    // ---- visibility: read receipts, no notifications while looking at the chat ----
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> {
                    chat.chatVisible = true
                    chat.markSeen()
                    resumeTick++
                }
                Lifecycle.Event.ON_PAUSE -> chat.chatVisible = false
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            chat.chatVisible = false
        }
    }

    // Load older messages when scrolled near the top.
    LaunchedEffect(listState, items.size) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }
            .collect { last -> if (last >= items.size - 8 && messages.size >= limit) limit += 400 }
    }
    // Follow new messages when already at the bottom (or when I sent it).
    val newest = messages.firstOrNull()
    LaunchedEffect(newest?.id) {
        if (newest != null && (listState.firstVisibleItemIndex <= 2 || newest.fromMe)) listState.animateScrollToItem(0)
    }

    // ---- typing indicator (outgoing) ----
    var lastTypingSent by remember { mutableLongStateOf(0L) }
    LaunchedEffect(text.text, editingId) {
        // Changing an old message isn't typing a new one, so editing doesn't show "typing…".
        if (text.text.isNotEmpty() && editingId == null) {
            val now = System.currentTimeMillis()
            if (now - lastTypingSent > 3_000) {
                lastTypingSent = now
                chat.setTyping(true)
            }
            delay(4_000)
            lastTypingSent = 0
            chat.setTyping(false)
        } else if (lastTypingSent != 0L) {
            lastTypingSent = 0
            chat.setTyping(false)
        }
    }

    // ---- voice notes ----
    val recorder = remember { VoiceRecorder(ctx) }
    var recordingSince by remember { mutableStateOf<Long?>(null) }
    var recordingMs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(recordingSince) {
        while (recordingSince != null) {
            recordingMs = System.currentTimeMillis() - (recordingSince ?: break)
            delay(200)
        }
    }
    DisposableEffect(Unit) { onDispose { recorder.cancel() } }

    // ---- replying and editing open the keyboard, ready to type ----
    val composerFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(replyTo?.id, editingId) {
        // While recording or unpaired there's no text field to focus.
        if ((replyTo != null || editingId != null) && recordingSince == null && !partnerUnpaired) {
            composerFocus.requestFocus()
            keyboard?.show()
        }
    }

    fun startEdit(m: MessageEntity) {
        if (editingId == null) {
            textBeforeEdit = text
            replyBeforeEdit = replyTo
        }
        replyTo = null
        editingId = m.id
        val old = m.text.orEmpty()
        text = TextFieldValue(old, selection = TextRange(old.length))
    }
    fun endEdit() {
        editingId = null
        text = textBeforeEdit
        replyTo = replyBeforeEdit
        textBeforeEdit = TextFieldValue()
        replyBeforeEdit = null
    }
    // The message went away while being edited (deleted on either phone, or the chat was cleared).
    val editing = editingId?.let { byId[it] }
    LaunchedEffect(editingId, editing == null, editing?.deleted) {
        val id = editingId ?: return@LaunchedEffect
        val m = Graph.db.messages().get(id)
        if (m == null || m.deleted) endEdit()
    }
    BackHandler(enabled = editingId != null) { endEdit() }

    // ---- permissions and pickers ----
    var pendingCallVideo by remember { mutableStateOf<Boolean?>(null) }
    fun launchCall(video: Boolean) {
        if (Graph.calls.ui.value.inCall) {
            ctx.startActivity(Intent(ctx, CallActivity::class.java))
            return
        }
        Graph.calls.startCall(video && ctx.granted(Manifest.permission.CAMERA))
        ctx.startActivity(Intent(ctx, CallActivity::class.java))
    }
    val callPermissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        val video = pendingCallVideo ?: return@rememberLauncherForActivityResult
        pendingCallVideo = null
        if (ctx.granted(Manifest.permission.RECORD_AUDIO)) launchCall(video)
        else ctx.toast("Calls need microphone permission")
    }
    fun call(video: Boolean) {
        if (partnerUnpaired) return
        val needed = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            if (video) add(Manifest.permission.CAMERA)
        }.filterNot { ctx.granted(it) }
        if (needed.isEmpty()) launchCall(video) else {
            pendingCallVideo = video
            callPermissions.launch(needed.toTypedArray())
        }
    }

    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) ctx.toast("Tap the mic again to record")
    }
    fun startRecording() {
        if (!ctx.granted(Manifest.permission.RECORD_AUDIO)) {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
            return
        }
        VoicePlayer.stop()
        val f = File(ctx.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
        if (recorder.start(f)) {
            recordingMs = 0
            recordingSince = System.currentTimeMillis()
        } else ctx.toast("Couldn't start recording")
    }
    fun stopRecording(send: Boolean) {
        if (send) {
            val result = recorder.stop()
            if (result != null) chat.sendVoiceNote(result.first, result.second, replyTo?.id)
            else ctx.toast("Hold on a little longer to record")
            replyTo = null
        } else recorder.cancel()
        recordingSince = null
    }

    val pickMedia = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(20)) { uris ->
        uris.forEachIndexed { i, uri -> chat.sendMedia(uri, replyTo = if (i == 0) replyTo?.id else null) }
        replyTo = null
    }
    val pickDocs = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        uris.forEach { chat.sendMedia(it) }
    }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    val takePicture = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) chat.sendMedia(uri, replyTo = replyTo?.id)
        replyTo = null
    }
    fun openCamera() {
        val dir = File(ctx.cacheDir, "camera").apply { mkdirs() }
        val file = File(dir, "IMG_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", file)
        cameraUri = uri
        takePicture.launch(uri)
    }
    val cameraPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) openCamera() else ctx.toast("Camera permission is needed to take photos")
    }
    fun camera() {
        if (ctx.granted(Manifest.permission.CAMERA)) openCamera() else cameraPermission.launch(Manifest.permission.CAMERA)
    }

    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 && !askedNotificationPermission &&
            !ctx.granted(Manifest.permission.POST_NOTIFICATIONS)
        ) {
            askedNotificationPermission = true
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // ---- reminders: what the phone doesn't allow yet. A closed card stays hidden; Settings shows them all. ----
    val hiddenReminders = remember(version) { prefs.hiddenReminders }
    val notificationsOk = remember(resumeTick) { PhoneAccess.notifications(ctx) }
    val fullScreenOk = remember(resumeTick) { PhoneAccess.fullScreenAlerts(ctx) }
    val backgroundOk = remember(resumeTick) { PhoneAccess.background(ctx) }
    val relayNeeded = failures >= 3 && !Graph.rtc.hasTurn && sig == Signaling.State.CONNECTED && lastSeen > 0
    val reminder = listOfNotNull(
        Reminder.Notifications.takeUnless { notificationsOk },
        Reminder.FullScreen.takeUnless { fullScreenOk },
        Reminder.Background.takeUnless { backgroundOk },
        Reminder.Relay.takeIf { relayNeeded },
    ).firstOrNull { it.id !in hiddenReminders }

    val currentItems by rememberUpdatedState(items)
    val callRef = rememberUpdatedState<(Boolean) -> Unit> { video -> call(video) }
    val actions = remember {
        BubbleActions(
            onOpenImage = onOpenImage,
            onOpenFile = { m -> m.filePath?.let { MediaInfo.openExternally(ctx, it, m.mime) } },
            onQuoteClick = { id ->
                scope.launch {
                    val index = currentItems.indexOfFirst { it.key == id }
                    if (index >= 0) {
                        listState.animateScrollToItem(index)
                        highlighted = id
                        delay(1_200)
                        highlighted = null
                    }
                }
            },
            onReply = {
                if (editingId != null) endEdit()
                replyTo = it
            },
            onReact = { m, e -> chat.react(m.id, e) },
            onMoreReactions = { m -> emojiSheet = EmojiSheet.React(m) },
            onChangeQuickReaction = { i -> emojiSheet = EmojiSheet.Swap(i) },
            onCopy = { m ->
                ctx.getSystemService(ClipboardManager::class.java)
                    .setPrimaryClip(ClipData.newPlainText("message", m.text.orEmpty()))
                if (Build.VERSION.SDK_INT < 33) ctx.toast("Copied")
            },
            onEdit = { m -> startEdit(m) },
            onDeleteForMe = { chat.deleteForMe(it.id) },
            onDeleteForEveryone = { chat.deleteForEveryone(it.id) },
            onCallBack = { video -> callRef.value(video) },
        )
    }

    val subtitle = when {
        partnerUnpaired -> "not connected"
        sig != Signaling.State.CONNECTED -> "connecting…"
        typing -> "typing…"
        active -> "online"
        lastSeen > 0 -> Time.lastSeen(ctx, lastSeen)
        else -> "tap here for settings"
    }

    val partnerOnline = !partnerUnpaired && sig == Signaling.State.CONNECTED && (active || typing)

    Column(
        Modifier
            .fillMaxSize()
            .page(c)
            .background(rememberLoveDoodles(c.doodle))
    ) {
        // ---- top bar ----
        AppBar {
            Row(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(30.dp))
                    .clickable(onClickLabel = "Open settings", onClick = onOpenSettings)
                    .padding(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box {
                    Avatar(partnerName, partnerPhoto, 42.dp)
                    if (partnerOnline) {
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .size(13.dp)
                                .border(2.dp, c.surface, CircleShape)
                                .padding(2.dp)
                                .background(c.online, CircleShape)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        partnerName, color = c.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        subtitle, color = if (typing && !partnerUnpaired) c.primary else c.textSecondary, fontSize = 13.sp,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(onClick = { call(video = true) }) { Icon(Icons.Default.Videocam, "Video call", tint = c.text) }
            IconButton(onClick = { call(video = false) }) { Icon(Icons.Default.Call, "Voice call", tint = c.text) }
            Box {
                IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "More", tint = c.text) }
                AppMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    AppMenuItem("Settings", Icons.Default.Settings, onClick = { menuOpen = false; onOpenSettings() })
                    AppMenuDivider()
                    AppMenuItem("Clear chat", Icons.Default.DeleteSweep, danger = true, onClick = { menuOpen = false; confirmClear = true })
                }
            }
        }

        // ---- banners ----
        val callUi by Graph.calls.ui.collectAsStateWithLifecycle()
        if (callUi.inCall) {
            Banner(Icons.Default.PhoneInTalk, "Tap to return to your call", "Return") {
                ctx.startActivity(Intent(ctx, CallActivity::class.java))
            }
        }
        when {
            partnerUnpaired -> Banner(
                Icons.Default.LinkOff, "$partnerName removed this connection on their phone.", "Pair again",
            ) { confirmRepair = true }

            // Keyed so the next reminder starts with a fresh swipe after one is closed.
            reminder != null -> key(reminder) {
                ReminderBanner(reminder, partnerName, onOpenSettings) {
                    prefs.hiddenReminders = prefs.hiddenReminders + reminder.id
                    ctx.toast("Hidden. You can change this anytime in Settings › ${reminder.settingsSection}")
                }
            }
        }

        // ---- messages ----
        BoxWithConstraints(Modifier.weight(1f)) {
            val bubbleMax = maxWidth * 0.82f
            LazyColumn(
                state = listState,
                reverseLayout = true,
                modifier = Modifier.fillMaxSize(),
            ) {
                items(items, key = { it.key }, contentType = { it::class }) { item ->
                    when (item) {
                        is Item.Msg -> MessageRow(
                            m = item.m,
                            quoted = item.m.replyToId?.let { byId[it] },
                            partnerName = partnerName,
                            grouped = item.grouped,
                            highlighted = highlighted == item.m.id,
                            maxWidth = bubbleMax,
                            canReply = !partnerUnpaired,
                            quickReactions = quickReactions,
                            actions = actions,
                        )
                        is Item.Day -> DateChip(item.label)
                        Item.Notice -> EncryptionNotice()
                    }
                }
            }
            val showJump by remember { derivedStateOf { listState.firstVisibleItemIndex > 4 } }
            if (showJump) {
                SmallFloatingActionButton(
                    onClick = { scope.launch { listState.animateScrollToItem(0) } },
                    containerColor = c.surface,
                    contentColor = c.textSecondary,
                    shape = CircleShape,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(12.dp),
                ) { Icon(Icons.Default.KeyboardArrowDown, "Jump to latest") }
            }
        }

        // ---- composer ----
        Column(
            Modifier
                .navigationBarsPadding()
                .imePadding()
        ) {
            if (partnerUnpaired) {
                Text(
                    "You can't send messages until you pair again.",
                    color = c.textSecondary,
                    fontSize = 13.sp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            } else {
                when {
                    editing != null -> EditPreview(editing) { endEdit() }
                    else -> replyTo?.let { ReplyPreview(it, partnerName) { replyTo = null } }
                }
                Composer(
                    text = text,
                    onTextChange = { text = it },
                    focusRequester = composerFocus,
                    editing = editingId != null,
                    recordingMs = if (recordingSince != null) recordingMs else null,
                    onSend = {
                        val id = editingId
                        if (id != null) {
                            chat.editMessage(id, text.text)
                            endEdit()
                        } else {
                            chat.sendText(text.text, replyTo?.id)
                            text = TextFieldValue()
                            replyTo = null
                            chat.setTyping(false)
                        }
                    },
                    onAttach = { showAttach = true },
                    onCamera = { camera() },
                    onMicTap = { startRecording() },
                    onRecordCancel = { stopRecording(send = false) },
                    onRecordSend = { stopRecording(send = true) },
                )
            }
        }
    }

    if (showAttach) {
        AttachSheet(
            onDismiss = { showAttach = false },
            onGallery = {
                pickMedia.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo))
            },
            onCamera = { camera() },
            onDocument = { pickDocs.launch(arrayOf("*/*")) },
            onAudio = { pickDocs.launch(arrayOf("audio/*")) },
        )
    }

    when (val sheet = emojiSheet) {
        is EmojiSheet.React -> EmojiPickerSheet(title = "React with any emoji", onDismiss = { emojiSheet = null }) { e ->
            if (e != sheet.m.myReaction) chat.react(sheet.m.id, e)
        }
        is EmojiSheet.Swap -> QuickReactionSheet(sheet.index, onDismiss = { emojiSheet = null })
        null -> Unit
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("Clear this chat?") },
            text = { Text("All messages, photos and files will be deleted from this phone. Your partner's copy is not affected.") },
            confirmButton = {
                TextButton(onClick = { confirmClear = false; chat.clearChat() }) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancel") } },
        )
    }

    if (confirmRepair) {
        AlertDialog(
            onDismissRequest = { confirmRepair = false },
            title = { Text("Erase and pair again?") },
            text = { Text("This erases the chat and keys on this phone so you can pair again from scratch.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRepair = false
                    Engine.unpairAndWipe(ctx)
                }) { Text("Erase", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmRepair = false }) { Text("Cancel") } },
        )
    }
}

private fun buildItems(messages: List<MessageEntity>): List<Item> {
    val out = ArrayList<Item>(messages.size + 16)
    for (i in messages.indices) {
        val m = messages[i]
        val older = messages.getOrNull(i + 1)
        val sameDay = older != null && Time.sameDay(m.sortTs, older.sortTs)
        val grouped = sameDay && older!!.fromMe == m.fromMe && older.kind != "call" && m.kind != "call"
        out += Item.Msg(m, grouped)
        if (!sameDay) out += Item.Day(Time.dayLabel(m.sortTs), m.id)
    }
    out += Item.Notice
    return out
}

/** A card asking for something the phone doesn't allow yet. [onHide] runs when it is swiped away or closed with ✕. */
@Composable
private fun ReminderBanner(r: Reminder, partnerName: String, onOpenSettings: () -> Unit, onHide: () -> Unit) {
    val ctx = LocalContext.current
    val (icon, text, action) = when (r) {
        Reminder.Notifications -> Triple(
            Icons.Default.Notifications, "Turn on notifications so you never miss a message or call.", "Turn on",
        )
        Reminder.FullScreen -> Triple(
            Icons.Default.PhoneInTalk, "Allow full-screen alerts so incoming calls ring like a phone call.", "Allow",
        )
        Reminder.Background -> Triple(
            Icons.Default.BatteryAlert,
            "Let Connect Us run in the background so calls reach you even when the app is closed.",
            "Allow",
        )
        Reminder.Relay -> Triple(
            Icons.Default.Router,
            "Can't open a direct connection to $partnerName right now. Some mobile networks block direct links; adding a TURN relay in Settings fixes this.",
            "Settings",
        )
    }
    Banner(icon, text, action, onClose = onHide) {
        when (r) {
            Reminder.Notifications -> PhoneAccess.openNotifications(ctx)
            Reminder.FullScreen -> PhoneAccess.openFullScreenAlerts(ctx)
            Reminder.Background -> PhoneAccess.openBackground(ctx)
            Reminder.Relay -> onOpenSettings()
        }
    }
}

/** Pull a closable banner this far sideways (as a share of its width), or fling it, to send it away. */
private const val SwipeAwayAt = 0.4f
private val FlingAway = 600.dp

/** A banner with [onClose] can also be swiped away either way; a short pull springs back. */
@Composable
private fun Banner(
    icon: ImageVector,
    text: String,
    action: String,
    onClose: (() -> Unit)? = null,
    onAction: () -> Unit,
) {
    val c = LocalChatColors.current
    val density = LocalDensity.current
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableIntStateOf(0) }
    val close by rememberUpdatedState(onClose)
    val drag = rememberDraggableState { offset += it }
    Row(
        Modifier
            .fillMaxWidth()
            .then(
                if (onClose == null) Modifier
                else Modifier
                    .onSizeChanged { width = it.width }
                    .graphicsLayer {
                        translationX = offset
                        alpha = if (width > 0) 1f - (abs(offset) / width).coerceAtMost(1f) else 1f
                    }
                    .draggable(
                        drag,
                        Orientation.Horizontal,
                        onDragStopped = { velocity ->
                            val flung = abs(velocity) > with(density) { FlingAway.toPx() } && sign(velocity) == sign(offset)
                            if (width > 0 && (abs(offset) > width * SwipeAwayAt || flung)) {
                                animate(offset, sign(offset) * width, animationSpec = tween(160)) { v, _ -> offset = v }
                                close?.invoke()
                            } else {
                                animate(offset, 0f, velocity) { v, _ -> offset = v }
                            }
                        },
                    )
            )
            .padding(start = 10.dp, end = 10.dp, top = 10.dp)
            .card(c, RoundedCornerShape(16.dp))
            .clickable(onClick = onAction)
            .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconTile(icon, size = 36.dp, shape = CircleShape)
        Spacer(Modifier.width(12.dp))
        Text(text, color = c.text, fontSize = 13.5.sp, modifier = Modifier.weight(1f), lineHeight = 18.sp)
        TextButton(onClick = onAction) { Text(action, color = c.primary, fontWeight = FontWeight.SemiBold) }
        if (onClose != null) {
            IconButton(onClick = onClose) {
                Icon(Icons.Default.Close, "Dismiss", tint = c.textSecondary, modifier = Modifier.size(18.dp))
            }
        }
    }
}
