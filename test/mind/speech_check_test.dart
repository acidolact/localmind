import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/services/android_assistant_service.dart';
import 'package:localmind/features/chat/providers/tooling_providers.dart';
import 'package:localmind/features/settings/views/mind_readiness_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';

const _speech = MethodChannel('test/speech_check');
const _messages = MethodChannel('test/messages_check');

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  final calls = <String>[];
  var mic = false;
  var model = false;

  setUp(() {
    calls.clear();
    mic = false;
    model = false;
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(_speech, (call) async {
      calls.add(call.method);
      if (call.method == 'state') return {'mic': mic, 'model': model};
      if (call.method == 'requestMic') return false;
      return true;
    });
    messenger.setMockMethodCallHandler(_messages, (call) async {
      return {'allowed': false};
    });
  });

  tearDown(() {
    final messenger =
        TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
    messenger.setMockMethodCallHandler(_speech, null);
    messenger.setMockMethodCallHandler(_messages, null);
  });

  Future<void> pumpList(WidgetTester tester) async {
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          androidAssistantServiceProvider.overrideWithValue(
            AndroidAssistantService(supportedPlatform: false),
          ),
          webSearchReadyProvider.overrideWith((ref) async => false),
        ],
        child: MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: const Locale('en'),
          home: const Scaffold(
            body: SingleChildScrollView(
              child: MindReadinessSetting(
                channel: _messages,
                speechChannel: _speech,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('no microphone, no model: both rows say so, button asks', (
    tester,
  ) async {
    await pumpList(tester);
    expect(find.text('Not allowed'), findsOneWidget);
    expect(find.text('Not downloaded'), findsOneWidget);
    expect(find.text('Allow microphone'), findsOneWidget);
    await tester.tap(find.text('Allow microphone'));
    await tester.pumpAndSettle();
    expect(calls, contains('requestMic'));
    expect(find.text('Open app settings'), findsOneWidget);
    await tester.tap(find.text('Open app settings'));
    await tester.pumpAndSettle();
    expect(calls, contains('openAppSettings'));
  });

  testWidgets('microphone and model ready: ticks, no button', (tester) async {
    mic = true;
    model = true;
    await pumpList(tester);
    expect(find.text('Allowed'), findsOneWidget);
    expect(find.text('Downloaded'), findsOneWidget);
    expect(find.text('Allow microphone'), findsNothing);
  });
}
