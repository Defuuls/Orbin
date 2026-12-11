package com.orbin.presentation.settings

/** The declarative settings schema: one row per control, filtered by platform. */
object SettingsCatalog {
    fun rows(snapshot: SettingsSnapshot): List<SettingRow> {
        val device = snapshot.device
        return SettingsSection.entries.flatMap { section ->
            placed()
                .filter { it.section == section && it.platform.visibleOn(device) }
                .map { it.row(snapshot) }
        }
    }

    fun toggle(id: String): ToggleSpec? = toggles().firstOrNull { it.id == id }

    fun choice(id: String): ChoiceSpec? = choices().firstOrNull { it.id == id }

    fun text(id: String): TextSpec? = texts().firstOrNull { it.id == id }

    fun link(id: String): LinkSpec? = linkRows().firstOrNull { it.id == id }

    fun coveredFields(): Set<String> =
        (
            toggles().map { it.field } + choices().map { it.field } + texts().map { it.field } +
                actions().mapNotNull { it.field }
        ).toSet()

    fun ids(device: SettingPlatform): List<String> =
        rows(
            SettingsSnapshot(
                com.orbin.core.model
                    .AppSettings(),
                device,
            ),
        ).map {
            it.id
        }

    private fun toggles(): List<ToggleSpec> = sharedToggles() + readerToggles() + playbackRows() + platformToggles()

    private fun choices(): List<ChoiceSpec> = settingChoices() + platformChoices() + listOf(playbackScopeChoice())

    private fun texts(): List<TextSpec> = textRows()

    private fun actions(): List<ActionSpec> = actionRows()

    private fun placed(): List<Placed> =
        toggles().map { Placed.Switch(it) } +
            choices().map { Placed.Choice(it) } +
            texts().map { Placed.Text(it) } +
            actionRows().map { Placed.Action(it) } +
            infoRows().map { Placed.Info(it) } +
            linkRows().map { Placed.LinkRow(it) }
}

private sealed interface Placed {
    val section: SettingsSection
    val platform: SettingPlatform

    fun row(snapshot: SettingsSnapshot): SettingRow

    data class Switch(
        val spec: ToggleSpec,
    ) : Placed {
        override val section = spec.section
        override val platform = spec.platform

        override fun row(snapshot: SettingsSnapshot): SettingRow =
            SettingRow(
                id = spec.id,
                section = spec.section,
                label = spec.label,
                hint = spec.hint(snapshot),
                hintArg = spec.hintArg(snapshot),
                enabled = spec.enabled(snapshot),
                value = SettingValue.Switch(spec.read(snapshot)),
            )
    }

    data class Choice(
        val spec: ChoiceSpec,
    ) : Placed {
        override val section = spec.section
        override val platform = spec.platform

        override fun row(snapshot: SettingsSnapshot): SettingRow =
            SettingRow(
                id = spec.id,
                section = spec.section,
                label = spec.label,
                enabled = spec.enabled(snapshot),
                value =
                    SettingValue.Choice(
                        selected = spec.selected(snapshot),
                        options = spec.options(snapshot),
                        appDefaultIndex =
                            if (spec.id == "playbackScope") {
                                snapshot.playbackScopes.indexOfFirst { it.scope.isApp }
                            } else {
                                -1
                            },
                        trailing = spec.trailing,
                    ),
            )
    }

    data class Text(
        val spec: TextSpec,
    ) : Placed {
        override val section = spec.section
        override val platform = spec.platform

        override fun row(snapshot: SettingsSnapshot): SettingRow =
            SettingRow(
                id = spec.id,
                section = spec.section,
                label = spec.label,
                value = SettingValue.Text(spec.read(snapshot)),
            )
    }

    data class Action(
        val spec: ActionSpec,
    ) : Placed {
        override val section = spec.section
        override val platform = spec.platform

        override fun row(snapshot: SettingsSnapshot): SettingRow =
            SettingRow(
                id = spec.id,
                section = spec.section,
                label = spec.label,
                value = SettingValue.Action(spec.detail(snapshot), spec.trailing),
            )
    }

    data class LinkRow(
        val spec: LinkSpec,
    ) : Placed {
        override val section = spec.section
        override val platform = spec.platform

        override fun row(snapshot: SettingsSnapshot): SettingRow =
            SettingRow(
                id = spec.id,
                section = spec.section,
                label = spec.label,
                value = SettingValue.Link(spec.destination),
            )
    }

    data class Info(
        val spec: ActionSpec,
    ) : Placed {
        override val section = spec.section
        override val platform = spec.platform

        override fun row(snapshot: SettingsSnapshot): SettingRow =
            SettingRow(
                id = spec.id,
                section = spec.section,
                label = spec.label,
                value = SettingValue.Info(spec.detail(snapshot), spec.trailing),
            )
    }
}
