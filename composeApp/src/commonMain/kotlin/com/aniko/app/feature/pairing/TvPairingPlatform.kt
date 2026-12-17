package com.aniko.app.feature.pairing

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Пункт сканера показывается только на Android-телефоне, не на TV/Desktop/iOS. */
expect fun isPhoneTvPairingSupported(): Boolean

/**
 * Android actual содержит runtime permission, CameraX Preview и ML Kit scanner. Остальные платформы
 * имеют пустую реализацию: маршрут там скрыт, но common NavGraph остаётся единым.
 */
@Composable
expect fun TvPairingCameraContent(
    onQrCodeScanned: (String) -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier = Modifier,
)
