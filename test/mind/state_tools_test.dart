import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_state_tools.dart';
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

void main() {
  group('device_state arguments', () {
    test('every kind is kept in lower case', () {
      for (final kind in mindStateKinds) {
        expect(
          mindParseStateArgs(mindDeviceStateTool, {
            'what': ' ${kind.toUpperCase()} ',
          }).args,
          {'what': kind},
        );
      }
    });

    test('a missing or blank what means all', () {
      expect(mindParseStateArgs(mindDeviceStateTool, {}).args, {'what': 'all'});
      expect(
        mindParseStateArgs(mindDeviceStateTool, {'what': '  '}).args,
        {'what': 'all'},
      );
      expect(
        mindParseStateArgs(mindDeviceStateTool, {'what': null}).error,
        isNull,
      );
    });

    test('an unknown or non-text what is an error', () {
      expect(
        mindParseStateArgs(mindDeviceStateTool, {'what': 'nfc'}).error,
        isNotNull,
      );
      expect(
        mindParseStateArgs(mindDeviceStateTool, {'what': 1}).error,
        isNotNull,
      );
    });

    test('an unknown tool is an error', () {
      expect(mindParseStateArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('device_state is a phone tool', () {
      expect(mindIsAndroidToolName(mindDeviceStateTool), isTrue);
      expect(
        mindParseAndroidArgs(mindDeviceStateTool, {'what': 'battery'}).args,
        {'what': 'battery'},
      );
      expect(mindParseAndroidArgs(mindDeviceStateTool, {}).args, {
        'what': 'all',
      });
      expect(
        mindParseAndroidArgs(mindDeviceStateTool, {'what': 'x'}).error,
        isNotNull,
      );
      expect(mindAndroidPanelArgs(mindDeviceStateTool, {'what': 'x'}), isNull);
    });

    test('the definition is built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindStateToolNames));
      expect(
        mindStateToolDefinitions.map((t) => t.name).toSet(),
        mindStateToolNames,
      );
      expect(
        mindStateToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the call runs without asking, wrong arguments too', () {
      expect(_runs(mindDeviceStateTool, {}), isTrue);
      expect(_runs(mindDeviceStateTool, {'what': 'battery'}), isTrue);
      expect(_runs(mindDeviceStateTool, {'what': 'x'}), isTrue);
    });

    test('an MCP tool of the same name is not ours', () {
      final mcp = _def(mindDeviceStateTool, ToolProviderType.mcp);
      expect(mindWithoutStateTools([mcp]), [mcp]);
      expect(
        mindWithoutStateTools([
          _def(mindDeviceStateTool, ToolProviderType.builtIn),
        ]),
        isEmpty,
      );
    });
  });

  group('private: only LM Studio and the phone model', () {
    final all = [
      ...mindStateToolDefinitions,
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

    test('tools are offered to the right servers only', () {
      expect(names(ServerType.lmStudio), contains(mindDeviceStateTool));
      expect(names(ServerType.onDevice), contains(mindDeviceStateTool));
      expect(
        names(ServerType.openRouter),
        isNot(contains(mindDeviceStateTool)),
      );
      expect(names(ServerType.openRouter), contains('web.search'));
    });

    test('a call from another server is dropped', () {
      bool keeps(ServerType type) => mindKeepsToolCall(
        ToolCallData(tool: mindDeviceStateTool, arguments: const {}),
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
