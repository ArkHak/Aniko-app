package com.aniko.ui.skeleton

import androidx.compose.runtime.Composable

/**
 * Системная настройка «уменьшить движение» (P17.T3): Android — масштаб анимаций 0 («Удалить
 * анимации»), iOS — `UIAccessibility.isReduceMotionEnabled`, Desktop — нет единого API, `false`.
 * Скелетоны при `true` рисуются статичной заливкой без бегущего блика.
 */
@Composable
expect fun rememberReduceMotion(): Boolean
