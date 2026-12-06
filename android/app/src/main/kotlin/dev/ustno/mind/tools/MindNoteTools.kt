package dev.ustno.mind.tools

import android.content.Context
import dev.ustno.mind.assist.MindReport
import java.time.ZoneId

/**
 * Runs the tools `remember_note`, `list_notes` and `delete_note` for [MindAndroidTools] (T53c). The notes live in
 * [MindNotePrefs]; no permission is needed. The person has already said yes in the panel (or the tool only reads).
 * The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. Note texts are never logged: the
 * report gets the tool name and the outcome only. Main thread only.
 */
object MindNoteTools {
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val zone = ZoneId.systemDefault()
        val reply = when (val plan = MindNotePlans.plan(tool, args)) {
            is NotePlan.Invalid -> answer(false, plan.text, "bad_args")
            NotePlan.ShowAll -> answer(true, MindNotePlans.listText(MindNotePrefs.load(app), zone), null)
            is NotePlan.Save -> save(app, plan.text)
            is NotePlan.Delete -> delete(app, plan.id)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun save(app: Context, text: String): Map<String, Any?> {
        val added = MindNoteStore.add(MindNotePrefs.load(app), System.currentTimeMillis(), text)
            ?: return answer(false, MindNotePlans.fullText(), "failed")
        MindNotePrefs.save(app, added)
        return answer(true, MindNotePlans.savedText(added.last()), null)
    }

    private fun delete(app: Context, id: Long): Map<String, Any?> {
        val list = MindNotePrefs.load(app)
        val found = list.firstOrNull { it.id == id }
        val rest = MindNoteStore.remove(list, id)
        if (found == null || rest == null) return answer(false, MindNotePlans.notFoundText(id), "bad_args")
        MindNotePrefs.save(app, rest)
        return answer(true, MindNotePlans.deletedText(found), null)
    }
}
