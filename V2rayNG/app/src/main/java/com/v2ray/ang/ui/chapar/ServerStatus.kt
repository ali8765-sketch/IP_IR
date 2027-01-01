package com.v2ray.ang.ui.chapar

/**
 * Why Chapar may not work right now, as far as the app can tell (D-089). When the main server is off nothing can say so,
 * therefore "the phone has internet and our server does not answer" is a state of its own.
 */
enum class ServerStatus {
    /** Not asked yet, or the answer could not be read. */
    UNKNOWN,
    ONLINE,

    /** The admin switched "under repair" on. */
    MAINTENANCE,

    /** The server answers, but it has no connection to the server in Iran. */
    TROUBLE,

    /** The phone has internet, but our server does not answer. */
    UNREACHABLE,

    /** The phone itself has no working internet. */
    PHONE_OFFLINE;

    val isProblem: Boolean get() = this != UNKNOWN && this != ONLINE

    companion object {
        /** The word in the backend's answer (backend/chapar/status.py). A word of a later version says nothing. */
        fun fromWord(word: String): ServerStatus = when (word) {
            "ok" -> ONLINE
            "maintenance" -> MAINTENANCE
            "trouble" -> TROUBLE
            else -> UNKNOWN
        }
    }
}
