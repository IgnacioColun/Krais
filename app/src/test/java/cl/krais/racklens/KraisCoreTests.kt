package cl.krais.racklens

import cl.krais.racklens.data.model.DeepLinkParser
import cl.krais.racklens.data.model.MatrixConfig
import cl.krais.racklens.data.model.MatrixGenerator
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.network.PingEngine
import cl.krais.racklens.network.PingSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KraisCoreTests {

    @Test
    fun matrixGenerator_24PortsZigzag_alignsTwoRowsAndTwoBlocks() {
        val cfg = MatrixConfig(
            count = 24,
            layout = MatrixLayout.TWO_ROWS_ZIGZAG,
            blocks = 2,
            prefix = "Gi1/0/",
            startNum = 1,
            boxX = 10f,
            boxY = 20f,
            boxW = 80f,
            boxH = 20f
        )
        val slots = MatrixGenerator.computeSlots(cfg)
        assertEquals(24, slots.size)
        assertEquals("Gi1/0/1", slots[0].label)
        assertEquals("Gi1/0/2", slots[1].label)
        assertEquals("Gi1/0/24", slots[23].label)
        // Odd ports on top row, even ports on bottom row
        assertTrue(slots[0].y < slots[1].y)
        assertEquals(slots[0].x, slots[1].x, 0.01f)
    }

    @Test
    fun deepLinkParser_parsesSchemeHttpAndTagCodes() {
        val racks = listOf(
            RackItem("rack-mdf-core", "MDF", "MDF-CORE-01", "Piso 1", "", "KRAIS-MDF-01", "demo:mdf", 0L)
        )
        val t1 = DeepLinkParser.parse("krais://rack/rack-mdf-core?port=sw01-p07", racks)
        assertNotNull(t1)
        assertEquals("rack-mdf-core", t1?.rackIdOrCode)
        assertEquals("sw01-p07", t1?.portId)

        val t2 = DeepLinkParser.parse("https://ignaciocolun.github.io/Krais/?rack=rack-mdf-core&port=pp01-01", racks)
        assertNotNull(t2)
        assertEquals("rack-mdf-core", t2?.rackIdOrCode)
        assertEquals("pp01-01", t2?.portId)

        val t3 = DeepLinkParser.parse("KRAIS-MDF-01", racks)
        assertNotNull(t3)
        assertEquals("rack-mdf-core", t3?.rackIdOrCode)

        assertNull(DeepLinkParser.parse("UNKNOWN-TAG", racks))
    }

    @Test
    fun pingEngine_validatesHostsAndParsesAndroidOutput() {
        assertTrue(PingEngine.isValidHost("192.168.10.21"))
        assertTrue(PingEngine.isValidHost("switch-core.local"))
        assertFalse(PingEngine.isValidHost("192.168.1.1; rm -rf /"))
        assertFalse(PingEngine.isValidHost(""))

        val sample = PingEngine.parseSystemPingLine(
            "64 bytes from 192.168.30.11: icmp_seq=1 ttl=64 time=4.32 ms",
            seq = 1,
            fallbackMs = 9.0f
        )
        assertTrue(sample.ok)
        assertEquals(64, sample.ttl)
        assertEquals(4.3f, sample.rttMs)

        val summary = PingEngine.summarizeSamples(
            host = "192.168.30.11",
            resolvedIp = "192.168.30.11",
            simulated = false,
            samples = listOf(sample, PingSample(2, false, null, null, "Timeout")),
            note = "Test"
        )
        assertTrue(summary.ok)
        assertEquals(2, summary.sent)
        assertEquals(1, summary.received)
        assertEquals(50, summary.lossPct)
    }
}
