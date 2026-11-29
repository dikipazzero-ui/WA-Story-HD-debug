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

    // WhatsApp Status preserves detail best when JPEG stays <= 1.25 MB at 1080p
    private const val MAX_SAFE_BYTES = 1_310_720L // 1.25 MB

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
                val maxShort = config.resolutionTarget.maxShortSidePx
                val maxLong = config.resolutionTarget.maxLongSidePx
                if (maxShort > 0 && maxLong > 0) {
                    val isPortrait = srcH >= srcW
                    val boundW = if (isPortrait) maxShort else maxLong
                    val boundH = if (isPortrait) maxLong else maxShort
                    val scale = min(boundW.toFloat() / srcW.toFloat(), boundH.toFloat() / srcH.toFloat())
                    if (scale < 1f) {
                        targetW = (srcW * scale).roundToInt().coerceAtLeast(1)
                        targetH = (srcH * scale).roundToInt().coerceAtLeast(1)
                    }
                }
            }
            PhotoAspectTarget.RATIO_9_16_BLUR,
            PhotoAspectTarget.RATIO_9_16_CROP -> {
                val baseW = if (config.resolutionTarget.maxShortSidePx == 1440) 1440 else 1080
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

        // Pro Dual-Stage HD Sharpening & Local Clarity
        if (config.sharpen > 0) {
            applyProHdSharpenAndClarity(outBitmap, config.sharpen / 100f)
        }

        var quality = config.quality.coerceIn(60, 100)
        var encodedBytes = compressJpeg(outBitmap, quality)

        if (config.smartCap && encodedBytes.size > MAX_SAFE_BYTES) {
            var attempts = 0
            while (encodedBytes.size > MAX_SAFE_BYTES && quality > 65 && attempts < 7) {
                quality = (quality - 4).coerceAtLeast(65)
                encodedBytes = compressJpeg(outBitmap, quality)
                attempts++
            }
        }

        withContext(Dispatchers.IO) {
            outputFile.parentFile?.mkdirs()
            outputFile.writeBytes(encodedBytes)
        }

        // Decode compressed bytes so UI preview reflects the exact output JPEG
        val decodedPreview = BitmapFactory.decodeByteArray(encodedBytes, 0, encodedBytes.size)
        val previewBitmap = if (decodedPreview != null) {
            val scaled = createUiPreviewBitmap(decodedPreview, targetW, targetH)
            if (scaled !== decodedPreview) decodedPreview.recycle()
            outBitmap.recycle()
            scaled
        } else {
            val scaled = createUiPreviewBitmap(outBitmap, targetW, targetH)
            if (scaled !== outBitmap) outBitmap.recycle()
            scaled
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

    /**
     * Combines fine 1px edge sharpening with 2px local clarity micro-contrast
     * so fine text, eyes, and textures survive WhatsApp JPEG recompression.
     */
    private fun applyProHdSharpenAndClarity(bitmap: Bitmap, amount: Float) {
        val fineStrength = (amount * 1.45f).coerceIn(0f, 1.45f)
        val clarityStrength = (amount * 0.38f).coerceIn(0f, 0.38f)
        if (fineStrength <= 0.01f) return

        val w = bitmap.width
        val h = bitmap.height
        val src = IntArray(w * h)
        val dst = IntArray(w * h)
        bitmap.getPixels(src, 0, w, 0, 0, w, h)

        for (y in 0 until h) {
            val yUp1 = max(0, y - 1) * w
            val yUp2 = max(0, y - 2) * w
            val yMid = y * w
            val yDn1 = min(h - 1, y + 1) * w
            val yDn2 = min(h - 1, y + 2) * w

            for (x in 0 until w) {
                val xL1 = max(0, x - 1)
                val xL2 = max(0, x - 2)
                val xR1 = min(w - 1, x + 1)
                val xR2 = min(w - 1, x + 2)

                val c = src[yMid + x]
                val u1 = src[yUp1 + x]
                val d1 = src[yDn1 + x]
                val l1 = src[yMid + xL1]
                val r1 = src[yMid + xR1]

                val u2 = src[yUp2 + xL2]
                val d2 = src[yDn2 + xR2]
                val l2 = src[yUp2 + xR2]
                val r2 = src[yDn2 + xL2]

                val a = c and 0xFF000000.toInt()

                val cr = (c ushr 16) and 0xFF
                val cg = (c ushr 8) and 0xFF
                val cb = c and 0xFF

                val blur1R = (((u1 ushr 16) and 0xFF) + ((d1 ushr 16) and 0xFF) + ((l1 ushr 16) and 0xFF) + ((r1 ushr 16) and 0xFF)) * 0.25f
                val blur1G = (((u1 ushr 8) and 0xFF) + ((d1 ushr 8) and 0xFF) + ((l1 ushr 8) and 0xFF) + ((r1 ushr 8) and 0xFF)) * 0.25f
                val blur1B = ((u1 and 0xFF) + (d1 and 0xFF) + (l1 and 0xFF) + (r1 and 0xFF)) * 0.25f

                val blur2R = (((u2 ushr 16) and 0xFF) + ((d2 ushr 16) and 0xFF) + ((l2 ushr 16) and 0xFF) + ((r2 ushr 16) and 0xFF)) * 0.25f
                val blur2G = (((u2 ushr 8) and 0xFF) + ((d2 ushr 8) and 0xFF) + ((l2 ushr 8) and 0xFF) + ((r2 ushr 8) and 0xFF)) * 0.25f
                val blur2B = ((u2 and 0xFF) + (d2 and 0xFF) + (l2 and 0xFF) + (r2 and 0xFF)) * 0.25f

                val outR = (cr + (cr - blur1R) * fineStrength + (cr - blur2R) * clarityStrength).roundToInt().coerceIn(0, 255)
                val outG = (cg + (cg - blur1G) * fineStrength + (cg - blur2G) * clarityStrength).roundToInt().coerceIn(0, 255)
                val outB = (cb + (cb - blur1B) * fineStrength + (cb - blur2B) * clarityStrength).roundToInt().coerceIn(0, 255)

                dst[yMid + x] = a or (outR shl 16) or (outG shl 8) or outB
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
