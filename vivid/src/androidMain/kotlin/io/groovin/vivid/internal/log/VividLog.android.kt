package io.groovin.vivid.internal.log

import android.util.Log

internal actual fun platformLogWarning(message: String) {
    Log.w("Vivid", message)
}
