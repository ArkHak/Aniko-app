package com.aniko.model

import kotlin.time.Instant

/** Одна передача в телепрограмме канала. Время хранится в UTC, локальный формат выбирает экран. */
data class TvProgram(
    val start: Instant,
    val end: Instant,
    val title: String,
    val subtitle: String? = null,
    val ageRating: String? = null,
)
