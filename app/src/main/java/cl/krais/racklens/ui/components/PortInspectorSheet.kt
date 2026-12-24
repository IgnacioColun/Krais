package cl.krais.racklens.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.PortStatus
import cl.krais.racklens.data.model.PortType
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.network.PingResult
import cl.krais.racklens.network.PingSample
import cl.krais.racklens.network.TcpPortResult
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.areaColor
import cl.krais.racklens.ui.theme.statusColor
import cl.krais.racklens.ui.theme.vlanColor

private val DEFAULT_AREA_PRESETS = listOf(
    "Farmacia", "Recepción", "Caja", "Administración", "Bodega",
    "Urgencias", "Gerencia", "Sala TI", "Pasillo Wi-Fi", "Exterior CCTV"
)

private val DEFAULT_DEVICE_PRESETS = listOf(
    "PC", "Impresora", "Teléfono IP", "AP Wi-Fi",
    "Cámara IP", "POS / Caja", "Router ISP", "Servidor"
)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PortInspectorSheet(
    rack: RackItem,
    port: PortItem,
    pingRunning: Boolean,
    pingContinuous: Boolean,
    pingResult: PingResult?,
    pingHistory: List<PingSample>,
    tcpRunning: Boolean,
    tcpResults: List<TcpPortResult>,
    onDismiss: () -> Unit,
    onPrevPort: () -> Unit,
    onNextPort: () -> Unit,
    onSavePort: (updated: PortItem, syncLinkedPort: Boolean, advanceNext: Boolean) -> Unit,
    onOpenPortQr: () -> Unit,
    onJumpLinkedPort: (String) -> Unit,
    onRunPing: (String) -> Unit,
    onToggleContinuous: (String) -> Unit,
    onRunTcp: (String) -> Unit,
    onCopyToast: (String) -> Unit
) {
    val kc = LocalKraisColors.current
    val clipboard = LocalClipboardManager.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val isCurrentlyEmpty = port.office.isBlank() &&
        port.ip.isBlank() &&
        port.device.isBlank() &&
        port.status == PortStatus.RESERVED.key

    // Open straight into quick assignment mode when port has no point assigned yet!
    var isEditing by remember(port.id) { mutableStateOf(isCurrentlyEmpty) }
    var pingTarget by remember(port.id) { mutableStateOf(port.ip) }

    // Editable fields
    var office by remember(port.id) { mutableStateOf(port.office) }
    var wallOutlet by remember(port.id) { mutableStateOf(port.wallOutlet) }
    var device by remember(port.id) { mutableStateOf(port.device) }
    var ip by remember(port.id) { mutableStateOf(port.ip) }
    var status by remember(port.id) { mutableStateOf(port.status) }
    var vlan by remember(port.id) { mutableStateOf(port.vlan) }
    var vlanName by remember(port.id) { mutableStateOf(port.vlanName) }
    var cable by remember(port.id) { mutableStateOf(port.cable) }
    var linkedPortId by remember(port.id) { mutableStateOf(port.linkedPortId) }
    var syncLinked by remember(port.id) { mutableStateOf(true) }
    var showAdvanced by remember(port.id) { mutableStateOf(false) }

    var label by remember(port.id) { mutableStateOf(port.label) }
    var type by remember(port.id) { mutableStateOf(port.type) }
    var poe by remember(port.id) { mutableStateOf(port.poe) }
    var speed by remember(port.id) { mutableStateOf(port.speed) }
    var mac by remember(port.id) { mutableStateOf(port.mac) }
    var notes by remember(port.id) { mutableStateOf(port.notes) }
    var linkDropdownExpanded by remember(port.id) { mutableStateOf(false) }

    // Smart suggestions learned from other ports in this rack
    val suggestedAreas = remember(rack.ports) {
        val existing = rack.ports.mapNotNull { it.office.trim().takeIf { o -> o.isNotEmpty() } }.distinct()
        (existing + DEFAULT_AREA_PRESETS).distinct().take(12)
    }

    val commonSubnets = remember(rack.ports) {
        rack.ports.mapNotNull { p ->
            val parts = p.ip.trim().split(".")
            if (parts.size == 4) "${parts[0]}.${parts[1]}.${parts[2]}." else null
        }.distinct().take(4)
    }

    fun autoPromoteActiveIfReserved() {
        if (status == PortStatus.RESERVED.key) {
            status = PortStatus.ACTIVE.key
        }
    }

    fun buildUpdatedPort(): PortItem = port.copy(
        label = label.trim().ifBlank { port.label },
        status = status,
        type = type,
        vlan = vlan.trim().ifBlank { "0" },
        vlanName = vlanName.trim(),
        ip = ip.trim(),
        office = office.trim(),
        wallOutlet = wallOutlet.trim(),
        device = device.trim(),
        cable = cable.trim(),
        poe = poe.trim().ifBlank { "No" },
        speed = speed.trim(),
        mac = mac.trim(),
        linkedPortId = linkedPortId,
        notes = notes.trim()
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = kc.bgSurface,
        contentColor = kc.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(kc.accent.copy(alpha = 0.16f))
                                .border(1.dp, kc.accent.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(
                                text = port.label,
                                color = kc.accent,
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 15.sp
                            )
                        }

                        val stColor = statusColor(status)
                        val stLabel = PortStatus.fromKey(status).labelEs.uppercase()
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(stColor.copy(alpha = 0.18f))
                                .padding(horizontal = 10.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = stLabel,
                                color = stColor,
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 11.sp
                            )
                        }

                        if (office.isNotBlank()) {
                            val aCol = areaColor(office)
                            Row(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(aCol.copy(alpha = 0.16f))
                                    .border(1.dp, aCol.copy(alpha = 0.45f), RoundedCornerShape(999.dp))
                                    .padding(horizontal = 9.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Default.LocationOn, contentDescription = null, tint = aCol, modifier = Modifier.size(12.dp))
                                Text(office, color = aCol, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    Text(
                        text = "${port.deviceGroup.ifBlank { rack.code }} · ${rack.code}",
                        color = kc.textMuted,
                        fontSize = 12.sp
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(onClick = onPrevPort, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Anterior")
                    }
                    IconButton(onClick = onNextPort, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Siguiente")
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }
            }

            // Mode Switch Tabs inside Sheet
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Surface(
                    color = if (!isEditing) kc.accent.copy(alpha = 0.18f) else kc.bgCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (!isEditing) kc.accent else kc.border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isEditing = false }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = if (!isEditing) kc.accent else kc.textMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Ficha y Ping",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (!isEditing) kc.accent else kc.textMuted
                        )
                    }
                }

                Surface(
                    color = if (isEditing) kc.accent.copy(alpha = 0.18f) else kc.bgCard,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (isEditing) kc.accent else kc.border),
                    modifier = Modifier
                        .weight(1f)
                        .clickable { isEditing = true }
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 9.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Edit, contentDescription = null, tint = if (isEditing) kc.accent else kc.textMuted, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "Asignar / Editar Punto",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (isEditing) kc.accent else kc.textMuted
                        )
                    }
                }
            }

            if (isEditing) {
                // FAST NETWORK POINT ASSIGNMENT FORM
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "¿Qué punto de red va aquí?",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = kc.accent
                    )

                    OutlinedTextField(
                        value = office,
                        onValueChange = {
                            office = it
                            if (it.isNotBlank()) autoPromoteActiveIfReserved()
                        },
                        label = { Text("Área / Oficina / Punto (ej: Farmacia)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Quick Area Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        suggestedAreas.forEach { preset ->
                            FilterChip(
                                selected = office.equals(preset, ignoreCase = true),
                                onClick = {
                                    office = preset
                                    autoPromoteActiveIfReserved()
                                },
                                label = { Text(preset, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = wallOutlet,
                            onValueChange = { wallOutlet = it },
                            label = { Text("Roseta / Toma (ej: R-04)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = cable,
                            onValueChange = { cable = it },
                            label = { Text("Cable / Patch") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    OutlinedTextField(
                        value = device,
                        onValueChange = {
                            device = it
                            if (it.isNotBlank()) autoPromoteActiveIfReserved()
                        },
                        label = { Text("Equipo conectado (ej: PC Caja Farmacia)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    // Quick Device Chips
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        DEFAULT_DEVICE_PRESETS.forEach { dev ->
                            FilterChip(
                                selected = device.equals(dev, true),
                                onClick = {
                                    device = if (office.isNotBlank()) "$dev $office" else dev
                                    autoPromoteActiveIfReserved()
                                },
                                label = { Text(dev, fontSize = 11.sp) }
                            )
                        }
                    }

                    OutlinedTextField(
                        value = ip,
                        onValueChange = {
                            ip = it
                            pingTarget = it
                            if (it.isNotBlank()) autoPromoteActiveIfReserved()
                        },
                        label = { Text("Dirección IP (ej: 192.168.10.45)") },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = FontFamily.Monospace),
                        modifier = Modifier.fillMaxWidth()
                    )

                    if (commonSubnets.isNotEmpty()) {
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Subred rápida:", fontSize = 11.sp, color = kc.textMuted)
                            commonSubnets.forEach { prefix ->
                                FilterChip(
                                    selected = ip.startsWith(prefix),
                                    onClick = {
                                        ip = prefix
                                        autoPromoteActiveIfReserved()
                                    },
                                    label = { Text(prefix, fontFamily = FontFamily.Monospace, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = vlan,
                            onValueChange = { vlan = it },
                            label = { Text("VLAN ID") },
                            singleLine = true,
                            modifier = Modifier.weight(0.75f)
                        )
                        OutlinedTextField(
                            value = vlanName,
                            onValueChange = { vlanName = it },
                            label = { Text("Nombre VLAN (ej: Datos / VoIP)") },
                            singleLine = true,
                            modifier = Modifier.weight(1.25f)
                        )
                    }

                    Text("Estado del punto", fontSize = 11.sp, color = kc.textMuted, fontWeight = FontWeight.Bold)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PortStatus.entries.forEach { st ->
                            FilterChip(
                                selected = status.equals(st.key, true),
                                onClick = { status = st.key },
                                label = { Text(st.labelEs, fontSize = 11.sp) }
                            )
                        }
                    }

                    // Link Patch Panel <-> Switch/Firewall
                    val otherPorts = rack.ports.filter { it.id != port.id }
                    val selectedLinked = otherPorts.firstOrNull { it.id == linkedPortId }
                    ExposedDropdownMenuBox(
                        expanded = linkDropdownExpanded,
                        onExpandedChange = { linkDropdownExpanded = !linkDropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedLinked?.let { "${it.deviceGroup} · ${it.label}" } ?: "Sin parcheo vinculado",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Conectar cable a puerto del rack") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = linkDropdownExpanded) },
                            modifier = Modifier
                                .menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true)
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = linkDropdownExpanded,
                            onDismissRequest = { linkDropdownExpanded = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Ninguno") },
                                onClick = { linkedPortId = ""; linkDropdownExpanded = false }
                            )
                            otherPorts.forEach { op ->
                                val opArea = if (op.office.isNotBlank()) " · ${op.office}" else ""
                                DropdownMenuItem(
                                    text = { Text("${op.deviceGroup} · ${op.label}$opArea") },
                                    onClick = { linkedPortId = op.id; linkDropdownExpanded = false }
                                )
                            }
                        }
                    }

                    if (linkedPortId.isNotBlank()) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { syncLinked = !syncLinked }
                        ) {
                            Checkbox(checked = syncLinked, onCheckedChange = { syncLinked = it })
                            Text(
                                "Copiar Área, IP y VLAN al puerto conectado",
                                fontSize = 12.sp,
                                color = kc.textPrimary
                            )
                        }
                    }

                    // Collapsible Advanced Details
                    Surface(
                        color = kc.bgCard,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, kc.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showAdvanced = !showAdvanced }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Detalles técnicos (Etiqueta, PoE, MAC, Notas)", fontSize = 12.sp, color = kc.textMuted)
                            Icon(
                                if (showAdvanced) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                contentDescription = null,
                                tint = kc.textMuted
                            )
                        }
                    }

                    if (showAdvanced) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = label,
                                onValueChange = { label = it },
                                label = { Text("Etiqueta Puerto") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = poe,
                                onValueChange = { poe = it },
                                label = { Text("PoE") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            PortType.entries.forEach { tp ->
                                FilterChip(
                                    selected = type.equals(tp.key, true),
                                    onClick = { type = tp.key },
                                    label = { Text(tp.labelEs, fontSize = 11.sp) }
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = speed,
                                onValueChange = { speed = it },
                                label = { Text("Velocidad") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = mac,
                                onValueChange = { mac = it },
                                label = { Text("MAC") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        OutlinedTextField(
                            value = notes,
                            onValueChange = { notes = it },
                            label = { Text("Notas técnicas") },
                            maxLines = 3,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    // Action Buttons: Save | Save & Next
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val updated = buildUpdatedPort()
                                onSavePort(updated, syncLinked, false)
                                isEditing = false
                            },
                            modifier = Modifier.weight(0.9f)
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Guardar", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                        Button(
                            onClick = {
                                val updated = buildUpdatedPort()
                                onSavePort(updated, syncLinked, true)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = kc.accent,
                                contentColor = Color(0xFF04131F)
                            ),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Text("Guardar y Siguiente", fontSize = 12.sp, fontWeight = FontWeight.ExtraBold)
                            Spacer(Modifier.width(5.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        }
                    }
                }
            } else {
                // READ-ONLY INSPECTOR + PING VIEW
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    QuickActionChip(Icons.Default.Edit, "Asignar / Editar") { isEditing = true }
                    QuickActionChip(Icons.Default.ContentCopy, "Copiar IP") {
                        if (port.ip.isBlank()) {
                            onCopyToast("Este puerto no tiene IP asignada")
                        } else {
                            clipboard.setText(AnnotatedString(port.ip))
                            onCopyToast("IP ${port.ip} copiada")
                        }
                    }
                    QuickActionChip(Icons.Default.QrCode2, "Link / QR", onClick = onOpenPortQr)
                    val linked = rack.ports.firstOrNull { it.id == port.linkedPortId }
                    if (linked != null) {
                        QuickActionChip(Icons.Default.Link, "Ir a ${linked.deviceGroup} ${linked.label}") {
                            onJumpLinkedPort(linked.id)
                        }
                    }
                }

                // Telemetry Grid
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelCard("Área / Punto de Red", port.office.ifBlank { "Sin asignar" }, Modifier.weight(1f))
                        TelCard("Roseta / Toma", port.wallOutlet.ifBlank { "—" }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        TelCard("Equipo conectado", port.device.ifBlank { "Sin equipo" }, Modifier.weight(1f))
                        TelCard("Dirección IP", port.ip.ifBlank { "Sin IP" }, Modifier.weight(1f), mono = true)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        val vlanText = if (port.vlan.isNotBlank() && port.vlan != "0") {
                            "VLAN ${port.vlan}" + if (port.vlanName.isNotBlank()) " · ${port.vlanName}" else ""
                        } else {
                            "Sin VLAN"
                        }
                        TelCard("VLAN", vlanText, Modifier.weight(1f))
                        TelCard("Cable / Patch", port.cable.ifBlank { "—" }, Modifier.weight(1f))
                    }
                    val poeSpeed = listOfNotNull(
                        port.poe.takeIf { it.isNotBlank() && !it.equals("No", true) },
                        port.speed.takeIf { it.isNotBlank() && it != "-" }
                    ).joinToString(" · ")
                    if (poeSpeed.isNotBlank() || port.mac.isNotBlank()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            TelCard("PoE / Velocidad", poeSpeed.ifBlank { "—" }, Modifier.weight(1f))
                            TelCard("MAC", port.mac.ifBlank { "—" }, Modifier.weight(1f), mono = true)
                        }
                    }
                    if (port.notes.isNotBlank()) {
                        TelCard("Notas técnicas", port.notes, Modifier.fillMaxWidth())
                    }
                }

                // Native Ping & TCP Card
                Surface(
                    color = kc.emerald.copy(alpha = 0.07f),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, kc.emerald.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Ping Directo al Nodo",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = kc.textPrimary
                                )
                                Text(
                                    "ICMP nativo Android + Sonda TCP",
                                    fontSize = 11.sp,
                                    color = kc.textMuted
                                )
                            }
                            FilterChip(
                                selected = pingContinuous,
                                onClick = { onToggleContinuous(pingTarget) },
                                label = {
                                    Text(
                                        if (pingContinuous) "Continuo: ON" else "Continuo",
                                        fontSize = 11.sp
                                    )
                                }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = pingTarget,
                                onValueChange = { pingTarget = it },
                                singleLine = true,
                                placeholder = { Text("Ej: 192.168.10.21") },
                                textStyle = TextStyle(
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 14.sp
                                ),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    if (pingContinuous) onToggleContinuous(pingTarget) else onRunPing(pingTarget)
                                },
                                enabled = !pingRunning || pingContinuous,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (pingContinuous) kc.crimson else kc.emerald,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(17.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        pingContinuous -> "Detener"
                                        pingRunning -> "Enviando…"
                                        else -> "Hacer Ping"
                                    },
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 13.sp
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { onRunTcp(pingTarget) },
                            enabled = !tcpRunning,
                            shape = RoundedCornerShape(9.dp)
                        ) {
                            Text(
                                if (tcpRunning) "Probando TCP…" else "Probar puertos TCP (22,80,443,3389)",
                                fontSize = 11.sp
                            )
                        }

                        if (pingResult != null) {
                            val bannerColor = if (pingResult.ok) kc.emerald else kc.crimson
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(bannerColor.copy(alpha = 0.16f))
                                    .border(1.dp, bannerColor.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                                    .padding(horizontal = 10.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = if (pingResult.ok) {
                                        "ONLINE · ${pingResult.host} respondió (${pingResult.avgMs ?: "-"} ms prom)"
                                    } else {
                                        "SIN RESPUESTA · ${pingResult.host} (${pingResult.lossPct}% pérdida)"
                                    },
                                    color = bannerColor,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            Surface(
                                color = kc.bgApp,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, kc.border),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceEvenly
                                ) {
                                    PingStatCell("Env", "${pingResult.sent}")
                                    PingStatCell("Rec", "${pingResult.received}")
                                    PingStatCell("Pérd", "${pingResult.lossPct}%")
                                    PingStatCell("Prom", pingResult.avgMs?.let { "${it}ms" } ?: "—")
                                    PingStatCell(
                                        "Min/Max",
                                        if (pingResult.minMs != null && pingResult.maxMs != null) {
                                            "${pingResult.minMs}/${pingResult.maxMs}"
                                        } else {
                                            "—"
                                        }
                                    )
                                }
                            }

                            if (pingHistory.isNotEmpty()) {
                                PingSparklineChart(samples = pingHistory, modifier = Modifier.fillMaxWidth())
                            }

                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 120.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFF05080F))
                                    .border(1.dp, kc.border, RoundedCornerShape(8.dp))
                                    .verticalScroll(rememberScrollState())
                                    .padding(8.dp)
                            ) {
                                val lines = buildString {
                                    pingHistory.takeLast(10).reversed().forEach { s ->
                                        if (s.ok) {
                                            append("seq=${s.seq} ${pingResult.host}: ${s.status} ")
                                            if (s.ttl != null) append("ttl=${s.ttl} ")
                                            append("tiempo=${s.rttMs} ms\n")
                                        } else {
                                            append("seq=${s.seq} ${pingResult.host}: ${s.status}\n")
                                        }
                                    }
                                    append("# ${pingResult.note}")
                                }
                                Text(
                                    text = lines,
                                    color = Color(0xFFCBD5E1),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp
                                )
                            }
                        }

                        if (tcpResults.isNotEmpty()) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                tcpResults.forEach { t ->
                                    val col = if (t.open) kc.emerald else kc.textMuted
                                    Box(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(6.dp))
                                            .background(if (t.open) kc.emerald.copy(alpha = 0.14f) else kc.bgApp)
                                            .border(1.dp, if (t.open) kc.emerald.copy(alpha = 0.5f) else kc.border, RoundedCornerShape(6.dp))
                                            .padding(horizontal = 8.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = ":${t.port} " + if (t.open) "ABIERTO (${t.latencyMs}ms)" else "CERRADO",
                                            color = col,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold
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
}

@Composable
private fun PingStatCell(label: String, value: String) {
    val kc = LocalKraisColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, fontSize = 10.sp, color = kc.textMuted)
        Text(value, fontSize = 12.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace, color = kc.textPrimary)
    }
}

@Composable
private fun PingSparklineChart(samples: List<PingSample>, modifier: Modifier = Modifier) {
    val kc = LocalKraisColors.current
    Surface(
        color = kc.bgApp,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, kc.border),
        modifier = modifier.height(54.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(54.dp).padding(horizontal = 10.dp, vertical = 8.dp)) {
            val valid = samples.mapNotNull { if (it.ok) it.rttMs else null }
            val maxRtt = (valid.maxOrNull() ?: 10f).coerceAtLeast(5f)
            val step = if (samples.size > 1) size.width / (samples.size - 1) else 0f

            drawLine(
                color = kc.textMuted.copy(alpha = 0.2f),
                start = Offset(0f, size.height),
                end = Offset(size.width, size.height),
                strokeWidth = 1f
            )

            val path = Path()
            var hasStarted = false
            samples.forEachIndexed { idx, s ->
                val x = idx * step
                if (s.ok && s.rttMs != null) {
                    val norm = (s.rttMs / maxRtt).coerceIn(0f, 1f)
                    val y = size.height - norm * size.height
                    if (!hasStarted) {
                        path.moveTo(x, y)
                        hasStarted = true
                    } else {
                        path.lineTo(x, y)
                    }
                    drawCircle(color = kc.emerald, radius = 4.5f, center = Offset(x, y))
                } else {
                    hasStarted = false
                    drawCircle(color = kc.crimson, radius = 5f, center = Offset(x, size.height))
                }
            }
            if (samples.count { it.ok } >= 2) {
                drawPath(
                    path = path,
                    color = kc.accent,
                    style = Stroke(width = 3f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

@Composable
private fun TelCard(label: String, value: String, modifier: Modifier = Modifier, mono: Boolean = false) {
    val kc = LocalKraisColors.current
    Surface(
        color = kc.bgCard,
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, kc.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label.uppercase(),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = kc.textMuted
            )
            Text(
                text = value,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
                color = kc.textPrimary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun QuickActionChip(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit
) {
    val kc = LocalKraisColors.current
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(kc.bgElevated)
            .border(1.dp, kc.border, RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(15.dp), tint = kc.accent)
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = kc.textPrimary)
    }
}
