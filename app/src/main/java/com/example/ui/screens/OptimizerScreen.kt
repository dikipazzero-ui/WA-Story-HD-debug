package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.model.MediaMode
import com.example.ui.MainUiState
import com.example.ui.OptimizerViewModel
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaBorder
import com.example.ui.theme.WaCard
import com.example.ui.theme.WaGreen
import com.example.ui.theme.WaMuted
import com.example.ui.theme.WaPanel
import com.example.ui.theme.WaText

@Composable
fun OptimizerScreen(
    uiState: MainUiState,
    viewModel: OptimizerViewModel,
    onNavigateToWaWeb: () -> Unit,
    modifier: Modifier = Modifier
) {
    val mediaPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onMediaPicked(uri)
        }
    }

    if (uiState.mediaMode != MediaMode.NONE) {
        BackHandler {
            viewModel.resetWorkspace()
        }
    }

    AnimatedContent(
        targetState = uiState.mediaMode,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "optimizer_mode_transition",
        modifier = modifier.fillMaxSize()
    ) { mode ->
        when (mode) {
            MediaMode.NONE -> {
                UploadDropzoneState(
                    onPickAny = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)
                        )
                    },
                    onPickPhoto = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onPickVideo = {
                        mediaPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                        )
                    }
                )
            }
            MediaMode.PHOTO -> {
                PhotoWorkspace(
                    state = uiState.photo,
                    onApplyPreset = viewModel::applyWaAntiBlurPreset,
                    onResetFilters = viewModel::resetPhotoFilters,
                    onSelectResolution = viewModel::setPhotoResolution,
                    onSelectAspect = viewModel::setPhotoAspect,
                    onSharpenChange = viewModel::setPhotoSharpen,
                    onContrastChange = viewModel::setPhotoContrast,
                    onSaturationChange = viewModel::setPhotoSaturation,
                    onQualityChange = viewModel::setPhotoQuality,
                    onSmartCapChange = viewModel::setPhotoSmartCap,
                    onSaveClick = viewModel::saveOptimizedPhoto,
                    onShareClick = viewModel::shareOptimizedPhoto,
                    onUploadToWaWeb = {
                        if (viewModel.preparePhotoForWaWeb()) {
                            onNavigateToWaWeb()
                        }
                    },
                    onResetWorkspace = viewModel::resetWorkspace
                )
            }
            MediaMode.VIDEO -> {
                VideoWorkspace(
                    state = uiState.video,
                    onSelectSplitMode = viewModel::setVideoSplitMode,
                    onSelectQualityPreset = viewModel::setVideoQualityPreset,
                    onSelectFpsMode = viewModel::setVideoFpsMode,
                    onHdSharpenChange = viewModel::setVideoHdSharpen,
                    onBrightnessChange = viewModel::setVideoBrightness,
                    onContrastChange = viewModel::setVideoContrast,
                    onProcessClick = viewModel::startVideoProcessing,
                    onCancelClick = { viewModel.cancelVideoProcessing(silent = false) },
                    onSavePartClick = viewModel::saveVideoPart,
                    onSaveAllPartsClick = viewModel::saveAllVideoParts,
                    onSharePartClick = viewModel::shareVideoPart,
                    onUploadPartToWaWeb = { part ->
                        viewModel.prepareVideoPartForWaWeb(part)
                        onNavigateToWaWeb()
                    },
                    onResetWorkspace = viewModel::resetWorkspace
                )
            }
        }
    }
}

@Composable
private fun UploadDropzoneState(
    onPickAny: () -> Unit,
    onPickPhoto: () -> Unit,
    onPickVideo: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .widthIn(max = 640.dp)
                .fillMaxWidth()
                .clip(RoundedCornerShape(24.dp))
                .background(WaCard.copy(alpha = 0.8f))
                .drawBehind {
                    drawRoundRect(
                        color = WaBorder,
                        cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                        style = Stroke(
                            width = 2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
                        )
                    )
                }
                .clickable(onClick = onPickAny)
                .padding(horizontal = 24.dp, vertical = 38.dp)
                .testTag("upload_dropzone_card"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .background(WaPanel)
                        .border(1.dp, WaGreen.copy(alpha = 0.35f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = stringResource(R.string.dropzone_cta),
                        tint = WaGreen,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                Text(
                    text = stringResource(R.string.dropzone_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = stringResource(R.string.dropzone_desc),
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.widthIn(max = 420.dp)
                )

                Spacer(modifier = Modifier.height(24.dp))

                Button(
                    onClick = onPickAny,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = WaGreen,
                        contentColor = WaBg
                    ),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .height(50.dp)
                        .testTag("pick_media_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.FolderOpen,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.dropzone_cta),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onPickPhoto,
                        border = BorderStroke(1.dp, WaBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WaText),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("pick_photo_only_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = WaGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.dropzone_pick_photo), fontSize = 12.sp)
                    }

                    OutlinedButton(
                        onClick = onPickVideo,
                        border = BorderStroke(1.dp, WaBorder),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = WaText),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("pick_video_only_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Videocam,
                            contentDescription = null,
                            tint = WaGreen,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(text = stringResource(R.string.dropzone_pick_video), fontSize = 12.sp)
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
                HorizontalDivider(color = WaBorder.copy(alpha = 0.6f))
                Spacer(modifier = Modifier.height(20.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(IntrinsicSize.Min),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    InfoBadgeColumn(
                        title = stringResource(R.string.badge_private_title),
                        subtitle = stringResource(R.string.badge_private_sub),
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        color = WaBorder.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxHeight()
                    )
                    InfoBadgeColumn(
                        title = stringResource(R.string.badge_smart_title),
                        subtitle = stringResource(R.string.badge_smart_sub),
                        modifier = Modifier.weight(1f)
                    )
                    VerticalDivider(
                        color = WaBorder.copy(alpha = 0.6f),
                        modifier = Modifier.fillMaxHeight()
                    )
                    InfoBadgeColumn(
                        title = stringResource(R.string.badge_split_title),
                        subtitle = stringResource(R.string.badge_split_sub),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

@Composable
private fun InfoBadgeColumn(
    title: String,
    subtitle: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.padding(horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = title,
            color = WaGreen,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            color = WaMuted,
            fontSize = 11.sp,
            textAlign = TextAlign.Center
        )
    }
}
