package com.aniko.app.feature.pairing

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aniko.app.feature.auth.AuthWordmark
import com.aniko.app.feature.television.TelevisionActionButton
import com.aniko.ui.i18n.LocalStrings
import com.aniko.ui.theme.AnixThemeTokens
import org.koin.compose.viewmodel.koinViewModel

/** Полноэкранный 10-foot QR-вход. Секретный URI существует только внутри матрицы, не в semantics. */
@Composable
fun TvQrLoginScreen(
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: TvQrLoginViewModel = koinViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> viewModel.dispatch(TvQrLoginIntent.Start)
                    Lifecycle.Event.ON_STOP -> viewModel.dispatch(TvQrLoginIntent.Stop)
                    else -> Unit
                }
            }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.dispatch(TvQrLoginIntent.Stop)
        }
    }

    Surface(modifier = modifier.fillMaxSize(), color = Color.Transparent) {
        Row(
            modifier = Modifier.fillMaxSize().padding(TV_PAIRING_PADDING),
            horizontalArrangement = Arrangement.spacedBy(TV_PAIRING_COLUMNS_GAP),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TvQrLoginDetails(
                state = state,
                onRefresh = { viewModel.dispatch(TvQrLoginIntent.Refresh) },
                onBackToLogin = onBackToLogin,
                modifier = Modifier.weight(1f),
            )
            TvQrCodePanel(state = state, modifier = Modifier.size(TV_QR_PANEL_SIZE))
        }
    }
}

@Composable
private fun TvQrLoginDetails(
    state: TvQrLoginState,
    onRefresh: () -> Unit,
    onBackToLogin: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val strings = LocalStrings.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(state.stage, state.qrCode) {
        if (state.stage == TvQrLoginStage.WAITING ||
            state.stage == TvQrLoginStage.ERROR ||
            state.stage == TvQrLoginStage.EXPIRED
        ) {
            focusRequester.requestFocus()
        }
    }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        AuthWordmark()
        Text(
            text = strings.tvPairingTitle,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(strings.tvPairingScanInstruction, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = strings.tvPairingSameWifi,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (state.stage) {
            TvQrLoginStage.WAITING -> {
                Text(strings.tvPairingCodeLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    text = state.confirmationCode.chunked(CONFIRMATION_CODE_GROUP).joinToString(" "),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(strings.tvPairingWaiting)
                Text(
                    text = strings.tvPairingRemaining(state.remainingSeconds) + " · " + state.address,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TvQrLoginStage.EXPIRED -> Text(strings.tvPairingExpired, color = AnixThemeTokens.colors.errorText)
            TvQrLoginStage.ERROR -> Text(strings.tvPairingError, color = AnixThemeTokens.colors.errorText)
            TvQrLoginStage.ACCEPTED -> Text(strings.tvPairingAccepted, color = MaterialTheme.colorScheme.primary)
            TvQrLoginStage.LOADING -> Text(strings.tvPairingWaiting)
            TvQrLoginStage.STOPPED -> Unit
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.stage != TvQrLoginStage.LOADING && state.stage != TvQrLoginStage.ACCEPTED) {
                TelevisionActionButton(
                    text =
                        if (state.stage == TvQrLoginStage.WAITING) strings.tvPairingRefresh else strings.tvPairingRetry,
                    onClick = onRefresh,
                    modifier = Modifier.focusRequester(focusRequester),
                )
            }
            TelevisionActionButton(text = strings.tvPairingBackToPassword, onClick = onBackToLogin)
        }
    }
}

@Composable
private fun TvQrCodePanel(
    state: TvQrLoginState,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.surfaceVariant, shape),
        contentAlignment = Alignment.Center,
    ) {
        val matrix = state.qrCode
        if (state.stage == TvQrLoginStage.WAITING && matrix != null) {
            QrCodeImage(matrix = matrix, modifier = Modifier.fillMaxSize().padding(8.dp))
        } else if (state.stage == TvQrLoginStage.LOADING) {
            CircularProgressIndicator()
        }
    }
}

/** Белая quiet zone сохраняется в матрице ZXing; contentDescription не содержит закодированный URI. */
@Composable
private fun QrCodeImage(
    matrix: QrCodeMatrix,
    modifier: Modifier = Modifier,
) {
    val description = LocalStrings.current.tvPairingQrDescription
    Canvas(
        modifier =
            modifier.background(Color.White).clearAndSetSemantics { contentDescription = description },
    ) {
        val cellSize = size.width / matrix.size
        for (y in 0 until matrix.size) {
            for (x in 0 until matrix.size) {
                if (matrix.isDark(x, y)) {
                    drawRect(
                        color = Color.Black,
                        topLeft = Offset(x * cellSize, y * cellSize),
                        size = Size(cellSize + QR_CELL_OVERLAP, cellSize + QR_CELL_OVERLAP),
                    )
                }
            }
        }
    }
}

private val TV_PAIRING_PADDING = 32.dp
private val TV_PAIRING_COLUMNS_GAP = 48.dp
private val TV_QR_PANEL_SIZE = 320.dp
private const val CONFIRMATION_CODE_GROUP = 3
private const val QR_CELL_OVERLAP = 0.25f
