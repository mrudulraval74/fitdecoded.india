package com.fitdecoded.india

import com.fitdecoded.india.domain.AiFoodGuesses
import com.fitdecoded.india.domain.MealTextParser
import com.fitdecoded.india.owner.webSources
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiFoodGuessTest {
    @Test fun parsesPlainAndFencedJson() {
        val g = AiFoodGuesses.parse("""```json
            {"name":"kaju kari nu shaak (cashew curry)","grams":150,"kcal":300,"protein":7,"carbs":15,"fat":23,"fibre":2,"diet":"veg","confidence":0.6}
            ```""")
        assertNotNull(g); g!!
        assertEquals("Kaju kari nu shaak (cashew curry)", g.name)
        assertEquals(150.0, g.grams, 0.0)
        assertEquals("veg", g.diet)
    }

    @Test fun acceptsItemsWrapperAndDietSpellings() {
        val g = AiFoodGuesses.parse("""{"items":[{"name":"Chicken curry","grams":150,"kcal":225,"protein":22,"carbs":6,"fat":13,"diet":"Non-Vegetarian"}]}""")!!
        assertEquals("nonveg", g.diet)
        assertEquals("vegan", AiFoodGuesses.parse("""{"name":"Dal","grams":150,"kcal":150,"diet":"vegan"}""")!!.diet)
    }

    @Test fun unknownDietIsNeverTreatedAsVeg() {
        val g = AiFoodGuesses.parse("""{"name":"Mystery dish","grams":100,"kcal":200}""")!!
        assertFalse(AiFoodGuesses.toFoodItem(g).isVegetarian)
    }

    @Test fun rejectsNonFoodAndGarbage() {
        assertNull(AiFoodGuesses.parse("""{"name":""}"""))
        assertNull(AiFoodGuesses.parse("sorry, I can't help"))
        assertNull(AiFoodGuesses.parse("""{"name":"Water","grams":250,"kcal":0}"""))
    }

    @Test fun convertsPortionTotalsToPer100g() {
        val g = AiFoodGuesses.parse("""{"name":"Tuver tameta shaak","grams":150,"kcal":180,"protein":7.5,"carbs":21,"fat":7.5,"fibre":6.75,"diet":"vegan"}""")!!
        val f = AiFoodGuesses.toFoodItem(g)
        assertEquals(120.0, f.kcalPer100, 0.01)
        assertEquals(5.0, f.proteinPer100, 0.01)
        assertEquals(14.0, f.carbsPer100, 0.01)
        assertEquals(5.0, f.fatPer100, 0.01)
        assertEquals(150.0, f.servingGrams, 0.0)
        assertEquals("1 serving (150 g)", f.servingName)
        assertTrue(f.isCustom && f.isVegan && f.isVegetarian)
        assertEquals(AiFoodGuesses.SOURCE, f.source)
    }

    @Test fun clampsImpossibleValuesSoTheFoodCanBeSaved() {
        val g = AiFoodGuesses.parse("""{"name":"Ghee laddoo","grams":10,"kcal":200,"protein":5,"carbs":8,"fat":9,"diet":"veg"}""")!!
        val f = AiFoodGuesses.toFoodItem(g)
        assertTrue(f.kcalPer100 <= 950.0)
        assertTrue(f.proteinPer100 + f.carbsPer100 + f.fatPer100 <= 100.05)
    }

    @Test fun per100gAnswersAreMultipliedByTheApp() {
        val g = AiFoodGuesses.parse("""Here is what I found: {"name":"Masala chips","grams":30,"kcal":540,"protein":7,"carbs":53,"fat":34,"fibre":4,"per100g":true,"diet":"veg","confidence":0.9}""")!!
        assertEquals(162.0, g.kcal, 0.01)
        assertEquals(10.2, g.fat, 0.01)
        assertEquals(540.0, AiFoodGuesses.toFoodItem(g).kcalPer100, 0.01)
    }

    @Test fun internetAnswersKeepTheirWebsitesAndSaySo() {
        val o = Json.parseToJsonElement("""{"text":"x","search_html":"<div>chip</div>","sources":[{"title":"tarladalal.com","uri":"https://a.example/1"},{"title":"bad","uri":"javascript:alert(1)"}]}""") as JsonObject
        val web = webSources(o)!!
        assertEquals(listOf("tarladalal.com"), web.sources.map { it.title })
        assertEquals("<div>chip</div>", web.searchHtml)
        val g = AiFoodGuesses.parse("""{"name":"Dal","grams":150,"kcal":150,"diet":"vegan"}""")!!.copy(web = web)
        assertEquals(AiFoodGuesses.WEB_SOURCE, AiFoodGuesses.toFoodItem(g).source)
        assertTrue(MealTextParser.isEstimatedSource(AiFoodGuesses.WEB_SOURCE)) // still shown as an estimate
        assertNull(webSources(Json.parseToJsonElement("""{"text":"x"}""") as JsonObject))
    }
}
