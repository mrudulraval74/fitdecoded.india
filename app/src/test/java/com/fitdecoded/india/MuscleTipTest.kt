package com.fitdecoded.india

import com.fitdecoded.india.ui.screens.train.muscleTip
import org.junit.Assert.assertTrue
import org.junit.Test

class MuscleTipTest {
    @Test fun emptyWeekSuggestsFullBody() = assertTrue(muscleTip(emptyMap()).contains("full-body"))
    @Test fun chestOnlySuggestsLegsFirst() = assertTrue(muscleTip(mapOf("Chest" to 6)).contains("Legs"))
    @Test fun noBackSuggestsPullDay() = assertTrue(muscleTip(mapOf("Chest" to 6, "Quadriceps" to 8)).contains("pull day"))
    @Test fun everythingTrained() = assertTrue(
        muscleTip(mapOf("Chest" to 6, "Back" to 8, "Quadriceps" to 8, "Abs" to 3)).contains("Nice work")
    )
}
