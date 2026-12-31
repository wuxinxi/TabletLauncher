package cn.xxstudy.launcher.utils

import org.junit.Assert.assertEquals
import org.junit.Test

class LEDManagerFrameTest {
    @Test
    fun frameRepeatsColorForEveryLamp() {
        val frame = LEDManager.frameOf(LEDManager.LEDColor(10, 0, 255))
        val values = frame.trim().split(Regex("\\s+"))
        assertEquals(36, values.size)
        repeat(12) { index ->
            assertEquals("10", values[index * 3])
            assertEquals("0", values[index * 3 + 1])
            assertEquals("255", values[index * 3 + 2])
        }
    }
}
