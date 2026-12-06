import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_file_tools.dart';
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
  group('file arguments', () {
    test('the name is trimmed', () {
      expect(
        mindParseFileArgs(mindFindFileTool, {'name': '  invoice pdf \n'}).args,
        {'name': 'invoice pdf'},
      );
    });

    test('no name, a blank name or a number is an error', () {
      expect(mindParseFileArgs(mindFindFileTool, {}).error, isNotNull);
      expect(
        mindParseFileArgs(mindFindFileTool, {'name': '  '}).error,
        isNotNull,
      );
      expect(
        mindParseFileArgs(mindFindFileTool, {'name': 5}).error,
        isNotNull,
      );
    });

    test('a long name is cut to the limit', () {
      final parsed = mindParseFileArgs(mindFindFileTool, {
        'name': 'a' * (mindFileMaxName + 10),
      });
      expect((parsed.args['name'] as String).length, mindFileMaxName);
    });

    test('an unknown tool is an error', () {
      expect(mindParseFileArgs('nope', {'name': 'x'}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('the tool is a phone tool with checked arguments', () {
      expect(mindIsAndroidToolName(mindFindFileTool), isTrue);
      expect(
        mindParseAndroidArgs(mindFindFileTool, {'name': 'a'}).args,
        {'name': 'a'},
      );
      expect(mindParseAndroidArgs(mindFindFileTool, {}).error, isNotNull);
      expect(mindAndroidPanelArgs(mindFindFileTool, {}), isNull);
    });

    test('the definition is built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindFileToolNames));
      expect(
        mindFileToolDefinitions.map((t) => t.name).toSet(),
        mindFileToolNames,
      );
      expect(
        mindFileToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the call asks the person, wrong arguments do not', () {
      expect(_runs(mindFindFileTool, {'name': 'a'}), isFalse);
      expect(_runs(mindFindFileTool, {}), isTrue);
    });

    test('an MCP tool of the same name is not ours', () {
      final mcp = _def(mindFindFileTool, ToolProviderType.mcp);
      expect(mindWithoutFileTools([mcp]), [mcp]);
      expect(
        mindWithoutFileTools([
          _def(mindFindFileTool, ToolProviderType.builtIn),
        ]),
        isEmpty,
      );
    });
  });

  group('file names are private: only LM Studio and the phone model', () {
    final all = [
      ...mindFileToolDefinitions,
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

    test('find_file is offered to the right servers only', () {
      expect(names(ServerType.lmStudio), contains(mindFindFileTool));
      expect(names(ServerType.onDevice), contains(mindFindFileTool));
      expect(names(ServerType.openRouter), isNot(contains(mindFindFileTool)));
      expect(names(ServerType.openRouter), contains('web.search'));
    });

    test('a call from another server is dropped', () {
      bool keeps(ServerType type) => mindKeepsToolCall(
        ToolCallData(tool: mindFindFileTool, arguments: const {}),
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
