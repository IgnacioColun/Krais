package cl.krais.racklens.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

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

enum class ColorByMode { STATUS, VLAN }

enum class AppThemeMode { DARK_NOC, DAYLIGHT }

enum class MatrixLayout(val labelEs: String) {
    ONE_ROW("1 fila horizontal"),
    TWO_ROWS_ZIGZAG("2 filas alternadas (1,2 / 3,4)"),
    TWO_ROWS_SEQ("2 filas seguidas")
}

data class RackItem(
    val id: String,
    val name: String,
    val code: String,
    val location: String,
    val description: String,
    val nfcTagId: String,
    val imagePath: String,
    val updatedAt: Long,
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
    val h: Float
)

data class KraisSettings(
    val themeMode: AppThemeMode = AppThemeMode.DARK_NOC,
    val colorByMode: ColorByMode = ColorByMode.STATUS,
    val showPortLabels: Boolean = true,
    val activeRackId: String = "",
    val pingCount: Int = 4,
    val pingTimeoutMs: Int = 1500,
    val allowDemoPingOnDemoRacks: Boolean = true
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
    val h: Float = 4f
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
    val ports: List<PortBackupDto> = emptyList()
)

@Serializable
data class WorkspaceBackupDto(
    val version: String = "1.0.0",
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
        val cols = kotlin.math.ceil(count / rows.toFloat()).toInt().coerceAtLeast(1)
        val blocks = cfg.blocks.coerceIn(1, cols)
        val blockGapPct = if (blocks > 1) 1.4f else 0f
        val totalGapW = (blocks - 1) * blockGapPct
        val colSpanW = ((cfg.boxW - totalGapW) / cols.toFloat()).coerceAtLeast(0.5f)
        val portW = colSpanW * 0.84f
        val rowGap = if (isTwoRow) cfg.boxH * 0.14f else 0f
        val portH = ((cfg.boxH - rowGap) / rows.toFloat()).coerceAtLeast(0.5f)
        val colsPerBlock = kotlin.math.ceil(cols / blocks.toFloat()).toInt().coerceAtLeast(1)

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

        // Custom scheme krais://rack/<rackId>?port=<portId>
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

        // HTTP/HTTPS deep link ?rack=...&port=...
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

        // Direct rack code / id / NFC tag match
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
