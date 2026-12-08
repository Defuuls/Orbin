package com.orbin.presentation.firstrun

import com.orbin.presentation.state.UiError

/** Where first run is. It opens on Home. A follow is what finishes setup. */
enum class FirstRunStep {
    Home,
    Boards,
}

/** The sheet a pill on the Home card opened. None means the card is showing, or already dismissed. */
enum class FirstRunSheet {
    None,
    Theme,
    Privacy,
}

/** Theme offered on first run. AMOLED is dark with the black ground. */
enum class FirstRunTheme {
    System,
    Light,
    Dark,
    Amoled,
}

/** Why Start did not finish. The screen maps each one to a resource. */
enum class FirstRunProblem {
    NeedFollow,
    SaveFollow,
    Finish,
}

/** A theme or privacy write failed. The control stays on the last saved value. */
enum class FirstRunSaveError {
    Theme,
    Privacy,
}

/** One site the picker can switch to. */
data class FirstRunSite(
    val id: String,
    val name: String,
)

/** A board the picker can follow. Adult boards stay visible. */
data class FirstRunBoard(
    val id: String,
    val title: String,
    val description: String,
    val adult: Boolean,
)

/** The selected site's board list. */
sealed interface FirstRunBoards {
    data object Loading : FirstRunBoards

    data class Failed(
        val error: UiError,
    ) : FirstRunBoards

    data class Ready(
        val boards: List<FirstRunBoard>,
    ) : FirstRunBoards
}

/**
 * First run. [following] is the selected site. [totalFollowing] counts every site, and only
 * boards the picker is allowed to offer. A favorite is not a follow.
 */
data class FirstRun(
    val step: FirstRunStep,
    val theme: FirstRunTheme,
    val saveHistory: Boolean,
    val strictDns: Boolean,
    val sites: List<FirstRunSite>,
    val selectedSiteId: String,
    val boards: FirstRunBoards,
    val following: Set<String>,
    val totalFollowing: Int,
    val saving: Boolean,
    val problem: FirstRunProblem?,
    val completed: Boolean,
    val browsing: Boolean,
    val sheet: FirstRunSheet = FirstRunSheet.None,
    /** The Make it yours card was dismissed, or a previous launch already offered it. */
    val choicesSeen: Boolean = false,
    val saveError: FirstRunSaveError? = null,
    /** The Home notice was closed. The sheet still shows [saveError] while it is open. */
    val saveNoticeDismissed: Boolean = false,
)

/** What the reader can do. The screen does not change state itself. */
sealed interface FirstRunIntent {
    data object RetryBoards : FirstRunIntent

    data class SelectSite(
        val id: String,
    ) : FirstRunIntent

    data class SetFollow(
        val boardId: String,
        val follow: Boolean,
    ) : FirstRunIntent

    data class SetTheme(
        val theme: FirstRunTheme,
    ) : FirstRunIntent

    data class SetSaveHistory(
        val enabled: Boolean,
    ) : FirstRunIntent

    data class SetStrictDns(
        val enabled: Boolean,
    ) : FirstRunIntent

    data object DismissChoices : FirstRunIntent

    data object OpenTheme : FirstRunIntent

    data object OpenPrivacy : FirstRunIntent

    data object CloseSheet : FirstRunIntent

    data object OpenBoards : FirstRunIntent

    data object CloseBoards : FirstRunIntent

    data object Complete : FirstRunIntent

    data object Browse : FirstRunIntent

    data object RetrySave : FirstRunIntent

    data object DismissSaveNotice : FirstRunIntent
}
