import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/mind_url_tools.dart';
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

MindUrlArgs _parse(Object? urls) =>
    mindParseUrlArgs(mindOpenUrlTool, {'urls': urls});

void main() {
  group('open_url arguments', () {
    test('one address is trimmed and kept as written', () {
      final parsed = _parse(['  https://example.com/a?b=1#c  ']);
      expect(parsed.error, isNull);
      expect(parsed.args, {
        'urls': ['https://example.com/a?b=1#c'],
      });
    });

    test('http, https and capital letters in the scheme pass', () {
      final parsed = _parse(['http://a.org', 'HTTPS://B.org/x']);
      expect(parsed.error, isNull);
      expect(parsed.args, {
        'urls': ['http://a.org', 'HTTPS://B.org/x'],
      });
    });

    test('five addresses pass, order is kept', () {
      final list = [for (var i = 1; i <= 5; i++) 'https://site$i.org'];
      final parsed = _parse(list);
      expect(parsed.error, isNull);
      expect(parsed.args, {'urls': list});
    });

    test('more than five is an error, the list is not cut', () {
      final list = [for (var i = 1; i <= 6; i++) 'https://site$i.org'];
      final parsed = _parse(list);
      expect(parsed.error, contains('at most 5'));
      expect(parsed.args, isEmpty);
    });

    test('repeats are dropped, the first one stays', () {
      final parsed = _parse([
        'https://a.org',
        'https://b.org',
        ' https://a.org ',
      ]);
      expect(parsed.args, {
        'urls': ['https://a.org', 'https://b.org'],
      });
    });

    test('missing, empty or not a list is an error', () {
      expect(mindParseUrlArgs(mindOpenUrlTool, {}).error, isNotNull);
      expect(_parse(null).error, isNotNull);
      expect(_parse(<String>[]).error, isNotNull);
      expect(_parse('https://a.org').error, isNotNull);
    });

    test('an item that is not a string is an error', () {
      expect(_parse(['https://a.org', 5]).error, isNotNull);
      expect(_parse([null]).error, isNotNull);
    });

    test('other schemes are refused', () {
      for (final bad in [
        'ftp://a.org/file',
        'javascript:alert(1)',
        'intent://a.org#Intent;end',
        'tel:+79991234567',
        'file:///etc/hosts',
        'content://a/b',
        'a.org',
        '//a.org/x',
      ]) {
        expect(_parse([bad]).error, isNotNull, reason: bad);
      }
    });

    test('an empty host is refused', () {
      for (final bad in ['http://', 'https:///path', 'https://:80/x']) {
        expect(_parse([bad]).error, isNotNull, reason: bad);
      }
    });

    test('spaces and empty text are refused', () {
      for (final bad in ['', '   ', 'https://a.org/a b', 'https://a .org']) {
        expect(_parse([bad]).error, isNotNull, reason: bad);
      }
    });

    test('a login in the address is refused', () {
      expect(_parse(['https://user@a.org']).error, isNotNull);
      expect(_parse(['https://user:pass@a.org/x']).error, isNotNull);
      expect(_parse(['https://a.org/user@b']).error, isNull);
    });

    test('2000 characters pass, 2001 do not', () {
      const head = 'https://a.org/';
      final ok = head + 'x' * (2000 - head.length);
      expect(ok.length, 2000);
      expect(_parse([ok]).error, isNull);
      expect(_parse(['${ok}x']).error, isNotNull);
    });

    test('one bad address spoils the call and is not quoted in the error', () {
      final parsed = _parse(['https://a.org', 'ftp://secret.example/file']);
      expect(parsed.error, contains('item 2'));
      expect(parsed.error, isNot(contains('secret')));
    });

    test('another tool name is unknown', () {
      expect(mindParseUrlArgs('dial', {'urls': []}).error, 'Unknown tool.');
    });
  });

  group('open_url among the phone tools', () {
    test('the name and the definition are listed', () {
      expect(mindUrlToolNames, {mindOpenUrlTool});
      expect(mindIsAndroidToolName(mindOpenUrlTool), isTrue);
      expect(mindAndroidToolNames, containsAll(mindUrlToolNames));
      final names = mindUrlToolDefinitions.map((t) => t.name).toSet();
      expect(names, mindUrlToolNames);
      expect(
        mindAndroidToolDefinitions.map((t) => t.name),
        contains(mindOpenUrlTool),
      );
      expect(
        mindUrlToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the definition asks for a list of strings', () {
      final schema = mindUrlToolDefinitions.single.inputSchema;
      expect(schema['required'], ['urls']);
      final urls =
          (schema['properties'] as Map<String, dynamic>)['urls']
              as Map<String, dynamic>;
      expect(urls['type'], 'array');
      expect(urls['items'], {'type': 'string'});
    });

    test('the common parser and the panel use the same check', () {
      final raw = {
        'urls': [' https://a.org '],
      };
      expect(mindParseAndroidArgs(mindOpenUrlTool, raw).args, {
        'urls': ['https://a.org'],
      });
      expect(mindAndroidPanelArgs(mindOpenUrlTool, raw), {
        'urls': ['https://a.org'],
      });
      expect(
        mindParseAndroidArgs(mindOpenUrlTool, {'urls': []}).error,
        isNotNull,
      );
      expect(mindAndroidPanelArgs(mindOpenUrlTool, {'urls': []}), isNull);
    });

    test('a good call asks the user, a bad one does not', () {
      expect(
        _runs(mindOpenUrlTool, {
          'urls': ['https://a.org'],
        }),
        isFalse,
      );
      expect(_runs(mindOpenUrlTool, {'urls': []}), isTrue);
    });

    test('LM Studio with tools gets open_url, an MCP tool of that name no', () {
      final all = [
        ...mindUrlToolDefinitions,
        const ToolDefinition(
          name: mindOpenUrlTool,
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
  });
}
