package com.aniko.app.feature.television

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.aniko.app.feature.release.ReleaseDetailsUiState
import com.aniko.model.ReleaseStreamingPlatform
import com.aniko.ui.component.AnixAsyncImage
import com.aniko.ui.i18n.LocalStrings

/** Официальные площадки вместо неофициальных источников у легализованного в регионе тайтла. */
@Composable
internal fun TelevisionLicensedPlayback(state: ReleaseDetailsUiState) {
    val strings = LocalStrings.current
    Column(
        modifier = Modifier.padding(horizontal = TV_CONTENT_PADDING),
        verticalArrangement = Arrangement.spacedBy(TV_LICENSED_SECTION_GAP),
    ) {
        Text(
            text = state.details?.note?.takeIf { it.isNotBlank() } ?: strings.releaseLicensedNoteFallback,
            style = MaterialTheme.typography.bodyLarge,
            modifier =
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(TV_LICENSED_MESSAGE_CORNER))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(TV_LICENSED_PADDING),
        )
        Text(
            text = strings.releaseThirdPartyPlatformsDisabledHint,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.streamingPlatforms.isNotEmpty()) {
            TelevisionSectionTitle(title = strings.releaseStreamingPlatformsTitle)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(TV_LICENSED_ROW_GAP)) {
                items(state.streamingPlatforms, key = { it.id }) { platform ->
                    TelevisionStreamingPlatformCard(platform = platform)
                }
            }
        }
    }
}

@Composable
private fun TelevisionStreamingPlatformCard(platform: ReleaseStreamingPlatform) {
    val strings = LocalStrings.current
    val uriHandler = LocalUriHandler.current
    val description = strings.releaseStreamingPlatformOpenContentDescription(platform.name)
    val shape = RoundedCornerShape(TV_LICENSED_PLATFORM_CORNER)
    Row(
        modifier =
            Modifier
                .height(TV_LICENSED_PLATFORM_HEIGHT)
                .clip(shape)
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .televisionFocusable(
                    onClick = { uriHandler.openUri(platform.url) },
                    shape = shape,
                ).clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                }.padding(horizontal = TV_LICENSED_PADDING),
        horizontalArrangement = Arrangement.spacedBy(TV_LICENSED_ROW_GAP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        platform.iconUrl?.let { iconUrl ->
            AnixAsyncImage(
                model = iconUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier =
                    Modifier
                        .size(TV_LICENSED_PLATFORM_ICON_SIZE)
                        .clip(RoundedCornerShape(TV_LICENSED_ICON_CORNER)),
            )
        }
        Text(text = platform.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
    }
}

private val TV_LICENSED_SECTION_GAP = 16.dp
private val TV_LICENSED_ROW_GAP = 12.dp
private val TV_LICENSED_MESSAGE_CORNER = 16.dp
private val TV_LICENSED_PADDING = 16.dp
private val TV_LICENSED_PLATFORM_CORNER = 14.dp
private val TV_LICENSED_PLATFORM_HEIGHT = 64.dp
private val TV_LICENSED_PLATFORM_ICON_SIZE = 32.dp
private val TV_LICENSED_ICON_CORNER = 8.dp
