package cl.krais.racklens.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Security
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackUnitItem
import cl.krais.racklens.data.model.RackUnitType
import cl.krais.racklens.data.model.ScannedRackBlueprint
import cl.krais.racklens.data.model.ScannedUnitBlueprint
import cl.krais.racklens.data.model.SchematicLayoutEngine
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.unitAccentColor
import cl.krais.racklens.vision.RackVisionAnalyzer
import java.util.UUID

data class BlueprintDraftUnit(
    val id: String,
    val unitType: RackUnitType,
    val name: String,
    val modelHint: String,
    val uHeight: Int,
    val portCount: Int,
    val sfpCount: Int,
    val layout: MatrixLayout,
    val blocks: Int,
    val hasPoe: Boolean,
    val activePortNumbers: Set<Int> = emptySet(),
    val specialPortLabels: Map<Int, String> = emptyMap(),
    val bandTopPct: Float? = null,
    val bandBottomPct: Float? = null
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RackBlueprintReviewDialog(
    isEditingExisting: Boolean,
    initialRackId: String?,
    initialName: String,
    initialCode: String,
    initialLocation: String,
    initialNfcTag: String,
    initialDescription: String,
    initialUnits: List<BlueprintDraftUnit>,
    existingPorts: List<PortItem>,
    referenceBitmap: Bitmap?,
    blueprintSourceLabel: String,
    analysisSummary: String,
    hasGeminiApiKey: Boolean,
    onReanalyzeWithGemini: (apiKey: String) -> Unit,
    onDismiss: () -> Unit,
    onConfirmSave: (
        name: String,
        code: String,
        location: String,
        nfcTagId: String,
        description: String,
        units: List<BlueprintDraftUnit>
    ) -> Unit
) {
    val kc = LocalKraisColors.current
    val targetRackId = initialRackId ?: "draft"

    var name by remember(initialName) { mutableStateOf(initialName) }
    var code by remember(initialCode) { mutableStateOf(initialCode) }
    var location by remember(initialLocation) { mutableStateOf(initialLocation) }
    var nfcTagId by remember(initialNfcTag) { mutableStateOf(initialNfcTag) }
    var description by remember(initialDescription) { mutableStateOf(initialDescription) }
    var showPhotoOverlay by remember { mutableStateOf(referenceBitmap != null) }
    var expandedUnitId by remember { mutableStateOf<String?>(null) }
    var showGeminiPrompt by remember { mutableStateOf(false) }
    var geminiKeyDraft by remember { mutableStateOf("") }

    val draftUnits = remember(initialUnits) {
        mutableStateListOf<BlueprintDraftUnit>().apply { addAll(initialUnits) }
    }

    val previewUnits = remember(draftUnits.toList()) {
        draftUnits.mapIndexed { idx, d ->
            RackUnitItem(
                id = d.id,
                rackId = targetRackId,
                sortOrder = idx,
                unitType = d.unitType,
                name = d.name,
                modelHint = d.modelHint,
                uHeight = d.uHeight,
                portCount = d.portCount,
                sfpCount = d.sfpCount,
                layout = d.layout,
                blocks = d.blocks,
                hasPoe = d.hasPoe
            )
        }
    }

    val previewPorts = remember(previewUnits, existingPorts, draftUnits.toList()) {
        val activeMap = draftUnits.associate { it.id to it.activePortNumbers }
        val specialMap = draftUnits.associate { it.id to it.specialPortLabels }
        SchematicLayoutEngine.buildPortsForUnits(
            rackId = targetRackId,
            units = previewUnits,
            existingPorts = existingPorts,
            activeSlotsByUnitId = activeMap,
            specialLabelsByUnitId = specialMap
        )
    }

    if (showGeminiPrompt) {
        AlertDialog(
            onDismissRequest = { showGeminiPrompt = false },
            containerColor = kc.bgSurface,
            title = { Text("Activar IA Visión (Gemini)", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Con una API Key gratuita de Google AI Studio (Gemini), Krais reconoce modelos exactos de Firewall, Switches, Patch Panels y cables aunque la foto esté inclinada o oscura.",
                        fontSize = 12.sp,
                        color = kc.textMuted
                    )
                    OutlinedTextField(
                        value = geminiKeyDraft,
                        onValueChange = { geminiKeyDraft = it },
                        label = { Text("Gemini API Key (AIza...)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showGeminiPrompt = false }) { Text("Cancelar") }
            },
            confirmButton = {
                Button(
                    enabled = geminiKeyDraft.trim().length > 10,
                    onClick = {
                        val key = geminiKeyDraft.trim()
                        showGeminiPrompt = false
                        onReanalyzeWithGemini(key)
                    }
                ) {
                    Text("Guardar y Re-analizar")
                }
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
                .fillMaxWidth(0.96f)
                .heightIn(max = 760.dp)
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isEditingExisting) "Editar Equipos del Rack" else "Plano Generado del Rack",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = kc.textPrimary
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(kc.accent.copy(alpha = 0.16f))
                                    .padding(horizontal = 7.dp, vertical = 2.dp)
                            ) {
                                Text(
                                    blueprintSourceLabel,
                                    color = kc.accent,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (draftUnits.any { it.unitType == RackUnitType.FIREWALL }) {
                                Row(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .background(kc.amber.copy(alpha = 0.16f))
                                        .padding(horizontal = 7.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = kc.amber, modifier = Modifier.size(11.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text("Firewall", color = kc.amber, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = "Cerrar")
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (analysisSummary.isNotBlank()) {
                        Surface(
                            color = kc.emerald.copy(alpha = 0.08f),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, kc.emerald.copy(alpha = 0.3f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = analysisSummary,
                                color = kc.textPrimary,
                                fontSize = 12.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                            )
                        }
                    }

                    // Reference Photo Comparison Strip + AI Upgrade Option
                    if (referenceBitmap != null) {
                        Surface(
                            color = kc.bgCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, kc.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Foto Analizada (Referencia)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = kc.textPrimary)
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        TextButton(
                                            onClick = { showPhotoOverlay = !showPhotoOverlay }
                                        ) {
                                            Text(if (showPhotoOverlay) "Ocultar foto" else "Ver foto", fontSize = 11.sp)
                                        }
                                        if (!hasGeminiApiKey) {
                                            OutlinedButton(onClick = { showGeminiPrompt = true }) {
                                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("IA Gemini", fontSize = 11.sp)
                                            }
                                        } else {
                                            OutlinedButton(onClick = { onReanalyzeWithGemini("") }) {
                                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                                Spacer(Modifier.width(4.dp))
                                                Text("Re-analizar IA", fontSize = 11.sp)
                                            }
                                        }
                                    }
                                }
                                if (showPhotoOverlay) {
                                    val ratio = (referenceBitmap.width.toFloat() / referenceBitmap.height.toFloat()).coerceIn(0.6f, 2f)
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(max = 175.dp)
                                            .aspectRatio(ratio)
                                            .clip(RoundedCornerShape(8.dp))
                                            .align(Alignment.CenterHorizontally)
                                    ) {
                                        Image(
                                            bitmap = referenceBitmap.asImageBitmap(),
                                            contentDescription = "Foto analizada",
                                            contentScale = ContentScale.FillBounds,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                        Canvas(modifier = Modifier.fillMaxSize()) {
                                            draftUnits.forEach { du ->
                                                val topPct = du.bandTopPct ?: return@forEach
                                                val botPct = du.bandBottomPct ?: return@forEach
                                                val col = unitAccentColor(du.unitType)
                                                val y0 = (topPct / 100f) * size.height
                                                val hBand = ((botPct - topPct).coerceAtLeast(3f) / 100f) * size.height
                                                drawRect(
                                                    color = col.copy(alpha = 0.16f),
                                                    topLeft = Offset(0f, y0),
                                                    size = Size(size.width, hBand)
                                                )
                                                drawRect(
                                                    color = col,
                                                    topLeft = Offset(0f, y0),
                                                    size = Size(size.width, hBand),
                                                    style = Stroke(width = 2.5f)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Live Generated Schematic Preview!
                    Surface(
                        color = Color(0xFF05080F),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "DISEÑO GENERADO EN VIVO",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontFamily = FontFamily.Monospace,
                                    color = kc.accent
                                )
                                val totalPorts = draftUnits.sumOf { it.portCount + it.sfpCount }
                                Text(
                                    "${draftUnits.size} equipos · $totalPorts puntos",
                                    fontSize = 11.sp,
                                    fontFamily = FontFamily.Monospace,
                                    color = kc.textMuted
                                )
                            }
                            SchematicRackPreview(
                                rackCode = code,
                                rackLocation = location,
                                units = previewUnits,
                                ports = previewPorts,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 260.dp)
                            )
                        }
                    }

                    // Rack Identity Fields
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text("Nombre del Rack *") },
                            singleLine = true,
                            modifier = Modifier.weight(1.2f)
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
                            label = { Text("Ubicación / Piso") },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                        OutlinedTextField(
                            value = nfcTagId,
                            onValueChange = { nfcTagId = it },
                            label = { Text("ID Tag NFC") },
                            singleLine = true,
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    HorizontalDivider(color = kc.border)

                    // Units Stack Editor
                    Text(
                        "Distribución del Rack (de arriba hacia abajo)",
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = kc.textPrimary
                    )

                    draftUnits.forEachIndexed { idx, unit ->
                        val isExpanded = expandedUnitId == unit.id
                        val accent = unitAccentColor(unit.unitType)
                        Surface(
                            color = kc.bgCard,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, if (isExpanded) accent else kc.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.clickable {
                                        expandedUnitId = if (isExpanded) null else unit.id
                                    }
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(10.dp, 28.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(accent)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${unit.name} · ${unit.unitType.labelEs}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = kc.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val capText = buildString {
                                            append("${unit.uHeight}U")
                                            if (unit.unitType.supportsPorts) {
                                                append(" · ${unit.portCount}P")
                                                if (unit.sfpCount > 0) append("+${unit.sfpCount} SFP")
                                                append(
                                                    when (unit.layout) {
                                                        MatrixLayout.ONE_ROW -> " · 1 fila"
                                                        MatrixLayout.TWO_ROWS_ZIGZAG -> " · 2 filas alt"
                                                        MatrixLayout.TWO_ROWS_SEQ -> " · 2 filas seg"
                                                    }
                                                )
                                            }
                                            if (unit.modelHint.isNotBlank()) append(" · ${unit.modelHint}")
                                        }
                                        Text(
                                            text = capText,
                                            fontSize = 11.sp,
                                            color = kc.textMuted,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }

                                    IconButton(
                                        enabled = idx > 0,
                                        onClick = {
                                            val tmp = draftUnits[idx]
                                            draftUnits[idx] = draftUnits[idx - 1]
                                            draftUnits[idx - 1] = tmp
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Subir", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        enabled = idx < draftUnits.lastIndex,
                                        onClick = {
                                            val tmp = draftUnits[idx]
                                            draftUnits[idx] = draftUnits[idx + 1]
                                            draftUnits[idx + 1] = tmp
                                        },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Bajar", modifier = Modifier.size(18.dp))
                                    }
                                    IconButton(
                                        onClick = { expandedUnitId = if (isExpanded) null else unit.id },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                            contentDescription = "Ajustar",
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    IconButton(
                                        enabled = draftUnits.size > 1,
                                        onClick = { draftUnits.removeAt(idx) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = "Quitar", tint = kc.crimson, modifier = Modifier.size(16.dp))
                                    }
                                }

                                if (isExpanded) {
                                    HorizontalDivider(color = kc.border.copy(alpha = 0.6f))
                                    Text("Tipo de equipo", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = kc.textMuted)
                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        RackUnitType.entries.forEach { ut ->
                                            FilterChip(
                                                selected = unit.unitType == ut,
                                                onClick = {
                                                    val newPorts = if (!ut.supportsPorts) 0 else if (unit.portCount == 0) ut.defaultPorts else unit.portCount
                                                    val newSfp = if (ut == RackUnitType.SWITCH || ut == RackUnitType.FIREWALL || ut == RackUnitType.FIBER_ODF) unit.sfpCount else 0
                                                    draftUnits[idx] = unit.copy(
                                                        unitType = ut,
                                                        uHeight = ut.defaultUHeight,
                                                        portCount = newPorts,
                                                        sfpCount = newSfp
                                                    )
                                                },
                                                label = { Text(ut.labelEs, fontSize = 11.sp) }
                                            )
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = unit.name,
                                            onValueChange = { v -> draftUnits[idx] = unit.copy(name = v) },
                                            label = { Text("Nombre (ej: FW-01)") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = unit.modelHint,
                                            onValueChange = { v -> draftUnits[idx] = unit.copy(modelHint = v) },
                                            label = { Text("Modelo / Detalle") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.2f)
                                        )
                                    }

                                    if (unit.unitType.supportsPorts) {
                                        Text("Capacidad de puertos", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = kc.textMuted)
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            listOf(4, 6, 8, 12, 16, 24, 48).forEach { cnt ->
                                                FilterChip(
                                                    selected = unit.portCount == cnt,
                                                    onClick = {
                                                        val autoLayout = if (cnt >= 48) MatrixLayout.TWO_ROWS_ZIGZAG else unit.layout
                                                        val autoBlocks = if (cnt >= 24) 4 else if (cnt >= 12) 2 else 1
                                                        draftUnits[idx] = unit.copy(
                                                            portCount = cnt,
                                                            layout = autoLayout,
                                                            blocks = autoBlocks
                                                        )
                                                    },
                                                    label = { Text("${cnt}P", fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        if (unit.unitType == RackUnitType.SWITCH || unit.unitType == RackUnitType.FIREWALL || unit.unitType == RackUnitType.FIBER_ODF) {
                                            Text("Puertos fibra SFP / Uplink", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = kc.textMuted)
                                            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                                listOf(0, 2, 4, 6).forEach { sc ->
                                                    FilterChip(
                                                        selected = unit.sfpCount == sc,
                                                        onClick = { draftUnits[idx] = unit.copy(sfpCount = sc) },
                                                        label = { Text("$sc SFP", fontSize = 11.sp) }
                                                    )
                                                }
                                            }
                                        }

                                        Text("Distribución y bloques", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = kc.textMuted)
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(5.dp)
                                        ) {
                                            MatrixLayout.entries.forEach { ml ->
                                                FilterChip(
                                                    selected = unit.layout == ml,
                                                    onClick = { draftUnits[idx] = unit.copy(layout = ml) },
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
                                                    selected = unit.blocks == blk,
                                                    onClick = { draftUnits[idx] = unit.copy(blocks = blk) },
                                                    label = { Text("$blk grp", fontSize = 11.sp) }
                                                )
                                            }
                                        }

                                        if (unit.unitType == RackUnitType.SWITCH) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("Soporta PoE / PoE+", fontSize = 12.sp, color = kc.textPrimary)
                                                Switch(
                                                    checked = unit.hasPoe,
                                                    onCheckedChange = { v -> draftUnits[idx] = unit.copy(hasPoe = v) }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Quick-Add Module Strip
                    Text("Agregar otro equipo al rack:", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = kc.textMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf(
                            RackUnitType.PATCH_PANEL to "Patch Panel 24P",
                            RackUnitType.SWITCH to "Switch 24P",
                            RackUnitType.FIREWALL to "Firewall",
                            RackUnitType.CABLE_ORGANIZER to "Ordenador 1U",
                            RackUnitType.FIBER_ODF to "Fibra ODF",
                            RackUnitType.PDU to "PDU Energía",
                            RackUnitType.UPS to "UPS"
                        ).forEach { (ut, label) ->
                            OutlinedButton(
                                onClick = {
                                    val newId = "u-${UUID.randomUUID().toString().take(8)}"
                                    val nextNum = draftUnits.count { it.unitType == ut } + 1
                                    draftUnits += BlueprintDraftUnit(
                                        id = newId,
                                        unitType = ut,
                                        name = RackVisionAnalyzer.defaultUnitCode(ut, nextNum),
                                        modelHint = when (ut) {
                                            RackUnitType.PATCH_PANEL -> "Cat6 24P"
                                            RackUnitType.SWITCH -> "24P + 4×SFP+"
                                            RackUnitType.FIREWALL -> "Firewall Perimetral"
                                            RackUnitType.PDU -> "220V · 6 Tomas"
                                            else -> ut.labelEs
                                        },
                                        uHeight = ut.defaultUHeight,
                                        portCount = ut.defaultPorts,
                                        sfpCount = if (ut == RackUnitType.SWITCH) 4 else if (ut == RackUnitType.FIREWALL) 2 else 0,
                                        layout = if (ut == RackUnitType.SWITCH) MatrixLayout.TWO_ROWS_ZIGZAG else MatrixLayout.ONE_ROW,
                                        blocks = if (ut.defaultPorts >= 24) 4 else if (ut.defaultPorts >= 12) 2 else 1,
                                        hasPoe = ut == RackUnitType.SWITCH
                                    )
                                    expandedUnitId = newId
                                }
                            ) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(label, fontSize = 11.sp)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Bottom Save Bar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(0.8f)
                    ) {
                        Text("Cancelar")
                    }
                    Button(
                        enabled = name.isNotBlank() && code.isNotBlank() && draftUnits.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = kc.accent,
                            contentColor = Color(0xFF04131F)
                        ),
                        onClick = {
                            onConfirmSave(
                                name.trim(),
                                code.trim(),
                                location.trim().ifBlank { "Sin ubicación" },
                                nfcTagId.trim().ifBlank { "KRAIS-${code.trim().uppercase()}" },
                                description.trim(),
                                draftUnits.toList()
                            )
                        },
                        modifier = Modifier.weight(1.4f)
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Guardar Plano Ordenado", fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
    }
}

fun ScannedRackBlueprint.toDraftUnits(): List<BlueprintDraftUnit> = units.map { u ->
    BlueprintDraftUnit(
        id = "u-${UUID.randomUUID().toString().take(8)}",
        unitType = u.unitType,
        name = u.name,
        modelHint = u.modelHint,
        uHeight = u.uHeight,
        portCount = u.portCount,
        sfpCount = u.sfpCount,
        layout = u.layout,
        blocks = u.blocks,
        hasPoe = u.hasPoe,
        activePortNumbers = u.activePortNumbers,
        specialPortLabels = u.specialPortLabels,
        bandTopPct = u.bandTopPct,
        bandBottomPct = u.bandBottomPct
    )
}
