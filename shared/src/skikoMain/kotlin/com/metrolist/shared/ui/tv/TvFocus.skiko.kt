package com.metrolist.shared.ui.tv

import androidx.compose.ui.input.key.KeyEvent

// Skiko does not report repeats, and TV is Android only.
internal actual val KeyEvent.isHeldRepeat: Boolean
    get() = false
