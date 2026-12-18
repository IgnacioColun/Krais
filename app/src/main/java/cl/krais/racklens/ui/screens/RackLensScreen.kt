package cl.krais.racklens.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cl.krais.racklens.R
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.ui.EditorTool
import cl.krais.racklens.ui.PortFilter
import cl.krais.racklens.ui.RackLensViewModel
import cl.krais.racklens.ui.components.GlobalSearchDialog
import cl.krais.racklens.ui.components.InteractiveRackCanvas
import cl.krais.racklens.ui.components.NfcQrDialog
import cl.krais.racklens.ui.components.PortEditorDialog
import cl.krais.racklens.ui.components.PortInspectorSheet
import cl.krais.racklens.ui.components.RacksManagerDialog
import cl.krais.racklens.ui.components.SettingsBackupDialog
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.statusColor

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RackLensScreen(viewModel: RackLensViewModel) {
    val kc = LocalKraisColors.current
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showRacksDialog by remember { mutableStateOf(false) }
    var showSearchDialog by remember { mutableStateOf(false) }
    var showNfcDialog by remember { mutableStateOf(false) }
    var nfcTargetPortId by remember { mutableStateOf<String?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }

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
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Image(
                            painter = painterResource(R.mipmap.ic_launcher),
                            contentDescription = "Krais",
                            modifier = Modifier
                                .size(30.dp)
                                .clip(RoundedCornerShape(8.dp))
                        )
                        Surface(
                            color = kc.bgElevated,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, kc.border),
                            modifier = Modifier
                                .widthIn(max = 136.dp)
                                .clickable { showRacksDialog = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = state.activeRack?.code ?: "Racks",
                                    color = kc.textPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Icon(
                                    Icons.Default.ArrowDropDown,
                                    contentDescription = null,
                                    tint = kc.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        CompactTopIconBtn(Icons.Default.Search, "Buscar") { showSearchDialog = true }
                        CompactTopIconBtn(Icons.Default.QrCode2, "NFC y QR") {
                            nfcTargetPortId = null
                            showNfcDialog = true
                        }
                        Surface(
                            color = if (state.isEditorMode) kc.accent.copy(alpha = 0.2f) else kc.bgElevated,
                            shape = RoundedCornerShape(9.dp),
                            border = BorderStroke(1.dp, if (state.isEditorMode) kc.accent else kc.border),
                            modifier = Modifier.clickable { viewModel.toggleEditorMode() }
                        ) {
                            Text(
                                text = if (state.isEditorMode) "Editor" else "Terreno",
                                color = if (state.isEditorMode) kc.accent else kc.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 7.dp)
                            )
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
            if (activeRack != null) {
                // Status Filter & Visual Mode Bar
                Surface(
                    color = kc.bgSurface.copy(alpha = 0.94f),
                    border = BorderStroke(0.5.dp, kc.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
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
                                        .padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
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

                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            MiniHudPill(
                                label = "Color: " + if (state.settings.colorByMode == ColorByMode.VLAN) "VLAN" else "Estado",
                                active = state.settings.colorByMode == ColorByMode.VLAN,
                                onClick = { viewModel.toggleColorBy() }
                            )
                            MiniHudPill(
                                label = "Etiquetas",
                                active = state.settings.showPortLabels,
                                onClick = { viewModel.toggleShowLabels() }
                            )
                        }
                    }
                }

                // Editor Mode Bar
                if (state.isEditorMode) {
                    Surface(
                        color = kc.bgSurface,
                        border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = state.editorTool == EditorTool.SELECT,
                                    onClick = { viewModel.setEditorTool(EditorTool.SELECT) },
                                    leadingIcon = { Icon(Icons.Default.TouchApp, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Seleccionar", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = state.editorTool == EditorTool.PLACE,
                                    onClick = { viewModel.setEditorTool(EditorTool.PLACE) },
                                    leadingIcon = { Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Tocar Boca", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = state.editorTool == EditorTool.MATRIX,
                                    onClick = { viewModel.setEditorTool(EditorTool.MATRIX) },
                                    leadingIcon = { Icon(Icons.Default.GridOn, contentDescription = null, modifier = Modifier.size(15.dp)) },
                                    label = { Text("Tira 4-48P", fontSize = 11.sp) }
                                )
                            }

                            if (state.editorTool == EditorTool.PLACE) {
                                Text(
                                    "Toca directamente sobre cualquier conector de la foto para agregar su zona táctil.",
                                    fontSize = 11.sp,
                                    color = kc.accent
                                )
                            }

                            if (state.editorTool == EditorTool.MATRIX) {
                                val cfg = state.matrixConfig
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        "Mueve y estira la caja azul sobre los puertos del switch o patch panel:",
                                        fontSize = 11.sp,
                                        color = kc.accent
                                    )
                                    Row(
                                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        listOf(8, 12, 16, 24, 48).forEach { cnt ->
                                            FilterChip(
                                                selected = cfg.count == cnt,
                                                onClick = { viewModel.updateMatrixConfig { it.copy(count = cnt) } },
                                                label = { Text("${cnt}P", fontSize = 11.sp) }
                                            )
                                        }
                                        MatrixLayout.entries.forEach { ml ->
                                            FilterChip(
                                                selected = cfg.layout == ml,
                                                onClick = { viewModel.updateMatrixConfig { it.copy(layout = ml) } },
                                                label = {
                                                    Text(
                                                        when (ml) {
                                                            MatrixLayout.ONE_ROW -> "1 fila"
                                                            MatrixLayout.TWO_ROWS_ZIGZAG -> "2x Alt"
                                                            MatrixLayout.TWO_ROWS_SEQ -> "2x Seg"
                                                        },
                                                        fontSize = 11.sp
                                                    )
                                                }
                                            )
                                        }
                                        listOf(1, 2, 4).forEach { blk ->
                                            FilterChip(
                                                selected = cfg.blocks == blk,
                                                onClick = { viewModel.updateMatrixConfig { it.copy(blocks = blk) } },
                                                label = { Text("${blk} grp", fontSize = 11.sp) }
                                            )
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = cfg.prefix,
                                            onValueChange = { v -> viewModel.updateMatrixConfig { it.copy(prefix = v) } },
                                            label = { Text("Prefijo", fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = cfg.vlan,
                                            onValueChange = { v -> viewModel.updateMatrixConfig { it.copy(vlan = v) } },
                                            label = { Text("VLAN", fontSize = 10.sp) },
                                            singleLine = true,
                                            modifier = Modifier.weight(0.7f)
                                        )
                                        Button(onClick = { viewModel.applyMatrixPorts() }) {
                                            Text("Generar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }

                            val selPort = state.selectedPort
                            if (selPort != null && state.editorTool == EditorTool.SELECT) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    NudgeIconBtn(Icons.Default.KeyboardArrowLeft, "Izquierda") { viewModel.nudgeSelectedPort(-0.3f, 0f, 0f, 0f) }
                                    NudgeIconBtn(Icons.Default.KeyboardArrowUp, "Arriba") { viewModel.nudgeSelectedPort(0f, -0.3f, 0f, 0f) }
                                    NudgeIconBtn(Icons.Default.KeyboardArrowDown, "Abajo") { viewModel.nudgeSelectedPort(0f, 0.3f, 0f, 0f) }
                                    NudgeIconBtn(Icons.Default.KeyboardArrowRight, "Derecha") { viewModel.nudgeSelectedPort(0.3f, 0f, 0f, 0f) }
                                    NudgeBtn("-W") { viewModel.nudgeSelectedPort(0f, 0f, -0.3f, 0f) }
                                    NudgeBtn("+W") { viewModel.nudgeSelectedPort(0f, 0f, 0.3f, 0f) }
                                    NudgeBtn("-H") { viewModel.nudgeSelectedPort(0f, 0f, 0f, -0.3f) }
                                    NudgeBtn("+H") { viewModel.nudgeSelectedPort(0f, 0f, 0f, 0.3f) }
                                    Surface(
                                        color = kc.accent,
                                        shape = RoundedCornerShape(7.dp),
                                        modifier = Modifier.clickable { viewModel.openPortEditor(true) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Default.Edit, contentDescription = null, tint = Color(0xFF04131F), modifier = Modifier.size(13.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Editar ${selPort.label}", color = Color(0xFF04131F), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Main Interactive Rack Canvas
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    InteractiveRackCanvas(
                        rack = activeRack,
                        selectedPortId = state.selectedPortId,
                        activeFilter = state.activeFilter,
                        colorBy = state.settings.colorByMode,
                        showLabels = state.settings.showPortLabels,
                        isEditorMode = state.isEditorMode,
                        editorTool = state.editorTool,
                        matrixConfig = state.matrixConfig,
                        focusCounter = state.focusCounter,
                        onSelectPort = { port ->
                            viewModel.selectPort(port.id, openSheet = true, zoomToPort = !state.isEditorMode)
                        },
                        onPlacePortAt = { x, y -> viewModel.placePortAt(x, y) },
                        onUpdateMatrixBox = { transform -> viewModel.updateMatrixConfig(transform) }
                    )
                }

                // Bottom Sheet for Selected Port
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
                        onOpenEditor = { viewModel.openPortEditor(true) },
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

                if (state.openPortEditorDialog && selPort != null) {
                    PortEditorDialog(
                        rack = activeRack,
                        port = selPort,
                        onDismiss = { viewModel.openPortEditor(false) },
                        onSave = { updated -> viewModel.savePort(updated) },
                        onDelete = { viewModel.deleteSelectedPort() }
                    )
                }
            }
        }
    }

    if (showRacksDialog) {
        RacksManagerDialog(
            racks = state.racks,
            activeRackId = state.activeRack?.id,
            onDismiss = { showRacksDialog = false },
            onSelectRack = { id -> viewModel.selectRack(id) },
            onDeleteRack = { r -> viewModel.deleteRack(r) },
            onSaveRack = { edId, n, c, l, nfc, desc, uri, done ->
                viewModel.createOrUpdateRack(edId, n, c, l, nfc, desc, uri, done)
            }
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
            onSavePingConfig = { c, t, d -> viewModel.updatePingConfig(c, t, d) },
            onExportBackupJson = { viewModel.exportBackupJson() },
            onImportBackupJson = { viewModel.importBackupJson(it) },
            onResetDemo = { viewModel.resetToDemo() },
            onShowToast = { viewModel.showToast(it) }
        )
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
        modifier = Modifier.size(34.dp).clickable(onClick = onClick)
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

@Composable
private fun NudgeIconBtn(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    val kc = LocalKraisColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(kc.bgCard)
            .border(1.dp, kc.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Icon(icon, contentDescription = contentDescription, tint = kc.textPrimary, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun NudgeBtn(label: String, onClick: () -> Unit) {
    val kc = LocalKraisColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(kc.bgCard)
            .border(1.dp, kc.border, RoundedCornerShape(6.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 5.dp)
    ) {
        Text(label, fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = kc.textPrimary)
    }
}
