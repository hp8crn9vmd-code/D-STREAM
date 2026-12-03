package com.yegorkapomidorka.headswap.aa

/**
 * Shared media/input event identifiers retained during independent-display migration.
 * Values deliberately match the existing bridge contract; not CarLife wire message IDs.
 * No AAP handshake, socket, or serialization implementation belongs here.
 */
object SharedMediaInput {
    const val CH_AUDIO_SPEECH = 4
    const val CH_AUDIO_MEDIA = 6
    const val CH_MEDIA_PLAYBACK = 9
    const val CH_NAVIGATION = 10
    const val TOUCH_DOWN = 0
    const val TOUCH_UP = 1
    const val TOUCH_MOVE = 2
    const val TOUCH_POINTER_DOWN = 5
    const val TOUCH_POINTER_UP = 6

    fun channelName(chan: Int): String = when (chan) {
        CH_AUDIO_SPEECH -> "AUDIO_SPEECH"
        CH_AUDIO_MEDIA -> "AUDIO_MEDIA"
        CH_MEDIA_PLAYBACK -> "MEDIA_PLAYBACK"
        CH_NAVIGATION -> "NAVIGATION"
        5 -> "AUDIO_SYSTEM"
        0 -> "CONTROL"
        1 -> "SENSOR"
        2 -> "VIDEO"
        3 -> "INPUT"
        7 -> "MIC"
        8 -> "BLUETOOTH"
        else -> "CH$chan"
    }
}
