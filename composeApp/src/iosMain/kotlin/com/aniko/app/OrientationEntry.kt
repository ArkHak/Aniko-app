package com.aniko.app

import com.aniko.player.playerSupportedInterfaceOrientations

/**
 * Поддерживаемые ориентации интерфейса прямо сейчас (`UIInterfaceOrientationMask`, сырое значение).
 * Экспортируется в фреймворк `ComposeApp` как `OrientationEntryKt.supportedInterfaceOrientations()`;
 * зовёт `AppDelegate.application(_:supportedInterfaceOrientationsFor:)` в `iosApp/iosApp/iOSApp.swift`.
 * Пока открыт полноэкранный плеер — только landscape (см. KDoc `LockLandscapeOrientationEffect` в
 * `:shared:player`), иначе — все, кроме перевёрнутого портрета.
 */
fun supportedInterfaceOrientations(): ULong = playerSupportedInterfaceOrientations()
