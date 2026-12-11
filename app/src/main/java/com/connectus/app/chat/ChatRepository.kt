package com.connectus.app.chat

import android.content.Context
import android.net.Uri
import android.util.Log
import com.connectus.app.core.AppForeground
import com.connectus.app.core.Prefs
import com.connectus.app.data.AppDatabase
import com.connectus.app.data.Kind
import com.connectus.app.data.MessageEntity
import com.connectus.app.data.PendingOp
import com.connectus.app.data.Status
import com.connectus.app.rtc.DataLink
import com.connectus.app.service.Notifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.util.UUID
import kotlin.math.max
import kotlin.math.min

/**
 * Chat protocol over the direct link.
 *
 * Text frames are JSON: msg, fend, ack, read, typing, del, react, edit, profile, unpair.
 * Unknown frame types are ignored, so an older version simply doesn't see a newer feature.
 * Binary frames carry file bytes: [16-byte message UUID][chunk].
 * Messages are stored locally first (status PENDING) and go out as soon as the link is up.
 */
class ChatRepository(
    private val ctx: Context,
    private val db: AppDatabase,
    private val link: DataLink,
    private val prefs: Prefs,
    private val presence: Presence,
    private val notifier: Notifier,
) : DataLink.Listener {
    private val dao = db.messages()
    private val ops = db.ops()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private object LinkClosed
    private val inbound = Channel<Any>(Channel.UNLIMITED)
    private val flushTrigger = Channel<Unit>(Channel.CONFLATED)

    val mediaDir: File = File(ctx.filesDir, "media").apply { mkdirs() }

    /** Set by the chat screen while it's on screen (no notifications, auto read-receipts). */
    @Volatile var chatVisible = false
    @Volatile var hasOutbox = false
        private set

    private class Incoming(val id: String, val file: File, val out: OutputStream, val size: Long) {
        var received = 0L
        var lastPct = -1
    }

    private val transfers = HashMap<UUID, Incoming>()

    init {
        scope.launch {
            for (item in inbound) {
                try {
                    when (item) {
                        is String -> handleText(item)
                        is ByteArray -> handleBinary(item)
                        LinkClosed -> abortTransfers()
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "inbound frame failed: ${e.message}")
                }
            }
        }
        scope.launch {
            for (t in flushTrigger) {
                try {
                    flush()
                } catch (e: Exception) {
                    Log.w(TAG, "flush failed: ${e.message}")
                }
            }
        }
        scope.launch { refreshOutboxFlag() }
    }

    // ------------------------------------------------------------------ link events

    override fun onLinkOpen() {
        flushTrigger.trySend(Unit)
        scope.launch {
            link.sendText(JSONObject().put("t", "profile").put("name", prefs.myName).toString())
            if (chatVisible && AppForeground.isForeground.value) markSeen() else sendReadReceipt()
        }
    }

    override fun onLinkClosed() {
        presence.setTyping(false)
        inbound.trySend(LinkClosed)
    }

    override fun onText(text: String) {
        inbound.trySend(text)
    }

    override fun onBinary(data: ByteArray) {
        inbound.trySend(data)
    }

    // ------------------------------------------------------------------ sending

    fun sendText(text: String, replyTo: String? = null) {
        val body = text.trim()
        if (body.isEmpty()) return
        scope.launch {
            val now = System.currentTimeMillis()
            dao.upsert(
                MessageEntity(
                    id = UUID.randomUUID().toString(), fromMe = true, kind = Kind.TEXT, text = body,
                    ts = now, sortTs = now, status = Status.PENDING, replyToId = replyTo,
                )
            )
            kick()
        }
    }

    /** Photo, video, audio file or document picked from the phone. Sent in original quality. */
    fun sendMedia(uri: Uri, caption: String? = null, replyTo: String? = null) {
        scope.launch {
            val cr = ctx.contentResolver
            val name = MediaInfo.displayName(ctx, uri) ?: "file"
            val mime = cr.getType(uri) ?: MediaInfo.mimeFor(name)
            val kind = MediaInfo.kindFor(mime)
            val id = UUID.randomUUID().toString()
            val file = File(mediaDir, "$id.${MediaInfo.extension(name, mime)}")
            val copied = runCatching {
                cr.openInputStream(uri)?.use { input -> file.outputStream().use { input.copyTo(it, 256 * 1024) } }
            }.getOrNull()
            if (copied == null || file.length() == 0L) {
                file.delete()
                return@launch
            }
            if (file.length() > MAX_FILE_BYTES) {
                file.delete()
                return@launch
            }
            insertOutgoingFile(id, kind, file, name, mime, caption, replyTo)
        }
    }

    fun sendVoiceNote(file: File, durationMs: Long, replyTo: String? = null) {
        scope.launch {
            val id = UUID.randomUUID().toString()
            val target = File(mediaDir, "$id.m4a")
            if (!file.renameTo(target)) {
                file.copyTo(target, overwrite = true)
                file.delete()
            }
            insertOutgoingFile(id, Kind.AUDIO, target, "Voice message.m4a", "audio/mp4", null, replyTo, durationMs)
        }
    }

    private suspend fun insertOutgoingFile(
        id: String, kind: String, file: File, name: String, mime: String,
        caption: String?, replyTo: String?, knownDuration: Long = 0,
    ) {
        val meta = MediaInfo.probe(file, kind, File(mediaDir, "${id}_thumb.jpg"))
        val now = System.currentTimeMillis()
        dao.upsert(
            MessageEntity(
                id = id, fromMe = true, kind = kind, text = caption?.trim()?.ifEmpty { null },
                ts = now, sortTs = now, status = Status.PENDING,
                filePath = file.absolutePath, fileName = name, mime = mime, size = file.length(),
                durationMs = if (knownDuration > 0) knownDuration else meta.durationMs,
                width = meta.width, height = meta.height, thumbPath = meta.thumbPath,
                progress = 0, replyToId = replyTo,
            )
        )
        kick()
    }

    fun setTyping(on: Boolean) {
        scope.launch { link.sendText(JSONObject().put("t", "typing").put("on", on).toString()) }
    }

    fun react(id: String, emoji: String?) {
        scope.launch {
            dao.setMyReaction(id, emoji)
            ops.add(PendingOp(json = JSONObject().put("t", "react").put("id", id).put("e", emoji ?: "").toString()))
            kick()
        }
    }

    /**
     * Changes the text (or caption) of one of my messages. If the partner already has it, an
     * edit frame updates their copy; if it hasn't gone out yet, it simply goes out with the new text.
     */
    fun editMessage(id: String, newText: String) {
        val body = newText.trim()
        if (body.isEmpty()) return
        scope.launch {
            val m = dao.get(id) ?: return@launch
            if (!m.fromMe || m.deleted || m.text == null || m.text == body) return@launch
            dao.setEditedText(id, body)
            ops.add(PendingOp(json = JSONObject().put("t", "edit").put("id", id).put("x", body).toString()))
            kick()
        }
    }

    fun deleteForMe(id: String) {
        scope.launch {
            dao.get(id)?.let { deleteFiles(it) }
            dao.delete(id)
        }
    }

    fun deleteForEveryone(id: String) {
        scope.launch {
            val m = dao.get(id) ?: return@launch
            if (!m.fromMe) return@launch
            deleteFiles(m)
            dao.markDeleted(id)
            ops.add(PendingOp(json = JSONObject().put("t", "del").put("id", id).toString()))
            kick()
        }
    }

    fun clearChat() {
        scope.launch {
            dao.allFilePaths().forEach { File(it).delete() }
            mediaDir.listFiles()?.forEach { it.delete() }
            dao.clear()
            ops.clear()
            refreshOutboxFlag()
        }
    }

    /** The chat is on screen: mark everything read and tell the partner (blue ticks). */
    fun markSeen() {
        scope.launch {
            dao.markAllSeen()
            notifier.cancelMessages()
            notifier.cancelMissedCalls()
            sendReadReceipt()
        }
    }

    fun kick() {
        scope.launch {
            refreshOutboxFlag()
            if (link.state.value == DataLink.State.CONNECTED) flushTrigger.trySend(Unit)
            else if (hasOutbox) link.ensureConnected()
        }
    }

    private suspend fun refreshOutboxFlag() {
        hasOutbox = dao.outboxCount() > 0 || ops.all().isNotEmpty()
    }

    private suspend fun sendReadReceipt() {
        val upTo = dao.maxIncomingTs() ?: return
        link.sendText(JSONObject().put("t", "read").put("upTo", upTo).toString())
    }

    private suspend fun flush() {
        for (op in ops.all()) {
            if (!link.sendText(op.json)) return
            ops.remove(op.id)
        }
        for (m in dao.outbox()) {
            if (!sendMessage(m)) {
                refreshOutboxFlag()
                return
            }
        }
        refreshOutboxFlag()
    }

    private suspend fun sendMessage(m: MessageEntity): Boolean {
        val header = JSONObject()
            .put("t", "msg").put("id", m.id).put("ts", m.ts).put("k", m.kind)
            .putOpt("x", m.text).putOpt("r", m.replyToId)
        if (m.edited) header.put("ed", true)
        val file = m.filePath?.let { File(it) }
        if (m.isMedia) {
            if (file == null || !file.exists()) {
                // File was removed from this phone; nothing to send.
                dao.markDeleted(m.id)
                return true
            }
            header.put("fn", m.fileName).put("fs", file.length()).put("mi", m.mime)
                .put("du", m.durationMs).put("w", m.width).put("h", m.height)
        }
        if (!link.sendText(header.toString())) return false
        if (m.isMedia && file != null) {
            val idBytes = uuidBytes(m.id)
            val total = max(1L, file.length())
            var sent = 0L
            var lastPct = -1
            file.inputStream().buffered(256 * 1024).use { input ->
                val buf = ByteArray(CHUNK)
                while (true) {
                    val n = input.read(buf)
                    if (n <= 0) break
                    val frame = ByteArray(16 + n)
                    System.arraycopy(idBytes, 0, frame, 0, 16)
                    System.arraycopy(buf, 0, frame, 16, n)
                    if (!link.sendBinary(frame)) return false
                    sent += n
                    val pct = (sent * 100 / total).toInt()
                    if (pct >= lastPct + 3) {
                        lastPct = pct
                        dao.setProgress(m.id, min(99, pct))
                    }
                }
            }
            if (!link.sendText(JSONObject().put("t", "fend").put("id", m.id).toString())) return false
            dao.setProgress(m.id, 100)
        }
        dao.raiseStatus(m.id, Status.SENT)
        return true
    }

    // ------------------------------------------------------------------ receiving

    private suspend fun handleText(s: String) {
        val j = JSONObject(s)
        when (j.optString("t")) {
            "msg" -> onMsg(j)
            "fend" -> onFileEnd(j.getString("id"))
            "ack" -> dao.raiseStatus(j.getString("id"), Status.DELIVERED)
            "read" -> dao.markReadUpTo(j.getLong("upTo"))
            "typing" -> presence.setTyping(j.optBoolean("on"))
            "del" -> {
                val id = j.getString("id")
                val m = dao.get(id)
                if (m != null && !m.fromMe) {
                    deleteFiles(m)
                    dao.markDeleted(id)
                }
            }
            "react" -> dao.setTheirReaction(j.getString("id"), j.optString("e").ifEmpty { null })
            "edit" -> {
                val id = j.getString("id")
                val text = j.optString("x").trim()
                val m = dao.get(id)
                // Only the sender can edit, and only a message that still has text.
                if (m != null && !m.fromMe && !m.deleted && m.text != null && text.isNotEmpty() && text != m.text) {
                    dao.setEditedText(id, text)
                }
            }
            "profile" -> j.optString("name").takeIf { it.isNotBlank() }?.let {
                if (it != prefs.partnerSelfName) prefs.partnerSelfName = it
            }
            "unpair" -> prefs.partnerUnpaired = true
        }
    }

    private suspend fun onMsg(j: JSONObject) {
        val id = j.getString("id")
        val existing = dao.get(id)
        if (existing != null && (existing.progress >= 100 || existing.deleted)) {
            ack(id) // duplicate after a reconnect
            return
        }
        presence.setTyping(false)
        val kind = j.getString("k")
        val base = MessageEntity(
            id = id, fromMe = false, kind = kind,
            text = j.optString("x").ifEmpty { null },
            ts = j.getLong("ts"),
            sortTs = existing?.sortTs ?: System.currentTimeMillis(),
            status = Status.UNSEEN,
            replyToId = j.optString("r").ifEmpty { null },
            edited = j.optBoolean("ed"),
        )
        if (kind == Kind.IMAGE || kind == Kind.VIDEO || kind == Kind.AUDIO || kind == Kind.FILE) {
            val name = j.optString("fn", "file").replace(Regex("[/\\\\:*?\"<>|]"), "_").take(120)
            val mime = j.optString("mi").ifEmpty { MediaInfo.mimeFor(name) }
            val size = j.optLong("fs")
            if (size > MAX_FILE_BYTES) return
            val file = File(mediaDir, "$id.${MediaInfo.extension(name, mime)}")
            val uuid = UUID.fromString(id)
            transfers.remove(uuid)?.let { runCatching { it.out.close() } }
            transfers[uuid] = Incoming(id, file, BufferedOutputStream(FileOutputStream(file), 256 * 1024), size)
            dao.upsert(
                base.copy(
                    filePath = file.absolutePath, fileName = name, mime = mime, size = size,
                    durationMs = j.optLong("du"), width = j.optInt("w"), height = j.optInt("h"),
                    progress = 0,
                )
            )
        } else {
            dao.upsert(base)
            ack(id)
            onNewIncoming()
        }
    }

    private suspend fun handleBinary(b: ByteArray) {
        if (b.size < 16) return
        val bb = ByteBuffer.wrap(b, 0, 16)
        val uuid = UUID(bb.long, bb.long)
        val t = transfers[uuid] ?: return
        t.out.write(b, 16, b.size - 16)
        t.received += b.size - 16
        val pct = (t.received * 100 / max(1L, t.size)).toInt()
        if (pct >= t.lastPct + 3) {
            t.lastPct = pct
            dao.setProgress(t.id, min(99, pct))
        }
    }

    private suspend fun onFileEnd(id: String) {
        val t = transfers.remove(UUID.fromString(id)) ?: return
        t.out.close()
        val m = dao.get(id) ?: return
        val meta = MediaInfo.probe(t.file, m.kind, File(mediaDir, "${id}_thumb.jpg"))
        dao.upsert(
            m.copy(
                progress = 100,
                size = t.file.length(),
                width = if (m.width > 0) m.width else meta.width,
                height = if (m.height > 0) m.height else meta.height,
                durationMs = if (m.durationMs > 0) m.durationMs else meta.durationMs,
                thumbPath = meta.thumbPath ?: m.thumbPath,
            )
        )
        ack(id)
        onNewIncoming()
    }

    private fun abortTransfers() {
        transfers.values.forEach { runCatching { it.out.close() } }
        transfers.clear()
    }

    private fun ack(id: String) {
        link.sendText(JSONObject().put("t", "ack").put("id", id).toString())
    }

    private suspend fun onNewIncoming() {
        if (chatVisible && AppForeground.isForeground.value) {
            markSeen()
        } else {
            notifier.showMessages(dao.unseenIncoming().filter { it.kind != Kind.CALL })
        }
    }

    private fun deleteFiles(m: MessageEntity) {
        m.filePath?.let { File(it).delete() }
        m.thumbPath?.let { File(it).delete() }
    }

    private fun uuidBytes(id: String): ByteArray {
        val u = UUID.fromString(id)
        return ByteBuffer.allocate(16).putLong(u.mostSignificantBits).putLong(u.leastSignificantBits).array()
    }

    companion object {
        private const val TAG = "Chat"
        private const val CHUNK = 60 * 1024
        const val MAX_FILE_BYTES = 2L * 1024 * 1024 * 1024
    }
}
