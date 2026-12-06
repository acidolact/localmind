import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/settings/views/mind_trial_dictation.dart';
import 'package:localmind/l10n/app_localizations.dart';

const _channel = MethodChannel('test/speech_trial');

Future<void> _native(WidgetTester tester, String method, Object? args) async {
  final data = const StandardMethodCodec().encodeMethodCall(
    MethodCall(method, args),
  );
  await tester.binding.defaultBinaryMessenger.handlePlatformMessage(
    _channel.name,
    data,
    (_) {},
  );
  await tester.pump();
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  final calls = <String>[];
  var startAnswer = 'ok';
  var stopAnswer = 'hello world';

  setUp(() {
    calls.clear();
    startAnswer = 'ok';
    stopAnswer = 'hello world';
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(_channel, (call) async {
          calls.add(call.method);
          if (call.method == 'start') return startAnswer;
          if (call.method == 'stop') return stopAnswer;
          return null;
        });
  });

  tearDown(() {
    TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger
        .setMockMethodCallHandler(_channel, null);
  });

  Future<void> pumpTrial(WidgetTester tester) async {
    await tester.pumpWidget(
      MaterialApp(
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        locale: const Locale('en'),
        home: const Scaffold(body: MindTrialDictation(channel: _channel)),
      ),
    );
  }

  testWidgets('start, text events, stop shows the final text', (tester) async {
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    expect(calls, ['start']);
    expect(find.text('Stop'), findsOneWidget);
    await _native(tester, 'text', 'hello');
    expect(find.text('hello'), findsOneWidget);
    await tester.tap(find.text('Stop'));
    await tester.pumpAndSettle();
    expect(calls, ['start', 'stop']);
    expect(find.text('hello world'), findsOneWidget);
    expect(find.text('Start dictation'), findsOneWidget);
  });

  testWidgets('model missing is explained and the button comes back', (
    tester,
  ) async {
    startAnswer = 'model_missing';
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    expect(find.textContaining('not downloaded'), findsOneWidget);
    expect(find.text('Start dictation'), findsOneWidget);
  });

  testWidgets('microphone denied is explained', (tester) async {
    startAnswer = 'mic_denied';
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    expect(find.textContaining('not allowed'), findsOneWidget);
  });

  testWidgets('a busy microphone is explained', (tester) async {
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    await _native(tester, 'error', 'mic_busy');
    expect(find.textContaining('another app'), findsOneWidget);
    expect(find.text('Start dictation'), findsOneWidget);
  });

  testWidgets('a silenced microphone is explained', (tester) async {
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    await _native(tester, 'error', 'mic_silenced');
    expect(find.textContaining('privacy switch'), findsOneWidget);
    expect(find.text('Start dictation'), findsOneWidget);
  });

  testWidgets('an error event ends the session', (tester) async {
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    await _native(tester, 'error', 'recognition_failed');
    expect(find.text('Speech recognition failed.'), findsOneWidget);
    expect(find.text('Start dictation'), findsOneWidget);
  });

  testWidgets('empty final text says nothing was recognized', (tester) async {
    stopAnswer = '';
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    await tester.tap(find.text('Stop'));
    await tester.pumpAndSettle();
    expect(find.text('Nothing was recognized. Try again.'), findsOneWidget);
  });

  testWidgets('closing the screen during recording cancels', (tester) async {
    await pumpTrial(tester);
    await tester.tap(find.text('Start dictation'));
    await tester.pumpAndSettle();
    await tester.pumpWidget(const MaterialApp(home: Scaffold()));
    await tester.pumpAndSettle();
    expect(calls, ['start', 'cancel']);
  });
}
