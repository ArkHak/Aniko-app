@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.aniko.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.delay
import platform.Foundation.NSNotificationCenter
import platform.Foundation.NSOperationQueue
import platform.Foundation.NSSelectorFromString
import platform.UIKit.UIApplication
import platform.UIKit.UIApplicationDidBecomeActiveNotification
import platform.UIKit.UIInterfaceOrientationMaskAllButUpsideDown
import platform.UIKit.UIInterfaceOrientationMaskLandscape
import platform.UIKit.UIInterfaceOrientationMaskPortrait
import platform.UIKit.UIInterfaceOrientationPortrait
import platform.UIKit.UIInterfaceOrientationPortraitUpsideDown
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.UIKit.UIWindowSceneGeometryPreferencesIOS
import platform.darwin.DISPATCH_TIME_NOW
import platform.darwin.NSObjectProtocol
import platform.darwin.dispatch_after
import platform.darwin.dispatch_get_main_queue
import platform.darwin.dispatch_time

/**
 * iOS: альбомная ориентация, пока открыт полноэкранный плеер.
 *
 * Одного `UIWindowScene.requestGeometryUpdate` (как было раньше) мало: это разовый запрос, а
 * поддерживаемые ориентации окна оставались «любые». Живой баг 2026-10-06: fullscreen → блокировка
 * телефона (или сворачивание) → возврат — система восстанавливала ПОРТРЕТ, а экран плеера по-прежнему
 * считал себя полноэкранным (кнопки «развернуть» нет, видео посреди портретного экрана). Теперь,
 * пока держится блокировка, маска поддерживаемых ориентаций приложения — только landscape:
 * `AppDelegate.application(_:supportedInterfaceOrientationsFor:)` (`iosApp/iOSApp.swift`) отдаёт
 * [playerSupportedInterfaceOrientations], и iOS сама не выпустит интерфейс в портрет — ни после
 * блокировки экрана, ни после возврата из фона. Поверх этого — подстраховка по факту: если окно
 * всё же оказалось портретным (iOS 15 без `requestGeometryUpdate`, гонка с системой), запрос
 * повторяется ([LANDSCAPE_RECHECK_MS]), и при каждом возврате приложения в активное состояние.
 *
 * Блокировки считаются счётчиком с отложенным снятием — как на Android (см. KDoc expect-функции):
 * при смене серии старый экран плеера уходит из композиции, новый входит, и порядок их эффектов не
 * гарантирован. Раньше `onDispose` старого экрана запрашивал портрет уже ПОСЛЕ того, как новый
 * запросил landscape, — и следующая серия, включённая из fullscreen, открывалась в портрете (живой
 * баг 2026-10-06). Теперь снятие откладывается на [RELEASE_SETTLE_MS] и отменяется новым захватом;
 * «входная» ориентация (была ли портретной до плеера) фиксируется один раз — на переходе 0→1.
 */
@Composable
actual fun LockLandscapeOrientationEffect() {
    DisposableEffect(Unit) {
        acquireLandscapeLock()
        onDispose { releaseLandscapeLock() }
    }
    // Подстраховка «по факту»: экран плеера живёт в fullscreen, а окно портретное — повторяем запрос.
    val containerSize = LocalWindowInfo.current.containerSize
    val windowIsPortrait = containerSize.height > containerSize.width
    LaunchedEffect(windowIsPortrait) {
        if (windowIsPortrait) {
            delay(LANDSCAPE_RECHECK_MS)
            if (activeLandscapeLocks > 0) applyOrientationMask(UIInterfaceOrientationMaskLandscape)
        }
    }
}

/**
 * Маска ориентаций, которые приложение поддерживает прямо сейчас: только landscape, пока открыт
 * полноэкранный плеер, иначе — все, кроме перевёрнутого портрета (как `UISupportedInterfaceOrientations`
 * в `Info.plist`). Читает `AppDelegate` (через `OrientationEntry.kt` в `composeApp`).
 */
fun playerSupportedInterfaceOrientations(): ULong = currentOrientationMask

private var currentOrientationMask: ULong = UIInterfaceOrientationMaskAllButUpsideDown
private var activeLandscapeLocks = 0

/** Была ли ориентация портретной до входа в fullscreen; `null` — вне блокировки и settle-окна. */
private var restorePortrait: Boolean? = null

/** Поколение отложенного снятия: новый захват увеличивает его и тем отменяет запланированное снятие. */
private var releaseGeneration = 0
private var becomeActiveObserver: NSObjectProtocol? = null

private fun acquireLandscapeLock() {
    releaseGeneration++
    if (activeLandscapeLocks == 0 && restorePortrait == null) {
        val orientation = activeWindowScene()?.interfaceOrientation
        restorePortrait =
            orientation == UIInterfaceOrientationPortrait ||
            orientation == UIInterfaceOrientationPortraitUpsideDown
    }
    activeLandscapeLocks++
    applyOrientationMask(UIInterfaceOrientationMaskLandscape)
    observeBecomeActive()
}

private fun releaseLandscapeLock() {
    activeLandscapeLocks = (activeLandscapeLocks - 1).coerceAtLeast(0)
    if (activeLandscapeLocks > 0) return
    val generation = ++releaseGeneration
    dispatch_after(
        dispatch_time(DISPATCH_TIME_NOW, RELEASE_SETTLE_MS * NANOS_IN_MILLI),
        dispatch_get_main_queue(),
    ) {
        if (generation != releaseGeneration || activeLandscapeLocks > 0) return@dispatch_after
        val backToPortrait = restorePortrait == true
        restorePortrait = null
        stopObservingBecomeActive()
        currentOrientationMask = UIInterfaceOrientationMaskAllButUpsideDown
        notifySupportedOrientationsChanged()
        // Из портрета пришли — в портрет и возвращаем; из уже альбомной — ничего не трогаем.
        if (backToPortrait) activeWindowScene()?.requestOrientation(UIInterfaceOrientationMaskPortrait)
    }
}

private fun applyOrientationMask(mask: ULong) {
    currentOrientationMask = mask
    notifySupportedOrientationsChanged()
    activeWindowScene()?.requestOrientation(mask)
}

/**
 * Возврат из фона/после блокировки экрана: маска уже держит landscape, но запрос поворота
 * повторяем явно — на случай, если система восстановила сцену в портрете раньше, чем спросила маску.
 */
private fun observeBecomeActive() {
    if (becomeActiveObserver != null) return
    becomeActiveObserver =
        NSNotificationCenter.defaultCenter.addObserverForName(
            name = UIApplicationDidBecomeActiveNotification,
            `object` = null,
            queue = NSOperationQueue.mainQueue,
        ) { _ ->
            if (activeLandscapeLocks > 0) applyOrientationMask(UIInterfaceOrientationMaskLandscape)
        }
}

private fun stopObservingBecomeActive() {
    becomeActiveObserver?.let(NSNotificationCenter.defaultCenter::removeObserver)
    becomeActiveObserver = null
}

/** iOS 16+: просит корневой контроллер окна заново спросить поддерживаемые ориентации. */
private fun notifySupportedOrientationsChanged() {
    val scene = activeWindowScene() ?: return
    scene.windows.forEach { window ->
        val root = (window as? UIWindow)?.rootViewController ?: return@forEach
        // Через селектор: в привязках UIKit Kotlin/Native этого iOS 16-метода нет.
        val selector = NSSelectorFromString(UPDATE_SUPPORTED_ORIENTATIONS_SELECTOR)
        if (root.respondsToSelector(selector)) root.performSelector(selector)
    }
}

private fun activeWindowScene(): UIWindowScene? =
    UIApplication.sharedApplication.connectedScenes
        .filterIsInstance<UIWindowScene>()
        .firstOrNull()

private fun UIWindowScene.requestOrientation(mask: ULong) {
    if (!respondsToSelector(NSSelectorFromString(REQUEST_GEOMETRY_SELECTOR))) return
    requestGeometryUpdateWithPreferences(
        UIWindowSceneGeometryPreferencesIOS(interfaceOrientations = mask),
        errorHandler = null,
    )
}

private const val REQUEST_GEOMETRY_SELECTOR = "requestGeometryUpdateWithPreferences:errorHandler:"
private const val UPDATE_SUPPORTED_ORIENTATIONS_SELECTOR = "setNeedsUpdateOfSupportedInterfaceOrientations"

/** Окно, за которое новый экран плеера (смена серии) успевает захватить блокировку заново. */
private const val RELEASE_SETTLE_MS = 400L

/** Сколько ждать, прежде чем повторить запрос landscape, если окно fullscreen-плеера портретное. */
private const val LANDSCAPE_RECHECK_MS = 700L

private const val NANOS_IN_MILLI = 1_000_000L
