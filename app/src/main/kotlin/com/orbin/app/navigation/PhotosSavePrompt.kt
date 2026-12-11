package com.orbin.app.navigation

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.orbin.app.R
import com.orbin.platform.SaveResult
import com.orbin.ui.chrome.OrbinSheet
import com.orbin.ui.theme.LocalScheme
import com.orbin.ui.theme.LocalTextRoles
import com.orbin.ui.theme.touchTarget
import com.orbin.ui.tokens.OrbinMetrics

/**
 * The ask-before-Photos prompt. Nothing is copied to the system gallery until the reader confirms.
 */
@Composable
internal fun PhotosSavePrompt(
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val scheme = LocalScheme.current
    val roles = LocalTextRoles.current
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(scheme.scrim)
                .clickable(onClick = onDismiss),
        )
        OrbinSheet(onDismiss = onDismiss, modifier = Modifier.align(Alignment.BottomCenter)) {
            BasicText(
                text = stringResource(R.string.photos_save_title),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp),
                style = roles.header.copy(color = scheme.text),
            )
            BasicText(
                text = stringResource(R.string.photos_save_message),
                modifier = Modifier.padding(horizontal = OrbinMetrics.SCREEN.dp, vertical = OrbinMetrics.INSET.dp),
                style = roles.body.copy(color = scheme.muted),
            )
            Row(
                Modifier.fillMaxWidth().padding(horizontal = OrbinMetrics.SCREEN.dp),
                horizontalArrangement = Arrangement.spacedBy(OrbinMetrics.INSET.dp, Alignment.End),
            ) {
                PromptLabel(stringResource(R.string.photos_save_cancel), scheme.muted, onDismiss)
                PromptLabel(stringResource(R.string.photos_save_confirm), scheme.accentText, onConfirm)
            }
        }
    }
}

@Composable
private fun PromptLabel(
    label: String,
    color: Color,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .touchTarget()
            .heightIn(min = OrbinMetrics.BUTTON_PRIMARY.dp)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = OrbinMetrics.SCREEN.dp),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(text = label, style = LocalTextRoles.current.label.copy(color = color))
    }
}

internal fun Context.reportLibrarySave(result: SaveResult) {
    if (result is SaveResult.Failed) {
        Toast.makeText(this, getString(R.string.library_save_failed), Toast.LENGTH_SHORT).show()
    }
}
