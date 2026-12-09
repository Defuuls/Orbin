package com.orbin.feature.settings.sites

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.orbin.core.model.ProviderId
import com.orbin.domain.sites.SiteListMessages
import com.orbin.domain.sites.SiteListState
import com.orbin.feature.settings.R
import com.orbin.provider.api.EngineKind
import com.orbin.uinext.components.ReaderIcons

/** "Your sites": add a site by its address, pick its engine when asked, and remove sites. */
@Composable
fun SitesScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SitesViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    com.orbin.uisync.theme.ReaderTheme {
        SitesContent(
            state = state,
            onBack = onBack,
            onAdd = viewModel::add,
            onPick = viewModel::pick,
            onCancelChoice = viewModel::cancelChoice,
            onRemove = viewModel::remove,
            onInputChanged = viewModel::clearMessage,
            modifier = modifier,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SitesContent(
    state: SiteListState,
    onBack: () -> Unit,
    onAdd: (String) -> Unit,
    onPick: (EngineKind) -> Unit,
    onCancelChoice: () -> Unit,
    onRemove: (ProviderId) -> Unit,
    onInputChanged: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var input by rememberSaveable { mutableStateOf("") }
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.sites_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(ReaderIcons.Back, contentDescription = stringResource(R.string.sites_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).testTag("sites-list"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "add") {
                AddSiteForm(
                    input = input,
                    adding = state.adding,
                    onInput = {
                        input = it
                        onInputChanged()
                    },
                    onAdd = { onAdd(input) },
                )
            }
            state.message?.let { message ->
                item(key = "message") {
                    Text(
                        message,
                        modifier =
                            Modifier
                                .padding(horizontal = 16.dp)
                                .semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            state.choice?.let { choice ->
                item(key = "choice") { EngineChoice(choice.engines, onPick, onCancelChoice) }
            }
            item(key = "added-heading") { SectionHeading(stringResource(R.string.sites_added_section)) }
            if (state.sites.isEmpty()) {
                item(key = "none") {
                    Text(
                        stringResource(R.string.sites_none),
                        modifier = Modifier.padding(horizontal = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(state.sites, key = { it.id.value }) { site ->
                SiteRow(
                    title = site.host,
                    subtitle =
                        if (site.readable) {
                            SiteListMessages.engineName(site.engine)
                        } else {
                            stringResource(R.string.sites_unreadable)
                        },
                    actionLabel = stringResource(R.string.sites_remove),
                    actionDescription = stringResource(R.string.sites_remove_description, site.host),
                    onAction = { onRemove(site.id) },
                )
            }
            if (state.removedHosts.isNotEmpty()) {
                item(key = "removed-heading") {
                    Column {
                        SectionHeading(stringResource(R.string.sites_removed_section))
                        Text(
                            stringResource(R.string.sites_removed_hint),
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                items(state.removedHosts, key = { "removed:$it" }) { host ->
                    SiteRow(
                        title = host,
                        subtitle = null,
                        actionLabel = stringResource(R.string.sites_add_again),
                        actionDescription = null,
                        enabled = !state.adding,
                        onAction = { onAdd(host) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AddSiteForm(
    input: String,
    adding: Boolean,
    onInput: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.sites_intro), style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = input,
                onValueChange = onInput,
                modifier = Modifier.weight(1f).testTag("site-address"),
                label = { Text(stringResource(R.string.sites_address_label)) },
                placeholder = { Text(stringResource(R.string.sites_address_hint)) },
                singleLine = true,
                enabled = !adding,
                keyboardOptions =
                    KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Go,
                        autoCorrectEnabled = false,
                    ),
                keyboardActions = KeyboardActions(onGo = { if (!adding && input.isNotBlank()) onAdd() }),
            )
            Button(
                onClick = onAdd,
                enabled = !adding && input.isNotBlank(),
                colors =
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    ),
            ) {
                Text(stringResource(R.string.sites_add))
            }
        }
        if (adding) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primaryContainer,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text(stringResource(R.string.sites_adding), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun EngineChoice(
    engines: List<EngineKind>,
    onPick: (EngineKind) -> Unit,
    onCancel: () -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.sites_choose_engine), style = MaterialTheme.typography.bodyMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            engines.forEach { engine ->
                OutlinedButton(onClick = { onPick(engine) }) { Text(SiteListMessages.engineName(engine)) }
            }
            TextButton(onClick = onCancel) { Text(stringResource(R.string.sites_cancel)) }
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Column {
        HorizontalDivider()
        Text(
            text,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}

@Composable
private fun SiteRow(
    title: String,
    subtitle: String?,
    actionLabel: String,
    actionDescription: String?,
    onAction: () -> Unit,
    enabled: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            subtitle?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        TextButton(
            onClick = onAction,
            enabled = enabled,
            modifier = actionDescription?.let { Modifier.semantics { contentDescription = it } } ?: Modifier,
        ) {
            Text(actionLabel)
        }
    }
}
