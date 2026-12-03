package com.yegorkapomidorka.headswap.launcher

/** Never choose a session by enumeration order or silently route to a different player. */
object VoiceMedia {
    enum class Operation { SEARCH, PLAY, PAUSE, NEXT, PREVIOUS }
    data class Session<T>(val pkg: String, val token: T, val supported: Set<Operation>)

    fun <T> select(sessions: List<Session<T>>, pkg: String, operation: Operation): Session<T>? {
        val matches = sessions.filter { it.pkg == pkg }.distinctBy { it.token }
        return matches.singleOrNull()?.takeIf { operation in it.supported }
    }

    fun validQuery(query: String): Boolean =
        query.isNotBlank() && query.length <= 500 && query.none { it.isISOControl() }
}
