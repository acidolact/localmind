import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_device_tools.dart';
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
  group('flashlight arguments', () {
    test('a boolean is kept', () {
      expect(
        mindParseDeviceArgs(mindFlashlightTool, {'on': true}).args,
        {'on': true},
      );
      expect(
        mindParseDeviceArgs(mindFlashlightTool, {'on': false}).args,
        {'on': false},
      );
    });

    test('anything else is an error for the model', () {
      expect(mindParseDeviceArgs(mindFlashlightTool, {}).error, isNotNull);
      expect(
        mindParseDeviceArgs(mindFlashlightTool, {'on': 'true'}).error,
        isNotNull,
      );
    });
  });

  group('volume arguments', () {
    test('a level defaults to the media volume', () {
      final parsed = mindParseDeviceArgs(mindSetVolumeTool, {'level': 40});
      expect(parsed.error, isNull);
      expect(parsed.args, {'stream': 'media', 'level': 40});
    });

    test('a numeric string and a whole double are accepted', () {
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {'level': '70'}).args,
        {'stream': 'media', 'level': 70},
      );
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {'level': 0.0}).args,
        {'stream': 'media', 'level': 0},
      );
    });

    test('a direction and a stream', () {
      final parsed = mindParseDeviceArgs(mindSetVolumeTool, {
        'direction': ' Up ',
        'stream': 'Ring',
      });
      expect(parsed.args, {'stream': 'ring', 'direction': 'up'});
    });

    test('the level wins over the direction', () {
      final parsed = mindParseDeviceArgs(mindSetVolumeTool, {
        'level': 30,
        'direction': 'up',
      });
      expect(parsed.args, {'stream': 'media', 'level': 30});
    });

    test('wrong arguments are errors for the model', () {
      expect(mindParseDeviceArgs(mindSetVolumeTool, {}).error, isNotNull);
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {'level': 101}).error,
        isNotNull,
      );
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {'level': -1}).error,
        isNotNull,
      );
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {'level': 5.5}).error,
        isNotNull,
      );
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {
          'level': 5,
          'stream': 'call',
        }).error,
        isNotNull,
      );
      expect(
        mindParseDeviceArgs(mindSetVolumeTool, {'direction': 'left'}).error,
        isNotNull,
      );
    });

    test('an unknown tool is an error', () {
      expect(mindParseDeviceArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('the device tools are phone tools', () {
      expect(mindIsAndroidToolName(mindFlashlightTool), isTrue);
      expect(mindIsAndroidToolName(mindSetVolumeTool), isTrue);
      expect(
        mindParseAndroidArgs(mindFlashlightTool, {'on': true}).args,
        {'on': true},
      );
      expect(
        mindParseAndroidArgs(mindSetVolumeTool, {}).error,
        isNotNull,
      );
      expect(
        mindAndroidPanelArgs(mindSetVolumeTool, {'level': 10}),
        {'stream': 'media', 'level': 10},
      );
      expect(mindAndroidPanelArgs(mindFlashlightTool, {}), isNull);
    });

    test('every device tool has a built-in definition among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindDeviceToolNames));
      expect(
        mindDeviceToolDefinitions.map((t) => t.name).toSet(),
        mindDeviceToolNames,
      );
    });

    test('the person is asked, except for wrong arguments', () {
      expect(_runs(mindFlashlightTool, {'on': true}), isFalse);
      expect(_runs(mindSetVolumeTool, {'level': 30}), isFalse);
      expect(_runs(mindFlashlightTool, {}), isTrue);
      expect(_runs(mindSetVolumeTool, {}), isTrue);
    });
  });
}
