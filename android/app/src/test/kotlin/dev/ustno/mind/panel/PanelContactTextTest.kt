package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PanelContactTextTest {
    private fun call(name: String, args: Map<String, Any?> = emptyMap()) = QuickAskCall(name, null, null, null, args)

    @Test fun kindsOfContactTools() {
        assertEquals(ContactTool.Dial, PanelContactText.kind("dial"))
        assertEquals(ContactTool.Find, PanelContactText.kind("find_contact"))
        assertNull(PanelContactText.kind("set_alarm"))
        assertNull(PanelContactText.kind("web.search"))
    }

    @Test fun targetIsNameAndNumber() {
        assertEquals("Анна (+79991234567)", PanelContactText.target(call("dial", mapOf("name" to "Анна", "number" to "+79991234567"))))
    }

    @Test fun targetIsNameOrNumberAlone() {
        assertEquals("Анна", PanelContactText.target(call("dial", mapOf("name" to " Анна "))))
        assertEquals("112", PanelContactText.target(call("dial", mapOf("number" to "112"))))
    }

    @Test fun noTargetWithoutArguments() {
        assertNull(PanelContactText.target(call("dial")))
        assertNull(PanelContactText.target(call("dial", mapOf("name" to "  ", "number" to 5))))
    }
}
