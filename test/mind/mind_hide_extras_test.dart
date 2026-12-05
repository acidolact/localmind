import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/app_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/core/theme/app_theme.dart';
import 'package:localmind/features/personas/data/models/persona.dart';
import 'package:localmind/features/personas/providers/personas_providers.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/features/servers/providers/server_providers.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:localmind/features/settings/views/settings_screen.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:package_info_plus/package_info_plus.dart';
import 'package:shadcn_ui/shadcn_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

class _NoServers extends ServersNotifier {
  @override
  Future<List<Server>> build() async => const [];
}

class _NoPersonas extends PersonasNotifier {
  @override
  Future<List<Persona>> build() async => const [];
}

Future<ProviderContainer> _pump(WidgetTester tester) async {
  tester.view.physicalSize = const Size(700, 1000);
  tester.view.devicePixelRatio = 1;
  addTearDown(tester.view.resetPhysicalSize);
  addTearDown(tester.view.resetDevicePixelRatio);

  SharedPreferences.setMockInitialValues({});
  final prefs = await SharedPreferences.getInstance();
  final container = ProviderContainer(
    overrides: [
      sharedPreferencesProvider.overrideWithValue(prefs),
      packageInfoProvider.overrideWith(
        (ref) async => PackageInfo(
          appName: 'LocalMind',
          packageName: 'test',
          version: '1.0.0',
          buildNumber: '1',
        ),
      ),
      serversProvider.overrideWith(_NoServers.new),
      personasNotifierProvider.overrideWith(_NoPersonas.new),
    ],
  );
  addTearDown(container.dispose);

  await tester.pumpWidget(
    UncontrolledProviderScope(
      container: container,
      child: ShadTheme(
        data: AppTheme.lightShadTheme,
        child: MaterialApp(
          theme: AppTheme.lightTheme,
          locale: const Locale('en'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: const Scaffold(body: SettingsViews()),
        ),
      ),
    ),
  );
  await tester.pump(const Duration(milliseconds: 100));
  return container;
}

void main() {
  test('local models and LM Studio search are off by default', () {
    expect(AppSettings().localModelsEnabled, isFalse);
    expect(AppSettings().lmStudioSearchEnabled, isFalse);
  });

  test('settings saved without the keys read as off', () {
    final restored = AppSettings.fromMap(const <String, dynamic>{});
    expect(restored.localModelsEnabled, isFalse);
    expect(restored.lmStudioSearchEnabled, isFalse);
  });

  test('saved true values round-trip through toMap and fromMap', () {
    final restored = AppSettings.fromMap(
      AppSettings(localModelsEnabled: true, lmStudioSearchEnabled: true)
          .toMap(),
    );
    expect(restored.localModelsEnabled, isTrue);
    expect(restored.lmStudioSearchEnabled, isTrue);
  });

  testWidgets('on-device rows appear only after the local models switch', (
    tester,
  ) async {
    final container = await _pump(tester);
    expect(find.text('Local models on this device'), findsOneWidget);
    expect(find.text('LM Studio model search'), findsOneWidget);
    expect(find.text('Manage On-Device Models'), findsNothing);
    expect(find.text('Unload all models before loading a new one'), findsNothing);

    await tester.ensureVisible(find.text('Local models on this device'));
    await tester.pump();
    await tester.tap(find.text('Local models on this device'));
    await tester.pump();

    expect(container.read(settingsProvider).localModelsEnabled, isTrue);
    expect(find.text('Manage On-Device Models'), findsOneWidget);
  });

  testWidgets('the LM Studio search switch saves the setting', (tester) async {
    final container = await _pump(tester);
    await tester.ensureVisible(find.text('LM Studio model search'));
    await tester.pump();
    await tester.tap(find.text('LM Studio model search'));
    await tester.pump();
    expect(container.read(settingsProvider).lmStudioSearchEnabled, isTrue);
  });
}
