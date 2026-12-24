package cl.krais.racklens.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.krais.racklens.R
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.ui.PortFilter
import cl.krais.racklens.ui.RackLensViewModel
import cl.krais.racklens.ui.components.GlobalSearchDialog
import cl.krais.racklens.ui.components.NfcQrDialog
import cl.krais.racklens.ui.components.PointsDirectoryDialog
import cl.krais.racklens.ui.components.PortInspectorSheet
import cl.krais.racklens.ui.components.RackBlueprintReviewDialog
import cl.krais.racklens.ui.components.RackCameraScannerDialog
import cl.krais.racklens.ui.components.RacksManagerDialog
import cl.krais.racklens.ui.components.ReferencePhotoDialog
import cl.krais.racklens.ui.components.SchematicRackCanvas
import cl.krais.racklens.ui.components.SettingsBackupDialog
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.statusColor
import kotlinx.coroutines.launch

@Composable
fun RackLensScreen(viewModel: RackLensViewModel) {
    val kc = LocalKraisColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showRacksDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showNfcDialog by remember { mutableStateOf(false) }
    var nfcTargetPortId by remember { mutableStateOf<String?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showCameraScanner by remember { mutableStateOf(false) }
    var showPointsDirectory by remember { mutableStateOf(false) }
    var showReferencePhoto by remember { mutableStateOf(false) }

    val galleryPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) viewModel.analyzePhotoUri(uri)
    }

    val backupImporter = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                try {
                    val raw = context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    if (!raw.isNullOrBlank()) viewModel.importBackupJson(raw)
                } catch (e: Exception) {
                    viewModel.showToast("Error al leer respaldo: ${e.message}")
                }
            }
        }
    }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    Scaffold(
        containerColor = kc.bgApp,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            Surface(
                color = kc.bgSurface,
                border = BorderStroke(1.dp, kc.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(R.mipmap.ic_launcher),
                            contentDescription = "Krais",
                            modifier = Modifier
                                .size(32.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Surface(
                            color = kc.bgElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, kc.border),
                            modifier = Modifier
                                .widthIn(max = 175.dp)
                                .clickable { showRacksDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = state.activeRack?.code ?: "Sin Racks",
                                        color = kc.textPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = state.activeRack?.let { "${it.ports.size} puntos" } ?: "Toca para crear",
                                        color = kc.textMuted,
                                        fontSize = 9.sp,
                                        maxLines = 1
                                    )
                                }
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = kc.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Surface(
                            color = kc.accent.copy(alpha = 0.16f),
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { showCameraScanner = true }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.AddAPhoto, contentDescription = "Escanear Rack", tint = kc.accent, modifier = Modifier.size(18.dp))
                            }
                        }
                        if (state.activeRack != null) {
                            CompactTopIconBtn(Icons.Default.Search, "Buscar") { showSearchDialog = true }
                            CompactTopIconBtn(Icons.Default.QrCode2, "NFC y QR") {
                                nfcTargetPortId = null
                                showNfcDialog = true
                            }
                        }
                        CompactTopIconBtn(Icons.Default.Settings, "Ajustes") { showSettingsDialog = true }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            val activeRack = state.activeRack
            if (activeRack == null) {
                // Clean Empty State (Zero demo racks!)
                EmptyRackOnboarding(
                    hasGeminiAi = state.settings.geminiApiKey.isNotBlank(),
                    onScanCamera = { showCameraScanner = true },
                    onPickGallery = {
                        galleryPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onBuildManual = { viewModel.openManualRackBuilder() },
                    onImportBackup = { backupImporter.launch(arrayOf("application/json", "*/*")) },
                    onOpenSettings = { showSettingsDialog = true }
                )
            } else {
                // Compact Filter & View HUD
                Surface(
                    color = kc.bgSurface.copy(alpha = 0.95f),
                    border = BorderStroke(0.5.dp, kc.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val counts = remember(activeRack.ports) {
                                mapOf(
                                    PortFilter.ALL to activeRack.ports.size,
                                    PortFilter.ACTIVE to activeRack.ports.count { it.status == "active" },
                                    PortFilter.DOWN to activeRack.ports.count { it.status == "down" },
                                    PortFilter.TRUNK to activeRack.ports.count { it.status == "trunk" },
                                    PortFilter.RESERVED to activeRack.ports.count { it.status == "reserved" }
                                )
                            }
                            PortFilter.entries.forEach { pf ->
                                val selected = state.activeFilter == pf
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(if (selected) kc.accent.copy(alpha = 0.2f) else kc.bgCard)
                                        .border(1.dp, if (selected) kc.accent else kc.border, RoundedCornerShape(999.dp))
                                        .clickable { viewModel.setFilter(pf) }
                                        .padding(horizontal = 9.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (pf.key != null) {
                                        Box(
                                            modifier = Modifier
                                                .size(7.dp)
                                                .clip(CircleShape)
                                                .background(statusColor(pf.key))
                                        )
                                    }
                                    Text(
                                        text = "${pf.labelEs} ${counts[pf] ?: 0}",
                                        color = if (selected) kc.textPrimary else kc.textMuted,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val colorModeLabel = when (state.settings.colorByMode) {
                                ColorByMode.STATUS -> "Estado"
                                ColorByMode.VLAN -> "VLAN"
                                ColorByMode.AREA -> "Área"
                            }
                            MiniHudPill(
                                label = "Color: $colorModeLabel",
                                active = state.settings.colorByMode != ColorByMode.STATUS,
                                onClick = { viewModel.cycleColorBy() }
                            )
                            MiniHudPill(
                                label = "Cables",
                                active = state.settings.showPatchCables,
                                onClick = { viewModel.toggleShowPatchCables() }
                            )
                            MiniHudPill(
                                label = "Etiquetas",
                                active = state.settings.showPortLabels,
                                onClick = { viewModel.toggleShowLabels() }
                            )
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(kc.emerald.copy(alpha = 0.16f))
                                    .border(1.dp, kc.emerald.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .clickable { showPointsDirectory = true }
                                    .padding(horizontal = 9.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.FormatListBulleted, contentDescription = null, tint = kc.emerald, modifier = Modifier.size(12.dp))
                                Text("Tabla de Puntos", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = kc.emerald)
                            }
                        }
                    }
                }

                // Generated CAD/Vector Schematic Rack Canvas
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    SchematicRackCanvas(
                        rack = activeRack,
                        selectedPortId = state.selectedPortId,
                        activeFilter = state.activeFilter,
                        colorBy = state.settings.colorByMode,
                        showLabels = state.settings.showPortLabels,
                        showPatchCables = state.settings.showPatchCables,
                        focusCounter = state.focusCounter,
                        onSelectPort = { port ->
                            viewModel.selectPort(port.id, openSheet = true, zoomToPort = true)
                        },
                        onOpenEditRackStructure = { viewModel.openEditRackStructure(activeRack) },
                        onOpenReferencePhoto = { showReferencePhoto = true }
                    )
                }

                // Bottom Sheet for Inspecting & Fast-Assigning Network Points
                val selPort = state.selectedPort
                if (state.openInspectorSheet && selPort != null) {
                    PortInspectorSheet(
                        rack = activeRack,
                        port = selPort,
                        pingRunning = state.pingRunning,
                        pingContinuous = state.pingContinuous,
                        pingResult = state.pingResult,
                        pingHistory = state.pingHistory,
                        tcpRunning = state.tcpRunning,
                        tcpResults = state.tcpResults,
                        onDismiss = { viewModel.closeInspectorSheet() },
                        onPrevPort = { viewModel.stepPort(-1) },
                        onNextPort = { viewModel.stepPort(1) },
                        onSavePort = { updated, syncLinked, advanceNext ->
                            viewModel.savePort(updated, syncLinked, advanceNext)
                        },
                        onOpenPortQr = {
                            nfcTargetPortId = selPort.id
                            showNfcDialog = true
                        },
                        onJumpLinkedPort = { linkedId ->
                            viewModel.selectPort(linkedId, openSheet = true, zoomToPort = true)
                        },
                        onRunPing = { host -> viewModel.runPingBurst(host) },
                        onToggleContinuous = { host -> viewModel.toggleContinuousPing(host) },
                        onRunTcp = { host -> viewModel.runTcpProbe(host) },
                        onCopyToast = { msg -> viewModel.showToast(msg) }
                    )
                }
            }
        }
    }

    // Guided CameraX Rack Scanner
    if (showCameraScanner) {
        RackCameraScannerDialog(
            onDismiss = { showCameraScanner = false },
            onCapturedUri = { uri ->
                showCameraScanner = false
                viewModel.analyzePhotoUri(uri)
            }
        )
    }

    // Analyzing Photo Overlay
    if (state.isAnalyzingPhoto) {
        Dialog(
            onDismissRequest = {},
            properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false)
        ) {
            Surface(
                color = kc.bgSurface,
                shape = RoundedCornerShape(18.dp),
                border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(color = kc.accent)
                    Text(
                        "Generando Plano del Rack",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = kc.textPrimary
                    )
                    Text(
                        state.analysisProgress?.stageLabel ?: "Analizando equipos y puertos...",
                        fontSize = 12.sp,
                        color = kc.textMuted,
                        textAlign = TextAlign.Center
                    )
                    LinearProgressIndicator(
                        progress = { state.analysisProgress?.fraction ?: 0.5f },
                        color = kc.accent,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }

    // Interactive Generated Blueprint Review / Builder Dialog
    val session = state.blueprintSession
    if (session != null) {
        RackBlueprintReviewDialog(
            isEditingExisting = session.isEditingExisting,
            initialRackId = session.editingRackId,
            initialName = session.initialName,
            initialCode = session.initialCode,
            initialLocation = session.initialLocation,
            initialNfcTag = session.initialNfcTag,
            initialDescription = session.initialDescription,
            initialUnits = session.initialUnits,
            existingPorts = session.existingPorts,
            referenceBitmap = session.referenceBitmap,
            blueprintSourceLabel = session.sourceLabel,
            analysisSummary = session.analysisSummary,
            hasGeminiApiKey = state.settings.geminiApiKey.isNotBlank(),
            onReanalyzeWithGemini = { key -> viewModel.reanalyzeActiveDraftWithGemini(key) },
            onDismiss = { viewModel.closeBlueprintSession() },
            onConfirmSave = { n, c, loc, nfc, desc, units ->
                viewModel.saveBlueprintSession(n, c, loc, nfc, desc, units)
            }
        )
    }

    if (showRacksDialog) {
        RacksManagerDialog(
            racks = state.racks,
            activeRackId = state.activeRack?.id,
            onDismiss = { showRacksDialog = false },
            onSelectRack = { id -> viewModel.selectRack(id) },
            onDeleteRack = { r -> viewModel.deleteRack(r) },
            onEditRackStructure = { r -> viewModel.openEditRackStructure(r) },
            onStartCameraScan = { showCameraScanner = true },
            onPickGalleryPhoto = { uri -> viewModel.analyzePhotoUri(uri) },
            onStartManualBuilder = { viewModel.openManualRackBuilder() }
        )
    }

    if (showPointsDirectory && state.activeRack != null) {
        PointsDirectoryDialog(
            rack = state.activeRack!!,
            onDismiss = { showPointsDirectory = false },
            onSelectPort = { port ->
                viewModel.selectPort(port.id, openSheet = true, zoomToPort = true)
            }
        )
    }

    if (showReferencePhoto && state.activeRack != null) {
        ReferencePhotoDialog(
            rack = state.activeRack!!,
            onDismiss = { showReferencePhoto = false }
        )
    }

    if (showNfcDialog && state.activeRack != null) {
        NfcQrDialog(
            rack = state.activeRack!!,
            portId = nfcTargetPortId,
            pendingNfcWriteUri = state.pendingNfcWriteUri,
            onDismiss = { showNfcDialog = false },
            onRequestWriteNfc = { uri -> viewModel.setPendingNfcWriteUri(uri) },
            onScanCodeOrUri = { raw ->
                if (!viewModel.handleDeepLinkOrNfc(raw)) {
                    viewModel.showToast("Código no coincide con ningún rack guardado")
                }
            },
            onShowToast = { msg -> viewModel.showToast(msg) }
        )
    }

    if (showSearchDialog) {
        GlobalSearchDialog(
            racks = state.racks,
            onDismiss = { showSearchDialog = false },
            onSelectHit = { rId, pId -> viewModel.selectRack(rId, focusPortId = pId) }
        )
    }

    if (showSettingsDialog) {
        SettingsBackupDialog(
            settings = state.settings,
            onDismiss = { showSettingsDialog = false },
            onChangeTheme = { viewModel.setTheme(it) },
            onChangeColorBy = { viewModel.setColorBy(it) },
            onToggleLabels = { viewModel.toggleShowLabels() },
            onTogglePatchCables = { viewModel.toggleShowPatchCables() },
            onSaveGeminiKey = { viewModel.saveGeminiApiKey(it) },
            onSavePingConfig = { c, t -> viewModel.updatePingConfig(c, t) },
            onExportBackupJson = { viewModel.exportBackupJson() },
            onImportBackupJson = { viewModel.importBackupJson(it) },
            onClearAllRacks = { viewModel.clearAllRacks() },
            onShowToast = { viewModel.showToast(it) }
        )
    }
}

@Composable
private fun EmptyRackOnboarding(
    hasGeminiAi: Boolean,
    onScanCamera: () -> Unit,
    onPickGallery: () -> Unit,
    onBuildManual: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val kc = LocalKraisColors.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(76.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(kc.accent.copy(alpha = 0.14f))
                .border(1.5.dp, kc.accent.copy(alpha = 0.45f), RoundedCornerShape(22.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = kc.accent, modifier = Modifier.size(38.dp))
        }

        Spacer(Modifier.height(16.dp))

        Text(
            text = "Escanea tu Rack y Genera su Plano",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 21.sp,
            color = kc.textPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Toma una foto sin preocuparte por cables colgando o poca luz. Krais detecta switches, patch panels, firewall y su capacidad de puertos para generar un diseño limpio y ordenado donde puedes asignar cada punto de red (ej: Farmacia, IP, VLAN).",
            fontSize = 13.sp,
            color = kc.textMuted,
            textAlign = TextAlign.Center,
            lineHeight = 19.sp
        )

        Spacer(Modifier.height(22.dp))

        Button(
            onClick = onScanCamera,
            colors = ButtonDefaults.buttonColors(
                containerColor = kc.accent,
                contentColor = Color(0xFF04131F)
            ),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Escanear Rack con Cámara", fontWeight = FontWeight.ExtraBold, fontSize = 15.sp)
        }

        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onPickGallery,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Desde Foto", fontSize = 13.sp)
            }
            OutlinedButton(
                onClick = onBuildManual,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(6.dp))
                Text("Armar Manual", fontSize = 13.sp)
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedButton(
            onClick = onImportBackup,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth().height(44.dp)
        ) {
            Icon(Icons.Default.FolderOpen, contentDescription = null, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(6.dp))
            Text("Importar Respaldo (.krais.json)", fontSize = 13.sp)
        }

        Spacer(Modifier.height(18.dp))

        Surface(
            color = kc.bgCard,
            shape = RoundedCornerShape(12.dp),
            border = BorderStroke(1.dp, if (hasGeminiAi) kc.emerald.copy(alpha = 0.45f) else kc.border),
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpenSettings)
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    Icons.Default.AutoAwesome,
                    contentDescription = null,
                    tint = if (hasGeminiAi) kc.emerald else kc.accent,
                    modifier = Modifier.size(20.dp)
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (hasGeminiAi) "IA Visión Gemini: Activa" else "Motor Local Offline Listo",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = kc.textPrimary
                    )
                    Text(
                        text = if (hasGeminiAi) {
                            "Reconocimiento inteligente de modelos, firewall y puertos activado."
                        } else {
                            "Toca para agregar tu API Key de Gemini Vision si quieres máxima precisión."
                        },
                        fontSize = 11.sp,
                        color = kc.textMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun CompactTopIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val kc = LocalKraisColors.current
    Surface(
        color = kc.bgElevated,
        shape = RoundedCornerShape(9.dp),
        border = BorderStroke(1.dp, kc.border),
        modifier = Modifier.size(36.dp).clickable(onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = contentDescription, tint = kc.textPrimary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun MiniHudPill(label: String, active: Boolean, onClick: () -> Unit) {
    val kc = LocalKraisColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(if (active) kc.accent.copy(alpha = 0.2f) else kc.bgCard)
            .border(1.dp, if (active) kc.accent else kc.border, RoundedCornerShape(999.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 4.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = kc.textPrimary)
    }
}
