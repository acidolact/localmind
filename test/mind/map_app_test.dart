import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/core/utils/mind_map_app.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/tools/mind_android_tool_provider.dart';
import 'package:localmind/features/settings/views/mind_map_app_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shared_preferences/shared_preferences.dart';

const _channel = MethodChannel('dev.ustno.mind/android_tools');

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('map app value', () {
    test('unknown values read as auto', () {
      expect(mindMapAppFrom(null), mindMapAppAuto);
      expect(mindMapAppFrom('bogus'), mindMapAppAuto);
      expect(mindMapAppFrom(3), mindMapAppAuto);
      expect(mindMapAppFrom('2gis'), mindMapApp2gis);
      expect(mindMapAppFrom('yandex'), mindMapAppYandex);
      expect(mindMapAppFrom('other'), mindMapAppOther);
    });

    test('read and write', () async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      expect(await mindReadMapApp(prefs: prefs), mindMapAppAuto);
      await mindWriteMapApp(prefs, mindMapApp2gis);
      expect(prefs.getString(mindMapAppKey), '2gis');
      expect(await mindReadMapApp(prefs: prefs), mindMapApp2gis);
      await mindWriteMapApp(prefs, 'bogus');
      expect(await mindReadMapApp(prefs: prefs), mindMapAppAuto);
    });
  });

  group('open_map route arguments', () {
    test('route and from are kept, from only with route', () {
      final route = mindParseAndroidArgs(mindOpenMapTool, {
        'query': ' Tverskaya 1 ',
        'route': true,
        'from': ' Arbat 5 ',
      });
      expect(route.args, {
        'query': 'Tverskaya 1',
        'route': true,
        'from': 'Arbat 5',
      });
      final noRoute = mindParseAndroidArgs(mindOpenMapTool, {
        'query': 'Tverskaya 1',
        'from': 'Arbat 5',
      });
      expect(noRoute.args, {'query': 'Tverskaya 1'});
      final stringRoute = mindParseAndroidArgs(mindOpenMapTool, {
        'query': 'Tverskaya 1',
        'route': 'true',
      });
      expect(stringRoute.args, {'query': 'Tverskaya 1'});
    });

    test('route without a place is an error', () {
      expect(
        mindParseAndroidArgs(mindOpenMapTool, {'route': true}).error,
        isNotNull,
      );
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

    MindAndroidToolProvider provider() => MindAndroidToolProvider(
      channel: _channel,
      available: true,
      mapApp: () async => mindMapApp2gis,
    );

    test('open_map gets the app', () async {
      final result = await provider().execute(mindOpenMapTool, {
        'query': 'cafe',
        'route': true,
        'app': 'yandex',
      });
      expect(result.success, isTrue);
      expect(sent!['tool'], 'open_map');
      expect(sent!['args'], {'query': 'cafe', 'route': true, 'app': '2gis'});
    });

    test('other tools get no app', () async {
      await provider().execute(mindSetTimerTool, {'seconds': 60});
      expect(sent!['args'], {'seconds': 60});
    });
  });

  testWidgets('the setting saves the choice', (tester) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [sharedPreferencesProvider.overrideWithValue(prefs)],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('en'),
          home: const Scaffold(body: MindMapAppSetting()),
        ),
      ),
    );
    expect(find.text('Map app'), findsOneWidget);
    expect(find.text('Automatic'), findsOneWidget);
    await tester.tap(find.byType(DropdownButton<String>));
    await tester.pumpAndSettle();
    await tester.tap(find.text('2GIS').last);
    await tester.pumpAndSettle();
    expect(prefs.getString(mindMapAppKey), '2gis');
    expect(find.text('2GIS'), findsOneWidget);
  });
}
