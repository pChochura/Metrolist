package com.metrolist.shared.ui.tv

import androidx.compose.ui.input.key.KeyEvent

internal actual val KeyEvent.isHeldRepeat: Boolean
    get() = nativeKeyEvent.repeatCount > 0
