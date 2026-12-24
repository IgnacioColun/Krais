package cl.krais.racklens.ui.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.PortStatus
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.data.model.RackUnitItem
import cl.krais.racklens.data.model.RackUnitType
import cl.krais.racklens.data.model.SchematicLayoutEngine
import cl.krais.racklens.data.model.SchematicPortSlotRect
import cl.krais.racklens.data.model.SchematicRackGeometry
import cl.krais.racklens.data.model.SchematicUnitGeometry
import cl.krais.racklens.ui.PortFilter
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.areaColor
import cl.krais.racklens.ui.theme.statusColor
import cl.krais.racklens.ui.theme.unitAccentColor
import cl.krais.racklens.ui.theme.vlanColor
import kotlin.math.roundToInt

/**
 * Interactive CAD/Vector Rack Schematic Viewer.
 * Dynamically renders the entire rack, rails, U-markers, Firewall/Switch/Patch Panel/PDU modules,
 * RJ45/SFP+ ports, virtual patch cords, and assigned network-point badges with smooth pan/zoom.
 */
@Composable
fun SchematicRackCanvas(
    rack: RackItem,
    selectedPortId: String?,
    activeFilter: PortFilter,
    colorBy: ColorByMode,
    showLabels: Boolean,
    showPatchCables: Boolean,
    focusCounter: Int,
    onSelectPort: (PortItem) -> Unit,
    onOpenEditRackStructure: () -> Unit,
    onOpenReferencePhoto: () -> Unit,
    modifier: Modifier = Modifier
) {
    val kc = LocalKraisColors.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val geometry = remember(rack.units, rack.totalU) {
        SchematicLayoutEngine.computeRackGeometry(rack.units, rack.totalU)
    }

    val portsByUnitSlot = remember(rack.ports) {
        rack.ports.associateBy { "${it.unitId}:${it.slotIndex}" }
    }

    val pulseTransition = rememberInfiniteTransition(label = "portPulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(750), RepeatMode.Reverse),
        label = "pulseAlpha"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(kc.bgApp)
    ) {
        val vpW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val vpH = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val padPx = with(density) { 10.dp.toPx() }
        val imgW = geometry.width
        val imgH = geometry.height
        val fitScale = minOf((vpW - padPx * 2) / imgW, (vpH - padPx * 2) / imgH).coerceAtLeast(0.05f)
        val baseW = imgW * fitScale
        val baseH = imgH * fitScale

        var zoom by remember(rack.id, geometry.height) { mutableFloatStateOf(1f) }
        var offsetX by remember(rack.id, geometry.height) { mutableFloatStateOf((vpW - baseW) / 2f) }
        var offsetY by remember(rack.id, geometry.height) { mutableFloatStateOf(((vpH - baseH) / 2f).coerceAtLeast(padPx)) }

        fun resetFit() {
            zoom = 1f
            offsetX = (vpW - baseW) / 2f
            offsetY = ((vpH - baseH) / 2f).coerceAtLeast(padPx)
        }

        fun clampOffsets(z: Float, ox: Float, oy: Float): Pair<Float, Float> {
            val sw = baseW * z
            val sh = baseH * z
            val margin = 96f
            val nx = if (sw <= vpW) (vpW - sw) / 2f else ox.coerceIn(vpW - sw - margin, margin)
            val ny = if (sh <= vpH) (vpH - sh) / 2f else oy.coerceIn(vpH - sh - margin, margin)
            return nx to ny
        }

        LaunchedEffect(focusCounter) {
            if (focusCounter > 0 && selectedPortId != null) {
                val p = rack.ports.firstOrNull { it.id == selectedPortId } ?: return@LaunchedEffect
                val targetZ = zoom.coerceAtLeast(2.15f)
                val cx = ((p.x + p.w / 2f) / 100f) * baseW * targetZ
                val cy = ((p.y + p.h / 2f) / 100f) * baseH * targetZ
                zoom = targetZ
                val (cxClamped, cyClamped) = clampOffsets(targetZ, vpW * 0.5f - cx, vpH * 0.34f - cy)
                offsetX = cxClamped
                offsetY = cyClamped
            }
        }

        // Background technical blueprint grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 28.dp.toPx()
            val gridColor = kc.textMuted.copy(alpha = if (kc.isDark) 0.06f else 0.09f)
            var gx = 0f
            while (gx < size.width) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                gx += step
            }
            var gy = 0f
            while (gy < size.height) {
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                gy += step
            }
        }

        // Interactive Transform & Tap Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(rack.id, geometry.height) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val prevZ = zoom
                        val nextZ = (prevZ * gestureZoom).coerceIn(0.75f, 5.5f)
                        val ratio = nextZ / prevZ
                        val nx = centroid.x - (centroid.x - offsetX) * ratio + pan.x
                        val ny = centroid.y - (centroid.y - offsetY) * ratio + pan.y
                        val (cx, cy) = clampOffsets(nextZ, nx, ny)
                        zoom = nextZ
                        offsetX = cx
                        offsetY = cy
                    }
                }
                .pointerInput(rack.id, rack.ports, geometry.height) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            if (zoom > 1.35f) {
                                resetFit()
                            } else {
                                val nextZ = 2.35f
                                val ratio = nextZ / zoom
                                val (cx, cy) = clampOffsets(
                                    nextZ,
                                    tap.x - (tap.x - offsetX) * ratio,
                                    tap.y - (tap.y - offsetY) * ratio
                                )
                                zoom = nextZ
                                offsetX = cx
                                offsetY = cy
                            }
                        },
                        onTap = { tap ->
                            val pctX = ((tap.x - offsetX) / (baseW * zoom)) * 100f
                            val pctY = ((tap.y - offsetY) / (baseH * zoom)) * 100f
                            if (pctX in 0f..100f && pctY in 0f..100f) {
                                val hitPad = 0.85f
                                val hit = rack.ports.firstOrNull { p ->
                                    pctX >= (p.x - hitPad) &&
                                        pctX <= (p.x + p.w + hitPad) &&
                                        pctY >= (p.y - hitPad) &&
                                        pctY <= (p.y + p.h + hitPad)
                                }
                                if (hit != null) {
                                    onSelectPort(hit)
                                }
                            }
                        }
                    )
                }
        ) {
            val baseWDp = with(density) { baseW.toDp() }
            val baseHDp = with(density) { baseH.toDp() }

            Canvas(
                modifier = Modifier
                    .size(baseWDp, baseHDp)
                    .graphicsLayer {
                        translationX = offsetX
                        translationY = offsetY
                        scaleX = zoom
                        scaleY = zoom
                        transformOrigin = TransformOrigin(0f, 0f)
                    }
            ) {
                drawRackSchematic(
                    rackCode = rack.code,
                    rackLocation = rack.location,
                    geometry = geometry,
                    portsByUnitSlot = portsByUnitSlot,
                    allPorts = rack.ports,
                    selectedPortId = selectedPortId,
                    activeFilter = activeFilter,
                    colorBy = colorBy,
                    showLabels = showLabels,
                    showPatchCables = showPatchCables,
                    pulseAlpha = pulseAlpha,
                    zoom = zoom,
                    textMeasurer = textMeasurer
                )
            }
        }

        // Bottom Floating Rack Controls & Action Dock
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
                if (rack.imagePath.isNotBlank() && !rack.imagePath.startsWith("demo:")) {
                    Surface(
                        color = kc.bgSurface.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(11.dp),
                        border = BorderStroke(1.dp, kc.border),
                        modifier = Modifier.clickable(onClick = onOpenReferencePhoto)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Photo, contentDescription = null, tint = kc.accent, modifier = Modifier.size(15.dp))
                            Spacer(Modifier.width(5.dp))
                            Text("Foto Real", color = kc.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Surface(
                    color = kc.bgSurface.copy(alpha = 0.94f),
                    shape = RoundedCornerShape(11.dp),
                    border = BorderStroke(1.dp, kc.accent.copy(alpha = 0.45f)),
                    modifier = Modifier.clickable(onClick = onOpenEditRackStructure)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Build, contentDescription = null, tint = kc.accent, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(5.dp))
                        Text("Equipos", color = kc.textPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            Surface(
                color = kc.bgSurface.copy(alpha = 0.94f),
                shape = RoundedCornerShape(11.dp),
                border = BorderStroke(1.dp, kc.border)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    ZoomMiniBtn("−") {
                        val nz = (zoom / 1.25f).coerceIn(0.75f, 5.5f)
                        val r = nz / zoom
                        val (cx, cy) = clampOffsets(nz, vpW / 2f - (vpW / 2f - offsetX) * r, vpH / 2f - (vpH / 2f - offsetY) * r)
                        zoom = nz; offsetX = cx; offsetY = cy
                    }
                    Text(
                        text = "${(zoom * 100).roundToInt()}%",
                        color = kc.textMuted,
                        fontSize = 11.sp,
                        fontFamily = FontFamily.Monospace,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                    ZoomMiniBtn("+") {
                        val nz = (zoom * 1.25f).coerceIn(0.75f, 5.5f)
                        val r = nz / zoom
                        val (cx, cy) = clampOffsets(nz, vpW / 2f - (vpW / 2f - offsetX) * r, vpH / 2f - (vpH / 2f - offsetY) * r)
                        zoom = nz; offsetX = cx; offsetY = cy
                    }
                    ZoomMiniBtn("Ajustar") { resetFit() }
                }
            }
        }
    }
}

/**
 * Compact non-interactive schematic preview used inside the Blueprint Review/Builder screen.
 */
@Composable
fun SchematicRackPreview(
    rackCode: String,
    rackLocation: String,
    units: List<RackUnitItem>,
    ports: List<PortItem>,
    modifier: Modifier = Modifier
) {
    val textMeasurer = rememberTextMeasurer()
    val geometry = remember(units) {
        SchematicLayoutEngine.computeRackGeometry(units)
    }
    val portsByUnitSlot = remember(ports) {
        ports.associateBy { "${it.unitId}:${it.slotIndex}" }
    }
    val ratio = geometry.width / geometry.height.coerceAtLeast(1f)

    BoxWithConstraints(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        val density = LocalDensity.current
        val maxW = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val maxH = if (constraints.hasBoundedHeight) constraints.maxHeight.toFloat() else maxW / ratio
        val fitW = minOf(maxW, maxH * ratio)
        val fitH = fitW / ratio
        val wDp = with(density) { fitW.toDp() }
        val hDp = with(density) { fitH.toDp() }

        Canvas(modifier = Modifier.size(wDp, hDp)) {
            drawRackSchematic(
                rackCode = rackCode.ifBlank { "RACK-01" },
                rackLocation = rackLocation.ifBlank { "Plano Generado" },
                geometry = geometry,
                portsByUnitSlot = portsByUnitSlot,
                allPorts = ports,
                selectedPortId = null,
                activeFilter = PortFilter.ALL,
                colorBy = ColorByMode.STATUS,
                showLabels = true,
                showPatchCables = false,
                pulseAlpha = 1f,
                zoom = 1.2f,
                textMeasurer = textMeasurer
            )
        }
    }
}

private fun DrawScope.drawRackSchematic(
    rackCode: String,
    rackLocation: String,
    geometry: SchematicRackGeometry,
    portsByUnitSlot: Map<String, PortItem>,
    allPorts: List<PortItem>,
    selectedPortId: String?,
    activeFilter: PortFilter,
    colorBy: ColorByMode,
    showLabels: Boolean,
    showPatchCables: Boolean,
    pulseAlpha: Float,
    zoom: Float,
    textMeasurer: TextMeasurer
) {
    val sx = size.width / geometry.width
    val sy = size.height / geometry.height
    fun fx(v: Float) = v * sx
    fun fy(v: Float) = v * sy

    // 1. Cabinet Outer Chassis
    drawRoundRect(
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF0A101C), Color(0xFF060911))
        ),
        topLeft = Offset.Zero,
        size = size,
        cornerRadius = CornerRadius(fx(18f), fy(18f))
    )
    drawRoundRect(
        color = Color(0xFF263650),
        topLeft = Offset(fx(2f), fy(2f)),
        size = Size(size.width - fx(4f), size.height - fy(4f)),
        cornerRadius = CornerRadius(fx(16f), fy(16f)),
        style = Stroke(width = fx(2.5f))
    )

    // 2. Left & Right Vertical Steel Mounting Rails
    val railW = fx(SchematicLayoutEngine.RAIL_WIDTH)
    val railGradLeft = Brush.horizontalGradient(
        colors = listOf(Color(0xFF151E2E), Color(0xFF243248), Color(0xFF162032)),
        startX = fx(10f),
        endX = railW
    )
    drawRoundRect(
        brush = railGradLeft,
        topLeft = Offset(fx(10f), fy(12f)),
        size = Size(railW - fx(12f), size.height - fy(24f)),
        cornerRadius = CornerRadius(fx(8f), fy(8f))
    )
    val rightRailX = size.width - railW
    val railGradRight = Brush.horizontalGradient(
        colors = listOf(Color(0xFF162032), Color(0xFF243248), Color(0xFF151E2E)),
        startX = rightRailX,
        endX = size.width - fx(10f)
    )
    drawRoundRect(
        brush = railGradRight,
        topLeft = Offset(rightRailX + fx(2f), fy(12f)),
        size = Size(railW - fx(12f), size.height - fy(24f)),
        cornerRadius = CornerRadius(fx(8f), fy(8f))
    )

    // 3. Top Cabinet Telemetry Bar
    val bayL = fx(SchematicLayoutEngine.BAY_LEFT)
    val bayW = fx(SchematicLayoutEngine.BAY_WIDTH)
    val headT = fy(geometry.headerTop)
    val headH = fy(geometry.headerHeight)

    drawRoundRect(
        color = Color(0xFF0E1726),
        topLeft = Offset(bayL, headT),
        size = Size(bayW, headH),
        cornerRadius = CornerRadius(fx(10f), fy(10f))
    )
    drawRoundRect(
        color = Color(0xFF25354E),
        topLeft = Offset(bayL, headT),
        size = Size(bayW, headH),
        cornerRadius = CornerRadius(fx(10f), fy(10f)),
        style = Stroke(width = fx(1.4f))
    )

    // Green cabinet status LED
    drawCircle(
        color = Color(0xFF10B981),
        radius = fx(6f),
        center = Offset(bayL + fx(22f), headT + headH / 2f)
    )

    val hasFirewall = geometry.units.any { it.unit.unitType == RackUnitType.FIREWALL }
    val totalPortsCount = allPorts.size
    val assignedCount = allPorts.count { it.office.isNotBlank() || it.ip.isNotBlank() || it.status == PortStatus.ACTIVE.key }

    drawCrispText(
        textMeasurer = textMeasurer,
        text = "GABINETE ${rackCode.uppercase()} · ${rackLocation.uppercase()}",
        topLeft = Offset(bayL + fx(38f), headT + headH * 0.28f),
        maxWidth = bayW * 0.62f,
        fontSizePx = fy(16f),
        color = Color(0xFFE2E8F0),
        bold = true,
        mono = true
    )

    val rightSummary = "${geometry.totalU}U · ${geometry.units.size} EQUIPOS · $assignedCount/$totalPortsCount PTS" +
        if (hasFirewall) " · FW" else ""
    drawCrispText(
        textMeasurer = textMeasurer,
        text = rightSummary,
        topLeft = Offset(bayL + bayW * 0.66f, headT + headH * 0.30f),
        maxWidth = bayW * 0.32f,
        fontSizePx = fy(13f),
        color = Color(0xFF38BDF8),
        bold = true,
        mono = true
    )

    // 4. Render Each Rack Unit Chassis
    geometry.units.forEach { ug ->
        drawUnitModule(
            ug = ug,
            sx = sx,
            sy = sy,
            portsByUnitSlot = portsByUnitSlot,
            selectedPortId = selectedPortId,
            activeFilter = activeFilter,
            colorBy = colorBy,
            showLabels = showLabels,
            pulseAlpha = pulseAlpha,
            zoom = zoom,
            textMeasurer = textMeasurer
        )
    }

    // 5. Virtual Patch Cords between linked ports (Patch Panel <-> Switch / Firewall)
    if (showPatchCables) {
        val portMap = allPorts.associateBy { it.id }
        val drawnPairs = HashSet<String>()
        allPorts.forEach { p ->
            val targetId = p.linkedPortId
            if (targetId.isBlank()) return@forEach
            val target = portMap[targetId] ?: return@forEach
            val pairKey = if (p.id < target.id) "${p.id}|${target.id}" else "${target.id}|${p.id}"
            if (!drawnPairs.add(pairKey)) return@forEach

            val pCx = ((p.x + p.w / 2f) / 100f) * size.width
            val pCy = ((p.y + p.h / 2f) / 100f) * size.height
            val tCx = ((target.x + target.w / 2f) / 100f) * size.width
            val tCy = ((target.y + target.h / 2f) / 100f) * size.height

            val cableColor = when (colorBy) {
                ColorByMode.VLAN -> vlanColor(p.vlan)
                ColorByMode.AREA -> if (p.office.isNotBlank()) areaColor(p.office) else statusColor(p.status)
                ColorByMode.STATUS -> if (p.vlan != "0" && p.vlan.isNotBlank()) vlanColor(p.vlan) else statusColor(p.status)
            }
            val midY = (pCy + tCy) / 2f + fy(18f)
            val path = Path().apply {
                moveTo(pCx, pCy)
                cubicTo(
                    pCx, midY,
                    tCx, midY,
                    tCx, tCy
                )
            }
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.45f),
                style = Stroke(width = fx(5.5f), cap = StrokeCap.Round)
            )
            drawPath(
                path = path,
                color = cableColor.copy(alpha = 0.72f),
                style = Stroke(width = fx(3.2f), cap = StrokeCap.Round)
            )
        }
    }

    // 6. Bottom Schematic Footer
    val footY = fy(geometry.footerTop)
    drawCrispText(
        textMeasurer = textMeasurer,
        text = "KRAIS SCHEMATIC · TOCA UN PUERTO PARA VER/ASIGNAR PUNTO DE RED, IP Y PING",
        topLeft = Offset(bayL + bayW * 0.14f, footY + fy(12f)),
        maxWidth = bayW * 0.75f,
        fontSizePx = fy(12.5f),
        color = Color(0xFF64748B),
        bold = true,
        mono = true
    )
}

private fun DrawScope.drawUnitModule(
    ug: SchematicUnitGeometry,
    sx: Float,
    sy: Float,
    portsByUnitSlot: Map<String, PortItem>,
    selectedPortId: String?,
    activeFilter: PortFilter,
    colorBy: ColorByMode,
    showLabels: Boolean,
    pulseAlpha: Float,
    zoom: Float,
    textMeasurer: TextMeasurer
) {
    fun fx(v: Float) = v * sx
    fun fy(v: Float) = v * sy

    val u = ug.unit
    val bayL = fx(SchematicLayoutEngine.BAY_LEFT)
    val bayW = fx(SchematicLayoutEngine.BAY_WIDTH)
    val top = fy(ug.topY)
    val h = fy(ug.height)

    // Rail U marker & cage-nut holes
    val uText = if (ug.uStart == ug.uEnd) "${ug.uStart}U" else "${ug.uStart}-${ug.uEnd}U"
    drawCrispText(
        textMeasurer = textMeasurer,
        text = uText,
        topLeft = Offset(fx(18f), top + h * 0.40f),
        maxWidth = fx(48f),
        fontSizePx = fy(12.5f),
        color = Color(0xFF94A3B8),
        bold = true,
        mono = true
    )
    drawCrispText(
        textMeasurer = textMeasurer,
        text = uText,
        topLeft = Offset(size.width - fx(64f), top + h * 0.40f),
        maxWidth = fx(48f),
        fontSizePx = fy(12.5f),
        color = Color(0xFF94A3B8),
        bold = true,
        mono = true
    )
    // Cage-nut holes on rails
    listOf(top + h * 0.25f, top + h * 0.5f, top + h * 0.75f).forEach { hy ->
        drawRect(Color(0xFF0B0F18), Offset(fx(58f), hy - fy(3f)), Size(fx(7f), fy(6f)))
        drawRect(Color(0xFF0B0F18), Offset(size.width - fx(65f), hy - fy(3f)), Size(fx(7f), fy(6f)))
    }

    // Chassis Background
    val isOrganizer = u.unitType == RackUnitType.CABLE_ORGANIZER || u.unitType == RackUnitType.BLANK_SPACER
    val chassisColors = if (isOrganizer) {
        listOf(Color(0xFF0D1422), Color(0xFF090E18))
    } else {
        listOf(Color(0xFF172234), Color(0xFF101827))
    }
    drawRoundRect(
        brush = Brush.verticalGradient(colors = chassisColors, startY = top, endY = top + h),
        topLeft = Offset(bayL, top),
        size = Size(bayW, h),
        cornerRadius = CornerRadius(fx(10f), fy(10f))
    )

    val unitAccent = unitAccentColor(u.unitType)
    drawRoundRect(
        color = if (u.unitType == RackUnitType.FIREWALL) unitAccent.copy(alpha = 0.5f) else Color(0xFF283954),
        topLeft = Offset(bayL, top),
        size = Size(bayW, h),
        cornerRadius = CornerRadius(fx(10f), fy(10f)),
        style = Stroke(width = fx(if (u.unitType == RackUnitType.FIREWALL) 2.2f else 1.4f))
    )

    // Mounting Screws on left & right rack ears
    val earOffset = fx(13f)
    listOf(top + fy(16f), top + h - fy(16f)).forEach { syPos ->
        drawCircle(Color(0xFF475569), radius = fx(4.5f), center = Offset(bayL + earOffset, syPos))
        drawCircle(Color(0xFF475569), radius = fx(4.5f), center = Offset(bayL + bayW - earOffset, syPos))
    }

    // Special full-width layouts for Cable Organizer & Blank Spacer
    if (u.unitType == RackUnitType.CABLE_ORGANIZER) {
        val ductX0 = bayL + fx(36f)
        val ductX1 = bayL + bayW - fx(36f)
        val ductTop = top + fy(12f)
        val ductH = h - fy(24f)
        drawRoundRect(
            color = Color(0xFF070B12),
            topLeft = Offset(ductX0, ductTop),
            size = Size(ductX1 - ductX0, ductH),
            cornerRadius = CornerRadius(fx(6f), fy(6f))
        )
        // Finger slots
        val slotCount = 26
        val step = (ductX1 - ductX0 - fx(16f)) / slotCount
        for (i in 0 until slotCount) {
            val sx0 = ductX0 + fx(10f) + i * step
            drawRoundRect(
                color = Color(0xFF1A2538),
                topLeft = Offset(sx0, ductTop + fy(5f)),
                size = Size(step * 0.56f, ductH - fy(10f)),
                cornerRadius = CornerRadius(fx(3f), fy(3f))
            )
        }
        drawCrispText(
            textMeasurer = textMeasurer,
            text = "${u.name.uppercase()} · ${u.modelHint.ifBlank { "ORDENADOR DE CABLES 1U" }.uppercase()}",
            topLeft = Offset(bayL + bayW * 0.30f, top + h * 0.34f),
            maxWidth = bayW * 0.45f,
            fontSizePx = fy(13f),
            color = Color(0xFF64748B),
            bold = true,
            mono = true
        )
        return
    }

    if (u.unitType == RackUnitType.BLANK_SPACER) {
        drawCrispText(
            textMeasurer = textMeasurer,
            text = "${u.name.uppercase()} · ESPACIO LIBRE / TAPA CIEGA",
            topLeft = Offset(bayL + bayW * 0.34f, top + h * 0.36f),
            maxWidth = bayW * 0.40f,
            fontSizePx = fy(13f),
            color = Color(0xFF475569),
            bold = true,
            mono = true
        )
        return
    }

    // Left Hardware Badge Plate
    val badgeL = bayL + fx(26f)
    val badgeW = fx(182f)
    val badgeT = top + fy(14f)
    val badgeH = h - fy(28f)
    drawRoundRect(
        color = Color(0xFF090E18),
        topLeft = Offset(badgeL, badgeT),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(fx(8f), fy(8f))
    )
    drawRoundRect(
        color = unitAccent.copy(alpha = 0.45f),
        topLeft = Offset(badgeL, badgeT),
        size = Size(badgeW, badgeH),
        cornerRadius = CornerRadius(fx(8f), fy(8f)),
        style = Stroke(width = fx(1.3f))
    )

    // Type tag pill inside badge
    drawCrispText(
        textMeasurer = textMeasurer,
        text = u.name.ifBlank { u.unitType.labelEs },
        topLeft = Offset(badgeL + fx(12f), badgeT + fy(10f)),
        maxWidth = badgeW - fx(22f),
        fontSizePx = fy(17f),
        color = unitAccent,
        bold = true,
        mono = true
    )

    val specLine = u.modelHint.ifBlank {
        buildString {
            append(u.unitType.labelEs)
            if (u.portCount > 0) append(" · ${u.portCount}P")
            if (u.sfpCount > 0) append("+${u.sfpCount}SFP")
        }
    }
    drawCrispText(
        textMeasurer = textMeasurer,
        text = specLine,
        topLeft = Offset(badgeL + fx(12f), badgeT + fy(34f)),
        maxWidth = badgeW - fx(22f),
        fontSizePx = fy(11.5f),
        color = Color(0xFF94A3B8),
        bold = false,
        mono = false
    )

    // Mini status LEDs on left badge bottom
    if (badgeH > fy(66f)) {
        val ledY = badgeT + badgeH - fy(16f)
        val leds = when (u.unitType) {
            RackUnitType.FIREWALL -> listOf("PWR" to Color(0xFF10B981), "HA" to Color(0xFF38BDF8), "VPN" to Color(0xFFF59E0B))
            RackUnitType.SWITCH -> listOf("PWR" to Color(0xFF10B981), "SYS" to Color(0xFF10B981), if (u.hasPoe) "PoE" to Color(0xFFF59E0B) else "LNK" to Color(0xFF38BDF8))
            RackUnitType.UPS -> listOf("BAT" to Color(0xFF10B981), "INV" to Color(0xFF38BDF8))
            else -> listOf("PWR" to Color(0xFF10B981))
        }
        leds.forEachIndexed { idx, (lbl, col) ->
            val lx = badgeL + fx(16f + idx * 54f)
            drawCircle(col, radius = fx(3.6f), center = Offset(lx, ledY))
            drawCrispText(
                textMeasurer = textMeasurer,
                text = lbl,
                topLeft = Offset(lx + fx(7f), ledY - fy(7f)),
                maxWidth = fx(40f),
                fontSizePx = fy(10f),
                color = Color(0xFFCBD5E1),
                bold = true,
                mono = true
            )
        }
    }

    // Special right-bay graphic for UPS or NVR without many ports
    if (u.unitType == RackUnitType.UPS) {
        val panelX = badgeL + badgeW + fx(26f)
        val panelW = bayL + bayW - fx(28f) - panelX
        drawRoundRect(
            color = Color(0xFF090E18),
            topLeft = Offset(panelX, badgeT + fy(10f)),
            size = Size(panelW, badgeH - fy(20f)),
            cornerRadius = CornerRadius(fx(8f), fy(8f))
        )
        drawCrispText(
            textMeasurer = textMeasurer,
            text = "UPS RESPALDO ELÉCTRICO · BATERÍA ACTIVA 100%",
            topLeft = Offset(panelX + fx(20f), badgeT + badgeH * 0.38f),
            maxWidth = panelW - fx(36f),
            fontSizePx = fy(14f),
            color = Color(0xFF10B981),
            bold = true,
            mono = true
        )
        return
    }

    if (u.unitType == RackUnitType.NVR_SERVER) {
        val bayStart = badgeL + badgeW + fx(24f)
        val driveBayW = fx(420f)
        for (d in 0..3) {
            val dx = bayStart + d * (driveBayW / 4f)
            drawRoundRect(
                color = Color(0xFF080D17),
                topLeft = Offset(dx, badgeT + fy(8f)),
                size = Size((driveBayW / 4f) - fx(10f), badgeH - fy(16f)),
                cornerRadius = CornerRadius(fx(6f), fy(6f))
            )
            drawCircle(Color(0xFF38BDF8), radius = fx(3f), center = Offset(dx + fx(14f), badgeT + fy(24f)))
        }
    }

    // Draw every interactive port slot in this unit
    ug.slots.forEach { slot ->
        val port = portsByUnitSlot["${u.id}:${slot.slotIndex}"]
        drawPortSlot(
            unit = u,
            slot = slot,
            port = port,
            sx = sx,
            sy = sy,
            isSelected = port != null && port.id == selectedPortId,
            activeFilter = activeFilter,
            colorBy = colorBy,
            showLabels = showLabels,
            pulseAlpha = pulseAlpha,
            zoom = zoom,
            textMeasurer = textMeasurer
        )
    }
}

private fun DrawScope.drawPortSlot(
    unit: RackUnitItem,
    slot: SchematicPortSlotRect,
    port: PortItem?,
    sx: Float,
    sy: Float,
    isSelected: Boolean,
    activeFilter: PortFilter,
    colorBy: ColorByMode,
    showLabels: Boolean,
    pulseAlpha: Float,
    zoom: Float,
    textMeasurer: TextMeasurer
) {
    fun fx(v: Float) = v * sx
    fun fy(v: Float) = v * sy

    val left = fx(slot.left)
    val top = fy(slot.top)
    val w = fx(slot.width)
    val h = fy(slot.height)

    val statusKey = port?.status ?: PortStatus.RESERVED.key
    val isMatch = port == null || activeFilter.key == null || statusKey.equals(activeFilter.key, true)
    val dimAlpha = if (isMatch) 1f else 0.2f

    val semanticColor = when {
        port == null -> Color(0xFF475569)
        colorBy == ColorByMode.VLAN -> vlanColor(port.vlan)
        colorBy == ColorByMode.AREA -> if (port.office.isNotBlank()) areaColor(port.office) else Color(0xFF475569)
        else -> statusColor(port.status)
    }

    val isFirewall = unit.unitType == RackUnitType.FIREWALL
    val isPdu = unit.unitType == RackUnitType.PDU
    val isAssignedOrActive = port != null && (
        port.status == PortStatus.ACTIVE.key ||
            port.status == PortStatus.TRUNK.key ||
            port.status == PortStatus.DOWN.key ||
            port.office.isNotBlank() ||
            port.ip.isNotBlank()
        )

    // Port Outer Bezel
    val borderColor = when {
        isSelected -> Color.White
        isFirewall && port?.label?.startsWith("WAN", true) == true -> Color(0xFFF59E0B)
        isFirewall && port?.label?.equals("DMZ", true) == true -> Color(0xFF06B6D4)
        slot.isSfp -> if (isAssignedOrActive) semanticColor else Color(0xFF475569)
        isAssignedOrActive -> semanticColor
        else -> Color(0xFF334155)
    }

    drawRoundRect(
        color = Color(0xFF060A12).copy(alpha = dimAlpha),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(fx(4f), fy(4f))
    )
    drawRoundRect(
        color = borderColor.copy(alpha = if (isSelected) 1f else 0.88f * dimAlpha),
        topLeft = Offset(left, top),
        size = Size(w, h),
        cornerRadius = CornerRadius(fx(4f), fy(4f)),
        style = Stroke(width = fx(if (isSelected) 2.8f else 1.5f))
    )

    // Inner Graphic (PDU Outlet vs SFP Twin Transceiver vs RJ45 Plug/Pins)
    val inPad = fx(3.5f)
    if (isPdu) {
        // 3-prong IEC/NEMA power socket detail
        val cx = left + w / 2f
        val cy = top + h / 2f
        drawRect(Color(0xFF94A3B8).copy(alpha = dimAlpha), Offset(cx - fx(8f), cy - fy(6f)), Size(fx(3f), fy(8f)))
        drawRect(Color(0xFF94A3B8).copy(alpha = dimAlpha), Offset(cx + fx(5f), cy - fy(6f)), Size(fx(3f), fy(8f)))
        drawRect(Color(0xFF94A3B8).copy(alpha = dimAlpha), Offset(cx - fx(2f), cy + fy(3f)), Size(fx(4f), fy(6f)))
    } else if (slot.isSfp) {
        // Twin LC SFP+ socket
        val halfW = (w - inPad * 3f) / 2f
        val innerH = h - inPad * 2f
        val sfpFill = if (isAssignedOrActive) semanticColor.copy(alpha = 0.72f * dimAlpha) else Color(0xFF1E293B).copy(alpha = dimAlpha)
        drawRoundRect(sfpFill, Offset(left + inPad, top + inPad), Size(halfW, innerH), CornerRadius(fx(2f), fy(2f)))
        drawRoundRect(sfpFill, Offset(left + inPad * 2f + halfW, top + inPad), Size(halfW, innerH), CornerRadius(fx(2f), fy(2f)))
    } else {
        // RJ45 jack: colored plug boot if occupied, or dark cavity + gold pins if empty
        if (isAssignedOrActive) {
            drawRoundRect(
                color = semanticColor.copy(alpha = 0.65f * dimAlpha),
                topLeft = Offset(left + inPad, top + inPad),
                size = Size((w - inPad * 2f).coerceAtLeast(2f), (h - inPad * 2f).coerceAtLeast(2f)),
                cornerRadius = CornerRadius(fx(2.5f), fy(2.5f))
            )
            //RJ45 clip tab highlight
            drawRect(
                color = Color.White.copy(alpha = 0.45f * dimAlpha),
                topLeft = Offset(left + w * 0.34f, top + inPad),
                size = Size(w * 0.32f, fy(3.5f))
            )
        } else {
            // Gold contact pins inside empty RJ45 jack
            val pinW = (w * 0.54f) / 5f
            val pinX0 = left + w * 0.23f
            for (p in 0..3) {
                drawRect(
                    color = Color(0xFFEAB308).copy(alpha = 0.65f * dimAlpha),
                    topLeft = Offset(pinX0 + p * pinW * 1.25f, top + inPad),
                    size = Size(pinW * 0.7f, fy(5.5f))
                )
            }
        }
    }

    // Selected pulse halo
    if (isSelected) {
        drawRoundRect(
            color = Color(0xFF38BDF8).copy(alpha = pulseAlpha),
            topLeft = Offset(left - fx(3.5f), top - fy(3.5f)),
            size = Size(w + fx(7f), h + fy(7f)),
            cornerRadius = CornerRadius(fx(6f), fy(6f)),
            style = Stroke(width = fx(2.6f))
        )
    }

    // Activity LED dot above the port
    val ledCol = when (statusKey.lowercase()) {
        PortStatus.ACTIVE.key -> Color(0xFF10B981)
        PortStatus.TRUNK.key -> Color(0xFFF59E0B)
        PortStatus.DOWN.key -> Color(0xFFEF4444)
        else -> Color(0xFF334155)
    }
    drawCircle(
        color = ledCol.copy(alpha = dimAlpha),
        radius = fx(2.5f),
        center = Offset(left + fx(3.5f), top - fy(5.5f))
    )

    // Port Label above port (compact)
    if (showLabels) {
        val rawLabel = port?.label ?: "${slot.slotIndex + 1}"
        val shortLabel = if (rawLabel.startsWith("P", true) && rawLabel.length <= 3) {
            rawLabel.removePrefix("P").removePrefix("p")
        } else {
            rawLabel.take(5)
        }
        drawCrispText(
            textMeasurer = textMeasurer,
            text = shortLabel,
            topLeft = Offset(left + fx(8f), top - fy(12.5f)),
            maxWidth = (w - fx(4f)).coerceAtLeast(fx(14f)),
            fontSizePx = fy(8.8f),
            color = if (isSelected) Color.White else Color(0xFFCBD5E1).copy(alpha = dimAlpha),
            bold = true,
            mono = true
        )

        // Show assigned Area / Punto de Red (e.g. "Farm.") or last IP octet below/inside when zoomed or sparse
        val areaText = port?.office?.trim().orEmpty()
        val ipTail = port?.ip?.trim()?.substringAfterLast('.')?.takeIf { port.ip.contains('.') }.orEmpty()
        val hintText = when {
            areaText.isNotEmpty() && (zoom >= 1.25f || w >= fx(32f)) -> areaText.take(6)
            ipTail.isNotEmpty() && zoom >= 1.45f -> ".$ipTail"
            else -> ""
        }
        if (hintText.isNotEmpty()) {
            drawCrispText(
                textMeasurer = textMeasurer,
                text = hintText,
                topLeft = Offset(left, top + h + fy(1.5f)),
                maxWidth = (w + fx(8f)).coerceAtLeast(fx(22f)),
                fontSizePx = fy(7.6f),
                color = if (areaText.isNotEmpty()) areaColor(areaText).copy(alpha = dimAlpha) else Color(0xFF94A3B8),
                bold = true,
                mono = false
            )
        }
    }
}

private fun DrawScope.drawCrispText(
    textMeasurer: TextMeasurer,
    text: String,
    topLeft: Offset,
    maxWidth: Float,
    fontSizePx: Float,
    color: Color,
    bold: Boolean,
    mono: Boolean
) {
    if (text.isBlank() || maxWidth <= 2f || fontSizePx <= 1f) return
    val measured = textMeasurer.measure(
        text = text,
        style = TextStyle(
            color = color,
            fontSize = fontSizePx.toSp(),
            fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
        ),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        constraints = Constraints(maxWidth = maxWidth.roundToInt().coerceAtLeast(1))
    )
    drawText(
        textLayoutResult = measured,
        topLeft = topLeft
    )
}

@Composable
private fun ZoomMiniBtn(label: String, onClick: () -> Unit) {
    val kc = LocalKraisColors.current
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(kc.bgElevated)
            .clickable(onClick = onClick)
            .padding(horizontal = 9.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = kc.textPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}
