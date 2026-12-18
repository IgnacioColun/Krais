package cl.krais.racklens.network

import cl.krais.racklens.data.model.PortItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlin.math.roundToInt

data class PingSample(
    val seq: Int,
    val ok: Boolean,
    val rttMs: Float?,
    val ttl: Int?,
    val status: String
)

data class PingResult(
    val ok: Boolean,
    val host: String,
    val resolvedIp: String,
    val simulated: Boolean,
    val sent: Int,
    val received: Int,
    val lossPct: Int,
    val minMs: Float?,
    val avgMs: Float?,
    val maxMs: Float?,
    val ttl: Int?,
    val samples: List<PingSample>,
    val note: String
)

data class TcpPortResult(
    val port: Int,
    val open: Boolean,
    val latencyMs: Float
)

object PingEngine {

    private val HOST_REGEX = Regex("^[a-zA-Z0-9._:-]{2,253}$")
    private val TIME_REGEX = Regex("time[=<]\\s*([\\d.,]+)\\s*ms", RegexOption.IGNORE_CASE)
    private val TTL_REGEX = Regex("ttl[=:]\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val IP_REGEX = Regex("\\b(\\d{1,3}(?:\\.\\d{1,3}){3})\\b")

    private val DEMO_RACK_IDS = setOf("rack-mdf-core", "rack-idf-bodega")

    fun isValidHost(raw: String): Boolean = HOST_REGEX.matches(raw.trim())

    fun parseSystemPingLine(output: String, seq: Int, fallbackMs: Float): PingSample {
        val timeMatch = TIME_REGEX.find(output)
        val rtt = timeMatch?.groupValues?.getOrNull(1)?.replace(',', '.')?.toFloatOrNull() ?: fallbackMs
        val ttl = TTL_REGEX.find(output)?.groupValues?.getOrNull(1)?.toIntOrNull()
        return PingSample(
            seq = seq,
            ok = true,
            rttMs = (rtt * 10f).roundToInt() / 10f,
            ttl = ttl,
            status = "ICMP Echo Reply"
        )
    }

    suspend fun pingOnceReal(host: String, seq: Int, timeoutMs: Int): Pair<PingSample, String> =
        withContext(Dispatchers.IO) {
            val clean = host.trim()
            val timeoutSec = ((timeoutMs + 999) / 1000).coerceIn(1, 5)
            val t0 = System.nanoTime()
            var resolvedIp = clean

            try {
                val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", timeoutSec.toString(), clean)
                    .redirectErrorStream(true)
                    .start()
                val out = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
                val exit = proc.waitFor()
                val elapsedMs = ((System.nanoTime() - t0) / 1_000_000.0).toFloat()

                if (exit == 0) {
                    val ipMatch = IP_REGEX.find(out)?.groupValues?.getOrNull(1)
                    if (!ipMatch.isNullOrBlank()) resolvedIp = ipMatch
                    return@withContext parseSystemPingLine(out, seq, elapsedMs) to resolvedIp
                }

                // Fallback to Java InetAddress reachability if system ping was blocked
                if (out.contains("Operation not permitted", ignoreCase = true) ||
                    out.contains("Permission denied", ignoreCase = true)
                ) {
                    val addr = InetAddress.getByName(clean)
                    val reachable = addr.isReachable(timeoutMs)
                    val dt = ((System.nanoTime() - t0) / 1_000_000.0).toFloat()
                    resolvedIp = addr.hostAddress ?: clean
                    return@withContext if (reachable) {
                        PingSample(seq, true, (dt * 10f).roundToInt() / 10f, null, "Reachable (Fallback)") to resolvedIp
                    } else {
                        PingSample(seq, false, null, null, "Timeout / No alcanzable") to resolvedIp
                    }
                }

                PingSample(seq, false, null, null, "Timeout / Sin respuesta") to resolvedIp
            } catch (e: Exception) {
                PingSample(seq, false, null, null, e.message ?: "Error de red") to resolvedIp
            }
        }

    suspend fun runPingBurst(
        host: String,
        count: Int,
        timeoutMs: Int,
        rackId: String,
        port: PortItem?,
        allowDemoFallback: Boolean
    ): PingResult {
        val clean = host.trim()
        require(isValidHost(clean)) { "Dirección IP o hostname inválido" }

        val samples = mutableListOf<PingSample>()
        var resolved = clean
        for (seq in 1..count.coerceIn(1, 10)) {
            val (sample, ip) = pingOnceReal(clean, seq, timeoutMs)
            samples += sample
            if (ip.isNotBlank()) resolved = ip
            if (seq < count) delay(150)
        }

        val realRtts = samples.mapNotNull { if (it.ok) it.rttMs else null }
        if (realRtts.isEmpty() && allowDemoFallback && rackId in DEMO_RACK_IDS) {
            return runDemoSimulatedPing(clean, count, port)
        }

        return summarizeSamples(
            host = clean,
            resolvedIp = resolved,
            simulated = false,
            samples = samples,
            note = if (realRtts.isNotEmpty()) {
                "Ping ICMP nativo ejecutado desde el dispositivo Android."
            } else {
                "El nodo no respondió al ping ICMP. Verifica que estés en la misma VLAN/Wi-Fi o que el firewall no bloquee ICMP."
            }
        )
    }

    private suspend fun runDemoSimulatedPing(host: String, count: Int, port: PortItem?): PingResult {
        val isDown = port?.status == "down"
        val isTrunk = port?.status == "trunk"
        val base = if (isTrunk) 1.1f else if (port?.type == "sfp") 1.5f else 2.8f
        val samples = mutableListOf<PingSample>()

        for (seq in 1..count.coerceIn(1, 10)) {
            delay(140)
            if (isDown) {
                samples += PingSample(seq, false, null, null, "Request timed out (Demo)")
            } else {
                val jitter = (kotlin.math.sin(seq * 1.9 + host.length) * 0.6f + 0.7f)
                val rtt = ((base + jitter) * 10f).roundToInt() / 10f
                samples += PingSample(seq, true, rtt, 64, "ICMP Echo Reply (Demo)")
            }
        }
        return summarizeSamples(
            host = host,
            resolvedIp = host,
            simulated = true,
            samples = samples,
            note = "Simulación en rack demo (IP privada de ejemplo no presente en tu Wi-Fi actual)."
        )
    }

    fun summarizeSamples(
        host: String,
        resolvedIp: String,
        simulated: Boolean,
        samples: List<PingSample>,
        note: String
    ): PingResult {
        val rtts = samples.mapNotNull { if (it.ok) it.rttMs else null }
        val sent = samples.size.coerceAtLeast(1)
        val recv = rtts.size
        val loss = (((sent - recv) * 100f) / sent).roundToInt()
        val ttl = samples.lastOrNull { it.ttl != null }?.ttl
        return PingResult(
            ok = recv > 0,
            host = host,
            resolvedIp = resolvedIp,
            simulated = simulated,
            sent = sent,
            received = recv,
            lossPct = loss,
            minMs = rtts.minOrNull(),
            avgMs = if (rtts.isNotEmpty()) ((rtts.average().toFloat()) * 10f).roundToInt() / 10f else null,
            maxMs = rtts.maxOrNull(),
            ttl = ttl,
            samples = samples,
            note = note
        )
    }

    suspend fun probeTcpPorts(
        host: String,
        ports: List<Int> = listOf(22, 80, 443, 3389, 8080, 8291),
        timeoutMs: Int = 800
    ): List<TcpPortResult> = withContext(Dispatchers.IO) {
        val clean = host.trim()
        require(isValidHost(clean)) { "Host inválido" }
        ports.map { port ->
            async {
                val t0 = System.nanoTime()
                var open = false
                try {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(clean, port), timeoutMs)
                        open = true
                    }
                } catch (_: Exception) {
                    open = false
                }
                val ms = (((System.nanoTime() - t0) / 1_000_000.0).toFloat() * 10f).roundToInt() / 10f
                TcpPortResult(port = port, open = open, latencyMs = ms)
            }
        }.awaitAll()
    }
}
