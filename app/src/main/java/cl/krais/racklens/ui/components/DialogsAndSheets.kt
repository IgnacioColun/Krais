package cl.krais.racklens.ui.components

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.view.ViewGroup
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.krais.racklens.R
import cl.krais.racklens.data.model.AppThemeMode
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.DeepLinkParser
import cl.krais.racklens.data.model.KraisSettings
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.PortStatus
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.nfc.NfcQrHelper
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.statusColor
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.Executors

@Composable
fun RacksManagerDialog(
    racks: List<RackItem>,
    activeRackId: String?,
    onDismiss: () -> Unit,
    onSelectRack: (String) -> Unit,
    onDeleteRack: (RackItem) -> Unit,
    onSaveRack: (
        editingRackId: String?,
        name: String,
        code: String,
        location: String,
        nfcTagId: String,
        description: String,
        pickedPhotoUri: Uri?,
        onDone: () -> Unit
    ) -> Unit
) {
    val kc = LocalKraisColors.current
    val context = LocalContext.current

    var editingRackId by remember { mutableStateOf<String?>(null) }
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var location by remember { mutableStateOf("") }
    var nfcTagId by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var pickedPhotoUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var photoStatus by remember { mutableStateOf("Sin foto nueva seleccionada") }

    val takePictureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { ok ->
        if (ok && pendingCameraUri != null) {
            pickedPhotoUri = pendingCameraUri
            photoStatus = "Foto capturada lista para guardar"
        }
    }

    fun launchCamera() {
        val camDir = File(context.cacheDir, "camera").apply { mkdirs() }
        val tmpFile = File(camDir, "rack_cap_${System.currentTimeMillis()}.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tmpFile)
        pendingCameraUri = uri
        takePictureLauncher.launch(uri)
    }

    val cameraPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) launchCamera() else photoStatus = "Permiso de cámara denegado"
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            pickedPhotoUri = uri
            photoStatus = "Imagen elegida de galería"
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = kc.bgSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, kc.border),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 680.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Gabinetes y Racks", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = kc.textPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    racks.forEach { rack ->
                        val isCur = rack.id == activeRackId
                        Surface(
                            color = kc.bgCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isCur) kc.accent else kc.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(width = 68.dp, height = 48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color(0xFF05080F))
                                ) {
                                    when (rack.imagePath) {
                                        "demo:mdf" -> Image(
                                            painterResource(R.drawable.demo_rack_mdf),
                                            contentDescription = rack.code,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        "demo:idf" -> Image(
                                            painterResource(R.drawable.demo_rack_idf),
                                            contentDescription = rack.code,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        else -> AsyncImage(
                                            model = File(rack.imagePath),
                                            contentDescription = rack.code,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${rack.code} · ${rack.name}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = kc.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${rack.location} · ${rack.ports.size} puertos",
                                        fontSize = 11.sp,
                                        color = kc.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                    TextButton(onClick = { onSelectRack(rack.id); onDismiss() }) {
                                        Text("Abrir", fontSize = 12.sp)
                                    }
                                    IconButton(
                                        onClick = {
                                            editingRackId = rack.id
                                            name = rack.name
                                            code = rack.code
                                            location = rack.location
                                            nfcTagId = rack.nfcTagId
                                            description = rack.description
                                            pickedPhotoUri = null
                                            photoStatus = "Conservando foto actual"
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = "Editar", modifier = Modifier.size(16.dp))
                                    }
                                    IconButton(
                                        onClick = { onDeleteRack(rack) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = kc.crimson, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = kc.border)

                    Text(
                        text = if (editingRackId == null) "Nuevo Rack / Switch desde Foto" else "Editando Rack",
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp,
                        color = kc.textPrimary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Nombre *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = code,
                            onValueChange = { code = it },
                            label = { Text("Código *") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = location,
                            onValueChange = { location = it },
                            label = { Text("Ubicación") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = nfcTagId,
                            onValueChange = { nfcTagId = it },
                            label = { Text("ID NFC") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f)
                        )
                    }

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Descripción") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Surface(
                        color = kc.bgCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, kc.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = {
                                        val granted = ContextCompat.checkSelfPermission(
                                            context, Manifest.permission.CAMERA
                                        ) == PackageManager.PERMISSION_GRANTED
                                        if (granted) launchCamera() else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Tomar Foto", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        galleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Galería", fontSize = 12.sp)
                                }
                            }
                            Text(photoStatus, fontSize = 12.sp, color = kc.textMuted)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        if (editingRackId != null) {
                            TextButton(onClick = {
                                editingRackId = null
                                name = ""; code = ""; location = ""; nfcTagId = ""; description = ""
                                pickedPhotoUri = null
                                photoStatus = "Sin foto nueva seleccionada"
                            }) { Text("Cancelar edición") }
                        }
                        Button(
                            enabled = name.isNotBlank() && code.isNotBlank(),
                            onClick = {
                                onSaveRack(editingRackId, name, code, location, nfcTagId, description, pickedPhotoUri) {
                                    editingRackId = null
                                    name = ""; code = ""; location = ""; nfcTagId = ""; description = ""
                                    pickedPhotoUri = null
                                    onDismiss()
                                }
                            }
                        ) {
                            Text(if (editingRackId == null) "Guardar Rack y Mapear" else "Guardar Cambios")
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun NfcQrDialog(
    rack: RackItem,
    portId: String?,
    pendingNfcWriteUri: String?,
    onDismiss: () -> Unit,
    onRequestWriteNfc: (String?) -> Unit,
    onScanCodeOrUri: (String) -> Unit,
    onShowToast: (String) -> Unit
) {
    val kc = LocalKraisColors.current
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val nfcSupported = remember { NfcAdapter.getDefaultAdapter(context) != null }
    val deepUri = remember(rack.id, portId) { DeepLinkParser.buildRackUri(rack.id, portId) }
    val qrBitmap = remember(deepUri) { NfcQrHelper.generateQrBitmap(deepUri, 420) }

    var activeTab by remember { mutableIntStateOf(0) }
    var manualCode by remember { mutableStateOf("") }
    var showQrScanner by remember { mutableStateOf(false) }

    if (showQrScanner) {
        CameraQrScannerDialog(
            onDismiss = { showQrScanner = false },
            onQrDetected = { raw ->
                showQrScanner = false
                onScanCodeOrUri(raw)
                onDismiss()
            }
        )
    }

    Dialog(
        onDismissRequest = {
            onRequestWriteNfc(null)
            onDismiss()
        },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = kc.bgSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, kc.border),
            modifier = Modifier.fillMaxWidth(0.93f)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Etiquetas NFC y QR", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = kc.textPrimary)
                    IconButton(onClick = { onRequestWriteNfc(null); onDismiss() }) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                TabRow(selectedTabIndex = activeTab, containerColor = kc.bgCard) {
                    Tab(selected = activeTab == 0, onClick = { activeTab = 0 }, text = { Text("Etiqueta del Rack") })
                    Tab(selected = activeTab == 1, onClick = { activeTab = 1 }, text = { Text("Escanear NFC / QR") })
                }

                if (activeTab == 0) {
                    Surface(
                        color = kc.bgCard,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, kc.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(Color.White)
                                    .padding(8.dp)
                            ) {
                                Image(
                                    bitmap = qrBitmap.asImageBitmap(),
                                    contentDescription = "QR Rack",
                                    modifier = Modifier.size(168.dp)
                                )
                            }
                            Text(
                                "${rack.code} · ${rack.name}",
                                fontWeight = FontWeight.Bold,
                                color = kc.textPrimary,
                                fontSize = 14.sp
                            )
                            Text(
                                deepUri,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                color = kc.textMuted
                            )
                        }
                    }

                    val isWriting = pendingNfcWriteUri != null
                    Button(
                        onClick = { onRequestWriteNfc(if (isWriting) null else deepUri) },
                        enabled = nfcSupported,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isWriting) kc.amber else kc.accent,
                            contentColor = Color(0xFF04131F)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Nfc, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = when {
                                !nfcSupported -> "Este teléfono no tiene chip NFC"
                                isWriting -> "Acerca el sticker NFC ahora (toca para cancelar)"
                                else -> "Grabar enlace en Etiqueta NFC"
                            },
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                val file = NfcQrHelper.buildCabinetLabelFile(context, rack, deepUri)
                                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                                val share = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(share, "Compartir o Imprimir Etiqueta Krais"))
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Etiqueta PNG", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(deepUri))
                                onShowToast("Enlace copiado")
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copiar URI", fontSize = 12.sp)
                        }
                    }
                } else {
                    Surface(
                        color = kc.bgCard,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, kc.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Nfc, contentDescription = null, tint = kc.emerald)
                                Text(
                                    if (nfcSupported) {
                                        "Lectura NFC activa: acerca el teléfono a la etiqueta del gabinete en cualquier momento."
                                    } else {
                                        "Chip NFC no detectado en este dispositivo. Usa el escáner QR o código manual."
                                    },
                                    fontSize = 12.sp,
                                    color = kc.textPrimary
                                )
                            }
                        }
                    }

                    Button(
                        onClick = { showQrScanner = true },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Escanear Código QR con Cámara", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = manualCode,
                            onValueChange = { manualCode = it },
                            label = { Text("Código NFC o Rack (ej: KRAIS-IDF-02)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        Button(onClick = {
                            onScanCodeOrUri(manualCode)
                            onDismiss()
                        }) { Text("Ir") }
                    }
                }
            }
        }
    }
}

@Composable
fun CameraQrScannerDialog(
    onDismiss: () -> Unit,
    onQrDetected: (String) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> hasCameraPerm = granted }

    DisposableEffect(Unit) {
        if (!hasCameraPerm) permLauncher.launch(Manifest.permission.CAMERA)
        onDispose {}
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = Color.Black,
            modifier = Modifier.fillMaxSize()
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (hasCameraPerm) {
                    val executor = remember { Executors.newSingleThreadExecutor() }
                    var detectedAlready by remember { mutableStateOf(false) }

                    AndroidView(
                        factory = { ctx ->
                            val previewView = PreviewView(ctx).apply {
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT
                                )
                            }
                            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
                            cameraProviderFuture.addListener({
                                val provider = cameraProviderFuture.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also { ia ->
                                        ia.setAnalyzer(executor) { imageProxy ->
                                            try {
                                                if (!detectedAlready) {
                                                    val txt = NfcQrHelper.decodeQrFromImageProxy(imageProxy)
                                                    if (!txt.isNullOrBlank()) {
                                                        detectedAlready = true
                                                        previewView.post { onQrDetected(txt) }
                                                    }
                                                }
                                            } finally {
                                                imageProxy.close()
                                            }
                                        }
                                    }
                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_BACK_CAMERA,
                                    preview,
                                    analysis
                                )
                            }, ContextCompat.getMainExecutor(ctx))
                            previewView
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    DisposableEffect(Unit) {
                        onDispose { executor.shutdown() }
                    }

                    Box(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .size(240.dp)
                            .border(3.dp, Color(0xFF38BDF8), RoundedCornerShape(18.dp))
                    )
                } else {
                    Text(
                        "Se requiere permiso de cámara para escanear códigos QR.",
                        color = Color.White,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp)
                    )
                }

                Button(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp)
                ) {
                    Text("Cancelar Escaneo")
                }
            }
        }
    }
}

@Composable
fun GlobalSearchDialog(
    racks: List<RackItem>,
    onDismiss: () -> Unit,
    onSelectHit: (rackId: String, portId: String) -> Unit
) {
    val kc = LocalKraisColors.current
    var query by remember { mutableStateOf("") }

    val hits: List<Pair<RackItem, PortItem>> = remember(query, racks) {
        val q = query.trim().lowercase()
        val out = mutableListOf<Pair<RackItem, PortItem>>()
        for (r in racks) {
            for (p in r.ports) {
                val hay = "${r.code} ${r.name} ${p.label} ${p.deviceGroup} ${p.ip} ${p.vlan} ${p.vlanName} ${p.device} ${p.office} ${p.cable} ${p.notes}".lowercase()
                if (q.isEmpty() || hay.contains(q)) {
                    out += r to p
                    if (out.size >= 60) return@remember out
                }
            }
        }
        out
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = kc.bgSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, kc.border),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 620.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Buscador Global", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = kc.textPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("IP, VLAN, oficina, equipo, cable o puerto…") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(hits, key = { "${it.first.id}:${it.second.id}" }) { (rack, port) ->
                        Surface(
                            color = kc.bgCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, kc.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectHit(rack.id, port.id)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${port.label} · ${port.device.ifBlank { "Sin equipo" }}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = kc.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${rack.code} · ${port.office.ifBlank { "Sin oficina" }} · ${port.ip.ifBlank { "Sin IP" }} · VLAN ${port.vlan}",
                                        fontSize = 11.sp,
                                        color = kc.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                val stColor = statusColor(port.status)
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(stColor.copy(alpha = 0.16f))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(
                                        PortStatus.fromKey(port.status).labelEs,
                                        color = stColor,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsBackupDialog(
    settings: KraisSettings,
    onDismiss: () -> Unit,
    onChangeTheme: (AppThemeMode) -> Unit,
    onChangeColorBy: (ColorByMode) -> Unit,
    onToggleLabels: () -> Unit,
    onSavePingConfig: (count: Int, timeoutMs: Int, allowDemoPing: Boolean) -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onResetDemo: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val kc = LocalKraisColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pingCount by remember(settings.pingCount) { mutableIntStateOf(settings.pingCount) }
    var timeoutMs by remember(settings.pingTimeoutMs) { mutableIntStateOf(settings.pingTimeoutMs) }
    var allowDemo by remember(settings.allowDemoPingOnDemoRacks) { mutableStateOf(settings.allowDemoPingOnDemoRacks) }
    var confirmReset by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val json = onExportBackupJson()
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(json.toByteArray(Charsets.UTF_8))
                    }
                    onShowToast("Respaldo completo exportado")
                } catch (e: Exception) {
                    onShowToast("Error al exportar: ${e.message}")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) {
                        onImportBackupJson(raw)
                        onDismiss()
                    }
                } catch (e: Exception) {
                    onShowToast("Error al leer archivo: ${e.message}")
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("¿Restaurar racks demo?") },
            text = { Text("Se reemplazarán los racks locales actuales por los 2 gabinetes demo originales.") },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancelar") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = kc.crimson),
                    onClick = {
                        confirmReset = false
                        onResetDemo()
                        onDismiss()
                    }
                ) { Text("Restaurar") }
            }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = kc.bgSurface,
            shape = RoundedCornerShape(18.dp),
            border = BorderStroke(1.dp, kc.border),
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 660.dp)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Ajustes y Respaldo Local", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = kc.textPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                // Visual settings
                Surface(color = kc.bgCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, kc.border)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Apariencia y Visor", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.themeMode == AppThemeMode.DARK_NOC,
                                onClick = { onChangeTheme(AppThemeMode.DARK_NOC) },
                                leadingIcon = { Icon(Icons.Default.DarkMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Oscuro NOC") }
                            )
                            FilterChip(
                                selected = settings.themeMode == AppThemeMode.DAYLIGHT,
                                onClick = { onChangeTheme(AppThemeMode.DAYLIGHT) },
                                leadingIcon = { Icon(Icons.Default.LightMode, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                label = { Text("Alto Contraste Día") }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.colorByMode == ColorByMode.STATUS,
                                onClick = { if (settings.colorByMode != ColorByMode.STATUS) onChangeColorBy(ColorByMode.STATUS) },
                                label = { Text("Color por Estado") }
                            )
                            FilterChip(
                                selected = settings.colorByMode == ColorByMode.VLAN,
                                onClick = { if (settings.colorByMode != ColorByMode.VLAN) onChangeColorBy(ColorByMode.VLAN) },
                                label = { Text("Color por VLAN") }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mostrar etiquetas sobre puertos", fontSize = 13.sp, color = kc.textPrimary)
                            Switch(checked = settings.showPortLabels, onCheckedChange = { onToggleLabels() })
                        }
                    }
                }

                // Ping settings
                Surface(color = kc.bgCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, kc.border)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Configuración Ping ICMP", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
                        Text("Paquetes por ráfaga", fontSize = 12.sp, color = kc.textMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(2, 4, 6, 8).forEach { cnt ->
                                FilterChip(
                                    selected = pingCount == cnt,
                                    onClick = { pingCount = cnt; onSavePingConfig(cnt, timeoutMs, allowDemo) },
                                    label = { Text("$cnt paq.") }
                                )
                            }
                        }
                        Text("Timeout de espera", fontSize = 12.sp, color = kc.textMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1000, 1500, 2500).forEach { ms ->
                                FilterChip(
                                    selected = timeoutMs == ms,
                                    onClick = { timeoutMs = ms; onSavePingConfig(pingCount, ms, allowDemo) },
                                    label = { Text("${ms}ms") }
                                )
                            }
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "Simular respuesta si rack demo no está en tu LAN",
                                fontSize = 12.sp,
                                color = kc.textPrimary,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(
                                checked = allowDemo,
                                onCheckedChange = { allowDemo = it; onSavePingConfig(pingCount, timeoutMs, it) }
                            )
                        }
                    }
                }

                // Backup & Restore
                Surface(color = kc.bgCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, kc.border)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Respaldo Portátil (Incluye Fotos)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
                        Text(
                            "Todos tus racks, puertos, fotos y ajustes se almacenan en la base de datos SQLite local del teléfono. Exporta un archivo .krais.json para respaldar o compartir.",
                            fontSize = 12.sp,
                            color = kc.textMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { exportLauncher.launch("krais-respaldo-${System.currentTimeMillis() / 1000}.krais.json") },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Exportar", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Importar", fontSize = 12.sp)
                            }
                        }
                        TextButton(
                            onClick = { confirmReset = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Restaurar racks demo originales", color = kc.crimson, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
