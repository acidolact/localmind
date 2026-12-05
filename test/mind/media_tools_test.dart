import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_media_tools.dart';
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
  group('media arguments', () {
    test('the four actions are kept', () {
      for (final action in ['play', 'pause', 'next', 'previous']) {
        final parsed = mindParseMediaArgs(mindMediaControlTool, {
          'action': action,
        });
        expect(parsed.error, isNull);
        expect(parsed.args, {'action': action});
      }
    });

    test('the action is trimmed and lowercased', () {
      expect(
        mindParseMediaArgs(mindMediaControlTool, {'action': ' Next '}).args,
        {'action': 'next'},
      );
    });

    test('anything else is an error for the model', () {
      expect(mindParseMediaArgs(mindMediaControlTool, {}).error, isNotNull);
      expect(
        mindParseMediaArgs(mindMediaControlTool, {'action': 'stop'}).error,
        isNotNull,
      );
      expect(
        mindParseMediaArgs(mindMediaControlTool, {'action': 5}).error,
        isNotNull,
      );
      expect(mindParseMediaArgs('nope', {'action': 'play'}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('media_control is a phone tool', () {
      expect(mindIsAndroidToolName(mindMediaControlTool), isTrue);
      expect(
        mindParseAndroidArgs(mindMediaControlTool, {'action': 'pause'}).args,
        {'action': 'pause'},
      );
      expect(mindParseAndroidArgs(mindMediaControlTool, {}).error, isNotNull);
      expect(
        mindAndroidPanelArgs(mindMediaControlTool, {'action': 'next'}),
        {'action': 'next'},
      );
      expect(mindAndroidPanelArgs(mindMediaControlTool, {}), isNull);
    });

    test('the media tool has a built-in definition among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindMediaToolNames));
      expect(
        mindMediaToolDefinitions.map((t) => t.name).toSet(),
        mindMediaToolNames,
      );
    });

    test('the person is asked, except for wrong arguments', () {
      expect(_runs(mindMediaControlTool, {'action': 'play'}), isFalse);
      expect(_runs(mindMediaControlTool, {}), isTrue);
    });
  });
}
