package com.orbin.data.deletedarchive

import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult

/** Wraps a finished HTTP result. Callers that throw still throw. */
internal fun replying(body: suspend () -> ArchiveHttpResult): ArchiveTransport =
    ArchiveTransport { OrbinResult.Success(body()) }

/** Returns [DataError.Disabled] and does not open a connection. */
internal fun disabledArchiveTransport(): ArchiveTransport =
    ArchiveTransport { OrbinResult.Failure(DataError.Disabled()) }
