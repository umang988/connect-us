package com.connectus.app.core

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Tracks whether any of our screens is visible, and the app-lock grace period. */
object AppForeground : DefaultLifecycleObserver {
    private val _isForeground = MutableStateFlow(false)
    val isForeground: StateFlow<Boolean> = _isForeground

    private val _locked = MutableStateFlow(true)
    /** True until the user unlocks with fingerprint / PIN (only matters if App lock is on). */
    val locked: StateFlow<Boolean> = _locked
    private var backgroundedAt = 0L

    fun init() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    fun unlock() {
        _locked.value = false
    }

    override fun onStart(owner: LifecycleOwner) {
        if (backgroundedAt != 0L && System.currentTimeMillis() - backgroundedAt > LOCK_GRACE_MS) {
            _locked.value = true
        }
        _isForeground.value = true
    }

    override fun onStop(owner: LifecycleOwner) {
        backgroundedAt = System.currentTimeMillis()
        _isForeground.value = false
    }

    private const val LOCK_GRACE_MS = 60_000L
}
