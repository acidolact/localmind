package dev.ustno.mind.assist

import dev.ustno.mind.tools.MindNoteStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MindServiceLogicTest {
    @Test
    fun messagesWithoutAccessAskOnlyForAccess() {
        val result = mindMissingResult("m", mindMessagesParts(allowed = false, connected = false))
        assertEquals(MindCheckStatus.WARN, result.status)
        assertEquals("missing: notification access", result.reason)
    }

    @Test
    fun messagesWithAccessButNoBindingWarn() {
        val result = mindMissingResult("m", mindMessagesParts(allowed = true, connected = false))
        assertEquals("missing: listener connected", result.reason)
    }

    @Test
    fun messagesAreOkWhenAllowedAndConnected() {
        val result = mindMissingResult("m", mindMessagesParts(allowed = true, connected = true))
        assertEquals(MindCheckStatus.OK, result.status)
        assertEquals("", result.reason)
    }

    @Test
    fun folderMissingWarnsAboutTheFolder() {
        val result = mindMissingResult("f", mindFolderParts(hasFolder = false, allowed = false))
        assertEquals("missing: folder", result.reason)
    }

    @Test
    fun folderTakenBackWarnsAboutAccess() {
        val result = mindMissingResult("f", mindFolderParts(hasFolder = true, allowed = false))
        assertEquals("missing: folder access", result.reason)
    }

    @Test
    fun folderChosenAndAllowedIsOk() {
        val result = mindMissingResult("f", mindFolderParts(hasFolder = true, allowed = true))
        assertEquals(MindCheckStatus.OK, result.status)
    }

    @Test
    fun notesAreOkWhileThereIsRoom() {
        assertEquals(MindCheckStatus.OK, mindNotesResult("n", 0).status)
        assertEquals(MindCheckStatus.OK, mindNotesResult("n", MindNoteStore.MAX_NOTES - 1).status)
    }

    @Test
    fun fullNotesWarnWithCountsOnly() {
        val result = mindNotesResult("n", MindNoteStore.MAX_NOTES)
        assertEquals(MindCheckStatus.WARN, result.status)
        assertEquals("notes full: ${MindNoteStore.MAX_NOTES} of ${MindNoteStore.MAX_NOTES}", result.reason)
    }

    @Test
    fun assistantSettingMatchesOnlyThePackage() {
        assertTrue(mindAssistantSettingHeld("dev.ustno.mind/dev.ustno.mind.assist.MindAssistantService", "dev.ustno.mind"))
        assertTrue(mindAssistantSettingHeld("dev.ustno.mind/.Service", "dev.ustno.mind"))
        assertFalse(mindAssistantSettingHeld("dev.ustno.mind.other/.Service", "dev.ustno.mind"))
        assertFalse(mindAssistantSettingHeld("com.google.android.googlequicksearchbox/.Service", "dev.ustno.mind"))
        assertFalse(mindAssistantSettingHeld(null, "dev.ustno.mind"))
        assertFalse(mindAssistantSettingHeld("", "dev.ustno.mind"))
        assertFalse(mindAssistantSettingHeld("/x", ""))
    }

    @Test
    fun probeNamesAreTheOnesOfTheTools() {
        assertEquals("mind_files", MindServiceProbes.FILES_PREFS)
        assertEquals("tree_uri", MindServiceProbes.FILES_KEY_TREE)
        assertEquals("mind_panel_prefs", MindServiceProbes.PANEL_PREFS)
        assertEquals("mind_shot_consent", MindServiceProbes.PANEL_KEY_SHOT_CONSENT)
        assertEquals("assistant", MindServiceProbes.ASSISTANT_SETTING)
    }

    @Test
    fun serviceResultsGoThroughTheRegistryAndSurviveAnException() {
        val boom = MindCheck("boom") { throw SecurityException("no") }
        val notes = MindCheck("remember_note") { mindNotesResult("remember_note", 3) }
        val results = mindRunChecks(mindSelfChecks(listOf(boom, notes)))
        assertEquals(listOf("self_check", "boom", "remember_note"), results.map { it.id })
        assertEquals(MindCheckStatus.FAIL, results[1].status)
        assertEquals(MindCheckStatus.OK, results[2].status)
    }
}
