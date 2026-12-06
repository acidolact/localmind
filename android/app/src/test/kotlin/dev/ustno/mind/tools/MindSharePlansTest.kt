package dev.ustno.mind.tools

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MindSharePlansTest {
    private fun plan(text: Any?, title: Any? = null): ToolPlan {
        val args = mutableMapOf<String, Any?>("text" to text)
        if (title != null) args["title"] = title
        return MindSharePlans.plan("share", args)
    }

    private fun spec(plan: ToolPlan): IntentSpec = (plan as ToolPlan.Launch).intents.single()

    @Test fun handlesOnlyShare() {
        assertTrue(MindSharePlans.handles("share"))
        assertFalse(MindSharePlans.handles("open_url"))
        assertTrue(MindSharePlans.plan("nope", null) is ToolPlan.Invalid)
    }

    @Test fun buildsOneChooserIntent() {
        val plan = plan("  Hello\nworld  ", "A note") as ToolPlan.Launch
        assertTrue(plan.leavesPanel)
        assertEquals(1, plan.intents.size)
        val intent = plan.intents.single()
        assertEquals("android.intent.action.SEND", intent.action)
        assertEquals("text/plain", intent.type)
        assertTrue(intent.chooser)
        assertNull(intent.data)
        assertEquals("Hello\nworld", intent.extras["android.intent.extra.TEXT"])
        assertEquals("A note", intent.extras["android.intent.extra.SUBJECT"])
    }

    @Test fun titleIsOptionalAndCollapsed() {
        assertFalse(spec(plan("x")).extras.containsKey("android.intent.extra.SUBJECT"))
        assertFalse(spec(plan("x", "   ")).extras.containsKey("android.intent.extra.SUBJECT"))
        assertEquals("a b", spec(plan("x", " a \n b ")).extras["android.intent.extra.SUBJECT"])
    }

    @Test fun textLimits() {
        assertTrue(plan(null) is ToolPlan.Invalid)
        assertTrue(plan("   ") is ToolPlan.Invalid)
        assertTrue(plan(5) is ToolPlan.Invalid)
        assertTrue(plan("a".repeat(4000)) is ToolPlan.Launch)
        assertTrue(plan("a".repeat(4001)) is ToolPlan.Invalid)
        assertTrue(MindSharePlans.plan("share", null) is ToolPlan.Invalid)
    }

    @Test fun titleLimits() {
        assertTrue(plan("x", "b".repeat(100)) is ToolPlan.Launch)
        assertTrue(plan("x", "b".repeat(101)) is ToolPlan.Invalid)
        assertTrue(plan("x", 7) is ToolPlan.Invalid)
    }

    @Test fun errorsNeverHoldTheText() {
        val secret = "secret-" + "a".repeat(4000)
        val invalid = plan(secret) as ToolPlan.Invalid
        assertFalse(invalid.text.contains("secret"))
        val badTitle = plan("secret-text", "t".repeat(101)) as ToolPlan.Invalid
        assertFalse(badTitle.text.contains("secret"))
    }
}
