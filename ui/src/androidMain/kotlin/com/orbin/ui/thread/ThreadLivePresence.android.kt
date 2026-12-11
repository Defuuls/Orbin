package com.orbin.ui.thread

import androidx.compose.runtime.Composable

/** Android hosts watch the activity's resumed state themselves. Composition is enough here. */
@Composable
internal actual fun rememberThreadForeground(): Boolean = true
