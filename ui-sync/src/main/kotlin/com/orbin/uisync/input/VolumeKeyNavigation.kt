package com.orbin.uisync.input

import android.view.KeyEvent

/**
 * Lets the open thread take the volume keys for stepping between posts. The activity forwards
 * volume key events here; while no screen has registered a handler, or the handler declines,
 * the keys change the volume as usual.
 */
object VolumeKeyNavigation {
    /** Called with +1 for volume down (next) and -1 for volume up (previous); true when handled. */
    @Volatile
    private var handler: ((Int) -> Boolean)? = null

    /** Registers [step]; the returned function unregisters it, unless another handler replaced it. */
    fun register(step: (Int) -> Boolean): () -> Unit {
        handler = step
        return { if (handler === step) handler = null }
    }

    /** True when the key was consumed, so the activity must not pass it on. */
    fun onKeyEvent(event: KeyEvent): Boolean {
        val direction =
            when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> 1
                KeyEvent.KEYCODE_VOLUME_UP -> -1
                else -> return false
            }
        val current = handler ?: return false
        // Key-up and repeats of a press we took are swallowed too, so the volume doesn't change.
        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) current(direction)
        return true
    }
}
