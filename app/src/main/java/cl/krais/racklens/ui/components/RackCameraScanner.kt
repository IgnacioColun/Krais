package cl.krais.racklens.ui.components

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.net.Uri
import android.view.ViewGroup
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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FlashOff
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.krais.racklens.ui.theme.LocalKraisColors
import java.io.File
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

@Composable
fun RackCameraScannerDialog(
    onDismiss: () -> Unit,
    onCapturedUri: (Uri) -> Unit
) {
    val kc = LocalKraisColors.current
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var hasPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var torchOn by remember { mutableStateOf(false) }
    var capturing by remember { mutableStateOf(false) }
    var tiltDeg by remember { mutableFloatStateOf(0f) }
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasPerm = granted }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onCapturedUri(uri)
        }
    }

    LaunchedEffect(Unit) {
        if (!hasPerm) {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    // Accelerometer horizon level assist
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val ax = event.values[0]
                val ay = event.values[1]
                val rawAngle = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
                // Smooth low-pass filter
                tiltDeg = tiltDeg * 0.78f + rawAngle * 0.22f
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        if (accel != null) {
            sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
        }
        onDispose {
            sm?.unregisterListener(listener)
        }
    }

    LaunchedEffect(torchOn, boundCamera) {
        boundCamera?.cameraControl?.enableTorch(torchOn)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF04070D))
        ) {
            if (hasPerm) {
                AndroidView(
                    factory = { ctx ->
                        val previewView = PreviewView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            scaleType = PreviewView.ScaleType.FILL_CENTER
                        }
                        val future = ProcessCameraProvider.getInstance(ctx)
                        future.addListener({
                            try {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val cap = ImageCapture.Builder()
                                    .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                                    .build()
                                imageCapture = cap
                                provider.unbindAll()
                                boundCamera = provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    cap
                                )
                            } catch (e: Exception) {
                                errorMsg = "Cámara no disponible: ${e.message}"
                            }
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    },
                    modifier = Modifier.fillMaxSize()
                )

                // Translucent Rack Guide Frame + Horizon Level Overlay
                val isLevel = abs(tiltDeg) <= 3.2f
                val guideColor = if (isLevel) Color(0xFF10B981) else Color(0xFF38BDF8)

                Canvas(modifier = Modifier.fillMaxSize()) {
                    val left = size.width * 0.08f
                    val right = size.width * 0.92f
                    val top = size.height * 0.16f
                    val bottom = size.height * 0.78f
                    val corner = 44f

                    // Subtle dark outer mask
                    val mask = Color.Black.copy(alpha = 0.34f)
                    drawRect(mask, Offset(0f, 0f), androidx.compose.ui.geometry.Size(size.width, top))
                    drawRect(mask, Offset(0f, bottom), androidx.compose.ui.geometry.Size(size.width, size.height - bottom))

                    // Rack guide brackets (4 corners)
                    val stroke = 5f
                    // Top-Left
                    drawLine(guideColor, Offset(left, top), Offset(left + corner, top), stroke)
                    drawLine(guideColor, Offset(left, top), Offset(left, top + corner), stroke)
                    // Top-Right
                    drawLine(guideColor, Offset(right - corner, top), Offset(right, top), stroke)
                    drawLine(guideColor, Offset(right, top), Offset(right, top + corner), stroke)
                    // Bottom-Left
                    drawLine(guideColor, Offset(left, bottom - corner), Offset(left, bottom), stroke)
                    drawLine(guideColor, Offset(left, bottom), Offset(left + corner, bottom), stroke)
                    // Bottom-Right
                    drawLine(guideColor, Offset(right - corner, bottom), Offset(right, bottom), stroke)
                    drawLine(guideColor, Offset(right, bottom - corner), Offset(right, bottom), stroke)

                    // Subtle dashed horizontal U guide lines
                    val dash = PathEffect.dashPathEffect(floatArrayOf(12f, 12f))
                    for (step in 1..4) {
                        val y = top + (bottom - top) * (step / 5f)
                        drawLine(
                            color = Color.White.copy(alpha = 0.18f),
                            start = Offset(left + 12f, y),
                            end = Offset(right - 12f, y),
                            strokeWidth = 1.5f,
                            pathEffect = dash
                        )
                    }

                    // Center horizon level line
                    val cx = size.width / 2f
                    val cy = (top + bottom) / 2f
                    val halfLen = 52f
                    val rad = Math.toRadians((-tiltDeg).coerceIn(-25f, 25f).toDouble())
                    val dx = (kotlin.math.cos(rad) * halfLen).toFloat()
                    val dy = (kotlin.math.sin(rad) * halfLen).toFloat()
                    drawLine(
                        color = guideColor.copy(alpha = 0.9f),
                        start = Offset(cx - dx, cy - dy),
                        end = Offset(cx + dx, cy + dy),
                        strokeWidth = 3.5f
                    )
                    drawCircle(color = guideColor, radius = 6f, center = Offset(cx, cy))
                }

                // Top Header Controls
                Column(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = Color(0xCC0B111D),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
                        ) {
                            IconButton(onClick = onDismiss) {
                                Icon(Icons.Default.Close, contentDescription = "Cerrar", tint = Color.White)
                            }
                        }

                        Surface(
                            color = Color(0xCC0B111D),
                            shape = RoundedCornerShape(999.dp),
                            border = BorderStroke(1.dp, guideColor.copy(alpha = 0.6f))
                        ) {
                            Text(
                                text = if (isLevel) "NIVELADO · LISTO PARA ESCANEAR" else "INCLINACIÓN ${tiltDeg.roundToInt()}° (AUTO-CORRIGE)",
                                color = guideColor,
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
                            )
                        }

                        Surface(
                            color = if (torchOn) kc.amber.copy(alpha = 0.25f) else Color(0xCC0B111D),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, if (torchOn) kc.amber else Color.White.copy(alpha = 0.18f))
                        ) {
                            IconButton(onClick = { torchOn = !torchOn }) {
                                Icon(
                                    if (torchOn) Icons.Default.FlashOn else Icons.Default.FlashOff,
                                    contentDescription = "Linterna",
                                    tint = if (torchOn) kc.amber else Color.White
                                )
                            }
                        }
                    }

                    Surface(
                        color = Color(0xB8090F1A),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    ) {
                        Text(
                            text = "Encuadra el rack completo · Krais detecta switches, patch panels, firewall y genera el plano limpio",
                            color = Color(0xFFE2E8F0),
                            fontSize = 11.sp,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }

                // Bottom Capture Bar
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 24.dp, vertical = 24.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color(0xCC0E1523),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.clickable {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Galería", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    // Shutter Button
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                            .border(3.dp, Color.White, CircleShape)
                            .clickable(enabled = !capturing) {
                                val cap = imageCapture ?: return@clickable
                                capturing = true
                                val dir = File(context.cacheDir, "camera").apply { mkdirs() }
                                val outFile = File(dir, "rack_scan_${System.currentTimeMillis()}.jpg")
                                val opts = ImageCapture.OutputFileOptions.Builder(outFile).build()
                                cap.takePicture(
                                    opts,
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageSavedCallback {
                                        override fun onImageSaved(outputFileResults: ImageCapture.OutputFileResults) {
                                            capturing = false
                                            onCapturedUri(Uri.fromFile(outFile))
                                        }

                                        override fun onError(exception: ImageCaptureException) {
                                            capturing = false
                                            errorMsg = "Error al capturar: ${exception.message}"
                                        }
                                    }
                                )
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        if (capturing) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color.White)
                            )
                        }
                    }

                    // Spacer for symmetry or quick tip
                    Spacer(Modifier.width(86.dp))
                }

                if (errorMsg != null) {
                    Surface(
                        color = kc.crimson.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(24.dp)
                    ) {
                        Text(errorMsg!!, color = Color.White, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            } else {
                // Permission Prompt UI
                Column(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = null, tint = kc.accent, modifier = Modifier.size(52.dp))
                    Text(
                        "Permiso de Cámara",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        "Krais necesita acceso a la cámara para fotografiar tu rack y generar automáticamente su plano ordenado.",
                        color = Color(0xFFCBD5E1),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { permLauncher.launch(Manifest.permission.CAMERA) },
                            colors = ButtonDefaults.buttonColors(containerColor = kc.accent, contentColor = Color(0xFF04131F))
                        ) {
                            Text("Permitir Cámara", fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            }
                        ) {
                            Text("Usar Galería")
                        }
                    }
                    Button(onClick = onDismiss) {
                        Text("Cancelar")
                    }
                }
            }
        }
    }
}
