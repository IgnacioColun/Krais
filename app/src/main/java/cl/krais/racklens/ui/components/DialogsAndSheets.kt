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
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import cl.krais.racklens.data.model.AppThemeMode
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.DeepLinkParser
import cl.krais.racklens.data.model.KraisSettings
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.PortStatus
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.data.model.RackUnitType
import cl.krais.racklens.nfc.NfcQrHelper
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.areaColor
import cl.krais.racklens.ui.theme.statusColor
import cl.krais.racklens.ui.theme.unitAccentColor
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
    onEditRackStructure: (RackItem) -> Unit,
    onStartCameraScan: () -> Unit,
    onPickGalleryPhoto: (Uri) -> Unit,
    onStartManualBuilder: () -> Unit
) {
    val kc = LocalKraisColors.current
    val galleryLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onDismiss()
            onPickGalleryPhoto(uri)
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Mis Racks y Gabinetes", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = kc.textPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                // Create New Rack Smart Actions
                Surface(
                    color = kc.accent.copy(alpha = 0.08f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "Agregar Nuevo Rack",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 13.sp,
                            color = kc.accent
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    onDismiss()
                                    onStartCameraScan()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = kc.accent,
                                    contentColor = Color(0xFF04131F)
                                ),
                                modifier = Modifier.weight(1.1f)
                            ) {
                                Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Escanear Foto", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    galleryLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(0.9f)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Galería", fontSize = 12.sp)
                            }
                        }
                        OutlinedButton(
                            onClick = {
                                onDismiss()
                                onStartManualBuilder()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Armar Diseño Manualmente", fontSize = 12.sp)
                        }
                    }
                }

                HorizontalDivider(color = kc.border)

                if (racks.isEmpty()) {
                    Text(
                        "Aún no tienes racks guardados. Escanea una foto o arma uno manualmente arriba.",
                        fontSize = 12.sp,
                        color = kc.textMuted,
                        modifier = Modifier.padding(vertical = 12.dp)
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        racks.forEach { rack ->
                            val isCur = rack.id == activeRackId
                            val hasFw = rack.units.any { it.unitType == RackUnitType.FIREWALL }
                            val assignedCnt = rack.ports.count { it.office.isNotBlank() || it.ip.isNotBlank() }

                            Surface(
                                color = kc.bgCard,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, if (isCur) kc.accent else kc.border),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelectRack(rack.id)
                                        onDismiss()
                                    }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    // Mini Schematic Strip Icon
                                    Column(
                                        modifier = Modifier
                                            .size(width = 50.dp, height = 50.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(Color(0xFF060A12))
                                            .border(1.dp, Color(0xFF243248), RoundedCornerShape(8.dp))
                                            .padding(4.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        rack.units.take(5).forEach { u ->
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .weight(1f)
                                                    .clip(RoundedCornerShape(2.dp))
                                                    .background(unitAccentColor(u.unitType).copy(alpha = 0.72f))
                                            )
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                            Text(
                                                "${rack.code} · ${rack.name}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = kc.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f, fill = false)
                                            )
                                            if (hasFw) {
                                                Icon(Icons.Default.Security, contentDescription = "Firewall", tint = kc.amber, modifier = Modifier.size(13.dp))
                                            }
                                        }
                                        Text(
                                            "${rack.location} · ${rack.units.size} equipos · $assignedCnt/${rack.ports.size} pts",
                                            fontSize = 11.sp,
                                            color = kc.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        onClick = {
                                            onDismiss()
                                            onEditRackStructure(rack)
                                        },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(Icons.Default.Build, contentDescription = "Editar equipos", modifier = Modifier.size(16.dp))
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
                }
            }
        }
    }
}

@Composable
fun ReferencePhotoDialog(
    rack: RackItem,
    onDismiss: () -> Unit
) {
    val kc = LocalKraisColors.current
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
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Foto Original de Referencia", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = kc.textPrimary)
                        Text("${rack.code} · ${rack.blueprintSource}", fontSize = 11.sp, color = kc.textMuted)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 240.dp, max = 520.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black),
                    contentAlignment = Alignment.Center
                ) {
                    AsyncImage(
                        model = File(rack.imagePath),
                        contentDescription = rack.name,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
    }
}

@Composable
fun PointsDirectoryDialog(
    rack: RackItem,
    onDismiss: () -> Unit,
    onSelectPort: (PortItem) -> Unit
) {
    val kc = LocalKraisColors.current
    var query by remember { mutableStateOf("") }
    var filterMode by remember { mutableIntStateOf(0) } // 0 = Todos, 1 = Asignados, 2 = Libres

    val filteredPorts = remember(rack.ports, query, filterMode) {
        val q = query.trim().lowercase()
        rack.ports.filter { p ->
            val isAssigned = p.office.isNotBlank() || p.ip.isNotBlank() || p.device.isNotBlank() || p.status != PortStatus.RESERVED.key
            val modeOk = when (filterMode) {
                1 -> isAssigned
                2 -> !isAssigned
                else -> true
            }
            val qOk = if (q.isEmpty()) true else {
                "${p.deviceGroup} ${p.label} ${p.office} ${p.wallOutlet} ${p.device} ${p.ip} ${p.vlan} ${p.cable} ${p.notes}"
                    .lowercase().contains(q)
            }
            modeOk && qOk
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
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Tabla de Puntos · ${rack.code}", fontWeight = FontWeight.Bold, fontSize = 17.sp, color = kc.textPrimary)
                        val assignedCnt = rack.ports.count { it.office.isNotBlank() || it.ip.isNotBlank() }
                        Text("$assignedCnt asignados de ${rack.ports.size} puntos", fontSize = 11.sp, color = kc.textMuted)
                    }
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Filtrar: Farmacia, 192.168, P01, Firewall...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.horizontalScroll(rememberScrollState())) {
                    FilterChip(selected = filterMode == 0, onClick = { filterMode = 0 }, label = { Text("Todos (${rack.ports.size})", fontSize = 11.sp) })
                    val assignedCnt = rack.ports.count { it.office.isNotBlank() || it.ip.isNotBlank() || it.status != PortStatus.RESERVED.key }
                    FilterChip(selected = filterMode == 1, onClick = { filterMode = 1 }, label = { Text("Asignados ($assignedCnt)", fontSize = 11.sp) })
                    FilterChip(selected = filterMode == 2, onClick = { filterMode = 2 }, label = { Text("Libres (${rack.ports.size - assignedCnt})", fontSize = 11.sp) })
                }

                LazyColumn(
                    modifier = Modifier.weight(1f, fill = false),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(filteredPorts, key = { it.id }) { port ->
                        val stColor = statusColor(port.status)
                        val areaCol = areaColor(port.office)
                        Surface(
                            color = kc.bgCard,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, kc.border),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelectPort(port)
                                    onDismiss()
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(7.dp))
                                        .background(kc.accent.copy(alpha = 0.14f))
                                        .padding(horizontal = 8.dp, vertical = 5.dp)
                                ) {
                                    Text(
                                        port.label,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 12.sp,
                                        color = kc.accent
                                    )
                                }

                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text(
                                            text = port.office.ifBlank { port.device.ifBlank { "Disponible / Sin asignar" } },
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = if (port.office.isNotBlank()) areaCol else kc.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f, fill = false)
                                        )
                                        if (port.wallOutlet.isNotBlank()) {
                                            Text(
                                                "· ${port.wallOutlet}",
                                                fontSize = 11.sp,
                                                color = kc.textMuted,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    Text(
                                        text = buildString {
                                            append(port.deviceGroup)
                                            if (port.device.isNotBlank() && port.office.isNotBlank()) append(" · ${port.device}")
                                            if (port.ip.isNotBlank()) append(" · ${port.ip}")
                                            if (port.vlan.isNotBlank() && port.vlan != "0") append(" · VLAN ${port.vlan}")
                                        },
                                        fontSize = 11.sp,
                                        color = kc.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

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
                            label = { Text("Código NFC o Rack") },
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
                val hay = "${r.code} ${r.name} ${p.label} ${p.deviceGroup} ${p.ip} ${p.vlan} ${p.vlanName} ${p.device} ${p.office} ${p.wallOutlet} ${p.cable} ${p.notes}".lowercase()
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
                    placeholder = { Text("Farmacia, IP, VLAN, roseta, equipo o puerto…") },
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
                                        "${port.label} · ${port.office.ifBlank { port.device.ifBlank { "Sin asignar" } }}",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = kc.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        "${rack.code} · ${port.deviceGroup} · ${port.ip.ifBlank { "Sin IP" }} · VLAN ${port.vlan}",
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
    onTogglePatchCables: () -> Unit,
    onSaveGeminiKey: (String) -> Unit,
    onSavePingConfig: (count: Int, timeoutMs: Int) -> Unit,
    onExportBackupJson: suspend () -> String,
    onImportBackupJson: (String) -> Unit,
    onClearAllRacks: () -> Unit,
    onShowToast: (String) -> Unit
) {
    val kc = LocalKraisColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pingCount by remember(settings.pingCount) { mutableIntStateOf(settings.pingCount) }
    var timeoutMs by remember(settings.pingTimeoutMs) { mutableIntStateOf(settings.pingTimeoutMs) }
    var geminiKey by remember(settings.geminiApiKey) { mutableStateOf(settings.geminiApiKey) }
    var showKeyText by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }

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

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("¿Eliminar todos los racks?") },
            text = { Text("Se borrarán todos los racks y puntos guardados en este teléfono. Puedes exportar un respaldo antes si lo necesitas.") },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("Cancelar") } },
            confirmButton = {
                Button(
                    colors = ButtonDefaults.buttonColors(containerColor = kc.crimson),
                    onClick = {
                        confirmClear = false
                        onClearAllRacks()
                        onDismiss()
                    }
                ) { Text("Borrar Todo") }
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
                .heightIn(max = 700.dp)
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
                    Text("Ajustes e IA Visión", fontWeight = FontWeight.Bold, fontSize = 18.sp, color = kc.textPrimary)
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Cerrar") }
                }

                // Gemini AI Vision Settings
                Surface(
                    color = kc.accent.copy(alpha = 0.07f),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.35f))
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = kc.accent, modifier = Modifier.size(18.dp))
                                Text("IA Visión de Racks (Gemini)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
                            }
                            Text(
                                text = if (settings.geminiApiKey.isNotBlank()) "ACTIVA" else "OFFLINE",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (settings.geminiApiKey.isNotBlank()) kc.emerald else kc.textMuted
                            )
                        }
                        Text(
                            "Opcional: ingresa tu API Key de Google AI Studio (Gemini) para que Krais reconozca modelos exactos de Firewalls, Switches, Patch Panels y cables incluso con fotos difíciles. Sin API Key usa el motor local offline.",
                            fontSize = 11.sp,
                            color = kc.textMuted
                        )
                        OutlinedTextField(
                            value = geminiKey,
                            onValueChange = { geminiKey = it },
                            label = { Text("Gemini API Key") },
                            singleLine = true,
                            visualTransformation = if (showKeyText) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { showKeyText = !showKeyText }) {
                                    Icon(
                                        if (showKeyText) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = "Mostrar/Ocultar"
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                            Button(onClick = { onSaveGeminiKey(geminiKey) }) {
                                Text("Guardar API Key", fontSize = 12.sp)
                            }
                        }
                    }
                }

                // Visual settings
                Surface(color = kc.bgCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, kc.border)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Apariencia y Plano", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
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
                                label = { Text("Día Claro") }
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(
                                selected = settings.colorByMode == ColorByMode.STATUS,
                                onClick = { onChangeColorBy(ColorByMode.STATUS) },
                                label = { Text("Color: Estado") }
                            )
                            FilterChip(
                                selected = settings.colorByMode == ColorByMode.VLAN,
                                onClick = { onChangeColorBy(ColorByMode.VLAN) },
                                label = { Text("Color: VLAN") }
                            )
                            FilterChip(
                                selected = settings.colorByMode == ColorByMode.AREA,
                                onClick = { onChangeColorBy(ColorByMode.AREA) },
                                label = { Text("Color: Área") }
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mostrar etiquetas en puertos", fontSize = 13.sp, color = kc.textPrimary)
                            Switch(checked = settings.showPortLabels, onCheckedChange = { onToggleLabels() })
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Mostrar cables virtuales vinculados", fontSize = 13.sp, color = kc.textPrimary)
                            Switch(checked = settings.showPatchCables, onCheckedChange = { onTogglePatchCables() })
                        }
                    }
                }

                // Ping settings
                Surface(color = kc.bgCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, kc.border)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Configuración Ping ICMP", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(2, 4, 6, 8).forEach { cnt ->
                                FilterChip(
                                    selected = pingCount == cnt,
                                    onClick = { pingCount = cnt; onSavePingConfig(cnt, timeoutMs) },
                                    label = { Text("$cnt paq.") }
                                )
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(1000, 1500, 2500).forEach { ms ->
                                FilterChip(
                                    selected = timeoutMs == ms,
                                    onClick = { timeoutMs = ms; onSavePingConfig(pingCount, ms) },
                                    label = { Text("${ms}ms") }
                                )
                            }
                        }
                    }
                }

                // Backup & Restore
                Surface(color = kc.bgCard, shape = RoundedCornerShape(12.dp), border = BorderStroke(1.dp, kc.border)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Respaldo Portátil (.krais.json)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = kc.textPrimary)
                        Text(
                            "Exporta o importa tus racks, equipos, puntos asignados y fotos de referencia entre dispositivos.",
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
                            onClick = { confirmClear = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Eliminar todos los racks locales", color = kc.crimson, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
