package cl.krais.racklens.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.math.ceil

enum class PortStatus(val key: String, val labelEs: String) {
    ACTIVE("active", "Activo"),
    DOWN("down", "Caído"),
    TRUNK("trunk", "Trunk"),
    RESERVED("reserved", "Libre");

    companion object {
        fun fromKey(raw: String?): PortStatus =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: RESERVED
    }
}

enum class PortType(val key: String, val labelEs: String) {
    RJ45("rj45", "RJ45 Ethernet"),
    SFP("sfp", "SFP / Fibra"),
    CONSOLE("console", "Consola"),
    POWER("power", "Energía / PDU");

    companion object {
        fun fromKey(raw: String?): PortType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) } ?: RJ45
    }
}

enum class ColorByMode { STATUS, VLAN, AREA }

enum class AppThemeMode { DARK_NOC, DAYLIGHT }

enum class MatrixLayout(val labelEs: String) {
    ONE_ROW("1 fila horizontal"),
    TWO_ROWS_ZIGZAG("2 filas alternadas (1,2 / 3,4)"),
    TWO_ROWS_SEQ("2 filas seguidas");

    companion object {
        fun fromName(raw: String?): MatrixLayout =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TWO_ROWS_ZIGZAG
    }
}

enum class RackUnitType(
    val key: String,
    val labelEs: String,
    val defaultUHeight: Int,
    val supportsPorts: Boolean,
    val defaultPorts: Int
) {
    PATCH_PANEL("patch_panel", "Patch Panel", 1, true, 24),
    SWITCH("switch", "Switch", 1, true, 24),
    FIREWALL("firewall", "Firewall / Router", 1, true, 8),
    CABLE_ORGANIZER("cable_organizer", "Ordenador Cables", 1, false, 0),
    FIBER_ODF("fiber_odf", "Bandeja Fibra / ODF", 1, true, 12),
    PDU("pdu", "PDU / Energía", 1, true, 6),
    UPS("ups", "UPS / Respaldo", 2, false, 0),
    NVR_SERVER("nvr_server", "NVR / Servidor", 2, true, 2),
    BLANK_SPACER("blank_spacer", "Espacio Libre", 1, false, 0);

    companion object {
        fun fromKey(raw: String?): RackUnitType =
            entries.firstOrNull { it.key.equals(raw, ignoreCase = true) || it.name.equals(raw, ignoreCase = true) }
                ?: SWITCH
    }
}

data class RackUnitItem(
    val id: String,
    val rackId: String,
    val sortOrder: Int,
    val unitType: RackUnitType,
    val name: String,
    val modelHint: String = "",
    val uHeight: Int = unitType.defaultUHeight,
    val portCount: Int = unitType.defaultPorts,
    val sfpCount: Int = 0,
    val layout: MatrixLayout = MatrixLayout.TWO_ROWS_ZIGZAG,
    val blocks: Int = 2,
    val hasPoe: Boolean = false,
    val notes: String = ""
)

data class RackItem(
    val id: String,
    val name: String,
    val code: String,
    val location: String,
    val description: String,
    val nfcTagId: String,
    val imagePath: String,
    val updatedAt: Long,
    val totalU: Int = 12,
    val blueprintSource: String = "Manual",
    val units: List<RackUnitItem> = emptyList(),
    val ports: List<PortItem> = emptyList()
)

data class PortItem(
    val id: String,
    val rackId: String,
    val label: String,
    val deviceGroup: String,
    val type: String,
    val status: String,
    val vlan: String,
    val vlanName: String,
    val ip: String,
    val mac: String,
    val device: String,
    val office: String,
    val cable: String,
    val poe: String,
    val speed: String,
    val linkedPortId: String,
    val notes: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float,
    val unitId: String = "",
    val slotIndex: Int = 0,
    val wallOutlet: String = ""
)

data class KraisSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK_NOC,
    val colorByMode: ColorByMode = ColorByMode.STATUS,
    val showPortLabels: Boolean = true,
    val showPatchCables: Boolean = true,
    val activeRackId: String = "",
    val pingCount: Int = 4,
    val pingTimeoutMs: Int = 1500,
    val allowDemoPingOnDemoRacks: Boolean = false,
    val geminiApiKey: String = ""
)

data class ScannedUnitBlueprint(
    val tempId: String,
    val unitType: RackUnitType,
    val name: String,
    val modelHint: String,
    val uHeight: Int,
    val portCount: Int,
    val sfpCount: Int,
    val layout: MatrixLayout,
    val blocks: Int,
    val hasPoe: Boolean = false,
    val activePortNumbers: Set<Int> = emptySet(),
    val specialPortLabels: Map<Int, String> = emptyMap(),
    val bandTopPct: Float? = null,
    val bandBottomPct: Float? = null,
    val confidence: Float = 0.8f
)

data class ScannedRackBlueprint(
    val suggestedName: String,
    val suggestedCode: String,
    val suggestedTotalU: Int,
    val hasFirewall: Boolean,
    val sourceLabel: String,
    val analysisSummary: String,
    val confidence: Float,
    val units: List<ScannedUnitBlueprint>
)

@Serializable
data class PortBackupDto(
    val id: String,
    val label: String,
    val deviceGroup: String = "",
    val type: String = "rj45",
    val status: String = "active",
    val vlan: String = "0",
    val vlanName: String = "",
    val ip: String = "",
    val mac: String = "",
    val device: String = "",
    val office: String = "",
    val cable: String = "",
    val poe: String = "No",
    val speed: String = "",
    @SerialName("linkedPort") val linkedPort: String = "",
    val notes: String = "",
    val x: Float = 10f,
    val y: Float = 10f,
    val w: Float = 3f,
    val h: Float = 4f,
    val unitId: String = "",
    val slotIndex: Int = 0,
    val wallOutlet: String = ""
)

@Serializable
data class RackUnitBackupDto(
    val id: String,
    val sortOrder: Int = 0,
    val unitType: String = "switch",
    val name: String = "",
    val modelHint: String = "",
    val uHeight: Int = 1,
    val portCount: Int = 24,
    val sfpCount: Int = 0,
    val layout: String = "TWO_ROWS_ZIGZAG",
    val blocks: Int = 2,
    val hasPoe: Boolean = false,
    val notes: String = ""
)

@Serializable
data class RackBackupDto(
    val id: String,
    val name: String,
    val code: String,
    val location: String = "",
    val description: String = "",
    val nfcTagId: String = "",
    val image: String = "",
    val imageBase64: String? = null,
    val totalU: Int = 12,
    val blueprintSource: String = "Manual",
    val units: List<RackUnitBackupDto> = emptyList(),
    val ports: List<PortBackupDto> = emptyList()
)

@Serializable
data class WorkspaceBackupDto(
    val version: String = "2.0.0",
    val app: String = "Krais",
    val updatedAt: String = "",
    val racks: List<RackBackupDto> = emptyList()
)

data class MatrixConfig(
    val count: Int = 24,
    val layout: MatrixLayout = MatrixLayout.TWO_ROWS_ZIGZAG,
    val blocks: Int = 2,
    val prefix: String = "Gi1/0/",
    val startNum: Int = 1,
    val deviceGroup: String = "Switch Nuevo",
    val vlan: String = "10",
    val boxX: Float = 16f,
    val boxY: Float = 32f,
    val boxW: Float = 68f,
    val boxH: Float = 13f
)

data class GeneratedPortSlot(
    val label: String,
    val x: Float,
    val y: Float,
    val w: Float,
    val h: Float
)

object MatrixGenerator {
    fun computeSlots(cfg: MatrixConfig): List<GeneratedPortSlot> {
        val count = cfg.count.coerceIn(1, 48)
        val isTwoRow = cfg.layout != MatrixLayout.ONE_ROW
        val rows = if (isTwoRow) 2 else 1
        val cols = ceil(count / rows.toFloat()).toInt().coerceAtLeast(1)
        val blocks = cfg.blocks.coerceIn(1, cols)
        val blockGapPct = if (blocks > 1) 1.4f else 0f
        val totalGapW = (blocks - 1) * blockGapPct
        val colSpanW = ((cfg.boxW - totalGapW) / cols.toFloat()).coerceAtLeast(0.5f)
        val portW = colSpanW * 0.84f
        val rowGap = if (isTwoRow) cfg.boxH * 0.14f else 0f
        val portH = ((cfg.boxH - rowGap) / rows.toFloat()).coerceAtLeast(0.5f)
        val colsPerBlock = ceil(cols / blocks.toFloat()).toInt().coerceAtLeast(1)

        return (0 until count).map { i ->
            val col: Int
            val row: Int
            when (cfg.layout) {
                MatrixLayout.TWO_ROWS_ZIGZAG -> {
                    col = i / 2
                    row = i % 2
                }
                MatrixLayout.TWO_ROWS_SEQ -> {
                    row = if (i < cols) 0 else 1
                    col = if (row == 0) i else i - cols
                }
                MatrixLayout.ONE_ROW -> {
                    row = 0
                    col = i
                }
            }
            val blkIdx = col / colsPerBlock
            val x = cfg.boxX + col * colSpanW + blkIdx * blockGapPct
            val y = cfg.boxY + row * (portH + rowGap)
            val num = cfg.startNum + i
            val padNum = if (cfg.prefix == "P" && num < 10) "0$num" else "$num"
            GeneratedPortSlot(
                label = "${cfg.prefix}$padNum",
                x = x,
                y = y,
                w = portW,
                h = portH
            )
        }
    }
}

data class SchematicPortSlotRect(
    val slotIndex: Int,
    val isSfp: Boolean,
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val xPct: Float,
    val yPct: Float,
    val wPct: Float,
    val hPct: Float
)

data class SchematicUnitGeometry(
    val unit: RackUnitItem,
    val topY: Float,
    val height: Float,
    val uStart: Int,
    val uEnd: Int,
    val slots: List<SchematicPortSlotRect>
)

data class SchematicRackGeometry(
    val width: Float,
    val height: Float,
    val totalU: Int,
    val headerTop: Float,
    val headerHeight: Float,
    val units: List<SchematicUnitGeometry>,
    val footerTop: Float
)

/**
 * Computes deterministic, crisp CAD-like vector coordinates for a generated rack schematic
 * from its structured units. Guarantees clean spacing, readable labels, and exact touch hitboxes.
 */
object SchematicLayoutEngine {
    const val CANVAS_WIDTH = 1200f
    const val RAIL_WIDTH = 74f
    const val BAY_LEFT = RAIL_WIDTH + 14f
    const val BAY_RIGHT = CANVAS_WIDTH - RAIL_WIDTH - 14f
    const val BAY_WIDTH = BAY_RIGHT - BAY_LEFT
    const val HEADER_TOP = 24f
    const val HEADER_HEIGHT = 64f
    const val UNIT_GAP = 14f
    const val FOOTER_HEIGHT = 48f

    fun computeRackGeometry(units: List<RackUnitItem>, declaredTotalU: Int = 0): SchematicRackGeometry {
        val ordered = units.sortedBy { it.sortOrder }
        val sumU = ordered.sumOf { it.uHeight.coerceAtLeast(1) }.coerceAtLeast(1)
        val totalU = maxOf(declaredTotalU, sumU)

        var cursorY = HEADER_TOP + HEADER_HEIGHT + 16f
        var currentU = totalU
        val unitGeos = mutableListOf<SchematicUnitGeometry>()

        ordered.forEach { unit ->
            val uH = unit.uHeight.coerceAtLeast(1)
            val chassisH = when {
                unit.unitType == RackUnitType.CABLE_ORGANIZER || unit.unitType == RackUnitType.BLANK_SPACER -> 66f
                uH >= 3 -> 196f
                uH == 2 -> 164f
                unit.portCount > 24 -> 142f
                unit.layout != MatrixLayout.ONE_ROW && unit.portCount > 1 -> 132f
                else -> 114f
            }

            val uStart = currentU
            val uEnd = (currentU - uH + 1).coerceAtLeast(1)
            currentU -= uH

            unitGeos += SchematicUnitGeometry(
                unit = unit,
                topY = cursorY,
                height = chassisH,
                uStart = uStart,
                uEnd = uEnd,
                slots = emptyList()
            )
            cursorY += chassisH + UNIT_GAP
        }

        val footerTop = cursorY + 4f
        val totalHeight = (footerTop + FOOTER_HEIGHT + 20f).coerceAtLeast(460f)

        val finalizedUnits = unitGeos.map { ug ->
            ug.copy(slots = computeUnitSlots(ug.unit, ug.topY, ug.height, CANVAS_WIDTH, totalHeight))
        }

        return SchematicRackGeometry(
            width = CANVAS_WIDTH,
            height = totalHeight,
            totalU = totalU,
            headerTop = HEADER_TOP,
            headerHeight = HEADER_HEIGHT,
            units = finalizedUnits,
            footerTop = footerTop
        )
    }

    private fun computeUnitSlots(
        unit: RackUnitItem,
        topY: Float,
        chassisH: Float,
        canvasW: Float,
        canvasH: Float
    ): List<SchematicPortSlotRect> {
        if (!unit.unitType.supportsPorts) return emptyList()
        val mainCount = unit.portCount.coerceIn(0, 48)
        val sfpCount = unit.sfpCount.coerceIn(0, 8)
        if (mainCount == 0 && sfpCount == 0) return emptyList()

        val badgeRight = BAY_LEFT + 208f
        val areaLeft = badgeRight + 22f
        val areaRight = BAY_RIGHT - 24f
        val areaWidth = (areaRight - areaLeft).coerceAtLeast(120f)
        val padY = 20f
        val innerTop = topY + padY
        val innerH = (chassisH - padY * 2f).coerceAtLeast(36f)

        val slots = mutableListOf<SchematicPortSlotRect>()

        val sfpReserveW = if (sfpCount > 0) {
            val sfpCols = if (sfpCount > 4) ceil(sfpCount / 2f).toInt() else sfpCount
            (sfpCols * 48f + 22f).coerceAtMost(areaWidth * 0.34f)
        } else {
            0f
        }
        val mainAreaW = (areaWidth - sfpReserveW).coerceAtLeast(80f)

        if (mainCount > 0) {
            val isTwoRow = unit.layout != MatrixLayout.ONE_ROW && mainCount > 1
            val rows = if (isTwoRow) 2 else 1
            val cols = ceil(mainCount / rows.toFloat()).toInt().coerceAtLeast(1)
            val blocks = unit.blocks.coerceIn(1, cols)
            val blockGap = if (blocks > 1) 16f else 0f
            val totalBlockGap = (blocks - 1) * blockGap
            val colSpan = ((mainAreaW - totalBlockGap) / cols.toFloat()).coerceAtLeast(12f)
            val maxSlotW = when {
                unit.unitType == RackUnitType.PDU -> 76f
                cols <= 8 -> 54f
                cols <= 12 -> 44f
                else -> 34f
            }
            val slotW = (colSpan * 0.80f).coerceIn(10f, maxSlotW)
            val rowGap = if (isTwoRow) 16f else 0f
            val slotH = ((innerH - rowGap) / rows.toFloat()).coerceIn(18f, if (isTwoRow) 42f else 52f)
            val blockTotalH = rows * slotH + rowGap
            val startY = innerTop + ((innerH - blockTotalH) / 2f).coerceAtLeast(0f)
            val colsPerBlock = ceil(cols / blocks.toFloat()).toInt().coerceAtLeast(1)

            // Center main ports slightly inside mainAreaW if sparse
            val usedSpanW = cols * colSpan + totalBlockGap
            val startX = areaLeft + ((mainAreaW - usedSpanW).coerceAtLeast(0f) * 0.15f)

            for (i in 0 until mainCount) {
                val col: Int
                val row: Int
                when (unit.layout) {
                    MatrixLayout.TWO_ROWS_ZIGZAG -> {
                        col = i / 2
                        row = i % 2
                    }
                    MatrixLayout.TWO_ROWS_SEQ -> {
                        row = if (i < cols) 0 else 1
                        col = if (row == 0) i else i - cols
                    }
                    MatrixLayout.ONE_ROW -> {
                        row = 0
                        col = i
                    }
                }
                val blkIdx = col / colsPerBlock
                val left = startX + col * colSpan + blkIdx * blockGap + (colSpan - slotW) / 2f
                val top = startY + row * (slotH + rowGap)
                slots += SchematicPortSlotRect(
                    slotIndex = i,
                    isSfp = false,
                    left = left,
                    top = top,
                    width = slotW,
                    height = slotH,
                    xPct = (left / canvasW) * 100f,
                    yPct = (top / canvasH) * 100f,
                    wPct = (slotW / canvasW) * 100f,
                    hPct = (slotH / canvasH) * 100f
                )
            }
        }

        if (sfpCount > 0) {
            val sfpLeftBase = areaLeft + mainAreaW + 14f
            val sfpRows = if (sfpCount > 4) 2 else 1
            val sfpCols = ceil(sfpCount / sfpRows.toFloat()).toInt().coerceAtLeast(1)
            val sfpSpanW = ((areaRight - sfpLeftBase) / sfpCols.toFloat()).coerceAtLeast(24f)
            val sfpW = (sfpSpanW * 0.82f).coerceIn(18f, 44f)
            val sfpRowGap = if (sfpRows > 1) 14f else 0f
            val sfpH = ((innerH - sfpRowGap) / sfpRows.toFloat()).coerceIn(22f, if (sfpRows > 1) 40f else 48f)
            val sfpStartY = innerTop + ((innerH - (sfpRows * sfpH + sfpRowGap)) / 2f).coerceAtLeast(0f)

            for (s in 0 until sfpCount) {
                val r = if (sfpRows == 2) s % 2 else 0
                val c = if (sfpRows == 2) s / 2 else s
                val left = sfpLeftBase + c * sfpSpanW + (sfpSpanW - sfpW) / 2f
                val top = sfpStartY + r * (sfpH + sfpRowGap)
                slots += SchematicPortSlotRect(
                    slotIndex = mainCount + s,
                    isSfp = true,
                    left = left,
                    top = top,
                    width = sfpW,
                    height = sfpH,
                    xPct = (left / canvasW) * 100f,
                    yPct = (top / canvasH) * 100f,
                    wPct = (sfpW / canvasW) * 100f,
                    hPct = (sfpH / canvasH) * 100f
                )
            }
        }

        return slots
    }

    /**
     * Generates or reconciles PortItems for all units of a rack, keeping existing port metadata
     * matched by (unitId, slotIndex) and syncing geometric coordinates from SchematicLayoutEngine.
     */
    fun buildPortsForUnits(
        rackId: String,
        units: List<RackUnitItem>,
        existingPorts: List<PortItem> = emptyList(),
        activeSlotsByUnitId: Map<String, Set<Int>> = emptyMap(),
        specialLabelsByUnitId: Map<String, Map<Int, String>> = emptyMap()
    ): List<PortItem> {
        val ordered = units.sortedBy { it.sortOrder }
        val geo = computeRackGeometry(ordered)
        val existingByUnitSlot = existingPorts.associateBy { "${it.unitId}:${it.slotIndex}" }
        val result = mutableListOf<PortItem>()

        geo.units.forEach { ug ->
            val u = ug.unit
            if (!u.unitType.supportsPorts) return@forEach
            val activeSet = activeSlotsByUnitId[u.id].orEmpty()
            val specialMap = specialLabelsByUnitId[u.id].orEmpty()

            ug.slots.forEach { slot ->
                val prev = existingByUnitSlot["${u.id}:${slot.slotIndex}"]
                val num1Based = slot.slotIndex + 1
                val defaultLabel = specialMap[num1Based] ?: defaultPortLabel(u, slot.slotIndex, slot.isSfp)
                val defaultType = when {
                    slot.isSfp || u.unitType == RackUnitType.FIBER_ODF -> PortType.SFP.key
                    u.unitType == RackUnitType.PDU -> PortType.POWER.key
                    defaultLabel.equals("MGMT", true) || defaultLabel.equals("CON", true) -> PortType.RJ45.key
                    else -> PortType.RJ45.key
                }
                val isMarkedActive = num1Based in activeSet
                val defaultStatus = when {
                    prev != null -> prev.status
                    isMarkedActive && (slot.isSfp || defaultLabel.startsWith("WAN", true)) -> PortStatus.TRUNK.key
                    isMarkedActive -> PortStatus.ACTIVE.key
                    else -> PortStatus.RESERVED.key
                }

                if (prev != null) {
                    result += prev.copy(
                        deviceGroup = u.name,
                        x = slot.xPct,
                        y = slot.yPct,
                        w = slot.wPct,
                        h = slot.hPct
                    )
                } else {
                    result += PortItem(
                        id = "${u.id}-p${slot.slotIndex}",
                        rackId = rackId,
                        label = defaultLabel,
                        deviceGroup = u.name,
                        type = defaultType,
                        status = defaultStatus,
                        vlan = if (defaultStatus == PortStatus.RESERVED.key) "0" else "10",
                        vlanName = if (defaultStatus == PortStatus.RESERVED.key) "Sin Asignar" else "Datos",
                        ip = "",
                        mac = "",
                        device = if (isMarkedActive) "Equipo conectado (por asignar)" else "",
                        office = "",
                        cable = "",
                        poe = if (u.hasPoe && !slot.isSfp && u.unitType == RackUnitType.SWITCH) "PoE+" else "No",
                        speed = if (slot.isSfp) "10G SFP+" else if (isMarkedActive) "1 Gbps" else "-",
                        linkedPortId = "",
                        notes = "",
                        x = slot.xPct,
                        y = slot.yPct,
                        w = slot.wPct,
                        h = slot.hPct,
                        unitId = u.id,
                        slotIndex = slot.slotIndex,
                        wallOutlet = ""
                    )
                }
            }
        }
        return result
    }

    fun defaultPortLabel(unit: RackUnitItem, slotIndex: Int, isSfp: Boolean): String {
        if (isSfp) {
            val sfpNum = (slotIndex - unit.portCount) + 1
            return "SFP$sfpNum"
        }
        val n = slotIndex + 1
        return when (unit.unitType) {
            RackUnitType.PATCH_PANEL -> "P${n.toString().padStart(2, '0')}"
            RackUnitType.SWITCH -> "P${n.toString().padStart(2, '0')}"
            RackUnitType.FIREWALL -> when (n) {
                1 -> "WAN1"
                2 -> if (unit.portCount >= 6) "WAN2" else "LAN1"
                3 -> if (unit.portCount >= 6) "DMZ" else "LAN2"
                4 -> if (unit.portCount >= 8) "MGMT" else "LAN${n - 1}"
                else -> {
                    val lanOffset = if (unit.portCount >= 8) 4 else if (unit.portCount >= 6) 3 else 1
                    "LAN${n - lanOffset}"
                }
            }
            RackUnitType.FIBER_ODF -> "FO-${n.toString().padStart(2, '0')}"
            RackUnitType.PDU -> "T$n"
            RackUnitType.NVR_SERVER -> if (n == 1) "LAN1" else "MGMT$n"
            else -> "P$n"
        }
    }
}

data class DeepLinkTarget(
    val rackIdOrCode: String? = null,
    val portId: String? = null,
    val nfcTagId: String? = null
)

object DeepLinkParser {
    fun buildRackUri(rackId: String, portId: String? = null): String {
        val base = "krais://rack/$rackId"
        return if (!portId.isNullOrBlank()) "$base?port=$portId" else base
    }

    fun parse(raw: String?, racks: List<RackItem> = emptyList()): DeepLinkTarget? {
        val txt = raw?.trim().orEmpty()
        if (txt.isEmpty()) return null

        if (txt.startsWith("krais://", ignoreCase = true)) {
            val withoutScheme = txt.substringAfter("krais://")
            val pathPart = withoutScheme.substringBefore("?")
            val queryPart = withoutScheme.substringAfter("?", "")
            val segments = pathPart.split("/").filter { it.isNotBlank() }
            val rackId = if (segments.size >= 2 && segments[0].equals("rack", ignoreCase = true)) {
                segments[1]
            } else {
                segments.firstOrNull()
            }
            val portId = queryPart.split("&")
                .firstOrNull { it.startsWith("port=") }
                ?.substringAfter("port=")
                ?.takeIf { it.isNotBlank() }
            if (!rackId.isNullOrBlank()) {
                return DeepLinkTarget(rackIdOrCode = rackId, portId = portId)
            }
        }

        if (txt.startsWith("http://", ignoreCase = true) || txt.startsWith("https://", ignoreCase = true)) {
            val q = txt.substringAfter("?", "")
            if (q.isNotBlank()) {
                val params = q.split("&").mapNotNull {
                    val idx = it.indexOf('=')
                    if (idx > 0) it.substring(0, idx) to it.substring(idx + 1) else null
                }.toMap()
                val rack = params["rack"]
                val port = params["port"]
                val nfc = params["nfc"]
                if (!rack.isNullOrBlank() || !nfc.isNullOrBlank()) {
                    return DeepLinkTarget(rackIdOrCode = rack, portId = port, nfcTagId = nfc)
                }
            }
        }

        val hit = racks.firstOrNull {
            it.id.equals(txt, ignoreCase = true) ||
                it.code.equals(txt, ignoreCase = true) ||
                it.nfcTagId.equals(txt, ignoreCase = true)
        }
        return if (hit != null) {
            DeepLinkTarget(rackIdOrCode = hit.id, nfcTagId = hit.nfcTagId)
        } else {
            null
        }
    }
}
