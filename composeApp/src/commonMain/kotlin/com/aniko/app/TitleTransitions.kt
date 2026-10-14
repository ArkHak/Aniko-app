package com.aniko.app

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavDestination.Companion.hasRoute
import com.aniko.app.navigation.AnixDestination

/**
 * Переход «список → карточка тайтла» на Compact/Medium (2026-10-14) — Material 3 fade through,
 * как у Google Play/Netflix: экран-источник быстро гаснет ([FADE_OUT_MS]), и только потом карточка
 * проявляется, наплывая из глубины (масштаб [TITLE_ENTER_SCALE] → 1). Два плотных экрана не
 * просвечивают друг сквозь друга, а только `graphicsLayer`-свойства (alpha/scale) — без
 * перекладки раскладки и без рывков.
 *
 * Заменяет перелёт постера (P17.T4, shared element): постер 2:3 летел в overlay поверх всего в
 * обложку на всю ширину с другой пропорцией и в последнем кадре «проваливался» под наезжающую
 * на обложку карточку контента, а список под ним исчезал мгновенно — выглядело дёргано.
 */
internal fun titleEnterTransition(): EnterTransition =
    fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS, easing = EmphasizedDecelerate)) +
        scaleIn(tween(SCALE_MS, easing = EmphasizedDecelerate), initialScale = TITLE_ENTER_SCALE)

/** Карточка тайтла уходит назад: быстро гаснет, чуть уменьшаясь, — зеркало [titleEnterTransition]. */
internal fun titlePopExitTransition(): ExitTransition =
    fadeOut(tween(FADE_OUT_MS, easing = LinearEasing)) +
        scaleOut(tween(SCALE_MS, easing = EmphasizedDecelerate), targetScale = TITLE_ENTER_SCALE)

/**
 * Выход вкладки верхнего уровня: при открытии карточки тайтла — быстрое затухание (первая фаза
 * fade through), при переключении вкладок — мгновенно, как и раньше (см. KDoc `listSectionRoutes`).
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.listExitTransition(): ExitTransition =
    if (targetState.destination.hasRoute(AnixDestination.ReleaseDetails::class)) {
        fadeOut(tween(FADE_OUT_MS, easing = LinearEasing))
    } else {
        ExitTransition.None
    }

/**
 * Возврат на вкладку из карточки тайтла: список проявляется после затухания карточки, слегка
 * «отъезжая» из [LIST_RETURN_SCALE] к 1 — читается как шаг назад, а не вперёд; иначе мгновенно.
 */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.listPopEnterTransition(): EnterTransition =
    if (initialState.destination.hasRoute(AnixDestination.ReleaseDetails::class)) {
        fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS, easing = EmphasizedDecelerate)) +
            scaleIn(tween(SCALE_MS, easing = EmphasizedDecelerate), initialScale = LIST_RETURN_SCALE)
    } else {
        EnterTransition.None
    }

/** Уход карточки тайтла вперёд (в другой тайтл, комментарии, плеер) — первая фаза fade through. */
internal fun titleExitTransition(): ExitTransition = fadeOut(tween(FADE_OUT_MS, easing = LinearEasing))

/** Возврат на карточку тайтла: из другого тайтла — как возврат на список
 * ([listPopEnterTransition]), из комментариев/плеера — проявление. */
internal fun AnimatedContentTransitionScope<NavBackStackEntry>.titlePopEnterTransition(): EnterTransition =
    if (initialState.destination.hasRoute(AnixDestination.ReleaseDetails::class)) {
        listPopEnterTransition()
    } else {
        fadeIn(tween(FADE_IN_MS, delayMillis = FADE_OUT_MS, easing = EmphasizedDecelerate))
    }

/** M3 emphasized decelerate — вход элементов (точные контрольные точки токена M3). */
@Suppress("MagicNumber")
private val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

private const val FADE_OUT_MS = 90
private const val FADE_IN_MS = 260
private const val SCALE_MS = 350
private const val TITLE_ENTER_SCALE = 0.92f
private const val LIST_RETURN_SCALE = 1.04f
