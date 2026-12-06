import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_settings_tools.dart';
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
  group('open_settings arguments', () {
    test('both screens are kept in lower case', () {
      for (final screen in mindSettingsScreens) {
        expect(
          mindParseSettingsArgs(mindOpenSettingsTool, {
            'screen': ' ${screen.toUpperCase()} ',
          }).args,
          {'screen': screen},
        );
      }
    });

    test('an unknown, missing or non-text screen is an error', () {
      expect(mindParseSettingsArgs(mindOpenSettingsTool, {}).error, isNotNull);
      expect(
        mindParseSettingsArgs(mindOpenSettingsTool, {'screen': 'nfc'}).error,
        isNotNull,
      );
      expect(
        mindParseSettingsArgs(mindOpenSettingsTool, {'screen': 1}).error,
        isNotNull,
      );
    });

    test('an unknown tool is an error', () {
      expect(mindParseSettingsArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('open_settings is a phone tool', () {
      expect(mindIsAndroidToolName(mindOpenSettingsTool), isTrue);
      expect(
        mindParseAndroidArgs(mindOpenSettingsTool, {'screen': 'wifi'}).args,
        {'screen': 'wifi'},
      );
      expect(
        mindParseAndroidArgs(mindOpenSettingsTool, {}).error,
        isNotNull,
      );
      expect(
        mindAndroidPanelArgs(mindOpenSettingsTool, {'screen': 'bluetooth'}),
        {'screen': 'bluetooth'},
      );
      expect(mindAndroidPanelArgs(mindOpenSettingsTool, {}), isNull);
    });

    test('the definition is built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindSettingsToolNames));
      expect(
        mindSettingsToolDefinitions.map((t) => t.name).toSet(),
        mindSettingsToolNames,
      );
    });

    test('the person is asked, except for wrong arguments', () {
      expect(_runs(mindOpenSettingsTool, {'screen': 'wifi'}), isFalse);
      expect(_runs(mindOpenSettingsTool, {}), isTrue);
    });
  });
}
