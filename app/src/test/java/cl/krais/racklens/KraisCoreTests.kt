package cl.krais.racklens

import cl.krais.racklens.data.model.DeepLinkParser
import cl.krais.racklens.data.model.MatrixConfig
import cl.krais.racklens.data.model.MatrixGenerator
import cl.krais.racklens.data.model.MatrixLayout
import cl.krais.racklens.data.model.PortStatus
import cl.krais.racklens.data.model.RackItem
import cl.krais.racklens.data.model.RackUnitItem
import cl.krais.racklens.data.model.RackUnitType
import cl.krais.racklens.data.model.SchematicLayoutEngine
import cl.krais.racklens.network.PingEngine
import cl.krais.racklens.network.PingSample
import cl.krais.racklens.vision.RackVisionAnalyzer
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
        assertTrue(slots[0].y < slots[1].y)
        assertEquals(slots[0].x, slots[1].x, 0.01f)
    }

    @Test
    fun schematicLayoutEngine_generatesUnitsPortsAndPreservesAssignments() {
        val rackId = "rack-test"
        val units = listOf(
            RackUnitItem(
                id = "u-pp",
                rackId = rackId,
                sortOrder = 0,
                unitType = RackUnitType.PATCH_PANEL,
                name = "PP-01",
                portCount = 24,
                layout = MatrixLayout.ONE_ROW,
                blocks = 4
            ),
            RackUnitItem(
                id = "u-org",
                rackId = rackId,
                sortOrder = 1,
                unitType = RackUnitType.CABLE_ORGANIZER,
                name = "ORG-01",
                portCount = 0
            ),
            RackUnitItem(
                id = "u-sw",
                rackId = rackId,
                sortOrder = 2,
                unitType = RackUnitType.SWITCH,
                name = "SW-01",
                portCount = 24,
                sfpCount = 4,
                layout = MatrixLayout.TWO_ROWS_ZIGZAG,
                blocks = 2,
                hasPoe = true
            ),
            RackUnitItem(
                id = "u-fw",
                rackId = rackId,
                sortOrder = 3,
                unitType = RackUnitType.FIREWALL,
                name = "FW-01",
                portCount = 8,
                sfpCount = 2,
                layout = MatrixLayout.ONE_ROW,
                blocks = 2
            )
        )

        val geo = SchematicLayoutEngine.computeRackGeometry(units, declaredTotalU = 12)
        assertEquals(4, geo.units.size)
        assertEquals(0, geo.units[1].slots.size)
        assertEquals(28, geo.units[2].slots.size)
        assertEquals(10, geo.units[3].slots.size)

        val initialPorts = SchematicLayoutEngine.buildPortsForUnits(
            rackId = rackId,
            units = units,
            activeSlotsByUnitId = mapOf("u-pp" to setOf(1, 2))
        )
        assertEquals(24 + 28 + 10, initialPorts.size)
        assertEquals("P01", initialPorts[0].label)
        assertEquals(PortStatus.ACTIVE.key, initialPorts[0].status)

        val fwPorts = initialPorts.filter { it.unitId == "u-fw" }
        assertEquals("WAN1", fwPorts[0].label)
        assertEquals("WAN2", fwPorts[1].label)
        assertEquals("DMZ", fwPorts[2].label)
        assertEquals("MGMT", fwPorts[3].label)
        assertEquals("SFP1", fwPorts[8].label)

        // Assign Farmacia to PP-01 P01 and verify rebuilding preserves it
        val customized = initialPorts.map {
            if (it.unitId == "u-pp" && it.slotIndex == 0) {
                it.copy(office = "Farmacia", ip = "192.168.10.50", device = "PC Caja Farmacia")
            } else {
                it
            }
        }
        val rebuilt = SchematicLayoutEngine.buildPortsForUnits(rackId, units, customized)
        val preserved = rebuilt.first { it.unitId == "u-pp" && it.slotIndex == 0 }
        assertEquals("Farmacia", preserved.office)
        assertEquals("192.168.10.50", preserved.ip)
        assertEquals("PC Caja Farmacia", preserved.device)
    }

    @Test
    fun rackVisionAnalyzer_parsesGeminiJsonAndSnapsCapacities() {
        val sampleJson = """
            ```json
            {
              "suggestedName": "Rack Farmacia Central",
              "suggestedCode": "RACK-FARM-01",
              "estimatedTotalU": 12,
              "summary": "1 Patch Panel 24P, 1 Switch 24P PoE, 1 FortiGate Firewall",
              "confidence": 0.94,
              "units": [
                {
                  "unitType": "patch_panel",
                  "name": "PP-01",
                  "modelHint": "Cat6 24P",
                  "uHeight": 1,
                  "portCount": 24,
                  "sfpCount": 0,
                  "layout": "ONE_ROW",
                  "blocks": 4,
                  "activePortNumbers": [1, 2, 5]
                },
                {
                  "unitType": "firewall",
                  "name": "FW-EDGE",
                  "modelHint": "FortiGate 60F",
                  "uHeight": 1,
                  "portCount": 8,
                  "sfpCount": 2,
                  "layout": "ONE_ROW",
                  "blocks": 2,
                  "specialPortLabels": {"1": "WAN1", "2": "WAN2", "3": "DMZ"}
                }
              ]
            }
            ```
        """.trimIndent()

        val bp = RackVisionAnalyzer.parseGeminiBlueprintJson(sampleJson)
        assertEquals("Rack Farmacia Central", bp.suggestedName)
        assertEquals("RACK-FARM-01", bp.suggestedCode)
        assertTrue(bp.hasFirewall)
        assertEquals(2, bp.units.size)
        assertEquals(RackUnitType.PATCH_PANEL, bp.units[0].unitType)
        assertEquals(setOf(1, 2, 5), bp.units[0].activePortNumbers)
        assertEquals(RackUnitType.FIREWALL, bp.units[1].unitType)
        assertEquals("WAN1", bp.units[1].specialPortLabels[1])

        assertEquals(24, RackVisionAnalyzer.snapStandardPortCount(12, twoRows = true))
        assertEquals(48, RackVisionAnalyzer.snapStandardPortCount(24, twoRows = true))
        assertEquals(12, RackVisionAnalyzer.snapStandardPortCount(12, twoRows = false))
    }

    @Test
    fun deepLinkParser_parsesSchemeHttpAndTagCodes() {
        val racks = listOf(
            RackItem("rack-farmacia", "Farmacia", "RACK-01", "Piso 1", "", "KRAIS-01", "", 0L)
        )
        val t1 = DeepLinkParser.parse("krais://rack/rack-farmacia?port=sw01-p07", racks)
        assertNotNull(t1)
        assertEquals("rack-farmacia", t1?.rackIdOrCode)
        assertEquals("sw01-p07", t1?.portId)

        val t2 = DeepLinkParser.parse("https://ignaciocolun.github.io/Krais/?rack=rack-farmacia&port=pp01-01", racks)
        assertNotNull(t2)
        assertEquals("rack-farmacia", t2?.rackIdOrCode)
        assertEquals("pp01-01", t2?.portId)

        val t3 = DeepLinkParser.parse("KRAIS-01", racks)
        assertNotNull(t3)
        assertEquals("rack-farmacia", t3?.rackIdOrCode)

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
