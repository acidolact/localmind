package dev.ustno.mind.panel

import dev.ustno.mind.tools.AppPlan
import dev.ustno.mind.tools.ClipboardPlan
import dev.ustno.mind.tools.DisplayPlan
import dev.ustno.mind.tools.MindClipboardPlans
import dev.ustno.mind.tools.MindDisplayPlans
import dev.ustno.mind.tools.FilePlan
import dev.ustno.mind.tools.MindFilePlans
import dev.ustno.mind.tools.MindUsagePlans
import dev.ustno.mind.tools.UsagePlan
import dev.ustno.mind.tools.DevicePlan
import dev.ustno.mind.tools.MediaPlan
import dev.ustno.mind.tools.MindAppPlans
import dev.ustno.mind.tools.MindDevicePlans
import dev.ustno.mind.tools.MindMediaPlans
import dev.ustno.mind.tools.MindPlacePlans
import dev.ustno.mind.tools.MindSettingsPlans
import dev.ustno.mind.tools.MindSharePlans
import dev.ustno.mind.tools.MindToolPlans
import dev.ustno.mind.tools.MindUrlPlans
import dev.ustno.mind.tools.SettingsPlan
import dev.ustno.mind.tools.ToolPlan
import dev.ustno.mind.tools.UrlPlan
import dev.ustno.mind.tools.MindNotePlans
import dev.ustno.mind.tools.MindReminderPlans
import dev.ustno.mind.tools.NotePlan
import dev.ustno.mind.tools.ReminderPlan
import java.net.URLDecoder
import java.time.ZoneId

/**
 * The device tools the panel words itself for (T51d, T34a2, T34d, T34h): links, flashlight, volume, apps, DND, music,
 * settings screens, where am I, places on the map (T34i).
 */
enum class DeviceTool {
    OpenUrl, Flashlight, Volume, LaunchApp, DoNotDisturb, Media, OpenSettings, WhereAmI, Places, Share,
    SetReminder, ListReminders, CancelReminder, RememberNote, ListNotes, DeleteNote,
    SetBrightness, SetTheme, ClipboardRead, ClipboardWrite,
    AppUsage, FindFile,
}

/**
 * Pure helpers for the wording of the steps and requests of `open_url`, `flashlight` and `set_volume`, no Android
 * classes. The arguments are checked by the same plans that run the tools, so the panel never words a call the tool
 * would refuse. Addresses are shown to the person and never logged.
 */
object PanelDeviceText {
    fun kind(name: String): DeviceTool? = when (name) {
        MindUrlPlans.OPEN_URL -> DeviceTool.OpenUrl
        MindDevicePlans.FLASHLIGHT -> DeviceTool.Flashlight
        MindDevicePlans.SET_VOLUME -> DeviceTool.Volume
        MindAppPlans.LAUNCH_APP -> DeviceTool.LaunchApp
        MindAppPlans.DO_NOT_DISTURB -> DeviceTool.DoNotDisturb
        MindMediaPlans.MEDIA_CONTROL -> DeviceTool.Media
        MindSettingsPlans.OPEN_SETTINGS -> DeviceTool.OpenSettings
        WHERE_AM_I -> DeviceTool.WhereAmI
        MindPlacePlans.NEARBY_PLACES -> DeviceTool.Places
        MindSharePlans.SHARE -> DeviceTool.Share
        MindReminderPlans.SET_REMINDER -> DeviceTool.SetReminder
        MindReminderPlans.LIST_REMINDERS -> DeviceTool.ListReminders
        MindReminderPlans.CANCEL_REMINDER -> DeviceTool.CancelReminder
        MindNotePlans.REMEMBER_NOTE -> DeviceTool.RememberNote
        MindNotePlans.LIST_NOTES -> DeviceTool.ListNotes
        MindNotePlans.DELETE_NOTE -> DeviceTool.DeleteNote
        MindDisplayPlans.SET_BRIGHTNESS -> DeviceTool.SetBrightness
        MindDisplayPlans.SET_THEME -> DeviceTool.SetTheme
        MindClipboardPlans.CLIPBOARD_READ -> DeviceTool.ClipboardRead
        MindClipboardPlans.CLIPBOARD_WRITE -> DeviceTool.ClipboardWrite
        MindUsagePlans.APP_USAGE -> DeviceTool.AppUsage
        MindFilePlans.FIND_FILE -> DeviceTool.FindFile
        else -> null
    }

    /** The addresses of an `open_url` call in their order; null when the arguments are not valid. */
    fun urls(call: QuickAskCall): List<String>? = (MindUrlPlans.plan(call.name, call.args) as? UrlPlan.Open)?.urls

    /** True to turn the flashlight on, false to turn it off; null when the call does not say. */
    fun torch(call: QuickAskCall): Boolean? = (MindDevicePlans.plan(call.name, call.args) as? DevicePlan.Torch)?.on

    /** The volume change of a `set_volume` call; null when the arguments are not valid. */
    fun volume(call: QuickAskCall): DevicePlan.Volume? =
        MindDevicePlans.plan(call.name, call.args) as? DevicePlan.Volume

    /** The app name of a `launch_app` call; null when the arguments are not valid. */
    fun appName(call: QuickAskCall): String? = (MindAppPlans.plan(call.name, call.args) as? AppPlan.Launch)?.name

    /** The mode of a `do_not_disturb` call (`MindAppPlans.MODE_*`); null when the arguments are not valid. */
    fun dndMode(call: QuickAskCall): String? = (MindAppPlans.plan(call.name, call.args) as? AppPlan.Dnd)?.mode

    /** The action of a `media_control` call (`MindMediaPlans.PLAY|PAUSE|NEXT|PREVIOUS`); null when not valid. */
    fun mediaAction(call: QuickAskCall): String? =
        (MindMediaPlans.plan(call.name, call.args) as? MediaPlan.Key)?.action

    /** The tool name of `where_am_i` (T34g1, `MindLocationPlans.WHERE_AM_I`); the panel does not import that file. */
    const val WHERE_AM_I = "where_am_i"

    /** The screen of an `open_settings` call: `MindSettingsPlans.WIFI` or `BLUETOOTH`; null when not valid. */
    fun settingsScreen(call: QuickAskCall): String? =
        (MindSettingsPlans.plan(call.name, call.args) as? SettingsPlan.Open)?.screen

    /**
     * The cleaned `query` of a `nearby_places` call, read back from the map intent of the same plan that runs the
     * tool; null when the call is not valid. Shown to the person, never logged.
     */
    fun placeQuery(call: QuickAskCall): String? {
        val plan = MindPlacePlans.plan(call.name, call.args) as? ToolPlan.Launch ?: return null
        val geo = plan.intents.lastOrNull()?.data ?: return null
        if (!geo.startsWith(MindToolPlans.GEO)) return null
        return URLDecoder.decode(geo.removePrefix(MindToolPlans.GEO), "UTF-8").ifBlank { null }
    }

    /** How many characters of a shared text the request shows (T54d). */
    const val SHOWN_TEXT = 500

    /**
     * The cleaned `text` of a `share` call, read back from the intent of the same plan that runs the tool; null when
     * the call is not valid. Shown to the person, never logged.
     */
    fun shareText(call: QuickAskCall): String? {
        val plan = MindSharePlans.plan(call.name, call.args) as? ToolPlan.Launch ?: return null
        return plan.intents.firstOrNull()?.extras?.get(MindSharePlans.EXTRA_TEXT) as? String
    }

    /** [text] cut to [SHOWN_TEXT] characters (code points) with "…" at the end; shorter text is unchanged. */
    fun shown(text: String): String {
        if (text.codePointCount(0, text.length) <= SHOWN_TEXT) return text
        return text.substring(0, text.offsetByCodePoints(0, SHOWN_TEXT)) + "…"
    }

    /** The plan of a reminder tool call, read by the same code that runs the tool (T53f). [nowMillis] and [zone] are parameters so a test is fixed. */
    fun reminderPlan(
        call: QuickAskCall,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): ReminderPlan = MindReminderPlans.plan(call.name, call.args, nowMillis, zone)

    /** The plan of a note tool call (T53f). */
    fun notePlan(call: QuickAskCall): NotePlan = MindNotePlans.plan(call.name, call.args)

    /** The cleaned text of a valid `set_reminder` call; null otherwise. Shown to the person, never logged. */
    fun reminderText(
        call: QuickAskCall,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String? = (reminderPlan(call, nowMillis, zone) as? ReminderPlan.Create)?.text

    /** The local time (`2026-12-07 09:00`) of a valid `set_reminder` call; null otherwise. */
    fun reminderWhen(
        call: QuickAskCall,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String? = (reminderPlan(call, nowMillis, zone) as? ReminderPlan.Create)
        ?.let { MindReminderPlans.whenText(it.atMillis, zone) }

    /** The id of a valid `cancel_reminder` call; null otherwise. */
    fun reminderCancelId(call: QuickAskCall): Long? = (reminderPlan(call) as? ReminderPlan.Cancel)?.id

    /** The cleaned text of a valid `remember_note` call; null otherwise. Shown to the person, never logged. */
    fun noteText(call: QuickAskCall): String? = (notePlan(call) as? NotePlan.Save)?.text

    /** The id of a valid `delete_note` call; null otherwise. */
    fun noteDeleteId(call: QuickAskCall): Long? = (notePlan(call) as? NotePlan.Delete)?.id

    /** The brightness of a valid `set_brightness` call (`level` null means automatic); null otherwise (T56e2). */
    fun brightness(call: QuickAskCall): DisplayPlan.Brightness? =
        MindDisplayPlans.plan(call.name, call.args) as? DisplayPlan.Brightness

    /** True for the dark theme, false for the light one, of a valid `set_theme` call; null otherwise (T56e2). */
    fun themeDark(call: QuickAskCall): Boolean? =
        (MindDisplayPlans.plan(call.name, call.args) as? DisplayPlan.Theme)?.dark

    /** True when the call is a `clipboard_read`; it has no arguments to check (T56e2). */
    fun clipboardRead(call: QuickAskCall): Boolean =
        MindClipboardPlans.plan(call.name, call.args) == ClipboardPlan.Read

    /** The cleaned text of a valid `clipboard_write` call; null otherwise. Shown to the person, never logged (T56e2). */
    fun clipboardWriteText(call: QuickAskCall): String? =
        (MindClipboardPlans.plan(call.name, call.args) as? ClipboardPlan.Write)?.text

    /** The plan of a valid `app_usage` call (`week` false means today); null otherwise (T56f2). */
    fun usage(call: QuickAskCall): UsagePlan.Read? =
        MindUsagePlans.plan(call.name, call.args) as? UsagePlan.Read

    /** The search text of a valid `find_file` call (at most 100 characters); null otherwise. Shown to the person, never logged (T56f2). */
    fun fileQuery(call: QuickAskCall): String? =
        (MindFilePlans.plan(call.name, call.args) as? FilePlan.Find)?.query

    /**
     * The second line of a request: for `open_url` every address on its own line, for `share`, `set_reminder` and
     * `remember_note` the text that goes out or is saved (T54d, T53f); null for any other call or arguments that are
     * not valid.
     */
    fun detail(call: QuickAskCall): String? = when (kind(call.name)) {
        DeviceTool.OpenUrl -> urls(call)?.joinToString("\n")
        DeviceTool.Share -> shareText(call)?.let { shown(it) }
        DeviceTool.SetReminder -> reminderText(call)
        DeviceTool.RememberNote -> noteText(call)
        DeviceTool.ClipboardWrite -> clipboardWriteText(call)?.let { shown(it) }
        DeviceTool.FindFile -> fileQuery(call)
        else -> null
    }
}
