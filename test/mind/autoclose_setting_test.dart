import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/features/settings/views/mind_autoclose_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('the key is the one the Kotlin panel reads', () {
    expect(mindPanelAutoCloseKey, 'mindPanelAutoClose');
  });

  test('on by default, saved value wins', () async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    expect(mindReadPanelAutoClose(prefs), isTrue);
    await prefs.setBool(mindPanelAutoCloseKey, false);
    expect(mindReadPanelAutoClose(prefs), isFalse);
  });

  Future<SharedPreferences> pump(
    WidgetTester tester,
    Map<String, Object> initial,
  ) async {
    SharedPreferences.setMockInitialValues(initial);
    final prefs = await SharedPreferences.getInstance();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [sharedPreferencesProvider.overrideWithValue(prefs)],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('en'),
          home: const Scaffold(body: MindAutoCloseSetting()),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return prefs;
  }

  testWidgets('the switch is on at first and saves a change', (tester) async {
    final prefs = await pump(tester, {});
    expect(find.text('Close the panel after an action'), findsOneWidget);
    expect(tester.widget<SwitchListTile>(find.byType(SwitchListTile)).value,
        isTrue);
    await tester.tap(find.byType(SwitchListTile));
    await tester.pumpAndSettle();
    expect(prefs.getBool(mindPanelAutoCloseKey), isFalse);
    expect(tester.widget<SwitchListTile>(find.byType(SwitchListTile)).value,
        isFalse);
  });

  testWidgets('a saved off is shown off', (tester) async {
    await pump(tester, {mindPanelAutoCloseKey: false});
    expect(tester.widget<SwitchListTile>(find.byType(SwitchListTile)).value,
        isFalse);
  });
}
