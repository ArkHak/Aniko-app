package com.aniko.app.feature.pairing

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

actual fun isPhoneTvPairingSupported(): Boolean = false

@Composable
actual fun TvPairingCameraContent(
    onQrCodeScanned: (String) -> Unit,
    onCameraError: () -> Unit,
    modifier: Modifier,
) = Unit
