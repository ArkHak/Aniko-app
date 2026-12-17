package com.aniko.app.feature.pairing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.ui.component.AnixIcon
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.i18n.Strings
import com.aniko.ui.theme.AnixThemeTokens
import org.koin.compose.viewmodel.koinViewModel

/** Экран Android-телефона: camera → сверка кода → явное подтверждение → результат. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhoneTvPairingScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: PhoneTvPairingViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val strings = LocalStrings.current
    Scaffold(
        modifier = modifier,
        topBar = {
            TopAppBar(
                title = { Text(strings.settingsTvPairing) },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { contentDescription = strings.backContentDescription },
                    ) {
                        AnixIcon(name = "arrow_back", contentDescription = null)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Box(modifier = Modifier.fillMaxSize().padding(padding)) {
            when (state.stage) {
                PhoneTvPairingStage.SCANNING -> ScannerContent(viewModel)
                PhoneTvPairingStage.CONFIRMATION -> ConfirmationContent(state, viewModel)
                PhoneTvPairingStage.SENDING -> CenteredMessage(strings.phonePairingSending, loading = true)
                PhoneTvPairingStage.SUCCESS -> SuccessContent(onBack)
                PhoneTvPairingStage.ERROR -> ErrorContent(state, viewModel)
            }
        }
    }
}

@Composable
private fun ScannerContent(viewModel: PhoneTvPairingViewModel) {
    val strings = LocalStrings.current
    Box(modifier = Modifier.fillMaxSize()) {
        TvPairingCameraContent(
            onQrCodeScanned = { viewModel.dispatch(PhoneTvPairingIntent.QrScanned(it)) },
            onCameraError = { viewModel.dispatch(PhoneTvPairingIntent.CameraError) },
            modifier = Modifier.fillMaxSize(),
        )
        Surface(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            color = MaterialTheme.colorScheme.surface.copy(alpha = SCANNER_HINT_ALPHA),
            shape = MaterialTheme.shapes.large,
        ) {
            Text(
                text = strings.phonePairingScannerHint,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

@Composable
private fun ConfirmationContent(
    state: PhoneTvPairingState,
    viewModel: PhoneTvPairingViewModel,
) {
    val strings = LocalStrings.current
    PairingFormColumn {
        Text(strings.phonePairingConfirmTitle, style = MaterialTheme.typography.headlineSmall)
        Text(strings.phonePairingConfirmHint, textAlign = TextAlign.Center)
        Text(strings.phonePairingCodeLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            text =
                state.offer
                    ?.confirmationCode
                    .orEmpty()
                    .chunked(CONFIRMATION_CODE_GROUP)
                    .joinToString(" "),
            style = MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
        )
        Button(
            onClick = { viewModel.dispatch(PhoneTvPairingIntent.Confirm) },
            modifier = Modifier.fillMaxWidth().heightIn(min = AnixThemeTokens.dimens.minTouchTarget),
        ) {
            Text(strings.phonePairingConfirmAction)
        }
        TextButton(onClick = { viewModel.dispatch(PhoneTvPairingIntent.Rescan) }) {
            Text(strings.phonePairingRescan)
        }
    }
}

@Composable
private fun SuccessContent(onBack: () -> Unit) {
    val strings = LocalStrings.current
    PairingFormColumn {
        AnixIcon(
            name = "check_circle",
            contentDescription = null,
            modifier = Modifier.size(56.dp),
            tint = MaterialTheme.colorScheme.primary,
        )
        Text(strings.phonePairingSuccessTitle, style = MaterialTheme.typography.headlineSmall)
        Text(strings.phonePairingSuccessHint, textAlign = TextAlign.Center)
        Button(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text(strings.phonePairingDone) }
    }
}

@Composable
private fun ErrorContent(
    state: PhoneTvPairingState,
    viewModel: PhoneTvPairingViewModel,
) {
    val strings = LocalStrings.current
    PairingFormColumn {
        Text(
            text = state.error?.toMessage(strings) ?: strings.phonePairingUnavailable,
            color = AnixThemeTokens.colors.errorText,
            textAlign = TextAlign.Center,
        )
        if (state.offer != null &&
            state.error != PhoneTvPairingError.EXPIRED &&
            state.error != PhoneTvPairingError.UNAUTHORIZED
        ) {
            Button(
                onClick = { viewModel.dispatch(PhoneTvPairingIntent.Confirm) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(strings.phonePairingRetry)
            }
        }
        TextButton(onClick = { viewModel.dispatch(PhoneTvPairingIntent.Rescan) }) {
            Text(strings.phonePairingRescan)
        }
    }
}

@Composable
private fun CenteredMessage(
    message: String,
    loading: Boolean = false,
) {
    PairingFormColumn {
        if (loading) CircularProgressIndicator()
        Text(message, textAlign = TextAlign.Center)
    }
}

@Composable
private fun PairingFormColumn(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        content = content,
    )
}

private fun PhoneTvPairingError.toMessage(strings: Strings): String =
    when (this) {
        PhoneTvPairingError.INVALID_QR -> strings.phonePairingInvalidQr
        PhoneTvPairingError.EXPIRED -> strings.phonePairingExpired
        PhoneTvPairingError.NETWORK -> strings.phonePairingNetworkError
        PhoneTvPairingError.REJECTED -> strings.phonePairingRejected
        PhoneTvPairingError.UNAUTHORIZED -> strings.phonePairingUnauthorized
        PhoneTvPairingError.UNAVAILABLE -> strings.phonePairingUnavailable
    }

private const val SCANNER_HINT_ALPHA = 0.9f
private const val CONFIRMATION_CODE_GROUP = 3
