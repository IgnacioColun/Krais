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
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.material3.TextButton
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
import cl.krais.racklens.ui.theme.statusColor
import cl.krais.racklens.ui.theme.vlanColor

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
    onOpenEditor: () -> Unit,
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
    var pingTarget by remember(port.id) { mutableStateOf(port.ip) }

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
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

                        val stColor = statusColor(port.status)
                        val stLabel = PortStatus.fromKey(port.status).labelEs.uppercase()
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

                        val vCol = vlanColor(port.vlan)
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(999.dp))
                                .background(kc.bgElevated)
                                .border(1.dp, kc.border, RoundedCornerShape(999.dp))
                                .padding(horizontal = 9.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(vCol))
                            Text(
                                text = if (port.vlan.isNotBlank() && port.vlan != "0") {
                                    "VLAN ${port.vlan}" + if (port.vlanName.isNotBlank()) " · ${port.vlanName}" else ""
                                } else {
                                    "Sin VLAN"
                                },
                                color = kc.textPrimary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Text(
                        text = port.deviceGroup.ifBlank { rack.code },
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

            // Quick Actions
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                QuickActionChip(Icons.Default.Edit, "Editar ficha", onClick = onOpenEditor)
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
                    QuickActionChip(Icons.Default.Link, "Ir a ${linked.label}") {
                        onJumpLinkedPort(linked.id)
                    }
                }
            }

            // Telemetry Grid
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TelCard("Equipo conectado", port.device.ifBlank { "Sin equipo" }, Modifier.weight(1f))
                    TelCard("Oficina / Ubicación", port.office.ifBlank { "Sin ubicación" }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    TelCard("Dirección IP", port.ip.ifBlank { "Sin IP" }, Modifier.weight(1f), mono = true)
                    TelCard("Cable / Patch", port.cable.ifBlank { "—" }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    val poeSpeed = listOfNotNull(
                        port.poe.takeIf { it.isNotBlank() && !it.equals("No", true) },
                        port.speed.takeIf { it.isNotBlank() }
                    ).joinToString(" · ").ifBlank { "—" }
                    TelCard("PoE / Velocidad", poeSpeed, Modifier.weight(1f))
                    TelCard("MAC", port.mac.ifBlank { "—" }, Modifier.weight(1f), mono = true)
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
                            textStyle = androidx.compose.ui.text.TextStyle(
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

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                    }

                    if (pingResult != null) {
                        val bannerColor = if (pingResult.ok) kc.emerald else kc.crimson
                        val modeTag = if (pingResult.simulated) " [DEMO SIMULADO]" else " [ICMP NATIVO]"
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
                                    "ONLINE · ${pingResult.host} respondió (${pingResult.avgMs ?: "-"} ms prom)$modeTag"
                                } else {
                                    "SIN RESPUESTA · ${pingResult.host} (${pingResult.lossPct}% pérdida)$modeTag"
                                },
                                color = bannerColor,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }

                        // Stats 5-col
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

                        // Sparkline Chart
                        if (pingHistory.isNotEmpty()) {
                            PingSparklineChart(samples = pingHistory, modifier = Modifier.fillMaxWidth())
                        }

                        // Console log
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun PortEditorDialog(
    rack: RackItem,
    port: PortItem,
    onDismiss: () -> Unit,
    onSave: (PortItem) -> Unit,
    onDelete: () -> Unit
) {
    val kc = LocalKraisColors.current
    var label by remember(port.id) { mutableStateOf(port.label) }
    var deviceGroup by remember(port.id) { mutableStateOf(port.deviceGroup) }
    var status by remember(port.id) { mutableStateOf(port.status) }
    var type by remember(port.id) { mutableStateOf(port.type) }
    var vlan by remember(port.id) { mutableStateOf(port.vlan) }
    var vlanName by remember(port.id) { mutableStateOf(port.vlanName) }
    var ip by remember(port.id) { mutableStateOf(port.ip) }
    var office by remember(port.id) { mutableStateOf(port.office) }
    var device by remember(port.id) { mutableStateOf(port.device) }
    var cable by remember(port.id) { mutableStateOf(port.cable) }
    var poe by remember(port.id) { mutableStateOf(port.poe) }
    var speed by remember(port.id) { mutableStateOf(port.speed) }
    var mac by remember(port.id) { mutableStateOf(port.mac) }
    var linkedPortId by remember(port.id) { mutableStateOf(port.linkedPortId) }
    var notes by remember(port.id) { mutableStateOf(port.notes) }
    var linkDropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = kc.bgSurface,
        titleContentColor = kc.textPrimary,
        textContentColor = kc.textPrimary,
        title = { Text("Editar Puerto ${port.label}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Puerto *") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = deviceGroup,
                        onValueChange = { deviceGroup = it },
                        label = { Text("Equipo/Switch") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Text("Estado", fontSize = 12.sp, color = kc.textMuted, fontWeight = FontWeight.Bold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PortStatus.entries.forEach { st ->
                        FilterChip(
                            selected = status.equals(st.key, true),
                            onClick = { status = st.key },
                            label = { Text(st.labelEs, fontSize = 11.sp) }
                        )
                    }
                }

                Text("Tipo", fontSize = 12.sp, color = kc.textMuted, fontWeight = FontWeight.Bold)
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
                        value = vlan,
                        onValueChange = { vlan = it },
                        label = { Text("VLAN ID") },
                        singleLine = true,
                        modifier = Modifier.weight(0.7f)
                    )
                    OutlinedTextField(
                        value = vlanName,
                        onValueChange = { vlanName = it },
                        label = { Text("Nombre VLAN") },
                        singleLine = true,
                        modifier = Modifier.weight(1.3f)
                    )
                }

                OutlinedTextField(
                    value = ip,
                    onValueChange = { ip = it },
                    label = { Text("Dirección IP / Host") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = device,
                    onValueChange = { device = it },
                    label = { Text("Equipo Conectado") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = office,
                    onValueChange = { office = it },
                    label = { Text("Oficina / Ubicación") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cable,
                        onValueChange = { cable = it },
                        label = { Text("Cable / Patch") },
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

                val otherPorts = rack.ports.filter { it.id != port.id }
                val selectedLinked = otherPorts.firstOrNull { it.id == linkedPortId }
                ExposedDropdownMenuBox(
                    expanded = linkDropdownExpanded,
                    onExpandedChange = { linkDropdownExpanded = !linkDropdownExpanded }
                ) {
                    OutlinedTextField(
                        value = selectedLinked?.let { "${it.label} (${it.deviceGroup})" } ?: "Ninguno",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Puerto vinculado (Patch ↔ Switch)") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = linkDropdownExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable, enabled = true).fillMaxWidth()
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
                            DropdownMenuItem(
                                text = { Text("${op.label} — ${op.deviceGroup}") },
                                onClick = { linkedPortId = op.id; linkDropdownExpanded = false }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notas técnicas") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(onClick = onDelete) {
                    Icon(Icons.Default.Delete, contentDescription = null, tint = kc.crimson, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Eliminar", color = kc.crimson)
                }
                TextButton(onClick = onDismiss) { Text("Cancelar") }
            }
        },
        confirmButton = {
            Button(onClick = {
                onSave(
                    port.copy(
                        label = label.trim().ifBlank { port.label },
                        deviceGroup = deviceGroup.trim(),
                        status = status,
                        type = type,
                        vlan = vlan.trim().ifBlank { "0" },
                        vlanName = vlanName.trim(),
                        ip = ip.trim(),
                        office = office.trim(),
                        device = device.trim(),
                        cable = cable.trim(),
                        poe = poe.trim(),
                        speed = speed.trim(),
                        mac = mac.trim(),
                        linkedPortId = linkedPortId,
                        notes = notes.trim()
                    )
                )
            }) {
                Text("Guardar")
            }
        }
    )
}
