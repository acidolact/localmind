import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_location_tools.dart';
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
  group('where_am_i arguments', () {
    test('no arguments are needed and extra ones are dropped', () {
      expect(mindParseLocationArgs(mindWhereAmITool, {}).args, isEmpty);
      expect(mindParseLocationArgs(mindWhereAmITool, {}).error, isNull);
      final withExtra = mindParseLocationArgs(mindWhereAmITool, {
        'lat': 1.5,
        'query': 'home',
      });
      expect(withExtra.error, isNull);
      expect(withExtra.args, isEmpty);
    });

    test('an unknown tool is an error', () {
      expect(mindParseLocationArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('where_am_i is a phone tool', () {
      expect(mindIsAndroidToolName(mindWhereAmITool), isTrue);
      expect(mindParseAndroidArgs(mindWhereAmITool, {}).error, isNull);
      expect(mindParseAndroidArgs(mindWhereAmITool, {}).args, isEmpty);
      expect(mindAndroidPanelArgs(mindWhereAmITool, {}), isEmpty);
    });

    test('the definition is among the phone tools and is built in', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindLocationToolNames));
      expect(
        mindLocationToolDefinitions.map((t) => t.name).toSet(),
        mindLocationToolNames,
      );
      expect(
        mindLocationToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the person is asked before every call', () {
      expect(_runs(mindWhereAmITool, {}), isFalse);
      expect(_runs(mindWhereAmITool, {'x': 1}), isFalse);
    });
  });
}
