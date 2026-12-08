package com.orbin.provider.common

import com.orbin.core.common.concurrent.FanOut
import com.orbin.core.common.concurrent.FanOutOutcome
import com.orbin.provider.api.EngineSignature
import com.orbin.provider.api.Probe
import com.orbin.provider.api.SiteAddress
import com.orbin.provider.api.SiteDetection
import com.orbin.provider.api.SiteDetector
import io.ktor.client.HttpClient
import io.ktor.client.plugins.expectSuccess
import io.ktor.client.request.prepareGet
import io.ktor.client.request.url
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.URLBuilder
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.appendPathSegments
import io.ktor.http.isSuccess
import io.ktor.http.takeFrom
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.readByteArray
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/** The largest answer detection reads. Board lists are far smaller; a site sending more is not one. */
const val MAX_DETECTION_BYTES: Int = 2 * 1024 * 1024

/**
 * Finds a site's engine by asking each engine's [EngineSignature.probes] and letting every engine
 * judge the answers.
 *
 * - Each distinct probe is fetched once, however many engines name it, and at most [maxParallel]
 *   at a time, so adding a site never bursts requests at it.
 * - The whole look takes at most [overallTimeout]; probes still out then count as unanswered.
 * - An answer is read up to [maxBytes]; a longer one counts as a wrong answer.
 * - A redirect is followed once, and only on the same host over HTTPS. One to another host is
 *   refused and reported, so a site can't send detection (or the reader) somewhere else.
 *
 * [client] must not follow redirects itself (see [withoutRedirects]); this class judges them.
 */
class HttpSiteDetector(
    private val client: HttpClient,
    private val signatures: List<EngineSignature>,
    private val maxBytes: Int = MAX_DETECTION_BYTES,
    private val overallTimeout: Duration = OVERALL_TIMEOUT,
    private val maxParallel: Int = MAX_PARALLEL_PROBES,
) : SiteDetector {
    override suspend fun detect(address: SiteAddress): SiteDetection {
        val probes = signatures.flatMap { it.probes }.distinct()
        val answers = mutableMapOf<Probe, Answer>()
        withTimeoutOrNull(overallTimeout) {
            FanOut.run(
                probes,
                maxParallel = maxParallel,
                perSiteTimeout = Duration.INFINITE,
                onOutcome = { index, outcome ->
                    answers[probes[index]] = (outcome as? FanOutOutcome.Done)?.value ?: Answer.None
                },
            ) { probe -> fetch(probeUrl(address, probe), address.host, REDIRECTS_FOLLOWED) }
        }
        return judge(probes.associateWith { answers[it] ?: Answer.None })
    }

    private fun judge(answers: Map<Probe, Answer>): SiteDetection {
        val bodies =
            answers
                .mapNotNull { (probe, answer) ->
                    (answer as? Answer.Body)?.let { probe to it.text }
                }.toMap()
        val engines = signatures.filter { it.matchesSafely(bodies) }.map { it.engine }.distinct()
        val moved = answers.values.filterIsInstance<Answer.Moved>().firstOrNull()
        return when {
            engines.size == 1 -> SiteDetection.Found(engines.single())
            engines.size > 1 -> SiteDetection.Ambiguous(engines)
            answers.values.any { it is Answer.Refused && it.botCheck } -> SiteDetection.Blocked
            moved != null -> SiteDetection.Redirected(moved.host)
            answers.values.all { it == Answer.None } -> SiteDetection.Unreachable
            else -> SiteDetection.NotAnImageboard
        }
    }

    private suspend fun fetch(
        url: Url,
        host: String,
        redirectsLeft: Int,
    ): Answer =
        try {
            val answer =
                client
                    .prepareGet {
                        url(url)
                        // Error answers are judged here (a bot check, say), not thrown.
                        expectSuccess = false
                    }.execute { response -> read(response, url, host) }
            if (answer is Answer.SameHostRedirect) {
                if (redirectsLeft > 0) fetch(answer.url, host, redirectsLeft - 1) else Answer.Refused(botCheck = false)
            } else {
                answer
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") error: Exception,
        ) {
            // No connection, a TLS failure or a broken response: the site didn't answer this probe.
            Answer.None
        }

    private suspend fun read(
        response: HttpResponse,
        url: Url,
        host: String,
    ): Answer {
        val status = response.status.value
        return when {
            status in REDIRECT_STATUSES -> redirect(response.headers[HttpHeaders.Location], url, host)
            response.status.isSuccess() -> body(response)
            // An error answer's body is never read.
            else -> Answer.Refused(botCheck = isBotCheck(response))
        }
    }

    private fun redirect(
        location: String?,
        from: Url,
        host: String,
    ): Answer {
        if (location.isNullOrBlank()) return Answer.Refused(botCheck = false)
        val target =
            try {
                URLBuilder(from).takeFrom(location).build()
            } catch (
                @Suppress("TooGenericExceptionCaught", "SwallowedException") malformed: Exception,
            ) {
                return Answer.Refused(botCheck = false)
            }
        val targetHost = target.host.lowercase()
        return when {
            // A shield that sends visitors to its own challenge page rather than answering in place.
            isBotCheckHost(targetHost) -> Answer.Refused(botCheck = true)
            targetHost != host -> Answer.Moved(targetHost)
            target.protocol != URLProtocol.HTTPS -> Answer.Refused(botCheck = false)
            else -> Answer.SameHostRedirect(target)
        }
    }

    private suspend fun body(response: HttpResponse): Answer {
        val channel = response.bodyAsChannel()
        val bytes = channel.readBuffer(maxBytes.toLong() + 1).readByteArray()
        if (bytes.size > maxBytes) {
            channel.cancel(null)
            return Answer.Refused(botCheck = false)
        }
        return Answer.Body(bytes.decodeToString())
    }

    private fun EngineSignature.matchesSafely(bodies: Map<Probe, String>): Boolean =
        try {
            matches(bodies)
        } catch (
            @Suppress("TooGenericExceptionCaught", "SwallowedException") malformed: Exception,
        ) {
            // A signature that trips over a malformed answer simply doesn't match it.
            false
        }

    /** What one probe came to. */
    private sealed interface Answer {
        data class Body(
            val text: String,
        ) : Answer

        /** An error status, or an answer that can't be one (too long, a bad redirect). */
        data class Refused(
            val botCheck: Boolean,
        ) : Answer

        /** A redirect to another host. */
        data class Moved(
            val host: String,
        ) : Answer

        data class SameHostRedirect(
            val url: Url,
        ) : Answer

        /** No answer: no connection, a failure, or out of time. */
        data object None : Answer
    }

    companion object {
        val OVERALL_TIMEOUT: Duration = 15.seconds
        const val MAX_PARALLEL_PROBES = 2
        private const val REDIRECTS_FOLLOWED = 1
        private val REDIRECT_STATUSES = setOf(301, 302, 303, 307, 308)
        private val BOT_CHECK_STATUSES = setOf(403, 429, 503)
        private val BOT_CHECK_SERVERS = listOf("cloudflare", "ddos-guard")

        /** Shields that redirect to a challenge on their own host: BasedFlare, common on jschan sites. */
        private val BOT_CHECK_HOSTS = listOf("basedflare.com")

        /** `https://{host}/{path}?{query}`: always the site's own root, always HTTPS. */
        fun probeUrl(
            address: SiteAddress,
            probe: Probe,
        ): Url =
            URLBuilder(protocol = URLProtocol.HTTPS, host = address.host)
                .apply {
                    appendPathSegments(probe.path)
                    probe.query.forEach { (name, value) -> parameters.append(name, value) }
                }.build()

        /**
         * A browser challenge rather than a real refusal: Cloudflare says so in `cf-mitigated`; other
         * shields are recognised by the server that sent the refusal.
         */
        internal fun isBotCheck(response: HttpResponse): Boolean {
            if (response.headers["cf-mitigated"].equals("challenge", ignoreCase = true)) return true
            val server = response.headers[HttpHeaders.Server].orEmpty().lowercase()
            return response.status.value in BOT_CHECK_STATUSES && BOT_CHECK_SERVERS.any { it in server }
        }

        /** [host] (lowercase) is a [BOT_CHECK_HOSTS] entry or one of its subdomains. */
        internal fun isBotCheckHost(host: String): Boolean = BOT_CHECK_HOSTS.any { host == it || host.endsWith(".$it") }

        /** [client] configured not to follow redirects, as [HttpSiteDetector] needs. */
        fun withoutRedirects(client: HttpClient): HttpClient = client.config { followRedirects = false }
    }
}
