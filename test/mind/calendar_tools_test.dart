import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';

bool _runs(String name, Map<String, dynamic> args) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: ToolDefinition(
    name: name,
    description: name,
    inputSchema: const {'type': 'object'},
    providerType: ToolProviderType.builtIn,
  ),
  confirmSearch: true,
  userMessage: '',
  searchResults: '',
);

void main() {
  group('calendar_events arguments', () {
    test('no arguments means one day from today', () {
      final parsed = mindParseAndroidArgs(mindCalendarEventsTool, null);
      expect(parsed.error, isNull);
      expect(parsed.args, {'days': 1});
    });

    test('date and days', () {
      final parsed = mindParseAndroidArgs(mindCalendarEventsTool, {
        'date': ' 2026-12-05 ',
        'days': '3',
      });
      expect(parsed.args, {'date': '2026-12-05', 'days': 3});
    });

    test('an empty date is the same as none', () {
      final parsed = mindParseAndroidArgs(mindCalendarEventsTool, {
        'date': '  ',
      });
      expect(parsed.args, {'days': 1});
    });

    test('a wrong date or length is an error for the model', () {
      for (final bad in <Map<String, dynamic>>[
        {'date': 'tomorrow'},
        {'date': '2026-02-31'},
        {'date': '05.12.2026'},
        {'date': 20261205},
        {'days': 0},
        {'days': 32},
        {'days': 1.5},
      ]) {
        expect(
          mindParseAndroidArgs(mindCalendarEventsTool, bad).error,
          isNotNull,
          reason: '$bad',
        );
      }
    });
  });

  group('calendar_new_event arguments', () {
    test('title and start, one hour by default', () {
      final parsed = mindParseAndroidArgs(mindCalendarNewEventTool, {
        'title': '  Dentist ',
        'start': '2026-12-05T14:00',
      });
      expect(parsed.error, isNull);
      expect(parsed.args, {
        'title': 'Dentist',
        'start': '2026-12-05T14:00',
        'duration_minutes': 60,
      });
    });

    test('seconds and a space are accepted and cleaned', () {
      final parsed = mindParseAndroidArgs(mindCalendarNewEventTool, {
        'title': 'Call',
        'start': '2026-12-05 09:30:00',
        'duration_minutes': 30.0,
        'location': 'Main st 1',
        'description': 'Bring\nthe card',
      });
      expect(parsed.args, {
        'title': 'Call',
        'start': '2026-12-05T09:30',
        'duration_minutes': 30,
        'location': 'Main st 1',
        'description': 'Bring the card',
      });
    });

    test('missing or wrong parts are errors for the model', () {
      const ok = {'title': 'Call', 'start': '2026-12-05T09:30'};
      for (final bad in <Map<String, dynamic>>[
        {'start': '2026-12-05T09:30'},
        {'title': ' ', 'start': '2026-12-05T09:30'},
        {'title': 'Call'},
        {'title': 'Call', 'start': 'tomorrow'},
        {'title': 'Call', 'start': '2026-12-05T25:00'},
        {'title': 'Call', 'start': '2026-12-05T09:30Z'},
        {...ok, 'duration_minutes': 0},
        {...ok, 'duration_minutes': 1441},
      ]) {
        expect(
          mindParseAndroidArgs(mindCalendarNewEventTool, bad).error,
          isNotNull,
          reason: '$bad',
        );
      }
    });

    test('a long title is cut to 120 characters', () {
      final parsed = mindParseAndroidArgs(mindCalendarNewEventTool, {
        'title': 'x' * 300,
        'start': '2026-12-05T09:30',
      });
      expect((parsed.args['title'] as String).length, 120);
    });
  });

  group('calendar tools in the policy', () {
    test('both are phone tools with a definition', () {
      expect(mindIsAndroidToolName(mindCalendarEventsTool), isTrue);
      expect(mindIsAndroidToolName(mindCalendarNewEventTool), isTrue);
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll([mindCalendarEventsTool, mindCalendarNewEventTool]));
    });

    test('a good call asks the person, a wrong call goes to the model', () {
      expect(_runs(mindCalendarEventsTool, {'days': 1}), isFalse);
      expect(_runs(mindCalendarEventsTool, {'days': 0}), isTrue);
      expect(
        _runs(mindCalendarNewEventTool, {
          'title': 'Call',
          'start': '2026-12-05T09:30',
        }),
        isFalse,
      );
      expect(_runs(mindCalendarNewEventTool, {'title': 'Call'}), isTrue);
    });

    test('the panel gets the checked arguments', () {
      expect(mindAndroidPanelArgs(mindCalendarEventsTool, {'days': 2}), {
        'days': 2,
      });
      expect(mindAndroidPanelArgs(mindCalendarNewEventTool, {}), isNull);
    });
  });
}
