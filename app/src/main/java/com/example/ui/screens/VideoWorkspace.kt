package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaStorageHelper
import com.example.model.VideoFpsMode
import com.example.model.VideoPartResult
import com.example.model.VideoQualityPreset
import com.example.model.VideoSessionState
import com.example.model.VideoSplitMode
import com.example.ui.components.VideoPreviewPlayer
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.WaAmber
import com.example.ui.theme.WaAmberBorder
import com.example.ui.theme.WaAmberContainer
import com.example.ui.theme.WaAmberText
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaBorder
import com.example.ui.theme.WaCard
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaMuted
import com.example.ui.theme.WaPanel
import com.example.ui.theme.WaRed
import com.example.ui.theme.WaRedBorder
import com.example.ui.theme.WaRedContainer
import com.example.ui.theme.WaText
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt

@Composable
fun VideoWorkspace(
    state: VideoSessionState,
    onSelectSplitMode: (VideoSplitMode) -> Unit,
    onSelectQualityPreset: (VideoQualityPreset) -> Unit,
    onSelectFpsMode: (VideoFpsMode) -> Unit,
    onHdSharpenChange: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onContrastChange: (Int) -> Unit,
    onProcessClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSavePartClick: (VideoPartResult) -> Unit,
    onSaveAllPartsClick: () -> Unit,
    onSharePartClick: (VideoPartResult) -> Unit,
    onUploadPartToWaWeb: (VideoPartResult) -> Unit,
    onResetWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        val isWide = maxWidth >= 840.dp

        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(20.dp),
                verticalAlignment = Alignment.Top
            ) {
                VideoPreviewPane(
                    state = state,
                    onResetWorkspace = onResetWorkspace,
                    modifier = Modifier.weight(1.1f)
                )
                VideoControlsPane(
                    state = state,
                    onSelectSplitMode = onSelectSplitMode,
                    onSelectQualityPreset = onSelectQualityPreset,
                    onSelectFpsMode = onSelectFpsMode,
                    onHdSharpenChange = onHdSharpenChange,
                    onBrightnessChange = onBrightnessChange,
                    onContrastChange = onContrastChange,
                    onProcessClick = onProcessClick,
                    onCancelClick = onCancelClick,
                    onSavePartClick = onSavePartClick,
                    onSaveAllPartsClick = onSaveAllPartsClick,
                    onSharePartClick = onSharePartClick,
                    onUploadPartToWaWeb = onUploadPartToWaWeb,
                    modifier = Modifier.weight(0.9f)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                VideoPreviewPane(
                    state = state,
                    onResetWorkspace = onResetWorkspace
                )
                VideoControlsPane(
                    state = state,
                    onSelectSplitMode = onSelectSplitMode,
                    onSelectQualityPreset = onSelectQualityPreset,
                    onSelectFpsMode = onSelectFpsMode,
                    onHdSharpenChange = onHdSharpenChange,
                    onBrightnessChange = onBrightnessChange,
                    onContrastChange = onContrastChange,
                    onProcessClick = onProcessClick,
                    onCancelClick = onCancelClick,
                    onSavePartClick = onSavePartClick,
                    onSaveAllPartsClick = onSaveAllPartsClick,
                    onSharePartClick = onSharePartClick,
                    onUploadPartToWaWeb = onUploadPartToWaWeb
                )
            }
        }
    }
}

@Composable
private fun VideoPreviewPane(
    state: VideoSessionState,
    onResetWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = WaCard,
        border = BorderStroke(1.dp, WaBorder)
    ) {
        Column {
            // Top Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WaPanel.copy(alpha = 0.7f))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WaGreen.copy(alpha = 0.15f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Videocam,
                                contentDescription = null,
                                tint = WaGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.mode_video_story),
                                color = WaGreen,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    Text(
                        text = state.fileName,
                        color = WaMuted,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = WaRedContainer,
                    border = BorderStroke(1.dp, WaRedBorder),
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onResetWorkspace)
                        .testTag("change_video_button")
                ) {
                    Text(
                        text = stringResource(R.string.change_file),
                        color = WaRed,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            // Video Preview with live HD Sharpen + Brightness + Contrast
            if (state.sourceUri != null) {
                VideoPreviewPlayer(
                    videoUri = state.sourceUri,
                    hdSharpenPercent = state.config.hdSharpen,
                    brightnessPercent = state.config.brightness,
                    contrastPercent = state.config.contrast
                )
            }

            HorizontalDivider(color = WaBorder)

            // 4-metric Metadata Grid
            val meta = state.meta
            val fpsText = if (meta.fps > 0f) "${meta.fps.roundToInt()} fps" else ""
            val resValue = if (meta.width > 0) {
                if (fpsText.isNotEmpty()) "${meta.width}×${meta.height} • $fpsText" else "${meta.width}×${meta.height}"
            } else {
                "-"
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(WaPanel.copy(alpha = 0.4f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoStatTile(
                        label = "Resolusi & FPS Asli",
                        value = resValue,
                        valueColor = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    VideoStatTile(
                        label = "Durasi Total",
                        value = MediaStorageHelper.formatDurationMs(meta.durationMs),
                        valueColor = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoStatTile(
                        label = "Ukuran File",
                        value = MediaStorageHelper.formatBytes(meta.sizeBytes),
                        valueColor = Color.White,
                        modifier = Modifier.weight(1f)
                    )
                    VideoStatTile(
                        label = "Est. Bitrate",
                        value = String.format(Locale.US, "%.2f Mbps", meta.bitrateMbps),
                        valueColor = WaGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Diagnostic Banner
            val durSec = meta.durationMs / 1000.0
            val warnings = buildList {
                if (durSec > 30.0) {
                    add("Durasi video ${ceil(durSec).toInt()} detik (melebihi batas 30 detik Status WA standar). Auto-Split siap membagi video menjadi beberapa bagian.")
                }
                if (meta.bitrateMbps > 5.0 || max(meta.width, meta.height) > 1920) {
                    val brStr = String.format(Locale.US, "%.2f Mbps", meta.bitrateMbps)
                    add("Bitrate/resolusi tinggi ($brStr) berisiko dikompres paksa oleh server WA hingga pecah.")
                }
                if (meta.fps in 1f..45f) {
                    add("Video terdeteksi ${meta.fps.roundToInt()} fps; aktifkan Smooth 60 FPS untuk gerakan lebih halus.")
                }
            }

            val isWarning = warnings.isNotEmpty()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (isWarning) WaAmberContainer else WaGreen.copy(alpha = 0.1f))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.Top
            ) {
                Icon(
                    imageVector = if (isWarning) Icons.Default.Warning else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (isWarning) WaAmber else WaGreen,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isWarning) {
                        warnings.joinToString(" ")
                    } else {
                        "Video sudah memiliki durasi & kualitas ideal. Ketajaman HD dan penyesuaian visual siap diterapkan."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (isWarning) WaAmberText else WaGreen
                )
            }
        }
    }
}

@Composable
private fun VideoStatTile(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = WaBg.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, WaBorder.copy(alpha = 0.6f))
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                text = label,
                color = WaMuted,
                fontSize = 11.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = value,
                color = valueColor,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun VideoControlsPane(
    state: VideoSessionState,
    onSelectSplitMode: (VideoSplitMode) -> Unit,
    onSelectQualityPreset: (VideoQualityPreset) -> Unit,
    onSelectFpsMode: (VideoFpsMode) -> Unit,
    onHdSharpenChange: (Int) -> Unit,
    onBrightnessChange: (Int) -> Unit,
    onContrastChange: (Int) -> Unit,
    onProcessClick: () -> Unit,
    onCancelClick: () -> Unit,
    onSavePartClick: (VideoPartResult) -> Unit,
    onSaveAllPartsClick: () -> Unit,
    onSharePartClick: (VideoPartResult) -> Unit,
    onUploadPartToWaWeb: (VideoPartResult) -> Unit,
    modifier: Modifier = Modifier
) {
    val is60Fps = state.config.fpsMode == VideoFpsMode.SMOOTH_60

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = WaCard,
        border = BorderStroke(1.dp, WaBorder)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCut,
                        contentDescription = null,
                        tint = WaGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_settings_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White
                    )
                }
                Text(
                    text = stringResource(R.string.video_settings_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = WaMuted
                )
            }

            // 1. Mode Pemotongan (Auto-Split)
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.video_split_section).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoSplitMode.entries.forEach { mode ->
                        SelectableOptionTile(
                            title = mode.title,
                            subtitle = mode.subtitle,
                            selected = state.config.splitMode == mode,
                            onClick = { onSelectSplitMode(mode) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("split_${mode.name.lowercase()}")
                        )
                    }
                }

                val durSec = state.meta.durationMs / 1000.0
                val splitSec = state.config.splitMode.seconds
                val estimateText = if (durSec <= 0.0) {
                    "Menganalisis durasi video…"
                } else if (splitSec == 0 || durSec <= splitSec) {
                    "Estimasi hasil: 1 bagian video utuh (${MediaStorageHelper.formatDurationMs(state.meta.durationMs)})"
                } else {
                    val parts = ceil(durSec / splitSec).toInt()
                    "Estimasi hasil: Akan dipotong menjadi $parts bagian (@ $splitSec detik)"
                }
                Text(
                    text = estimateText,
                    color = WaGreen,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )
            }

            // 2. Target Resolusi & Bitrate Aman
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.video_quality_section).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoQualityPreset.entries.forEach { preset ->
                        val selected = state.config.qualityPreset == preset
                        val mbps = if (is60Fps) preset.bitrateBps60 / 1_000_000.0 else preset.bitrateBps30 / 1_000_000.0
                        val headerText = if (preset == VideoQualityPreset.ORIGINAL) {
                            preset.title
                        } else {
                            String.format(Locale.US, "%s", preset.title)
                        }
                        val subText = if (preset == VideoQualityPreset.ORIGINAL) {
                            preset.subtitle
                        } else {
                            String.format(Locale.US, "%.1f Mbps • %s", mbps, preset.subtitle)
                        }
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { onSelectQualityPreset(preset) }
                                .testTag("vqual_${preset.name.lowercase()}"),
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) WaGreen.copy(alpha = 0.15f) else WaPanel.copy(alpha = 0.55f),
                            border = BorderStroke(1.dp, if (selected) WaGreen else WaBorder)
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = headerText,
                                    color = if (selected) WaGreen else WaText,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = subText,
                                    color = if (selected) WaGreen.copy(alpha = 0.85f) else WaMuted,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (state.config.qualityPreset == VideoQualityPreset.ORIGINAL) {
                    Text(
                        text = "Mode Original mempertahankan resolusi asli (cocok untuk upload via tab WA Web tanpa kompresi).",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaGreen.copy(alpha = 0.9f),
                        fontSize = 11.sp
                    )
                }
            }

            HorizontalDivider(color = WaBorder.copy(alpha = 0.7f))

            // 3. Smooth 60 FPS & Ketajaman HD
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = WaGreen,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.video_fps_section).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = WaMuted
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    VideoFpsMode.entries.forEach { mode ->
                        SelectableOptionTile(
                            title = mode.title,
                            subtitle = mode.subtitle,
                            selected = state.config.fpsMode == mode,
                            onClick = { onSelectFpsMode(mode) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("fps_${mode.name.lowercase()}")
                        )
                    }
                }

                if (is60Fps) {
                    Text(
                        text = "Menyisipkan frame antar-gerakan (OpenGL Motion Blend) agar video 30fps menjadi 60fps yang lebih halus.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaGreen.copy(alpha = 0.9f),
                        fontSize = 11.sp
                    )
                }

                LabeledSlider(
                    label = "Ketajaman HD (Anti-Blur)",
                    valueText = "+${state.config.hdSharpen}%",
                    value = state.config.hdSharpen.toFloat(),
                    valueRange = 0f..70f,
                    onValueChange = { onHdSharpenChange(it.roundToInt()) },
                    testTag = "slider_vid_sharpen"
                )
            }

            HorizontalDivider(color = WaBorder.copy(alpha = 0.7f))

            // 4. Penyesuaian Visual Video
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = stringResource(R.string.video_visual_section).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaMuted
                )
                LabeledSlider(
                    label = "Brightness (Kecerahan)",
                    valueText = formatSignedPercent(state.config.brightness),
                    value = state.config.brightness.toFloat(),
                    valueRange = -15f..25f,
                    onValueChange = { onBrightnessChange(it.roundToInt()) },
                    testTag = "slider_vid_brightness"
                )
                LabeledSlider(
                    label = "Contrast (Kontras Visual)",
                    valueText = formatSignedPercent(state.config.contrast),
                    value = state.config.contrast.toFloat(),
                    valueRange = -10f..30f,
                    onValueChange = { onContrastChange(it.roundToInt()) },
                    testTag = "slider_vid_contrast"
                )
            }

            // Process & Cancel CTAs
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onProcessClick,
                    enabled = !state.isProcessing && state.meta.durationMs > 0L,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WaGreen,
                        contentColor = WaBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("process_video_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = stringResource(R.string.process_video_cta),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                if (state.isProcessing) {
                    OutlinedButton(
                        onClick = onCancelClick,
                        border = BorderStroke(1.dp, WaRedBorder),
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = WaRedContainer,
                            contentColor = WaRed
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("cancel_video_button")
                    ) {
                        Text(
                            text = stringResource(R.string.cancel_video_cta),
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    }

                    // Progress Box
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = WaPanel,
                        border = BorderStroke(1.dp, WaBorder)
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Memproses Part ${state.currentPart} dari ${state.totalParts}…",
                                    color = Color.White,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "${state.currentPartProgress}%",
                                    color = WaGreen,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (state.currentPartProgress / 100f).coerceIn(0f, 1f) },
                                color = WaGreen,
                                trackColor = WaBg,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(99.dp))
                            )
                            Text(
                                text = if (is60Fps) {
                                    "Hardware encoding H.264 + OpenGL Smooth 60 FPS berjalan di perangkat Anda."
                                } else {
                                    "Hardware encoding H.264/AAC berjalan di perangkat Anda."
                                },
                                color = WaMuted,
                                fontSize = 11.sp
                            )
                        }
                    }
                }
            }

            // Results List
            if (state.parts.isNotEmpty()) {
                HorizontalDivider(color = WaBorder)
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = WaGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.video_results_title).uppercase(),
                                color = WaGreen,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }

                        if (state.parts.size > 1 && state.parts.any { !it.savedToGallery }) {
                            OutlinedButton(
                                onClick = onSaveAllPartsClick,
                                border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.6f)),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = WaGreen),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.testTag("save_all_parts_button")
                            ) {
                                Text(
                                    text = "Simpan Semua",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    state.parts.forEach { part ->
                        VideoPartResultRow(
                            part = part,
                            onSaveClick = { onSavePartClick(part) },
                            onShareClick = { onSharePartClick(part) },
                            onUploadWaWebClick = { onUploadPartToWaWeb(part) }
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = WaPanel.copy(alpha = 0.65f),
                        border = BorderStroke(1.dp, WaBorder)
                    ) {
                        Text(
                            text = "Tips Story HD: Tekan WA Web untuk upload langsung ukuran asli tanpa kompresi, atau tekan Bagikan -> kirim ke Chat Anda dengan tombol HD aktif -> Teruskan ke Status Saya.",
                            style = MaterialTheme.typography.bodySmall,
                            color = WaMuted,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoPartResultRow(
    part: VideoPartResult,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    onUploadWaWebClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = WaPanel,
        border = BorderStroke(1.dp, WaBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = if (part.totalParts > 1) {
                            "Part ${part.partNumber} / ${part.totalParts}"
                        } else {
                            "Video HD Utuh"
                        },
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Surface(
                        shape = RoundedCornerShape(5.dp),
                        color = WaBg
                    ) {
                        Text(
                            text = "${(part.durationMs / 1000.0).roundToInt()}d",
                            color = WaGreen,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = "${part.fileName} • ${MediaStorageHelper.formatBytes(part.sizeBytes)}",
                    color = WaMuted,
                    fontSize = 11.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(
                    onClick = onShareClick,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("share_part_${part.partNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = "Bagikan Part ${part.partNumber}",
                        tint = WaGreen,
                        modifier = Modifier.size(18.dp)
                    )
                }

                OutlinedButton(
                    onClick = onUploadWaWebClick,
                    border = BorderStroke(1.dp, WaBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WaBg,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("wa_web_part_${part.partNumber}")
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = WaGreen,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = "WA Web",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }

                Button(
                    onClick = onSaveClick,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (part.savedToGallery) WaPanel else WaGreen,
                        contentColor = if (part.savedToGallery) WaGreen else WaBg
                    ),
                    border = if (part.savedToGallery) BorderStroke(1.dp, WaGreen) else null,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("save_part_${part.partNumber}")
                ) {
                    Icon(
                        imageVector = if (part.savedToGallery) Icons.Default.CheckCircle else Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(15.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (part.savedToGallery) "Tersimpan" else "Simpan",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
