package com.example.model

import android.graphics.Bitmap
import android.net.Uri
import java.io.File

enum class MediaMode {
    NONE,
    PHOTO,
    VIDEO
}

enum class PhotoResolutionTarget(
    val maxShortSidePx: Int,
    val maxLongSidePx: Int,
    val title: String,
    val subtitle: String
) {
    P1080(1080, 1920, "1080p", "Standar WA"),
    P1440(1440, 2560, "1440p", "2K Ultra HD"),
    ORIGINAL(0, 0, "Asli", "Tanpa Resize")
}

enum class PhotoAspectTarget(val label: String) {
    ORIGINAL("Rasio Asli"),
    RATIO_9_16_BLUR("9:16 Blur BG"),
    RATIO_9_16_CROP("9:16 Full Crop")
}

data class PhotoConfig(
    val resolutionTarget: PhotoResolutionTarget = PhotoResolutionTarget.P1080,
    val aspectTarget: PhotoAspectTarget = PhotoAspectTarget.ORIGINAL,
    val sharpen: Int = 40,      // 0..100
    val contrast: Int = 8,      // -20..40
    val saturation: Int = 8,    // -30..40
    val quality: Int = 92,      // 60..100
    val smartCap: Boolean = true
)

data class MediaStats(
    val width: Int = 0,
    val height: Int = 0,
    val sizeBytes: Long = 0L,
    val formatLabel: String = "JPG"
)

data class PhotoSessionState(
    val sourceUri: Uri? = null,
    val fileName: String = "",
    val origStats: MediaStats = MediaStats(),
    val newStats: MediaStats = MediaStats(),
    val isSafeSize: Boolean = true,
    val sourceBitmap: Bitmap? = null,
    val originalPreviewBitmap: Bitmap? = null,
    val optimizedPreviewBitmap: Bitmap? = null,
    val outputFile: File? = null,
    val isProcessing: Boolean = false,
    val config: PhotoConfig = PhotoConfig()
)

enum class VideoSplitMode(
    val seconds: Int,
    val title: String,
    val subtitle: String
) {
    SEC_30(30, "Per 30 Detik", "Klasik WA"),
    SEC_60(60, "Per 60 Detik", "WA Terbaru"),
    FULL(0, "Utuh", "Tanpa Potong")
}

enum class VideoQualityPreset(
    val shortSidePx: Int,
    val bitrateBps30: Int,
    val bitrateBps60: Int,
    val title: String,
    val subtitle: String
) {
    HD_720P(720, 2_500_000, 3_800_000, "720p WA HD", "Anti-kompresi"),
    FHD_1080P(1080, 3_600_000, 5_200_000, "1080p Ultra", "Tajam maksimal"),
    ORIGINAL(0, 6_000_000, 8_000_000, "Original", "Resolusi asli")
}

enum class VideoFpsMode(
    val title: String,
    val subtitle: String
) {
    ORIGINAL("30 FPS WA", "Aman Story WA"),
    SMOOTH_60("60 FPS Smooth", "Interpolasi gerak")
}

data class VideoMeta(
    val width: Int = 0,
    val height: Int = 0,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val bitrateMbps: Double = 0.0,
    val fps: Float = 0f
)

data class VideoConfig(
    val splitMode: VideoSplitMode = VideoSplitMode.SEC_30,
    val qualityPreset: VideoQualityPreset = VideoQualityPreset.HD_720P,
    val fpsMode: VideoFpsMode = VideoFpsMode.SMOOTH_60,
    val hdSharpen: Int = 35,  // 0..70
    val brightness: Int = 4,  // -15..25
    val contrast: Int = 10    // -10..30
)

data class VideoPartResult(
    val partNumber: Int,
    val totalParts: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val file: File,
    val fileName: String,
    val savedToGallery: Boolean = false
)

data class VideoSessionState(
    val sourceUri: Uri? = null,
    val fileName: String = "",
    val meta: VideoMeta = VideoMeta(),
    val config: VideoConfig = VideoConfig(),
    val isProcessing: Boolean = false,
    val currentPart: Int = 0,
    val totalParts: Int = 1,
    val currentPartProgress: Int = 0,
    val parts: List<VideoPartResult> = emptyList()
)
