package com.example.data

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import androidx.annotation.OptIn
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Brightness
import androidx.media3.effect.Contrast
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.model.VideoConfig
import com.example.model.VideoFpsMode
import com.example.model.VideoMeta
import com.example.model.VideoPartResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.ceil
import kotlin.math.min

object VideoOptimizerEngine {

    suspend fun inspectVideo(
        context: Context,
        uri: Uri,
        sizeBytes: Long
    ): VideoMeta = withContext(Dispatchers.IO) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, uri)
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L

            val isRotated = rotation == 90 || rotation == 270
            val width = if (isRotated) rawH else rawW
            val height = if (isRotated) rawW else rawH

            val durationSec = durationMs / 1000.0
            val bitrateMbps = if (durationSec > 0.0 && sizeBytes > 0L) {
                (sizeBytes * 8.0) / durationSec / 1_000_000.0
            } else {
                0.0
            }

            var fps = extractFrameRateFromExtractor(context, uri)
            if (fps <= 0f && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && durationSec > 0.0) {
                val frameCount = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toLongOrNull() ?: 0L
                if (frameCount > 0L) {
                    fps = (frameCount / durationSec).toFloat()
                }
            }

            VideoMeta(
                width = width,
                height = height,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                bitrateMbps = bitrateMbps,
                fps = fps
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun extractFrameRateFromExtractor(context: Context, uri: Uri): Float {
        val extractor = MediaExtractor()
        return try {
            extractor.setDataSource(context, uri, null)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty()
                if (mime.startsWith("video/") && format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                    val value = runCatching { format.getFloat(MediaFormat.KEY_FRAME_RATE) }
                        .getOrElse {
                            runCatching { format.getInteger(MediaFormat.KEY_FRAME_RATE).toFloat() }.getOrDefault(0f)
                        }
                    if (value > 0f) return value
                }
            }
            0f
        } catch (_: Exception) {
            0f
        } finally {
            runCatching { extractor.release() }
        }
    }

    @OptIn(UnstableApi::class)
    fun buildPreviewEffects(
        hdSharpenPercent: Int,
        brightnessPercent: Int,
        contrastPercent: Int
    ): List<Effect> {
        val effects = mutableListOf<Effect>()
        if (hdSharpenPercent > 0) {
            effects.add(
                StoryVideoGlEffect(
                    interpolateTo60Fps = false,
                    sharpenAmount = (hdSharpenPercent / 100f).coerceIn(0f, 0.7f)
                )
            )
        }
        if (brightnessPercent != 0) {
            effects.add(Brightness((brightnessPercent / 100f).coerceIn(-0.9f, 0.9f)))
        }
        if (contrastPercent != 0) {
            effects.add(Contrast((contrastPercent / 100f).coerceIn(-0.9f, 0.9f)))
        }
        return effects
    }

    @OptIn(UnstableApi::class)
    suspend fun processAndSplitVideo(
        context: Context,
        sourceUri: Uri,
        baseName: String,
        meta: VideoMeta,
        config: VideoConfig,
        onSegmentProgress: (partIndex: Int, totalParts: Int, progressPercent: Int) -> Unit,
        onPartCompleted: (VideoPartResult) -> Unit
    ) = withContext(Dispatchers.Main) {
        val totalDurationMs = meta.durationMs.coerceAtLeast(1000L)
        val splitMs = if (config.splitMode.seconds > 0) {
            config.splitMode.seconds * 1000L
        } else {
            totalDurationMs
        }

        val totalParts = ceil(totalDurationMs.toDouble() / splitMs.toDouble()).toInt().coerceAtLeast(1)
        val outDir = File(context.cacheDir, "video_parts").apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        val is60Fps = config.fpsMode == VideoFpsMode.SMOOTH_60
        val shortSide = min(meta.width, meta.height)
        val targetShortSide = config.qualityPreset.shortSidePx
        val sourceBitrateBps = (meta.bitrateMbps * 1_000_000.0).toInt()
        val targetBitrate = when (config.qualityPreset) {
            com.example.model.VideoQualityPreset.ORIGINAL -> {
                val base = if (is60Fps) config.qualityPreset.bitrateBps60 else config.qualityPreset.bitrateBps30
                kotlin.math.max(base, sourceBitrateBps.coerceAtMost(12_000_000))
            }
            else -> if (is60Fps) config.qualityPreset.bitrateBps60 else config.qualityPreset.bitrateBps30
        }

        val videoEffects = buildList<Effect> {
            // Normalize resolution to exact target (upscales blurry 480p/540p OR downscales 4K/1080p)
            if (targetShortSide > 0 && shortSide != targetShortSide) {
                add(Presentation.createForShortSide(targetShortSide))
            }
            if (is60Fps || config.hdSharpen > 0) {
                add(
                    StoryVideoGlEffect(
                        interpolateTo60Fps = is60Fps,
                        sharpenAmount = (config.hdSharpen / 100f).coerceIn(0f, 0.7f)
                    )
                )
            }
            if (config.brightness != 0) {
                add(Brightness((config.brightness / 100f).coerceIn(-0.9f, 0.9f)))
            }
            if (config.contrast != 0) {
                add(Contrast((config.contrast / 100f).coerceIn(-0.9f, 0.9f)))
            }
        }

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setEnableFallback(true)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(targetBitrate)
                    .setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                    .setiFrameIntervalSeconds(1f)
                    .build()
            )
            .build()

        val cleanBaseName = baseName.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "StoryVideo" }
        val fpsTag = if (is60Fps) "_60fps" else ""

        for (partIdx in 0 until totalParts) {
            val startMs = partIdx * splitMs
            val endMs = min(totalDurationMs, (partIdx + 1) * splitMs)
            val partDurationMs = (endMs - startMs).coerceAtLeast(500L)

            val partNumber = partIdx + 1
            val fileName = if (totalParts > 1) {
                "${cleanBaseName}_WA_HD${fpsTag}_Part${partNumber}.mp4"
            } else {
                "${cleanBaseName}_WA_HD${fpsTag}.mp4"
            }
            val outputFile = File(outDir, fileName)
            if (outputFile.exists()) outputFile.delete()

            val mediaItem = MediaItem.Builder()
                .setUri(sourceUri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(startMs)
                        .setEndPositionMs(endMs)
                        .build()
                )
                .build()

            val editedItem = EditedMediaItem.Builder(mediaItem)
                .setEffects(Effects(emptyList(), videoEffects))
                .build()

            val sequence = EditedMediaItemSequence.withAudioAndVideoFrom(listOf(editedItem))
            val composition = Composition.Builder(sequence)
                .setHdrMode(Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build()

            val trimOnly = videoEffects.isEmpty() &&
                config.qualityPreset == com.example.model.VideoQualityPreset.ORIGINAL

            onSegmentProgress(partNumber, totalParts, 0)

            exportSingleSegment(
                context = context,
                composition = composition,
                encoderFactory = encoderFactory,
                enableTrimOptimization = trimOnly,
                outputPath = outputFile.absolutePath,
                onProgress = { pct -> onSegmentProgress(partNumber, totalParts, pct) }
            )

            onPartCompleted(
                VideoPartResult(
                    partNumber = partNumber,
                    totalParts = totalParts,
                    durationMs = partDurationMs,
                    sizeBytes = outputFile.length(),
                    file = outputFile,
                    fileName = fileName
                )
            )
        }
    }

    @OptIn(UnstableApi::class)
    private suspend fun exportSingleSegment(
        context: Context,
        composition: Composition,
        encoderFactory: DefaultEncoderFactory,
        enableTrimOptimization: Boolean,
        outputPath: String,
        onProgress: (Int) -> Unit
    ) = suspendCancellableCoroutine { cont ->
        val listener = object : Transformer.Listener {
            override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                onProgress(100)
                if (cont.isActive) cont.resume(Unit)
            }

            override fun onError(
                composition: Composition,
                exportResult: ExportResult,
                exportException: ExportException
            ) {
                if (cont.isActive) cont.resumeWithException(exportException)
            }
        }

        val transformer = Transformer.Builder(context)
            .setVideoMimeType(MimeTypes.VIDEO_H264)
            .setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(encoderFactory)
            .experimentalSetTrimOptimizationEnabled(enableTrimOptimization)
            .addListener(listener)
            .build()

        transformer.start(composition, outputPath)

        val progressJob = kotlinx.coroutines.CoroutineScope(Dispatchers.Main).launch {
            val holder = ProgressHolder()
            while (isActive && cont.isActive) {
                val state = transformer.getProgress(holder)
                if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                    onProgress(holder.progress.coerceIn(0, 99))
                }
                if (state == Transformer.PROGRESS_STATE_NOT_STARTED) break
                delay(200)
            }
        }

        cont.invokeOnCancellation {
            progressJob.cancel()
            transformer.cancel()
        }
    }
}
