package dev.ustno.mind.tools

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Telephony
import dev.ustno.mind.assist.MindReport
import dev.ustno.mind.panel.MindContactsActivity

/**
 * Runs the tool `read_sms` for [MindAndroidTools] (T32h): the newest incoming SMS from the inbox, read only when the
 * person asked for it. The SMS permission is asked when first needed. The texts go to the local model only (the Dart
 * side keeps them out of the history). Message texts, names and numbers are never logged: the report gets the tool
 * name and the outcome only. Main thread only.
 */
object MindSmsTools {
    private const val MAX_CONTACT_ROWS = 20_000

    /** The reply is the same map as in [MindAndroidTools.execute]: `ok`, `text`, `code`. */
    fun run(app: Context, tool: String, args: Map<*, *>?): Map<String, Any?> {
        val reply = when (val plan = MindSmsPlans.plan(tool, args)) {
            is SmsPlan.Invalid -> answer(false, plan.text, "bad_args")
            is SmsPlan.Read -> read(app, plan)
        }
        MindReport.add("tool $tool ok=${reply["ok"]} code=${reply["code"]}")
        return reply
    }

    private fun answer(ok: Boolean, text: String, code: String?): Map<String, Any?> =
        mapOf("ok" to ok, "text" to text, "code" to code)

    private fun granted(app: Context, permission: String): Boolean =
        app.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

    private fun read(app: Context, plan: SmsPlan.Read): Map<String, Any?> {
        if (!granted(app, Manifest.permission.READ_SMS)) {
            askPermission(app, Manifest.permission.READ_SMS)
            return answer(false, MindSmsPlans.NEED_SMS, "need_permission")
        }
        // A name needs the contacts to find the numbers; a number does not.
        val needsContacts = plan.name != null && plan.phone == null
        if (needsContacts && !granted(app, Manifest.permission.READ_CONTACTS)) {
            askPermission(app, Manifest.permission.READ_CONTACTS)
            return answer(false, MindSmsPlans.NEED_CONTACTS, "need_permission")
        }
        val rows = readInbox(app) ?: return answer(false, MindSmsPlans.NO_SMS, "failed")
        // Contact names label the senders when the contacts are allowed; without them the numbers are shown.
        val entries = if (granted(app, Manifest.permission.READ_CONTACTS)) {
            MindContactPlans.group(readContacts(app) ?: emptyList())
        } else {
            emptyList()
        }
        val shown = MindSmsPlans.select(rows, plan.name, plan.phone, entries)
        return answer(true, MindSmsPlans.text(shown, entries, System.currentTimeMillis()), null)
    }

    /** The newest [MindSmsPlans.MAX_ROWS] incoming SMS; null when the phone refuses. */
    private fun readInbox(app: Context): List<SmsRow>? {
        val projection = arrayOf(Telephony.Sms.ADDRESS, Telephony.Sms.BODY, Telephony.Sms.DATE)
        return try {
            app.contentResolver.query(
                Telephony.Sms.Inbox.CONTENT_URI, projection, null, null, Telephony.Sms.DEFAULT_SORT_ORDER,
            )?.use { cursor ->
                val rows = ArrayList<SmsRow>()
                while (rows.size < MindSmsPlans.MAX_ROWS && cursor.moveToNext()) {
                    rows.add(SmsRow(cursor.getString(0).orEmpty(), cursor.getString(1).orEmpty(), cursor.getLong(2)))
                }
                rows
            }
        } catch (e: RuntimeException) {
            null
        }
    }

    /** Every phone number row of the contacts; null when the phone refuses. */
    private fun readContacts(app: Context): List<ContactRow>? {
        val projection = arrayOf(Phone.CONTACT_ID, Phone.DISPLAY_NAME, Phone.NUMBER, Phone.TYPE)
        return try {
            app.contentResolver.query(Phone.CONTENT_URI, projection, null, null, null)?.use { cursor ->
                val rows = ArrayList<ContactRow>()
                while (rows.size < MAX_CONTACT_ROWS && cursor.moveToNext()) {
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
     * Opens the see-through screen that asks for [permission]. From the panel the panel closes (it would cover the
     * system question) and the screen brings it back; from the app the screen only closes.
     */
    private fun askPermission(app: Context, permission: String) {
        val intent = Intent(app, MindContactsActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(MindContactsActivity.EXTRA_PERMISSION, permission)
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
