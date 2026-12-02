package dev.ustno.mind.assist

import org.junit.Assert.assertEquals
import org.junit.Test

class MindDeviceFactsTest {
    @Test fun showsAComponentName() {
        val value = "dev.ustno.mind/dev.ustno.mind.assist.MindAssistantService"
        assertEquals(value, mindSettingValue(value))
    }

    @Test fun showsAnUnsetSettingAsNull() {
        assertEquals("null", mindSettingValue(null))
    }

    @Test fun hidesAnythingElseBehindItsLength() {
        assertEquals("text(len=11)", mindSettingValue("hello world"))
        assertEquals("text(len=0)", mindSettingValue(""))
    }
}
