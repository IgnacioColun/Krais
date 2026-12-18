package cl.krais.racklens.ui.components

import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.OpenWith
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import cl.krais.racklens.R
import cl.krais.racklens.data.model.ColorByMode
import cl.krais.racklens.data.model.MatrixConfig
import cl.krais.racklens.data.model.MatrixGenerator
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.ui.EditorTool
import cl.krais.racklens.ui.PortFilter
import cl.krais.racklens.ui.theme.LocalKraisColors
import cl.krais.racklens.ui.theme.statusColor
import cl.krais.racklens.ui.theme.vlanColor
import coil.compose.AsyncImage
import java.io.File
import kotlin.math.roundToInt

@Composable
fun InteractiveRackCanvas(
    rack: RackItem,
    selectedPortId: String?,
    activeFilter: PortFilter,
    colorBy: ColorByMode,
    showLabels: Boolean,
    isEditorMode: Boolean,
    editorTool: EditorTool,
    matrixConfig: MatrixConfig,
    focusCounter: Int,
    onSelectPort: (PortItem) -> Unit,
    onPlacePortAt: (Float, Float) -> Unit,
    onUpdateMatrixBox: ((MatrixConfig) -> MatrixConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val kc = LocalKraisColors.current
    val density = LocalDensity.current

    val imgDimensions = remember(rack.imagePath) {
        when (rack.imagePath) {
            "demo:mdf" -> 1200f to 820f
            "demo:idf" -> 1200f to 620f
            else -> {
                val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(rack.imagePath, opts)
                if (opts.outWidth > 0 && opts.outHeight > 0) {
                    opts.outWidth.toFloat() to opts.outHeight.toFloat()
                } else {
                    1200f to 900f
                }
            }
        }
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
        val padPx = with(density) { 12.dp.toPx() }
        val imgW = imgDimensions.first
        val imgH = imgDimensions.second
        val fitScale = minOf((vpW - padPx * 2) / imgW, (vpH - padPx * 2) / imgH).coerceAtLeast(0.05f)
        val baseW = imgW * fitScale
        val baseH = imgH * fitScale

        var zoom by remember(rack.id) { mutableFloatStateOf(1f) }
        var offsetX by remember(rack.id) { mutableFloatStateOf((vpW - baseW) / 2f) }
        var offsetY by remember(rack.id) { mutableFloatStateOf((vpH - baseH) / 2f) }

        fun resetFit() {
            zoom = 1f
            offsetX = (vpW - baseW) / 2f
            offsetY = (vpH - baseH) / 2f
        }

        fun clampOffsets(z: Float, ox: Float, oy: Float): Pair<Float, Float> {
            val sw = baseW * z
            val sh = baseH * z
            val margin = 90f
            val nx = if (sw <= vpW) (vpW - sw) / 2f else ox.coerceIn(vpW - sw - margin, margin)
            val ny = if (sh <= vpH) (vpH - sh) / 2f else oy.coerceIn(vpH - sh - margin, margin)
            return nx to ny
        }

        LaunchedEffect(focusCounter) {
            if (focusCounter > 0 && selectedPortId != null) {
                val p = rack.ports.firstOrNull { it.id == selectedPortId } ?: return@LaunchedEffect
                val targetZ = zoom.coerceAtLeast(2.3f)
                val cx = ((p.x + p.w / 2f) / 100f) * baseW * targetZ
                val cy = ((p.y + p.h / 2f) / 100f) * baseH * targetZ
                zoom = targetZ
                val (cxClamped, cyClamped) = clampOffsets(targetZ, vpW * 0.5f - cx, vpH * 0.34f - cy)
                offsetX = cxClamped
                offsetY = cyClamped
            }
        }

        // Background technical grid
        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 28.dp.toPx()
            val gridColor = kc.textMuted.copy(alpha = 0.06f)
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

        val matrixSlots = remember(isEditorMode, editorTool, matrixConfig) {
            if (isEditorMode && editorTool == EditorTool.MATRIX) {
                MatrixGenerator.computeSlots(matrixConfig)
            } else {
                emptyList()
            }
        }

        // Interactive Transform & Tap Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(rack.id, isEditorMode, editorTool, rack.ports) {
                    detectTransformGestures { centroid, pan, gestureZoom, _ ->
                        val prevZ = zoom
                        val nextZ = (prevZ * gestureZoom).coerceIn(0.75f, 6f)
                        val ratio = nextZ / prevZ
                        val nx = centroid.x - (centroid.x - offsetX) * ratio + pan.x
                        val ny = centroid.y - (centroid.y - offsetY) * ratio + pan.y
                        val (cx, cy) = clampOffsets(nextZ, nx, ny)
                        zoom = nextZ
                        offsetX = cx
                        offsetY = cy
                    }
                }
                .pointerInput(rack.id, isEditorMode, editorTool, rack.ports) {
                    detectTapGestures(
                        onDoubleTap = { tap ->
                            if (zoom > 1.35f) {
                                resetFit()
                            } else {
                                val nextZ = 2.4f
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
                                if (isEditorMode && editorTool == EditorTool.PLACE) {
                                    onPlacePortAt(pctX, pctY)
                                } else {
                                    val hitPad = 0.8f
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
                        }
                    )
                }
        ) {
            val baseWDp = with(density) { baseW.toDp() }
            val baseHDp = with(density) { baseH.toDp() }

            // Transformed Stage
            Box(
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
                when (rack.imagePath) {
                    "demo:mdf" -> Image(
                        painter = painterResource(R.drawable.demo_rack_mdf),
                        contentDescription = rack.name,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                    )
                    "demo:idf" -> Image(
                        painter = painterResource(R.drawable.demo_rack_idf),
                        contentDescription = rack.name,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                    )
                    else -> AsyncImage(
                        model = File(rack.imagePath),
                        contentDescription = rack.name,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(8.dp))
                    )
                }

                // Vector Port Hotspots Overlay
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val w = size.width
                    val h = size.height
                    rack.ports.forEach { port ->
                        val isMatch = activeFilter.key == null || port.status.equals(activeFilter.key, true)
                        val isSelected = port.id == selectedPortId
                        val baseColor = if (colorBy == ColorByMode.VLAN) {
                            vlanColor(port.vlan)
                        } else {
                            statusColor(port.status)
                        }
                        val alpha = if (isMatch) 1f else 0.16f
                        val rx = (port.x / 100f) * w
                        val ry = (port.y / 100f) * h
                        val rw = (port.w / 100f) * w
                        val rh = (port.h / 100f) * h

                        drawRoundRect(
                            color = baseColor.copy(alpha = if (isSelected) 0.34f else 0.16f * alpha),
                            topLeft = Offset(rx, ry),
                            size = Size(rw, rh),
                            cornerRadius = CornerRadius(4f, 4f)
                        )
                        drawRoundRect(
                            color = if (isSelected) Color.White else baseColor.copy(alpha = alpha),
                            topLeft = Offset(rx, ry),
                            size = Size(rw, rh),
                            cornerRadius = CornerRadius(4f, 4f),
                            style = Stroke(width = if (isSelected) 3.2f else 1.8f)
                        )
                        if (isSelected) {
                            drawRoundRect(
                                color = kc.accent.copy(alpha = pulseAlpha),
                                topLeft = Offset(rx - 3f, ry - 3f),
                                size = Size(rw + 6f, rh + 6f),
                                cornerRadius = CornerRadius(6f, 6f),
                                style = Stroke(width = 3.5f)
                            )
                        }
                    }

                    // Matrix Strip Preview Overlay
                    if (isEditorMode && editorTool == EditorTool.MATRIX) {
                        val bx = (matrixConfig.boxX / 100f) * w
                        val by = (matrixConfig.boxY / 100f) * h
                        val bw = (matrixConfig.boxW / 100f) * w
                        val bh = (matrixConfig.boxH / 100f) * h

                        drawRoundRect(
                            color = kc.accent.copy(alpha = 0.14f),
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(6f, 6f)
                        )
                        drawRoundRect(
                            color = kc.accent,
                            topLeft = Offset(bx, by),
                            size = Size(bw, bh),
                            cornerRadius = CornerRadius(6f, 6f),
                            style = Stroke(
                                width = 2.5f,
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 6f))
                            )
                        )

                        matrixSlots.forEach { s ->
                            val sx = (s.x / 100f) * w
                            val sy = (s.y / 100f) * h
                            val sw = (s.w / 100f) * w
                            val sh = (s.h / 100f) * h
                            drawRoundRect(
                                color = kc.emerald.copy(alpha = 0.28f),
                                topLeft = Offset(sx, sy),
                                size = Size(sw, sh),
                                cornerRadius = CornerRadius(3f, 3f)
                            )
                            drawRoundRect(
                                color = kc.accent,
                                topLeft = Offset(sx, sy),
                                size = Size(sw, sh),
                                cornerRadius = CornerRadius(3f, 3f),
                                style = Stroke(width = 1.4f)
                            )
                        }
                    }
                }

                // Crisp Port Tag Badges (only when zoomed enough or selected to keep photo clean)
                if (showLabels) {
                    rack.ports.forEach { port ->
                        val isSelected = port.id == selectedPortId
                        if (zoom >= 1.15f || isSelected) {
                            val cxPx = ((port.x + port.w / 2f) / 100f) * baseW
                            val bottomPx = ((port.y + port.h) / 100f) * baseH
                            val shortNum = Regex("(\\d+)$").find(port.label)?.value
                            val displayLabel = if (isSelected) {
                                port.label
                            } else if (port.label.length > 5 && shortNum != null) {
                                shortNum
                            } else {
                                port.label
                            }

                            Box(
                                modifier = Modifier
                                    .offset {
                                        IntOffset(
                                            x = (cxPx - with(density) { 18.dp.toPx() }).roundToInt(),
                                            y = (bottomPx - with(density) { 2.dp.toPx() }).roundToInt()
                                        )
                                    }
                                    .background(
                                        color = if (isSelected) Color(0xFF020617) else Color(0xE6070B13),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .border(
                                        width = 0.8.dp,
                                        color = if (isSelected) kc.accent else Color.White.copy(alpha = 0.22f),
                                        shape = RoundedCornerShape(4.dp)
                                    )
                                    .padding(horizontal = 3.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = displayLabel,
                                    color = Color.White,
                                    fontSize = if (isSelected) 8.sp else 6.sp,
                                    fontFamily = FontFamily.Monospace,
                                    fontWeight = FontWeight.Bold,
                                    lineHeight = 8.sp
                                )
                            }
                        }
                    }
                }
            }

            // Touch Drag Handles for Matrix Generator (positioned in screen coordinates!)
            if (isEditorMode && editorTool == EditorTool.MATRIX) {
                val mxScreen = offsetX + (matrixConfig.boxX / 100f) * baseW * zoom
                val myScreen = offsetY + (matrixConfig.boxY / 100f) * baseH * zoom
                val mwScreen = (matrixConfig.boxW / 100f) * baseW * zoom
                val mhScreen = (matrixConfig.boxH / 100f) * baseH * zoom

                // Center Move Handle
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (mxScreen + mwScreen / 2f - with(density) { 22.dp.toPx() }).roundToInt(),
                                (myScreen - with(density) { 30.dp.toPx() }).roundToInt()
                            )
                        }
                        .clip(RoundedCornerShape(999.dp))
                        .background(kc.accent)
                        .pointerInput(zoom, baseW, baseH) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val dxPct = (drag.x / (baseW * zoom)) * 100f
                                val dyPct = (drag.y / (baseH * zoom)) * 100f
                                onUpdateMatrixBox { cfg ->
                                    cfg.copy(
                                        boxX = (cfg.boxX + dxPct).coerceIn(0f, 100f - cfg.boxW),
                                        boxY = (cfg.boxY + dyPct).coerceIn(0f, 100f - cfg.boxH)
                                    )
                                }
                            }
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            Icons.Default.OpenWith,
                            contentDescription = null,
                            tint = Color(0xFF04131F),
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            "Mover Tira",
                            color = Color(0xFF04131F),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.ExtraBold
                        )
                    }
                }

                // Bottom-Right Resize Handle
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (mxScreen + mwScreen - with(density) { 14.dp.toPx() }).roundToInt(),
                                (myScreen + mhScreen - with(density) { 14.dp.toPx() }).roundToInt()
                            )
                        }
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(kc.emerald)
                        .border(2.dp, Color.White, CircleShape)
                        .pointerInput(zoom, baseW, baseH) {
                            detectDragGestures { change, drag ->
                                change.consume()
                                val dxPct = (drag.x / (baseW * zoom)) * 100f
                                val dyPct = (drag.y / (baseH * zoom)) * 100f
                                onUpdateMatrixBox { cfg ->
                                    cfg.copy(
                                        boxW = (cfg.boxW + dxPct).coerceIn(8f, 100f - cfg.boxX),
                                        boxH = (cfg.boxH + dyPct).coerceIn(4f, 100f - cfg.boxY)
                                    )
                                }
                            }
                        }
                )
            }
        }

        // Bottom Floating Rack Summary & Zoom Bar
        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                color = kc.bgSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, kc.border),
                modifier = Modifier.widthIn(max = 185.dp)
            ) {
                Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
                    Text(
                        text = rack.name,
                        color = kc.textPrimary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val activeCnt = rack.ports.count { it.status == "active" }
                    val downCnt = rack.ports.count { it.status == "down" }
                    Text(
                        text = "${rack.location} · $activeCnt act" + if (downCnt > 0) " · $downCnt caídos" else "",
                        color = kc.textMuted,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Surface(
                color = kc.bgSurface.copy(alpha = 0.92f),
                shape = RoundedCornerShape(12.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, kc.border)
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ZoomMiniBtn("−") {
                        val nz = (zoom / 1.25f).coerceIn(0.75f, 6f)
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
                        val nz = (zoom * 1.25f).coerceIn(0.75f, 6f)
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
