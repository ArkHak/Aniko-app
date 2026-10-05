package com.aniko.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.aniko.ui.component.AnixStaleDataBanner
import com.aniko.ui.i18n.LocalStrings
import kotlin.time.Clock
import kotlin.time.Instant

/**
 * Пометка «данные устарели» для экранов на cache-first потоках (`Cached.refreshError`): связывает
 * состояние ViewModel с [AnixStaleDataBanner] — выбирает текст причины и считает возраст данных.
 *
 * @param noConnection `null` — пометки нет (обновление не падало); `true` — упало из-за сети,
 * `false` — по другой причине. У каждой фичи свой enum `LoadError`, поэтому сюда приходит
 * уже сведённый признак.
 * @param since когда показанные данные попали в кэш; `null` — возраст не показывается.
 */
@Composable
fun StaleDataNotice(
    noConnection: Boolean?,
    since: Instant?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    AnixStaleDataBanner(
        visible = noConnection != null,
        reason = if (noConnection == true) strings.staleDataNoConnection else strings.staleDataRefreshFailed,
        age = since?.let { Clock.System.now() - it },
        onRetry = onRetry,
        modifier = modifier,
    )
}
