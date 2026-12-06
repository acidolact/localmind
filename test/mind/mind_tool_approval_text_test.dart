import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:intl/date_symbol_data_local.dart';
import 'package:localmind/features/chat/data/tools/adapters/tool_transport_adapter.dart';
import 'package:localmind/features/chat/views/components/mind_tool_approval_body.dart';
import 'package:localmind/l10n/app_localizations.dart';

ParsedToolCall _call(String name, Map<String, dynamic> args) =>
    ParsedToolCall(id: name, name: name, arguments: args);

void main() {
  late AppLocalizations en;
  late AppLocalizations ru;

  setUpAll(() async {
    await initializeDateFormatting('en');
    await initializeDateFormatting('ru');
    en = lookupAppLocalizations(const Locale('en'));
    ru = lookupAppLocalizations(const Locale('ru'));
  });

  test('alarm: time in the question, label and days as fields', () {
    final text = mindApprovalText(
      en,
      _call('set_alarm', {
        'hour': 7,
        'minute': 5,
        'label': 'Gym',
        'days': [1, 3],
      }),
    );
    expect(text.title, 'Set an alarm for 07:05?');
    expect(text.fields.map((f) => f.value).toList(), ['Gym', 'Mon, Wed']);
  });

  test('alarm in Russian', () {
    final text = mindApprovalText(
      ru,
      _call('set_alarm', {'hour': 7, 'minute': 30}),
    );
    expect(text.title, 'Поставить будильник на 07:30?');
    expect(text.fields, isEmpty);
  });

  test('timer: length in parts', () {
    final text = mindApprovalText(
      en,
      _call('set_timer', {'seconds': 5405}),
    );
    expect(text.title, 'Start a timer for 1 h 30 min 5 s?');
  });

  test('map and route', () {
    final map = mindApprovalText(
      en,
      _call('open_map', {'query': 'Central park'}),
    );
    expect(map.title, 'Show this on the map?');
    expect(map.fields.single.value, 'Central park');
    final route = mindApprovalText(
      en,
      _call('open_map', {'query': 'Central park', 'route': true}),
    );
    expect(route.title, 'Build a route to this place?');
  });

  test('new event: start without T, length', () {
    final text = mindApprovalText(
      en,
      _call('calendar_new_event', {
        'title': 'Dentist',
        'start': '2026-12-05T14:00',
      }),
    );
    expect(text.title, 'Create an event in the calendar?');
    expect(text.fields.map((f) => f.value).toList(), [
      'Dentist',
      '2026-12-05 14:00',
      '1 h',
    ]);
  });

  test('dial and find_contact', () {
    expect(
      mindApprovalText(en, _call('dial', {'name': 'Anna'})).title,
      'Dial Anna?',
    );
    expect(
      mindApprovalText(ru, _call('find_contact', {'name': 'Анна'})).title,
      'Найти Анна в контактах?',
    );
  });

  test('reply shows chat and text', () {
    final text = mindApprovalText(
      en,
      _call('reply_message', {'chat': 'Anna', 'text': 'On my way'}),
    );
    expect(text.title, 'Send this reply?');
    expect(text.fields.map((f) => f.value).toList(), ['Anna', 'On my way']);
  });

  test('web tools', () {
    final search = mindApprovalText(
      en,
      _call('web.search', {'query': 'weather'}),
    );
    expect(search.title, 'Search the web for this?');
    expect(search.fields.single.value, 'weather');
    expect(
      mindApprovalText(en, _call('web.fetch', {'url': 'https://a.example'}))
          .title,
      'Open this address?',
    );
  });

  test('open_url lists every link on its own line', () {
    final text = mindApprovalText(
      en,
      _call('open_url', {
        'urls': ['https://a.example/x', 'https://b.example'],
      }),
    );
    expect(text.title, 'Open these 2 links in the browser?');
    expect(text.fields.map((f) => f.label).toList(), ['Link 1', 'Link 2']);
    expect(text.fields.map((f) => f.value).toList(), [
      'https://a.example/x',
      'https://b.example',
    ]);
    final one = mindApprovalText(
      ru,
      _call('open_url', {
        'urls': ['https://a.example'],
      }),
    );
    expect(one.title, 'Открыть эту ссылку в браузере?');
  });

  test('share shows the text and the title in the question', () {
    final text = mindApprovalText(
      en,
      _call('share', {'text': '  Hello\nworld  ', 'title': ' Note '}),
    );
    expect(text.title, 'Share this text?');
    expect(text.fields.map((f) => f.label).toList(), ['Text', 'Title']);
    expect(text.fields.map((f) => f.value).toList(), ['Hello\nworld', 'Note']);
    final noTitle = mindApprovalText(ru, _call('share', {'text': 'Привет'}));
    expect(noTitle.title, 'Поделиться этим текстом?');
    expect(noTitle.fields.single.label, 'Текст');
    expect(noTitle.fields.single.value, 'Привет');
  });

  test('share cuts a long text to 500 characters for the question', () {
    final exact = mindApprovalText(en, _call('share', {'text': 'a' * 500}));
    expect(exact.fields.single.value, 'a' * 500);
    final long = mindApprovalText(en, _call('share', {'text': 'a' * 4000}));
    expect(long.fields.single.value, '${'a' * 500}…');
  });

  test('share with a bad text gives the general question', () {
    expect(
      mindApprovalText(en, _call('share', {'text': ''})).title,
      'Allow the tool share?',
    );
    expect(
      mindApprovalText(en, _call('share', {'text': 'a' * 4001})).title,
      'Allow the tool share?',
    );
  });

  test('set_reminder shows the time and the text', () {
    final at = mindApprovalText(
      en,
      _call('set_reminder', {'text': '  Call  mom ', 'at': '2026-12-07T09:00'}),
    );
    expect(at.title, 'Set a reminder for 2026-12-07 09:00?');
    expect(at.fields.map((f) => f.label).toList(), ['Text']);
    expect(at.fields.single.value, 'Call mom');
    final inMinutes = mindApprovalText(
      ru,
      _call('set_reminder', {'text': 'Чай', 'in_minutes': 15}),
    );
    expect(inMinutes.title, 'Напомнить через 15 мин?');
    expect(inMinutes.fields.single.label, 'Текст');
    expect(inMinutes.fields.single.value, 'Чай');
    expect(
      mindApprovalText(
        ru,
        _call('set_reminder', {'text': 'Чай', 'at': '2026-12-07T09:00'}),
      ).title,
      'Поставить напоминание на 2026-12-07 09:00?',
    );
  });

  test('set_reminder with bad arguments gives the general question', () {
    expect(
      mindApprovalText(en, _call('set_reminder', {'text': 'Tea'})).title,
      'Allow the tool set_reminder?',
    );
    expect(
      mindApprovalText(en, _call('set_reminder', {'in_minutes': 5})).title,
      'Allow the tool set_reminder?',
    );
  });

  test('cancel_reminder, remember_note and delete_note questions', () {
    expect(
      mindApprovalText(en, _call('cancel_reminder', {'id': 3})).title,
      'Cancel the reminder 3?',
    );
    expect(
      mindApprovalText(ru, _call('cancel_reminder', {'id': 3})).title,
      'Отменить напоминание 3?',
    );
    final note = mindApprovalText(en, _call('remember_note', {'text': 'Milk'}));
    expect(note.title, 'Save this note?');
    expect(note.fields.single.label, 'Text');
    expect(note.fields.single.value, 'Milk');
    expect(
      mindApprovalText(ru, _call('remember_note', {'text': 'Молоко'})).title,
      'Сохранить эту заметку?',
    );
    expect(
      mindApprovalText(en, _call('delete_note', {'id': 4})).title,
      'Delete the note 4?',
    );
    expect(
      mindApprovalText(ru, _call('delete_note', {'id': 4})).title,
      'Удалить заметку 4?',
    );
    expect(
      mindApprovalText(en, _call('cancel_reminder', {'id': 0})).title,
      'Allow the tool cancel_reminder?',
    );
  });

  test('set_brightness asks by level or auto', () {
    final level = mindApprovalText(en, _call('set_brightness', {'level': 40}));
    expect(level.title, 'Set the brightness to 40%?');
    expect(level.fields, isEmpty);
    expect(
      mindApprovalText(ru, _call('set_brightness', {'level': 0})).title,
      'Установить яркость 0%?',
    );
    expect(
      mindApprovalText(en, _call('set_brightness', {'auto': true})).title,
      'Turn on automatic brightness?',
    );
    expect(
      mindApprovalText(ru, _call('set_brightness', {'auto': true})).title,
      'Включить автояркость?',
    );
  });

  test('set_brightness with bad arguments gives the general question', () {
    expect(
      mindApprovalText(en, _call('set_brightness', {'level': 150})).title,
      'Allow the tool set_brightness?',
    );
    expect(
      mindApprovalText(en, _call('set_brightness', <String, dynamic>{})).title,
      'Allow the tool set_brightness?',
    );
    expect(
      mindApprovalText(
        en,
        _call('set_brightness', {'level': 50, 'auto': true}),
      ).title,
      'Allow the tool set_brightness?',
    );
  });

  test('set_theme asks by mode', () {
    expect(
      mindApprovalText(en, _call('set_theme', {'mode': 'dark'})).title,
      'Switch Mind to the dark theme?',
    );
    expect(
      mindApprovalText(en, _call('set_theme', {'mode': ' Light '})).title,
      'Switch Mind to the light theme?',
    );
    expect(
      mindApprovalText(ru, _call('set_theme', {'mode': 'dark'})).title,
      'Включить тёмную тему Mind?',
    );
    expect(
      mindApprovalText(ru, _call('set_theme', {'mode': 'light'})).title,
      'Включить светлую тему Mind?',
    );
    expect(
      mindApprovalText(en, _call('set_theme', {'mode': 'blue'})).title,
      'Allow the tool set_theme?',
    );
  });

  test('clipboard_read has no fields, clipboard_write shows its text', () {
    final read = mindApprovalText(
      en,
      _call('clipboard_read', <String, dynamic>{}),
    );
    expect(read.title, 'Read the text on the clipboard?');
    expect(read.fields, isEmpty);
    expect(
      mindApprovalText(ru, _call('clipboard_read', {'x': 'secret'})).title,
      'Прочитать текст из буфера обмена?',
    );
    expect(
      mindApprovalText(ru, _call('clipboard_read', {'x': 'secret'})).fields,
      isEmpty,
    );
    final write = mindApprovalText(
      en,
      _call('clipboard_write', {'text': '  Hello  '}),
    );
    expect(write.title, 'Copy this text to the clipboard?');
    expect(write.fields.single.label, 'Text');
    expect(write.fields.single.value, 'Hello');
    expect(
      mindApprovalText(ru, _call('clipboard_write', {'text': 'Привет'})).title,
      'Скопировать этот текст в буфер обмена?',
    );
    expect(
      mindApprovalText(en, _call('clipboard_write', {'text': '  '})).title,
      'Allow the tool clipboard_write?',
    );
  });

  test('app_usage asks by period and has no fields', () {
    final today = mindApprovalText(en, _call('app_usage', <String, dynamic>{}));
    expect(today.title, 'Check which apps were open the longest today?');
    expect(today.fields, isEmpty);
    expect(
      mindApprovalText(en, _call('app_usage', {'period': 'week'})).title,
      'Check which apps were open the longest this week?',
    );
    expect(
      mindApprovalText(ru, _call('app_usage', {'period': 'week'})).title,
      'Посмотреть, какие приложения были открыты дольше всего за неделю?',
    );
    expect(
      mindApprovalText(en, _call('app_usage', {'period': 'month'})).title,
      'Allow the tool app_usage?',
    );
    expect(
      mindApprovalText(en, _call('app_usage', {'limit': 50})).title,
      'Allow the tool app_usage?',
    );
  });

  test('find_file shows only the searched name', () {
    final ask = mindApprovalText(en, _call('find_file', {'name': '  invoice '}));
    expect(ask.title, 'Search for a file by name?');
    expect(ask.fields.single.label, 'File name');
    expect(ask.fields.single.value, 'invoice');
    final askRu = mindApprovalText(ru, _call('find_file', {'name': 'счет'}));
    expect(askRu.title, 'Найти файл по имени?');
    expect(askRu.fields.single.label, 'Имя файла');
    expect(
      mindApprovalText(en, _call('find_file', {'name': '  '})).title,
      'Allow the tool find_file?',
    );
    expect(
      mindApprovalText(en, _call('find_file', <String, dynamic>{})).fields,
      isEmpty,
    );
  });

  test('flashlight, volume, app and do not disturb', () {
    expect(
      mindApprovalText(en, _call('flashlight', {'on': true})).title,
      'Turn on the flashlight?',
    );
    expect(
      mindApprovalText(ru, _call('flashlight', {'on': false})).title,
      'Выключить фонарик?',
    );
    final level = mindApprovalText(
      en,
      _call('set_volume', {'level': 30, 'stream': 'ring'}),
    );
    expect(level.title, 'Set the volume to 30%?');
    expect(level.fields.single.value, 'Ringtone');
    final up = mindApprovalText(en, _call('set_volume', {'direction': 'up'}));
    expect(up.title, 'Make the sound louder?');
    expect(up.fields.single.value, 'Media');
    expect(
      mindApprovalText(en, _call('launch_app', {'name': 'Chrome'})).title,
      'Open the app Chrome?',
    );
    expect(
      mindApprovalText(en, _call('do_not_disturb', {'mode': 'priority'}))
          .title,
      'Turn on Do Not Disturb, priority only?',
    );
  });

  test('bad link, volume and mode arguments give the general question', () {
    expect(
      mindApprovalText(en, _call('open_url', {'urls': <String>[]})).title,
      'Allow the tool open_url?',
    );
    expect(
      mindApprovalText(en, _call('set_volume', {'stream': 'media'})).title,
      'Allow the tool set_volume?',
    );
    expect(
      mindApprovalText(en, _call('do_not_disturb', {'mode': 'x'})).title,
      'Allow the tool do_not_disturb?',
    );
  });

  test('media_control asks by action', () {
    expect(
      mindApprovalText(en, _call('media_control', {'action': 'play'})).title,
      'Play the music?',
    );
    expect(
      mindApprovalText(en, _call('media_control', {'action': 'pause'})).title,
      'Pause the music?',
    );
    expect(
      mindApprovalText(en, _call('media_control', {'action': 'next'})).title,
      'Skip to the next track?',
    );
    final previous = mindApprovalText(
      ru,
      _call('media_control', {'action': ' Previous '}),
    );
    expect(previous.title, 'Вернуться к предыдущему треку?');
    expect(previous.fields, isEmpty);
  });

  test('bad media_control action gives the general question', () {
    expect(
      mindApprovalText(en, _call('media_control', {'action': 'stop'})).title,
      'Allow the tool media_control?',
    );
    expect(
      mindApprovalText(en, _call('media_control', <String, dynamic>{})).title,
      'Allow the tool media_control?',
    );
  });

  test('bad phone arguments and unknown tool give the general question', () {
    expect(
      mindApprovalText(en, _call('set_alarm', {'hour': 99})).title,
      'Allow the tool set_alarm?',
    );
    expect(
      mindApprovalText(en, _call('some_mcp_tool', {'a': 1})).title,
      'Allow the tool some_mcp_tool?',
    );
  });
}
