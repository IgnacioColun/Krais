package cl.krais.racklens.vision

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Matrix
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.data.model.RackUnitType
import cl.krais.racklens.data.model.ScannedRackBlueprint
import cl.krais.racklens.data.model.ScannedUnitBlueprint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.floatOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

data class RackAnalysisProgress(
    val stageLabel: String,
    val fraction: Float
)

data class RackAnalysisOutcome(
    val blueprint: ScannedRackBlueprint,
    val preparedBitmap: Bitmap,
    val usedGeminiAi: Boolean,
    val fallbackReason: String? = null
)

object RackVisionAnalyzer {

    suspend fun analyzeRackPhoto(
        sourceBitmap: Bitmap,
        geminiApiKey: String,
        onProgress: (RackAnalysisProgress) -> Unit = {}
    ): RackAnalysisOutcome = withContext(Dispatchers.Default) {
        onProgress(RackAnalysisProgress("Enderezando ángulo y optimizando iluminación...", 0.2f))
        val straightened = ImagePreprocessor.autoDeskew(sourceBitmap)
        val enhanced = ImagePreprocessor.enhanceForAnalysis(straightened)

        val cleanKey = geminiApiKey.trim()
        if (cleanKey.isNotEmpty()) {
            onProgress(RackAnalysisProgress("Analizando equipos, firewall y puertos con IA Visión...", 0.55f))
            val aiResult = GeminiRackVisionClient.analyzeBitmap(enhanced, cleanKey)
            if (aiResult.isSuccess) {
                val bp = aiResult.getOrThrow()
                onProgress(RackAnalysisProgress("Generando plano vectorial del rack...", 0.95f))
                if (enhanced !== straightened) enhanced.recycle()
                return@withContext RackAnalysisOutcome(
                    blueprint = bp,
                    preparedBitmap = straightened,
                    usedGeminiAi = true
                )
            } else {
                val errMsg = aiResult.exceptionOrNull()?.message ?: "Sin conexión a IA"
                onProgress(RackAnalysisProgress("IA no disponible ($errMsg). Ejecutando visión local...", 0.7f))
                val cvBp = OnDeviceRackVisionEngine.analyzeBitmap(enhanced)
                if (enhanced !== straightened) enhanced.recycle()
                return@withContext RackAnalysisOutcome(
                    blueprint = cvBp,
                    preparedBitmap = straightened,
                    usedGeminiAi = false,
                    fallbackReason = errMsg
                )
            }
        }

        onProgress(RackAnalysisProgress("Detectando bahías, puertos y capacidad localmente...", 0.65f))
        val cvBp = OnDeviceRackVisionEngine.analyzeBitmap(enhanced)
        if (enhanced !== straightened) enhanced.recycle()
        onProgress(RackAnalysisProgress("Generando plano vectorial del rack...", 0.95f))
        RackAnalysisOutcome(
            blueprint = cvBp,
            preparedBitmap = straightened,
            usedGeminiAi = false
        )
    }

    private val visionJson = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Pure helper to parse structured JSON (from Gemini Vision) into a clean ScannedRackBlueprint.
     * Uses kotlinx.serialization so it runs cleanly in pure JVM unit tests and on Android.
     */
    fun parseGeminiBlueprintJson(rawText: String): ScannedRackBlueprint {
        val cleaned = rawText
            .trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val obj = visionJson.parseToJsonElement(cleaned).jsonObject

        val suggestedName = obj["suggestedName"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "Rack Principal"
        val suggestedCode = obj["suggestedCode"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() } ?: "RACK-01"
        val totalU = (obj["estimatedTotalU"]?.jsonPrimitive?.intOrNull ?: 12).coerceIn(4, 48)
        val summary = obj["summary"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?: "Plano detectado automáticamente desde foto"
        val confidence = (obj["confidence"]?.jsonPrimitive?.floatOrNull ?: 0.9f).coerceIn(0.1f, 1f)

        val arr = (obj["units"] as? JsonArray) ?: JsonArray(emptyList())
        val units = mutableListOf<ScannedUnitBlueprint>()
        for (elem in arr) {
            val u = elem as? JsonObject ?: continue
            val type = RackUnitType.fromKey(u["unitType"]?.jsonPrimitive?.content ?: "switch")
            val name = u["name"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
                ?: defaultUnitCode(type, units.size + 1)
            val modelHint = u["modelHint"]?.jsonPrimitive?.content.orEmpty()
            val uHeight = (u["uHeight"]?.jsonPrimitive?.intOrNull ?: type.defaultUHeight).coerceIn(1, 6)
            val portCount = if (type.supportsPorts) {
                (u["portCount"]?.jsonPrimitive?.intOrNull ?: type.defaultPorts).coerceIn(0, 48)
            } else {
                0
            }
            val sfpCount = if (type == RackUnitType.SWITCH || type == RackUnitType.FIREWALL || type == RackUnitType.FIBER_ODF) {
                (u["sfpCount"]?.jsonPrimitive?.intOrNull ?: 0).coerceIn(0, 8)
            } else {
                0
            }
            val layout = MatrixLayout.fromName(u["layout"]?.jsonPrimitive?.content ?: "TWO_ROWS_ZIGZAG")
            val blocks = (u["blocks"]?.jsonPrimitive?.intOrNull
                ?: if (portCount >= 24) 4 else if (portCount >= 12) 2 else 1).coerceIn(1, 6)
            val hasPoe = u["hasPoe"]?.jsonPrimitive?.booleanOrNull ?: false

            val activeSet = mutableSetOf<Int>()
            (u["activePortNumbers"] as? JsonArray)?.forEach { item ->
                val num = item.jsonPrimitive.intOrNull ?: -1
                if (num > 0) activeSet += num
            }

            val specialMap = mutableMapOf<Int, String>()
            (u["specialPortLabels"] as? JsonObject)?.forEach { (key, value) ->
                val slotNum = key.toIntOrNull() ?: return@forEach
                val lbl = value.jsonPrimitive.content.trim()
                if (lbl.isNotEmpty()) specialMap[slotNum] = lbl
            }

            val bandTop = u["bandTopPct"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.coerceIn(0f, 100f)
            val bandBot = u["bandBottomPct"]?.jsonPrimitive?.doubleOrNull?.toFloat()?.coerceIn(0f, 100f)
            val unitConf = (u["confidence"]?.jsonPrimitive?.floatOrNull ?: confidence).coerceIn(0.2f, 1f)

            units += ScannedUnitBlueprint(
                tempId = "scan-${UUID.randomUUID().toString().take(8)}",
                unitType = type,
                name = name,
                modelHint = modelHint,
                uHeight = uHeight,
                portCount = portCount,
                sfpCount = sfpCount,
                layout = layout,
                blocks = blocks,
                hasPoe = hasPoe,
                activePortNumbers = activeSet,
                specialPortLabels = specialMap,
                bandTopPct = bandTop,
                bandBottomPct = bandBot,
                confidence = unitConf
            )
        }

        val finalUnits = if (units.isNotEmpty()) units else fallbackDefaultRackUnits()
        val hasFw = finalUnits.any { it.unitType == RackUnitType.FIREWALL }

        return ScannedRackBlueprint(
            suggestedName = suggestedName,
            suggestedCode = suggestedCode,
            suggestedTotalU = maxOf(totalU, finalUnits.sumOf { it.uHeight } + 2),
            hasFirewall = hasFw,
            sourceLabel = "IA Gemini Vision",
            analysisSummary = summary,
            confidence = confidence,
            units = finalUnits
        )
    }

    fun defaultUnitCode(type: RackUnitType, index: Int): String {
        val pad = index.toString().padStart(2, '0')
        return when (type) {
            RackUnitType.PATCH_PANEL -> "PP-$pad"
            RackUnitType.SWITCH -> "SW-$pad"
            RackUnitType.FIREWALL -> "FW-$pad"
            RackUnitType.CABLE_ORGANIZER -> "ORG-$pad"
            RackUnitType.FIBER_ODF -> "ODF-$pad"
            RackUnitType.PDU -> "PDU-$pad"
            RackUnitType.UPS -> "UPS-$pad"
            RackUnitType.NVR_SERVER -> "SRV-$pad"
            RackUnitType.BLANK_SPACER -> "U-LIBRE"
        }
    }

    fun fallbackDefaultRackUnits(): List<ScannedUnitBlueprint> = listOf(
        ScannedUnitBlueprint(
            tempId = "tpl-pp1",
            unitType = RackUnitType.PATCH_PANEL,
            name = "PP-01",
            modelHint = "Cat6 24P",
            uHeight = 1,
            portCount = 24,
            sfpCount = 0,
            layout = MatrixLayout.ONE_ROW,
            blocks = 4
        ),
        ScannedUnitBlueprint(
            tempId = "tpl-org1",
            unitType = RackUnitType.CABLE_ORGANIZER,
            name = "ORG-01",
            modelHint = "Ordenador 1U",
            uHeight = 1,
            portCount = 0,
            sfpCount = 0,
            layout = MatrixLayout.ONE_ROW,
            blocks = 1
        ),
        ScannedUnitBlueprint(
            tempId = "tpl-sw1",
            unitType = RackUnitType.SWITCH,
            name = "SW-01",
            modelHint = "24P PoE+ · 4×SFP+",
            uHeight = 1,
            portCount = 24,
            sfpCount = 4,
            layout = MatrixLayout.TWO_ROWS_ZIGZAG,
            blocks = 2,
            hasPoe = true
        ),
        ScannedUnitBlueprint(
            tempId = "tpl-fw1",
            unitType = RackUnitType.FIREWALL,
            name = "FW-01",
            modelHint = "Firewall Perimetral",
            uHeight = 1,
            portCount = 8,
            sfpCount = 2,
            layout = MatrixLayout.ONE_ROW,
            blocks = 2
        ),
        ScannedUnitBlueprint(
            tempId = "tpl-pdu1",
            unitType = RackUnitType.PDU,
            name = "PDU-01",
            modelHint = "220V · 6 Tomas",
            uHeight = 1,
            portCount = 6,
            sfpCount = 0,
            layout = MatrixLayout.ONE_ROW,
            blocks = 1
        )
    )

    fun snapStandardPortCount(estimatedCols: Int, twoRows: Boolean): Int {
        val rawTotal = if (twoRows) estimatedCols * 2 else estimatedCols
        return when {
            rawTotal <= 6 -> 6
            rawTotal <= 10 -> 8
            rawTotal <= 14 -> 12
            rawTotal <= 20 -> 16
            rawTotal <= 34 -> 24
            else -> 48
        }
    }
}

object ImagePreprocessor {

    /**
     * Estimates rack chassis tilt within [-10, +10] degrees by maximizing horizontal row-projection
     * gradient variance, and straightens the photo if tilted >= 1.5 deg.
     */
    fun autoDeskew(bitmap: Bitmap): Bitmap {
        val thumb = scaleToMaxWidth(bitmap, 300)
        val w = thumb.width
        val h = thumb.height
        val pixels = IntArray(w * h)
        thumb.getPixels(pixels, 0, w, 0, 0, w, h)
        val luma = FloatArray(w * h) { i ->
            val p = pixels[i]
            0.299f * Color.red(p) + 0.587f * Color.green(p) + 0.114f * Color.blue(p)
        }
        if (thumb !== bitmap) thumb.recycle()

        var bestAngle = 0f
        var bestScore = -1f
        val cx = w / 2f
        val cy = h / 2f

        val coarseAngles = listOf(-9f, -6f, -3f, 0f, 3f, 6f, 9f)
        for (deg in coarseAngles) {
            val score = horizontalAlignmentScore(luma, w, h, cx, cy, deg)
            if (score > bestScore) {
                bestScore = score
                bestAngle = deg
            }
        }

        val fineCenter = bestAngle
        for (delta in listOf(-2f, -1f, 0f, 1f, 2f)) {
            val deg = (fineCenter + delta).coerceIn(-10f, 10f)
            val score = horizontalAlignmentScore(luma, w, h, cx, cy, deg)
            if (score > bestScore) {
                bestScore = score
                bestAngle = deg
            }
        }

        if (abs(bestAngle) < 1.5f) return bitmap

        val matrix = Matrix().apply { postRotate(bestAngle, bitmap.width / 2f, bitmap.height / 2f) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }

    private fun horizontalAlignmentScore(
        luma: FloatArray,
        w: Int,
        h: Int,
        cx: Float,
        cy: Float,
        deg: Float
    ): Float {
        val rad = Math.toRadians(deg.toDouble())
        val cos = kotlin.math.cos(rad).toFloat()
        val sin = kotlin.math.sin(rad).toFloat()
        val rowMeans = FloatArray(h)
        val xStart = (w * 0.15f).toInt()
        val xEnd = (w * 0.85f).toInt()
        val stepX = 3

        for (y in (h * 0.1f).toInt() until (h * 0.9f).toInt()) {
            var sum = 0f
            var cnt = 0
            val dy = y - cy
            var x = xStart
            while (x < xEnd) {
                val dx = x - cx
                val sx = (cx + dx * cos + dy * sin).roundToInt()
                val sy = (cy - dx * sin + dy * cos).roundToInt()
                if (sx in 0 until w && sy in 0 until h) {
                    sum += luma[sy * w + sx]
                    cnt++
                }
                x += stepX
            }
            if (cnt > 0) rowMeans[y] = sum / cnt
        }

        var energy = 0f
        for (y in 1 until h) {
            val d = abs(rowMeans[y] - rowMeans[y - 1])
            energy += d * d
        }
        return energy
    }

    /**
     * Applies adaptive luminance stretch + mild shadow lift so dark equipment bays
     * and black RJ45 sockets stand out clearly even in dim server closets.
     */
    fun enhanceForAnalysis(source: Bitmap): Bitmap {
        val scaled = scaleToMaxWidth(source, 960)
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        val hist = IntArray(256)
        for (p in pixels) {
            val y = ((77 * Color.red(p) + 150 * Color.green(p) + 29 * Color.blue(p)) shr 8).coerceIn(0, 255)
            hist[y]++
        }

        val total = pixels.size
        var acc = 0
        var pLow = 0
        var pHigh = 255
        for (i in 0..255) {
            acc += hist[i]
            if (acc >= total * 0.03f) {
                pLow = i
                break
            }
        }
        acc = 0
        for (i in 255 downTo 0) {
            acc += hist[i]
            if (acc >= total * 0.02f) {
                pHigh = i
                break
            }
        }

        val span = (pHigh - pLow).coerceAtLeast(32).toFloat()
        val lut = IntArray(256) { v ->
            val norm = ((v - pLow) / span).coerceIn(0f, 1f)
            // Mild gamma 0.85 lifts shadows inside dark rack cabinets
            val lifted = Math.pow(norm.toDouble(), 0.85).toFloat()
            (lifted * 255f).roundToInt().coerceIn(0, 255)
        }

        val outPixels = IntArray(pixels.size) { i ->
            val p = pixels[i]
            val r = lut[Color.red(p)]
            val g = lut[Color.green(p)]
            val b = lut[Color.blue(p)]
            Color.rgb(r, g, b)
        }

        val outBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        outBmp.setPixels(outPixels, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()
        return outBmp
    }

    fun scaleToMaxWidth(bitmap: Bitmap, maxWidth: Int): Bitmap {
        if (bitmap.width <= maxWidth) return bitmap
        val ratio = maxWidth.toFloat() / bitmap.width.toFloat()
        val nh = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, maxWidth, nh, true)
    }
}

object GeminiRackVisionClient {

    private val MODELS = listOf("gemini-2.5-flash", "gemini-2.0-flash")

    private const val SYSTEM_PROMPT = """
Eres un ingeniero experto en redes, cableado estructurado y centros de datos.
Analiza la fotografía del rack/gabinete de red (aunque esté tomada con ángulo, cables desordenados o poca luz) y devuelve ÚNICAMENTE un objeto JSON válido con la arquitectura exacta para generar un plano ordenado de arriba hacia abajo.

Reglas estrictas de clasificación:
1. "unitType" debe ser exactamente uno de:
   - "patch_panel" (regleta de patch panel RJ45)
   - "switch" (switch Ethernet/PoE/SFP)
   - "firewall" (firewall, gateway o router perimetral: FortiGate, MikroTik, Cisco ASA/Firepower, SonicWall, WatchGuard, Ubiquiti UDM/USG, Sophos, pfSense, router ISP)
   - "cable_organizer" (ordenador horizontal de cables 1U / pasa-cables)
   - "fiber_odf" (bandeja de fibra óptica / ODF / LIU)
   - "pdu" (regleta eléctrica PDU con tomas)
   - "ups" (UPS / batería de respaldo)
   - "nvr_server" (NVR de cámaras o servidor en rack)
   - "blank_spacer" (tapa ciega o espacio libre importante)
2. Cuenta cuidadosamente la capacidad real de puertos ("portCount": 0..48) y puertos fibra adicionales ("sfpCount": 0..8) de cada equipo.
3. Indica "layout":
   - "ONE_ROW" si los puertos están en una sola fila horizontal
   - "TWO_ROWS_ZIGZAG" si están en 2 filas intercaladas (1 arriba, 2 abajo, 3 arriba, 4 abajo...)
   - "TWO_ROWS_SEQ" si están en 2 filas seguidas
4. Indica "blocks": cantidad de bloques/grupos visuales de puertos (1, 2, 3, 4 o 6; por ejemplo 24 puertos en 4 grupos de 6 -> blocks=4, o 2 grupos de 12 -> blocks=2).
5. En "activePortNumbers", lista los números de puerto (1..portCount) que visualmente tienen un cable conectado o un LED encendido.
6. Para "firewall", llena "specialPortLabels" con los nombres si se distinguen o deducen (ej. {"1":"WAN1","2":"WAN2","3":"DMZ","4":"MGMT","5":"LAN1"}).
7. Usa "bandTopPct" y "bandBottomPct" (0..100) indicando dónde aparece cada equipo verticalmente en la foto.

Formato JSON requerido:
{
  "suggestedName": "string",
  "suggestedCode": "string",
  "estimatedTotalU": 12,
  "summary": "Resumen corto de equipos detectados",
  "confidence": 0.92,
  "units": [
    {
      "unitType": "patch_panel",
      "name": "PP-01",
      "modelHint": "Cat6A 24P",
      "uHeight": 1,
      "portCount": 24,
      "sfpCount": 0,
      "layout": "ONE_ROW",
      "blocks": 4,
      "hasPoe": false,
      "activePortNumbers": [1, 2, 4, 7],
      "specialPortLabels": {},
      "bandTopPct": 10.0,
      "bandBottomPct": 22.0,
      "confidence": 0.95
    }
  ]
}
"""

    fun analyzeBitmap(bitmap: Bitmap, apiKey: String): Result<ScannedRackBlueprint> {
        val prepared = ImagePreprocessor.scaleToMaxWidth(bitmap, 1280)
        val baos = ByteArrayOutputStream()
        prepared.compress(Bitmap.CompressFormat.JPEG, 84, baos)
        val b64 = android.util.Base64.encodeToString(baos.toByteArray(), android.util.Base64.NO_WRAP)
        if (prepared !== bitmap) prepared.recycle()

        var lastError: Throwable = IllegalStateException("No se pudo conectar con Gemini Vision")

        for (model in MODELS) {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 15_000
                    readTimeout = 35_000
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                }

                val payload = buildJsonObject {
                    put("contents", buildJsonArray {
                        add(buildJsonObject {
                            put("parts", buildJsonArray {
                                add(buildJsonObject { put("text", SYSTEM_PROMPT) })
                                add(buildJsonObject {
                                    put("inline_data", buildJsonObject {
                                        put("mime_type", "image/jpeg")
                                        put("data", b64)
                                    })
                                })
                            })
                        })
                    })
                    put("generationConfig", buildJsonObject {
                        put("temperature", 0.1)
                        put("responseMimeType", "application/json")
                    })
                }

                conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

                val code = conn.responseCode
                val body = if (code in 200..299) {
                    conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } else {
                    val err = conn.errorStream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
                    throw IllegalStateException("HTTP $code: ${err.take(180)}")
                }

                val root = Json { ignoreUnknownKeys = true }.parseToJsonElement(body).jsonObject
                val text = root["candidates"]?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("content")?.jsonObject
                    ?.get("parts")?.jsonArray?.firstOrNull()
                    ?.jsonObject?.get("text")?.jsonPrimitive?.content
                    ?: throw IllegalStateException("Gemini devolvió una respuesta vacía")

                val blueprint = RackVisionAnalyzer.parseGeminiBlueprintJson(text)
                return Result.success(blueprint)
            } catch (t: Throwable) {
                lastError = t
            }
        }
        return Result.failure(lastError)
    }
}

/**
 * 100% Offline Computer Vision rack segmentation and port-grid analyzer.
 * Segments the rack horizontally into chassis bays, detects RJ45 socket periodicity,
 * row layout (1 vs 2 rows), LED/color signatures (Switch vs Patch Panel vs Firewall vs Cable Organizer vs PDU/UPS),
 * and occluded/active sockets.
 */
object OnDeviceRackVisionEngine {

    private data class BandRegion(val yStart: Int, val yEnd: Int)

    fun analyzeBitmap(bitmap: Bitmap): ScannedRackBlueprint {
        val work = ImagePreprocessor.scaleToMaxWidth(bitmap, 480)
        val w = work.width
        val h = work.height
        val pixels = IntArray(w * h)
        work.getPixels(pixels, 0, w, 0, 0, w, h)
        if (work !== bitmap) work.recycle()

        val luma = FloatArray(w * h)
        val sat = FloatArray(w * h)
        val hue = FloatArray(w * h)
        val hsv = FloatArray(3)
        for (i in pixels.indices) {
            val p = pixels[i]
            val r = Color.red(p)
            val g = Color.green(p)
            val b = Color.blue(p)
            luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
            Color.RGBToHSV(r, g, b, hsv)
            hue[i] = hsv[0]
            sat[i] = hsv[1]
        }

        // 1. Estimate rack inner horizontal bounds (ignore blank left/right walls)
        val (rackX0, rackX1) = estimateRackHorizontalBounds(luma, w, h)
        val rackW = (rackX1 - rackX0).coerceAtLeast(40)

        // 2. Segment rack vertically into discrete horizontal hardware bays
        val bands = segmentHorizontalBays(luma, sat, w, h, rackX0, rackX1)

        // 3. Classify each detected bay
        val units = mutableListOf<ScannedUnitBlueprint>()
        var ppCount = 0
        var swCount = 0
        var fwCount = 0
        var orgCount = 0
        var pduCount = 0
        var upsCount = 0

        bands.forEachIndexed { idx, band ->
            val bandH = (band.yEnd - band.yStart).coerceAtLeast(10)
            val heightRatio = bandH.toFloat() / rackW.toFloat()
            val yTopPct = (band.yStart.toFloat() / h) * 100f
            val yBotPct = (band.yEnd.toFloat() / h) * 100f

            // Measure green/amber/blue LED ratio and warm firewall badge ratio inside band
            var ledGreenPixels = 0
            var warmAccentPixels = 0
            var colorfulCablePixels = 0
            var darkPixels = 0
            var totalSampled = 0

            for (y in band.yStart until band.yEnd) {
                for (x in rackX0 until rackX1 step 2) {
                    val i = y * w + x
                    val s = sat[i]
                    val hu = hue[i]
                    val l = luma[i]
                    totalSampled++
                    if (l < 52f) darkPixels++
                    if (s > 0.55f && l > 110f && hu in 85f..170f) ledGreenPixels++
                    if (s > 0.55f && l > 95f && (hu < 42f || hu > 335f)) warmAccentPixels++
                    if (s > 0.42f && l in 50f..210f) colorfulCablePixels++
                }
            }

            val greenRatio = ledGreenPixels.toFloat() / totalSampled.coerceAtLeast(1)
            val warmRatio = warmAccentPixels.toFloat() / totalSampled.coerceAtLeast(1)
            val cableRatio = colorfulCablePixels.toFloat() / totalSampled.coerceAtLeast(1)
            val darkRatio = darkPixels.toFloat() / totalSampled.coerceAtLeast(1)

            // Analyze horizontal port cavity periodicity in top half and bottom half of band
            val portX0 = rackX0 + (rackW * 0.14f).toInt()
            val portX1 = rackX1 - (rackW * 0.06f).toInt()
            val topMidY = band.yStart + (bandH * 0.34f).toInt()
            val botMidY = band.yStart + (bandH * 0.68f).toInt()
            val bandSliceH = (bandH * 0.22f).toInt().coerceAtLeast(3)

            val topValleys = countPortValleys(luma, w, portX0, portX1, topMidY - bandSliceH / 2, topMidY + bandSliceH / 2)
            val botValleys = countPortValleys(luma, w, portX0, portX1, botMidY - bandSliceH / 2, botMidY + bandSliceH / 2)

            val hasTwoRows = topValleys.count >= 4 && botValleys.count >= 4 &&
                abs(topValleys.count - botValleys.count) <= maxOf(4, topValleys.count / 2)

            val uHeight = when {
                heightRatio > 0.24f -> 3
                heightRatio > 0.145f -> 2
                else -> 1
            }

            // Decide hardware type using structural + chromatic cues
            val maxCols = maxOf(topValleys.count, botValleys.count)
            val unitType: RackUnitType = when {
                uHeight >= 2 && maxCols <= 5 && yTopPct > 55f -> RackUnitType.UPS
                uHeight >= 2 && maxCols <= 6 -> RackUnitType.NVR_SERVER
                darkRatio > 0.62f && greenRatio < 0.002f && maxCols >= 10 && !hasTwoRows && cableRatio < 0.08f &&
                    topValleys.uniformity > 0.72f -> RackUnitType.CABLE_ORGANIZER
                maxCols in 4..8 && warmRatio > 0.008f && yTopPct > 35f && !hasTwoRows -> RackUnitType.FIREWALL
                maxCols in 4..7 && !hasTwoRows && topValleys.avgSpacingRatio > 0.09f && yTopPct > 50f -> RackUnitType.PDU
                greenRatio > 0.0035f || hasTwoRows -> RackUnitType.SWITCH
                maxCols >= 8 -> RackUnitType.PATCH_PANEL
                warmRatio > 0.01f -> RackUnitType.FIREWALL
                else -> RackUnitType.CABLE_ORGANIZER
            }

            val portCount = if (!unitType.supportsPorts) {
                0
            } else if (unitType == RackUnitType.FIREWALL) {
                when {
                    maxCols <= 6 -> 6
                    maxCols <= 10 -> 8
                    else -> 12
                }
            } else if (unitType == RackUnitType.PDU) {
                if (maxCols <= 6) 6 else 8
            } else if (unitType == RackUnitType.NVR_SERVER) {
                2
            } else {
                RackVisionAnalyzer.snapStandardPortCount(maxCols, hasTwoRows)
            }

            val sfpCount = if (unitType == RackUnitType.SWITCH && portCount >= 12) {
                if (portCount >= 24) 4 else 2
            } else if (unitType == RackUnitType.FIREWALL && portCount >= 8) {
                2
            } else {
                0
            }

            val layout = when {
                !unitType.supportsPorts -> MatrixLayout.ONE_ROW
                hasTwoRows -> MatrixLayout.TWO_ROWS_ZIGZAG
                else -> MatrixLayout.ONE_ROW
            }

            val blocks = when {
                portCount >= 24 && !hasTwoRows -> 4
                portCount >= 24 && hasTwoRows -> 2
                portCount >= 12 -> 2
                else -> 1
            }

            val unitName = when (unitType) {
                RackUnitType.PATCH_PANEL -> "PP-${(++ppCount).toString().padStart(2, '0')}"
                RackUnitType.SWITCH -> "SW-${(++swCount).toString().padStart(2, '0')}"
                RackUnitType.FIREWALL -> "FW-${(++fwCount).toString().padStart(2, '0')}"
                RackUnitType.CABLE_ORGANIZER -> "ORG-${(++orgCount).toString().padStart(2, '0')}"
                RackUnitType.PDU -> "PDU-${(++pduCount).toString().padStart(2, '0')}"
                RackUnitType.UPS -> "UPS-${(++upsCount).toString().padStart(2, '0')}"
                RackUnitType.NVR_SERVER -> "NVR-${idx + 1}"
                else -> RackVisionAnalyzer.defaultUnitCode(unitType, idx + 1)
            }

            val modelHint = when (unitType) {
                RackUnitType.PATCH_PANEL -> "Patch Panel ${portCount}P"
                RackUnitType.SWITCH -> "${portCount}P" + (if (greenRatio > 0.004f) " PoE+" else "") + (if (sfpCount > 0) " · ${sfpCount}×SFP+" else "")
                RackUnitType.FIREWALL -> "Firewall / Gateway ${portCount}P"
                RackUnitType.CABLE_ORGANIZER -> "Ordenador Horizontal 1U"
                RackUnitType.PDU -> "PDU ${portCount} Tomas"
                RackUnitType.UPS -> "UPS Respaldo ${uHeight}U"
                RackUnitType.NVR_SERVER -> "NVR / Servidor ${uHeight}U"
                else -> unitType.labelEs
            }

            val activeNums = if (unitType.supportsPorts && portCount > 0) {
                detectActivePortSlots(
                    luma = luma,
                    sat = sat,
                    w = w,
                    x0 = portX0,
                    x1 = portX1,
                    y0 = band.yStart + (bandH * 0.2f).toInt(),
                    y1 = band.yEnd - (bandH * 0.2f).toInt(),
                    portCount = portCount,
                    twoRows = hasTwoRows
                )
            } else {
                emptySet()
            }

            units += ScannedUnitBlueprint(
                tempId = "cv-${UUID.randomUUID().toString().take(8)}",
                unitType = unitType,
                name = unitName,
                modelHint = modelHint,
                uHeight = uHeight,
                portCount = portCount,
                sfpCount = sfpCount,
                layout = layout,
                blocks = blocks,
                hasPoe = unitType == RackUnitType.SWITCH && greenRatio > 0.004f,
                activePortNumbers = activeNums,
                bandTopPct = yTopPct,
                bandBottomPct = yBotPct,
                confidence = 0.76f
            )
        }

        val finalUnits = if (units.isNotEmpty()) units else RackVisionAnalyzer.fallbackDefaultRackUnits()
        val totalPorts = finalUnits.sumOf { it.portCount + it.sfpCount }
        val hasFw = finalUnits.any { it.unitType == RackUnitType.FIREWALL }

        return ScannedRackBlueprint(
            suggestedName = "Rack Escaneado",
            suggestedCode = "RACK-01",
            suggestedTotalU = maxOf(8, finalUnits.sumOf { it.uHeight } + 2),
            hasFirewall = hasFw,
            sourceLabel = "Visión Local Offline",
            analysisSummary = "${finalUnits.size} equipos detectados · $totalPorts puertos totales" +
                if (hasFw) " · Con Firewall" else "",
            confidence = 0.76f,
            units = finalUnits
        )
    }

    private fun estimateRackHorizontalBounds(luma: FloatArray, w: Int, h: Int): Pair<Int, Int> {
        val colEdge = FloatArray(w)
        for (x in 2 until w - 2) {
            var sum = 0f
            for (y in (h * 0.12f).toInt() until (h * 0.88f).toInt() step 2) {
                sum += abs(luma[y * w + x + 1] - luma[y * w + x - 1])
            }
            colEdge[x] = sum
        }
        val maxE = colEdge.maxOrNull()?.coerceAtLeast(1f) ?: 1f
        val thresh = maxE * 0.18f
        var left = (w * 0.05f).toInt()
        for (x in (w * 0.03f).toInt() until (w * 0.35f).toInt()) {
            if (colEdge[x] > thresh) {
                left = x
                break
            }
        }
        var right = (w * 0.95f).toInt()
        for (x in (w * 0.97f).toInt() downTo (w * 0.65f).toInt()) {
            if (colEdge[x] > thresh) {
                right = x
                break
            }
        }
        return if (right - left > w * 0.35f) left to right else (w * 0.06f).toInt() to (w * 0.94f).toInt()
    }

    private fun segmentHorizontalBays(
        luma: FloatArray,
        sat: FloatArray,
        w: Int,
        h: Int,
        x0: Int,
        x1: Int
    ): List<BandRegion> {
        val rowBoundaryScore = FloatArray(h)
        val rowDetailScore = FloatArray(h)

        for (y in 2 until h - 2) {
            var gradSum = 0f
            var detailSum = 0f
            var cnt = 0
            for (x in x0 until x1 step 2) {
                val idx = y * w + x
                val vGrad = abs(luma[(y + 1) * w + x] - luma[(y - 1) * w + x])
                val hGrad = abs(luma[idx + 1] - luma[idx - 1])
                gradSum += vGrad
                detailSum += hGrad + sat[idx] * 28f
                cnt++
            }
            rowBoundaryScore[y] = gradSum / cnt.coerceAtLeast(1)
            rowDetailScore[y] = detailSum / cnt.coerceAtLeast(1)
        }

        // Smooth boundary profile slightly
        val smooth = FloatArray(h) { y ->
            val a = (y - 2).coerceAtLeast(0)
            val b = (y + 2).coerceAtMost(h - 1)
            var s = 0f
            for (k in a..b) s += rowBoundaryScore[k]
            s / (b - a + 1)
        }

        val minGap = (h * 0.055f).toInt().coerceAtLeast(16)
        val meanSmooth = smooth.average().toFloat()
        val stdSmooth = sqrt(smooth.map { (it - meanSmooth) * (it - meanSmooth) }.average().toFloat())
        val peakThresh = meanSmooth + stdSmooth * 0.45f

        val peaks = mutableListOf<Int>()
        peaks += (h * 0.06f).toInt()
        var y = (h * 0.10f).toInt()
        val yLimit = (h * 0.94f).toInt()
        while (y < yLimit) {
            if (smooth[y] >= peakThresh && smooth[y] >= smooth[y - 1] && smooth[y] >= smooth[y + 1]) {
                val last = peaks.last()
                if (y - last >= minGap) {
                    peaks += y
                    y += minGap / 2
                    continue
                } else if (smooth[y] > smooth[last] && peaks.size > 1) {
                    peaks[peaks.lastIndex] = y
                }
            }
            y++
        }
        if (yLimit - peaks.last() > minGap) {
            peaks += yLimit
        }

        val avgDetail = rowDetailScore.average().toFloat().coerceAtLeast(1f)
        val bands = mutableListOf<BandRegion>()
        for (i in 0 until peaks.size - 1) {
            val ys = peaks[i]
            val ye = peaks[i + 1]
            val spanH = ye - ys
            if (spanH < minGap || spanH > h * 0.36f) continue
            var bandDetail = 0f
            for (ry in ys until ye) bandDetail += rowDetailScore[ry]
            bandDetail /= spanH
            if (bandDetail >= avgDetail * 0.55f) {
                bands += BandRegion(ys, ye)
            }
        }
        return bands.take(14)
    }

    private data class ValleyStats(val count: Int, val uniformity: Float, val avgSpacingRatio: Float)

    private fun countPortValleys(
        luma: FloatArray,
        w: Int,
        x0: Int,
        x1: Int,
        y0: Int,
        y1: Int
    ): ValleyStats {
        val span = (x1 - x0).coerceAtLeast(20)
        val profile = FloatArray(span)
        val ry0 = y0.coerceAtLeast(0)
        val ry1 = y1.coerceAtLeast(ry0 + 1)
        for (dx in 0 until span) {
            var s = 0f
            for (y in ry0 until ry1) {
                s += luma[y * w + (x0 + dx)]
            }
            profile[dx] = s / (ry1 - ry0)
        }

        val mean = profile.average().toFloat()
        val valleys = mutableListOf<Int>()
        val minStep = (span / 32).coerceAtLeast(3)
        var x = 2
        while (x < span - 2) {
            if (profile[x] < mean * 0.90f &&
                profile[x] <= profile[x - 1] &&
                profile[x] <= profile[x + 1]
            ) {
                if (valleys.isEmpty() || x - valleys.last() >= minStep) {
                    valleys += x
                    x += minStep
                    continue
                }
            }
            x++
        }

        if (valleys.size < 2) return ValleyStats(valleys.size, 0f, 1f)
        val gaps = (1 until valleys.size).map { (valleys[it] - valleys[it - 1]).toFloat() }
        val avgGap = gaps.average().toFloat().coerceAtLeast(1f)
        val variance = gaps.map { abs(it - avgGap) / avgGap }.average().toFloat()
        val uniformity = (1f - variance).coerceIn(0f, 1f)
        return ValleyStats(valleys.size, uniformity, avgGap / span.toFloat())
    }

    private fun detectActivePortSlots(
        luma: FloatArray,
        sat: FloatArray,
        w: Int,
        x0: Int,
        x1: Int,
        y0: Int,
        y1: Int,
        portCount: Int,
        twoRows: Boolean
    ): Set<Int> {
        val active = mutableSetOf<Int>()
        val cols = if (twoRows) (portCount + 1) / 2 else portCount
        val span = (x1 - x0).coerceAtLeast(10)
        val colW = span.toFloat() / cols.coerceAtLeast(1)
        val midY = (y0 + y1) / 2

        for (i in 0 until portCount) {
            val col = if (twoRows) i / 2 else i
            val row = if (twoRows) i % 2 else 0
            val sx0 = (x0 + col * colW).toInt().coerceIn(x0, x1 - 1)
            val sx1 = (x0 + (col + 1) * colW).toInt().coerceIn(sx0 + 1, x1)
            val sy0 = if (!twoRows || row == 0) y0 else midY
            val sy1 = if (!twoRows || row == 1) y1 else midY

            var satSum = 0f
            var brightCnt = 0
            var cnt = 0
            for (y in sy0 until sy1) {
                for (x in sx0 until sx1) {
                    val idx = y * w + x
                    satSum += sat[idx]
                    if (luma[idx] > 140f) brightCnt++
                    cnt++
                }
            }
            val avgSat = satSum / cnt.coerceAtLeast(1)
            val brightRatio = brightCnt.toFloat() / cnt.coerceAtLeast(1)
            if (avgSat > 0.24f || brightRatio > 0.22f) {
                active += (i + 1)
            }
        }
        return active
    }
}
