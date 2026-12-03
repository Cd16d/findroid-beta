package dev.jdtech.jellyfin.presentation.account.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.account.security.ConfigureFullscreenDialogWindow
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Interactive circular pan-and-zoom cropper in pure Compose that decodes the chosen image via
 * [ImageDecoder] (preserving EXIF orientation) and exports a 512×512 JPEG byte array.
 */
@Composable
fun AvatarCropDialog(
    imageUri: Uri,
    onDismiss: () -> Unit,
    onCropped: (ByteArray) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var decodedBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var loadFailed by remember(imageUri) { mutableStateOf(false) }
    var isExporting by remember { mutableStateOf(false) }

    LaunchedEffect(imageUri) {
        loadFailed = false
        decodedBitmap =
            withContext(Dispatchers.IO) {
                runCatching {
                    val source = ImageDecoder.createSource(context.contentResolver, imageUri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                        val maxDim = max(info.size.width, info.size.height)
                        if (maxDim > MAX_DECODE_DIMENSION) {
                            val ratio = MAX_DECODE_DIMENSION.toFloat() / maxDim.toFloat()
                            decoder.setTargetSize(
                                (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                                (info.size.height * ratio).roundToInt().coerceAtLeast(1),
                            )
                        }
                    }
                }
                    .getOrNull()
            }
        if (decodedBitmap == null) {
            loadFailed = true
        }
    }

    Dialog(
        onDismissRequest = { if (!isExporting) onDismiss() },
        properties =
            DialogProperties(
                usePlatformDefaultWidth = false,
                decorFitsSystemWindows = false,
                dismissOnBackPress = !isExporting,
                dismissOnClickOutside = false,
            ),
    ) {
        ConfigureFullscreenDialogWindow(isLightBackground = false)
        AvatarCropContent(
            bitmap = decodedBitmap,
            loadFailed = loadFailed,
            isExporting = isExporting,
            onDismiss = onDismiss,
            onSaveCrop = { bmp, scale, offset, cropDiameterPx ->
                if (isExporting) return@AvatarCropContent
                isExporting = true
                scope.launch {
                    val bytes =
                        withContext(Dispatchers.Default) {
                            exportCroppedJpeg(bmp, scale, offset, cropDiameterPx)
                        }
                    isExporting = false
                    onCropped(bytes)
                }
            },
        )
    }
}

@Composable
private fun AvatarCropContent(
    bitmap: Bitmap?,
    loadFailed: Boolean,
    isExporting: Boolean,
    onDismiss: () -> Unit,
    onSaveCrop: (Bitmap, Float, Offset, Float) -> Unit,
) {
    var scale by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    var latestCropDiameterPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).systemBarsPadding(),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Box(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            ) {
                IconButton(
                    onClick = onDismiss,
                    enabled = !isExporting,
                    modifier = Modifier.align(Alignment.CenterStart),
                ) {
                    Icon(
                        painter = painterResource(CoreR.drawable.ic_x),
                        contentDescription = stringResource(CoreR.string.cancel),
                        tint = Color.White,
                    )
                }
                Text(
                    text = stringResource(CoreR.string.crop_photo_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Medium,
                    color = Color.White,
                    modifier = Modifier.align(Alignment.Center),
                )
            }

            BoxWithConstraints(
                modifier = Modifier.weight(1f).fillMaxWidth().clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                val density = LocalDensity.current
                val containerWidthPx = with(density) { maxWidth.toPx() }
                val containerHeightPx = with(density) { maxHeight.toPx() }
                val cropDiameterPx =
                    (min(containerWidthPx, containerHeightPx) * 0.78f).coerceAtLeast(1f)
                latestCropDiameterPx = cropDiameterPx

                if (bitmap != null) {
                    val baseScale =
                        max(
                            cropDiameterPx / bitmap.width.toFloat(),
                            cropDiameterPx / bitmap.height.toFloat(),
                        )
                    val baseWidth = bitmap.width * baseScale
                    val baseHeight = bitmap.height * baseScale

                    fun clampOffset(candidate: Offset, targetScale: Float): Offset {
                        val maxX =
                            ((baseWidth * targetScale) - cropDiameterPx).coerceAtLeast(0f) / 2f
                        val maxY =
                            ((baseHeight * targetScale) - cropDiameterPx).coerceAtLeast(0f) / 2f
                        return Offset(
                            x = candidate.x.coerceIn(-maxX, maxX),
                            y = candidate.y.coerceIn(-maxY, maxY),
                        )
                    }

                    val imageModifier =
                        with(density) {
                            Modifier.size(baseWidth.toDp(), baseHeight.toDp())
                        }

                    Box(
                        modifier =
                            Modifier.fillMaxSize().pointerInput(bitmap, cropDiameterPx) {
                                detectTransformGestures { _, pan, zoom, _ ->
                                    val nextScale = (scale * zoom).coerceIn(1f, 5f)
                                    val nextOffset = clampOffset(offset + pan, nextScale)
                                    scale = nextScale
                                    offset = nextOffset
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.FillBounds,
                            modifier =
                                imageModifier.graphicsLayer {
                                    scaleX = scale
                                    scaleY = scale
                                    translationX = offset.x
                                    translationY = offset.y
                                },
                        )

                        ComposeCanvas(
                            modifier =
                                Modifier.fillMaxSize()
                                    .graphicsLayer(
                                        compositingStrategy = CompositingStrategy.Offscreen,
                                    ),
                        ) {
                            val squareTopLeft =
                                Offset(
                                    x = (size.width - cropDiameterPx) / 2f,
                                    y = (size.height - cropDiameterPx) / 2f,
                                )
                            val squareSize = Size(cropDiameterPx, cropDiameterPx)

                            drawRect(color = Color.Black.copy(alpha = 0.62f))
                            drawRect(
                                color = Color.Transparent,
                                topLeft = squareTopLeft,
                                size = squareSize,
                                blendMode = BlendMode.Clear,
                            )
                            drawRect(
                                color = Color.White.copy(alpha = 0.55f),
                                topLeft = squareTopLeft,
                                size = squareSize,
                                style = Stroke(width = 1.5.dp.toPx()),
                            )
                            drawCircle(
                                color = Color.White.copy(alpha = 0.9f),
                                radius = cropDiameterPx / 2f,
                                center = Offset(size.width / 2f, size.height / 2f),
                                style = Stroke(width = 2.dp.toPx()),
                            )
                        }
                    }
                } else if (loadFailed) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(CoreR.string.photo_update_failed),
                            color = Color.White,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        TextButton(onClick = onDismiss) {
                            Text(text = stringResource(CoreR.string.cancel))
                        }
                    }
                } else {
                    CircularProgressIndicator(color = Color.White)
                }

                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.65f),
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp),
                ) {
                    Text(
                        text = stringResource(CoreR.string.crop_photo_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }

                Button(
                    onClick = {
                        val bmp = bitmap ?: return@Button
                        if (latestCropDiameterPx > 0f) {
                            onSaveCrop(bmp, scale, offset, latestCropDiameterPx)
                        }
                    },
                    enabled = bitmap != null && !isExporting && latestCropDiameterPx > 0f,
                    shape = CircleShape,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(20.dp),
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                    } else {
                        Text(text = stringResource(CoreR.string.save))
                    }
                }
            }
        }
    }
}

private fun exportCroppedJpeg(
    source: Bitmap,
    scale: Float,
    offset: Offset,
    cropDiameterPx: Float,
): ByteArray {
    val baseScale =
        max(
            cropDiameterPx / source.width.toFloat(),
            cropDiameterPx / source.height.toFloat(),
        )
    val totalScale = baseScale * scale
    val halfCropInBmp = (cropDiameterPx / 2f) / totalScale
    val centerX = (source.width / 2f) - (offset.x / totalScale)
    val centerY = (source.height / 2f) - (offset.y / totalScale)

    val srcSize = (halfCropInBmp * 2f).roundToInt().coerceAtLeast(1)
    val maxLeft = (source.width - srcSize).coerceAtLeast(0)
    val maxTop = (source.height - srcSize).coerceAtLeast(0)
    val left = (centerX - halfCropInBmp).roundToInt().coerceIn(0, maxLeft)
    val top = (centerY - halfCropInBmp).roundToInt().coerceIn(0, maxTop)
    val right = (left + srcSize).coerceAtMost(source.width)
    val bottom = (top + srcSize).coerceAtMost(source.height)

    val output = Bitmap.createBitmap(OUTPUT_SIZE_PX, OUTPUT_SIZE_PX, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    canvas.drawBitmap(
        source,
        Rect(left, top, right, bottom),
        Rect(0, 0, OUTPUT_SIZE_PX, OUTPUT_SIZE_PX),
        paint,
    )

    val stream = ByteArrayOutputStream()
    output.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, stream)
    output.recycle()
    return stream.toByteArray()
}

private const val MAX_DECODE_DIMENSION = 1600
private const val OUTPUT_SIZE_PX = 512
private const val JPEG_QUALITY = 90

@Preview(showBackground = true)
@Composable
private fun AvatarCropContentPreview() {
    val sample = remember {
        Bitmap.createBitmap(400, 300, Bitmap.Config.ARGB_8888).apply {
            Canvas(this).drawColor(AndroidColor.rgb(55, 110, 175))
        }
    }
    FindroidTheme(darkTheme = true) {
        AvatarCropContent(
            bitmap = sample,
            loadFailed = false,
            isExporting = false,
            onDismiss = {},
            onSaveCrop = { _, _, _, _ -> },
        )
    }
}
