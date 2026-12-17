package com.aniko.app.feature.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aniko.player.isAndroidTv
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.theme.AnixThemeTokens

/**
 * Какие качества предлагать для embed-URL (P16-фикс 2026-09-09).
 *
 * Переключение качества — клиентское, у хоста: Kodik/flowplayer держит собственный
 * `quality-dropdown` (подтверждено live: страница kodikplayer.com идентична для /720p|480p|1080p,
 * качество выбирается в плеере, сегмент URL декоративен — см. P13.T9-CUT и KDoc
 * [EmbedVideoBridge] `switchQuality`). Sibnet/VideoJS без плагина уровней уровней не даёт —
 * список пуст, и чип «Качество» честно не рисуется.
 */
internal fun playerEmbedQualities(embedUrl: String): List<String> =
    if (embedUrl.contains("kodikplayer.com", ignoreCase = true)) {
        listOf("720p", "480p")
    } else {
        emptyList()
    }

/** Строка-опция пикера качества: лейбл + маркер текущей. */
@Composable
private fun QualityOptionRow(
    option: String,
    selected: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clickable { onSelect(option) }
                .padding(vertical = dimens.spaceM, horizontal = dimens.spaceS),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = option,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
        if (selected) {
            AnixIcon(
                name = "check_circle",
                contentDescription = null,
                filled = true,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

/**
 * Generic-пикер-лист поверх кадра плеера (скрим + панель снизу), как [AudioPickerOverlay].
 * Используется для качества (P16-фикс 2026-09-09: выбор шлёт [EmbedVideoController.setQuality],
 * лейбл чипа обновляется оптимистично) и скорости (2026-09-10: один таб вместо ряда чипов).
 */
@Composable
internal fun OptionSheetOverlay(
    title: String,
    options: List<String>,
    current: String?,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val dimens = AnixThemeTokens.dimens
    val colors = AnixThemeTokens.colors
    val television = remember { isAndroidTv() }
    val initialFocusRequester = remember { FocusRequester() }
    val initialOption = current?.takeIf(options::contains) ?: options.firstOrNull()
    LaunchedEffect(television, initialOption) {
        if (television && initialOption != null) initialFocusRequester.requestFocus()
    }
    Box(
        modifier =
            Modifier
                .fillMaxSize()
                .background(colors.posterScrim)
                .clickableNoIndication(onDismiss),
    ) {
        Column(
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = dimens.spaceM),
        ) {
            Surface(
                shape = RoundedCornerShape(topStart = dimens.cornerL, topEnd = dimens.cornerL),
                color = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.padding(dimens.spaceM)) {
                    OptionSheetGrabHandle()
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    options.forEach { option ->
                        QualityOptionRow(
                            option = option,
                            selected = option == current,
                            onSelect = onSelect,
                            modifier =
                                if (television && option == initialOption) {
                                    Modifier.focusRequester(initialFocusRequester)
                                } else {
                                    Modifier
                                },
                        )
                    }
                }
            }
        }
    }
}

/** Короткая iOS-like полоска над заголовком; визуальный маркер без жеста перетаскивания. */
@Composable
private fun ColumnScope.OptionSheetGrabHandle() {
    val dimens = AnixThemeTokens.dimens
    Box(
        modifier =
            Modifier
                .align(Alignment.CenterHorizontally)
                .padding(bottom = dimens.spaceS)
                .size(width = SHEET_GRAB_HANDLE_WIDTH, height = SHEET_GRAB_HANDLE_HEIGHT)
                .background(
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = SHEET_GRAB_HANDLE_ALPHA),
                    RoundedCornerShape(dimens.cornerPill),
                ),
    )
}

private val SHEET_GRAB_HANDLE_WIDTH = 36.dp
private val SHEET_GRAB_HANDLE_HEIGHT = 5.dp
private const val SHEET_GRAB_HANDLE_ALPHA = 0.4f
