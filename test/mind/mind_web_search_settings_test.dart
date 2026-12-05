import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/app_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/core/theme/app_theme.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_service.dart';
import 'package:localmind/features/chat/providers/tooling_providers.dart';
import 'package:localmind/features/mcp/views/components/web_search_settings_card.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shadcn_ui/shadcn_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

class _MemoryKeys extends WebSearchKeyStore {
  final values = <WebSearchProviderKind, String>{};

  @override
  Future<String?> read(WebSearchProviderKind kind) async => values[kind];

  @override
  Future<void> write(WebSearchProviderKind kind, String? value) async {
    if (value == null) {
      values.remove(kind);
    } else {
      values[kind] = value;
    }
  }
}

class _BrokenKeys extends WebSearchKeyStore {
  @override
  Future<String?> read(WebSearchProviderKind kind) async {
    throw StateError('no secure storage');
  }
}

Future<ProviderContainer> _pumpCard(
  WidgetTester tester,
  WebSearchKeyStore store,
) async {
  final prefs = await SharedPreferences.getInstance();
  final container = ProviderContainer(
    overrides: [
      sharedPreferencesProvider.overrideWithValue(prefs),
      webSearchKeyStoreProvider.overrideWithValue(store),
    ],
  );
  addTearDown(container.dispose);

  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: ShadTheme(
        data: AppTheme.lightShadTheme,
        child: const MaterialApp(
          locale: Locale('en'),
          localizationsDelegates: [
            AppLocalizations.delegate,
            GlobalMaterialLocalizations.delegate,
            GlobalWidgetsLocalizations.delegate,
            GlobalCupertinoLocalizations.delegate,
          ],
          supportedLocales: AppLocalizations.supportedLocales,
          home: Scaffold(
            body: SingleChildScrollView(child: WebSearchSettingsCard()),
          ),
        ),
      ),
    ),
  );
  await tester.pumpAndSettle();
  return container;
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    SharedPreferences.setMockInitialValues({});
  });

  group('web search default provider', () {
    test('is Exa for a fresh install and for settings without it', () {
      expect(AppSettings().webSearchProvider, 'exa');
      final map = AppSettings().toMap()..remove('webSearchProvider');
      expect(AppSettings.fromMap(map).webSearchProvider, 'exa');
      expect(WebSearchProviderKind.values.first, WebSearchProviderKind.exa);
      expect(WebSearchProviderKind.parse(null), WebSearchProviderKind.exa);
      expect(WebSearchProviderKind.parse('other'), WebSearchProviderKind.exa);
      expect(WebSearchProviderKind.exa.needsApiKey, isTrue);
    });

    test('web search is on for a fresh install and for settings without it', () {
      expect(AppSettings().webSearchEnabled, isTrue);
      final map = AppSettings().toMap()..remove('webSearchEnabled');
      expect(AppSettings.fromMap(map).webSearchEnabled, isTrue);
    });

    test('keeps web search off when it was saved off', () {
      final map = AppSettings(webSearchEnabled: false).toMap();
      expect(AppSettings.fromMap(map).webSearchEnabled, isFalse);
    });

    test('keeps a provider that was already saved', () {
      for (final name in ['searxng', 'brave', 'tavily']) {
        final map = AppSettings(webSearchProvider: name).toMap();
        expect(AppSettings.fromMap(map).webSearchProvider, name);
        expect(WebSearchProviderKind.parse(name).name, name);
      }
    });
  });

  group('web search settings card', () {
    const keyField = ValueKey('web_search_api_key');

    testWidgets('a saved key switches web search on', (tester) async {
      final store = _MemoryKeys();
      final container = await _pumpCard(tester, store);
      container.read(settingsProvider.notifier).setWebSearchEnabled(false);
      await tester.pumpAndSettle();
      expect(container.read(settingsProvider).webSearchEnabled, isFalse);
      final chip = tester.widget<ChoiceChip>(
        find.byKey(const ValueKey('web_search_provider_exa')),
      );
      expect(chip.selected, isTrue);

      await tester.enterText(find.byKey(keyField), 'key-1');
      await tester.testTextInput.receiveAction(TextInputAction.done);
      await tester.pumpAndSettle();

      expect(store.values[WebSearchProviderKind.exa], 'key-1');
      expect(container.read(settingsProvider).webSearchEnabled, isTrue);
      expect(container.read(settingsProvider).webSearchProvider, 'exa');
      expect(find.byKey(keyField), findsOneWidget);
    });

    testWidgets('an empty key changes nothing', (tester) async {
      final store = _MemoryKeys();
      final container = await _pumpCard(tester, store);

      await tester.enterText(find.byKey(keyField), '   ');
      await tester.testTextInput.receiveAction(TextInputAction.done);
      await tester.pumpAndSettle();

      expect(store.values, isEmpty);
      expect(container.read(settingsProvider).webSearchEnabled, isTrue);
    });

    testWidgets('on by default but not ready without a key', (tester) async {
      final container = await _pumpCard(tester, _MemoryKeys());

      expect(container.read(settingsProvider).webSearchEnabled, isTrue);
      expect(await container.read(webSearchReadyProvider.future), isFalse);
      expect(tester.takeException(), isNull);
    });

    testWidgets('stays closed when search is off and a key is saved', (
      tester,
    ) async {
      final store = _MemoryKeys()..values[WebSearchProviderKind.exa] = 'k';
      final container = await _pumpCard(tester, store);
      container.read(settingsProvider.notifier).setWebSearchEnabled(false);
      await tester.pumpAndSettle();

      expect(find.byKey(keyField), findsNothing);
      expect(container.read(settingsProvider).webSearchEnabled, isFalse);
    });

    testWidgets('custom search checks the JSON before it saves it', (
      tester,
    ) async {
      final store = _MemoryKeys();
      await _pumpCard(tester, store);
      final chip = find.byKey(const ValueKey('web_search_provider_custom'));
      await tester.ensureVisible(chip);
      await tester.tap(chip);
      await tester.pumpAndSettle();

      await tester.enterText(find.byKey(keyField), 'not json');
      await tester.ensureVisible(find.byTooltip('Save'));
      await tester.tap(find.byTooltip('Save'));
      await tester.pumpAndSettle();
      expect(store.values, isEmpty);
      expect(
        find.byKey(const ValueKey('web_search_test_message')),
        findsOneWidget,
      );

      await tester.enterText(find.byKey(keyField), '{"url":"https://h/mcp"}');
      await tester.ensureVisible(find.byTooltip('Save'));
      await tester.tap(find.byTooltip('Save'));
      await tester.pumpAndSettle();
      expect(
        store.values[WebSearchProviderKind.custom],
        '{"url":"https://h/mcp"}',
      );
      expect(
        find.byKey(const ValueKey('web_search_test_message')),
        findsNothing,
      );
    });

    testWidgets('survives unreadable secure storage', (tester) async {
      await _pumpCard(tester, _BrokenKeys());

      expect(tester.takeException(), isNull);
      expect(find.byKey(keyField), findsOneWidget);
    });
  });
}
