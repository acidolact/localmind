import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_app_tools.dart';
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
  group('launch_app arguments', () {
    test('the name is trimmed and kept', () {
      expect(
        mindParseAppArgs(mindLaunchAppTool, {'name': '  Chrome '}).args,
        {'name': 'Chrome'},
      );
    });

    test('a missing, empty, long or non-text name is an error', () {
      expect(mindParseAppArgs(mindLaunchAppTool, {}).error, isNotNull);
      expect(
        mindParseAppArgs(mindLaunchAppTool, {'name': '  '}).error,
        isNotNull,
      );
      expect(
        mindParseAppArgs(mindLaunchAppTool, {'name': 5}).error,
        isNotNull,
      );
      expect(
        mindParseAppArgs(mindLaunchAppTool, {'name': 'x' * 81}).error,
        isNotNull,
      );
    });
  });

  group('do_not_disturb arguments', () {
    test('every mode is kept in lower case', () {
      for (final mode in mindDndModes) {
        expect(
          mindParseAppArgs(mindDoNotDisturbTool, {'mode': ' ${mode.toUpperCase()} '})
              .args,
          {'mode': mode},
        );
      }
    });

    test('an unknown or missing mode is an error', () {
      expect(mindParseAppArgs(mindDoNotDisturbTool, {}).error, isNotNull);
      expect(
        mindParseAppArgs(mindDoNotDisturbTool, {'mode': 'on'}).error,
        isNotNull,
      );
      expect(
        mindParseAppArgs(mindDoNotDisturbTool, {'mode': 1}).error,
        isNotNull,
      );
    });

    test('an unknown tool is an error', () {
      expect(mindParseAppArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('the app tools are phone tools', () {
      expect(mindIsAndroidToolName(mindLaunchAppTool), isTrue);
      expect(mindIsAndroidToolName(mindDoNotDisturbTool), isTrue);
      expect(
        mindParseAndroidArgs(mindLaunchAppTool, {'name': 'Clock'}).args,
        {'name': 'Clock'},
      );
      expect(
        mindParseAndroidArgs(mindDoNotDisturbTool, {}).error,
        isNotNull,
      );
      expect(
        mindAndroidPanelArgs(mindDoNotDisturbTool, {'mode': 'off'}),
        {'mode': 'off'},
      );
      expect(mindAndroidPanelArgs(mindLaunchAppTool, {}), isNull);
    });

    test('every app tool has a built-in definition among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindAppToolNames));
      expect(
        mindAppToolDefinitions.map((t) => t.name).toSet(),
        mindAppToolNames,
      );
    });

    test('the person is asked, except for wrong arguments', () {
      expect(_runs(mindLaunchAppTool, {'name': 'Clock'}), isFalse);
      expect(_runs(mindDoNotDisturbTool, {'mode': 'off'}), isFalse);
      expect(_runs(mindLaunchAppTool, {}), isTrue);
      expect(_runs(mindDoNotDisturbTool, {}), isTrue);
    });
  });
}
