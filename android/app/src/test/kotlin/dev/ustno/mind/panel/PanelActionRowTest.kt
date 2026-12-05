package dev.ustno.mind.panel

import org.junit.Assert.assertEquals
import org.junit.Test

class PanelActionRowTest {
    @Test fun answerShowsAllThree() {
        val plan = PanelActionLogic.rowFor(Phase.Answer, hasAnswer = true, hasHistory = false)
        assertEquals(ActionRowPlan(copy = true, speak = true, newDialog = true), plan)
        assertEquals(true, plan.any)
    }

    @Test fun answerWithoutTextHasOnlyNewDialog() {
        assertEquals(
            ActionRowPlan(copy = false, speak = false, newDialog = true),
            PanelActionLogic.rowFor(Phase.Answer, hasAnswer = false, hasHistory = false),
        )
    }

    @Test fun errorWithFeedHasOnlyNewDialog() {
        assertEquals(
            ActionRowPlan(copy = false, speak = false, newDialog = true),
            PanelActionLogic.rowFor(Phase.Error, hasAnswer = false, hasHistory = true),
        )
    }

    @Test fun errorWithoutFeedHasNoRow() {
        assertEquals(false, PanelActionLogic.rowFor(Phase.Error, hasAnswer = false, hasHistory = false).any)
    }

    @Test fun otherPhasesHaveNoRow() {
        for (phase in listOf(Phase.Idle, Phase.Locked, Phase.Recording, Phase.Editing, Phase.Sending, Phase.Finishing)) {
            assertEquals(phase.name, false, PanelActionLogic.rowFor(phase, hasAnswer = true, hasHistory = true).any)
        }
    }
}
