import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/models/message.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:hugeicons/hugeicons.dart';

/// Mind (T38c1a): what a tool is, for a short name and an icon on its card.
enum MindToolKind {
  calendar,
  newEvent,
  webSearch,
  webPage,
  alarm,
  timer,
  map,
  location,
  contacts,
  call,
  messages,
  reply,
  // Mind: link, flashlight, volume, app and do-not-disturb cards (T51b).
  link,
  flashlight,
  volume,
  app,
  dnd,
  // Mind: music card (T34e).
  media,
  // Mind: settings card (T34j).
  settings,
  // Mind: share card (T54b).
  share,
  // Mind: reminder and note cards (T53e).
  reminder,
  note,
  // Mind: brightness, theme and clipboard cards (T56e1).
  brightness,
  theme,
  clipboard,
  // Mind: usage and file search cards (T56f1).
  usage,
  file,
  other,
}

/// The kind of the tool [toolName] (names as the providers register them);
/// any other name, for example an MCP tool, is [MindToolKind.other].
MindToolKind mindToolKind(String toolName) {
  switch (toolName) {
    case 'calendar_events':
    case 'calendar.list_events':
    case 'calendar.list_calendars':
      return MindToolKind.calendar;
    case 'calendar_new_event':
    case 'calendar.create_event':
      return MindToolKind.newEvent;
    case 'web.search':
      return MindToolKind.webSearch;
    case 'web.fetch':
      return MindToolKind.webPage;
    case 'set_alarm':
    case 'show_alarms':
    case 'next_alarm':
      return MindToolKind.alarm;
    case 'set_timer':
      return MindToolKind.timer;
    case 'open_map':
      return MindToolKind.map;
    case 'location.get_current_location':
      return MindToolKind.location;
    case 'find_contact':
      return MindToolKind.contacts;
    case 'dial':
      return MindToolKind.call;
    case 'read_messages':
    case 'messages_access':
    case 'read_sms':
      return MindToolKind.messages;
    case 'reply_message':
      return MindToolKind.reply;
    // Mind: link, flashlight, volume, app and do-not-disturb (T51b).
    case 'open_url':
      return MindToolKind.link;
    case 'flashlight':
      return MindToolKind.flashlight;
    case 'set_volume':
      return MindToolKind.volume;
    case 'launch_app':
      return MindToolKind.app;
    case 'do_not_disturb':
      return MindToolKind.dnd;
    // Mind: music (T34e).
    case 'media_control':
      return MindToolKind.media;
    // Mind: settings, place and location tools (T34j).
    case 'open_settings':
      return MindToolKind.settings;
    case 'where_am_i':
      return MindToolKind.location;
    case 'nearby_places':
      return MindToolKind.map;
    // Mind: share (T54b).
    case 'share':
      return MindToolKind.share;
    // Mind: reminders and notes (T53e).
    case 'set_reminder':
    case 'list_reminders':
    case 'cancel_reminder':
      return MindToolKind.reminder;
    case 'remember_note':
    case 'list_notes':
    case 'delete_note':
      return MindToolKind.note;
    // Mind: brightness, theme and clipboard (T56e1).
    case 'set_brightness':
      return MindToolKind.brightness;
    case 'set_theme':
      return MindToolKind.theme;
    case 'clipboard_read':
    case 'clipboard_write':
      return MindToolKind.clipboard;
    // Mind: usage and file search (T56f1).
    case 'app_usage':
      return MindToolKind.usage;
    case 'find_file':
      return MindToolKind.file;
    default:
      return MindToolKind.other;
  }
}

/// The short name shown on the card; the tool's own name when it is not known.
String mindToolTitle(AppLocalizations l10n, String toolName) {
  return switch (mindToolKind(toolName)) {
    MindToolKind.calendar => l10n.mind_tool_calendar,
    MindToolKind.newEvent => l10n.mind_tool_new_event,
    MindToolKind.webSearch => l10n.mind_tool_web_search,
    MindToolKind.webPage => l10n.mind_tool_web_page,
    MindToolKind.alarm => l10n.mind_tool_alarm,
    MindToolKind.timer => l10n.mind_tool_timer,
    MindToolKind.map => l10n.mind_tool_map,
    MindToolKind.location => l10n.mind_tool_location,
    MindToolKind.contacts => l10n.mind_tool_contacts,
    MindToolKind.call => l10n.mind_tool_call,
    MindToolKind.messages => l10n.mind_tool_messages,
    MindToolKind.reply => l10n.mind_tool_reply,
    MindToolKind.link => l10n.mind_tool_link,
    MindToolKind.flashlight => l10n.mind_tool_flashlight,
    MindToolKind.volume => l10n.mind_tool_volume,
    MindToolKind.app => l10n.mind_tool_app,
    MindToolKind.dnd => l10n.mind_tool_dnd,
    MindToolKind.media => l10n.mind_tool_media,
    MindToolKind.settings => l10n.mind_tool_settings,
    MindToolKind.share => l10n.mind_tool_share,
    MindToolKind.reminder => l10n.mind_tool_reminder,
    MindToolKind.note => l10n.mind_tool_note,
    MindToolKind.brightness => l10n.mind_tool_brightness,
    MindToolKind.theme => l10n.mind_tool_theme,
    MindToolKind.clipboard => l10n.mind_tool_clipboard,
    MindToolKind.usage => l10n.mind_tool_usage,
    MindToolKind.file => l10n.mind_tool_file,
    MindToolKind.other => toolName,
  };
}

/// The icon of the tool; a wrench for an unknown one.
List<List<dynamic>> mindToolIcon(String toolName) {
  return switch (mindToolKind(toolName)) {
    MindToolKind.calendar ||
    MindToolKind.newEvent => HugeIcons.strokeRoundedCalendar01,
    MindToolKind.webSearch => HugeIcons.strokeRoundedSearch01,
    MindToolKind.webPage => HugeIcons.strokeRoundedGlobe,
    MindToolKind.alarm => HugeIcons.strokeRoundedAlarmClock,
    MindToolKind.timer => HugeIcons.strokeRoundedTimer01,
    MindToolKind.map => HugeIcons.strokeRoundedMapPinpoint01,
    MindToolKind.location => HugeIcons.strokeRoundedLocation01,
    MindToolKind.contacts => HugeIcons.strokeRoundedContact01,
    MindToolKind.call => HugeIcons.strokeRoundedCall02,
    MindToolKind.messages ||
    MindToolKind.reply => HugeIcons.strokeRoundedMessage01,
    MindToolKind.link => HugeIcons.strokeRoundedLink01,
    MindToolKind.flashlight => HugeIcons.strokeRoundedFlash,
    MindToolKind.volume => HugeIcons.strokeRoundedVolumeUp,
    MindToolKind.app => HugeIcons.strokeRoundedSmartPhone01,
    MindToolKind.dnd => HugeIcons.strokeRoundedMoon02,
    MindToolKind.media => HugeIcons.strokeRoundedMusicNote01,
    MindToolKind.settings => HugeIcons.strokeRoundedSettings01,
    MindToolKind.share => HugeIcons.strokeRoundedShare01,
    MindToolKind.reminder => HugeIcons.strokeRoundedNotification03,
    MindToolKind.note => HugeIcons.strokeRoundedNoteEdit,
    MindToolKind.brightness => HugeIcons.strokeRoundedSun01,
    MindToolKind.theme => HugeIcons.strokeRoundedPaintBrush02,
    MindToolKind.clipboard => HugeIcons.strokeRoundedClipboard,
    MindToolKind.usage => HugeIcons.strokeRoundedClock01,
    MindToolKind.file => HugeIcons.strokeRoundedFile01,
    MindToolKind.other => HugeIcons.strokeRoundedTools,
  };
}

/// True for a tool-result message that has no card of its own: the assistant
/// message it answers carries the tool events, and the card shows the result.
/// A result whose assistant message has no events (an old chat) stays visible.
bool mindToolResultHidden(Message message, List<Message> all) {
  if (message.role != MessageRole.tool) return false;
  final parentId = message.parentMessageId;
  if (parentId == null) return false;
  for (final other in all) {
    if (other.id == parentId) {
      return other.toolEvents?.isNotEmpty ?? false;
    }
  }
  return false;
}
