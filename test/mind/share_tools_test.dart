import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_share_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';

ToolDefinition _def(String name) => ToolDefinition(
  name: name,
  description: name,
  inputSchema: const {'type': 'object'},
  providerType: ToolProviderType.builtIn,
);

bool _runs(String name, Map<String, dynamic> args) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: _def(name),
  confirmSearch: true,
  userMessage: '',
  searchResults: '',
);

MindShareArgs _parse(Map<String, dynamic> args) =>
    mindParseShareArgs(mindShareTool, args);

void main() {
  group('share arguments', () {
    test('a text is trimmed, line breaks inside are kept', () {
      final parsed = _parse({'text': '  line one\n\nline two  '});
      expect(parsed.error, isNull);
      expect(parsed.args, {'text': 'line one\n\nline two'});
    });

    test('a title is cleaned to one line and kept', () {
      final parsed = _parse({'text': 'hi', 'title': '  My \n title  '});
      expect(parsed.error, isNull);
      expect(parsed.args, {'text': 'hi', 'title': 'My title'});
    });

    test('a null or blank title is dropped', () {
      expect(_parse({'text': 'hi', 'title': null}).args, {'text': 'hi'});
      expect(_parse({'text': 'hi', 'title': '  '}).args, {'text': 'hi'});
    });

    test('a title that is not a string is an error', () {
      expect(_parse({'text': 'hi', 'title': 5}).error, isNotNull);
    });

    test('a missing, blank or non-string text is an error', () {
      expect(_parse({}).error, contains('text is required'));
      expect(_parse({'text': ''}).error, isNotNull);
      expect(_parse({'text': ' \n '}).error, isNotNull);
      expect(_parse({'text': null}).error, isNotNull);
      expect(_parse({'text': 5}).error, isNotNull);
      expect(_parse({'text': 'x'}).args.isEmpty, isFalse);
      expect(_parse({}).args, isEmpty);
    });

    test('4000 characters pass, 4001 do not', () {
      final ok = 'x' * 4000;
      expect(_parse({'text': ok}).error, isNull);
      expect(_parse({'text': ok}).args['text'], ok);
      final bad = _parse({'text': '${ok}x'});
      expect(bad.error, contains('4000'));
      expect(bad.args, isEmpty);
    });

    test('characters are counted as runes, not as code units', () {
      final ok = '😀' * 4000;
      expect(_parse({'text': ok}).error, isNull);
      expect(_parse({'text': '$ok😀'}).error, isNotNull);
    });

    test('100 characters of title pass, 101 do not', () {
      expect(_parse({'text': 'hi', 'title': 'a' * 100}).error, isNull);
      final bad = _parse({'text': 'hi', 'title': 'a' * 101});
      expect(bad.error, contains('100'));
      expect(bad.args, isEmpty);
    });

    test('the text is not quoted in an error', () {
      final bad = _parse({'text': 'secret ' * 1000});
      expect(bad.error, isNotNull);
      expect(bad.error, isNot(contains('secret')));
    });

    test('another tool name is unknown', () {
      expect(mindParseShareArgs('dial', {'text': 'hi'}).error, 'Unknown tool.');
    });
  });

  group('share among the phone tools', () {
    test('the name and the definition are listed', () {
      expect(mindShareToolNames, {mindShareTool});
      expect(mindIsAndroidToolName(mindShareTool), isTrue);
      expect(mindAndroidToolNames, containsAll(mindShareToolNames));
      final names = mindShareToolDefinitions.map((t) => t.name).toSet();
      expect(names, mindShareToolNames);
      expect(
        mindAndroidToolDefinitions.map((t) => t.name),
        contains(mindShareTool),
      );
      expect(
        mindShareToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the definition asks for a text and may take a title', () {
      final schema = mindShareToolDefinitions.single.inputSchema;
      expect(schema['required'], ['text']);
      final props = schema['properties'] as Map<String, dynamic>;
      expect(props.keys, containsAll(['text', 'title']));
      expect((props['text'] as Map<String, dynamic>)['type'], 'string');
      expect((props['title'] as Map<String, dynamic>)['type'], 'string');
    });

    test('the common parser and the panel use the same check', () {
      final raw = {'text': ' hi ', 'title': ' T '};
      expect(mindParseAndroidArgs(mindShareTool, raw).args, {
        'text': 'hi',
        'title': 'T',
      });
      expect(mindAndroidPanelArgs(mindShareTool, raw), {
        'text': 'hi',
        'title': 'T',
      });
      expect(mindParseAndroidArgs(mindShareTool, {}).error, isNotNull);
      expect(mindAndroidPanelArgs(mindShareTool, {}), isNull);
    });

    test('a good call asks the user, a bad one does not', () {
      expect(_runs(mindShareTool, {'text': 'hi'}), isFalse);
      expect(_runs(mindShareTool, {}), isTrue);
    });

    test('LM Studio with tools gets share, an MCP tool of that name no', () {
      final all = [
        ...mindShareToolDefinitions,
        const ToolDefinition(
          name: mindShareTool,
          description: 'mcp',
          inputSchema: {'type': 'object'},
          providerType: ToolProviderType.mcp,
          providerRef: 'srv',
        ),
      ];
      final picked = mindSelectTools(
        all,
        mcpEnabled: false,
        serverType: ServerType.lmStudio,
        modelSupportsToolUse: true,
      );
      expect(picked, hasLength(1));
      expect(picked.single.providerType, ToolProviderType.builtIn);
    });
  });
}
