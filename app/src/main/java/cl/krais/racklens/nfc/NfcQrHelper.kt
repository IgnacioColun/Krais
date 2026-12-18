package cl.krais.racklens.nfc

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.nfc.NdefMessage
import android.nfc.NdefRecord
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.nfc.tech.Ndef
import android.nfc.tech.NdefFormatable
import android.os.Build
import androidx.camera.core.ImageProxy
import cl.krais.racklens.data.model.RackItem
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.Charset

object NfcQrHelper {

    fun generateQrBitmap(content: String, sizePx: Int = 512): Bitmap {
        val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx)
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val pixels = IntArray(sizePx * sizePx)
        for (y in 0 until sizePx) {
            val offset = y * sizePx
            for (x in 0 until sizePx) {
                pixels[offset + x] = if (matrix.get(x, y)) 0xFF090D16.toInt() else Color.WHITE
            }
        }
        bmp.setPixels(pixels, 0, sizePx, 0, 0, sizePx, sizePx)
        return bmp
    }

    fun buildCabinetLabelFile(context: Context, rack: RackItem, deepUri: String): File {
        val width = 1280
        val height = 560
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.WHITE)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            style = Paint.Style.STROKE
            strokeWidth = 8f
        }
        canvas.drawRoundRect(RectF(6f, 6f, width - 6f, height - 6f), 28f, 28f, borderPaint)

        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRect(6f, 6f, width - 6f, 114f, headerPaint)

        val titleBarPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF38BDF8.toInt()
            textSize = 38f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("KRAIS · INTERACTIVE RACK LENS", 44f, 74f, titleBarPaint)

        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF10B981.toInt()
            textSize = 30f
            textAlign = Paint.Align.RIGHT
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("NFC + QR", width - 44f, 72f, badgePaint)

        val qrBmp = generateQrBitmap(deepUri, 340)
        canvas.drawBitmap(qrBmp, 52f, 152f, null)
        qrBmp.recycle()

        val codePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 54f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(rack.code, 440f, 212f, codePaint)

        val namePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF334155.toInt()
            textSize = 34f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(rack.name.take(36), 440f, 266f, namePaint)

        val locPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF475569.toInt()
            textSize = 28f
        }
        canvas.drawText(rack.location.take(44), 440f, 316f, locPaint)

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFF1F5F9.toInt()
            style = Paint.Style.FILL
        }
        canvas.drawRoundRect(RectF(440f, 348f, width - 44f, 446f), 16f, 16f, boxPaint)

        val monoPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF0F172A.toInt()
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText("TAG NFC: ${rack.nfcTagId.ifBlank { rack.id }}", 464f, 390f, monoPaint)
        monoPaint.color = 0xFF475569.toInt()
        monoPaint.textSize = 22f
        canvas.drawText(deepUri.take(48), 464f, 426f, monoPaint)

        val footPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF059669.toInt()
            textSize = 25f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Escanea el QR o acerca tu celular al NFC para ver puertos y hacer Ping", 440f, 502f, footPaint)

        val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
        val outFile = File(exportsDir, "krais-etiqueta-${rack.code.lowercase().replace(Regex("[^a-z0-9]+"), "-")}.png")
        FileOutputStream(outFile).use { fos ->
            bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        bmp.recycle()
        return outFile
    }

    @Suppress("DEPRECATION")
    fun extractTagFromIntent(intent: Intent?): Tag? {
        if (intent == null) return null
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
        } else {
            intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
        }
    }

    @Suppress("DEPRECATION")
    fun extractNdefPayload(intent: Intent?): String? {
        if (intent == null) return null
        intent.dataString?.takeIf { it.isNotBlank() }?.let { return it }

        val rawMsgs = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES, NdefMessage::class.java)
        } else {
            intent.getParcelableArrayExtra(NfcAdapter.EXTRA_NDEF_MESSAGES)
        }

        if (rawMsgs != null) {
            for (raw in rawMsgs) {
                val msg = raw as? NdefMessage ?: continue
                for (rec in msg.records) {
                    rec.toUri()?.toString()?.takeIf { it.isNotBlank() }?.let { return it }
                    if (rec.tnf == NdefRecord.TNF_WELL_KNOWN && rec.type.contentEquals(NdefRecord.RTD_TEXT)) {
                        val payload = rec.payload
                        if (payload.isNotEmpty()) {
                            val encoding = if ((payload[0].toInt() and 128) == 0) Charsets.UTF_8 else Charset.forName("UTF-16")
                            val langLen = payload[0].toInt() and 63
                            if (1 + langLen <= payload.size) {
                                return String(payload, 1 + langLen, payload.size - 1 - langLen, encoding)
                            }
                        }
                    }
                }
            }
        }

        val tag = extractTagFromIntent(intent)
        return tag?.id?.joinToString("") { "%02X".format(it) }
    }

    fun writeNdefTag(tag: Tag, uriString: String): Result<Unit> {
        return try {
            val uriRecord = NdefRecord.createUri(uriString)
            val appRecord = NdefRecord.createApplicationRecord("cl.krais.racklens")
            val message = NdefMessage(arrayOf(uriRecord, appRecord))

            val ndef = Ndef.get(tag)
            if (ndef != null) {
                ndef.connect()
                if (!ndef.isWritable) {
                    ndef.close()
                    return Result.failure(IllegalStateException("La etiqueta NFC está protegida contra escritura."))
                }
                val size = message.toByteArray().size
                if (ndef.maxSize < size) {
                    // Try writing URI record alone if tag is small (e.g. NTAG213 has 137 bytes)
                    val compactMsg = NdefMessage(arrayOf(uriRecord))
                    if (ndef.maxSize < compactMsg.toByteArray().size) {
                        ndef.close()
                        return Result.failure(IllegalStateException("Memoria insuficiente en el tag NFC (${ndef.maxSize} bytes)."))
                    }
                    ndef.writeNdefMessage(compactMsg)
                } else {
                    ndef.writeNdefMessage(message)
                }
                ndef.close()
                Result.success(Unit)
            } else {
                val formatable = NdefFormatable.get(tag)
                    ?: return Result.failure(IllegalStateException("Etiqueta no compatible con NDEF."))
                formatable.connect()
                formatable.format(message)
                formatable.close()
                Result.success(Unit)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private val qrReader = MultiFormatReader().apply {
        setHints(mapOf(DecodeHintType.POSSIBLE_FORMATS to listOf(BarcodeFormat.QR_CODE)))
    }

    fun decodeQrFromImageProxy(imageProxy: ImageProxy): String? {
        val plane = imageProxy.planes.firstOrNull() ?: return null
        val buffer = plane.buffer
        val data = ByteArray(buffer.remaining())
        buffer.get(data)
        val width = imageProxy.width
        val height = imageProxy.height
        return try {
            val source = PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)
            val bitmap = BinaryBitmap(HybridBinarizer(source))
            qrReader.decodeWithState(bitmap).text
        } catch (_: Exception) {
            null
        } finally {
            qrReader.reset()
        }
    }
}
