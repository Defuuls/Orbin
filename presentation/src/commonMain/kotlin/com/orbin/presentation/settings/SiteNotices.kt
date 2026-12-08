package com.orbin.presentation.settings

import com.orbin.domain.sites.AddSiteResult
import com.orbin.domain.sites.SiteListMessages
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection

internal fun engineCopy(engine: EngineKind): SettingsCopy =
    when (engine) {
        EngineKind.VICHAN -> SettingsCopy.ENGINE_VICHAN
        EngineKind.LYNXCHAN -> SettingsCopy.ENGINE_LYNXCHAN
        EngineKind.TINYIB -> SettingsCopy.ENGINE_TINYIB
        EngineKind.FOURCHAN -> SettingsCopy.ENGINE_FOURCHAN
        EngineKind.WAKABA -> SettingsCopy.ENGINE_WAKABA
        EngineKind.GENERIC -> SettingsCopy.ENGINE_OTHER
    }

/** Maps the site model's sentence onto a resource key. The screen never shows the sentence itself. */
internal fun noticeFor(message: String?): SettingsNotice? {
    if (message == null) return null
    added(message)?.let { return it }
    redirected(message)?.let { return it }
    return staticNotice(message)
}

private fun added(message: String): SettingsNotice? {
    val match = ADDED.matchEntire(message) ?: return null
    val engine =
        EngineKind.entries.firstOrNull { SiteListMessages.engineName(it) == match.groupValues[2] }
            ?: EngineKind.GENERIC
    return SettingsNotice.SiteAdded(match.groupValues[1], engineCopy(engine))
}

private fun redirected(message: String): SettingsNotice? {
    val match = REDIRECTED.matchEntire(message) ?: return null
    return SettingsNotice.Detail(SettingsCopy.SITE_REDIRECTED, match.groupValues[1])
}

private fun staticNotice(message: String): SettingsNotice? {
    val copy =
        when (message) {
            SiteListMessages.SAVE_FAILED -> SettingsCopy.SITE_SAVE_FAILED
            SiteListMessages.describe(AddSiteResult.BuiltIn) -> SettingsCopy.SITE_BUILT_IN
            SiteListMessages.describe(AddSiteResult.AlreadyAdded) -> SettingsCopy.SITE_ALREADY
            address(SiteAddress.Problem.EMPTY) -> SettingsCopy.SITE_EMPTY
            address(SiteAddress.Problem.NOT_HTTPS) -> SettingsCopy.SITE_NOT_HTTPS
            address(SiteAddress.Problem.HAS_CREDENTIALS) -> SettingsCopy.SITE_CREDENTIALS
            address(SiteAddress.Problem.HAS_PORT) -> SettingsCopy.SITE_PORT
            address(SiteAddress.Problem.IP_ADDRESS) -> SettingsCopy.SITE_IP
            address(SiteAddress.Problem.LOCAL_NAME) -> SettingsCopy.SITE_LOCAL
            address(SiteAddress.Problem.ONION) -> SettingsCopy.SITE_ONION
            address(SiteAddress.Problem.INVALID_NAME) -> SettingsCopy.SITE_INVALID
            detection(SiteDetection.Blocked) -> SettingsCopy.SITE_BLOCKED
            detection(SiteDetection.NotAnImageboard) -> SettingsCopy.SITE_NOT_BOARD
            detection(SiteDetection.Unreachable) -> SettingsCopy.SITE_UNREACHABLE
            else -> SettingsCopy.SITE_UNKNOWN
        }
    return SettingsNotice.Plain(copy)
}

private fun address(problem: SiteAddress.Problem): String? =
    SiteListMessages.describe(AddSiteResult.InvalidAddress(problem))

private fun detection(detection: SiteDetection): String? =
    SiteListMessages.describe(AddSiteResult.NotReadable(detection))

private val ADDED = Regex("Added (.+) \\((.+)\\)\\.")
private val REDIRECTED = Regex("This address sends you to (.+)\\. Add that address instead\\.")
