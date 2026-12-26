package com.fitdecoded.india

import com.fitdecoded.india.ai.DocumentScan
import com.fitdecoded.india.data.db.Medication
import com.fitdecoded.india.domain.MedicineUses
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MedicineUsesTest {
    @Test fun findsGenericsAndBrandsHoweverTheStrengthIsWritten() {
        listOf("Dolo 650", "dolo-650", "Dolo650", "Tab. DOLO 650 mg", "Paracetamol").forEach {
            assertEquals(it, "Fever and mild pain", MedicineUses.find(it))
        }
        assertEquals("Underactive thyroid (hypothyroidism)", MedicineUses.find("Thyronorm 50mcg"))
        assertEquals("Vitamin B12 deficiency", MedicineUses.find("Vitamin B12 1500 mcg"))
    }

    @Test fun neverGuessesFromPartOrSimilarNames() {
        listOf("", "Thyro", "Dol", "Metform", "Pantene", "Losarten", "Unknown brand 5 mg").forEach { assertNull(it, MedicineUses.find(it)) }
    }

    @Test fun longerNameWins() {
        assertEquals("Acidity with bloating or nausea", MedicineUses.find("Pan-D"))
        assertEquals("Acidity, heartburn and stomach ulcers", MedicineUses.find("Pan 40"))
        assertEquals("Type 2 diabetes", MedicineUses.find("Glycomet GP 1"))
    }

    @Test fun combinationsGiveEachUseOnce() {
        assertEquals("High blood pressure; High cholesterol, and lowering heart attack and stroke risk", MedicineUses.find("Telmisartan + Atorvastatin"))
        assertEquals("High blood pressure", MedicineUses.find("Telmisartan 40 + Amlodipine 5"))
        assertEquals("Type 2 diabetes, and sometimes PCOS", MedicineUses.find("Glimepiride + Metformin"))
    }

    @Test fun calciumSaltIsNotACalciumSupplement() {
        assertEquals("High cholesterol, and lowering heart attack and stroke risk", MedicineUses.find("Rosuvastatin Calcium 10 mg"))
        assertEquals("Calcium and vitamin D deficiency, bone health", MedicineUses.find("Calcium 500"))
    }

    @Test fun everyNameIsListedOnceAndFindsItsOwnUse() {
        val names = MedicineUses.names
        assertEquals(emptyList<String>(), names.groupBy { it.first }.filter { it.value.size > 1 }.keys.toList())
        names.forEach { (name, use) -> assertEquals(name, use, MedicineUses.find(name)) }
    }

    @Test fun showsWhetherTheUseIsACommonOneOrTheUsersOwn() {
        assertEquals("Commonly used for: High blood pressure", Medication(name = "Telma", usedFor = "High blood pressure", usedForIsCommon = true).useLine())
        assertEquals("Used for: Kidney protection", Medication(name = "Telma", usedFor = "Kidney protection").useLine())
        assertEquals("Commonly used for: High blood pressure", Medication(name = "Telma 40").useLine()) // added before uses were recorded
        assertNull(Medication(name = "Unlisted").useLine())
    }

    @Test fun scanKeepsAWrittenReasonApartFromTheCommonUse() {
        val m = DocumentScan.parseMedication(DocumentScan.parseObject("""{"name":"Ciplar","written_use":"Migraine","common_use":"High blood pressure"}"""))
        assertEquals("Migraine", m.writtenUse); assertEquals("High blood pressure", m.commonUse)
        assertEquals("", DocumentScan.parseMedication(DocumentScan.parseObject("""{"name":"Ciplar"}""")).commonUse)
    }
}
