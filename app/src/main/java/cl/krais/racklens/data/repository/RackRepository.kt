package cl.krais.racklens.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.util.Base64
import androidx.exifinterface.media.ExifInterface
import cl.krais.racklens.R
import cl.krais.racklens.data.db.KraisDatabase
import cl.krais.racklens.data.db.PortEntity
import cl.krais.racklens.data.db.RackEntity
import cl.krais.racklens.data.db.toDomain
import cl.krais.racklens.data.db.toEntity
import cl.krais.racklens.data.model.PortItem
import cl.krais.racklens.data.model.PortBackupDto
import cl.krais.racklens.data.model.RackBackupDto
import cl.krais.racklens.data.model.RackItem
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
        list.map { it.toDomain() }
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        if (dao.countRacks() == 0) {
            resetToDemo()
        }
    }

    suspend fun resetToDemo() = withContext(Dispatchers.IO) {
        val rawText = context.resources.openRawResource(R.raw.demo_racks)
            .bufferedReader(Charsets.UTF_8)
            .use { it.readText() }
        val parsed = json.decodeFromString<WorkspaceBackupDto>(rawText)
        val now = System.currentTimeMillis()
        val rackEntities = mutableListOf<RackEntity>()
        val portEntities = mutableListOf<PortEntity>()

        parsed.racks.forEachIndexed { idx, dto ->
            rackEntities += RackEntity(
                id = dto.id,
                name = dto.name,
                code = dto.code,
                location = dto.location,
                description = dto.description,
                nfcTagId = dto.nfcTagId,
                imagePath = dto.image,
                updatedAt = now - idx * 1000L
            )
            dto.ports.forEach { p ->
                portEntities += p.toEntity(dto.id)
            }
        }
        dao.replaceAll(rackEntities, portEntities)
    }

    suspend fun saveRack(rack: RackItem) = withContext(Dispatchers.IO) {
        dao.upsertRack(rack.copy(updatedAt = System.currentTimeMillis()).toEntity())
    }

    suspend fun deleteRack(rack: RackItem) = withContext(Dispatchers.IO) {
        dao.deleteRack(rack.id)
        if (!rack.imagePath.startsWith("demo:")) {
            runCatching { File(rack.imagePath).delete() }
        }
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
     * Reads an image captured from Camera or chosen from Gallery, fixes EXIF rotation,
     * resizes up to 2048px max dimension, and saves permanently into app internal storage.
     */
    suspend fun saveRackPhotoFromUri(sourceUri: Uri, rackId: String): String = withContext(Dispatchers.IO) {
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
        } ?: throw IllegalStateException("No se pudo decodificar la imagen capturada")

        val rotated = applyExifOrientation(decoded, orientation)
        val scaled = scaleBitmapDown(rotated, 2048)

        val outFile = File(racksDir, "${rackId}_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { out ->
            scaled.compress(Bitmap.CompressFormat.JPEG, 88, out)
        }

        if (scaled !== rotated) scaled.recycle()
        if (rotated !== decoded) rotated.recycle()
        decoded.recycle()

        outFile.absolutePath
    }

    suspend fun exportBackupJson(): String = withContext(Dispatchers.IO) {
        val snapshot = dao.getAllSnapshot()
        val rackDtos = snapshot.map { item ->
            val r = item.rack
            val base64Img = if (!r.imagePath.startsWith("demo:")) {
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
                        h = p.h
                    )
                }
            )
        }

        val payload = WorkspaceBackupDto(
            version = "1.0.0",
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
        val portEntities = mutableListOf<PortEntity>()

        parsed.racks.forEachIndexed { idx, dto ->
            val resolvedPath = when {
                !dto.imageBase64.isNullOrBlank() -> {
                    val bytes = Base64.decode(dto.imageBase64, Base64.DEFAULT)
                    val outFile = File(racksDir, "${dto.id}_restored.jpg")
                    outFile.writeBytes(bytes)
                    outFile.absolutePath
                }
                dto.image.startsWith("demo:") -> dto.image
                dto.image == "assets/demo/rack-mdf-core.svg" -> "demo:mdf"
                dto.image == "assets/demo/rack-idf-bodega.svg" -> "demo:idf"
                File(dto.image).exists() -> dto.image
                else -> "demo:mdf"
            }

            rackEntities += RackEntity(
                id = dto.id,
                name = dto.name,
                code = dto.code,
                location = dto.location,
                description = dto.description,
                nfcTagId = dto.nfcTagId,
                imagePath = resolvedPath,
                updatedAt = now - idx * 1000L
            )
            dto.ports.forEach { p ->
                portEntities += p.toEntity(dto.id)
            }
        }

        dao.replaceAll(rackEntities, portEntities)
        rackEntities.size
    }

    private fun PortBackupDto.toEntity(rackId: String): PortEntity = PortEntity(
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
        h = h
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
