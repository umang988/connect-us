package com.connectus.app.core

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("connectus", Context.MODE_PRIVATE)

    private val _changes = MutableStateFlow(0)
    /** Bumps on every write so Compose screens can re-read settings. */
    val changes: StateFlow<Int> = _changes

    private fun edit(block: android.content.SharedPreferences.Editor.() -> Unit) {
        sp.edit().apply(block).apply()
        _changes.value++
    }

    val deviceId: String
        get() = sp.getString(K_DEVICE_ID, null) ?: Crypto.randomHex(16).also { id ->
            sp.edit().putString(K_DEVICE_ID, id).apply()
        }

    var myName: String
        get() = sp.getString("my_name", "") ?: ""
        set(v) = edit { putString("my_name", v.trim()) }

    var partnerName: String
        get() = sp.getString("partner_name", "") ?: ""
        set(v) = edit { putString("partner_name", v.trim()) }

    /** Name the partner gave themselves (used when I didn't set a nickname). */
    var partnerSelfName: String
        get() = sp.getString("partner_self_name", "") ?: ""
        set(v) = edit { putString("partner_self_name", v.trim()) }

    val partnerDisplayName: String
        get() = partnerName.ifBlank { partnerSelfName.ifBlank { "My Love" } }

    var partnerDeviceId: String?
        get() = sp.getString("partner_device", null)
        set(v) = edit { putString("partner_device", v) }

    var partnerPhotoPath: String?
        get() = sp.getString("partner_photo", null)
        set(v) = edit { putString("partner_photo", v) }

    var brokerUrl: String
        get() = sp.getString("broker", DEFAULT_BROKER) ?: DEFAULT_BROKER
        set(v) = edit { putString("broker", v.trim()) }

    var sessionSecret: ByteArray?
        get() = sp.getString("session", null)?.let { runCatching { KeyStoreBox.decrypt(it) }.getOrNull() }
        set(v) = edit { putString("session", v?.let { KeyStoreBox.encrypt(it) }) }

    var myPublicKey: ByteArray?
        get() = sp.getString("my_pub", null)?.unb64()
        set(v) = edit { putString("my_pub", v?.b64()) }

    var partnerPublicKey: ByteArray?
        get() = sp.getString("partner_pub", null)?.unb64()
        set(v) = edit { putString("partner_pub", v?.b64()) }

    val isPaired: Boolean
        get() = partnerDeviceId != null && sp.contains("session")

    var partnerUnpaired: Boolean
        get() = sp.getBoolean("partner_unpaired", false)
        set(v) = edit { putBoolean("partner_unpaired", v) }

    var partnerLastSeen: Long
        get() = sp.getLong("partner_last_seen", 0)
        set(v) = edit { putLong("partner_last_seen", v) }

    // ---- settings ----

    var appLock: Boolean
        get() = sp.getBoolean("app_lock", false)
        set(v) = edit { putBoolean("app_lock", v) }

    var blockScreenshots: Boolean
        get() = sp.getBoolean("block_screenshots", true)
        set(v) = edit { putBoolean("block_screenshots", v) }

    var hideNotificationContent: Boolean
        get() = sp.getBoolean("hide_notif", false)
        set(v) = edit { putBoolean("hide_notif", v) }

    /** 1080, 720 or 480 */
    var videoQuality: Int
        get() = sp.getInt("video_quality", 1080)
        set(v) = edit { putInt("video_quality", v) }

    var turnUrl: String
        get() = sp.getString("turn_url", "") ?: ""
        set(v) = edit { putString("turn_url", v.trim()) }

    var turnUser: String
        get() = sp.getString("turn_user", "") ?: ""
        set(v) = edit { putString("turn_user", v.trim()) }

    var turnPass: String
        get() = sp.getString("turn_pass", "") ?: ""
        set(v) = edit { putString("turn_pass", v) }

    /** Route media through the TURN relay only (hides each phone's IP address from the other). */
    var relayOnly: Boolean
        get() = sp.getBoolean("relay_only", false)
        set(v) = edit { putBoolean("relay_only", v) }

    /** Color palette picked in Settings (an id from ui.theme.Palette); null means the default. */
    var paletteId: String?
        get() = sp.getString("palette", null)
        set(v) = edit { putString("palette", v) }

    /** Light or dark picked in Settings (an id from ui.theme.ThemeMode); null means follow the phone. */
    var themeModeId: String?
        get() = sp.getString("theme_mode", null)
        set(v) = edit { putString("theme_mode", v) }

    /** The emojis on the bar that opens when you hold a message (see [QuickReactions]). */
    var quickReactions: List<String>
        get() = QuickReactions.decode(sp.getString("quick_reactions", null))
        set(v) = edit {
            // Storing nothing for the default set lets a later default reach phones that never changed it.
            if (v == QuickReactions.Default) remove("quick_reactions") else putString("quick_reactions", QuickReactions.encode(v))
        }

    /**
     * Chat reminders closed with ✕ or a swipe (ids from ui.common.Reminder). They stay hidden until
     * Settings › Reliability shows them again.
     */
    var hiddenReminders: Set<String>
        get() = sp.getStringSet("hidden_reminders", null).orEmpty() +
            // Versions up to 1.2 could close only the background-activity card, and kept that here.
            (if (sp.getBoolean("battery_banner_dismissed", false)) setOf("battery") else emptySet())
        set(v) = edit {
            putStringSet("hidden_reminders", v.toSet())
            remove("battery_banner_dismissed")
        }

    /** Forget the pairing and every setting except this phone's random device id. */
    fun wipe() {
        val id = deviceId
        sp.edit().clear().putString(K_DEVICE_ID, id).apply()
        _changes.value++
    }

    companion object {
        const val DEFAULT_BROKER = "ssl://broker.hivemq.com:8883"
        val ALT_BROKERS = listOf(
            "ssl://broker.hivemq.com:8883",
            "ssl://broker.emqx.io:8883",
        )
        private const val K_DEVICE_ID = "device_id"
    }
}
