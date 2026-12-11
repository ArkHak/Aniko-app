package com.aniko.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import com.sun.jna.Callback
import com.sun.jna.Function
import com.sun.jna.NativeLibrary
import com.sun.jna.Pointer
import java.awt.Frame
import java.awt.KeyboardFocusManager
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import java.beans.PropertyChangeListener
import java.util.Collections
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.Timer

/**
 * Пускает дочернее top-level окно плеера ([window] — видео-окно VLCJ или оверлей контролов) на
 * отдельный Space системного полноэкранного режима macOS вместе с главным окном (зелёная кнопка).
 *
 * Окна плеера — отдельные undecorated-окна поверх главного (см. KDoc `EmbedPlayer.desktop.kt`).
 * Когда главное окно уходит в системный fullscreen, macOS переносит его на собственный Space, а
 * обычные окна остаются на старом рабочем столе. Одного `NSWindowCollectionBehaviorFullScreenAuxiliary`
 * мало (проверено вживую: поведение ставится, но окна не переезжают), поэтому окно плеера
 * становится **дочерним окном AppKit** главного (`-[NSWindow addChildWindow:ordered:]`): дочерние
 * окна AppKit сам держит над родителем и переносит вместе с ним — и при перемещении, и на
 * fullscreen-Space. Флаг `FullScreenAuxiliary` ставится тоже — без него окно на Space
 * полноэкранного окна не допускается.
 *
 * AWT таких API не даёт, поэтому вызовы идут через Objective-C runtime по JNA (JNA уже есть в
 * рантайме — приходит с vlcj): NSWindow ищется в `[NSApp windows]` по заголовку ([uniqueTitle]
 * у undecorated-окна нигде не виден; у главного окна — его [Frame.getTitle]), на главном потоке
 * AppKit через `dispatch_async_f`.
 *
 * Не macOS, нет главного окна или любой сбой нативного вызова — no-op: окно остаётся обычным.
 *
 * Порядок окон плеера задаётся уровнем, а не порядком прикрепления (видео-окно создаётся
 * асинхронно, позже оверлея, а `orderWindow` для дочерних окон AppKit игнорирует — проверено
 * вживую): AppKit выравнивает уровень дочернего окна по родителю (0), поэтому после прикрепления
 * окну возвращается floating-уровень (тот же, что даёт `alwaysOnTop`), а окну с [keepOnTop] —
 * на единицу выше. Контролы всегда над видео, оба — над главным окном.
 *
 * Floating-уровень — над окнами ВСЕХ приложений, поэтому он держится только пока Aniko активно
 * (P18.T9: Finder на переднем плане, главное окно под ним, а видео и контролы — поверх Finder).
 * Ушло приложение в фон (ни одно его окно не активно) — окно опускается на обычный уровень и
 * остаётся дочерним над главным окном, вместе с ним уходит под чужие окна; вернулось — уровень
 * восстанавливается. Переход фокуса между окнами самого приложения (главное ↔ оверлей) на мгновение
 * даёт «нет активного окна» — поэтому решение откладывается на [DEACTIVATE_DELAY_MS].
 *
 * @param uniqueTitle заголовок, с которым создано [window] (`Window(title = ...)`).
 * @param keepOnTop `true` — держать это окно над остальными дочерними окнами (оверлей контролов).
 */
@Composable
fun AllowMacFullScreenSpace(
    window: Window,
    uniqueTitle: String,
    keepOnTop: Boolean = false,
) {
    val owner = LocalDesktopWindow.current
    DisposableEffect(window, uniqueTitle, owner) {
        val ownerTitle = (owner as? Frame)?.title
        if (!IS_MAC || ownerTitle.isNullOrEmpty()) return@DisposableEffect onDispose {}
        val lifetime = PlayerWindowCallbackLifetime()
        val apply = {
            MacObjC.attachToOwner(
                childTitle = uniqueTitle,
                ownerTitle = ownerTitle,
                keepOnTop = keepOnTop,
                lifetime = lifetime,
            )
        }
        val listener =
            object : WindowAdapter() {
                override fun windowOpened(e: WindowEvent?) = apply()
            }
        // Выход из системного fullscreen сбрасывает дочерним окнам уровень до 0 (видео встаёт над
        // контролами, проверено вживую), причём уже после последнего ресайза главного окна, —
        // переприменяем сразу и ещё раз через [REAPPLY_DELAY_MS] после последнего ресайза.
        val reapply = Timer(REAPPLY_DELAY_MS) { if (window.isShowing) apply() }.apply { isRepeats = false }
        val ownerListener =
            object : ComponentAdapter() {
                override fun componentResized(e: ComponentEvent?) {
                    if (window.isShowing) apply()
                    reapply.restart()
                }
            }
        val focusManager = KeyboardFocusManager.getCurrentKeyboardFocusManager()
        var lowered = false
        val lower =
            Timer(DEACTIVATE_DELAY_MS) {
                if (focusManager.activeWindow == null && window.isShowing) {
                    lowered = true
                    MacObjC.lowerToNormalLevel(childTitle = uniqueTitle, lifetime = lifetime)
                }
            }.apply { isRepeats = false }
        val activationListener =
            PropertyChangeListener { event ->
                if (event.newValue == null) {
                    lower.restart()
                } else {
                    lower.stop()
                    if (lowered && window.isShowing) {
                        lowered = false
                        apply()
                    }
                }
            }
        window.addWindowListener(listener)
        owner?.addComponentListener(ownerListener)
        focusManager.addPropertyChangeListener(ACTIVE_WINDOW_PROPERTY, activationListener)
        if (window.isShowing) apply()
        onDispose {
            lifetime.dispose()
            window.removeWindowListener(listener)
            owner?.removeComponentListener(ownerListener)
            focusManager.removePropertyChangeListener(ACTIVE_WINDOW_PROPERTY, activationListener)
            reapply.stop()
            lower.stop()
        }
    }
}

/**
 * `true`, если [window] сейчас в системном полноэкранном режиме macOS. Рамка окна для этого не
 * годится: при настройке «не скрывать строку меню в полноэкранном режиме» окно начинается под
 * строкой меню. Смотрим `NSWindowStyleMaskFullScreen` в `styleMask` (чтение свойства).
 */
fun isMacNativeFullScreen(window: Window): Boolean {
    val title = (window as? Frame)?.title?.takeIf { IS_MAC && window.isShowing && it.isNotEmpty() }
    return title != null && runCatching { MacObjC.isFullScreen(title) }.getOrDefault(false)
}

private const val REAPPLY_DELAY_MS = 700

private const val DEACTIVATE_DELAY_MS = 150

private const val ACTIVE_WINDOW_PROPERTY = "activeWindow"

private val IS_MAC: Boolean = System.getProperty("os.name").orEmpty().startsWith("Mac")

/** Минимальная обвязка Objective-C runtime для этих операций — без лишних зависимостей. */
private object MacObjC {
    private const val FULL_SCREEN_AUXILIARY = 1L shl 8
    private const val STYLE_MASK_FULL_SCREEN = 1L shl 14
    private const val NS_WINDOW_ABOVE = 1L
    private const val NS_NORMAL_WINDOW_LEVEL = 0L
    private const val NS_FLOATING_WINDOW_LEVEL = 3L

    private val objc by lazy { NativeLibrary.getInstance("objc") }
    private val system by lazy { NativeLibrary.getInstance("System") }
    private val msgSend: Function by lazy { objc.getFunction("objc_msgSend") }

    /** Колбэки живут до вызова на главном потоке — иначе GC соберёт их раньше времени. */
    private val pending: MutableSet<Callback> = Collections.synchronizedSet(mutableSetOf())

    fun attachToOwner(
        childTitle: String,
        ownerTitle: String,
        keepOnTop: Boolean,
        lifetime: PlayerWindowCallbackLifetime,
    ) {
        runOnMainThread(lifetime) {
            val child = findWindow(childTitle) ?: return@runOnMainThread
            val owner = findWindow(ownerTitle) ?: return@runOnMainThread
            val behavior = sendLong(child, "collectionBehavior")
            if (behavior and FULL_SCREEN_AUXILIARY == 0L) {
                msgSend.invokeVoid(arrayOf(child, sel("setCollectionBehavior:"), behavior or FULL_SCREEN_AUXILIARY))
            }
            msgSend.invokeVoid(arrayOf(owner, sel("addChildWindow:ordered:"), child, NS_WINDOW_ABOVE))
            val level = if (keepOnTop) NS_FLOATING_WINDOW_LEVEL + 1 else NS_FLOATING_WINDOW_LEVEL
            msgSend.invokeVoid(arrayOf(child, sel("setLevel:"), level))
        }
    }

    /** Обычный уровень окна: дочернее окно остаётся над родителем, но не над чужими приложениями. */
    fun lowerToNormalLevel(
        childTitle: String,
        lifetime: PlayerWindowCallbackLifetime,
    ) {
        runOnMainThread(lifetime) {
            val child = findWindow(childTitle) ?: return@runOnMainThread
            msgSend.invokeVoid(arrayOf(child, sel("setLevel:"), NS_NORMAL_WINDOW_LEVEL))
        }
    }

    fun isFullScreen(title: String): Boolean {
        val window = findWindow(title) ?: return false
        return sendLong(window, "styleMask") and STYLE_MASK_FULL_SCREEN != 0L
    }

    private fun runOnMainThread(
        lifetime: PlayerWindowCallbackLifetime,
        block: () -> Unit,
    ) {
        runCatching {
            val callback =
                object : Callback {
                    @Suppress("unused") // вызывается libdispatch через JNA
                    fun invoke(
                        @Suppress("UNUSED_PARAMETER") context: Pointer?,
                    ) {
                        pending.remove(this)
                        runCatching(lifetime.guard(block))
                    }
                }
            pending += callback
            val mainQueue = system.getGlobalVariableAddress("_dispatch_main_q")
            system.getFunction("dispatch_async_f").invoke(arrayOf(mainQueue, null, callback))
        }
    }

    private fun findWindow(title: String): Pointer? {
        val windows = send(cls("NSApplication"), "sharedApplication")?.let { send(it, "windows") }
        val count = windows?.let { sendLong(it, "count") } ?: 0L
        return (0 until count)
            .asSequence()
            .mapNotNull { index -> send(windows, "objectAtIndex:", index) }
            .firstOrNull { nsWindow ->
                send(nsWindow, "title")?.let { send(it, "UTF8String") }?.getString(0, "UTF-8") == title
            }
    }

    private fun cls(name: String): Pointer? = objc.getFunction("objc_getClass").invokePointer(arrayOf(name))

    private fun sel(name: String): Pointer? = objc.getFunction("sel_registerName").invokePointer(arrayOf(name))

    private fun send(
        receiver: Pointer?,
        selector: String,
        vararg args: Any,
    ): Pointer? = msgSend.invokePointer(arrayOf(receiver, sel(selector), *args))

    private fun sendLong(
        receiver: Pointer?,
        selector: String,
    ): Long = msgSend.invokeLong(arrayOf(receiver, sel(selector)))
}

/** Cancels native work queued for an auxiliary window once its composition has been disposed. */
internal class PlayerWindowCallbackLifetime {
    private val disposed = AtomicBoolean(false)

    fun dispose() {
        disposed.set(true)
    }

    fun guard(block: () -> Unit): () -> Unit =
        {
            if (!disposed.get()) block()
        }
}
