package com.example.ui.components

import android.net.Uri
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.example.data.VideoOptimizerEngine
import kotlinx.coroutines.delay

@OptIn(UnstableApi::class)
@Composable
fun VideoPreviewPlayer(
    videoUri: Uri,
    hdSharpenPercent: Int,
    brightnessPercent: Int,
    contrastPercent: Int,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    val exoPlayer = remember(videoUri) {
        ExoPlayer.Builder(context).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            setVideoEffects(
                VideoOptimizerEngine.buildPreviewEffects(
                    hdSharpenPercent = hdSharpenPercent,
                    brightnessPercent = brightnessPercent,
                    contrastPercent = contrastPercent
                )
            )
            setMediaItem(MediaItem.fromUri(videoUri))
            prepare()
        }
    }

    // Re-prepare cleanly when shader/color settings change so ExoPlayer's VideoFrameProcessor updates immediately
    LaunchedEffect(videoUri, hdSharpenPercent, brightnessPercent, contrastPercent) {
        delay(140)
        val resumePosition = exoPlayer.currentPosition.coerceAtLeast(0L)
        val wasPlaying = exoPlayer.playWhenReady
        val effects = VideoOptimizerEngine.buildPreviewEffects(
            hdSharpenPercent = hdSharpenPercent,
            brightnessPercent = brightnessPercent,
            contrastPercent = contrastPercent
        )
        exoPlayer.stop()
        exoPlayer.setVideoEffects(effects)
        exoPlayer.setMediaItem(MediaItem.fromUri(videoUri))
        exoPlayer.seekTo(resumePosition)
        exoPlayer.playWhenReady = wasPlaying
        exoPlayer.prepare()
    }

    DisposableEffect(exoPlayer) {
        onDispose {
            exoPlayer.release()
        }
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(270.dp)
            .background(Color.Black)
            .testTag("video_preview_player")
    ) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    player = exoPlayer
                    useController = true
                    setKeepContentOnPlayerReset(true)
                    layoutParams = FrameLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                }
            },
            update = { view ->
                if (view.player !== exoPlayer) {
                    view.player = exoPlayer
                }
            },
            modifier = Modifier.fillMaxSize()
        )
    }
}
