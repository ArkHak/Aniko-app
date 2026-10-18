package com.aniko.app.feature.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.aniko.data.R
import com.aniko.player.EmbedVideoController
import com.aniko.player.EmbedVideoState
import com.aniko.ui.i18n.LocalStrings
import kotlin.math.abs

/**
 * Android: фреймворковый [MediaSession] + уведомление `Notification.MediaStyle` (без новых
 * зависимостей — всё из `android.media`/`android.app`, minSdk 26).
 *
 * - Сессия даёт системным медиа-контролам (шторка, экран блокировки Android 13+, Bluetooth-
 *   гарнитура, кнопки наушников) состояние и обратный канал команд → [EmbedVideoController].
 * - Уведомление нужно, чтобы плашка вообще появилась в шторке: на Android 13+ система рисует
 *   кнопки сама по [PlaybackState.getActions], на 8–12 — по действиям уведомления (широковещательные
 *   `PendingIntent` на приёмник с `RECEIVER_NOT_EXPORTED`, как у PiP-действий). Уведомления
 *   медиасессий освобождены от runtime-разрешения `POST_NOTIFICATIONS` (Android 13).
 * - Позиция публикуется не на каждый тик моста: [PlaybackState] сам экстраполирует её по скорости
 *   и времени обновления, поэтому состояние обновляется при смене паузы/буферизации/скорости или
 *   когда реальная позиция разошлась с экстраполяцией больше чем на [POSITION_DRIFT_MS] (перемотка).
 */
@Composable
actual fun PlayerNowPlaying(
    metadata: NowPlayingMetadata?,
    controller: EmbedVideoController,
    onNext: (() -> Unit)?,
    onPrevious: (() -> Unit)?,
) {
    val context = LocalContext.current.applicationContext
    val strings = LocalStrings.current
    val videoState by controller.state.collectAsStateWithLifecycle()
    val currentOnNext by rememberUpdatedState(onNext)
    val currentOnPrevious by rememberUpdatedState(onPrevious)
    val eligible = metadata != null && videoState.isNowPlayingEligible()

    val session =
        remember(context, controller, strings) {
            AndroidNowPlayingSession(
                context = context,
                video = controller,
                labels =
                    NowPlayingLabels(
                        channelName = strings.playbackNotificationChannelName,
                        play = strings.playerPlay,
                        pause = strings.playerPause,
                        next = strings.playerNextEpisode,
                        previous = strings.playerPrevEpisode,
                    ),
                onNext = { currentOnNext?.invoke() },
                onPrevious = { currentOnPrevious?.invoke() },
            )
        }
    DisposableEffect(session) { onDispose { session.release() } }

    LaunchedEffect(session, metadata, eligible) {
        if (!eligible || metadata == null) {
            session.hide()
            return@LaunchedEffect
        }
        session.setMetadata(metadata, artwork = null)
        // Обложка — после текста: плашка появляется сразу, постер догружается (кэш Coil общий
        // с экранами, обычно он уже в памяти).
        val artwork = metadata.artworkUrl?.let { url -> loadArtwork(context, url) }
        if (artwork != null) session.setMetadata(metadata, artwork)
    }
    LaunchedEffect(session, eligible, videoState, onNext != null, onPrevious != null) {
        if (eligible) session.updatePlayback(videoState, hasNext = onNext != null, hasPrevious = onPrevious != null)
    }
}

private suspend fun loadArtwork(
    context: Context,
    url: String,
): Bitmap? {
    val request =
        ImageRequest
            .Builder(context)
            .data(url)
            .size(ARTWORK_SIZE_PX)
            // Software-битмап: hardware-битмап нельзя положить в MediaMetadata/уведомление.
            .allowHardware(false)
            .build()
    val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult
    return result?.image?.toBitmap()
}

/** Сессия + уведомление одного экрана плеера; [release] — окончательно. */
private class AndroidNowPlayingSession(
    private val context: Context,
    private val video: EmbedVideoController,
    private val labels: NowPlayingLabels,
    private val onNext: () -> Unit,
    private val onPrevious: () -> Unit,
) {
    private val notificationManager = context.getSystemService(NotificationManager::class.java)
    private val session =
        MediaSession(context, SESSION_TAG).apply {
            setCallback(
                object : MediaSession.Callback() {
                    override fun onPlay() = video.play()

                    override fun onPause() = video.pause()

                    override fun onSeekTo(pos: Long) = video.seekTo(pos)

                    override fun onFastForward() = video.seekBy(NOW_PLAYING_SEEK_STEP_MS)

                    override fun onRewind() = video.seekBy(-NOW_PLAYING_SEEK_STEP_MS)

                    override fun onSkipToNext() = onNext()

                    override fun onSkipToPrevious() = onPrevious()
                },
            )
        }
    private val receiver =
        object : BroadcastReceiver() {
            override fun onReceive(
                context: Context,
                intent: Intent,
            ) {
                when (intent.getStringExtra(EXTRA_COMMAND)) {
                    COMMAND_TOGGLE -> video.togglePlayPause()
                    COMMAND_NEXT -> onNext()
                    COMMAND_PREVIOUS -> onPrevious()
                }
            }
        }
    private var receiverRegistered = false
    private var metadata: NowPlayingMetadata? = null
    private var artwork: Bitmap? = null
    private var lastPosted: PostedPlayback? = null
    private var hasNext = false
    private var hasPrevious = false

    init {
        receiverRegistered =
            runCatching {
                val filter = IntentFilter(ACTION_COMMAND)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    context.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    context.registerReceiver(receiver, filter)
                }
            }.isSuccess
    }

    fun setMetadata(
        metadata: NowPlayingMetadata,
        artwork: Bitmap?,
    ) {
        this.metadata = metadata
        this.artwork = artwork
        val duration = lastPosted?.durationMs
        session.setMetadata(
            MediaMetadata
                .Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, metadata.title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, metadata.subtitle)
                .apply { if (duration != null) putLong(MediaMetadata.METADATA_KEY_DURATION, duration) }
                .apply { if (artwork != null) putBitmap(MediaMetadata.METADATA_KEY_ART, artwork) }
                .build(),
        )
        session.isActive = true
        postNotification()
    }

    fun updatePlayback(
        state: EmbedVideoState,
        hasNext: Boolean,
        hasPrevious: Boolean,
    ) {
        val playbackState = state.toPlaybackStateCode()
        val now = SystemClock.elapsedRealtime()
        val posted = lastPosted
        val structuralChange =
            posted == null ||
                !posted.matches(playbackState, state) ||
                this.hasNext != hasNext ||
                this.hasPrevious != hasPrevious
        val drifted = posted != null && abs(posted.expectedPositionAt(now) - state.currentTimeMs) > POSITION_DRIFT_MS
        if (!structuralChange && !drifted) return

        val durationChanged = posted?.durationMs != state.durationMs
        this.hasNext = hasNext
        this.hasPrevious = hasPrevious
        lastPosted = PostedPlayback(playbackState, state.currentTimeMs, now, state.playbackRate, state.durationMs)
        session.setPlaybackState(
            PlaybackState
                .Builder()
                .setActions(actions(hasNext, hasPrevious))
                .setState(
                    playbackState,
                    state.currentTimeMs,
                    if (playbackState == PlaybackState.STATE_PLAYING) state.playbackRate else 0f,
                    now,
                ).build(),
        )
        val currentMetadata = metadata
        if (durationChanged && currentMetadata != null) {
            setMetadata(currentMetadata, artwork)
        } else if (structuralChange) {
            postNotification()
        }
    }

    fun hide() {
        session.isActive = false
        runCatching { notificationManager.cancel(NOTIFICATION_ID) }
    }

    fun release() {
        hide()
        session.release()
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(receiver) }
            receiverRegistered = false
        }
    }

    @Suppress("SpreadOperator") // `setShowActionsInCompactView` — vararg, массив из 1–3 элементов
    private fun postNotification() {
        val metadata = metadata ?: return
        val playing = lastPosted?.state == PlaybackState.STATE_PLAYING
        ensureChannel()
        val actions =
            buildList {
                if (hasPrevious) add(action(android.R.drawable.ic_media_previous, labels.previous, COMMAND_PREVIOUS))
                if (playing) {
                    add(action(android.R.drawable.ic_media_pause, labels.pause, COMMAND_TOGGLE))
                } else {
                    add(action(android.R.drawable.ic_media_play, labels.play, COMMAND_TOGGLE))
                }
                if (hasNext) add(action(android.R.drawable.ic_media_next, labels.next, COMMAND_NEXT))
            }
        // Не больше трёх действий — все помещаются в компактный вид.
        val compact = IntArray(actions.size) { it }
        val notification =
            Notification
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_aniko_notification)
                .setContentTitle(metadata.title)
                .setContentText(metadata.subtitle)
                .setLargeIcon(artwork)
                .setContentIntent(launchIntent())
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setOngoing(playing)
                .setStyle(
                    Notification
                        .MediaStyle()
                        .setMediaSession(session.sessionToken)
                        .setShowActionsInCompactView(*compact),
                ).apply { actions.forEach { addAction(it) } }
                .build()
        runCatching { notificationManager.notify(NOTIFICATION_ID, notification) }
    }

    private fun action(
        icon: Int,
        title: String,
        command: String,
    ): Notification.Action =
        Notification.Action
            .Builder(
                Icon.createWithResource(context, icon),
                title,
                PendingIntent.getBroadcast(
                    context,
                    command.hashCode(),
                    Intent(ACTION_COMMAND).setPackage(context.packageName).putExtra(EXTRA_COMMAND, command),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            ).build()

    private fun launchIntent(): PendingIntent? =
        context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { intent ->
            PendingIntent.getActivity(
                context,
                0,
                intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

    private fun ensureChannel() {
        // Идемпотентно: повторный вызов с тем же id только обновляет имя (смена языка).
        val channel = NotificationChannel(CHANNEL_ID, labels.channelName, NotificationManager.IMPORTANCE_LOW)
        channel.setShowBadge(false)
        runCatching { notificationManager.createNotificationChannel(channel) }
    }

    private fun actions(
        hasNext: Boolean,
        hasPrevious: Boolean,
    ): Long {
        var actions =
            PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                PlaybackState.ACTION_SEEK_TO or PlaybackState.ACTION_FAST_FORWARD or PlaybackState.ACTION_REWIND
        if (hasNext) actions = actions or PlaybackState.ACTION_SKIP_TO_NEXT
        if (hasPrevious) actions = actions or PlaybackState.ACTION_SKIP_TO_PREVIOUS
        return actions
    }
}

/** Локализованные подписи канала и кнопок уведомления (снимаются из `Strings` в композиции). */
private data class NowPlayingLabels(
    val channelName: String,
    val play: String,
    val pause: String,
    val next: String,
    val previous: String,
)

/** Последнее опубликованное состояние — для экстраполяции позиции и подавления лишних обновлений. */
private data class PostedPlayback(
    val state: Int,
    val positionMs: Long,
    val atElapsedMs: Long,
    val rate: Float,
    val durationMs: Long?,
) {
    fun matches(
        state: Int,
        video: EmbedVideoState,
    ): Boolean = this.state == state && rate == video.playbackRate && durationMs == video.durationMs

    fun expectedPositionAt(nowElapsedMs: Long): Long =
        if (state == PlaybackState.STATE_PLAYING) {
            positionMs + ((nowElapsedMs - atElapsedMs) * rate).toLong()
        } else {
            positionMs
        }
}

private fun EmbedVideoState.toPlaybackStateCode(): Int =
    when {
        // Мост может держать `isBuffering` и после паузы (замечено вживую: плашка крутила
        // спиннер на паузе) — буферизация значима только во время игры.
        !isPlaying -> PlaybackState.STATE_PAUSED
        isBuffering -> PlaybackState.STATE_BUFFERING
        else -> PlaybackState.STATE_PLAYING
    }

private const val SESSION_TAG = "AnikoPlayer"
private const val CHANNEL_ID = "aniko_playback"
private const val NOTIFICATION_ID = 0x41_4E_50 // "ANP"
private const val ACTION_COMMAND = "com.aniko.app.NOW_PLAYING_COMMAND"
private const val EXTRA_COMMAND = "command"
private const val COMMAND_TOGGLE = "toggle"
private const val COMMAND_NEXT = "next"
private const val COMMAND_PREVIOUS = "previous"
private const val POSITION_DRIFT_MS = 1_500L
private const val ARTWORK_SIZE_PX = 512
