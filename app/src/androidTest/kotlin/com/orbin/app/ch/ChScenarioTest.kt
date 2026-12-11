package com.orbin.app.ch

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.After
import org.junit.Before
import org.junit.Rule
import java.security.MessageDigest
import kotlin.random.Random

/**
 * Shared set-up for CH scenarios: a fresh Hilt graph and a fresh [ChOrigin] per test, and a loop
 * that runs the scenario once for every [ChSubject].
 *
 * Scenarios record; they do not judge. The only failures a scenario raises are harness failures
 * (the origin did not start, a recording could not be written). A behaviour the specification
 * forbids is still recorded as it happened.
 */
abstract class ChScenarioTest {
    @get:Rule
    val hilt = HiltAndroidRule(this)

    protected lateinit var origin: ChOrigin

    protected val context: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Before
    fun startOrigin() {
        hilt.inject()
        origin = ChOrigin()
    }

    @After
    fun stopOrigin() {
        origin.close()
    }

    /** Runs [scenario] against every subject, each with an empty cache that is emptied again afterwards. */
    protected fun forEachSubject(scenario: suspend (subject: ChSubject, server: ChServer) -> Unit) {
        chSubjects.forEach { subject ->
            val server = subject.server(context)
            try {
                runBlocking {
                    server.clearCache()
                    scenario(subject, server)
                }
            } finally {
                runBlocking { runCatching { server.clearCache() } }
                runCatching { server.close() }
            }
        }
    }

    /** Runs [block], giving up after [ms]. Returns the result, or null on timeout or error, plus the time taken and the error. */
    protected suspend fun <T> timed(
        ms: Long,
        block: suspend () -> T,
    ): Timed<T> {
        val started = System.nanoTime()
        var error: Throwable? = null
        val value =
            try {
                withTimeoutOrNull(ms) { block() }
            } catch (t: Throwable) {
                error = t
                null
            }
        return Timed(value, (System.nanoTime() - started) / 1_000_000, error?.let(::errorName))
    }

    data class Timed<T>(
        val value: T?,
        val elapsedMs: Long,
        /** The exception's class name only. Messages and stack traces are not recorded. */
        val error: String?,
    )

    /**
     * The exception's class name for platform and library types. A type from the implementation
     * under test is recorded only as `implementation exception`, so recordings carry no private names.
     */
    private fun errorName(error: Throwable): String {
        val name = error::class.java.name
        val public = PUBLIC_PACKAGES.any { name.startsWith(it) }
        return if (public) error::class.java.simpleName else "implementation exception"
    }

    protected fun body(
        size: Int,
        seed: Int,
    ): ByteArray = Random(seed).nextBytes(size)

    protected fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") {
            "%02x".format(it)
        }

    protected fun recorder(
        id: String,
        scenario: String,
        subject: ChSubject,
    ) = ChRecorder(id, scenario, subject.name)

    protected companion object {
        const val KIB = 1024
        const val MIB = 1024 * 1024
        private val PUBLIC_PACKAGES =
            listOf("java.", "javax.", "kotlin.", "kotlinx.", "android.", "okhttp3.", "okio.", "androidx.")
    }
}
