package com.orbin.presentation.archive

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.orbin.core.common.result.DataError
import com.orbin.core.common.result.OrbinResult
import com.orbin.domain.archive.ArchivedThread
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Offers an archived copy, then loads it only after the reader asks.
 * The archive stays off until [lookup] is called, and this model does not call it from [init].
 */
class ArchiveViewModel(
    private val board: String,
    private val number: Long,
    private val hostName: String,
    private val lookup: ArchiveLookup,
) : ViewModel() {
    private val states = MutableStateFlow<ArchiveState>(ArchiveState.Offer(board, number, hostName))
    private var reading: Job? = null

    val state: StateFlow<ArchiveState> = states.asStateFlow()

    override fun onCleared() {
        reading?.cancel()
    }

    fun onIntent(intent: ArchiveIntent) {
        when (intent) {
            ArchiveIntent.LookUp, ArchiveIntent.Retry -> lookUp()
        }
    }

    @Suppress("TooGenericExceptionCaught")
    private fun lookUp() {
        if (reading?.isActive == true) return
        states.value = ArchiveState.Loading
        reading =
            viewModelScope.launch {
                try {
                    states.value = present(lookup.lookup(board, number))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    if (states.value is ArchiveState.Loading) {
                        states.value = ArchiveState.Failed(DataError.Offline(failure).toArchiveFailure())
                    }
                } finally {
                    if (states.value is ArchiveState.Loading) {
                        states.value = ArchiveState.Failed(DataError.Offline().toArchiveFailure())
                    }
                }
            }
    }

    private fun present(result: OrbinResult<ArchivedThread>): ArchiveState =
        when (result) {
            is OrbinResult.Success -> projectArchive(result.data)
            is OrbinResult.Failure -> ArchiveState.Failed(result.error.toArchiveFailure())
        }
}

internal fun projectArchive(archived: ArchivedThread): ArchiveState.Copy {
    val thread = archived.thread
    val posts =
        thread.allPosts.map { post ->
            ArchivePost(
                id = post.id.value,
                author =
                    post.poster.name
                        .orEmpty()
                        .trim(),
                body = post.comment.plainText(),
            )
        }
    return ArchiveState.Copy(
        host = archived.host,
        board = thread.key.board.value,
        number = thread.key.thread.value,
        title = thread.subject.orEmpty().trim(),
        posts = posts,
    )
}
