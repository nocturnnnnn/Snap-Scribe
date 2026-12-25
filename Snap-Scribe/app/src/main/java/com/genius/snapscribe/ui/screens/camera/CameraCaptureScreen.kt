package com.genius.snapscribe.ui.screens.camera

import android.Manifest
import android.content.Context
import android.net.Uri
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.FlashAuto
import androidx.compose.material.icons.outlined.FlashOff
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.GridOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.genius.snapscribe.R
import com.genius.snapscribe.data.ocr.OcrProcessor
import com.genius.snapscribe.data.ocr.SmartClassifier
import com.genius.snapscribe.data.repository.SessionRepository
import com.genius.snapscribe.data.repository.SnapRepository
import com.genius.snapscribe.domain.model.ImageSource
import com.genius.snapscribe.domain.model.Session
import com.genius.snapscribe.domain.model.SnapSource
import com.genius.snapscribe.domain.model.ThemeMode
import com.genius.snapscribe.ui.components.FilterPillChip
import com.genius.snapscribe.ui.components.ProLockBadge
import com.genius.snapscribe.ui.components.SnapBackTopBar
import com.genius.snapscribe.ui.components.SnapPrimaryButton
import com.genius.snapscribe.ui.components.StatusBadge
import com.genius.snapscribe.ui.theme.SnapScribeTheme
import com.genius.snapscribe.ui.theme.SnapSpacing
import com.genius.snapscribe.util.hasCameraPermission
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.first
import java.io.File
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import androidx.camera.core.Preview as CameraXPreview

enum class FlashMode { AUTO, ON, OFF }
enum class CaptureMode { DOCUMENT, HANDWRITTEN, WIFI }

@Composable
fun CameraCaptureRoute(
    snapRepository: SnapRepository,
    sessionRepository: SessionRepository,
    ocrProcessor: OcrProcessor,
    smartClassifier: SmartClassifier,
    onBack: () -> Unit,
    onSnapCaptured: (String) -> Unit,
    onProClick: (String) -> Unit,
    onShowMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val session by sessionRepository.session.collectAsStateWithLifecycle()
    val isPro = session is Session.Pro
    val scope = rememberCoroutineScope()

    var hasCameraAccess by remember { mutableStateOf(hasCameraPermission(context)) }
    var isProcessing by remember { mutableStateOf(false) }
    var flashMode by remember { mutableStateOf(FlashMode.AUTO) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val captureErrorMsg = stringResource(R.string.camera_capture_error)
    val noTextMsg = stringResource(R.string.camera_no_text_detected)

    suspend fun processAndSaveImage(imageUri: Uri, deleteOnEmptyOrError: File? = null) {
        val ocrResult = runCatching { ocrProcessor.processUri(imageUri) }
            .onFailure {
                deleteOnEmptyOrError?.delete()
                onShowMessage(captureErrorMsg)
            }
            .getOrNull() ?: return

        if (ocrResult.lines.isEmpty()) {
            deleteOnEmptyOrError?.delete()
            onShowMessage(noTextMsg)
            return
        }

        val snap = smartClassifier.classify(
            lines = ocrResult.lines,
            blocks = ocrResult.blocks,
            image = ImageSource.Uri(imageUri.toString()),
            source = SnapSource.SCANNED,
        )
        // Picker and MediaStore URIs may point to the same bytes. OCR alone
        // cannot identify a duplicate, since different images may share text.
        if (deleteOnEmptyOrError != null) {
            val candidates = snapRepository.observeSnaps().first()
            val existing = withContext(Dispatchers.IO) {
                candidates.firstOrNull { saved ->
                    val image = saved.image as? ImageSource.Uri ?: return@firstOrNull false
                    saved.fullText == snap.fullText && runCatching {
                        context.contentResolver.openInputStream(Uri.parse(image.uriString))?.use { original ->
                            deleteOnEmptyOrError.inputStream().use { copy -> sameImage(original, copy) }
                        } == true
                    }.getOrDefault(false)
                }
            }
            if (existing != null) {
                deleteOnEmptyOrError.delete()
                onSnapCaptured(existing.id)
                return
            }
        }
        snapRepository.addSnap(snap)
        onSnapCaptured(snap.id)
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        hasCameraAccess = granted
    }

    LaunchedEffect(Unit) {
        if (!hasCameraAccess) {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { pickedUri: Uri? ->
        if (pickedUri == null || isProcessing) return@rememberLauncherForActivityResult
        isProcessing = true
        scope.launch {
            try {
                val persistedFile = copyUriToSnapFile(context, pickedUri)
                if (persistedFile == null) {
                    onShowMessage(captureErrorMsg)
                } else {
                    processAndSaveImage(
                        imageUri = Uri.fromFile(persistedFile),
                        deleteOnEmptyOrError = persistedFile,
                    )
                }
            } finally {
                isProcessing = false
            }
        }
    }

    CameraCaptureScreen(
        isPro = isPro,
        isProcessing = isProcessing,
        flashMode = flashMode,
        onFlashModeChange = { next ->
            flashMode = next
            imageCapture?.flashMode = next.toCameraXFlashMode()
        },
        onBack = onBack,
        onGalleryClick = {
            if (!isProcessing) {
                photoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            }
        },
        onLockedModeClick = { onProClick("handwritten") },
        onShutterClick = { _ ->
            if (isProcessing) return@CameraCaptureScreen
            if (!hasCameraAccess) {
                cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                return@CameraCaptureScreen
            }
            val capture = imageCapture
            if (capture == null) {
                onShowMessage(captureErrorMsg)
                return@CameraCaptureScreen
            }
            isProcessing = true
            scope.launch {
                val outputFile = createSnapOutputFile(context)
                try {
                    capture.flashMode = flashMode.toCameraXFlashMode()
                    capture.awaitTakePicture(context, outputFile)
                    processAndSaveImage(
                        imageUri = Uri.fromFile(outputFile),
                        deleteOnEmptyOrError = outputFile,
                    )
                } catch (_: Exception) {
                    outputFile.delete()
                    onShowMessage(captureErrorMsg)
                } finally {
                    isProcessing = false
                }
            }
        },
        viewfinderContent = {
            if (hasCameraAccess) {
                CameraXPreviewBox(
                    flashMode = flashMode,
                    onImageCaptureReady = { capture -> imageCapture = capture },
                )
            } else {
                CameraPermissionPrompt(
                    onGrantClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                )
            }
        },
    )
}

@Composable
private fun CameraXPreviewBox(
    flashMode: FlashMode,
    onImageCaptureReady: (ImageCapture) -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT,
            )
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(lifecycleOwner) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = ContextCompat.getMainExecutor(context)
        var boundProvider: ProcessCameraProvider? = null

        cameraProviderFuture.addListener(
            {
                runCatching {
                    val provider = cameraProviderFuture.get()
                    boundProvider = provider
                    val preview = CameraXPreview.Builder().build().apply {
                        surfaceProvider = previewView.surfaceProvider
                    }
                    val capture = ImageCapture.Builder()
                        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                        .setFlashMode(flashMode.toCameraXFlashMode())
                        .build()
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_BACK_CAMERA,
                        preview,
                        capture,
                    )
                    onImageCaptureReady(capture)
                }
            },
            executor,
        )

        onDispose {
            boundProvider?.unbindAll()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun CameraPermissionPrompt(
    onGrantClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF1D1714))
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Outlined.PhotoCamera,
                contentDescription = null,
                tint = Color(0xFFF5E6D3),
                modifier = Modifier.size(44.dp),
            )
            Text(
                text = stringResource(R.string.camera_permission_title),
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFF5E6D3),
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.camera_permission_desc),
                style = MaterialTheme.typography.bodySmall,
                color = Color(0xFFD5C5B5),
                textAlign = TextAlign.Center,
            )
            SnapPrimaryButton(
                text = stringResource(R.string.camera_permission_grant),
                onClick = onGrantClick,
            )
        }
    }
}

@Composable
fun CameraCaptureScreen(
    isPro: Boolean,
    isProcessing: Boolean,
    onBack: () -> Unit,
    onGalleryClick: () -> Unit,
    onLockedModeClick: () -> Unit,
    onShutterClick: (CaptureMode) -> Unit,
    modifier: Modifier = Modifier,
    flashMode: FlashMode = FlashMode.AUTO,
    onFlashModeChange: ((FlashMode) -> Unit)? = null,
    viewfinderContent: @Composable BoxScope.() -> Unit = {
        Image(
            painter = painterResource(id = R.drawable.sample_camera_preview),
            contentDescription = stringResource(R.string.camera_title),
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
    },
) {
    val extended = SnapScribeTheme.extendedColors
    var localFlashMode by remember { mutableStateOf(flashMode) }
    val activeFlashMode = if (onFlashModeChange != null) flashMode else localFlashMode
    var showGrid by remember { mutableStateOf(true) }
    var multiSlip by remember { mutableStateOf(false) }
    var captureMode by remember { mutableStateOf(CaptureMode.DOCUMENT) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding(),
    ) {
        SnapBackTopBar(
            title = stringResource(R.string.camera_title),
            onBack = onBack,
        )

        // Top camera status & utility chips
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SnapSpacing.md, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusBadge(text = stringResource(R.string.camera_badge_ocr))

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val flashIcon = when (activeFlashMode) {
                    FlashMode.AUTO -> Icons.Outlined.FlashAuto
                    FlashMode.ON -> Icons.Outlined.FlashOn
                    FlashMode.OFF -> Icons.Outlined.FlashOff
                }
                val flashLabel = when (activeFlashMode) {
                    FlashMode.AUTO -> stringResource(R.string.camera_flash_auto)
                    FlashMode.ON -> stringResource(R.string.camera_flash_on)
                    FlashMode.OFF -> stringResource(R.string.camera_flash_off)
                }
                FilterPillChip(
                    label = flashLabel,
                    icon = flashIcon,
                    selected = activeFlashMode != FlashMode.OFF,
                    onClick = {
                        val next = when (activeFlashMode) {
                            FlashMode.AUTO -> FlashMode.ON
                            FlashMode.ON -> FlashMode.OFF
                            FlashMode.OFF -> FlashMode.AUTO
                        }
                        if (onFlashModeChange != null) {
                            onFlashModeChange(next)
                        } else {
                            localFlashMode = next
                        }
                    },
                )
                FilterPillChip(
                    label = stringResource(R.string.camera_grid),
                    icon = Icons.Outlined.GridOn,
                    selected = showGrid,
                    onClick = { showGrid = !showGrid },
                )
            }
        }

        // Viewfinder Frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .padding(horizontal = SnapSpacing.md, vertical = 8.dp)
                .clip(RoundedCornerShape(22.dp)),
        ) {
            viewfinderContent()

            // Bracket framing + optional grid
            val bracketColor = MaterialTheme.colorScheme.primary
            Canvas(modifier = Modifier.matchParentSize()) {
                if (showGrid) {
                    val gridColor = Color.White.copy(alpha = 0.25f)
                    drawLine(gridColor, Offset(size.width / 3f, 0f), Offset(size.width / 3f, size.height), 1.dp.toPx())
                    drawLine(gridColor, Offset(size.width * 2f / 3f, 0f), Offset(size.width * 2f / 3f, size.height), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height / 3f), Offset(size.width, size.height / 3f), 1.dp.toPx())
                    drawLine(gridColor, Offset(0f, size.height * 2f / 3f), Offset(size.width, size.height * 2f / 3f), 1.dp.toPx())
                }

                val inset = 28.dp.toPx()
                val arm = 32.dp.toPx()
                val stroke = 4.dp.toPx()

                // Top-left
                drawLine(bracketColor, Offset(inset, inset), Offset(inset + arm, inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + arm), stroke, StrokeCap.Round)
                // Top-right
                drawLine(bracketColor, Offset(size.width - inset, inset), Offset(size.width - inset - arm, inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + arm), stroke, StrokeCap.Round)
                // Bottom-left
                drawLine(bracketColor, Offset(inset, size.height - inset), Offset(inset + arm, size.height - inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - arm), stroke, StrokeCap.Round)
                // Bottom-right
                drawLine(bracketColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - arm, size.height - inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - arm), stroke, StrokeCap.Round)
            }

            Surface(
                shape = RoundedCornerShape(50),
                color = Color(0xCC1E1B18),
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 16.dp),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = Color(0xFF9EE0B2),
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = stringResource(R.string.camera_detect_hint),
                        style = MaterialTheme.typography.labelMedium,
                        color = Color(0xFFF5E6D3),
                    )
                }
            }

            if (isProcessing) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Color(0xB8181210)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Text(
                            text = stringResource(R.string.camera_processing),
                            style = MaterialTheme.typography.titleSmall,
                            color = Color(0xFFF5E6D3),
                        )
                    }
                }
            }
        }

        // Bottom Controls Tray
        Surface(
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLowest,
            border = BorderStroke(1.dp, extended.cardBorder),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(horizontal = SnapSpacing.md, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterPillChip(
                        label = stringResource(R.string.camera_mode_doc),
                        selected = captureMode == CaptureMode.DOCUMENT,
                        onClick = { captureMode = CaptureMode.DOCUMENT },
                    )
                    FilterPillChip(
                        label = stringResource(R.string.camera_mode_handwritten),
                        icon = if (isPro) Icons.Outlined.AutoAwesome else Icons.Outlined.Lock,
                        selected = captureMode == CaptureMode.HANDWRITTEN,
                        onClick = {
                            if (isPro) {
                                captureMode = CaptureMode.HANDWRITTEN
                            } else {
                                onLockedModeClick()
                            }
                        },
                    )
                    FilterPillChip(
                        label = stringResource(R.string.camera_mode_wifi),
                        selected = captureMode == CaptureMode.WIFI,
                        onClick = { captureMode = CaptureMode.WIFI },
                    )
                }

                // Gallery + Shutter + Single/Multi Slip
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 64.dp, minHeight = SnapSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClick = onGalleryClick)
                            .padding(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(R.string.camera_gallery),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    val shutterCd = stringResource(R.string.camera_shutter_cd)
                    Surface(
                        onClick = { onShutterClick(captureMode) },
                        enabled = !isProcessing,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        border = BorderStroke(4.dp, MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .size(72.dp)
                            .semantics { contentDescription = shutterCd },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.PhotoCamera,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }

                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier
                            .defaultMinSize(minWidth = 64.dp, minHeight = SnapSpacing.MinTouchTarget)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable(role = Role.Button, onClick = { multiSlip = !multiSlip })
                            .padding(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.MenuBook,
                            contentDescription = null,
                            tint = if (multiSlip) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = stringResource(
                                if (multiSlip) R.string.camera_multi_slip else R.string.camera_single_slip,
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, extended.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.camera_ledger_ready),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(R.string.camera_ledger_desc),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (!isPro && captureMode == CaptureMode.HANDWRITTEN) {
                            ProLockBadge()
                        }
                    }
                }
            }
        }
    }
}

private fun FlashMode.toCameraXFlashMode(): Int = when (this) {
    FlashMode.AUTO -> ImageCapture.FLASH_MODE_AUTO
    FlashMode.ON -> ImageCapture.FLASH_MODE_ON
    FlashMode.OFF -> ImageCapture.FLASH_MODE_OFF
}

private fun createSnapOutputFile(context: Context): File {
    val dir = File(context.filesDir, "snaps").apply { mkdirs() }
    return File(dir, "snap_${System.currentTimeMillis()}.jpg")
}

private suspend fun copyUriToSnapFile(context: Context, uri: Uri): File? = withContext(Dispatchers.IO) {
    val outputFile = createSnapOutputFile(context)
    runCatching {
        context.contentResolver.openInputStream(uri)?.use { input ->
            outputFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: error("Cannot open URI")
        outputFile
    }.getOrElse {
        outputFile.delete()
        null
    }
}

private suspend fun ImageCapture.awaitTakePicture(
    context: Context,
    outputFile: File,
): Uri = suspendCancellableCoroutine { cont ->
    val options = ImageCapture.OutputFileOptions.Builder(outputFile).build()
    takePicture(
        options,
        ContextCompat.getMainExecutor(context),
        object : ImageCapture.OnImageSavedCallback {
            override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                if (cont.isActive) {
                    cont.resume(outputFileResults.savedUri ?: Uri.fromFile(outputFile))
                }
            }

            override fun onError(exception: ImageCaptureException) {
                if (cont.isActive) {
                    cont.resumeWithException(exception)
                }
            }
        },
    )
}

@Preview(showBackground = true)
@Composable
private fun CameraDarkPreview() {
    SnapScribeTheme(themeMode = ThemeMode.DARK) {
        CameraCaptureScreen(
            isPro = false,
            isProcessing = false,
            onBack = {},
            onGalleryClick = {},
            onLockedModeClick = {},
            onShutterClick = {},
        )
    }
}
