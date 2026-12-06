import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_place_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/mind_android_tool_provider.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';

const _channel = MethodChannel('dev.ustno.mind/android_tools');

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
  TestWidgetsFlutterBinding.ensureInitialized();

  group('nearby_places arguments', () {
    test('the query is cleaned and extra keys are dropped', () {
      final parsed = mindParsePlaceArgs(mindNearbyPlacesTool, {
        'query': '  24 hour   pharmacy ',
        'lat': 1.5,
      });
      expect(parsed.error, isNull);
      expect(parsed.args, {'query': '24 hour pharmacy'});
    });

    test('a long query is cut to 200 characters', () {
      final parsed = mindParsePlaceArgs(mindNearbyPlacesTool, {
        'query': 'a' * 300,
      });
      expect((parsed.args['query'] as String).length, 200);
    });

    test('a missing, empty or non-text query is an error', () {
      expect(mindParsePlaceArgs(mindNearbyPlacesTool, {}).error, isNotNull);
      expect(
        mindParsePlaceArgs(mindNearbyPlacesTool, {'query': ' '}).error,
        isNotNull,
      );
      expect(
        mindParsePlaceArgs(mindNearbyPlacesTool, {'query': 5}).error,
        isNotNull,
      );
    });

    test('an unknown tool is an error', () {
      expect(mindParsePlaceArgs('nope', {'query': 'x'}).error, isNotNull);
    });
  });

  group('wiring', () {
    test('nearby_places is a phone tool', () {
      expect(mindIsAndroidToolName(mindNearbyPlacesTool), isTrue);
      expect(
        mindParseAndroidArgs(mindNearbyPlacesTool, {'query': 'cafe'}).args,
        {'query': 'cafe'},
      );
      expect(mindParseAndroidArgs(mindNearbyPlacesTool, {}).error, isNotNull);
      expect(
        mindAndroidPanelArgs(mindNearbyPlacesTool, {'query': 'cafe'}),
        {'query': 'cafe'},
      );
    });

    test('the definition is among the phone tools and is built in', () {
      final names = mindAndroidToolDefinitions.map((t) => t.name).toSet();
      expect(names, containsAll(mindPlaceToolNames));
      expect(
        mindPlaceToolDefinitions.map((t) => t.name).toSet(),
        mindPlaceToolNames,
      );
      expect(
        mindPlaceToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
    });

    test('the person is asked before a good call', () {
      expect(_runs(mindNearbyPlacesTool, {'query': 'cafe'}), isFalse);
    });

    test('a call with a wrong query runs at once to tell the model', () {
      expect(_runs(mindNearbyPlacesTool, {}), isTrue);
    });
  });

  group('provider sends the map app', () {
    Map<Object?, Object?>? sent;

    setUp(() {
      sent = null;
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(_channel, (call) async {
            sent = call.arguments as Map<Object?, Object?>;
            return {'ok': true, 'text': 'Done.', 'code': null};
          });
    });

    tearDown(() {
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
          .setMockMethodCallHandler(_channel, null);
    });

    test('nearby_places gets the app and nothing else', () async {
      final provider = MindAndroidToolProvider(
        channel: _channel,
        available: true,
        mapApp: () async => '2gis',
      );
      final result = await provider.execute(mindNearbyPlacesTool, {
        'query': 'cafe',
        'app': 'yandex',
        'lat': 1.5,
      });
      expect(result.success, isTrue);
      expect(sent!['tool'], 'nearby_places');
      expect(sent!['args'], {'query': 'cafe', 'app': '2gis'});
    });
  });
}
