package com.orbin.ui.keyboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.orbin.ui.text.isolateLtr
import com.orbin.ui.text.userText
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.TextRoles
import com.orbin.ui.tokens.OrbinMetrics
import com.orbin.ui.tokens.UiScheme

object KeyboardSampleTags {
    const val LIST = "keyboard-list"
    const val ROW = "keyboard-row"
}

/**
 * One column of rows with the keyboard focus ring on the middle row. There is no detail pane:
 * a 600 dp window is the phone layout, and a wider window stays one column until a screen owns
 * a real second pane.
 */
@Composable
fun KeyboardFocusSample(
    titles: List<String>,
    modifier: Modifier = Modifier,
) {
    val mode = remember { KeyboardMode().also { it.key() } }
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    CompositionLocalProvider(LocalKeyboardMode provides mode) {
        FocusColumn(titles, modifier, scheme, roles)
    }
}

@Composable
private fun FocusColumn(
    titles: List<String>,
    modifier: Modifier,
    scheme: UiScheme,
    roles: TextRoles,
) {
    Column(
        modifier
            .fillMaxSize()
            .background(scheme.ground)
            .testTag(KeyboardSampleTags.LIST),
    ) {
        titles.forEachIndexed { index, title ->
            val selected = index == 1
            BasicText(
                text = title,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.EDGE.dp)
                        .keyboardFocusRing(selected)
                        .heightIn(min = OrbinMetrics.ROW_GENERIC_MIN.dp)
                        .background(if (selected) scheme.raised else scheme.surface)
                        .padding(OrbinMetrics.SCREEN.dp)
                        .testTag(KeyboardSampleTags.ROW + index),
                style = roles.title.userText().copy(color = scheme.text),
            )
        }
    }
}

/** A right-to-left title whose address stays left-to-right. */
fun keyboardRtlTitle(): String = "דיון ${"https://example.com/orbin".isolateLtr()}"
