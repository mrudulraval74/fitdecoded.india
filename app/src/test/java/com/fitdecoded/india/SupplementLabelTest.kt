package com.fitdecoded.india

import com.fitdecoded.india.ai.LabelLine
import com.fitdecoded.india.ai.SupplementLabelParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SupplementLabelTest {
    private fun line(text: String, left: Int, top: Int, right: Int, bottom: Int) = LabelLine(text, left, top, right, bottom)

    /** The words and positions on the front of a real creatine tub. */
    private val creatine = listOf(
        line("wellversed", 560, 938, 680, 958), line("WELLCORE", 515, 972, 735, 1022),
        line("BOOSTS ATP PRODUCTION", 1065, 960, 1160, 975), line("ZERO SIDE EFFECTS", 1065, 1000, 1145, 1015),
        line("MICRONISED", 445, 1094, 810, 1150), line("CREATINE", 445, 1152, 1025, 1242), line("MONOHYDRATE", 445, 1252, 1020, 1322),
        line("THE ULTIMATE FUEL FOR MUSCLE GROWTH", 460, 1335, 1005, 1385),
        line("83 SERVINGS", 460, 1415, 590, 1445), line("PER CONTAINER", 510, 1448, 640, 1472),
        line("3G CREATINE", 690, 1415, 845, 1445), line("MONOHYDRATE*", 755, 1448, 900, 1472),
        line("NUTRACEUTICAL", 945, 1415, 1055, 1440), line("FRUIT FUSION", 460, 1575, 630, 1610), line("307g | 10.83oz", 795, 1600, 980, 1640),
    )

    /** The words and positions on the front of a real mass gainer jar. */
    private val gainer = listOf(
        line("MORA", 500, 180, 580, 200), line("SUPPLEMENT", 505, 205, 690, 225),
        line("Most Effective Muscle Growth Formula", 270, 1250, 860, 1300), line("ANABOLIC GAINER", 270, 1265, 1140, 1440),
        line("BUILD MUSCLE FASTER | EFFECTIVE DIGESTION AND ABSORPTION", 280, 1445, 805, 1475),
        line("CARBS", 360, 1520, 495, 1565), line("63.82g", 390, 1575, 460, 1600), line("KCAL", 610, 1550, 725, 1595), line("389", 645, 1600, 690, 1620),
        line("DOUBLE CHOCOLATE FLAVOUR | 25 SERVINGS | NET WT. 1 kg", 290, 1630, 905, 1665),
        line("1 Serving of MS Anabolic Gainer (Per Serving", 160, 1740, 400, 1765), line("Approx 1 scoop in 200-250 ml Water", 170, 1770, 410, 1795),
    )

    @Test fun readsACreatineTub() {
        val s = SupplementLabelParser.parse(creatine)!!
        assertEquals("Micronised Creatine Monohydrate", s.name)
        assertEquals("Wellcore", s.brand)
        assertEquals("creatine", s.category)
        assertEquals("scoop", s.servingUnit)
        assertNull(s.servingSize) // not printed on the front, so not guessed
        assertEquals(83.0, s.packQuantity!!, 0.0)
    }

    @Test fun readsAMassGainerJar() {
        val s = SupplementLabelParser.parse(gainer)!!
        assertEquals("Anabolic Gainer", s.name)
        assertEquals("Mora Supplement", s.brand)
        assertEquals("mass_gainer", s.category)
        assertEquals(25.0, s.packQuantity!!, 0.0)
        assertEquals("Approx 1 scoop in 200-250 ml Water", s.directions)
    }

    @Test fun ingredientsDoNotDecideTheType() {
        val s = SupplementLabelParser.parse(listOf(line("GOLD STANDARD", 0, 0, 400, 60), line("100% WHEY", 0, 70, 400, 170), line("With creatine and digestive enzymes", 0, 300, 400, 320)))!!
        assertEquals("whey", s.category)
    }

    @Test fun readsServingSizeAndCapsules() {
        val s = SupplementLabelParser.parse(listOf(line("Fish Oil", 0, 0, 300, 80), line("Serving size: 2 capsules", 0, 200, 300, 220), line("60 Capsules", 0, 230, 300, 250)))!!
        assertEquals("Fish Oil", s.name); assertEquals("capsule", s.servingUnit)
        assertEquals(2.0, s.servingSize!!, 0.0); assertEquals(60.0, s.packQuantity!!, 0.0)
    }

    @Test fun ignoresPhotosWithoutASupplement() {
        assertNull(SupplementLabelParser.parse(emptyList()))
        assertNull(SupplementLabelParser.parse(listOf(line("Max 180 kg d=100 g", 0, 0, 300, 30), line("Eagle", 0, 60, 100, 100))))
    }
}
