package com.example.feature.camera

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Cameraswitch
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.EmojiEmotions
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.LooksOne
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.RadioButtonChecked
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.feature.calculator.CalculatorAutoLock
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.core.designsystem.BackgroundVariant
import com.example.core.designsystem.EmptyStateCard
import com.example.core.designsystem.ErrorBanner
import com.example.core.designsystem.GlassSurface
import com.example.core.designsystem.NovaBackground
import com.example.core.designsystem.RoundIconButton
import com.example.core.media.CameraFilter
import com.example.core.media.DoodleStroke
import com.example.core.media.ImageCompressionHelper
import com.example.core.media.NormalizedPoint
import com.example.core.media.StickerStamp
import com.example.ui.theme.NovaTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.util.UUID
import kotlin.math.roundToInt

private val DoodlePalette = listOf(
    Color(0xFFFFFFFF),
    Color(0xFFFF8A4C),
    Color(0xFFFB7185),
    Color(0xFFFBBF24),
    Color(0xFF34D399),
    Color(0xFF60A5FA),
    Color(0xFFA78BFA)
)

private val SnapStickers = listOf(
    "🔥", "✨", "❤️", "😂", "🥳", "😎", "💯", "🎉", "🌴", "☕", "🫶", "⚡"
)

data class CapturedSnapPayload(
    val dataUri: String,
    val caption: String,
    val viewOnce: Boolean
)

@Composable
fun CameraCaptureScreen(
    showPostToStoryOption: Boolean = false,
    showCloseButton: Boolean = true,
    bottomInsetDp: Int = 0,
    onPhotoConfirmed: (CapturedSnapPayload) -> Unit,
    onPostToStory: ((dataUri: String, caption: String) -> Unit)? = null,
    onCancel: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var lensFacing by remember { mutableIntStateOf(CameraSelector.LENS_FACING_BACK) }
    var flashMode by remember { mutableIntStateOf(ImageCapture.FLASH_MODE_OFF) }
    var zoomRatio by remember { mutableFloatStateOf(1f) }
    var timerSeconds by remember { mutableIntStateOf(0) } // 0, 3, 10
    var countdownRemaining by remember { mutableIntStateOf(0) }
    var selectedFilter by remember { mutableStateOf(CameraFilter.Normal) }
    var activeCamera by remember { mutableStateOf<Camera?>(null) }

    var capturedFile by remember { mutableStateOf<File?>(null) }
    var cameraError by remember { mutableStateOf<String?>(null) }
    var processing by remember { mutableStateOf(false) }

    // Post-capture creative editor states (Snapchat & WhatsApp style)
    var caption by remember { mutableStateOf("") }
    var viewOnce by remember { mutableStateOf(false) }
    var drawMode by remember { mutableStateOf(false) }
    var showStickerTray by remember { mutableStateOf(false) }
    var showFilterTray by remember { mutableStateOf(true) }
    var selectedBrushColor by remember { mutableStateOf(DoodlePalette[1]) }
    val strokes = remember { mutableStateListOf<DoodleStroke>() }
    val activeStrokePoints = remember { mutableStateListOf<NormalizedPoint>() }
    val stickers = remember { mutableStateListOf<StickerStamp>() }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val galleryImportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val file = ImageCompressionHelper.copyUriToPrivateFile(context, uri)
                if (file != null) {
                    strokes.clear()
                    stickers.clear()
                    caption = ""
                    capturedFile = file
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            CalculatorAutoLock.suppressNextAutoLock()
            permissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    fun triggerCaptureNow() {
        val mediaDir = File(context.filesDir, "media").apply { mkdirs() }
        val file = File(mediaDir, "cam_${UUID.randomUUID()}.jpg")
        val output = ImageCapture.OutputFileOptions.Builder(file).build()
        imageCapture.takePicture(
            output,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    strokes.clear()
                    stickers.clear()
                    caption = ""
                    viewOnce = false
                    drawMode = false
                    showStickerTray = false
                    capturedFile = file
                }

                override fun onError(exception: ImageCaptureException) {
                    cameraError = "Couldn't take the photo. Please try again."
                }
            }
        )
    }

    NovaBackground(variant = BackgroundVariant.Base) {
        if (!hasCameraPermission) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(20.dp)
            ) {
                if (showCloseButton) {
                    RoundIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Close camera",
                        onClick = onCancel
                    )
                }
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    EmptyStateCard(
                        icon = Icons.Outlined.PhotoCamera,
                        title = "Camera Studio",
                        subtitle = "Allow camera access to snap photos with live filters, doodles, stickers, and View-Once sharing.",
                        actionLabel = "Enable camera",
                        onAction = {
                            CalculatorAutoLock.suppressNextAutoLock()
                            permissionLauncher.launch(Manifest.permission.CAMERA)
                        }
                    )
                }
            }
            return@NovaBackground
        }

        val previewFile = capturedFile
        if (previewFile != null && previewFile.exists()) {
            // POST-CAPTURE SNAPCHAT / WHATSAPP CREATIVE EDITOR
            val bmp by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                initialValue = null,
                key1 = previewFile.absolutePath
            ) {
                value = withContext(Dispatchers.IO) {
                    ImageCompressionHelper.decodeFileToBitmapDownsampled(
                        filePath = previewFile.absolutePath,
                        maxDimPx = 1440
                    )?.asImageBitmap()
                }
            }
            var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }

            val previewBmp = bmp
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black)
                    .imePadding()
            ) {
                if (previewBmp != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(drawMode, selectedBrushColor) {
                                if (drawMode) {
                                    detectDragGestures(
                                        onDragStart = { offset ->
                                            activeStrokePoints.clear()
                                            if (canvasSize.width > 0 && canvasSize.height > 0) {
                                                activeStrokePoints.add(
                                                    NormalizedPoint(
                                                        (offset.x / canvasSize.width).coerceIn(0f, 1f),
                                                        (offset.y / canvasSize.height).coerceIn(0f, 1f)
                                                    )
                                                )
                                            }
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            if (canvasSize.width > 0 && canvasSize.height > 0) {
                                                activeStrokePoints.add(
                                                    NormalizedPoint(
                                                        (change.position.x / canvasSize.width).coerceIn(0f, 1f),
                                                        (change.position.y / canvasSize.height).coerceIn(0f, 1f)
                                                    )
                                                )
                                            }
                                        },
                                        onDragEnd = {
                                            if (activeStrokePoints.size >= 2) {
                                                strokes.add(
                                                    DoodleStroke(
                                                        colorArgb = selectedBrushColor.toArgb(),
                                                        points = activeStrokePoints.toList()
                                                    )
                                                )
                                            }
                                            activeStrokePoints.clear()
                                        }
                                    )
                                }
                            }
                    ) {
                        Image(
                            bitmap = previewBmp,
                            contentDescription = "Captured photo preview",
                            contentScale = ContentScale.Crop,
                            colorFilter = if (selectedFilter == CameraFilter.Normal) {
                                null
                            } else {
                                ColorFilter.colorMatrix(ColorMatrix(selectedFilter.matrixValues))
                            },
                            modifier = Modifier.fillMaxSize()
                        )

                        // Doodle Canvas Overlay
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            strokes.forEach { stroke ->
                                if (stroke.points.size >= 2) {
                                    val path = Path().apply {
                                        moveTo(stroke.points[0].x * size.width, stroke.points[0].y * size.height)
                                        stroke.points.drop(1).forEach { pt ->
                                            lineTo(pt.x * size.width, pt.y * size.height)
                                        }
                                    }
                                    drawPath(
                                        path = path,
                                        color = Color(stroke.colorArgb),
                                        style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                    )
                                }
                            }
                            if (activeStrokePoints.size >= 2) {
                                val path = Path().apply {
                                    moveTo(activeStrokePoints[0].x * size.width, activeStrokePoints[0].y * size.height)
                                    activeStrokePoints.drop(1).forEach { pt ->
                                        lineTo(pt.x * size.width, pt.y * size.height)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = selectedBrushColor,
                                    style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                                )
                            }
                        }

                        // Placed Sticker Stamps (tap any sticker to remove)
                        stickers.forEach { stamp ->
                            Text(
                                text = stamp.emoji,
                                fontSize = 44.sp,
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            (stamp.normX * canvasSize.width - 55).roundToInt(),
                                            (stamp.normY * canvasSize.height - 55).roundToInt()
                                        )
                                    }
                                    .clickable { stickers.remove(stamp) }
                            )
                        }
                    }
                }

                // Top Creative Toolbar: Close, Filter, Draw, Undo, Stickers
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RoundIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Discard snap",
                        fillColor = Color.Black.copy(alpha = 0.55f),
                        onClick = {
                            previewFile.delete()
                            capturedFile = null
                        },
                        tag = "camera_retake_button"
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (strokes.isNotEmpty()) {
                            RoundIconButton(
                                icon = Icons.AutoMirrored.Rounded.Undo,
                                contentDescription = "Undo stroke",
                                fillColor = Color.Black.copy(alpha = 0.55f),
                                onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) }
                            )
                        }
                        RoundIconButton(
                            icon = Icons.Outlined.AutoAwesome,
                            contentDescription = "Filters",
                            fillColor = if (showFilterTray) NovaTheme.colors.accentOrange else Color.Black.copy(alpha = 0.55f),
                            iconTint = if (showFilterTray) Color.Black else Color.White,
                            onClick = {
                                showFilterTray = !showFilterTray
                                if (showFilterTray) {
                                    drawMode = false
                                    showStickerTray = false
                                }
                            },
                            tag = "camera_filter_toggle"
                        )
                        RoundIconButton(
                            icon = Icons.Outlined.Draw,
                            contentDescription = "Draw on photo",
                            fillColor = if (drawMode) NovaTheme.colors.accentOrange else Color.Black.copy(alpha = 0.55f),
                            iconTint = if (drawMode) Color.Black else Color.White,
                            onClick = {
                                drawMode = !drawMode
                                if (drawMode) {
                                    showStickerTray = false
                                    showFilterTray = false
                                }
                            },
                            tag = "camera_draw_toggle"
                        )
                        RoundIconButton(
                            icon = Icons.Outlined.EmojiEmotions,
                            contentDescription = "Add sticker",
                            fillColor = if (showStickerTray) NovaTheme.colors.accentOrange else Color.Black.copy(alpha = 0.55f),
                            iconTint = if (showStickerTray) Color.Black else Color.White,
                            onClick = {
                                showStickerTray = !showStickerTray
                                if (showStickerTray) {
                                    drawMode = false
                                    showFilterTray = false
                                }
                            },
                            tag = "camera_sticker_toggle"
                        )
                    }
                }

                // Bottom Creative Controls + Caption + View-Once + Send
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .padding(bottom = bottomInsetDp.dp)
                        .background(Color.Black.copy(alpha = 0.58f))
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    // Brush Color Picker when in Draw mode
                    if (drawMode) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            DoodlePalette.forEach { brush ->
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(brush)
                                        .border(
                                            width = if (selectedBrushColor == brush) 3.dp else 1.dp,
                                            color = if (selectedBrushColor == brush) Color.White else Color.White.copy(alpha = 0.35f),
                                            shape = CircleShape
                                        )
                                        .clickable { selectedBrushColor = brush }
                                )
                            }
                        }
                    }

                    // Filter Strip
                    if (showFilterTray) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CameraFilter.entries.forEach { filter ->
                                val isSel = selectedFilter == filter
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(if (isSel) NovaTheme.colors.accentOrange else Color.White.copy(alpha = 0.14f))
                                        .clickable { selectedFilter = filter }
                                        .padding(horizontal = 14.dp, vertical = 7.dp)
                                ) {
                                    Text(
                                        text = filter.label,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = if (isSel) Color.Black else Color.White
                                    )
                                }
                            }
                        }
                    }

                    // Sticker Stamp Tray
                    if (showStickerTray) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                                .padding(bottom = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SnapStickers.forEach { emoji ->
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .background(Color.White.copy(alpha = 0.14f))
                                        .clickable {
                                            val count = stickers.size
                                            val x = (0.28f + (count % 3) * 0.22f).coerceIn(0.18f, 0.82f)
                                            val y = (0.30f + (count / 3) * 0.16f).coerceIn(0.20f, 0.72f)
                                            stickers.add(StickerStamp(emoji = emoji, normX = x, normY = y))
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(text = emoji, fontSize = 24.sp)
                                }
                            }
                        }
                    }

                    // Caption Pill + View-Once (1) Toggle + Send Button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        GlassSurface(
                            modifier = Modifier.weight(1f),
                            cornerRadius = 24.dp,
                            fillColor = Color.White.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (caption.isEmpty()) {
                                        Text(
                                            text = "Add a caption...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = Color.White.copy(alpha = 0.65f)
                                        )
                                    }
                                    BasicTextField(
                                        value = caption,
                                        onValueChange = { caption = it.take(300) },
                                        singleLine = true,
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White),
                                        cursorBrush = SolidColor(NovaTheme.colors.accentOrange),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("camera_caption_input")
                                    )
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                // View-Once (1) button just like WhatsApp / Snapchat!
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .testTag("camera_view_once_toggle")
                                        .clip(CircleShape)
                                        .background(
                                            if (viewOnce) NovaTheme.colors.accentOrange else Color.White.copy(alpha = 0.14f)
                                        )
                                        .clickable { viewOnce = !viewOnce },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.LooksOne,
                                        contentDescription = if (viewOnce) "View once enabled" else "Enable view once",
                                        tint = if (viewOnce) Color.Black else Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }

                        if (showPostToStoryOption && onPostToStory != null) {
                            Box(
                                modifier = Modifier
                                    .height(48.dp)
                                    .testTag("camera_post_story_button")
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(Color.White.copy(alpha = 0.18f))
                                    .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(24.dp))
                                    .clickable(enabled = !processing) {
                                        processing = true
                                        scope.launch {
                                            val dataUri = ImageCompressionHelper.renderAndCompressEditedPhoto(
                                                file = previewFile,
                                                filter = selectedFilter,
                                                strokes = strokes.toList(),
                                                stickers = stickers.toList()
                                            )
                                            processing = false
                                            previewFile.delete()
                                            capturedFile = null
                                            if (dataUri != null) {
                                                onPostToStory(dataUri, caption)
                                            } else {
                                                cameraError = "Unable to prepare photo"
                                            }
                                        }
                                    }
                                    .padding(horizontal = 14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.RadioButtonChecked,
                                        contentDescription = "Post to Story",
                                        tint = NovaTheme.colors.accentPeachLink,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "Story",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White
                                    )
                                }
                            }
                        }

                        // Send to Chat Circle Button
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("camera_confirm_button")
                                .clip(CircleShape)
                                .background(NovaTheme.colors.accentOrange)
                                .clickable(enabled = !processing) {
                                    processing = true
                                    scope.launch {
                                        val dataUri = ImageCompressionHelper.renderAndCompressEditedPhoto(
                                            file = previewFile,
                                            filter = selectedFilter,
                                            strokes = strokes.toList(),
                                            stickers = stickers.toList()
                                        )
                                        processing = false
                                        previewFile.delete()
                                        capturedFile = null
                                        if (dataUri != null) {
                                            onPhotoConfirmed(
                                                CapturedSnapPayload(
                                                    dataUri = dataUri,
                                                    caption = caption.trim(),
                                                    viewOnce = viewOnce
                                                )
                                            )
                                        } else {
                                            cameraError = "Unable to prepare captured photo."
                                        }
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            if (processing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.Black,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Send,
                                    contentDescription = "Send snap",
                                    tint = Color.Black,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }

                    if (viewOnce) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "View-once active — recipient can open this photo only once",
                            style = MaterialTheme.typography.labelSmall,
                            color = NovaTheme.colors.accentPeachLink
                        )
                    }
                }
            }
            return@NovaBackground
        }

        // LIVE CAMERAX STUDIO PREVIEW
        val previewView = remember { PreviewView(context) }
        DisposableEffect(lensFacing, flashMode) {
            val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
            val executor = ContextCompat.getMainExecutor(context)
            cameraProviderFuture.addListener({
                try {
                    val provider = cameraProviderFuture.get()
                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }
                    imageCapture.flashMode = flashMode
                    val selector = CameraSelector.Builder().requireLensFacing(lensFacing).build()
                    provider.unbindAll()
                    val bound = provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
                    activeCamera = bound
                    bound.cameraControl.setZoomRatio(zoomRatio)
                    cameraError = null
                } catch (e: Exception) {
                    cameraError = "Camera isn't available on this device right now."
                }
            }, executor)
            onDispose {
                activeCamera = null
                runCatching { cameraProviderFuture.get().unbindAll() }
            }
        }

        LaunchedEffect(zoomRatio, activeCamera) {
            runCatching { activeCamera?.cameraControl?.setZoomRatio(zoomRatio) }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            AndroidView(
                factory = { previewView },
                modifier = Modifier.fillMaxSize()
            )

            // Subtle live color mood preview veil for selected Snapchat filter
            val previewVeil = when (selectedFilter) {
                CameraFilter.Mocha -> Color(0x227A5F53)
                CameraFilter.Golden -> Color(0x24FF9E44)
                CameraFilter.Noir -> Color(0x36101010)
                CameraFilter.Vintage -> Color(0x22A87C4F)
                CameraFilter.Emerald -> Color(0x2210B981)
                CameraFilter.Dreamy -> Color(0x248B5CF6)
                CameraFilter.Normal -> Color.Transparent
            }
            if (previewVeil != Color.Transparent) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(previewVeil)
                )
            }

            // Top bar: Close (optional), Flash cycle, Timer cycle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (showCloseButton) {
                    RoundIconButton(
                        icon = Icons.Outlined.Close,
                        contentDescription = "Cancel camera",
                        onClick = onCancel,
                        fillColor = Color.Black.copy(alpha = 0.48f),
                        tag = "camera_close_button"
                    )
                } else {
                    Text(
                        text = "Camera",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color.Black.copy(alpha = 0.42f))
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    // Self-timer toggle: Off -> 3s -> 10s
                    Box(
                        modifier = Modifier
                            .height(42.dp)
                            .testTag("camera_timer_button")
                            .clip(RoundedCornerShape(21.dp))
                            .background(
                                if (timerSeconds > 0) NovaTheme.colors.accentOrange else Color.Black.copy(alpha = 0.48f)
                            )
                            .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(21.dp))
                            .clickable {
                                timerSeconds = when (timerSeconds) {
                                    0 -> 3
                                    3 -> 10
                                    else -> 0
                                }
                            }
                            .padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Outlined.Timer,
                                contentDescription = "Self timer",
                                tint = if (timerSeconds > 0) Color.Black else Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            if (timerSeconds > 0) {
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "${timerSeconds}s",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.Black
                                )
                            }
                        }
                    }

                    // Flash mode cycle: Off -> On -> Auto
                    val flashIcon = when (flashMode) {
                        ImageCapture.FLASH_MODE_ON -> Icons.Outlined.FlashOn
                        ImageCapture.FLASH_MODE_AUTO -> Icons.Outlined.FlashAuto
                        else -> Icons.Outlined.FlashOff
                    }
                    RoundIconButton(
                        icon = flashIcon,
                        contentDescription = "Cycle flash mode",
                        onClick = {
                            flashMode = when (flashMode) {
                                ImageCapture.FLASH_MODE_OFF -> ImageCapture.FLASH_MODE_ON
                                ImageCapture.FLASH_MODE_ON -> ImageCapture.FLASH_MODE_AUTO
                                else -> ImageCapture.FLASH_MODE_OFF
                            }
                        },
                        fillColor = Color.Black.copy(alpha = 0.48f),
                        iconTint = if (flashMode != ImageCapture.FLASH_MODE_OFF) NovaTheme.colors.accentOrange else Color.White,
                        tag = "camera_flash_button"
                    )
                }
            }

            // Big Timer Countdown Overlay
            if (countdownRemaining > 0) {
                Box(
                    modifier = Modifier
                        .size(110.dp)
                        .align(Alignment.Center)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.62f))
                        .border(2.dp, NovaTheme.colors.accentOrange, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = countdownRemaining.toString(),
                        style = MaterialTheme.typography.displayLarge,
                        color = Color.White
                    )
                }
            }

            if (cameraError != null) {
                ErrorBanner(
                    message = cameraError!!,
                    modifier = Modifier.align(Alignment.Center)
                )
            }

            // Bottom Zoom + Filter Carousel + Gallery / Shutter / Switch Lens
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = (bottomInsetDp + 16).dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Zoom Pills (1x, 2x, 3x)
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(20.dp))
                        .background(Color.Black.copy(alpha = 0.45f))
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf(1f to "1x", 2f to "2x", 3f to "3x").forEach { (ratio, label) ->
                        val active = zoomRatio == ratio
                        Box(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(if (active) NovaTheme.colors.accentOrange else Color.Transparent)
                                .clickable { zoomRatio = ratio }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = if (active) Color.Black else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Snapchat-style Filter Carousel
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    CameraFilter.entries.forEach { filter ->
                        val active = selectedFilter == filter
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(if (active) NovaTheme.colors.accentOrange else Color.Black.copy(alpha = 0.48f))
                                .border(
                                    1.dp,
                                    if (active) NovaTheme.colors.accentOrange else Color.White.copy(alpha = 0.16f),
                                    RoundedCornerShape(16.dp)
                                )
                                .clickable { selectedFilter = filter }
                                .padding(horizontal = 13.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = filter.label,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = if (active) Color.Black else Color.White
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 32.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Gallery import into creative editor
                    RoundIconButton(
                        icon = Icons.Outlined.PhotoLibrary,
                        contentDescription = "Edit photo from gallery",
                        onClick = {
                            CalculatorAutoLock.suppressNextAutoLock()
                            galleryImportLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        size = 48.dp,
                        fillColor = Color.Black.copy(alpha = 0.50f),
                        tag = "camera_gallery_button"
                    )

                    // Snapchat/WhatsApp Shutter button
                    Box(
                        modifier = Modifier
                            .size(78.dp)
                            .testTag("camera_shutter_button")
                            .clip(CircleShape)
                            .border(4.dp, Color.White, CircleShape)
                            .padding(6.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .clickable(enabled = countdownRemaining == 0) {
                                if (timerSeconds > 0) {
                                    scope.launch {
                                        for (sec in timerSeconds downTo 1) {
                                            countdownRemaining = sec
                                            delay(1000L)
                                        }
                                        countdownRemaining = 0
                                        triggerCaptureNow()
                                    }
                                } else {
                                    triggerCaptureNow()
                                }
                            }
                    )

                    // Switch Front / Rear lens
                    RoundIconButton(
                        icon = Icons.Outlined.Cameraswitch,
                        contentDescription = "Switch camera",
                        onClick = {
                            lensFacing = if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                                CameraSelector.LENS_FACING_FRONT
                            } else {
                                CameraSelector.LENS_FACING_BACK
                            }
                        },
                        size = 48.dp,
                        fillColor = Color.Black.copy(alpha = 0.50f),
                        tag = "camera_switch_button"
                    )
                }
            }
        }
    }
}
