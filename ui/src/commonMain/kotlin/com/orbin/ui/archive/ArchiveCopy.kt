package com.orbin.ui.archive

import androidx.compose.runtime.Composable
import com.orbin.presentation.archive.ArchiveErrorKind
import com.orbin.presentation.archive.ArchiveFailure
import com.orbin.presentation.archive.ArchiveWaitUnit
import com.orbin.presentation.archive.archiveWait
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.archive_error_disabled
import com.orbin.ui.resources.archive_error_not_found
import com.orbin.ui.resources.archive_error_offline
import com.orbin.ui.resources.archive_error_parse
import com.orbin.ui.resources.archive_error_rate_limited
import com.orbin.ui.resources.archive_error_rate_limited_wait
import com.orbin.ui.resources.archive_error_server
import com.orbin.ui.resources.archive_error_server_code
import com.orbin.ui.resources.archive_error_timeout
import com.orbin.ui.resources.archive_error_unknown
import com.orbin.ui.resources.archive_wait_hours
import com.orbin.ui.resources.archive_wait_minutes
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The only archive error sentence. Every [ArchiveErrorKind] is a [com.orbin.core.common.result.DataError]
 * branch from [com.orbin.presentation.archive.toArchiveFailure]. Exception text is not read.
 */
@Composable
fun ArchiveFailure.sentence(): String {
    val seconds = retryAfterSeconds
    val code = statusCode
    return when (kind) {
        ArchiveErrorKind.Offline -> stringResource(Res.string.archive_error_offline)
        ArchiveErrorKind.Timeout -> stringResource(Res.string.archive_error_timeout)
        ArchiveErrorKind.NotFound -> stringResource(Res.string.archive_error_not_found)
        ArchiveErrorKind.RateLimited ->
            if (seconds != null) {
                val wait = archiveWait(seconds)
                val phrase =
                    when (wait.unit) {
                        ArchiveWaitUnit.Minutes ->
                            pluralStringResource(Res.plurals.archive_wait_minutes, wait.count, wait.count)
                        ArchiveWaitUnit.Hours ->
                            pluralStringResource(Res.plurals.archive_wait_hours, wait.count, wait.count)
                    }
                stringResource(Res.string.archive_error_rate_limited_wait, phrase)
            } else {
                stringResource(Res.string.archive_error_rate_limited)
            }
        ArchiveErrorKind.Server ->
            if (code != null) {
                stringResource(Res.string.archive_error_server_code, code.toString())
            } else {
                stringResource(Res.string.archive_error_server)
            }
        ArchiveErrorKind.Parse -> stringResource(Res.string.archive_error_parse)
        ArchiveErrorKind.Unknown -> stringResource(Res.string.archive_error_unknown)
        ArchiveErrorKind.Disabled -> stringResource(Res.string.archive_error_disabled)
    }
}
