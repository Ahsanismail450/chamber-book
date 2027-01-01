package com.example.core

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState

/**
 * Prevents accidental double-taps on navigation, refresh, share, and destructive
 * actions without delaying instant visual state switches (e.g. filter/theme pills).
 */
class ClickDebouncer(private val windowMs: Long = DEFAULT_WINDOW_MS) {
    private var lastTriggerAtMs: Long = 0L

    fun tryAcquire(): Boolean {
        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerAtMs < windowMs) return false
        lastTriggerAtMs = now
        return true
    }

    companion object {
        const val DEFAULT_WINDOW_MS = 450L
    }
}

@Composable
fun rememberDebouncedClick(
    windowMs: Long = ClickDebouncer.DEFAULT_WINDOW_MS,
    onClick: () -> Unit,
): () -> Unit {
    val latestOnClick by rememberUpdatedState(onClick)
    val debouncer = remember(windowMs) { ClickDebouncer(windowMs) }
    return remember(debouncer) {
        {
            if (debouncer.tryAcquire()) {
                latestOnClick()
            }
        }
    }
}
