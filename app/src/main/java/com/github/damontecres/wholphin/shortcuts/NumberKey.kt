package com.github.damontecres.wholphin.shortcuts

import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key

private val NUMBER_KEYS =
    listOf(Key.Zero, Key.One, Key.Two, Key.Three, Key.Four, Key.Five, Key.Six, Key.Seven, Key.Eight, Key.Nine)
private val NUM_PAD_KEYS =
    listOf(
        Key.NumPad0,
        Key.NumPad1,
        Key.NumPad2,
        Key.NumPad3,
        Key.NumPad4,
        Key.NumPad5,
        Key.NumPad6,
        Key.NumPad7,
        Key.NumPad8,
        Key.NumPad9,
    )

/** Fork: the number of a number key, or null if it's another key. See FORK_NOTES.md */
val KeyEvent.number: Int?
    get() =
        NUMBER_KEYS.indexOf(key).takeIf { it >= 0 }
            ?: NUM_PAD_KEYS.indexOf(key).takeIf { it >= 0 }
