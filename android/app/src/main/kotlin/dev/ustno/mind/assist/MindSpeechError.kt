package dev.ustno.mind.assist

/** The name of a `SpeechRecognizer.ERROR_*` code, for the report. Values are those of API 34. */
fun mindSpeechErrorName(code: Int): String = when (code) {
    1 -> "NETWORK_TIMEOUT"
    2 -> "NETWORK"
    3 -> "AUDIO"
    4 -> "SERVER"
    5 -> "CLIENT"
    6 -> "SPEECH_TIMEOUT"
    7 -> "NO_MATCH"
    8 -> "RECOGNIZER_BUSY"
    9 -> "INSUFFICIENT_PERMISSIONS"
    10 -> "TOO_MANY_REQUESTS"
    11 -> "SERVER_DISCONNECTED"
    12 -> "LANGUAGE_NOT_SUPPORTED"
    13 -> "LANGUAGE_UNAVAILABLE"
    14 -> "CANNOT_CHECK_SUPPORT"
    15 -> "CANNOT_LISTEN_TO_DOWNLOAD_EVENTS"
    else -> "UNKNOWN"
}
