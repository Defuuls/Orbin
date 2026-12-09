package com.orbin.ui.archive

import com.orbin.core.common.result.DataError
import com.orbin.presentation.archive.ArchiveErrorKind
import com.orbin.presentation.archive.ArchiveFailure
import com.orbin.ui.resources.Res
import com.orbin.ui.resources.archive_error_not_found
import com.orbin.ui.resources.archive_error_offline
import com.orbin.ui.resources.archive_error_parse
import com.orbin.ui.resources.archive_error_rate_limited
import com.orbin.ui.resources.archive_error_rate_limited_wait
import com.orbin.ui.resources.archive_error_server
import com.orbin.ui.resources.archive_error_server_code
import com.orbin.ui.resources.archive_error_timeout
import com.orbin.ui.resources.archive_error_unknown
import org.jetbrains.compose.resources.StringResource

/**
 * Every [DataError] maps to a string in `strings_archives.xml`. There is no else, and the
 * exception message is not read.
 */
fun DataError.toArchiveResource(): StringResource =
    when (this) {
        is DataError.Offline -> Res.string.archive_error_offline
        is DataError.Timeout -> Res.string.archive_error_timeout
        is DataError.NotFound -> Res.string.archive_error_not_found
        is DataError.RateLimited ->
            if (retryAfterSeconds != null) {
                Res.string.archive_error_rate_limited_wait
            } else {
                Res.string.archive_error_rate_limited
            }
        is DataError.Server ->
            if (code != 0) Res.string.archive_error_server_code else Res.string.archive_error_server
        is DataError.Parse -> Res.string.archive_error_parse
        is DataError.Unknown -> Res.string.archive_error_unknown
    }

/** The sentence for [failure]. Same resources as [toArchiveResource], still with no else. */
fun ArchiveFailure.toArchiveResource(): StringResource =
    when (kind) {
        ArchiveErrorKind.Offline -> Res.string.archive_error_offline
        ArchiveErrorKind.Timeout -> Res.string.archive_error_timeout
        ArchiveErrorKind.NotFound -> Res.string.archive_error_not_found
        ArchiveErrorKind.RateLimited ->
            if (retryAfterSeconds != null) {
                Res.string.archive_error_rate_limited_wait
            } else {
                Res.string.archive_error_rate_limited
            }
        ArchiveErrorKind.Server ->
            if (statusCode != null) Res.string.archive_error_server_code else Res.string.archive_error_server
        ArchiveErrorKind.Parse -> Res.string.archive_error_parse
        ArchiveErrorKind.Unknown -> Res.string.archive_error_unknown
    }
