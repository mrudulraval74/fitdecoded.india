package com.fitdecoded.india

import com.fitdecoded.india.domain.GoalText
import org.junit.Assert.assertEquals
import org.junit.Test

class GoalTextTest {
    private val kg: (Double) -> String = { "%.1f kg".format(it) }
    @Test fun maintainingSaysHoldingSteady() = assertEquals("Holding steady", GoalText.line(78.0, 77.5, 78.0, kg))
    @Test fun maintainingFarOffSaysWhichWay() = assertEquals("2.0 kg above goal", GoalText.line(78.0, 80.0, 78.0, kg))
    @Test fun losingSaysToLose() = assertEquals("5.0 kg to lose", GoalText.line(75.0, 80.0, 85.0, kg))
    @Test fun gainingSaysToGain() = assertEquals("3.0 kg to gain", GoalText.line(70.0, 67.0, 65.0, kg))
    @Test fun reached() = assertEquals("Goal reached", GoalText.line(75.0, 75.0, 85.0, kg))
}
