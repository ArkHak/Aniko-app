package com.aniko.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.style.TextOverflow
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.Strings
import com.aniko.ui.theme.AnixThemeTokens
import kotlin.time.Duration

/**
 * Пометка «на экране старые данные» — кэш старше TTL, а фоновое обновление не удалось
 * (`Cached.refreshError` в `:shared:data`).
 *
 * **Строка над контентом экрана, а не снекбар**: пока обновить не удалось, это состояние, а не
 * событие (тот же довод, что у [AnixOfflineBanner]). Раздвигает контент, а не накрывает его.
 *
 * **Тон поверхности, а не `warning`**: при отсутствии сети над приложением уже горит жёлтый
 * [AnixOfflineBanner]; вторая жёлтая полоса дублировала бы его. Эта строка отвечает на другой
 * вопрос — насколько старые данные перед глазами — и не должна кричать.
 *
 * @param visible показывать ли строку.
 * @param reason причина, уже локализованная вызывающим (`staleDataNoConnection`/`staleDataRefreshFailed`).
 * @param age возраст данных; `null` — неизвестен, показывается только [reason].
 * @param onRetry повторить обновление; кнопка — текстовая, `minTouchTarget` из токенов.
 */
@Composable
fun AnixStaleDataBanner(
    visible: Boolean,
    reason: String,
    age: Duration?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val strings = LocalStrings.current
    val text = if (age == null) reason else "$reason · ${strings.staleDataUpdatedAgo(formatDataAge(age, strings))}"
    val onColor = MaterialTheme.colorScheme.onSurfaceVariant

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(dimens.spaceS),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(start = dimens.spaceM, end = dimens.spaceXs),
        ) {
            AnixIcon(
                name = "cloud_off",
                contentDescription = null,
                tint = onColor,
                modifier = Modifier.size(dimens.spaceM),
            )
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = onColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .weight(1f)
                        // Появление озвучивается само, без перевода фокуса (как у AnixOfflineBanner).
                        .clearAndSetSemantics {
                            contentDescription = text
                            liveRegion = LiveRegionMode.Polite
                        },
            )
            TextButton(
                onClick = onRetry,
                modifier = Modifier.heightIn(min = dimens.minTouchTarget),
            ) {
                Text(text = strings.commonRetry, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

/** Возраст данных сокращениями без склонений: «только что», «5 мин назад», «3 ч назад», «2 дн. назад». */
fun formatDataAge(
    age: Duration,
    strings: Strings,
): String =
    when {
        age.inWholeMinutes < 1 -> strings.staleDataJustNow
        age.inWholeHours < 1 -> strings.staleDataMinutesAgo(age.inWholeMinutes.toInt())
        age.inWholeDays < 1 -> strings.staleDataHoursAgo(age.inWholeHours.toInt())
        else -> strings.staleDataDaysAgo(age.inWholeDays.toInt())
    }
