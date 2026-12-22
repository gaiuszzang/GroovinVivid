package io.groovin.vivid.internal.log

/** Library warnings for misuse. Replaceable in tests. */
internal object VividLog {
    var sink: (String) -> Unit = ::platformLogWarning

    fun warn(message: String) = sink(message)
}

/** Android: `Log.w("Vivid", …)`. Others: standard output (console on Web, device log on iOS). */
internal expect fun platformLogWarning(message: String)
