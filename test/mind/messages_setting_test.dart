import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/settings/views/mind_messages_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';

const _channel = MethodChannel(mindMessagesChannel);

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  final calls = <MethodCall>[];
  var state = <String, Object?>{};

  setUp(() {
    calls.clear();
    state = {
      'allowed': false,
      'connected': false,
      'restricted': true,
      'journalOn': false,
      'journalDays': 7,
    };
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(_channel, (call) async {
          calls.add(call);
          return call.method == 'state'
              ? state
              : (call.method == 'openAccess' ? true : null);
        });
  });

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(_channel, null);
  });

  Future<void> pumpSetting(WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        locale: const Locale('en'),
        home: const Scaffold(
          body: SingleChildScrollView(child: MindMessagesSetting()),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  test('journal days: unknown values read as the default', () {
    expect(mindJournalDaysFrom(null), 7);
    expect(mindJournalDaysFrom('3'), 7);
    expect(mindJournalDaysFrom(5), 7);
    expect(mindJournalDaysFrom(1), 1);
    expect(mindJournalDaysFrom(30), 30);
  });

  testWidgets('access off: status, hint, button opens the page', (
    tester,
  ) async {
    await pumpSetting(tester);
    expect(find.text('Access off'), findsOneWidget);
    expect(find.textContaining('Allow restricted settings'), findsOneWidget);
    expect(find.text('Clear journal'), findsNothing);
    await tester.tap(find.text('Open access settings'));
    await tester.pumpAndSettle();
    expect(calls.map((c) => c.method), contains('openAccess'));
  });

  testWidgets('access on but not connected: own status, no hint', (
    tester,
  ) async {
    state['allowed'] = true;
    await pumpSetting(tester);
    expect(find.text('Access on, not connected'), findsOneWidget);
    expect(find.textContaining('Allow restricted settings'), findsNothing);
  });

  testWidgets('journal switch saves, shows days and clear button', (
    tester,
  ) async {
    await pumpSetting(tester);
    await tester.tap(find.byType(SwitchListTile));
    await tester.pumpAndSettle();
    final set = calls.firstWhere((c) => c.method == 'setJournal');
    expect(set.arguments, {'on': true});
    expect(find.text('7 days'), findsOneWidget);
    await tester.tap(find.text('Clear journal'));
    await tester.pumpAndSettle();
    expect(calls.map((c) => c.method), contains('clearJournal'));
    expect(find.text('Journal cleared'), findsOneWidget);
  });

  testWidgets('days choice is saved', (tester) async {
    state['journalOn'] = true;
    await pumpSetting(tester);
    await tester.tap(find.text('7 days'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('30 days').last);
    await tester.pumpAndSettle();
    final set = calls.firstWhere((c) => c.method == 'setDays');
    expect(set.arguments, {'days': 30});
  });
}
