import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_display_tools.dart';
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
  group('set_brightness arguments', () {
    test('a level from 0 to 100 is kept', () {
      expect(
        mindParseDisplayArgs(mindSetBrightnessTool, {'level': 40}).args,
        {'level': 40},
      );
      expect(
        mindParseDisplayArgs(mindSetBrightnessTool, {'level': 0}).args,
        {'level': 0},
      );
      expect(
        mindParseDisplayArgs(mindSetBrightnessTool, {'level': 100.0}).args,
        {'level': 100},
      );
      expect(
        mindParseDisplayArgs(mindSetBrightnessTool, {'level': ' 55 '}).args,
        {'level': 55},
      );
    });

    test('auto true is kept', () {
      expect(
        mindParseDisplayArgs(mindSetBrightnessTool, {'auto': true}).args,
        {'auto': true},
      );
    });

    test('a false auto with a level uses the level', () {
      expect(
        mindParseDisplayArgs(mindSetBrightnessTool, {
          'level': 30,
          'auto': false,
        }).args,
        {'level': 30},
      );
    });

    test('wrong arguments are an error', () {
      for (final args in <Map<String, dynamic>>[
        {},
        {'auto': false},
        {'auto': 'yes'},
        {'auto': true, 'level': 10},
        {'level': 101},
        {'level': -1},
        {'level': 5.5},
        {'level': 'high'},
      ]) {
        expect(
          mindParseDisplayArgs(mindSetBrightnessTool, args).error,
          isNotNull,
          reason: '$args',
        );
      }
    });
  });

  group('set_theme arguments', () {
    test('light and dark are kept in lower case', () {
      expect(
        mindParseDisplayArgs(mindSetThemeTool, {'mode': ' Dark '}).args,
        {'mode': 'dark'},
      );
      expect(
        mindParseDisplayArgs(mindSetThemeTool, {'mode': 'LIGHT'}).args,
        {'mode': 'light'},
      );
    });

    test('anything else is an error', () {
      expect(mindParseDisplayArgs(mindSetThemeTool, {}).error, isNotNull);
      expect(
        mindParseDisplayArgs(mindSetThemeTool, {'mode': 'auto'}).error,
        isNotNull,
      );
      expect(
        mindParseDisplayArgs(mindSetThemeTool, {'mode': 1}).error,
        isNotNull,
      );
    });

    test('an unknown tool is an error', () {
      expect(mindParseDisplayArgs('nope', {}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('both are phone tools', () {
      expect(mindIsAndroidToolName(mindSetBrightnessTool), isTrue);
      expect(mindIsAndroidToolName(mindSetThemeTool), isTrue);
      expect(
        mindParseAndroidArgs(mindSetBrightnessTool, {'level': 20}).args,
        {'level': 20},
      );
      expect(mindParseAndroidArgs(mindSetThemeTool, {'mode': 'dark'}).args, {
        'mode': 'dark',
      });
      expect(
        mindParseAndroidArgs(mindSetThemeTool, {'mode': 'x'}).error,
        isNotNull,
      );
      expect(mindAndroidPanelArgs(mindSetBrightnessTool, {}), isNull);
    });

    test('the definitions are built in and among the phone tools', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindDisplayToolNames));
      expect(
        mindDisplayToolDefinitions.map((t) => t.name).toSet(),
        mindDisplayToolNames,
      );
      expect(
        mindDisplayToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('a valid call asks the user, wrong arguments do not', () {
      expect(_runs(mindSetBrightnessTool, {'level': 50}), isFalse);
      expect(_runs(mindSetBrightnessTool, {'auto': true}), isFalse);
      expect(_runs(mindSetThemeTool, {'mode': 'dark'}), isFalse);
      expect(_runs(mindSetBrightnessTool, {}), isTrue);
      expect(_runs(mindSetThemeTool, {'mode': 'x'}), isTrue);
    });
  });

  group('every server may get the tools', () {
    final all = [
      ...mindDisplayToolDefinitions,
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

    test('they are offered to LM Studio, the phone model and OpenRouter', () {
      for (final type in [
        ServerType.lmStudio,
        ServerType.onDevice,
        ServerType.openRouter,
      ]) {
        expect(names(type), containsAll(mindDisplayToolNames));
      }
    });
  });
}
