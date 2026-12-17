package com.aniko.app.feature.player

import androidx.compose.runtime.Composable
import com.aniko.player.isAndroidTv

/** На телефоне основной ввод — тач; на Android TV нужен фокус и медиакнопки пульта. */
@Composable
actual fun rememberIsKeyboardShortcutsPlatform(): Boolean = isAndroidTv()
