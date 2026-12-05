import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/services/android_assistant_service.dart';
import 'package:localmind/features/settings/views/mind_diagnostics_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  const channel = MethodChannel('localmind/android_assistant_diag_test');
  final messenger =
      TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;

  tearDown(() {
    messenger.setMockMethodCallHandler(channel, null);
  });

  Future<List<String>> pump(WidgetTester tester) async {
    final calls = <String>[];
    messenger.setMockMethodCallHandler(channel, (call) async {
      calls.add(call.method);
      if (call.method == 'getAssistantLog') return 'line one';
      return null;
    });
    final service = AndroidAssistantService(
      channel: channel,
      supportedPlatform: true,
    );
    addTearDown(service.dispose);
    await tester.pumpWidget(
      ProviderScope(
        overrides: [androidAssistantServiceProvider.overrideWithValue(service)],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('en'),
          home: const Scaffold(body: MindDiagnosticsSetting()),
        ),
      ),
    );
    return calls;
  }

  testWidgets('shows the assistant log in a dialog', (tester) async {
    final calls = await pump(tester);
    expect(find.text('Diagnostics'), findsOneWidget);
    await tester.tap(find.text('Assistant log'));
    await tester.pumpAndSettle();
    expect(calls, ['getAssistantLog']);
    expect(find.text('line one'), findsOneWidget);
    await tester.tap(find.text('Close'));
    await tester.pumpAndSettle();
    expect(find.text('line one'), findsNothing);
  });

  testWidgets('opens the panel diagnostics screen', (tester) async {
    final calls = await pump(tester);
    await tester.tap(find.text('Panel diagnostics'));
    await tester.pumpAndSettle();
    expect(calls, ['openDiagnostics']);
  });
}
