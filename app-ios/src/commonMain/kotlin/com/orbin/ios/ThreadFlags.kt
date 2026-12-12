package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags

/**
 * Whether iOS can play video inline in a thread. It stays false until the clean-room player brings
 * inline video to iOS (HANDOFF.md section 2.4.3, PR5 and PR6). Set it to true in PR6.
 */
internal const val IOS_THREAD_INLINE_VIDEO = false

/**
 * Whether iOS shows the shared Thread screen. [ScreenFlags.THREAD] is on and Android follows it
 * alone. iOS also waits for [IOS_THREAD_INLINE_VIDEO]: the owner chose to keep the previous thread
 * on iOS rather than ship the shared thread with a still frame in place of inline video.
 * [ScreenFlags] is not part of the framework Swift compiles against, so the iOS app calls this.
 */
fun redesignThreadEnabled(): Boolean = ScreenFlags.THREAD && IOS_THREAD_INLINE_VIDEO
