import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:hugeicons/hugeicons.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/models/grouped_tool_call.dart';
import 'package:localmind/features/chat/data/models/message.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/utils/mind_tool_cards.dart';
import 'package:localmind/features/chat/views/components/chat_bubble/tool_bubble/tool_row.dart';
import 'package:localmind/l10n/app_localizations.dart';

Message _message(
  String id,
  MessageRole role, {
  String? parentId,
  List<ToolEvent>? events,
}) => Message(
  id: id,
  conversationId: 'c',
  role: role,
  content: 'text',
  createdAt: DateTime(2026, 12, 5),
  parentMessageId: parentId,
  toolEvents: events,
);

ToolEvent _event() => ToolEvent(
  eventId: 'e1',
  timestamp: DateTime(2026, 12, 5),
  status: ToolEventStatus.completed,
  toolName: 'calendar_events',
  providerType: ToolProviderType.builtIn,
);

Future<void> _pumpRow(WidgetTester tester, ToolEventStatus status) {
  return tester.pumpWidget(
    MaterialApp(
      locale: const Locale('ru'),
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      home: Scaffold(
        body: ToolRowWidget(
          call: GroupedToolCall(
            baseId: 'b',
            toolName: 'calendar_events',
            providerType: ToolProviderType.builtIn,
            result: 'Events on 2026-12-04',
            status: status,
            timestamp: DateTime(2026, 12, 5),
          ),
          isDark: true,
          formatArgs: (_) => '',
        ),
      ),
    ),
  );
}

void main() {
  test('known tool names map to a kind and an icon', () {
    expect(mindToolKind('calendar_events'), MindToolKind.calendar);
    expect(mindToolKind('calendar_new_event'), MindToolKind.newEvent);
    expect(mindToolKind('web.search'), MindToolKind.webSearch);
    expect(mindToolKind('open_map'), MindToolKind.map);
    expect(mindToolKind('set_alarm'), MindToolKind.alarm);
    expect(mindToolKind('find_contact'), MindToolKind.contacts);
    expect(mindToolKind('read_messages'), MindToolKind.messages);
    expect(mindToolKind('open_url'), MindToolKind.link);
    expect(mindToolKind('flashlight'), MindToolKind.flashlight);
    expect(mindToolKind('set_volume'), MindToolKind.volume);
    expect(mindToolKind('launch_app'), MindToolKind.app);
    expect(mindToolKind('do_not_disturb'), MindToolKind.dnd);
    expect(mindToolKind('media_control'), MindToolKind.media);
    expect(mindToolKind('open_settings'), MindToolKind.settings);
    expect(mindToolKind('where_am_i'), MindToolKind.location);
    expect(mindToolKind('nearby_places'), MindToolKind.map);
    expect(mindToolIcon('open_settings'), HugeIcons.strokeRoundedSettings01);
    expect(mindToolIcon('where_am_i'), HugeIcons.strokeRoundedLocation01);
    expect(mindToolIcon('nearby_places'), HugeIcons.strokeRoundedMapPinpoint01);
    expect(mindToolIcon('media_control'), HugeIcons.strokeRoundedMusicNote01);
    expect(mindToolIcon('open_url'), HugeIcons.strokeRoundedLink01);
    expect(mindToolIcon('do_not_disturb'), HugeIcons.strokeRoundedMoon02);
    expect(mindToolKind('some_server.search'), MindToolKind.other);
    expect(mindToolIcon('calendar_events'), HugeIcons.strokeRoundedCalendar01);
    expect(mindToolIcon('some_server.search'), HugeIcons.strokeRoundedTools);
  });

  test('share has its own kind, icon and short name', () {
    expect(mindToolKind('share'), MindToolKind.share);
    expect(mindToolIcon('share'), HugeIcons.strokeRoundedShare01);
    expect(
      mindToolTitle(lookupAppLocalizations(const Locale('en')), 'share'),
      'Share',
    );
    expect(
      mindToolTitle(lookupAppLocalizations(const Locale('ru')), 'share'),
      'Поделиться',
    );
  });

  test('reminder and note tools have their own kinds, icons and names', () {
    const reminders = ['set_reminder', 'list_reminders', 'cancel_reminder'];
    const notes = ['remember_note', 'list_notes', 'delete_note'];
    final en = lookupAppLocalizations(const Locale('en'));
    final ru = lookupAppLocalizations(const Locale('ru'));
    for (final name in reminders) {
      expect(mindToolKind(name), MindToolKind.reminder);
      expect(mindToolIcon(name), HugeIcons.strokeRoundedNotification03);
      expect(mindToolTitle(en, name), 'Reminder');
      expect(mindToolTitle(ru, name), 'Напоминание');
    }
    for (final name in notes) {
      expect(mindToolKind(name), MindToolKind.note);
      expect(mindToolIcon(name), HugeIcons.strokeRoundedNoteEdit);
      expect(mindToolTitle(en, name), 'Note');
      expect(mindToolTitle(ru, name), 'Заметка');
    }
  });

  test('brightness, theme and clipboard tools have kinds, icons, names', () {
    final en = lookupAppLocalizations(const Locale('en'));
    final ru = lookupAppLocalizations(const Locale('ru'));
    expect(mindToolKind('set_brightness'), MindToolKind.brightness);
    expect(mindToolIcon('set_brightness'), HugeIcons.strokeRoundedSun01);
    expect(mindToolTitle(en, 'set_brightness'), 'Brightness');
    expect(mindToolTitle(ru, 'set_brightness'), 'Яркость');
    expect(mindToolKind('set_theme'), MindToolKind.theme);
    expect(mindToolIcon('set_theme'), HugeIcons.strokeRoundedPaintBrush02);
    expect(mindToolTitle(en, 'set_theme'), 'Theme');
    expect(mindToolTitle(ru, 'set_theme'), 'Тема');
    for (final name in ['clipboard_read', 'clipboard_write']) {
      expect(mindToolKind(name), MindToolKind.clipboard);
      expect(mindToolIcon(name), HugeIcons.strokeRoundedClipboard);
      expect(mindToolTitle(en, name), 'Clipboard');
      expect(mindToolTitle(ru, name), 'Буфер обмена');
    }
  });

  test('app_usage and find_file have their own kinds, icons, names', () {
    final en = lookupAppLocalizations(const Locale('en'));
    final ru = lookupAppLocalizations(const Locale('ru'));
    expect(mindToolKind('app_usage'), MindToolKind.usage);
    expect(mindToolIcon('app_usage'), HugeIcons.strokeRoundedClock01);
    expect(mindToolTitle(en, 'app_usage'), 'Screen time');
    expect(mindToolTitle(ru, 'app_usage'), 'Время в приложениях');
    expect(mindToolKind('find_file'), MindToolKind.file);
    expect(mindToolIcon('find_file'), HugeIcons.strokeRoundedFile01);
    expect(mindToolTitle(en, 'find_file'), 'File search');
    expect(mindToolTitle(ru, 'find_file'), 'Поиск файла');
  });

  test('a tool result is hidden only when its assistant message has events', () {
    final withEvents = _message(
      'a1',
      MessageRole.assistant,
      events: [_event()],
    );
    final withoutEvents = _message('a2', MessageRole.assistant);
    final hiddenResult = _message('t1', MessageRole.tool, parentId: 'a1');
    final oldResult = _message('t2', MessageRole.tool, parentId: 'a2');
    final orphan = _message('t3', MessageRole.tool);
    final all = [withEvents, withoutEvents, hiddenResult, oldResult, orphan];

    expect(mindToolResultHidden(hiddenResult, all), isTrue);
    expect(mindToolResultHidden(oldResult, all), isFalse);
    expect(mindToolResultHidden(orphan, all), isFalse);
    expect(mindToolResultHidden(withEvents, all), isFalse);
  });

  testWidgets('the card shows a short Russian name and starts collapsed', (
    tester,
  ) async {
    await _pumpRow(tester, ToolEventStatus.completed);

    expect(find.text('Календарь'), findsOneWidget);
    expect(find.text('ГОТОВО'), findsOneWidget);
    expect(find.text('calendar_events'), findsNothing);
    expect(find.text('Output:'), findsNothing);

    await tester.tap(find.text('Календарь'));
    await tester.pump();

    expect(find.text('calendar_events'), findsOneWidget);
    expect(find.text('Output:'), findsOneWidget);
  });

  testWidgets('a running card is collapsed too', (tester) async {
    await _pumpRow(tester, ToolEventStatus.running);

    expect(find.text('ВЫПОЛНЯЕТСЯ'), findsOneWidget);
    expect(find.text('Output:'), findsNothing);
  });
}
