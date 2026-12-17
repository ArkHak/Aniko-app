package com.aniko.app.feature.television

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aniko.ui.adaptive.AdaptiveNavItem
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.i18n.LocalStrings

/** Постоянная левая навигация Android TV. На деталях и в плеере контент занимает весь экран. */
@Suppress("LongParameterList") // Координирующий каркас: секции, выбор, два перехода и контент-слот.
@Composable
fun TelevisionScaffold(
    items: List<AdaptiveNavItem>,
    selectedItemId: String?,
    showNavigation: Boolean,
    onItemClick: (AdaptiveNavItem) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Row(modifier = modifier.fillMaxSize()) {
        if (showNavigation) {
            TelevisionNavigation(
                items = items,
                selectedItemId = selectedItemId,
                onItemClick = onItemClick,
                onSettingsClick = onSettingsClick,
                modifier = Modifier.width(TV_NAV_WIDTH).fillMaxHeight(),
            )
        }
        Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
            content()
        }
    }
}

@Composable
private fun TelevisionNavigation(
    items: List<AdaptiveNavItem>,
    selectedItemId: String?,
    onItemClick: (AdaptiveNavItem) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val initialFocus = remember { FocusRequester() }
    LaunchedEffect(Unit) { initialFocus.requestFocus() }

    Column(
        modifier = modifier.background(MaterialTheme.colorScheme.surface.copy(alpha = TV_NAV_BACKGROUND_ALPHA)),
        verticalArrangement = Arrangement.spacedBy(TV_NAV_ITEM_GAP),
    ) {
        Text(
            text = strings.brand,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.ExtraBold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(TV_NAV_CONTENT_PADDING),
        )
        Spacer(modifier = Modifier.height(TV_NAV_HEADER_GAP))
        items.forEachIndexed { index, item ->
            TelevisionNavigationItem(
                item = item,
                selected = item.id == selectedItemId,
                onClick = { onItemClick(item) },
                modifier =
                    Modifier
                        .padding(horizontal = TV_NAV_ITEM_HORIZONTAL_PADDING)
                        .then(if (index == 0) Modifier.focusRequester(initialFocus) else Modifier),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        TelevisionNavigationItem(
            item = AdaptiveNavItem(id = SETTINGS_ID, label = strings.settingsTitle, icon = "settings"),
            selected = false,
            onClick = onSettingsClick,
            modifier = Modifier.padding(TV_NAV_CONTENT_PADDING),
        )
    }
}

@Composable
private fun TelevisionNavigationItem(
    item: AdaptiveNavItem,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(TV_NAV_ITEM_CORNER)
    var focused by remember { mutableStateOf(false) }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(TV_NAV_ITEM_HEIGHT)
                .clip(shape)
                .background(
                    when {
                        selected -> MaterialTheme.colorScheme.primary.copy(alpha = TV_NAV_SELECTED_ALPHA)
                        focused -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.surface.copy(alpha = 0f)
                    },
                    shape,
                ).televisionFocusable(
                    onClick = onClick,
                    shape = shape,
                    focusedScale = TV_NAV_FOCUSED_SCALE,
                    onFocusChanged = { focused = it },
                ).padding(horizontal = TV_NAV_ITEM_INNER_PADDING),
        horizontalArrangement = Arrangement.spacedBy(TV_NAV_ICON_TEXT_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AnixIcon(
            name = item.icon,
            contentDescription = null,
            filled = selected,
            modifier = Modifier.size(TV_NAV_ICON_SIZE),
        )
        Text(
            text = item.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val TV_NAV_WIDTH = 168.dp
private val TV_NAV_CONTENT_PADDING = 16.dp
private val TV_NAV_ITEM_HORIZONTAL_PADDING = 12.dp
private val TV_NAV_ITEM_INNER_PADDING = 12.dp
private val TV_NAV_ITEM_HEIGHT = 52.dp
private val TV_NAV_ITEM_CORNER = 14.dp
private val TV_NAV_ITEM_GAP = 6.dp
private val TV_NAV_HEADER_GAP = 8.dp
private val TV_NAV_ICON_TEXT_GAP = 12.dp
private val TV_NAV_ICON_SIZE = 26.dp
private const val TV_NAV_BACKGROUND_ALPHA = 0.94f
private const val TV_NAV_SELECTED_ALPHA = 0.2f
private const val TV_NAV_FOCUSED_SCALE = 1.035f
private const val SETTINGS_ID = "Settings"
