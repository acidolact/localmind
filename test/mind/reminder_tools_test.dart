import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_reminder_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';

ToolDefinition _def(String name, ToolProviderType type) => ToolDefinition(
  name: name,
  description: name,
  inputSchema: const {'type': 'object'},
  providerType: type,
);

bool _runs(String name, Map<String, dynamic> args) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: _def(name, ToolProviderType.builtIn),
  confirmSearch: true,
  userMessage: '',
  searchResults: '',
);

MindReminderArgs _set(Map<String, dynamic> args) =>
    mindParseReminderArgs(mindSetReminderTool, args);

void main() {
  group('set_reminder arguments', () {
    test('at is kept, the text is cleaned to one line', () {
      expect(_set({'text': '  Call\n  mom ', 'at': ' 2026-12-07T09:00 '}).args, {
        'text': 'Call mom',
        'at': '2026-12-07T09:00',
      });
    });

    test('seconds in at are allowed', () {
      expect(
        _set({'text': 'x', 'at': '2026-12-07T09:00:30'}).error,
        isNull,
      );
    });

    test('in_minutes is kept as a whole number', () {
      expect(_set({'text': 'x', 'in_minutes': 30}).args, {
        'text': 'x',
        'in_minutes': 30,
      });
      expect(_set({'text': 'x', 'in_minutes': 30.0}).args, {
        'text': 'x',
        'in_minutes': 30,
      });
      expect(_set({'text': 'x', 'in_minutes': 525600}).error, isNull);
    });

    test('a blank at with in_minutes uses in_minutes', () {
      expect(_set({'text': 'x', 'at': ' ', 'in_minutes': 5}).args, {
        'text': 'x',
        'in_minutes': 5,
      });
    });

    test('a bad in_minutes is an error', () {
      for (final value in <Object>[0, -3, 525601, 1.5, '10', true]) {
        expect(_set({'text': 'x', 'in_minutes': value}).error, isNotNull);
      }
    });

    test('a bad at is an error', () {
      for (final value in <Object>[
        '2026-12-07',
        '2026-12-07 09:00',
        '2026-12-07T9:00',
        '2026-13-07T09:00',
        '2026-02-30T09:00',
        '2026-12-07T24:00',
        '2026-12-07T09:60',
        'tomorrow',
        5,
      ]) {
        expect(_set({'text': 'x', 'at': value}).error, isNotNull);
      }
    });

    test('at and in_minutes together, or neither, is an error', () {
      expect(
        _set({'text': 'x', 'at': '2026-12-07T09:00', 'in_minutes': 5}).error,
        isNotNull,
      );
      expect(_set({'text': 'x'}).error, isNotNull);
    });

    test('the text is required and at most 200 characters', () {
      expect(_set({'in_minutes': 5}).error, isNotNull);
      expect(_set({'text': '  ', 'in_minutes': 5}).error, isNotNull);
      expect(_set({'text': 1, 'in_minutes': 5}).error, isNotNull);
      expect(_set({'text': 'a' * 200, 'in_minutes': 5}).error, isNull);
      expect(_set({'text': 'a' * 201, 'in_minutes': 5}).error, isNotNull);
    });

    test('the text is not put into an error', () {
      final error = _set({'text': 'secret ${'a' * 300}'}).error!;
      expect(error, isNot(contains('secret')));
    });
  });

  group('other reminder tools', () {
    test('list_reminders takes no arguments', () {
      expect(mindParseReminderArgs(mindListRemindersTool, {}).args, isEmpty);
      expect(
        mindParseReminderArgs(mindListRemindersTool, {'x': 1}).error,
        isNull,
      );
    });

    test('cancel_reminder needs a whole id of 1 or more', () {
      expect(mindParseReminderArgs(mindCancelReminderTool, {'id': 3}).args, {
        'id': 3,
      });
      expect(mindParseReminderArgs(mindCancelReminderTool, {'id': 3.0}).args, {
        'id': 3,
      });
      for (final value in <Object?>[0, -1, 1.5, '2', null]) {
        expect(
          mindParseReminderArgs(mindCancelReminderTool, {'id': value}).error,
          isNotNull,
        );
      }
    });

    test('an unknown tool is an error', () {
      expect(mindParseReminderArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('the three tools are phone tools', () {
      for (final name in mindReminderToolNames) {
        expect(mindIsAndroidToolName(name), isTrue);
      }
      expect(
        mindParseAndroidArgs(mindSetReminderTool, {
          'text': 'x',
          'in_minutes': 5,
        }).args,
        {'text': 'x', 'in_minutes': 5},
      );
      expect(
        mindParseAndroidArgs(mindSetReminderTool, {'text': 'x'}).error,
        isNotNull,
      );
      expect(mindParseAndroidArgs(mindListRemindersTool, {}).error, isNull);
      expect(
        mindAndroidPanelArgs(mindCancelReminderTool, {'id': 2}),
        {'id': 2},
      );
      expect(mindAndroidPanelArgs(mindCancelReminderTool, {'id': 0}), isNull);
    });

    test('the definitions are built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindReminderToolNames));
      expect(
        mindReminderToolDefinitions.map((t) => t.name).toSet(),
        mindReminderToolNames,
      );
      expect(
        mindReminderToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('only list_reminders runs without asking; wrong arguments too', () {
      expect(_runs(mindListRemindersTool, {}), isTrue);
      expect(
        _runs(mindSetReminderTool, {'text': 'x', 'in_minutes': 5}),
        isFalse,
      );
      expect(_runs(mindCancelReminderTool, {'id': 1}), isFalse);
      expect(_runs(mindSetReminderTool, {'text': 'x'}), isTrue);
      expect(_runs(mindCancelReminderTool, {'id': 0}), isTrue);
    });

    test('every server may have the reminder tools', () {
      final names = [
        for (final tool in mindSelectTools(
          mindReminderToolDefinitions,
          mcpEnabled: true,
          serverType: ServerType.openRouter,
          modelSupportsToolUse: true,
        ))
          tool.name,
      ];
      expect(names.toSet(), mindReminderToolNames);
    });
  });
}
