package com.connectus.app

import android.app.Application
import com.connectus.app.chat.ChatRepository
import com.connectus.app.chat.Presence
import com.connectus.app.core.AppForeground
import com.connectus.app.core.Prefs
import com.connectus.app.data.AppDatabase
import com.connectus.app.net.Signaling
import com.connectus.app.pairing.PairingManager
import com.connectus.app.rtc.CallManager
import com.connectus.app.rtc.DataLink
import com.connectus.app.rtc.Rtc
import com.connectus.app.service.Notifier

/** Tiny service locator: one instance of each component for the whole process. */
object Graph {
    lateinit var app: Application
        private set

    val prefs by lazy { Prefs(app) }
    val db by lazy { AppDatabase.build(app) }
    val notifier by lazy { Notifier(app, prefs) }
    val signaling by lazy { Signaling(app, prefs) }
    val rtc by lazy { Rtc(app, prefs) }
    val link by lazy { DataLink(rtc, signaling, prefs) }
    val presence by lazy { Presence(prefs, signaling) }
    val chat by lazy { ChatRepository(app, db, link, prefs, presence, notifier) }
    val calls by lazy { CallManager(app, rtc, signaling, prefs, db, notifier) }
    val pairing by lazy { PairingManager(prefs, signaling) }

    fun init(application: Application) {
        app = application
        notifier.createChannels()
        AppForeground.init()
    }
}

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Graph.init(this)
        Engine.start()
    }
}
