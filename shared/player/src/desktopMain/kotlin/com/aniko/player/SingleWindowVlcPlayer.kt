package com.aniko.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo
import org.jetbrains.skia.Rect
import uk.co.caprica.vlcj.factory.MediaPlayerFactory
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.embedded.EmbeddedMediaPlayer
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormat
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.BufferFormatCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.RenderCallback
import uk.co.caprica.vlcj.player.embedded.videosurface.callback.format.RV32BufferFormat
import java.nio.ByteBuffer
import java.util.concurrent.atomic.AtomicBoolean

/** Uses one Compose surface by default; `false` retains the legacy native-window fallback for diagnostics. */
fun isSingleWindowPlayer(): Boolean = System.getProperty("aniko.singleWindowPlayer") != "false"

/** VLC decodes off-thread; the same Compose window draws video and the existing overlay. */
@Composable
internal fun SingleWindowVlcPlayer(
    url: String,
    referer: String?,
    controller: EmbedVideoController?,
) {
    val frames = remember { LatestVideoFrame() }
    val engine = rememberCanvasVlcEngine(frames, controller)
    val currentEngine = engine
    DisposableEffect(currentEngine, controller) {
        currentEngine?.bindController(controller)
        onDispose {
            currentEngine?.unbindController(controller)
        }
    }
    LaunchedEffect(currentEngine, url, referer, controller) {
        val player = currentEngine?.player ?: return@LaunchedEffect
        controller?.setExpectedSource(url)
        val resolved = DesktopStreamResolver.resolve(url, referer)
        if (resolved == null) {
            controller?.reportEngineProblem(PlaybackEngineProblem.SourceUnavailable)
        } else if (controller != null) {
            controller.startResolvedStream(resolved)
        } else {
            player.media().play(resolved.streamUrl, ":http-referrer=${resolved.referer.orEmpty()}")
        }
    }
    CanvasVideoFrames(frames)
}

@Composable
private fun rememberCanvasVlcEngine(
    frames: LatestVideoFrame,
    controller: EmbedVideoController?,
): CanvasVlcEngine? {
    var engine by remember { mutableStateOf<CanvasVlcEngine?>(null) }
    val currentController by rememberUpdatedState(controller)
    val owner = remember(frames) { NativeResourceOwner<CanvasVlcEngine> { it.releaseInBackground() } }
    DisposableEffect(owner) {
        onDispose {
            frames.close()
            owner.close()
        }
    }
    @Suppress("InjectDispatcher")
    LaunchedEffect(owner) {
        val result =
            withContext(Dispatchers.IO + NonCancellable) {
                runCatching {
                    val created = CanvasVlcEngine(frames)
                    if (owner.adopt(created)) created else null
                }.onFailure { error ->
                    if (error !is LinkageError && error !is RuntimeException) throw error
                }
            }
        if (isActive) {
            engine = result.getOrNull()
            if (result.isFailure) currentController?.reportEngineProblem(PlaybackEngineProblem.VlcUnavailable)
        }
    }
    return engine
}

@Composable
private fun CanvasVideoFrames(frames: LatestVideoFrame) {
    val renderer = remember { CanvasVideoImage() }
    val revision = remember { mutableIntStateOf(0) }
    DisposableEffect(Unit) {
        onDispose { renderer.close() }
    }
    LaunchedEffect(frames) {
        while (isActive) {
            withFrameNanos { if (frames.hasFrame()) revision.intValue++ }
        }
    }
    Canvas(Modifier.fillMaxSize()) {
        revision.intValue // Snapshot read in draw, never in the player composition.
        frames.take()?.let { frame ->
            try {
                renderer.update(frame.width, frame.height, frame.bytes)
            } finally {
                frames.recycle(frame)
            }
        }
        renderer.image?.let { image ->
            val scale = minOf(size.width / image.width, size.height / image.height)
            val width = image.width * scale
            val height = image.height * scale
            drawIntoCanvas {
                it.nativeCanvas.drawImageRect(
                    image,
                    Rect.makeXYWH((size.width - width) / 2, (size.height - height) / 2, width, height),
                )
            }
        }
    }
}

private class CanvasVideoImage {
    var image: Image? = null
        private set

    fun update(
        width: Int,
        height: Int,
        bytes: ByteArray,
    ) {
        val next =
            Image.makeRaster(
                ImageInfo(width, height, ColorType.BGRA_8888, ColorAlphaType.OPAQUE),
                bytes,
                width * RV32_BYTES_PER_PIXEL,
            )
        image?.close()
        image = next
    }

    fun close() {
        image?.close()
        image = null
    }
}

private class CanvasVlcEngine(
    private val frames: LatestVideoFrame,
) {
    private val factory = MediaPlayerFactory()
    val player: EmbeddedMediaPlayer =
        releasingOnFailure({ factory.release() }) {
            factory.mediaPlayers().newEmbeddedMediaPlayer()
        }

    private data class Binding(
        val format: BufferFormat,
        val token: Long,
    )

    @Volatile private var binding: Binding? = null

    init {
        val formats =
            object : BufferFormatCallback {
                override fun getBufferFormat(
                    sourceWidth: Int,
                    sourceHeight: Int,
                ): BufferFormat =
                    RV32BufferFormat(sourceWidth, sourceHeight).also {
                        binding = Binding(it, frames.configure(sourceWidth, sourceHeight))
                    }

                override fun newFormatSize(
                    bufferWidth: Int,
                    bufferHeight: Int,
                    displayWidth: Int,
                    displayHeight: Int,
                ) {
                    if (displayWidth in 1..bufferWidth && displayHeight in 1..bufferHeight) {
                        binding?.let { current ->
                            binding = Binding(current.format, frames.configure(displayWidth, displayHeight))
                        }
                    }
                }

                override fun allocatedBuffers(buffers: Array<out ByteBuffer>) = Unit
            }
        val render =
            object : RenderCallback {
                override fun lock(mediaPlayer: MediaPlayer) = Unit

                override fun display(
                    mediaPlayer: MediaPlayer,
                    buffers: Array<out ByteBuffer>,
                    bufferFormat: BufferFormat,
                    displayWidth: Int,
                    displayHeight: Int,
                ) {
                    val current = binding
                    if (current != null && bufferFormat === current.format && buffers.isNotEmpty()) {
                        frames.offer(current.token, buffers[0], bufferFormat.pitches[0])
                    }
                }

                override fun unlock(mediaPlayer: MediaPlayer) = Unit
            }
        releasingOnFailure({
            runCatching { player.release() }
            factory.release()
        }) {
            player.videoSurface().set(factory.videoSurfaces().newVideoSurface(formats, render, true))
        }
    }

    private var attachedController: EmbedVideoController? = null
    private val releasing = AtomicBoolean(false)

    @Synchronized
    fun bindController(controller: EmbedVideoController?) {
        if (releasing.get()) return
        attachedController?.detach()
        attachedController = controller
        controller?.attach(player)
    }

    @Synchronized
    fun unbindController(controller: EmbedVideoController?) {
        if (attachedController === controller) detachController()
    }

    @Synchronized
    private fun detachController() {
        attachedController?.detach()
        attachedController = null
    }

    fun releaseInBackground() {
        if (!releasing.compareAndSet(false, true)) return
        // Ownership can end before the binding effect is disposed: detach synchronously first.
        detachController()
        Thread {
            runCatching { player.controls().stop() }
            runCatching { player.release() }
            runCatching { factory.release() }
        }.apply {
            isDaemon = true
            name = "vlc-canvas-release"
            start()
        }
    }
}

/** Native partial construction must release its owner even when linkage or allocation throws an Error. */
@Suppress("TooGenericExceptionCaught")
private inline fun <T> releasingOnFailure(
    release: () -> Unit,
    block: () -> T,
): T =
    try {
        block()
    } catch (error: Throwable) {
        runCatching(release)
        throw error
    }
