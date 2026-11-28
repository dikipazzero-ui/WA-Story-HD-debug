package com.example.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.media.ExifInterface
import android.net.Uri
import com.example.model.PhotoAspectTarget
import com.example.model.PhotoConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class DecodedPhotoSource(
    val bitmap: Bitmap,
    val originalWidth: Int,
    val originalHeight: Int
)

data class PhotoOptimizeResult(
    val previewBitmap: Bitmap,
    val outputWidth: Int,
    val outputHeight: Int,
    val outputBytes: Long,
    val isSafeSize: Boolean,
    val outputFile: File
)

object PhotoOptimizerEngine {

    private const val MAX_SAFE_BYTES = 1_887_436L // 1.8 MB

    suspend fun decodeOrientedBitmap(
        context: Context,
        uri: Uri
    ): DecodedPhotoSource = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        val rawW = boundsOpts.outWidth.coerceAtLeast(1)
        val rawH = boundsOpts.outHeight.coerceAtLeast(1)

        // Prevent OOM on ultra-high-megapixel camera files while keeping >2K headroom
        var sampleSize = 1
        val maxDecodeSide = 4096
        while ((rawW / sampleSize) > maxDecodeSide || (rawH / sampleSize) > maxDecodeSide) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: error("Gagal mendekode gambar")

        val orientation = resolver.openInputStream(uri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val oriented = applyExifOrientation(decoded, orientation)
        val rotated = orientation == ExifInterface.ORIENTATION_ROTATE_90 ||
            orientation == ExifInterface.ORIENTATION_ROTATE_270 ||
            orientation == ExifInterface.ORIENTATION_TRANSPOSE ||
            orientation == ExifInterface.ORIENTATION_TRANSVERSE

        val trueOrigW = if (rotated) rawH else rawW
        val trueOrigH = if (rotated) rawW else rawH

        DecodedPhotoSource(
            bitmap = oriented,
            originalWidth = trueOrigW,
            originalHeight = trueOrigH
        )
    }

    suspend fun optimizePhoto(
        context: Context,
        source: Bitmap,
        config: PhotoConfig,
        outputFile: File
    ): PhotoOptimizeResult = withContext(Dispatchers.Default) {
        val srcW = source.width
        val srcH = source.height

        var targetW = srcW
        var targetH = srcH

        when (config.aspectTarget) {
            PhotoAspectTarget.ORIGINAL -> {
                val maxDim = config.resolutionTarget.maxWidthPx
                if (maxDim > 0 && srcW > maxDim) {
                    val scale = maxDim.toFloat() / srcW.toFloat()
                    targetW = maxDim
                    targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                }
            }
            PhotoAspectTarget.RATIO_9_16_BLUR,
            PhotoAspectTarget.RATIO_9_16_CROP -> {
                val baseW = if (config.resolutionTarget.maxWidthPx == 1440) 1440 else 1080
                targetW = baseW
                targetH = (baseW * 16f / 9f).roundToInt()
            }
        }

        val outBitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(outBitmap)

        val colorMatrix = buildColorMatrix(
            contrastPercent = config.contrast,
            saturationPercent = config.saturation,
            brightnessScale = 1f
        )
        val fgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }

        when (config.aspectTarget) {
            PhotoAspectTarget.ORIGINAL -> {
                val dst = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())
                canvas.drawBitmap(source, null, dst, fgPaint)
            }
            PhotoAspectTarget.RATIO_9_16_BLUR -> {
                val blurredBg = createFastBlurredBackdrop(source, targetW, targetH)
                val bgMatrix = buildColorMatrix(
                    contrastPercent = config.contrast,
                    saturationPercent = config.saturation,
                    brightnessScale = 0.65f
                )
                val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(bgMatrix)
                }
                canvas.drawBitmap(blurredBg, null, RectF(0f, 0f, targetW.toFloat(), targetH.toFloat()), bgPaint)
                blurredBg.recycle()

                val fitScale = min(targetW.toFloat() / srcW.toFloat(), targetH.toFloat() / srcH.toFloat())
                val fgW = srcW * fitScale
                val fgH = srcH * fitScale
                val left = (targetW - fgW) / 2f
                val top = (targetH - fgH) / 2f
                canvas.drawBitmap(source, null, RectF(left, top, left + fgW, top + fgH), fgPaint)
            }
            PhotoAspectTarget.RATIO_9_16_CROP -> {
                val cropScale = max(targetW.toFloat() / srcW.toFloat(), targetH.toFloat() / srcH.toFloat())
                val drawW = srcW * cropScale
                val drawH = srcH * cropScale
                val left = (targetW - drawW) / 2f
                val top = (targetH - drawH) / 2f
                canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), fgPaint)
            }
        }

        // Apply 3x3 Convolution Sharpening
        if (config.sharpen > 0) {
            applySharpenKernel(outBitmap, config.sharpen / 100f)
        }

        // Encode JPEG with Smart Cap (< 1.8 MB)
        var quality = config.quality.coerceIn(60, 100)
        var encodedBytes = compressJpeg(outBitmap, quality)

        if (config.smartCap && encodedBytes.size > MAX_SAFE_BYTES) {
            var attempts = 0
            while (encodedBytes.size > MAX_SAFE_BYTES && quality > 65 && attempts < 6) {
                quality = (quality - 5).coerceAtLeast(65)
                encodedBytes = compressJpeg(outBitmap, quality)
                attempts++
            }
        }

        withContext(Dispatchers.IO) {
            outputFile.parentFile?.mkdirs()
            outputFile.writeBytes(encodedBytes)
        }

        // Decode compressed bytes for accurate WYSIWYG preview (capped to 1440px max side for UI)
        val previewBitmap = createUiPreviewBitmap(outBitmap, targetW, targetH)
        if (previewBitmap !== outBitmap) {
            outBitmap.recycle()
        }

        PhotoOptimizeResult(
            previewBitmap = previewBitmap,
            outputWidth = targetW,
            outputHeight = targetH,
            outputBytes = encodedBytes.size.toLong(),
            isSafeSize = encodedBytes.size.toLong() <= MAX_SAFE_BYTES,
            outputFile = outputFile
        )
    }

    fun buildMatchedOriginalPreview(
        source: Bitmap,
        targetWidth: Int,
        targetHeight: Int,
        aspectTarget: PhotoAspectTarget
    ): Bitmap {
        val previewScale = min(1f, 1280f / max(targetWidth, targetHeight).toFloat())
        val pW = (targetWidth * previewScale).roundToInt().coerceAtLeast(1)
        val pH = (targetHeight * previewScale).roundToInt().coerceAtLeast(1)

        val result = Bitmap.createBitmap(pW, pH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(result)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        when (aspectTarget) {
            PhotoAspectTarget.ORIGINAL -> {
                canvas.drawBitmap(source, null, RectF(0f, 0f, pW.toFloat(), pH.toFloat()), paint)
            }
            PhotoAspectTarget.RATIO_9_16_BLUR -> {
                canvas.drawColor(0xFF0B141A.toInt())
                val fitScale = min(pW.toFloat() / source.width, pH.toFloat() / source.height)
                val fgW = source.width * fitScale
                val fgH = source.height * fitScale
                val left = (pW - fgW) / 2f
                val top = (pH - fgH) / 2f
                canvas.drawBitmap(source, null, RectF(left, top, left + fgW, top + fgH), paint)
            }
            PhotoAspectTarget.RATIO_9_16_CROP -> {
                val cropScale = max(pW.toFloat() / source.width, pH.toFloat() / source.height)
                val drawW = source.width * cropScale
                val drawH = source.height * cropScale
                val left = (pW - drawW) / 2f
                val top = (pH - drawH) / 2f
                canvas.drawBitmap(source, null, RectF(left, top, left + drawW, top + drawH), paint)
            }
        }
        return result
    }

    private fun createUiPreviewBitmap(bitmap: Bitmap, w: Int, h: Int): Bitmap {
        val maxSide = max(w, h)
        if (maxSide <= 1280) return bitmap
        val scale = 1280f / maxSide.toFloat()
        val pW = (w * scale).roundToInt().coerceAtLeast(1)
        val pH = (h * scale).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, pW, pH, true)
    }

    private fun compressJpeg(bitmap: Bitmap, quality: Int): ByteArray {
        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, quality, stream)
        return stream.toByteArray()
    }

    private fun buildColorMatrix(
        contrastPercent: Int,
        saturationPercent: Int,
        brightnessScale: Float
    ): ColorMatrix {
        val matrix = ColorMatrix()
        matrix.setSaturation((1f + saturationPercent / 100f).coerceAtLeast(0f))

        val c = (1f + contrastPercent / 100f).coerceAtLeast(0.1f)
        val t = 128f * (1f - c)
        val contrastAndBright = ColorMatrix(
            floatArrayOf(
                c * brightnessScale, 0f, 0f, 0f, t * brightnessScale,
                0f, c * brightnessScale, 0f, 0f, t * brightnessScale,
                0f, 0f, c * brightnessScale, 0f, t * brightnessScale,
                0f, 0f, 0f, 1f, 0f
            )
        )
        matrix.postConcat(contrastAndBright)
        return matrix
    }

    private fun createFastBlurredBackdrop(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val aspect = targetW.toFloat() / targetH.toFloat()
        val smallH = 120
        val smallW = (smallH * aspect).roundToInt().coerceAtLeast(48)

        val small = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(small)
        val scale = max(smallW.toFloat() / source.width, smallH.toFloat() / source.height) * 1.1f
        val drawW = source.width * scale
        val drawH = source.height * scale
        val left = (smallW - drawW) / 2f
        val top = (smallH - drawH) / 2f
        canvas.drawBitmap(
            source,
            null,
            RectF(left, top, left + drawW, top + drawH),
            Paint(Paint.FILTER_BITMAP_FLAG)
        )

        // Fast 2-pass box blur on tiny bitmap (instant & smooth)
        boxBlurInPlace(small, radius = 4, passes = 2)
        return small
    }

    private fun boxBlurInPlace(bitmap: Bitmap, radius: Int, passes: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val pixels = IntArray(w * h)
        val temp = IntArray(w * h)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)

        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val rowOffset = y * w
                for (x in 0 until w) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    var count = 0
                    val xStart = max(0, x - radius)
                    val xEnd = min(w - 1, x + radius)
                    for (nx in xStart..xEnd) {
                        val px = pixels[rowOffset + nx]
                        rSum += (px ushr 16) and 0xFF
                        gSum += (px ushr 8) and 0xFF
                        bSum += px and 0xFF
                        count++
                    }
                    temp[rowOffset + x] = (0xFF shl 24) or
                        ((rSum / count) shl 16) or
                        ((gSum / count) shl 8) or
                        (bSum / count)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                for (y in 0 until h) {
                    var rSum = 0
                    var gSum = 0
                    var bSum = 0
                    var count = 0
                    val yStart = max(0, y - radius)
                    val yEnd = min(h - 1, y + radius)
                    for (ny in yStart..yEnd) {
                        val px = temp[ny * w + x]
                        rSum += (px ushr 16) and 0xFF
                        gSum += (px ushr 8) and 0xFF
                        bSum += px and 0xFF
                        count++
                    }
                    pixels[y * w + x] = (0xFF shl 24) or
                        ((rSum / count) shl 16) or
                        ((gSum / count) shl 8) or
                        (bSum / count)
                }
            }
        }
        bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
    }

    private fun applySharpenKernel(bitmap: Bitmap, amount: Float) {
        val strength = amount * 0.85f
        if (strength <= 0.01f) return

        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)

        val centerWeight = 1f + 4f * strength
        val neighborWeight = -strength

        for (y in 0 until h) {
            val yUp = max(0, y - 1) * w
            val yMid = y * w
            val yDown = min(h - 1, y + 1) * w

            for (x in 0 until w) {
                val xLeft = max(0, x - 1)
                val xRight = min(w - 1, x + 1)

                val c = src[yMid + x]
                val up = src[yUp + x]
                val down = src[yDown + x]
                val left = src[yMid + xLeft]
                val right = src[yMid + xRight]

                val a = c and 0xFF000000.toInt()

                val r = (((c ushr 16) and 0xFF) * centerWeight +
                    (((up ushr 16) and 0xFF) + ((down ushr 16) and 0xFF) +
                        ((left ushr 16) and 0xFF) + ((right ushr 16) and 0xFF)) * neighborWeight)
                    .roundToInt().coerceIn(0, 255)

                val g = (((c ushr 8) and 0xFF) * centerWeight +
                    (((up ushr 8) and 0xFF) + ((down ushr 8) and 0xFF) +
                        ((left ushr 8) and 0xFF) + ((right ushr 8) and 0xFF)) * neighborWeight)
                    .roundToInt().coerceIn(0, 255)

                val b = ((c and 0xFF) * centerWeight +
                    ((up and 0xFF) + (down and 0xFF) +
                        (left and 0xFF) + (right and 0xFF)) * neighborWeight)
                    .roundToInt().coerceIn(0, 255)

                dst[yMid + x] = a or (r shl 16) or (g shl 8) or b
            }
        }

        bitmap.setPixels(dst, 0, w, 0, 0, w, h)
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.setRotate(180f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> {
                matrix.setRotate(180f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.setRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.setRotate(90f)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.setRotate(-90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.setRotate(-90f)
            else -> return bitmap
        }
        val transformed = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (transformed !== bitmap) bitmap.recycle()
        return transformed
    }
}
