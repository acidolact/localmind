import 'dart:convert';

import 'package:flutter/material.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
// Mind: names of the app, device and link tools (T51b).
import 'package:localmind/features/chat/data/mind_app_tools.dart';
import 'package:localmind/features/chat/data/mind_contact_tools.dart';
import 'package:localmind/features/chat/data/mind_device_tools.dart';
// Mind: name of the music tool (T34e).
import 'package:localmind/features/chat/data/mind_media_tools.dart';
import 'package:localmind/features/chat/data/mind_message_tools.dart';
// Mind: name of the share tool (T54b).
import 'package:localmind/features/chat/data/mind_share_tools.dart';
// Mind: names of the reminder and note tools (T53e).
import 'package:localmind/features/chat/data/mind_note_tools.dart';
import 'package:localmind/features/chat/data/mind_reminder_tools.dart';
// Mind: names of the brightness, theme and clipboard tools (T56e1).
import 'package:localmind/features/chat/data/mind_clipboard_tools.dart';
import 'package:localmind/features/chat/data/mind_display_tools.dart';
// Mind: names of the usage and file search tools (T56f1).
import 'package:localmind/features/chat/data/mind_file_tools.dart';
import 'package:localmind/features/chat/data/mind_usage_tools.dart';
import 'package:localmind/features/chat/data/mind_url_tools.dart';
import 'package:localmind/features/chat/data/tools/adapters/tool_transport_adapter.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shadcn_ui/shadcn_ui.dart';

/// Mind (T44): the words of a tool request in the chat. They are the words of
/// the quick panel (`PanelBody.kt`, `mind_strings.xml`), in the ARB files. The
/// arguments are the ones Kotlin gets (`mindAndroidPanelArgs`), so the person
/// reads what the phone will do.

/// One line under the question: a label and what the model passed.
class MindApprovalField {
  const MindApprovalField(this.label, this.value);

  final String label;
  final String value;
}

/// The question and the fields of one request.
class MindApprovalText {
  const MindApprovalText({required this.title, required this.fields});

  final String title;
  final List<MindApprovalField> fields;
}

/// The question and the fields for [call]. A tool this app does not know, or
/// phone tool arguments that are not valid, give the general question with the
/// tool name and no fields (as the panel does).
MindApprovalText mindApprovalText(AppLocalizations l10n, ParsedToolCall call) {
  final raw = call.arguments;
  if (call.name == 'web.search') {
    return MindApprovalText(
      title: l10n.mind_ask_search,
      fields: _field(l10n.mind_ask_f_query, raw['query']),
    );
  }
  if (call.name == 'web.fetch') {
    return MindApprovalText(
      title: l10n.mind_ask_fetch,
      fields: _field(l10n.mind_ask_f_address, raw['url']),
    );
  }
  final other = MindApprovalText(
    title: l10n.mind_ask_other(call.name),
    fields: const [],
  );
  final args = mindAndroidPanelArgs(call.name, raw);
  if (args == null) return other;
  switch (call.name) {
    case mindSetAlarmTool:
      final hour = args['hour'];
      final minute = args['minute'];
      if (hour is! int || minute is! int) return other;
      final days = args['days'];
      final dayNumbers = days is List ? days.whereType<int>().toList() : <int>[];
      return MindApprovalText(
        title: l10n.mind_ask_alarm('${_two(hour)}:${_two(minute)}'),
        fields: [
          ..._field(l10n.mind_ask_f_label, args['label']),
          if (dayNumbers.isNotEmpty)
            MindApprovalField(
              l10n.mind_ask_f_days,
              _daysText(l10n, dayNumbers),
            ),
        ],
      );
    case mindSetTimerTool:
      final seconds = args['seconds'];
      if (seconds is! int) return other;
      return MindApprovalText(
        title: l10n.mind_ask_timer(_durationText(l10n, seconds)),
        fields: _field(l10n.mind_ask_f_label, args['label']),
      );
    case mindShowAlarmsTool:
      return MindApprovalText(title: l10n.mind_ask_alarms, fields: const []);
    case mindNextAlarmTool:
      return MindApprovalText(
        title: l10n.mind_ask_next_alarm,
        fields: const [],
      );
    case mindOpenMapTool:
      final route = args['route'] == true;
      return MindApprovalText(
        title: route ? l10n.mind_ask_route : l10n.mind_ask_map,
        fields: [
          ..._field(l10n.mind_ask_f_place, args['query']),
          ..._field(l10n.mind_ask_f_from, args['from']),
        ],
      );
    case mindCalendarEventsTool:
      return MindApprovalText(
        title: l10n.mind_ask_calendar_events,
        fields: _field(l10n.mind_ask_f_date, args['date']),
      );
    case mindCalendarNewEventTool:
      final start = args['start'];
      final minutes = args['duration_minutes'];
      return MindApprovalText(
        title: l10n.mind_ask_calendar_new,
        fields: [
          ..._field(l10n.mind_ask_f_title, args['title']),
          if (start is String)
            MindApprovalField(
              l10n.mind_ask_f_start,
              start.replaceFirst('T', ' '),
            ),
          if (minutes is int)
            MindApprovalField(
              l10n.mind_ask_f_length,
              _durationText(l10n, minutes * 60),
            ),
          ..._field(l10n.mind_ask_f_place, args['location']),
          ..._field(l10n.mind_ask_f_note, args['description']),
        ],
      );
    case mindDialTool:
    case mindFindContactTool:
      final target = _target(args);
      if (target == null) return other;
      return MindApprovalText(
        title: call.name == mindDialTool
            ? l10n.mind_ask_dial(target)
            : l10n.mind_ask_contact(target),
        fields: const [],
      );
    case mindReplyMessageTool:
      return MindApprovalText(
        title: l10n.mind_ask_reply,
        fields: [
          ..._field(l10n.mind_ask_f_chat, args['chat']),
          ..._field(l10n.mind_ask_f_text, args['text']),
          ..._field(l10n.mind_ask_f_phone, args['phone']),
        ],
      );
    case mindMessagesAccessTool:
      return MindApprovalText(
        title: l10n.mind_ask_messages_access,
        fields: const [],
      );
    // Mind: link, flashlight, volume, app and do-not-disturb (T51b).
    case mindOpenUrlTool:
      final urlList = args['urls'];
      final links = urlList is List
          ? urlList.whereType<String>().toList()
          : <String>[];
      if (links.isEmpty) return other;
      return MindApprovalText(
        title: l10n.mind_ask_open_urls(links.length),
        fields: [
          for (var i = 0; i < links.length; i++)
            MindApprovalField(l10n.mind_ask_f_link_n(i + 1), links[i]),
        ],
      );
    case mindFlashlightTool:
      final flashOn = args['on'];
      if (flashOn is! bool) return other;
      return MindApprovalText(
        title: flashOn
            ? l10n.mind_ask_flashlight_on
            : l10n.mind_ask_flashlight_off,
        fields: const [],
      );
    case mindSetVolumeTool:
      final volumeTitle = _volumeTitle(l10n, args);
      if (volumeTitle == null) return other;
      return MindApprovalText(
        title: volumeTitle,
        fields: [
          MindApprovalField(
            l10n.mind_ask_f_sound,
            _streamText(l10n, args['stream']),
          ),
        ],
      );
    case mindLaunchAppTool:
      final appName = args['name'];
      if (appName is! String || appName.trim().isEmpty) return other;
      return MindApprovalText(
        title: l10n.mind_ask_launch_app(appName.trim()),
        fields: const [],
      );
    case mindDoNotDisturbTool:
      final dndTitle = switch (args['mode']) {
        'off' => l10n.mind_ask_dnd_off,
        'priority' => l10n.mind_ask_dnd_priority,
        'alarms' => l10n.mind_ask_dnd_alarms,
        'total_silence' => l10n.mind_ask_dnd_total,
        _ => null,
      };
      if (dndTitle == null) return other;
      return MindApprovalText(title: dndTitle, fields: const []);
    // Mind: music (T34e).
    case mindMediaControlTool:
      final mediaTitle = switch (args['action']) {
        'play' => l10n.mind_ask_media_play,
        'pause' => l10n.mind_ask_media_pause,
        'next' => l10n.mind_ask_media_next,
        'previous' => l10n.mind_ask_media_previous,
        _ => null,
      };
      if (mediaTitle == null) return other;
      return MindApprovalText(title: mediaTitle, fields: const []);
    // Mind: share (T54b).
    case mindShareTool:
      final shareText = args['text'];
      if (shareText is! String || shareText.trim().isEmpty) return other;
      return MindApprovalText(
        title: l10n.mind_ask_share,
        fields: [
          MindApprovalField(
            l10n.mind_ask_f_text,
            _sharePreview(shareText.trim()),
          ),
          ..._field(l10n.mind_ask_f_title, args['title']),
        ],
      );
    // Mind: reminders and notes (T53e). list_reminders and list_notes only
    // read, they get no question.
    case mindSetReminderTool:
      final reminderText = args['text'];
      if (reminderText is! String || reminderText.trim().isEmpty) return other;
      final reminderAt = args['at'];
      final reminderMinutes = args['in_minutes'];
      final String reminderTitle;
      if (reminderAt is String && reminderAt.trim().isNotEmpty) {
        reminderTitle = l10n.mind_ask_set_reminder(
          reminderAt.trim().replaceFirst('T', ' '),
        );
      } else if (reminderMinutes is int) {
        reminderTitle = l10n.mind_ask_set_reminder_in(reminderMinutes);
      } else {
        return other;
      }
      return MindApprovalText(
        title: reminderTitle,
        fields: [
          MindApprovalField(
            l10n.mind_ask_f_text,
            _sharePreview(reminderText.trim()),
          ),
        ],
      );
    case mindCancelReminderTool:
      final reminderId = args['id'];
      if (reminderId is! int) return other;
      return MindApprovalText(
        title: l10n.mind_ask_cancel_reminder(reminderId),
        fields: const [],
      );
    case mindRememberNoteTool:
      final noteText = args['text'];
      if (noteText is! String || noteText.trim().isEmpty) return other;
      return MindApprovalText(
        title: l10n.mind_ask_remember_note,
        fields: [
          MindApprovalField(
            l10n.mind_ask_f_text,
            _sharePreview(noteText.trim()),
          ),
        ],
      );
    case mindDeleteNoteTool:
      final noteId = args['id'];
      if (noteId is! int) return other;
      return MindApprovalText(
        title: l10n.mind_ask_delete_note(noteId),
        fields: const [],
      );
    // Mind: brightness, theme and clipboard (T56e1). clipboard_read has no
    // fields: what is on the clipboard is never shown.
    case mindSetBrightnessTool:
      final brightnessLevel = args['level'];
      final brightnessAuto = args['auto'];
      final String brightnessTitle;
      if (brightnessAuto == true) {
        brightnessTitle = l10n.mind_ask_brightness_auto;
      } else if (brightnessLevel is int) {
        brightnessTitle = l10n.mind_ask_brightness_level(brightnessLevel);
      } else {
        return other;
      }
      return MindApprovalText(title: brightnessTitle, fields: const []);
    case mindSetThemeTool:
      final themeTitle = switch (args['mode']) {
        'light' => l10n.mind_ask_theme_light,
        'dark' => l10n.mind_ask_theme_dark,
        _ => null,
      };
      if (themeTitle == null) return other;
      return MindApprovalText(title: themeTitle, fields: const []);
    case mindClipboardReadTool:
      return MindApprovalText(
        title: l10n.mind_ask_clipboard_read,
        fields: const [],
      );
    case mindClipboardWriteTool:
      final clipboardText = args['text'];
      if (clipboardText is! String || clipboardText.trim().isEmpty) {
        return other;
      }
      return MindApprovalText(
        title: l10n.mind_ask_clipboard_write,
        fields: [
          MindApprovalField(
            l10n.mind_ask_f_text,
            _sharePreview(clipboardText.trim()),
          ),
        ],
      );
    // Mind: usage and file search (T56f1). Only the searched name is shown.
    case mindAppUsageTool:
      final usageTitle = args['period'] == 'week'
          ? l10n.mind_ask_usage_week
          : l10n.mind_ask_usage_today;
      return MindApprovalText(title: usageTitle, fields: const []);
    case mindFindFileTool:
      final fileName = args['name'];
      if (fileName is! String || fileName.trim().isEmpty) return other;
      return MindApprovalText(
        title: l10n.mind_ask_find_file,
        fields: [MindApprovalField(l10n.mind_ask_f_file_name, fileName.trim())],
      );
    default:
      return other;
  }
}

List<MindApprovalField> _field(String label, Object? value) {
  if (value is! String) return const [];
  final text = value.trim();
  return text.isEmpty ? const [] : [MindApprovalField(label, text)];
}

String _two(int value) => value.toString().padLeft(2, '0');

/// `Anna (+79991234567)`, or the name or the number alone; null when neither.
String? _target(Map<String, Object?> args) {
  final rawName = args['name'];
  final rawNumber = args['number'];
  final name = rawName is String ? rawName.trim() : '';
  final number = rawNumber is String ? rawNumber.trim() : '';
  if (name.isNotEmpty && number.isNotEmpty) return '$name ($number)';
  if (name.isNotEmpty) return name;
  if (number.isNotEmpty) return number;
  return null;
}

/// Mind (T51b): the question of `set_volume`; null when neither `level` nor a
/// known `direction` is there.
String? _volumeTitle(AppLocalizations l10n, Map<String, Object?> args) {
  final level = args['level'];
  if (level is int) return l10n.mind_ask_volume_level(level);
  return switch (args['direction']) {
    'up' => l10n.mind_ask_volume_up,
    'down' => l10n.mind_ask_volume_down,
    _ => null,
  };
}

/// Mind (T51b): the name of a volume; the media volume when it is not known.
String _streamText(AppLocalizations l10n, Object? stream) {
  return switch (stream) {
    'ring' => l10n.mind_ask_stream_ring,
    'alarm' => l10n.mind_ask_stream_alarm,
    _ => l10n.mind_ask_stream_media,
  };
}

/// Mind (T54b): the text of a share call for the question, the first 500
/// characters; a longer text ends with an ellipsis.
String _sharePreview(String text) {
  const limit = 500;
  final runes = text.runes;
  if (runes.length <= limit) return text;
  return '${String.fromCharCodes(runes.take(limit))}…';
}

/// `1 h 30 min 5 s`; zero parts are left out.
String _durationText(AppLocalizations l10n, int totalSeconds) {
  final hours = totalSeconds ~/ 3600;
  final minutes = totalSeconds % 3600 ~/ 60;
  final seconds = totalSeconds % 60;
  final parts = [
    if (hours > 0) '$hours ${l10n.mind_ask_unit_h}',
    if (minutes > 0) '$minutes ${l10n.mind_ask_unit_min}',
    if (seconds > 0) '$seconds ${l10n.mind_ask_unit_s}',
  ];
  return parts.isEmpty ? '0 ${l10n.mind_ask_unit_s}' : parts.join(' ');
}

/// Calendar day numbers (Sunday is 1) as short names, Monday first.
String _daysText(AppLocalizations l10n, List<int> calendarDays) {
  final iso =
      calendarDays
          .where((day) => day >= 1 && day <= 7)
          .map((day) => day == 1 ? 7 : day - 1)
          .toSet()
          .toList()
        ..sort();
  return iso.map((day) {
    try {
      // 2024-01-01 is a Monday.
      return DateFormat.E(l10n.localeName).format(DateTime(2024, 1, day));
    } on Exception catch (_) {
      return '$day';
    }
  }).join(', ');
}

/// Mind (T44): the fields of a request, and the raw arguments under a toggle.
class MindToolApprovalBody extends StatefulWidget {
  const MindToolApprovalBody({
    super.key,
    required this.view,
    required this.arguments,
  });

  final MindApprovalText view;
  final Map<String, dynamic> arguments;

  @override
  State<MindToolApprovalBody> createState() => _MindToolApprovalBodyState();
}

class _MindToolApprovalBodyState extends State<MindToolApprovalBody> {
  bool _showDetails = false;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final theme = ShadTheme.of(context);
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      mainAxisSize: MainAxisSize.min,
      children: [
        for (final field in widget.view.fields)
          Padding(
            padding: const EdgeInsets.only(bottom: 4),
            child: Text.rich(
              TextSpan(
                children: [
                  TextSpan(
                    text: '${field.label}: ',
                    style: theme.textTheme.muted,
                  ),
                  TextSpan(text: field.value),
                ],
              ),
            ),
          ),
        ShadButton.ghost(
          onPressed: () => setState(() => _showDetails = !_showDetails),
          child: Text(l10n.mind_ask_details),
        ),
        if (_showDetails)
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(8),
            decoration: BoxDecoration(
              color: Theme.of(context).colorScheme.surfaceContainer,
              borderRadius: BorderRadius.circular(8),
            ),
            child: SingleChildScrollView(
              scrollDirection: Axis.horizontal,
              child: Text(
                const JsonEncoder.withIndent('  ').convert(widget.arguments),
                style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
              ),
            ),
          ),
      ],
    );
  }
}
