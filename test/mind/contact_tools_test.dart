import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_contact_tools.dart';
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

void main() {
  group('dial arguments', () {
    test('a name alone', () {
      final parsed = mindParseContactArgs(mindDialTool, {'name': '  Мама '});
      expect(parsed.error, isNull);
      expect(parsed.args, {'name': 'Мама'});
    });

    test('a number is cleaned', () {
      final parsed = mindParseContactArgs(mindDialTool, {
        'number': '+7 (999) 123-45-67',
      });
      expect(parsed.args, {'number': '+79991234567'});
      expect(
        mindParseContactArgs(mindDialTool, {'number': 112}).args,
        {'number': '112'},
      );
    });

    test('name and number are both kept', () {
      final parsed = mindParseContactArgs(mindDialTool, {
        'name': 'Анна',
        'number': '8 999 123 45 67',
      });
      expect(parsed.args, {'name': 'Анна', 'number': '89991234567'});
    });

    test('a bad number is dropped when there is a name', () {
      final parsed = mindParseContactArgs(mindDialTool, {
        'name': 'Анна',
        'number': '*21#',
      });
      expect(parsed.args, {'name': 'Анна'});
    });

    test('nobody to call is an error for the model', () {
      expect(mindParseContactArgs(mindDialTool, {}).error, isNotNull);
      expect(
        mindParseContactArgs(mindDialTool, {'number': '*21#'}).error,
        isNotNull,
      );
      expect(
        mindParseContactArgs(mindDialTool, {'number': '12'}).error,
        isNotNull,
      );
      expect(
        mindParseContactArgs(mindDialTool, {'name': '   '}).error,
        isNotNull,
      );
    });

    test('a long name is cut to 80 characters', () {
      final parsed = mindParseContactArgs(mindDialTool, {'name': 'я' * 200});
      expect((parsed.args['name'] as String).length, 80);
    });
  });

  group('find_contact arguments', () {
    test('needs a name', () {
      expect(
        mindParseContactArgs(mindFindContactTool, {'name': 'Анна'}).args,
        {'name': 'Анна'},
      );
      expect(mindParseContactArgs(mindFindContactTool, {}).error, isNotNull);
    });

    test('a number is not an argument of find_contact', () {
      final parsed = mindParseContactArgs(mindFindContactTool, {
        'name': 'Анна',
        'number': '112',
      });
      expect(parsed.args, {'name': 'Анна'});
    });
  });

  group('wired into the phone tools', () {
    test('names are phone tools', () {
      expect(mindIsAndroidToolName(mindDialTool), isTrue);
      expect(mindIsAndroidToolName(mindFindContactTool), isTrue);
      expect(mindIsAndroidToolName('web.search'), isFalse);
    });

    test('mindParseAndroidArgs and the panel arguments agree', () {
      expect(mindParseAndroidArgs(mindDialTool, {'name': 'Анна'}).args, {
        'name': 'Анна',
      });
      expect(mindParseAndroidArgs(mindDialTool, {}).error, isNotNull);
      expect(mindAndroidPanelArgs(mindDialTool, {'number': '112'}), {
        'number': '112',
      });
      expect(mindAndroidPanelArgs(mindFindContactTool, {}), isNull);
    });

    test('every contact tool has a built-in definition the model sees', () {
      final names = mindContactToolDefinitions.map((t) => t.name).toSet();
      expect(names, mindContactToolNames);
      final listed = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(listed.containsAll(mindContactToolNames), isTrue);
    });

    test('the person is always asked, except about wrong arguments', () {
      expect(_runs(mindDialTool, {'name': 'Анна'}), isFalse);
      expect(_runs(mindDialTool, {'number': '112'}), isFalse);
      expect(_runs(mindFindContactTool, {'name': 'Анна'}), isFalse);
      expect(_runs(mindDialTool, {}), isTrue);
      expect(_runs(mindFindContactTool, {}), isTrue);
    });
  });
}
