package io.groovin.vivid.internal.log

internal actual fun platformLogWarning(message: String) {
    println("Vivid warning: $message")
}
