import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/app_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/features/settings/views/mind_messages_setting.dart';
import 'package:localmind/features/settings/views/mind_phone_skills_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shared_preferences/shared_preferences.dart';

const _channel = MethodChannel(mindMessagesChannel);

void main() {
  Future<ProviderContainer> pump(
    WidgetTester tester, {
    required bool calendarHas,
    required bool calendarGrants,
  }) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
      _channel,
      (call) async => {'allowed': true},
    );
    addTearDown(
      () => tester.binding.defaultBinaryMessenger.setMockMethodCallHandler(
        _channel,
        null,
      ),
    );
    tester.view.physicalSize = const Size(800, 2400);
    tester.view.devicePixelRatio = 1;
    addTearDown(tester.view.resetPhysicalSize);
    addTearDown(tester.view.resetDevicePixelRatio);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [sharedPreferencesProvider.overrideWithValue(prefs)],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('en'),
          home: Scaffold(
            body: SingleChildScrollView(
              child: MindPhoneSkillsSetting(
                channel: _channel,
                calendarHasAccess: () async => calendarHas,
                calendarRequest: () async => calendarGrants,
                locationHasAccess: () async => false,
                locationRequest: () async => false,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
    return ProviderScope.containerOf(
      tester.element(find.byType(MindPhoneSkillsSetting)),
    );
  }

  testWidgets('shows six skills and permission states', (tester) async {
    await pump(tester, calendarHas: true, calendarGrants: true);
    expect(find.text('Phone skills'), findsOneWidget);
    for (final title in [
      'Calendar',
      'Location',
      'Alarm and timer',
      'Contacts',
      'Messages',
      'Map',
    ]) {
      expect(find.text(title), findsOneWidget);
    }
    expect(find.textContaining('Permission granted'), findsOneWidget);
    expect(find.textContaining('No permission'), findsOneWidget);
    expect(find.byType(SwitchListTile), findsNWidgets(2));
    expect(find.textContaining('Notification access is on'), findsOneWidget);
  });

  testWidgets('calendar switch turns on when access is granted', (
    tester,
  ) async {
    final container = await pump(
      tester,
      calendarHas: false,
      calendarGrants: true,
    );
    expect(container.read(settingsProvider).calendarToolsEnabled, isFalse);
    await tester.tap(find.text('Calendar'));
    await tester.pumpAndSettle();
    expect(container.read(settingsProvider).calendarToolsEnabled, isTrue);
  });

  testWidgets('calendar switch stays off when access is denied', (
    tester,
  ) async {
    final container = await pump(
      tester,
      calendarHas: false,
      calendarGrants: false,
    );
    await tester.tap(find.text('Calendar'));
    await tester.pumpAndSettle();
    expect(container.read(settingsProvider).calendarToolsEnabled, isFalse);
    expect(find.textContaining('Calendar permission denied'), findsOneWidget);
  });
}
