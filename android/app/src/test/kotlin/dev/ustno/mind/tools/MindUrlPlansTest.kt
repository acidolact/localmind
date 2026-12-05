package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindUrlPlansTest {
    private fun plan(vararg urls: Any?): UrlPlan = MindUrlPlans.plan("open_url", mapOf("urls" to urls.toList()))

    @Test fun handlesOnlyOpenUrl() {
        assertTrue(MindUrlPlans.handles("open_url"))
        assertFalse(MindUrlPlans.handles("open_map"))
        assertTrue(MindUrlPlans.plan("nope", null) is UrlPlan.Invalid)
    }

    @Test fun oneAndFiveAddressesPass() {
        assertEquals(UrlPlan.Open(listOf("https://example.com")), plan("https://example.com"))
        val five = (1..5).map { "https://example.com/$it" }
        assertEquals(UrlPlan.Open(five), plan(*five.toTypedArray()))
    }

    @Test fun trimsAndKeepsOrderAndDropsRepeats() {
        assertEquals(
            UrlPlan.Open(listOf("https://b.com", "http://a.com/x?y=1#z")),
            plan("  https://b.com ", "http://a.com/x?y=1#z", "https://b.com"),
        )
    }

    @Test fun schemeCaseAndPortAndIpv6() {
        assertTrue(plan("HTTPS://Example.com:8080/a") is UrlPlan.Open)
        assertTrue(plan("http://192.168.0.1:80") is UrlPlan.Open)
        assertTrue(plan("http://[::1]:8080/a") is UrlPlan.Open)
    }

    @Test fun moreThanFiveIsAnError() {
        val six = (1..6).map { "https://example.com/$it" }
        val result = plan(*six.toTypedArray())
        assertTrue(result is UrlPlan.Invalid)
        assertTrue((result as UrlPlan.Invalid).text.contains("at most 5"))
    }

    @Test fun badListShapes() {
        assertTrue(MindUrlPlans.plan("open_url", null) is UrlPlan.Invalid)
        assertTrue(MindUrlPlans.plan("open_url", emptyMap<String, Any>()) is UrlPlan.Invalid)
        assertTrue(MindUrlPlans.plan("open_url", mapOf("urls" to "https://example.com")) is UrlPlan.Invalid)
        assertTrue(plan() is UrlPlan.Invalid)
        assertTrue(plan("https://example.com", 5) is UrlPlan.Invalid)
        assertTrue(plan("https://example.com", null) is UrlPlan.Invalid)
    }

    @Test fun badAddresses() {
        val bad = listOf(
            "",
            "   ",
            "example.com",
            "ftp://example.com",
            "javascript:alert(1)",
            "intent://x#Intent;end",
            "file:///sdcard/a",
            "https://",
            "https:///path",
            "https://exa mple.com",
            "https://example.com/a b",
            "https://user@example.com",
            "https://user:pass@example.com",
            "https://example.com:80@evil.com",
        )
        for (url in bad) assertTrue("must be bad: $url", plan(url) is UrlPlan.Invalid)
    }

    @Test fun lengthLimit() {
        val head = "https://example.com/"
        assertTrue(plan(head + "a".repeat(2000 - head.length)) is UrlPlan.Open)
        assertTrue(plan(head + "a".repeat(2001 - head.length)) is UrlPlan.Invalid)
    }

    @Test fun errorTextHasNoAddress() {
        val result = plan("https://secret.example/a b") as UrlPlan.Invalid
        assertFalse(result.text.contains("secret"))
    }

    @Test fun launchIsViewWithTheAddressAsData() {
        val launch = MindUrlPlans.launch("https://example.com", true)
        assertEquals(
            listOf(IntentSpec("android.intent.action.VIEW", "https://example.com")),
            launch.intents,
        )
        assertTrue(launch.leavesPanel)
        assertFalse(MindUrlPlans.launch("https://example.com", false).leavesPanel)
    }

    @Test fun openedText() {
        assertEquals("Opened the page in the browser.", MindUrlPlans.openedText(1, 1))
        assertEquals("Opened all 3 pages in the browser.", MindUrlPlans.openedText(3, 3))
        assertTrue(MindUrlPlans.openedText(2, 3).startsWith("Opened 2 of 3 pages"))
    }
}
