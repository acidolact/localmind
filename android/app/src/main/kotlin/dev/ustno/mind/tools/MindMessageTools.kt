package dev.ustno.mind.tools

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.messages.MindMessageJournal
import dev.ustno.mind.messages.MindMessageJournalStore
import dev.ustno.mind.messages.MindMessageSettings
import dev.ustno.mind.messages.MindNotes
import dev.ustno.mind.messages.MindReplyPlans
import dev.ustno.mind.messages.ReplyIntent
import dev.ustno.mind.messages.ReplyPlan
import dev.ustno.mind.messages.ReplyResult

/**
 * Runs the message tools `read_messages`, `reply_message` and `messages_access` for [MindAndroidTools]. The person has
 * already said yes in the panel to a reply (reading and the access check need no question). Message texts, chat
 * names and numbers are never logged: the report gets the tool name and the outcome only. Main thread only.
 */
object MindMessageTools {
    private const val REFUSED = "The phone refused to start the action. Tell the user."

    private enum class Started { Yes, NoApp, Failed }

    /** The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. */
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindMessagePlans.plan(tool, args)) {
            is MessageToolPlan.Invalid -> answer(false, plan.text, "bad_args")
            is MessageToolPlan.Read -> read(app, plan)
            is MessageToolPlan.Reply -> reply(app, plan)
            MessageToolPlan.Access -> access(app)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    /** The failed reply when the notifications cannot be read now; null when they can. */
    private fun problem(app: Context): Map<String, Any?>? {
        if (!MindNotes.isAllowed(app)) return answer(false, MindMessagePlans.NO_ACCESS, "no_access")
        if (!MindNotes.isConnected()) return answer(false, MindMessagePlans.NOT_CONNECTED, "not_connected")
        return null
    }

    private fun access(app: Context): Map<String, Any?> {
        if (!MindNotes.isAllowed(app)) {
            val component = MindNotes.component(app).flattenToString()
            return MindAndroidTools.launch(app, MindMessagePlans.accessLaunch(component))
        }
        if (!MindNotes.isConnected()) return answer(false, MindMessagePlans.NOT_CONNECTED, "not_connected")
        return answer(true, MindMessagePlans.ACCESS_OK, null)
    }

    private fun read(app: Context, plan: MessageToolPlan.Read): Map<String, Any?> {
        problem(app)?.let { return it }
        val now = System.currentTimeMillis()
        val notes = MindNotes.messages(app)
        val base = MindMessagePlans.readText(notes, plan.name, plan.app, now)
        // Mind: the swiped messages of the notification journal (T32g); nothing when the journal is off.
        val gone = MindMessageJournal.gone(
            MindMessageJournalStore.load(app), notes, now, MindMessageSettings.journalDays(app)
        )
        val text = MindMessageJournal.withJournal(base, MindMessageJournal.section(gone, plan.name, plan.app, now))
        return answer(true, text, null)
    }

    private fun reply(app: Context, plan: MessageToolPlan.Reply): Map<String, Any?> {
        val gate = if (plan.chat != null) problem(app) else null
        if (gate != null && plan.phone == null) return gate
        val notes = if (plan.chat != null && gate == null) MindNotes.messages(app) else emptyList()
        val note = when (val choice = MindMessagePlans.chooseChat(notes, plan.chat, plan.app, plan.phone)) {
            is ChatChoice.Say -> return answer(false, choice.text, choice.code)
            is ChatChoice.One -> choice.note
        }
        return when (val send = MindReplyPlans.plan(note, plan.text, plan.phone)) {
            is ReplyPlan.Invalid -> answer(false, send.text, "no_way")
            is ReplyPlan.Inline -> inline(app, send)
            is ReplyPlan.Open -> open(app, send)
        }
    }

    private fun inline(app: Context, plan: ReplyPlan.Inline): Map<String, Any?> =
        when (MindNotes.reply(app, plan.key, plan.text)) {
            ReplyResult.Sent ->
                answer(true, "Reply sent to ${plan.chat} through the notification reply button. Tell the user.", null)
            ReplyResult.NoAccess -> answer(false, MindMessagePlans.NO_ACCESS, "no_access")
            ReplyResult.Gone -> answer(false, MindMessagePlans.GONE, "gone")
            ReplyResult.NoReplyButton -> answer(false, MindMessagePlans.NO_BUTTON, "no_way")
            ReplyResult.Failed -> answer(false, REFUSED, "failed")
        }

    /** Opens the first app that takes the reply; the panel closes so the person sees the app and taps Send. */
    private fun open(app: Context, plan: ReplyPlan.Open): Map<String, Any?> {
        var noApp = false
        for (spec in plan.intents) {
            when (start(app, toIntent(spec))) {
                Started.Yes -> {
                    MindToolLauncher.closePanel()
                    return answer(true, plan.okText, null)
                }
                Started.NoApp -> noApp = true
                Started.Failed -> return answer(false, REFUSED, "failed")
            }
        }
        return if (noApp) answer(false, MindMessagePlans.NO_APP, "no_app") else answer(false, REFUSED, "failed")
    }

    private fun start(app: Context, intent: Intent): Started {
        try {
            if (MindToolLauncher.startInPanel(intent)) return Started.Yes
        } catch (e: ActivityNotFoundException) {
            return Started.NoApp
        } catch (e: RuntimeException) {
            // The assistant window may be gone already: start from the app as below.
        }
        return try {
            app.startActivity(intent)
            Started.Yes
        } catch (e: ActivityNotFoundException) {
            Started.NoApp
        } catch (e: RuntimeException) {
            Started.Failed
        }
    }

    private fun toIntent(spec: ReplyIntent): Intent {
        val intent = Intent(spec.action)
        val uri = spec.data?.let { Uri.parse(it) }
        val type = spec.type
        when {
            uri != null && type != null -> intent.setDataAndType(uri, type)
            uri != null -> intent.data = uri
            type != null -> intent.type = type
        }
        spec.pkg?.let { intent.setPackage(it) }
        for ((key, value) in spec.extras) intent.putExtra(key, value)
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}
