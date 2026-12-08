package com.fitdecoded.india

import com.fitdecoded.india.ai.AiException
import com.fitdecoded.india.ai.DocumentScan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DocumentScanTest {
    @Test fun reportKeepsKnownTestsAndBloodPressurePairs() {
        val o = DocumentScan.parseObject("""```json
            {"date":"2026-11-14","lab":"SRL","results":[
              {"type":"fasting_glucose","value":100.8},
              {"type":"creatinine","value":0.9},
              {"type":"blood_pressure","value":128,"secondary":84},
              {"type":"blood_pressure","value":130,"secondary":null},
              {"type":"ldl","value":"138 mg/dL"}]}```""")
        val r = DocumentScan.parseReport(o)
        assertEquals(listOf("fasting_glucose", "blood_pressure", "ldl"), r.map { it.type })
        assertEquals(84.0, r[1].secondary!!, 0.0)
        assertEquals(138.0, r[2].value, 0.0)
        assertEquals(java.time.LocalDate.of(2026, 11, 14).toEpochDay(), r[0].epochDay)
        assertEquals("SRL", r[0].labName)
    }

    @Test fun reportIgnoresFutureOrMissingDates() {
        val r = DocumentScan.parseReport(DocumentScan.parseObject("""{"date":"2999-01-01","results":[{"type":"hba1c","value":5.9}]}"""))
        assertNull(r.single().epochDay)
    }

    @Test fun supplementFallsBackToOtherCategory() {
        val s = DocumentScan.parseSupplement(DocumentScan.parseObject("""{"name":"Fish oil","brand":"HK","category":"omega","serving_size":2,"serving_unit":"capsule","directions":"","pack_quantity":60}"""))
        assertEquals("other", s.category); assertEquals(2.0, s.servingSize!!, 0.0); assertEquals(60.0, s.packQuantity!!, 0.0)
    }

    @Test(expected = AiException::class) fun medicationNeedsAName() {
        DocumentScan.parseMedication(DocumentScan.parseObject("""{"name":"","dosage":"500 mg"}"""))
    }
}
