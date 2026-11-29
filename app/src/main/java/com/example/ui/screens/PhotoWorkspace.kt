package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.MediaStorageHelper
import com.example.model.PhotoAspectTarget
import com.example.model.PhotoResolutionTarget
import com.example.model.PhotoSessionState
import com.example.ui.components.BeforeAfterCompareCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.WaAmberBorder
import com.example.ui.theme.WaAmberContainer
import com.example.ui.theme.WaAmberText
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaBorder
import com.example.ui.theme.WaCard
import com.example.ui.theme.WaDarkGreen
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaMuted
import com.example.ui.theme.WaPanel
import com.example.ui.theme.WaRed
import com.example.ui.theme.WaRedBorder
import com.example.ui.theme.WaRedContainer
import com.example.ui.theme.WaText
import kotlin.math.roundToInt

@Composable
fun PhotoWorkspace(
    state: PhotoSessionState,
    onApplyPreset: () -> Unit,
    onResetFilters: () -> Unit,
    onSelectResolution: (PhotoResolutionTarget) -> Unit,
    onSelectAspect: (PhotoAspectTarget) -> Unit,
    onSharpenChange: (Int) -> Unit,
    onContrastChange: (Int) -> Unit,
    onSaturationChange: (Int) -> Unit,
    onQualityChange: (Int) -> Unit,
    onSmartCapChange: (Boolean) -> Unit,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    onUploadToWaWeb: () -> Unit,
    onResetWorkspace: () -> Unit,
    modifier: Modifier = Modifier
) {
    var forceShowOriginal by remember { mutableStateOf(false) }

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
                PhotoPreviewPane(
                    state = state,
                    forceShowOriginal = forceShowOriginal,
                    onHoldCompareChanged = { forceShowOriginal = it },
                    onResetWorkspace = onResetWorkspace,
                    modifier = Modifier.weight(1.15f)
                )
                PhotoControlsPane(
                    state = state,
                    onApplyPreset = onApplyPreset,
                    onResetFilters = onResetFilters,
                    onSelectResolution = onSelectResolution,
                    onSelectAspect = onSelectAspect,
                    onSharpenChange = onSharpenChange,
                    onContrastChange = onContrastChange,
                    onSaturationChange = onSaturationChange,
                    onQualityChange = onQualityChange,
                    onSmartCapChange = onSmartCapChange,
                    onSaveClick = onSaveClick,
                    onShareClick = onShareClick,
                    onUploadToWaWeb = onUploadToWaWeb,
                    modifier = Modifier.weight(0.85f)
                )
            }
        } else {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                PhotoPreviewPane(
                    state = state,
                    forceShowOriginal = forceShowOriginal,
                    onHoldCompareChanged = { forceShowOriginal = it },
                    onResetWorkspace = onResetWorkspace
                )
                PhotoControlsPane(
                    state = state,
                    onApplyPreset = onApplyPreset,
                    onResetFilters = onResetFilters,
                    onSelectResolution = onSelectResolution,
                    onSelectAspect = onSelectAspect,
                    onSharpenChange = onSharpenChange,
                    onContrastChange = onContrastChange,
                    onSaturationChange = onSaturationChange,
                    onQualityChange = onQualityChange,
                    onSmartCapChange = onSmartCapChange,
                    onSaveClick = onSaveClick,
                    onShareClick = onShareClick,
                    onUploadToWaWeb = onUploadToWaWeb
                )
            }
        }
    }
}

@Composable
private fun PhotoPreviewPane(
    state: PhotoSessionState,
    forceShowOriginal: Boolean,
    onHoldCompareChanged: (Boolean) -> Unit,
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
            // Top Toolbar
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
                                imageVector = Icons.Default.Image,
                                contentDescription = null,
                                tint = WaGreen,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = stringResource(R.string.mode_photo_hd),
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

                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Hold to see original
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = if (forceShowOriginal) WaGreen else WaPanel,
                        border = BorderStroke(1.dp, if (forceShowOriginal) WaGreen else WaBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onPress = {
                                        onHoldCompareChanged(true)
                                        tryAwaitRelease()
                                        onHoldCompareChanged(false)
                                    }
                                )
                            }
                            .testTag("hold_compare_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Visibility,
                                contentDescription = stringResource(R.string.hold_compare),
                                tint = if (forceShowOriginal) WaBg else WaText,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Asli",
                                color = if (forceShowOriginal) WaBg else WaText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Reset / Change file
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = WaRedContainer,
                        border = BorderStroke(1.dp, WaRedBorder),
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .clickable(onClick = onResetWorkspace)
                            .testTag("change_photo_button")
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
            }

            HorizontalDivider(color = WaBorder)

            // Interactive Comparison Preview
            BeforeAfterCompareCard(
                originalBitmap = state.originalPreviewBitmap,
                optimizedBitmap = state.optimizedPreviewBitmap,
                isProcessing = state.isProcessing,
                forceShowOriginal = forceShowOriginal
            )

            HorizontalDivider(color = WaBorder)

            // Before vs After Stats Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min)
                    .background(WaPanel.copy(alpha = 0.5f))
                    .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.stat_before),
                            color = WaMuted,
                            fontSize = 11.sp
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = WaBorder
                        ) {
                            Text(
                                text = state.origStats.formatLabel,
                                color = WaText,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${state.origStats.width} × ${state.origStats.height}",
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = MediaStorageHelper.formatBytes(state.origStats.sizeBytes),
                            color = WaMuted,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp
                        )
                    }
                }

                VerticalDivider(
                    color = WaBorder,
                    modifier = Modifier.fillMaxHeight()
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(start = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.stat_after),
                            color = WaGreen,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Surface(
                            shape = RoundedCornerShape(4.dp),
                            color = if (state.isSafeSize) WaGreen.copy(alpha = 0.15f) else WaAmberContainer,
                            border = if (state.isSafeSize) null else BorderStroke(0.5.dp, WaAmberBorder)
                        ) {
                            Text(
                                text = if (state.isSafeSize) "Aman WA" else ">1.25MB",
                                color = if (state.isSafeSize) WaGreen else WaAmberText,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Bottom
                    ) {
                        Text(
                            text = "${state.newStats.width} × ${state.newStats.height}",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                        Text(
                            text = MediaStorageHelper.formatBytes(state.newStats.sizeBytes),
                            color = WaGreen,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PhotoControlsPane(
    state: PhotoSessionState,
    onApplyPreset: () -> Unit,
    onResetFilters: () -> Unit,
    onSelectResolution: (PhotoResolutionTarget) -> Unit,
    onSelectAspect: (PhotoAspectTarget) -> Unit,
    onSharpenChange: (Int) -> Unit,
    onContrastChange: (Int) -> Unit,
    onSaturationChange: (Int) -> Unit,
    onQualityChange: (Int) -> Unit,
    onSmartCapChange: (Boolean) -> Unit,
    onSaveClick: () -> Unit,
    onShareClick: () -> Unit,
    onUploadToWaWeb: () -> Unit,
    modifier: Modifier = Modifier
) {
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
            // Preset WA Anti-Blur Banner
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        Brush.horizontalGradient(
                            colors = listOf(
                                WaGreen.copy(alpha = 0.16f),
                                WaDarkGreen.copy(alpha = 0.10f)
                            )
                        )
                    )
                    .border(1.dp, WaGreen.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                    .padding(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.AutoFixHigh,
                                contentDescription = null,
                                tint = WaGreen,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(R.string.preset_title),
                                style = MaterialTheme.typography.titleSmall,
                                color = Color.White
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = stringResource(R.string.preset_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = WaMuted
                        )
                    }

                    Button(
                        onClick = onApplyPreset,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = WaGreen,
                            contentColor = WaBg
                        ),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        modifier = Modifier.testTag("apply_preset_button")
                    ) {
                        Text(
                            text = stringResource(R.string.preset_apply),
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp
                        )
                    }
                }
            }

            // 1. Target Resolusi Cerdas
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.section_resolution).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PhotoResolutionTarget.entries.forEach { target ->
                        val selected = state.config.resolutionTarget == target
                        SelectableOptionTile(
                            title = target.title,
                            subtitle = target.subtitle,
                            selected = selected,
                            onClick = { onSelectResolution(target) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("res_${target.name.lowercase()}")
                        )
                    }
                }
            }

            // 2. Rasio Aspek Status
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = stringResource(R.string.section_aspect).uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = WaMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PhotoAspectTarget.entries.forEach { aspect ->
                        val selected = state.config.aspectTarget == aspect
                        SelectableOptionTile(
                            title = aspect.label,
                            subtitle = null,
                            selected = selected,
                            onClick = { onSelectAspect(aspect) },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("aspect_${aspect.name.lowercase()}")
                        )
                    }
                }
            }

            HorizontalDivider(color = WaBorder.copy(alpha = 0.7f))

            // 3. Penajaman & Warna
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.section_filters).uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = WaMuted
                    )
                    TextButton(
                        onClick = onResetFilters,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                        modifier = Modifier.testTag("reset_filters_button")
                    ) {
                        Text(
                            text = stringResource(R.string.reset_filters),
                            color = WaGreen,
                            fontSize = 12.sp
                        )
                    }
                }

                LabeledSlider(
                    label = "Sharpening (Ketajaman)",
                    valueText = "+${state.config.sharpen}%",
                    value = state.config.sharpen.toFloat(),
                    valueRange = 0f..100f,
                    onValueChange = { onSharpenChange(it.roundToInt()) },
                    testTag = "slider_sharpen"
                )

                LabeledSlider(
                    label = "Contrast (Kontras)",
                    valueText = formatSignedPercent(state.config.contrast),
                    value = state.config.contrast.toFloat(),
                    valueRange = -20f..40f,
                    onValueChange = { onContrastChange(it.roundToInt()) },
                    testTag = "slider_contrast"
                )

                LabeledSlider(
                    label = "Saturation (Saturasi)",
                    valueText = formatSignedPercent(state.config.saturation),
                    value = state.config.saturation.toFloat(),
                    valueRange = -30f..40f,
                    onValueChange = { onSaturationChange(it.roundToInt()) },
                    testTag = "slider_saturation"
                )
            }

            HorizontalDivider(color = WaBorder.copy(alpha = 0.7f))

            // 4. Kualitas JPEG & Smart Cap
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val qualityBadge = if (state.config.smartCap) {
                    "${state.config.quality}% (Auto < 1.25MB)"
                } else {
                    "${state.config.quality}% (Manual)"
                }
                LabeledSlider(
                    label = "4. Kualitas JPEG",
                    valueText = qualityBadge,
                    value = state.config.quality.toFloat(),
                    valueRange = 60f..100f,
                    onValueChange = { onQualityChange(it.roundToInt()) },
                    testTag = "slider_quality"
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable { onSmartCapChange(!state.config.smartCap) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = state.config.smartCap,
                        onCheckedChange = onSmartCapChange,
                        colors = CheckboxDefaults.colors(
                            checkedColor = WaGreen,
                            uncheckedColor = WaMuted,
                            checkmarkColor = WaBg
                        ),
                        modifier = Modifier.testTag("smart_cap_checkbox")
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.smart_cap_label),
                        style = MaterialTheme.typography.bodySmall,
                        color = WaMuted
                    )
                }
            }

            // Action CTAs
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onSaveClick,
                    enabled = state.outputFile != null && !state.isProcessing,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WaGreen,
                        contentColor = WaBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("save_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.save_photo_cta),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                OutlinedButton(
                    onClick = onShareClick,
                    enabled = state.outputFile != null && !state.isProcessing,
                    border = BorderStroke(1.dp, WaGreen.copy(alpha = 0.5f)),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = WaGreen
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("share_photo_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.share_cta),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                OutlinedButton(
                    onClick = onUploadToWaWeb,
                    enabled = state.outputFile != null && !state.isProcessing,
                    border = BorderStroke(1.dp, WaBorder),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = WaPanel,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("upload_photo_wa_web_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = WaGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.upload_via_wa_web),
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp
                    )
                }

                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = WaPanel.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, WaBorder)
                ) {
                    Text(
                        text = "Trik Anti-Buram WA: Gunakan tab WA Web untuk upload ukuran asli tanpa kompresi, atau Bagikan ke Chat Anda dengan tombol HD aktif lalu Teruskan ke Status Saya.",
                        style = MaterialTheme.typography.bodySmall,
                        color = WaMuted,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }
        }
    }
}

@Composable
internal fun SelectableOptionTile(
    title: String,
    subtitle: String?,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        color = if (selected) WaGreen.copy(alpha = 0.15f) else WaPanel.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, if (selected) WaGreen else WaBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                color = if (selected) WaGreen else WaText,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (subtitle != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = if (selected) WaGreen.copy(alpha = 0.85f) else WaMuted,
                    fontSize = 10.sp,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
internal fun LabeledSlider(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    onValueChange: (Float) -> Unit,
    testTag: String
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = WaText,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = valueText,
                fontFamily = JetBrainsMonoFontFamily,
                color = WaGreen,
                fontWeight = FontWeight.SemiBold,
                fontSize = 12.sp
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = WaGreen,
                activeTrackColor = WaGreen,
                inactiveTrackColor = WaBorder
            ),
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag)
        )
    }
}

internal fun formatSignedPercent(value: Int): String =
    if (value > 0) "+$value%" else "$value%"
