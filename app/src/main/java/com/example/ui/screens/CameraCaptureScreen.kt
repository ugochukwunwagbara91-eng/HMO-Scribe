package com.example.ui.screens

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.RecognizerIntent
import android.view.MotionEvent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.FocusMeteringAction
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.FlashOff
import androidx.compose.material.icons.rounded.FlashOn
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import com.example.data.local.HmoEntity
import com.example.data.model.CapturedPage
import com.example.engine.ImageProcessor
import com.example.ui.viewmodel.InterpretationUiState
import java.io.File
import java.util.concurrent.TimeUnit

private val PAGE_TAGS = listOf("Doctor Note", "Prescription", "Lab Request", "HMO Card")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CameraCaptureScreen(
    pages: List<CapturedPage>,
    hmos: List<HmoEntity>,
    profiles: List<String>,
    selectedProfile: String,
    selectedHmo: String,
    manualText: String,
    interpretationState: InterpretationUiState,
    onProfileChange: (String) -> Unit,
    onHmoChange: (String) -> Unit,
    onManualTextChange: (String) -> Unit,
    onCapturedFile: (String, String, Boolean) -> Unit,
    onImportGallery: (android.net.Uri, String) -> Unit,
    onImportPdf: (android.net.Uri) -> Unit,
    onRotatePage: (String) -> Unit,
    onCropPage: (String) -> Unit,
    onEnhancePage: (String) -> Unit,
    onRemovePage: (String) -> Unit,
    onInterpretNow: () -> Unit,
    onResetError: () -> Unit,
    onInterpretedNavigate: (Long) -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        hasCameraPermission = it
    }
    LaunchedEffect(Unit) {
        if (!hasCameraPermission) permissionLauncher.launch(Manifest.permission.CAMERA)
    }

    LaunchedEffect(interpretationState) {
        if (interpretationState is InterpretationUiState.Completed) {
            onInterpretedNavigate(interpretationState.encounterId)
        }
    }

    var activeTag by remember { mutableStateOf(PAGE_TAGS.first()) }
    var flashOn by remember { mutableStateOf(false) }
    var showTypedSheet by remember { mutableStateOf(false) }
    var editingPage by remember { mutableStateOf<CapturedPage?>(null) }
    var hmoExpanded by remember { mutableStateOf(false) }

    var cameraRef by remember { mutableStateOf<Camera?>(null) }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }

    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            onImportGallery(uri, activeTag)
        }
    }
    val pdfLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            onImportPdf(uri)
        }
    }
    val voiceLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            val spoken = res.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull().orEmpty()
            if (spoken.isNotBlank()) {
                val combined = if (manualText.isBlank()) spoken else "$manualText\n$spoken"
                onManualTextChange(combined)
                showTypedSheet = true
            }
        }
    }

    fun takePhoto() {
        val outFile = File(ImageProcessor.capturesDir(context), "scan_${System.currentTimeMillis()}.jpg")
        val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
        imageCapture.flashMode = if (flashOn) ImageCapture.FLASH_MODE_ON else ImageCapture.FLASH_MODE_OFF
        imageCapture.takePicture(
            opts,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                    onCapturedFile(outFile.absolutePath, activeTag, false)
                }

                override fun onError(exception: ImageCaptureException) {
                    // Handled gracefully by leaving preview live for retake
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("New Encounter Scan") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("camera_back_btn")) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            flashOn = !flashOn
                            cameraRef?.cameraControl?.enableTorch(flashOn)
                        },
                        modifier = Modifier.testTag("camera_flash_btn")
                    ) {
                        Icon(
                            if (flashOn) Icons.Rounded.FlashOn else Icons.Rounded.FlashOff,
                            contentDescription = "Toggle flash"
                        )
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Document page tag selector
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(PAGE_TAGS) { tag ->
                    FilterChip(
                        selected = activeTag == tag,
                        onClick = { activeTag = tag },
                        label = { Text(tag, maxLines = 1) }
                    )
                }
            }

            // Live CameraX Viewfinder
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .aspectRatio(4f / 3.4f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Color(0xFF0E1D1A))
            ) {
                if (hasCameraPermission) {
                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                implementationMode = PreviewView.ImplementationMode.COMPATIBLE
                            }
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                runCatching {
                                    provider.unbindAll()
                                    val cam = provider.bindToLifecycle(
                                        lifecycleOwner,
                                        CameraSelector.DEFAULT_BACK_CAMERA,
                                        preview,
                                        imageCapture
                                    )
                                    cameraRef = cam
                                    cam.cameraControl.enableTorch(flashOn)
                                }
                            }, ContextCompat.getMainExecutor(ctx))

                            previewView.setOnTouchListener { v, event ->
                                if (event.action == MotionEvent.ACTION_UP) {
                                    val point = previewView.meteringPointFactory.createPoint(event.x, event.y)
                                    val action = FocusMeteringAction.Builder(point, FocusMeteringAction.FLAG_AF)
                                        .setAutoCancelDuration(3, TimeUnit.SECONDS)
                                        .build()
                                    cameraRef?.cameraControl?.startFocusAndMetering(action)
                                    v.performClick()
                                }
                                true
                            }
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )
                    // Crisp corner framing hint
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(18.dp)
                            .border(1.5.dp, Color.White.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                    )
                    Text(
                        "Tap preview to focus • Tag: $activeTag",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(99.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = null, tint = Color.White, modifier = Modifier.size(36.dp))
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Camera permission needed for live scanning.", color = Color.White, style = MaterialTheme.typography.bodyMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        Button(onClick = { permissionLauncher.launch(Manifest.permission.CAMERA) }) {
                            Text("Grant Camera")
                        }
                    }
                }
            }

            // Capture Controls Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = {
                        galleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier.size(52.dp).testTag("camera_gallery_btn")
                ) {
                    Icon(Icons.Rounded.PhotoLibrary, contentDescription = "Upload from gallery")
                }
                IconButton(
                    onClick = { pdfLauncher.launch(arrayOf("application/pdf")) },
                    modifier = Modifier.size(52.dp).testTag("camera_pdf_btn")
                ) {
                    Icon(Icons.Rounded.PictureAsPdf, contentDescription = "Upload PDF")
                }
                Surface(
                    onClick = { if (hasCameraPermission) takePhoto() else permissionLauncher.launch(Manifest.permission.CAMERA) },
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primary,
                    shadowElevation = 4.dp,
                    modifier = Modifier.size(68.dp).testTag("camera_shutter_btn")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.CameraAlt, contentDescription = "Capture page", tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                }
                IconButton(
                    onClick = { showTypedSheet = true },
                    modifier = Modifier.size(52.dp).testTag("camera_type_btn")
                ) {
                    Icon(Icons.Rounded.Keyboard, contentDescription = "Type notes")
                }
                IconButton(
                    onClick = {
                        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Dictate complaint, diagnosis, drugs, and labs")
                        }
                        runCatching { voiceLauncher.launch(intent) }.onFailure { showTypedSheet = true }
                    },
                    modifier = Modifier.size(52.dp).testTag("camera_voice_btn")
                ) {
                    Icon(Icons.Rounded.Mic, contentDescription = "Voice input")
                }
            }

            // Multi-page queue thumbnails
            if (pages.isNotEmpty()) {
                Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                    Text(
                        "Captured Pages (${pages.size}) — Tap to crop, rotate, or enhance",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        items(pages, key = { it.id }) { page ->
                            Surface(
                                onClick = { editingPage = page },
                                shape = RoundedCornerShape(12.dp),
                                tonalElevation = 2.dp,
                                modifier = Modifier.width(104.dp)
                            ) {
                                Box {
                                    if (page.isPdf) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(104.dp)
                                                .background(MaterialTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Rounded.Description, contentDescription = "PDF page", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(36.dp))
                                        }
                                    } else {
                                        AsyncImage(
                                            model = File(page.uriOrPath),
                                            contentDescription = page.label,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxWidth().height(104.dp)
                                        )
                                    }
                                    Text(
                                        page.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .align(Alignment.BottomStart)
                                            .fillMaxWidth()
                                            .background(Color.Black.copy(alpha = 0.6f))
                                            .padding(horizontal = 6.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // HMO & Handwriting Profile Selectors
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ExposedDropdownMenuBox(
                    expanded = hmoExpanded,
                    onExpandedChange = { hmoExpanded = it },
                    modifier = Modifier.weight(1f)
                ) {
                    OutlinedTextField(
                        value = selectedHmo,
                        onValueChange = onHmoChange,
                        label = { Text("HMO (optional)") },
                        singleLine = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = hmoExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = hmoExpanded, onDismissRequest = { hmoExpanded = false }) {
                        hmos.forEach { hmo ->
                            DropdownMenuItem(
                                text = { Text(hmo.name) },
                                onClick = {
                                    onHmoChange(hmo.name)
                                    hmoExpanded = false
                                }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = selectedProfile,
                    onValueChange = onProfileChange,
                    label = { Text("Writing Profile") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }

            if (manualText.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clickable { showTypedSheet = true }
                ) {
                    Text(
                        "Typed/Voice Note attached: ${manualText.take(120)}",
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Interpret CTA
            Button(
                onClick = onInterpretNow,
                enabled = (pages.isNotEmpty() || manualText.isNotBlank()) && interpretationState !is InterpretationUiState.Running,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
                    .height(52.dp)
                    .testTag("camera_interpret_btn")
            ) {
                if (interpretationState is InterpretationUiState.Running) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(interpretationState.stepText, maxLines = 1, overflow = TextOverflow.Ellipsis)
                } else {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Interpret & Extract (${pages.size} page${if (pages.size == 1) "" else "s"})")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    // Error dialog
    if (interpretationState is InterpretationUiState.Error) {
        AlertDialog(
            onDismissRequest = onResetError,
            title = { Text("Interpretation Failed") },
            text = { Text(interpretationState.message) },
            confirmButton = {
                TextButton(onClick = onResetError) { Text("OK") }
            }
        )
    }

    // Page edit bottom sheet (Rotate, Crop borders, Enhance contrast, Retake/Delete)
    editingPage?.let { page ->
        ModalBottomSheet(onDismissRequest = { editingPage = null }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Edit Page: ${page.label}", style = MaterialTheme.typography.titleMedium)
                if (!page.isPdf) {
                    AsyncImage(
                        model = File(page.uriOrPath),
                        contentDescription = page.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxWidth().height(260.dp).clip(RoundedCornerShape(12.dp)).background(Color.Black)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { onRotatePage(page.id); editingPage = null }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.AutoMirrored.Rounded.RotateRight, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rotate")
                        }
                        OutlinedButton(onClick = { onCropPage(page.id); editingPage = null }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.Crop, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Crop")
                        }
                        OutlinedButton(onClick = { onEnhancePage(page.id); editingPage = null }, modifier = Modifier.weight(1f)) {
                            Icon(Icons.Rounded.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Boost")
                        }
                    }
                }
                OutlinedButton(
                    onClick = { onRemovePage(page.id); editingPage = null },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Close, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Retake / Remove Page")
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    // Typed / Voice Note Sheet
    if (showTypedSheet) {
        ModalBottomSheet(onDismissRequest = { showTypedSheet = false }) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Type or Dictate Clinical Note", style = MaterialTheme.typography.titleMedium)
                Text(
                    "Tip: Use prefixes like Enrollee Name:, Enrollee ID:, HMO:, c/o:, o/e:, Dx:, Ix:, Rx:, Consumables:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = manualText,
                    onValueChange = onManualTextChange,
                    label = { Text("Clinical Note Text") },
                    minLines = 5,
                    maxLines = 9,
                    modifier = Modifier.fillMaxWidth().testTag("typed_note_input")
                )
                Button(
                    onClick = {
                        showTypedSheet = false
                        if (manualText.isNotBlank()) onInterpretNow()
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save & Interpret")
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { cameraRef?.cameraControl?.enableTorch(false) }
        }
    }
}
