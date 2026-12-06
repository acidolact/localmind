import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/mind_usage_tools.dart';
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

void main() {
  group('app_usage arguments', () {
    test('a missing or blank period means today, a missing limit 5', () {
      expect(mindParseUsageArgs(mindAppUsageTool, {}).args, {
        'period': 'today',
        'limit': 5,
      });
      expect(
        mindParseUsageArgs(mindAppUsageTool, {'period': '  '}).args,
        {'period': 'today', 'limit': 5},
      );
      expect(
        mindParseUsageArgs(mindAppUsageTool, {'period': null}).error,
        isNull,
      );
    });

    test('period and limit are kept', () {
      expect(
        mindParseUsageArgs(mindAppUsageTool, {
          'period': ' WEEK ',
          'limit': 3,
        }).args,
        {'period': 'week', 'limit': 3},
      );
      expect(
        mindParseUsageArgs(mindAppUsageTool, {'limit': 2.0}).args,
        {'period': 'today', 'limit': 2},
      );
      expect(
        mindParseUsageArgs(mindAppUsageTool, {'limit': 10}).error,
        isNull,
      );
    });

    test('a wrong period or limit is an error', () {
      for (final args in <Map<String, dynamic>>[
        {'period': 'month'},
        {'period': 1},
        {'limit': 0},
        {'limit': 11},
        {'limit': 1.5},
        {'limit': '3'},
        {'limit': true},
      ]) {
        expect(mindParseUsageArgs(mindAppUsageTool, args).error, isNotNull);
      }
    });

    test('an unknown tool is an error', () {
      expect(mindParseUsageArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('app_usage is a phone tool', () {
      expect(mindIsAndroidToolName(mindAppUsageTool), isTrue);
      expect(mindParseAndroidArgs(mindAppUsageTool, {}).args, {
        'period': 'today',
        'limit': 5,
      });
      expect(
        mindParseAndroidArgs(mindAppUsageTool, {'period': 'x'}).error,
        isNotNull,
      );
      expect(mindAndroidPanelArgs(mindAppUsageTool, {'limit': 0}), isNull);
    });

    test('the definition is built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindUsageToolNames));
      expect(
        mindUsageToolDefinitions.map((t) => t.name).toSet(),
        mindUsageToolNames,
      );
      expect(
        mindUsageToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the call runs without asking, wrong arguments too', () {
      expect(_runs(mindAppUsageTool, {}), isTrue);
      expect(_runs(mindAppUsageTool, {'period': 'week'}), isTrue);
      expect(_runs(mindAppUsageTool, {'period': 'x'}), isTrue);
    });

    test('an MCP tool of the same name is not ours', () {
      final mcp = _def(mindAppUsageTool, ToolProviderType.mcp);
      expect(mindWithoutUsageTools([mcp]), [mcp]);
      expect(
        mindWithoutUsageTools([_def(mindAppUsageTool, ToolProviderType.builtIn)]),
        isEmpty,
      );
    });
  });

  group('private: only LM Studio and the phone model', () {
    final all = [
      ...mindUsageToolDefinitions,
      _def('web.search', ToolProviderType.builtIn),
    ];
    List<String> names(ServerType type) => [
      for (final tool in mindSelectTools(
        all,
        mcpEnabled: true,
        serverType: type,
        modelSupportsToolUse: true,
      ))
        tool.name,
    ];

    test('the tool is offered to the right servers only', () {
      expect(names(ServerType.lmStudio), contains(mindAppUsageTool));
      expect(names(ServerType.onDevice), contains(mindAppUsageTool));
      expect(names(ServerType.openRouter), isNot(contains(mindAppUsageTool)));
      expect(names(ServerType.openRouter), contains('web.search'));
    });

    test('a call from another server is dropped', () {
      bool keeps(ServerType type) => mindKeepsToolCall(
        ToolCallData(tool: mindAppUsageTool, arguments: const {}),
        serverType: type,
        mcpEnabled: true,
        offered: all,
      );
      expect(keeps(ServerType.openRouter), isFalse);
      expect(keeps(ServerType.onDevice), isTrue);
      expect(keeps(ServerType.lmStudio), isTrue);
    });
  });
}
