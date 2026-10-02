package com.aniko.app.feature.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.aniko.model.SkipSegment
import com.aniko.model.SkipSegmentKind
import com.aniko.ui.i18n.Strings
import kotlin.math.abs

/**
 * P17.T1 — сегменты, которым можно верить для видео длительностью [durationMs].
 *
 * Таймкоды AniSkip сняты с конкретного видео; у другой нарезки (режиссёрская версия, пре-ролл) или
 * вообще другого видео под тем же номером серии (живая находка 2026-10-02: у одной из озвучек
 * «Атаки титанов» на Kodik лежит 3-минутный чиби-спин-офф) они бессмысленны. Поэтому:
 * - пока длительность неизвестна — не верим ничему (пусто);
 * - длина видео, по которому сняты таймкоды ([SkipSegment.episodeLengthMs]), должна совпадать с
 *   реальной в пределах [SKIP_LENGTH_TOLERANCE_MS];
 * - сегмент не должен выходить за конец видео больше чем на [SKIP_SEGMENT_END_TOLERANCE_MS].
 */
internal fun List<SkipSegment>.plausibleFor(durationMs: Long?): List<SkipSegment> {
    if (durationMs == null || durationMs <= 0L) return emptyList()
    return filter { segment ->
        val lengthFits =
            segment.episodeLengthMs?.let { abs(it - durationMs) <= SKIP_LENGTH_TOLERANCE_MS } ?: true
        lengthFits && segment.endMs <= durationMs + SKIP_SEGMENT_END_TOLERANCE_MS
    }
}

/**
 * Сегмент, внутри которого сейчас [currentMs], — цель кнопки «Пропустить». Последние
 * [SKIP_SEGMENT_TAIL_MS] сегмента кнопку уже не показывают: перематывать туда же бессмысленно, а
 * кнопка мигала бы на исчезновении.
 */
internal fun activeSkipSegment(
    segments: List<SkipSegment>,
    currentMs: Long,
    durationMs: Long?,
): SkipSegment? =
    segments
        .plausibleFor(durationMs)
        .firstOrNull { currentMs >= it.startMs && currentMs < it.endMs - SKIP_SEGMENT_TAIL_MS }

/**
 * Эндинг начался — с этого момента серия считается досмотренной и показывается карточка
 * «Следующая серия» (как у Netflix на титрах), а не только за 20 с до конца файла.
 */
internal fun isEndingStarted(
    segments: List<SkipSegment>,
    currentMs: Long,
    durationMs: Long?,
): Boolean =
    segments
        .plausibleFor(durationMs)
        .any { it.kind == SkipSegmentKind.ENDING && currentMs >= it.startMs }

/**
 * Кнопка «Пропустить опенинг/эндинг» поверх кадра — тёмная полупрозрачная пилюля с тонкой светлой
 * обводкой (узнаваемый паттерн стримингов), читается и на светлом, и на тёмном кадре.
 */
@Composable
internal fun SkipSegmentButton(
    segment: SkipSegment,
    strings: Strings,
    onSkip: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label =
        when (segment.kind) {
            SkipSegmentKind.OPENING -> strings.playerSkipOpening
            SkipSegmentKind.ENDING -> strings.playerSkipEnding
        }
    Surface(
        onClick = onSkip,
        shape = RoundedCornerShape(SKIP_BUTTON_CORNER),
        color = Color(SKIP_BUTTON_BG).copy(alpha = SKIP_BUTTON_BG_ALPHA),
        contentColor = Color.White,
        border = BorderStroke(1.dp, Color.White.copy(alpha = SKIP_BUTTON_BORDER_ALPHA)),
        modifier =
            modifier
                .defaultMinSize(minHeight = SKIP_BUTTON_MIN_HEIGHT)
                .clearAndSetSemantics {
                    contentDescription = label
                    role = Role.Button
                    onClick {
                        onSkip()
                        true
                    }
                },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
        )
    }
}

/** Допуск на «сегмент заканчивается после конца видео» — округления AniSkip и разная нарезка. */
private const val SKIP_SEGMENT_END_TOLERANCE_MS = 5_000L

/**
 * Допуск расхождения длины видео с длиной, по которой сняты таймкоды: разные релиз-группы режут
 * начало/конец по-разному (заставки, превью следующей серии), но не на полторы минуты.
 */
private const val SKIP_LENGTH_TOLERANCE_MS = 90_000L

/** Хвост сегмента без кнопки — см. [activeSkipSegment]. */
private const val SKIP_SEGMENT_TAIL_MS = 1_000L

private val SKIP_BUTTON_CORNER = 12.dp
private val SKIP_BUTTON_MIN_HEIGHT = 48.dp
private const val SKIP_BUTTON_BG = 0xFF0F1016
private const val SKIP_BUTTON_BG_ALPHA = 0.72f
private const val SKIP_BUTTON_BORDER_ALPHA = 0.6f
