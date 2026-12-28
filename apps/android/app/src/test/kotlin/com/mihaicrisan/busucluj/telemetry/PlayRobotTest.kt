package com.mihaicrisan.busucluj.telemetry

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayRobotTest {
    @Test
    fun `Test Lab's setting marks a robot whatever the model`() {
        assertTrue(isPlayRobot(testLabSetting = "true", model = "Pixel 9"))
    }

    @Test
    fun `Play's emulated phone is a robot without the setting`() {
        assertTrue(isPlayRobot(testLabSetting = null, model = "OnePlus8Pro"))
    }

    @Test
    fun `real phones are not robots`() {
        for (model in listOf("IN2020", "IN2021", "IN2023", "IN2025", "SM-G991B")) {
            assertFalse(model, isPlayRobot(testLabSetting = null, model = model))
        }
    }
}
