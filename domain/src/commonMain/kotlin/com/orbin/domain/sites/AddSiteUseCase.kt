package com.orbin.domain.sites

import com.orbin.domain.repository.UserSiteRepository
import com.orbin.provider.api.EngineKind
import com.orbin.provider.api.ProviderRegistry
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import com.orbin.provider.api.UserSite

/** What trying to add a site came to. */
sealed interface AddSiteResult {
    data class Added(
        val site: UserSite,
    ) : AddSiteResult

    /** More than one engine answered: the reader picks one, then [AddSiteUseCase.addWithEngine]. */
    data class ChooseEngine(
        val address: SiteAddress,
        val engines: List<EngineKind>,
    ) : AddSiteResult

    /** The address can't be added as typed; [problem] says why. Nothing was contacted. */
    data class InvalidAddress(
        val problem: SiteAddress.Problem,
    ) : AddSiteResult

    /** The address is one the app already reads as a built-in site. Nothing was contacted. */
    data object BuiltIn : AddSiteResult

    /** The site is already in the reader's list. Nothing was contacted. */
    data object AlreadyAdded : AddSiteResult

    /** The site was looked at, but can't be added: [detection] says what was found instead. */
    data class NotReadable(
        val detection: SiteDetection,
    ) : AddSiteResult
}

/**
 * Adds a site the reader typed: checks the address, refuses built-in sites and duplicates before
 * contacting anything, then looks at the site to find its engine and saves it.
 */
class AddSiteUseCase(
    private val registry: ProviderRegistry,
    private val sites: UserSiteRepository,
    private val detector: SiteDetector,
) {
    suspend operator fun invoke(input: String): AddSiteResult {
        val address =
            when (val parsed = SiteAddress.parse(input)) {
                is SiteAddress.Parsed.Valid -> parsed.address
                is SiteAddress.Parsed.Invalid -> return AddSiteResult.InvalidAddress(parsed.problem)
            }
        refusal(address)?.let { return it }
        return when (val detection = detector.detect(address)) {
            is SiteDetection.Found -> save(UserSite(address, detection.engine))
            is SiteDetection.Ambiguous -> AddSiteResult.ChooseEngine(address, detection.engines)
            else -> AddSiteResult.NotReadable(detection)
        }
    }

    /** Saves [address] with the [engine] the reader picked from [AddSiteResult.ChooseEngine]. */
    suspend fun addWithEngine(
        address: SiteAddress,
        engine: EngineKind,
    ): AddSiteResult = refusal(address) ?: save(UserSite(address, engine))

    private fun refusal(address: SiteAddress): AddSiteResult? {
        val builtInHosts =
            registry
                .all()
                .filter { SiteAddress.fromProviderId(it.metadata.id) == null }
                .flatMap { it.metadata.hosts }
        return when {
            address.host in builtInHosts -> AddSiteResult.BuiltIn
            registry.get(address.providerId) != null -> AddSiteResult.AlreadyAdded
            else -> null
        }
    }

    private suspend fun save(site: UserSite): AddSiteResult =
        if (sites.add(site)) AddSiteResult.Added(site) else AddSiteResult.AlreadyAdded
}
