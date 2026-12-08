package com.orbin.provider.testing

import java.io.File

/**
 * Compares [actual] with the golden file at [path] (relative to the module, which is the test
 * working directory). Run with `ORBIN_WRITE_GOLDEN=1` to (re)write the file instead; review the
 * diff before committing it, since the golden file is the specification.
 */
object GoldenText {
    fun assertMatches(
        path: String,
        actual: String,
    ) {
        val file = File(path)
        if (System.getenv("ORBIN_WRITE_GOLDEN") == "1") {
            file.parentFile?.mkdirs()
            file.writeText(actual)
            return
        }
        check(file.exists()) { "Golden file $path is missing; run the test once with ORBIN_WRITE_GOLDEN=1" }
        val expected = file.readText()
        if (expected != actual) {
            val expectedLines = expected.lines()
            val actualLines = actual.lines()
            val first =
                expectedLines.indices.firstOrNull {
                    it >= actualLines.size ||
                        expectedLines[it] != actualLines[it]
                }
            throw AssertionError(
                "Output differs from $path at line ${(first ?: expectedLines.size) + 1}:\n" +
                    "expected: ${first?.let(expectedLines::getOrNull)}\n" +
                    "actual:   ${first?.let(actualLines::getOrNull) ?: actualLines.getOrNull(expectedLines.size)}",
            )
        }
    }

    /** One block per input: the input with control characters escaped, then [render] of it. */
    fun corpus(
        inputs: List<String>,
        render: (String) -> String,
    ): String =
        inputs.joinToString(separator = "\n\n", postfix = "\n") { input ->
            "IN  ${input.escaped()}\nOUT ${render(input).escaped()}"
        }

    private fun String.escaped(): String = replace("\\", "\\\\").replace("\r", "\\r").replace("\n", "\\n")
}
