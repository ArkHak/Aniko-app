package com.aniko.app.feature.television

import androidx.compose.ui.input.key.Key

/** Кнопка Menu на ТВ-пульте — явная альтернатива долгому нажатию центра D-pad. */
internal fun isTelevisionEpisodeMenuKey(key: Key): Boolean = key == Key.Menu
