import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_clipboard_tools.dart';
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
  group('clipboard arguments', () {
    test('a read takes no arguments', () {
      expect(mindParseClipboardArgs(mindClipboardReadTool, {}).args, isEmpty);
      expect(
        mindParseClipboardArgs(mindClipboardReadTool, {'text': 'x'}).error,
        isNull,
      );
    });

    test('a write keeps the trimmed text', () {
      expect(
        mindParseClipboardArgs(mindClipboardWriteTool, {
          'text': '  hello \n',
        }).args,
        {'text': 'hello'},
      );
    });

    test('a write without text is an error', () {
      expect(mindParseClipboardArgs(mindClipboardWriteTool, {}).error, isNotNull);
      expect(
        mindParseClipboardArgs(mindClipboardWriteTool, {'text': '  '}).error,
        isNotNull,
      );
      expect(
        mindParseClipboardArgs(mindClipboardWriteTool, {'text': 5}).error,
        isNotNull,
      );
    });

    test('a long text is cut to the limit', () {
      final parsed = mindParseClipboardArgs(mindClipboardWriteTool, {
        'text': 'a' * (mindClipboardMaxText + 10),
      });
      expect((parsed.args['text'] as String).length, mindClipboardMaxText);
    });

    test('an unknown tool is an error', () {
      expect(mindParseClipboardArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('both tools are phone tools with checked arguments', () {
      expect(mindIsAndroidToolName(mindClipboardReadTool), isTrue);
      expect(mindIsAndroidToolName(mindClipboardWriteTool), isTrue);
      expect(mindParseAndroidArgs(mindClipboardReadTool, {}).args, isEmpty);
      expect(
        mindParseAndroidArgs(mindClipboardWriteTool, {'text': 'hi'}).args,
        {'text': 'hi'},
      );
      expect(
        mindParseAndroidArgs(mindClipboardWriteTool, {}).error,
        isNotNull,
      );
      expect(mindAndroidPanelArgs(mindClipboardWriteTool, {}), isNull);
    });

    test('the definitions are built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindClipboardToolNames));
      expect(
        mindClipboardToolDefinitions.map((t) => t.name).toSet(),
        mindClipboardToolNames,
      );
      expect(
        mindClipboardToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('both calls ask the person, wrong arguments do not', () {
      expect(_runs(mindClipboardReadTool, {}), isFalse);
      expect(_runs(mindClipboardWriteTool, {'text': 'hi'}), isFalse);
      expect(_runs(mindClipboardWriteTool, {}), isTrue);
    });

    test('an MCP tool of the same name is not ours', () {
      final mcp = _def(mindClipboardReadTool, ToolProviderType.mcp);
      expect(mindWithoutClipboardRead([mcp]), [mcp]);
      expect(
        mindWithoutClipboardRead([
          _def(mindClipboardReadTool, ToolProviderType.builtIn),
          _def(mindClipboardWriteTool, ToolProviderType.builtIn),
        ]).map((t) => t.name),
        [mindClipboardWriteTool],
      );
    });
  });

  group('reading is private: only LM Studio and the phone model', () {
    final all = [
      ...mindClipboardToolDefinitions,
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

    test('clipboard_read is offered to the right servers only', () {
      expect(names(ServerType.lmStudio), contains(mindClipboardReadTool));
      expect(names(ServerType.onDevice), contains(mindClipboardReadTool));
      expect(
        names(ServerType.openRouter),
        isNot(contains(mindClipboardReadTool)),
      );
      expect(names(ServerType.openRouter), contains('web.search'));
    });

    test('clipboard_write is offered to every server', () {
      expect(names(ServerType.lmStudio), contains(mindClipboardWriteTool));
      expect(names(ServerType.onDevice), contains(mindClipboardWriteTool));
      expect(names(ServerType.openRouter), contains(mindClipboardWriteTool));
    });

    test('a read call from another server is dropped, a write is kept', () {
      bool keeps(String tool, ServerType type) => mindKeepsToolCall(
        ToolCallData(tool: tool, arguments: const {}),
        serverType: type,
        mcpEnabled: true,
        offered: all,
      );
      expect(keeps(mindClipboardReadTool, ServerType.openRouter), isFalse);
      expect(keeps(mindClipboardReadTool, ServerType.onDevice), isTrue);
      expect(keeps(mindClipboardReadTool, ServerType.lmStudio), isTrue);
      expect(keeps(mindClipboardWriteTool, ServerType.openRouter), isTrue);
    });
  });
}
