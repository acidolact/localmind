package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindContactPlansTest {
    private fun entry(name: String, vararg numbers: Pair<String, String>) =
        ContactEntry(name, numbers.map { ContactNumber(it.first, it.second) })

    private val people = listOf(
        entry("Мама", "+79990000001" to "mobile"),
        entry("Иван Петров", "+79990000002" to "mobile"),
        entry("Иван Сидоров", "+79990000003" to "mobile"),
        entry("Анна", "+79991112233" to "mobile", "84950000000" to "work"),
        entry("Елка", "+79990000004" to "home"),
    )

    @Test fun handlesTwoTools() {
        assertTrue(MindContactPlans.handles("dial"))
        assertTrue(MindContactPlans.handles("find_contact"))
        assertTrue(!MindContactPlans.handles("set_alarm"))
    }

    @Test fun cleanNumberKeepsDigitsAndPlus() {
        assertEquals("+79991234567", MindContactPlans.cleanNumber("+7 (999) 123-45-67"))
        assertEquals("89991234567", MindContactPlans.cleanNumber(" 8 999 123 45 67 "))
        assertEquals("112", MindContactPlans.cleanNumber("112"))
    }

    @Test fun cleanNumberRefusesServiceCodesAndJunk() {
        assertNull(MindContactPlans.cleanNumber("*21#"))
        assertNull(MindContactPlans.cleanNumber("12"))
        assertNull(MindContactPlans.cleanNumber("+7+999123"))
        assertNull(MindContactPlans.cleanNumber("abc"))
        assertNull(MindContactPlans.cleanNumber("1234567890123456"))
        assertNull(MindContactPlans.cleanNumber(null))
        assertNull(MindContactPlans.cleanNumber(123))
    }

    @Test fun dialByNumber() {
        assertEquals(
            ContactPlan.DialNumber("+79991234567"),
            MindContactPlans.plan("dial", mapOf("number" to "+7 999 123-45-67", "name" to "Мама")),
        )
    }

    @Test fun dialByNameWhenNumberIsMissingOrBad() {
        assertEquals(ContactPlan.ByName("мама", true), MindContactPlans.plan("dial", mapOf("name" to "  мама ")))
        assertEquals(ContactPlan.ByName("мама", true), MindContactPlans.plan("dial", mapOf("name" to "мама", "number" to "*21#")))
    }

    @Test fun dialWithoutWhoIsInvalid() {
        assertTrue(MindContactPlans.plan("dial", emptyMap<String, Any>()) is ContactPlan.Invalid)
        assertTrue(MindContactPlans.plan("dial", mapOf("number" to "*21#")) is ContactPlan.Invalid)
        assertTrue(MindContactPlans.plan("dial", null) is ContactPlan.Invalid)
    }

    @Test fun findNeedsAName() {
        assertEquals(ContactPlan.ByName("Анна Б", false), MindContactPlans.plan("find_contact", mapOf("name" to " Анна   Б ")))
        assertTrue(MindContactPlans.plan("find_contact", emptyMap<String, Any>()) is ContactPlan.Invalid)
        assertTrue(MindContactPlans.plan("other", null) is ContactPlan.Invalid)
    }

    @Test fun longNameIsCut() {
        val plan = MindContactPlans.plan("find_contact", mapOf("name" to "я".repeat(200))) as ContactPlan.ByName
        assertEquals(80, plan.name.length)
    }

    @Test fun groupJoinsRowsOfOnePerson() {
        val rows = listOf(
            ContactRow(1, "Анна ", "+7 999 111-22-33", 2),
            ContactRow(1, "Анна", "+79991112233", 2),
            ContactRow(1, "Анна", "8 495 000 00 00", 3),
            ContactRow(2, "", "123 456", 2),
            ContactRow(3, "Sip", "sip:abc", 2),
        )
        assertEquals(
            listOf(entry("Анна", "+79991112233" to "mobile", "84950000000" to "work")),
            MindContactPlans.group(rows),
        )
    }

    @Test fun findByDeclinedName() {
        assertEquals(listOf("Мама"), MindContactPlans.find("маме", people).map { it.name })
        assertEquals(listOf("Анна"), MindContactPlans.find("Анне", people).map { it.name })
        assertEquals(listOf("Иван Петров"), MindContactPlans.find("Ивану Петрову", people).map { it.name })
    }

    @Test fun findByFirstNameGivesAll() {
        assertEquals(listOf("Иван Петров", "Иван Сидоров"), MindContactPlans.find("иван", people).map { it.name })
    }

    @Test fun fullNameWins() {
        assertEquals(listOf("Иван Сидоров"), MindContactPlans.find("Иван сидоров", people).map { it.name })
    }

    @Test fun yoIsE() {
        assertEquals(listOf("Елка"), MindContactPlans.find("ёлка", people).map { it.name })
    }

    @Test fun nothingFound() {
        assertTrue(MindContactPlans.find("зина", people).isEmpty())
        assertTrue(MindContactPlans.find("  ", people).isEmpty())
    }

    @Test fun dialsTheOnlyNumber() {
        assertEquals(
            ContactOutcome.Dial("+79990000001", "Мама"),
            MindContactPlans.outcome("маме", true, people),
        )
    }

    @Test fun dialsTheMobileOfAContactWithTwoNumbers() {
        assertEquals(
            ContactOutcome.Dial("+79991112233", "Анна"),
            MindContactPlans.outcome("Анне", true, people),
        )
    }

    @Test fun twoMobilesAsk() {
        val two = listOf(entry("Олег", "+79990000010" to "mobile", "+79990000011" to "mobile"))
        val out = MindContactPlans.outcome("олегу", true, two) as ContactOutcome.Say
        assertTrue(!out.ok)
        assertTrue(out.text.contains("several numbers"))
        assertTrue(out.text.contains("+79990000011 (mobile)"))
    }

    @Test fun twoPeopleAsk() {
        val out = MindContactPlans.outcome("иван", true, people) as ContactOutcome.Say
        assertTrue(!out.ok)
        assertTrue(out.text.startsWith("Several contacts match \"иван\": Иван Петров: +79990000002 (mobile); Иван Сидоров"))
    }

    @Test fun twoPeopleWithOneNumberDial() {
        val same = listOf(entry("Иван А", "+79990000020" to "mobile"), entry("Иван Б", "+79990000020" to "mobile"))
        assertEquals(ContactOutcome.Dial("+79990000020", "Иван А"), MindContactPlans.outcome("иван", true, same))
    }

    @Test fun noMatchAsks() {
        val out = MindContactPlans.outcome("зина", true, people) as ContactOutcome.Say
        assertTrue(!out.ok)
        assertTrue(out.text.startsWith("No contact matches \"зина\""))
    }

    @Test fun findOnlyTells() {
        assertEquals(
            ContactOutcome.Say(true, "Found: Мама: +79990000001 (mobile)."),
            MindContactPlans.outcome("мама", false, people),
        )
    }

    @Test fun findListIsShort() {
        val many = (1..7).map { entry("Иван $it", "+7999000010$it" to "mobile") }
        val out = MindContactPlans.outcome("иван", false, many) as ContactOutcome.Say
        assertTrue(out.text.endsWith("(and 2 more)."))
    }

    @Test fun dialLaunchOpensTheDialer() {
        val plan = MindContactPlans.dialLaunch("+79991234567", "Анна")
        assertEquals(1, plan.intents.size)
        assertEquals("android.intent.action.DIAL", plan.intents[0].action)
        assertEquals("tel:+79991234567", plan.intents[0].data)
        assertTrue(plan.leavesPanel)
        assertTrue(plan.okText.contains("Анна, +79991234567"))
        assertTrue(MindContactPlans.dialLaunch("112", null).okText.startsWith("The dialer is open with 112."))
    }
}
