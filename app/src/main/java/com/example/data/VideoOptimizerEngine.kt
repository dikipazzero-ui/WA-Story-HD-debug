package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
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
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.model.VideoConfig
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

            VideoMeta(
                width = width,
                height = height,
                durationMs = durationMs,
                sizeBytes = sizeBytes,
                bitrateMbps = bitrateMbps
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    @OptIn(UnstableApi::class)
    fun buildPreviewEffects(brightnessPercent: Int, contrastPercent: Int): List<Effect> {
        val effects = mutableListOf<Effect>()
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

        val shortSide = min(meta.width, meta.height)
        val targetShortSide = config.qualityPreset.shortSidePx
        val videoEffects = buildList<Effect> {
            if (shortSide > targetShortSide && targetShortSide > 0) {
                add(Presentation.createForShortSide(targetShortSide))
            }
            addAll(buildPreviewEffects(config.brightness, config.contrast))
        }

        val encoderFactory = DefaultEncoderFactory.Builder(context)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(config.qualityPreset.bitrateBps)
                    .build()
            )
            .build()

        val cleanBaseName = baseName.replace(Regex("[^A-Za-z0-9_\\-]"), "_").ifBlank { "StoryVideo" }

        for (partIdx in 0 until totalParts) {
            val startMs = partIdx * splitMs
            val endMs = min(totalDurationMs, (partIdx + 1) * splitMs)
            val partDurationMs = (endMs - startMs).coerceAtLeast(500L)

            val partNumber = partIdx + 1
            val fileName = if (totalParts > 1) {
                "${cleanBaseName}_WA_HD_Part${partNumber}.mp4"
            } else {
                "${cleanBaseName}_WA_HD.mp4"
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

            onSegmentProgress(partNumber, totalParts, 0)

            exportSingleSegment(
                context = context,
                editedItem = editedItem,
                encoderFactory = encoderFactory,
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
        editedItem: EditedMediaItem,
        encoderFactory: DefaultEncoderFactory,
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
            .addListener(listener)
            .build()

        transformer.start(editedItem, outputPath)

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
