package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.data.MediaStorageHelper
import com.example.data.PhotoOptimizerEngine
import com.example.model.PhotoAspectTarget
import com.example.model.PhotoConfig
import com.example.model.PhotoResolutionTarget
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class OptimizerUnitTest {

    @Test
    fun `formatBytes and formatDurationMs produce readable labels`() {
        assertEquals("0 B", MediaStorageHelper.formatBytes(0L))
        assertEquals("1.00 KB", MediaStorageHelper.formatBytes(1024L))
        assertEquals("45 detik", MediaStorageHelper.formatDurationMs(45_000L))
        assertEquals("1m 15d", MediaStorageHelper.formatDurationMs(75_000L))
    }

    @Test
    fun `optimizePhoto bounds tall portrait photo to 1080x1920 and stays under 1_25MB`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = Bitmap.createBitmap(1080, 2400, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.rgb(40, 120, 80))

        val outFile = File(context.cacheDir, "test_out.jpg")
        val result = PhotoOptimizerEngine.optimizePhoto(
            context = context,
            source = source,
            config = PhotoConfig(
                resolutionTarget = PhotoResolutionTarget.P1080,
                aspectTarget = PhotoAspectTarget.ORIGINAL,
                sharpen = 40,
                contrast = 8,
                saturation = 8,
                quality = 92,
                smartCap = true
            ),
            outputFile = outFile
        )

        assertEquals(864, result.outputWidth)
        assertEquals(1920, result.outputHeight)
        assertTrue(result.isSafeSize)
        assertTrue(outFile.exists() && outFile.length() > 0L)
    }

    @Test
    fun `optimizePhoto 9_16 blur creates exact 1080x1920 output`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = Bitmap.createBitmap(1600, 1200, Bitmap.Config.ARGB_8888)
        source.eraseColor(Color.DKGRAY)

        val outFile = File(context.cacheDir, "test_blur_9_16.jpg")
        val result = PhotoOptimizerEngine.optimizePhoto(
            context = context,
            source = source,
            config = PhotoConfig(
                resolutionTarget = PhotoResolutionTarget.P1080,
                aspectTarget = PhotoAspectTarget.RATIO_9_16_BLUR,
                sharpen = 40
            ),
            outputFile = outFile
        )

        assertEquals(1080, result.outputWidth)
        assertEquals(1920, result.outputHeight)
        assertTrue(result.isSafeSize)
    }
}
