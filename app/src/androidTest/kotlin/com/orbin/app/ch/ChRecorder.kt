package com.orbin.app.ch

import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Writes one CH recording as JSON, in the shape `qa/video-characterization/README.md` describes.
 *
 * A recording is evidence, not an assertion: scenarios record what the implementation did, and the
 * comparison against the specification happens later, in review. The file lands in the
 * instrumentation's additional test output directory, which the Android Gradle plugin copies to
 * `build/outputs/connected_android_test_additional_output/` after the run.
 */
class ChRecorder(
    private val id: String,
    private val scenario: String,
    private val subject: String,
) {
    private val inputs = JSONObject()
    private val outputs = JSONObject()
    private val timings = JSONObject()
    private val notes = JSONArray()

    fun input(
        key: String,
        value: Any?,
    ) = apply { inputs.put(key, json(value)) }

    fun output(
        key: String,
        value: Any?,
    ) = apply { outputs.put(key, json(value)) }

    fun timing(
        key: String,
        ms: Long,
    ) = apply { timings.put(key, ms) }

    fun note(text: String) = apply { notes.put(text) }

    /** Writes the recording and returns the file. */
    fun write(): File {
        val arguments = InstrumentationRegistry.getArguments()
        val root =
            JSONObject()
                .put("id", id)
                .put("scenario", scenario)
                .put("subject", subject)
                .put("commit", arguments.getString(COMMIT_ARGUMENT) ?: "unknown")
                .put("device", "${Build.MANUFACTURER} ${Build.MODEL}")
                .put("os", "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                .put("network", NETWORK_PROFILE)
                .put("inputs", inputs)
                .put("outputs", outputs)
                .put("timingsMs", timings)
                .put("notes", notes)
        val directory = outputDirectory().resolve("video-characterization").apply { mkdirs() }
        val file = directory.resolve("${id.lowercase()}-${slug(scenario)}-$subject.json")
        file.writeText(root.toString(2) + "\n")
        return file
    }

    private fun outputDirectory(): File {
        val arguments = InstrumentationRegistry.getArguments()
        arguments.getString("additionalTestOutputDir")?.let { return File(it) }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        return checkNotNull(context.getExternalFilesDir(null)) { "no external files directory" }
    }

    private fun json(value: Any?): Any =
        when (value) {
            null -> JSONObject.NULL
            is Map<*, *> -> JSONObject().also { o -> value.forEach { (k, v) -> o.put(k.toString(), json(v)) } }
            is Iterable<*> -> JSONArray().also { a -> value.forEach { a.put(json(it)) } }
            is Number, is Boolean, is String -> value
            else -> value.toString()
        }

    companion object {
        /** Passed by CI as `-Pandroid.testInstrumentationRunnerArguments.chCommit=<sha>`. */
        const val COMMIT_ARGUMENT = "chCommit"
        const val NETWORK_PROFILE = "emulator, loopback only, scripted HTTPS origin (ChOrigin)"

        private fun slug(text: String) = text.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')
    }
}
