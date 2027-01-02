package com.v2ray.ang.ui.chapar

import androidx.compose.ui.graphics.ImageBitmap
import com.v2ray.ang.dto.ExitCountry

/** A stored profile, reduced to what the Chapar screen needs. */
data class ChaparProfile(val guid: String, val remarks: String)

sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
    data object Disconnecting : ConnectionState

    /** Start failed. [message] is the core's own text, or null when it gave none. */
    data class Failed(val message: String?) : ConnectionState
}

/**
 * Whether the internet answers through the VPN. Only meaningful while [ConnectionState.Connected]: that state
 * alone says that the core on the phone runs, not that traffic passes (D-068).
 */
enum class TunnelHealth {
    UNKNOWN, CHECKING, OK, DEAD,

    /** Iranian sites open, foreign ones do not: Iran's own connection abroad is down (D-092). */
    IRAN_ONLY,
}

data class ChaparUiState(
    /** False until the stored profiles were read once; the screen shows nothing before that. */
    val loaded: Boolean = false,
    val profiles: List<ChaparProfile> = emptyList(),
    val selectedGuid: String? = null,
    val connection: ConnectionState = ConnectionState.Disconnected,
    val tunnel: TunnelHealth = TunnelHealth.UNKNOWN,
    val account: AccountState = AccountState.Loading,
    /** A sign-in, nickname, sign-out, or deletion request is in flight. */
    val busy: Boolean = false,
    /** The last account error, shown once on the sign-in or nickname screen. */
    val accountError: AccountError? = null,
    /** The country websites see (D-080); null until the daemon found it. Never kept or put into the report. */
    val exit: ExitCountry? = null,
    /** Speed and totals of the running connection. */
    val traffic: TrafficView = TrafficView(),
    /** The "Report a problem" text while its dialog is open; null when closed. */
    val report: String? = null,
    /** The "Apps that skip the VPN" dialog while open; null when closed. */
    val bypass: BypassState? = null,
    /** The "Send a message" dialog while open; null when closed. */
    val feedback: FeedbackState? = null,
    /** The rule against misuse, shown before the first Connect on this phone (D-073). */
    val showRules: Boolean = false,
    /** A newer version of the app, or null (D-086). */
    val update: AppUpdate? = null,
    /** What is known about our server and the phone's internet (D-089). */
    val server: ServerStatus = ServerStatus.UNKNOWN,
) {
    /**
     * The problem to name instead of "Connecting…" or "Could not connect", or null. A VPN that works is never called
     * broken: then only the connection itself is shown.
     */
    val serverProblem: ServerStatus?
        get() = server.takeIf {
            it.isProblem && when (connection) {
                ConnectionState.Connected -> tunnel == TunnelHealth.CHECKING || tunnel == TunnelHealth.DEAD
                ConnectionState.Disconnecting -> false
                else -> true
            }
        }

    val isRunning: Boolean
        get() = connection == ConnectionState.Connected || connection == ConnectionState.Disconnecting

    /** The service may hold the VPN interface: anything but a clean "not connected". */
    val mayHoldTunnel: Boolean
        get() = connection != ConnectionState.Disconnected

    /** Account actions wait while a connection is being set up or taken down. */
    val accountActionsEnabled: Boolean
        get() = connection != ConnectionState.Connecting && connection != ConnectionState.Disconnecting

    /** Connecting is allowed only for an account in good standing (or while its status is unknown). */
    val canConnect: Boolean
        get() = (account as? AccountState.SignedIn)?.info?.status.let { it == null || it == "active" }
}

sealed interface ChaparAction {
    /** Big button: connect when stopped, disconnect when running. Handled by the activity. */
    data object ToggleConnection : ChaparAction

    /** The rule before the first Connect: agree, which also connects, or close. */
    data object AcceptRules : ChaparAction
    data object CloseRules : ChaparAction

    /** "Try again" when the VPN is on but the internet does not answer through it. */
    data object RetryTunnelCheck : ChaparAction

    /** Downloads the newer version in the browser. Handled by the activity. */
    data object DownloadUpdate : ChaparAction

    /** Google sign-in (verified Gmail, D-041). Handled by the activity, which needs an Activity context. */
    data object SignIn : ChaparAction
    data class SubmitNickname(val nickname: String) : ChaparAction
    data object CancelNickname : ChaparAction
    data object SignOut : ChaparAction
    data object DeleteAccount : ChaparAction

    /** "Report a problem": open the report, copy it (handled by the activity), close it. */
    data object OpenReport : ChaparAction
    data object CopyReport : ChaparAction
    data object CloseReport : ChaparAction

    /** "Apps that skip the VPN" (D-047). */
    data object OpenBypass : ChaparAction
    data class SetBypassFilter(val text: String) : ChaparAction
    data class ToggleBypassApp(val packageName: String) : ChaparAction
    data object ClearBypass : ChaparAction
    data object SaveBypass : ChaparAction
    data object CloseBypass : ChaparAction

    /** Opens Android's VPN settings, where Always-on VPN and "Block connections without VPN" are turned on. */
    data object OpenVpnSettings : ChaparAction

    /** "Send a message" to the admin (D-056). */
    data object OpenFeedback : ChaparAction
    data class SetFeedbackKind(val kind: FeedbackKind) : ChaparAction
    data class SetFeedbackText(val text: String) : ChaparAction
    data class SetFeedbackReport(val attach: Boolean) : ChaparAction
    data object SendFeedback : ChaparAction
    data object CloseFeedback : ChaparAction

    /** The app's language (D-057): [ChaparLanguage.code]. Handled by the activity, which Android then recreates. */
    data class SetLanguage(val language: ChaparLanguage) : ChaparAction
}

/** What a message is about; [code] is what the backend stores. */
enum class FeedbackKind(val code: String) {
    PROBLEM("problem"),
    IDEA("idea"),
    OTHER("other"),
}

/** The "Send a message" dialog. */
data class FeedbackState(
    val kind: FeedbackKind = FeedbackKind.PROBLEM,
    val text: String = "",
    val attachReport: Boolean = false,
    val sending: Boolean = false,
) {
    val canSend: Boolean get() = !sending && text.isNotBlank()

    companion object {
        /** The backend's limits (backend/chapar/api.py, FeedbackIn). */
        const val MAX_TEXT = 1000
        const val MAX_REPORT = 3000

        /** A report longer than [max] keeps its newest whole lines: the latest events matter most. */
        fun trimReport(report: String, max: Int = MAX_REPORT): String {
            if (report.length <= max) return report
            val tail = report.takeLast(max)
            return tail.substringAfter('\n', tail)
        }
    }
}

/** The languages Chapar offers (D-057); [code] is upstream's Language code (AppLocaleManager). */
enum class ChaparLanguage(val code: String) {
    SYSTEM("auto"),
    ENGLISH("en"),
    PERSIAN("fa"),
    ;

    companion object {
        fun fromCode(code: String?): ChaparLanguage = entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

/** An installed app that can be chosen to skip the VPN. [icon] is loaded off the main thread, or null. */
data class InstalledApp(val packageName: String, val label: String, val icon: ImageBitmap? = null)

/** The bypass dialog: every launchable app, the chosen ones, and the search text. */
data class BypassState(
    val apps: List<InstalledApp> = emptyList(),
    val selected: Set<String> = emptySet(),
    val filter: String = "",
    val loading: Boolean = true,
) {
    val visible: List<InstalledApp>
        get() = ChaparBypass.visible(apps, selected, filter)

    /** The visible apps that skip the VPN, shown first in their own group. */
    val visibleChosen: List<InstalledApp>
        get() = visible.filter { it.packageName in selected }

    /** The other visible apps. */
    val visibleOthers: List<InstalledApp>
        get() = visible.filter { it.packageName !in selected }
}
