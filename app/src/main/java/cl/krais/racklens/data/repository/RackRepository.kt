package cl.krais.racklens.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import cl.krais.racklens.data.db.KraisDatabase
import cl.krais.racklens.data.db.PortEntity
import cl.krais.racklens.data.db.RackEntity
import cl.krais.racklens.data.db.RackUnitEntity
import cl.krais.racklens.data.db.toDomain
import cl.krais.racklens.data.db.toEntity
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.data.model.PortBackupDto
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.RackBackupDto
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.data.model.RackUnitBackupDto
import cl.krais.racklens.data.model.RackUnitItem
import cl.krais.racklens.data.model.RackUnitType
import cl.krais.racklens.data.model.SchematicLayoutEngine
import cl.krais.racklens.data.model.WorkspaceBackupDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.FileOutputStream
import java.time.Instant

class RackRepository(private val context: Context) {

    private val dao = KraisDatabase.getInstance(context).rackDao()
    private val racksDir = File(context.filesDir, "racks").apply { mkdirs() }

    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    val racksFlow: Flow<List<RackItem>> = dao.observeAll().map { list ->
        list.map { item ->
            val domain = item.toDomain()
            if (domain.units.isEmpty() && domain.ports.isNotEmpty()) {
                val inferred = inferUnitsFromLegacyPorts(domain.id, domain.ports)
                val syncedPorts = SchematicLayoutEngine.buildPortsForUnits(domain.id, inferred, domain.ports)
                domain.copy(units = inferred, ports = syncedPorts)
            } else {
                domain
            }
        }
    }

    /**
     * Removes legacy demo racks if upgrading from v1.0.0 so the workspace stays clean
     * with only the user's real racks.
     */
    suspend fun purgeLegacyDemoRacksIfPresent() = withContext(Dispatchers.IO) {
        val snapshot = dao.getAllSnapshot()
        snapshot.forEach { entry ->
            if (entry.rack.imagePath.startsWith("demo:")) {
                dao.deleteRack(entry.rack.id)
            }
        }
    }

    suspend fun saveRackGraph(rack: RackItem, units: List<RackUnitItem>, ports: List<PortItem>) =
        withContext(Dispatchers.IO) {
            dao.saveRackGraph(
                rack = rack.copy(updatedAt = System.currentTimeMillis()).toEntity(),
                units = units.sortedBy { it.sortOrder }.map { it.toEntity() },
                ports = ports.map { it.toEntity() }
            )
        }

    suspend fun saveRack(rack: RackItem) = withContext(Dispatchers.IO) {
        dao.upsertRack(rack.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteRack(rack: RackItem) = withContext(Dispatchers.IO) {
        dao.deleteRack(rack.id)
        if (rack.imagePath.isNotBlank() && !rack.imagePath.startsWith("demo:")) {
            runCatching { File(rack.imagePath).delete() }
        }
    }

    suspend fun clearAllRacks() = withContext(Dispatchers.IO) {
        dao.getAllSnapshot().forEach { entry ->
            if (entry.rack.imagePath.isNotBlank() && !entry.rack.imagePath.startsWith("demo:")) {
                runCatching { File(entry.rack.imagePath).delete() }
            }
        }
        dao.clearAllRacks()
    }

    suspend fun upsertPort(port: PortItem) = withContext(Dispatchers.IO) {
        dao.upsertPorts(listOf(port.toEntity()))
    }

    suspend fun upsertPorts(ports: List<PortItem>) = withContext(Dispatchers.IO) {
        if (ports.isNotEmpty()) {
            dao.upsertPorts(ports.map { it.toEntity() })
        }
    }

    suspend fun deletePort(portId: String) = withContext(Dispatchers.IO) {
        dao.deletePort(portId)
    }

    /**
     * Decodes a captured/picked image, corrects EXIF orientation, resizes down to maxDim,
     * and returns the Bitmap (caller decides whether to save to permanent internal storage).
     */
    suspend fun loadOrientedBitmap(sourceUri: Uri, maxDim: Int = 2048): Bitmap = withContext(Dispatchers.IO) {
        val orientation = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            runCatching {
                ExifInterface(stream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        } ?: ExifInterface.ORIENTATION_NORMAL

        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }

        val maxSide = maxOf(boundsOpts.outWidth, boundsOpts.outHeight)
        var sampleSize = 1
        while (maxSide / sampleSize > 2600) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = context.contentResolver.openInputStream(sourceUri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: throw IllegalStateException("No se pudo leer la imagen del rack")

        val rotated = applyExifOrientation(decoded, orientation)
        val scaled = scaleBitmapDown(rotated, maxDim)
        if (rotated !== decoded) decoded.recycle()
        if (scaled !== rotated) rotated.recycle()
        scaled
    }

    suspend fun saveBitmapAsReferencePhoto(bitmap: Bitmap, rackIdPrefix: String): String = withContext(Dispatchers.IO) {
        val outFile = File(racksDir, "${rackIdPrefix}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }
        outFile.absolutePath
    }

    suspend fun saveRackPhotoFromUri(sourceUri: Uri, rackId: String): String = withContext(Dispatchers.IO) {
        val bmp = loadOrientedBitmap(sourceUri, 2048)
        try {
            saveBitmapAsReferencePhoto(bmp, rackId)
        } finally {
            bmp.recycle()
        }
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val snapshot = dao.getAllSnapshot()
        val rackDtos = snapshot.map { item ->
            val r = item.rack
            val base64Img = if (r.imagePath.isNotBlank() && !r.imagePath.startsWith("demo:")) {
                val f = File(r.imagePath)
                if (f.exists()) Base64.encodeToString(f.readBytes(), Base64.NO_WRAP) else null
            } else {
                null
            }
            RackBackupDto(
                id = r.id,
                name = r.name,
                code = r.code,
                location = r.location,
                description = r.description,
                nfcTagId = r.nfcTagId,
                image = r.imagePath,
                imageBase64 = base64Img,
                totalU = r.totalU,
                blueprintSource = r.blueprintSource,
                units = item.units.sortedBy { it.sortOrder }.map { u ->
                    RackUnitBackupDto(
                        id = u.id,
                        sortOrder = u.sortOrder,
                        unitType = u.unitType,
                        name = u.name,
                        modelHint = u.modelHint,
                        uHeight = u.uHeight,
                        portCount = u.portCount,
                        sfpCount = u.sfpCount,
                        layout = u.layout,
                        blocks = u.blocks,
                        hasPoe = u.hasPoe,
                        notes = u.notes
                    )
                },
                ports = item.ports.map { p ->
                    PortBackupDto(
                        id = p.id,
                        label = p.label,
                        deviceGroup = p.deviceGroup,
                        type = p.type,
                        status = p.status,
                        vlan = p.vlan,
                        vlanName = p.vlanName,
                        ip = p.ip,
                        mac = p.mac,
                        device = p.device,
                        office = p.office,
                        cable = p.cable,
                        poe = p.poe,
                        speed = p.speed,
                        linkedPort = p.linkedPortId,
                        notes = p.notes,
                        x = p.x,
                        y = p.y,
                        w = p.w,
                        h = p.h,
                        unitId = p.unitId,
                        slotIndex = p.slotIndex,
                        wallOutlet = p.wallOutlet
                    )
                }
            )
        }

        val payload = WorkspaceBackupDto(
            version = "2.0.0",
            app = "Krais",
            updatedAt = Instant.now().toString(),
            racks = rackDtos
        )
        json.encodeToString(payload)
    }

    suspend fun importBackupJson(rawJson: String): Int = withContext(Dispatchers.IO) {
        val parsed = json.decodeFromString<WorkspaceBackupDto>(rawJson)
        require(parsed.racks.isNotEmpty()) { "El archivo de respaldo no contiene racks válidos." }

        val now = System.currentTimeMillis()
        val rackEntities = mutableListOf<RackEntity>()
        val unitEntities = mutableListOf<RackUnitEntity>()
        val portEntities = mutableListOf<PortEntity>()

        parsed.racks.forEachIndexed { idx, dto ->
            val resolvedPath = when {
                !dto.imageBase64.isNullOrBlank() -> {
                    val bytes = Base64.decode(dto.imageBase64, Base64.DEFAULT)
                    val outFile = File(racksDir, "${dto.id}_restored.jpg")
                    outFile.writeBytes(bytes)
                    outFile.absolutePath
                }
                dto.image.isNotBlank() && !dto.image.startsWith("demo:") && File(dto.image).exists() -> dto.image
                else -> ""
            }

            val domainUnits: List<RackUnitItem>
            val domainPorts: List<PortItem>

            if (dto.units.isNotEmpty()) {
                domainUnits = dto.units.sortedBy { it.sortOrder }.map { u ->
                    RackUnitItem(
                        id = u.id,
                        rackId = dto.id,
                        sortOrder = u.sortOrder,
                        unitType = RackUnitType.fromKey(u.unitType),
                        name = u.name,
                        modelHint = u.modelHint,
                        uHeight = u.uHeight,
                        portCount = u.portCount,
                        sfpCount = u.sfpCount,
                        layout = MatrixLayout.fromName(u.layout),
                        blocks = u.blocks,
                        hasPoe = u.hasPoe,
                        notes = u.notes
                    )
                }
                val rawPorts = dto.ports.map { p -> p.toDomain(dto.id) }
                domainPorts = SchematicLayoutEngine.buildPortsForUnits(dto.id, domainUnits, rawPorts)
            } else {
                // Backward compatibility with v1.0.0 backups: infer schematic units from grouped ports
                val rawPorts = dto.ports.map { p -> p.toDomain(dto.id) }
                if (rawPorts.isEmpty()) {
                    domainUnits = listOf(
                        RackUnitItem(
                            id = "unit-legacy-${dto.id}-0",
                            rackId = dto.id,
                            sortOrder = 0,
                            unitType = RackUnitType.SWITCH,
                            name = "SW-01",
                            modelHint = "24P",
                            uHeight = 1,
                            portCount = 24
                        )
                    )
                    domainPorts = SchematicLayoutEngine.buildPortsForUnits(dto.id, domainUnits)
                } else {
                    domainUnits = inferUnitsFromLegacyPorts(dto.id, rawPorts)
                    val unitLookup = domainUnits.associateBy { it.name }
                    val remapped = rawPorts.map { p ->
                        val u = unitLookup[p.deviceGroup.ifBlank { "EQUIPO-01" }] ?: domainUnits.first()
                        val slotIdx = rawPorts.filter { it.deviceGroup == p.deviceGroup }.indexOf(p).coerceAtLeast(0)
                        p.copy(unitId = u.id, slotIndex = slotIdx)
                    }
                    domainPorts = SchematicLayoutEngine.buildPortsForUnits(dto.id, domainUnits, remapped)
                }
            }

            rackEntities += RackEntity(
                id = dto.id,
                name = dto.name,
                code = dto.code,
                location = dto.location,
                description = dto.description,
                nfcTagId = dto.nfcTagId,
                imagePath = resolvedPath,
                updatedAt = now - idx * 1000L,
                totalU = dto.totalU.coerceAtLeast(domainUnits.sumOf { it.uHeight }.coerceAtLeast(4)),
                blueprintSource = dto.blueprintSource
            )
            unitEntities += domainUnits.map { it.toEntity() }
            portEntities += domainPorts.map { it.toEntity() }
        }

        dao.replaceAll(rackEntities, unitEntities, portEntities)
        rackEntities.size
    }

    private fun inferUnitsFromLegacyPorts(rackId: String, ports: List<PortItem>): List<RackUnitItem> {
        val groups = ports.groupBy { it.deviceGroup.ifBlank { "EQUIPO-01" } }
        return groups.entries.mapIndexed { idx, (groupName, groupPorts) ->
            val lower = groupName.lowercase()
            val type = when {
                lower.contains("fw") || lower.contains("firewall") || lower.contains("forti") ||
                    lower.contains("mikro") || lower.contains("router") -> RackUnitType.FIREWALL
                lower.contains("pp") || lower.contains("patch") -> RackUnitType.PATCH_PANEL
                lower.contains("pdu") -> RackUnitType.PDU
                lower.contains("odf") || lower.contains("fibra") -> RackUnitType.FIBER_ODF
                else -> RackUnitType.SWITCH
            }
            val sfpCount = groupPorts.count { it.type == "sfp" }
            val mainCount = (groupPorts.size - sfpCount).coerceAtLeast(1)
            val twoRows = groupPorts.map { it.y }.distinct().size >= 2
            RackUnitItem(
                id = "unit-legacy-$rackId-$idx",
                rackId = rackId,
                sortOrder = idx,
                unitType = type,
                name = groupName,
                modelHint = "${mainCount}P",
                uHeight = 1,
                portCount = mainCount,
                sfpCount = sfpCount,
                layout = if (twoRows) MatrixLayout.TWO_ROWS_ZIGZAG else MatrixLayout.ONE_ROW,
                blocks = if (mainCount >= 24) 4 else if (mainCount >= 12) 2 else 1,
                hasPoe = groupPorts.any { it.poe.contains("PoE", true) }
            )
        }
    }

    private fun PortBackupDto.toDomain(rackId: String): PortItem = PortItem(
        id = id,
        rackId = rackId,
        label = label,
        deviceGroup = deviceGroup,
        type = type,
        status = status,
        vlan = vlan,
        vlanName = vlanName,
        ip = ip,
        mac = mac,
        device = device,
        office = office,
        cable = cable,
        poe = poe,
        speed = speed,
        linkedPortId = linkedPort,
        notes = notes,
        x = x,
        y = y,
        w = w,
        h = h,
        unitId = unitId,
        slotIndex = slotIndex,
        wallOutlet = wallOutlet
    )

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.preScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.preScale(1f, -1f)
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun scaleBitmapDown(bitmap: Bitmap, maxDim: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= maxDim && h <= maxDim) return bitmap
        val ratio = minOf(maxDim.toFloat() / w, maxDim.toFloat() / h)
        val nw = (w * ratio).toInt().coerceAtLeast(1)
        val nh = (h * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, nw, nh, true)
    }
}
