import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_note_tools.dart';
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
  group('note arguments', () {
    test('remember_note cleans the text to one line', () {
      expect(
        mindParseNoteArgs(mindRememberNoteTool, {'text': '  The key\n is  here '})
            .args,
        {'text': 'The key is here'},
      );
    });

    test('remember_note needs a text of at most 500 characters', () {
      for (final value in <Object?>[null, '', '  ', 5]) {
        expect(
          mindParseNoteArgs(mindRememberNoteTool, {'text': value}).error,
          isNotNull,
        );
      }
      expect(
        mindParseNoteArgs(mindRememberNoteTool, {'text': 'a' * 500}).error,
        isNull,
      );
      final tooLong = mindParseNoteArgs(mindRememberNoteTool, {
        'text': 'secret ${'a' * 500}',
      }).error!;
      expect(tooLong, isNot(contains('secret')));
    });

    test('list_notes takes no arguments', () {
      expect(mindParseNoteArgs(mindListNotesTool, {}).args, isEmpty);
    });

    test('delete_note needs a whole id of 1 or more', () {
      expect(mindParseNoteArgs(mindDeleteNoteTool, {'id': 4}).args, {'id': 4});
      expect(mindParseNoteArgs(mindDeleteNoteTool, {'id': 4.0}).args, {
        'id': 4,
      });
      for (final value in <Object?>[0, -1, 1.5, '2', null]) {
        expect(
          mindParseNoteArgs(mindDeleteNoteTool, {'id': value}).error,
          isNotNull,
        );
      }
    });

    test('an unknown tool is an error', () {
      expect(mindParseNoteArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('the three tools are phone tools', () {
      for (final name in mindNoteToolNames) {
        expect(mindIsAndroidToolName(name), isTrue);
      }
      expect(
        mindParseAndroidArgs(mindRememberNoteTool, {'text': 'x'}).args,
        {'text': 'x'},
      );
      expect(
        mindParseAndroidArgs(mindDeleteNoteTool, {'id': 0}).error,
        isNotNull,
      );
      expect(mindAndroidPanelArgs(mindDeleteNoteTool, {'id': 2}), {'id': 2});
      expect(mindAndroidPanelArgs(mindRememberNoteTool, {}), isNull);
    });

    test('the definitions are built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindNoteToolNames));
      expect(
        mindNoteToolDefinitions.map((t) => t.name).toSet(),
        mindNoteToolNames,
      );
      expect(
        mindNoteToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('only list_notes runs without asking; wrong arguments too', () {
      expect(_runs(mindListNotesTool, {}), isTrue);
      expect(_runs(mindRememberNoteTool, {'text': 'x'}), isFalse);
      expect(_runs(mindDeleteNoteTool, {'id': 1}), isFalse);
      expect(_runs(mindRememberNoteTool, {}), isTrue);
      expect(_runs(mindDeleteNoteTool, {'id': 0}), isTrue);
    });

    test('an MCP tool of the same name is not ours', () {
      final mcp = _def(mindListNotesTool, ToolProviderType.mcp);
      expect(mindWithoutNoteTools([mcp]), [mcp]);
      expect(
        mindWithoutNoteTools([_def(mindListNotesTool, ToolProviderType.builtIn)]),
        isEmpty,
      );
    });
  });

  group('private: only LM Studio and the phone model', () {
    final all = [
      ...mindNoteToolDefinitions,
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
      for (final name in mindNoteToolNames) {
        expect(names(ServerType.lmStudio), contains(name));
        expect(names(ServerType.onDevice), contains(name));
        expect(names(ServerType.openRouter), isNot(contains(name)));
        expect(names(ServerType.ollamaCloud), isNot(contains(name)));
      }
      expect(names(ServerType.openRouter), contains('web.search'));
    });

    test('a call from another server is dropped', () {
      bool keeps(ServerType type, String tool) => mindKeepsToolCall(
        ToolCallData(tool: tool, arguments: const {}),
        serverType: type,
        mcpEnabled: true,
        offered: all,
      );
      for (final name in mindNoteToolNames) {
        expect(keeps(ServerType.openRouter, name), isFalse);
        expect(keeps(ServerType.onDevice, name), isTrue);
        expect(keeps(ServerType.lmStudio, name), isTrue);
      }
    });
  });
}
