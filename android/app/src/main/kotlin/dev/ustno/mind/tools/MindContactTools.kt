package dev.ustno.mind.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.panel.MindContactsActivity

/**
 * Runs the contact tools `dial` and `find_contact` for [MindAndroidTools]. The person has already said yes in the
 * panel. The dialer is only opened with the number filled in (`ACTION_DIAL`): the person presses Call. No call is
 * placed here and no call permission is needed. Names and numbers are never logged: the report gets the tool name and
 * the outcome only. Main thread only.
 */
object MindContactTools {
    private const val MAX_ROWS = 20_000

    private const val NEED_PERMISSION =
        "Contacts access is not allowed yet. The phone is asking the user for it now. " +
            "Tell the user to allow it and then ask again."
    private const val NO_ACCESS = "The phone did not give the contacts. Tell the user."

    /** The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. */
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindContactPlans.plan(tool, args)) {
            is ContactPlan.Invalid -> answer(false, plan.text, "bad_args")
            is ContactPlan.DialNumber -> MindAndroidTools.launch(app, MindContactPlans.dialLaunch(plan.number, null))
            is ContactPlan.ByName -> byName(app, plan)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun byName(app: Context, plan: ContactPlan.ByName): Map<String, Any?> {
        if (app.checkSelfPermission(Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
            askPermission(app)
            return answer(false, NEED_PERMISSION, "need_permission")
        }
        val rows = readRows(app) ?: return answer(false, NO_ACCESS, "failed")
        return when (val outcome = MindContactPlans.outcome(plan.name, plan.thenDial, MindContactPlans.group(rows))) {
            is ContactOutcome.Say -> answer(outcome.ok, outcome.text, if (outcome.ok) null else "no_match")
            is ContactOutcome.Dial ->
                MindAndroidTools.launch(app, MindContactPlans.dialLaunch(outcome.number, outcome.who))
        }
    }

    /** Every phone number row of the contacts; null when the phone refuses. */
    private fun readRows(app: Context): List<ContactRow>? {
        val projection = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE)
        return try {
            app.contentResolver.query(Phone.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val rows = ArrayList<ContactRow>()
                while (rows.size < MAX_ROWS && cursor.moveToNext()) {
                    rows.add(
                        ContactRow(
                            cursor.getLong(0),
                            cursor.getString(1).orEmpty(),
                            cursor.getString(2).orEmpty(),
                            cursor.getInt(3),
                        ),
                    )
                }
                rows
            }
        } catch (e: RuntimeException) {
            null
        }
    }

    /**
     * Opens the see-through screen that asks for the contacts. From the panel the panel closes (it would cover the
     * system question) and the screen brings it back; from the app the screen only closes.
     */
    private fun askPermission(app: Context) {
        val intent = Intent(app, MindContactsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            if (MindToolLauncher.startInPanel(intent.putExtra(MindContactsActivity.EXTRA_PANEL, true))) {
                MindToolLauncher.closePanel()
                return
            }
        } catch (e: RuntimeException) {
            // The assistant window may be gone already: start from the app as below.
        }
        try {
            app.startActivity(intent.putExtra(MindContactsActivity.EXTRA_PANEL, false))
        } catch (e: RuntimeException) {
            // The question cannot be shown; the reply already tells the person to allow the access.
        }
    }
}
