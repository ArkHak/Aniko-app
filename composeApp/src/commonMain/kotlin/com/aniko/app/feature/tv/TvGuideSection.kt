package com.aniko.app.feature.tv

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniko.model.TvProgram
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.theme.AnixThemeTokens
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

/** Заголовок EPG, переключатель трёх дней и пояснение про часовой пояс. */
@Composable
internal fun TvGuideHeader(
    selectedDayOffset: Int,
    onDaySelected: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val colors = AnixThemeTokens.colors
    val strings = LocalStrings.current
    val shape = RoundedCornerShape(dimens.cornerM)

    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.overlay045)
                .border(1.dp, colors.overlay07, shape)
                .padding(dimens.spaceM),
        verticalArrangement = Arrangement.spacedBy(dimens.spaceM),
    ) {
        Text(
            text = strings.tvGuideTitle,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(dimens.spaceS)) {
            TvGuideDay.entries.forEach { day ->
                val selected = day.offset == selectedDayOffset
                FilterChip(
                    selected = selected,
                    onClick = { onDaySelected(day.offset) },
                    label = {
                        Text(
                            text = day.label(),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    modifier = Modifier.weight(1f).heightIn(min = dimens.minTouchTarget),
                    shape = RoundedCornerShape(dimens.cornerPill),
                    colors =
                        FilterChipDefaults.filterChipColors(
                            containerColor = Color.Transparent,
                            labelColor = MaterialTheme.colorScheme.onSurface,
                            selectedContainerColor = MaterialTheme.colorScheme.primary.copy(alpha = SELECTED_DAY_ALPHA),
                            selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                        ),
                    border =
                        FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = colors.overlay07,
                            selectedBorderColor = Color.Transparent,
                        ),
                )
            }
        }
        Text(
            text = strings.tvGuideLocalTime,
            style = MaterialTheme.typography.bodySmall,
            color = colors.textSecondary60,
        )
    }
}

/** Состояние загрузки/ошибки/пустого дня внутри общего списка экрана. */
@Composable
internal fun TvGuideMessage(
    state: TvState,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val dimens = AnixThemeTokens.dimens
    when {
        state.isGuideLoading ->
            Box(
                modifier = modifier.fillMaxWidth().heightIn(min = GUIDE_MESSAGE_MIN_HEIGHT),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(modifier = Modifier.size(GUIDE_PROGRESS_SIZE))
            }

        state.guideError != null ->
            Column(
                modifier = modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(dimens.spaceS),
            ) {
                Text(
                    text = strings.tvGuideError,
                    style = MaterialTheme.typography.bodyMedium,
                    color = AnixThemeTokens.colors.textSecondary60,
                )
                TextButton(
                    onClick = onRetry,
                    modifier = Modifier.heightIn(min = dimens.minTouchTarget),
                ) {
                    Text(strings.commonRetry)
                }
            }

        state.programs.isEmpty() ->
            Text(
                text = strings.tvGuideEmpty,
                modifier = modifier.fillMaxWidth(),
                style = MaterialTheme.typography.bodyMedium,
                color = AnixThemeTokens.colors.textSecondary60,
            )
    }
}

/** Строка передачи; текущий эфир подсвечивается фирменным цветом канала. */
@Composable
internal fun TvProgramRow(
    program: TvProgram,
    now: Instant,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    val colors = AnixThemeTokens.colors
    val strings = LocalStrings.current
    val isOnAir = now >= program.start && now < program.end
    val shape = RoundedCornerShape(dimens.cornerM)

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(shape)
                .background(if (isOnAir) TOPOTOON_ACCENT.copy(alpha = ON_AIR_BACKGROUND_ALPHA) else colors.overlay045)
                .border(
                    width = 1.dp,
                    color = if (isOnAir) TOPOTOON_ACCENT.copy(alpha = ON_AIR_BORDER_ALPHA) else colors.overlay07,
                    shape = shape,
                ).padding(dimens.space12),
        horizontalArrangement = Arrangement.spacedBy(dimens.space12),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = program.start.formatLocalTime(),
            modifier = Modifier.width(PROGRAM_TIME_WIDTH),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (isOnAir) FontWeight.Bold else FontWeight.Medium,
            color = if (isOnAir) TOPOTOON_ACCENT else MaterialTheme.colorScheme.onSurface,
        )
        TvProgramText(program = program, isOnAir = isOnAir, modifier = Modifier.weight(1f))
        program.ageRating?.let { ageRating -> TvAgeRating(ageRating) }
    }
}

@Composable
private fun TvProgramText(
    program: TvProgram,
    isOnAir: Boolean,
    modifier: Modifier = Modifier,
) {
    val dimens = AnixThemeTokens.dimens
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(dimens.spaceXs)) {
        Text(
            text = program.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isOnAir) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        program.subtitle?.let { subtitle ->
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = AnixThemeTokens.colors.textSecondary60,
            )
        }
        if (isOnAir) {
            Text(
                text = LocalStrings.current.tvGuideNow,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = TOPOTOON_ACCENT,
            )
        }
    }
}

@Composable
private fun TvAgeRating(ageRating: String) {
    val dimens = AnixThemeTokens.dimens
    Surface(
        shape = RoundedCornerShape(dimens.cornerS),
        color = AnixThemeTokens.colors.overlay07,
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = ageRating,
            modifier = Modifier.padding(horizontal = dimens.spaceS, vertical = dimens.spaceXs),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

private enum class TvGuideDay(
    val offset: Int,
) {
    YESTERDAY(-1),
    TODAY(0),
    TOMORROW(1),
}

@Composable
private fun TvGuideDay.label(): String {
    val strings = LocalStrings.current
    return when (this) {
        TvGuideDay.YESTERDAY -> strings.tvGuideYesterday
        TvGuideDay.TODAY -> strings.tvGuideToday
        TvGuideDay.TOMORROW -> strings.tvGuideTomorrow
    }
}

private fun Instant.formatLocalTime(): String {
    val local = toLocalDateTime(TimeZone.currentSystemDefault())
    return "${local.hour.toString().padStart(TIME_COMPONENT_LENGTH, '0')}:" +
        local.minute.toString().padStart(TIME_COMPONENT_LENGTH, '0')
}

private val GUIDE_MESSAGE_MIN_HEIGHT = 72.dp
private val GUIDE_PROGRESS_SIZE = 28.dp
private val PROGRAM_TIME_WIDTH = 52.dp
private const val SELECTED_DAY_ALPHA = 0.22f
private const val ON_AIR_BACKGROUND_ALPHA = 0.14f
private const val ON_AIR_BORDER_ALPHA = 0.45f
private const val TIME_COMPONENT_LENGTH = 2
