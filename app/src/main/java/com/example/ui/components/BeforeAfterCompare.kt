package com.example.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CompareArrows
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.WaBg
import com.example.ui.theme.WaCheckerDark
import com.example.ui.theme.WaCheckerLight
import com.example.ui.theme.WaGreen
import kotlin.math.roundToInt

@Composable
fun BeforeAfterCompareCard(
    originalBitmap: Bitmap?,
    optimizedBitmap: Bitmap?,
    isProcessing: Boolean,
    forceShowOriginal: Boolean,
    modifier: Modifier = Modifier
) {
    var sliderFraction by remember { mutableFloatStateOf(0.5f) }
    var boxWidthPx by remember { mutableIntStateOf(1) }

    val activeBitmap = optimizedBitmap ?: originalBitmap
    val ratio = if (activeBitmap != null && activeBitmap.height > 0) {
        (activeBitmap.width.toFloat() / activeBitmap.height.toFloat()).coerceIn(0.45f, 1.8f)
    } else {
        0.75f
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 280.dp, max = 440.dp)
            .background(WaCheckerLight),
        contentAlignment = Alignment.Center
    ) {
        // Checkerboard Backdrop
        Canvas(modifier = Modifier.matchParentSize()) {
            val tile = 16.dp.toPx()
            val cols = (size.width / tile).toInt() + 1
            val rows = (size.height / tile).toInt() + 1
            for (r in 0..rows) {
                for (c in 0..cols) {
                    val isDark = (r + c) % 2 == 0
                    drawRect(
                        color = if (isDark) WaCheckerDark else WaCheckerLight,
                        topLeft = Offset(c * tile, r * tile),
                        size = Size(tile, tile)
                    )
                }
            }
        }

        if (activeBitmap != null) {
            val effectiveFraction = if (forceShowOriginal) 1f else sliderFraction

            Box(
                modifier = Modifier
                    .padding(12.dp)
                    .aspectRatio(ratio, matchHeightConstraintsFirst = true)
                    .clip(RoundedCornerShape(10.dp))
                    .onSizeChanged { boxWidthPx = it.width.coerceAtLeast(1) }
                    .pointerInput(Unit) {
                        detectTapGestures { offset ->
                            sliderFraction = (offset.x / boxWidthPx.toFloat()).coerceIn(0f, 1f)
                        }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            sliderFraction = (change.position.x / boxWidthPx.toFloat()).coerceIn(0f, 1f)
                        }
                    }
                    .testTag("photo_compare_area")
            ) {
                // Base Optimized Image
                Image(
                    bitmap = activeBitmap.asImageBitmap(),
                    contentDescription = stringResource(R.string.label_optimized),
                    contentScale = ContentScale.FillBounds,
                    modifier = Modifier.fillMaxSize()
                )

                // Clipped Original Image Overlay
                if (originalBitmap != null) {
                    Image(
                        bitmap = originalBitmap.asImageBitmap(),
                        contentDescription = stringResource(R.string.label_original),
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxSize()
                            .drawWithContent {
                                clipRect(right = size.width * effectiveFraction) {
                                    this@drawWithContent.drawContent()
                                }
                            }
                    )
                }

                // "Asli" Pill
                if (effectiveFraction > 0.12f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(10.dp)
                            .background(Color.Black.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                            .border(1.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.label_original).uppercase(),
                            color = Color.White,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // "HD Optimized" Pill
                if (effectiveFraction < 0.88f) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .background(WaGreen.copy(alpha = 0.92f), RoundedCornerShape(6.dp))
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.label_optimized).uppercase(),
                            color = WaBg,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Draggable Divider Line & Handle
                if (!forceShowOriginal) {
                    val density = LocalDensity.current
                    val dividerXPx = (boxWidthPx * sliderFraction).roundToInt()
                    val halfHandlePx = with(density) { 16.dp.roundToPx() }

                    Box(
                        modifier = Modifier
                            .offset { IntOffset(dividerXPx - 1, 0) }
                            .width(2.dp)
                            .fillMaxHeight()
                            .background(WaGreen)
                    )

                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .offset { IntOffset(dividerXPx - halfHandlePx, 0) }
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(WaGreen)
                            .border(2.dp, WaBg, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CompareArrows,
                            contentDescription = "Geser perbandingan",
                            tint = WaBg,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }

        // Loading Spinner Overlay
        if (isProcessing) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(WaBg.copy(alpha = 0.72f)),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        color = WaGreen,
                        strokeWidth = 3.dp,
                        modifier = Modifier.size(34.dp)
                    )
                    Text(
                        text = stringResource(R.string.processing_photo),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
