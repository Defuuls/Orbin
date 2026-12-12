package com.orbin.ios

import com.orbin.presentation.flags.ScreenFlags

/**
 * Whether iOS shows the shared Thread screen. [ScreenFlags.THREAD] is on and Android follows it,
 * but iOS keeps the previous thread until the clean-room player brings inline video to iOS
 * (HANDOFF.md section 2.4.3, PR5 and PR6). The owner chose this over shipping the shared thread on
 * iOS with a still frame in place of inline video. When PR6 lands, return [ScreenFlags.THREAD].
 * [ScreenFlags] is not part of the framework Swift compiles against, so the iOS app calls this.
 */
fun redesignThreadEnabled(): Boolean = false
