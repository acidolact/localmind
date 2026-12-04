import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';

ToolDefinition _def(String name, ToolProviderType type) => ToolDefinition(
  name: name,
  description: name,
  inputSchema: const {'type': 'object'},
  providerType: type,
);

bool _runs(
  String name,
  Map<String, dynamic> args, {
  ToolProviderType type = ToolProviderType.builtIn,
  bool confirmSearch = true,
}) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: _def(name, type),
  confirmSearch: confirmSearch,
  userMessage: '',
  searchResults: '',
);

void main() {
  group('set_alarm arguments', () {
    test('hour and minute', () {
      final parsed = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': 7,
        'minute': 30,
      });
      expect(parsed.error, isNull);
      expect(parsed.args, {'hour': 7, 'minute': 30});
    });

    test('minute defaults to 0, strings and whole doubles are numbers', () {
      final parsed = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': '7',
        'minute': 15.0,
      });
      expect(parsed.args, {'hour': 7, 'minute': 15});
      final noMinute = mindParseAndroidArgs(mindSetAlarmTool, {'hour': 6.0});
      expect(noMinute.args, {'hour': 6, 'minute': 0});
    });

    test('missing or wrong time is an error for the model', () {
      expect(mindParseAndroidArgs(mindSetAlarmTool, {}).error, isNotNull);
      expect(mindParseAndroidArgs(mindSetAlarmTool, null).error, isNotNull);
      expect(
        mindParseAndroidArgs(mindSetAlarmTool, {'hour': 24}).error,
        isNotNull,
      );
      expect(
        mindParseAndroidArgs(mindSetAlarmTool, {'hour': 7.5}).error,
        isNotNull,
      );
      expect(
        mindParseAndroidArgs(mindSetAlarmTool, {'hour': 7, 'minute': 60}).error,
        isNotNull,
      );
      expect(
        mindParseAndroidArgs(mindSetAlarmTool, {'hour': 'soon'}).error,
        isNotNull,
      );
    });

    test('days become Calendar numbers, sorted, each once', () {
      final parsed = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': 7,
        'days': [1, 'Wednesday', 7, 1],
      });
      // Monday 2, Wednesday 4, Sunday 1.
      expect(parsed.args['days'], [1, 2, 4]);
    });

    test('a wrong day is an error, an empty list is no days', () {
      expect(
        mindParseAndroidArgs(mindSetAlarmTool, {
          'hour': 7,
          'days': [8],
        }).error,
        isNotNull,
      );
      expect(
        mindParseAndroidArgs(mindSetAlarmTool, {'hour': 7, 'days': 'mon'}).error,
        isNotNull,
      );
      final none = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': 7,
        'days': <int>[],
      });
      expect(none.args.containsKey('days'), isFalse);
    });

    test('label is trimmed to one line and cut at 80 characters', () {
      final parsed = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': 7,
        'label': '  work \n out ',
      });
      expect(parsed.args['label'], 'work out');
      final long = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': 7,
        'label': 'a' * 100,
      });
      expect((long.args['label'] as String).length, 80);
      final blank = mindParseAndroidArgs(mindSetAlarmTool, {
        'hour': 7,
        'label': '   ',
      });
      expect(blank.args.containsKey('label'), isFalse);
    });
  });

  group('other tools', () {
    test('set_timer needs 1 to 86400 seconds', () {
      expect(
        mindParseAndroidArgs(mindSetTimerTool, {'seconds': 300}).args,
        {'seconds': 300},
      );
      expect(mindParseAndroidArgs(mindSetTimerTool, {}).error, isNotNull);
      expect(
        mindParseAndroidArgs(mindSetTimerTool, {'seconds': 0}).error,
        isNotNull,
      );
      expect(
        mindParseAndroidArgs(mindSetTimerTool, {'seconds': 86401}).error,
        isNotNull,
      );
    });

    test('open_map needs a query', () {
      expect(
        mindParseAndroidArgs(mindOpenMapTool, {'query': ' Tverskaya 1 '}).args,
        {'query': 'Tverskaya 1'},
      );
      expect(mindParseAndroidArgs(mindOpenMapTool, {}).error, isNotNull);
      expect(
        mindParseAndroidArgs(mindOpenMapTool, {'query': ' '}).error,
        isNotNull,
      );
    });

    test('show_alarms and next_alarm take no arguments', () {
      expect(mindParseAndroidArgs(mindShowAlarmsTool, null).args, isEmpty);
      expect(
        mindParseAndroidArgs(mindNextAlarmTool, {'x': 1}).error,
        isNull,
      );
    });

    test('an unknown name is an error', () {
      expect(mindParseAndroidArgs('web.search', {}).error, isNotNull);
    });

    test('panel arguments only for a good phone call', () {
      expect(
        mindAndroidPanelArgs(mindSetTimerTool, {'seconds': 60}),
        {'seconds': 60},
      );
      expect(mindAndroidPanelArgs(mindSetTimerTool, {}), isNull);
      expect(mindAndroidPanelArgs('web.search', {'query': 'x'}), isNull);
    });

    test('every tool has a definition with a built-in provider', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, mindAndroidToolNames);
      expect(
        mindAndroidToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });
  });

  group('policy', () {
    final all = [
      ...mindAndroidToolDefinitions,
      _def('web.search', ToolProviderType.builtIn),
      _def('calc.add', ToolProviderType.builtIn),
      _def(mindSetAlarmTool, ToolProviderType.mcp),
    ];

    test('LM Studio with tools and MCP off gets web and phone tools', () {
      final picked = mindSelectTools(
        all,
        mcpEnabled: false,
        serverType: ServerType.lmStudio,
        modelSupportsToolUse: true,
      );
      final names = picked.map((t) => t.name).toList();
      expect(names, contains(mindSetAlarmTool));
      expect(names, contains(mindOpenMapTool));
      expect(names, contains('web.search'));
      expect(names, isNot(contains('calc.add')));
      // The MCP tool of the same name is not ours.
      expect(
        picked.where((t) => t.providerType == ToolProviderType.mcp),
        isEmpty,
      );
    });

    test('no tools without tool use', () {
      expect(
        mindSelectTools(
          all,
          mcpEnabled: false,
          serverType: ServerType.lmStudio,
          modelSupportsToolUse: false,
        ),
        isEmpty,
      );
    });

    test('switching web search off keeps the phone tools', () {
      final picked = mindWithoutOwnWebTools(
        mindSelectTools(
          all,
          mcpEnabled: false,
          serverType: ServerType.lmStudio,
          modelSupportsToolUse: true,
        ),
      );
      final names = picked.map((t) => t.name).toList();
      expect(names, contains(mindSetTimerTool));
      expect(names, isNot(contains('web.search')));
    });

    test('a good phone action asks, even where web search does not', () {
      expect(_runs(mindSetAlarmTool, {'hour': 7}), isFalse);
      expect(_runs(mindSetAlarmTool, {'hour': 7}, confirmSearch: false), isFalse);
      expect(_runs(mindSetTimerTool, {'seconds': 60}), isFalse);
      expect(_runs(mindOpenMapTool, {'query': 'Tverskaya 1'}), isFalse);
      expect(_runs(mindShowAlarmsTool, {}), isFalse);
    });

    test('next_alarm only reads, so it runs without asking', () {
      expect(_runs(mindNextAlarmTool, {}), isTrue);
    });

    test('a call with wrong arguments runs at once to tell the model', () {
      expect(_runs(mindSetAlarmTool, {}), isTrue);
      expect(_runs(mindOpenMapTool, {'query': ''}), isTrue);
    });

    test('an MCP tool of the same name is never run without asking', () {
      expect(
        _runs(mindNextAlarmTool, {}, type: ToolProviderType.mcp),
        isFalse,
      );
      expect(
        _runs(mindSetAlarmTool, {}, type: ToolProviderType.mcp),
        isFalse,
      );
    });
  });
}
