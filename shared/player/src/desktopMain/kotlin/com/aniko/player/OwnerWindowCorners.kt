package com.aniko.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import java.awt.Rectangle
import java.awt.Window
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent
import java.awt.geom.Area
import java.awt.geom.RoundRectangle2D

/**
 * Обрезает дочернее top-level окно плеера ([child] — видео-окно VLCJ или оверлей-окно контролов) по
 * скруглённому силуэту главного окна ([LocalDesktopWindow]) — 2026-10-02.
 *
 * На macOS главное окно — нативное, со скруглёнными системой углами (см. `AnikoDesktopChrome`), а
 * окна плеера — отдельные квадратные undecorated-окна поверх него. Когда видео занимает всю
 * контентную область (fullscreen-режим плеера), их нижние углы совпадают с углами главного окна и
 * без обрезки торчали бы квадратом из-под скругления. Форма = пересечение собственного
 * прямоугольника окна с `RoundRectangle` главного окна в координатах дочернего, поэтому внутри
 * главного окна (compact-режим, видео не у края) ничего не меняется. Пересчёт — на каждое
 * перемещение/ресайз любого из двух окон. Не macOS — no-op ([macWindowCornerRadius] = 0).
 */
@Composable
fun ClipToOwnerWindowCorners(child: Window) {
    val owner = LocalDesktopWindow.current
    DisposableEffect(child, owner) {
        if (owner == null || macWindowCornerRadius == 0.0) return@DisposableEffect onDispose {}
        val listener =
            object : ComponentAdapter() {
                override fun componentResized(e: ComponentEvent?) = child.applyOwnerCorners(owner)

                override fun componentMoved(e: ComponentEvent?) = child.applyOwnerCorners(owner)

                override fun componentShown(e: ComponentEvent?) = child.applyOwnerCorners(owner)
            }
        child.addComponentListener(listener)
        owner.addComponentListener(listener)
        child.applyOwnerCorners(owner)
        onDispose {
            child.removeComponentListener(listener)
            owner.removeComponentListener(listener)
        }
    }
}

private fun Window.applyOwnerCorners(owner: Window) {
    if (!isDisplayable || width <= 0 || height <= 0) return
    // В системном fullscreen у главного окна нет скругления — обрезка срезала бы углы видео у
    // краёв экрана.
    if (isMacNativeFullScreen(owner)) {
        runCatching { shape = null }
        return
    }
    val ownerBounds = owner.bounds
    val diameter = macWindowCornerRadius * 2
    val ownerShape =
        RoundRectangle2D.Double(
            (ownerBounds.x - x).toDouble(),
            (ownerBounds.y - y).toDouble(),
            ownerBounds.width.toDouble(),
            ownerBounds.height.toDouble(),
            diameter,
            diameter,
        )
    val clipped = Area(ownerShape).apply { intersect(Area(Rectangle(0, 0, width, height))) }
    // `setShape` у undecorated-окна — штатный AWT API (per-pixel shaping), исключение возможно
    // только на платформе без поддержки формы окон — тогда остаётся квадратное окно, как раньше.
    runCatching { shape = clipped }
}

/**
 * Радиус скругления углов окон macOS в точках (AWT на macOS работает в точках): 16pt с macOS 26,
 * 10pt раньше. Системного API, отдающего радиус, у AWT нет — значения системные для окна с
 * заголовком без тулбара. Не macOS — 0 (обрезка не нужна).
 */
private val macWindowCornerRadius: Double =
    run {
        val os = System.getProperty("os.name").orEmpty()
        if (!os.startsWith("Mac")) return@run 0.0
        val major =
            System
                .getProperty("os.version")
                .orEmpty()
                .substringBefore('.')
                .toIntOrNull() ?: 0
        if (major >= MACOS_TAHOE_MAJOR) TAHOE_CORNER_RADIUS else LEGACY_CORNER_RADIUS
    }

private const val MACOS_TAHOE_MAJOR = 26
private const val TAHOE_CORNER_RADIUS = 16.0
private const val LEGACY_CORNER_RADIUS = 10.0
