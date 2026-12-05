import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:localmind/mind/update/mind_update_dialogs.dart';
import 'package:localmind/mind/update/mind_update_host.dart';
import 'package:localmind/mind/update/mind_update_notifier.dart';
import 'package:localmind/mind/update/mind_update_release.dart';
import 'package:localmind/mind/update/mind_update_service.dart';

const _release = MindUpdateRelease(
  build: 1002,
  tag: 'build-1002',
  name: 'Mind 1.12.0 (1002)',
  notes: 'Fixed things',
  size: 10485760,
  url: '${mindUpdateDownloadPrefix}build-1002/Mind-1002.apk',
);

const _available = MindUpdateState(
  status: MindUpdateStatus.available,
  release: _release,
);

class _Fake extends MindUpdateNotifier {
  _Fake(this.initial);

  final MindUpdateState initial;
  final calls = <String>[];

  @override
  MindUpdateState build() => initial;

  @override
  Future<void> download() async {
    calls.add('download');
  }

  @override
  void cancel() {
    calls.add('cancel');
  }

  @override
  void dismiss() {
    calls.add('dismiss');
  }

  @override
  Future<void> checkOnStart() async {
    calls.add('checkOnStart');
    state = _available;
  }
}

Widget _app(_Fake fake, Widget home) {
  return ProviderScope(
    overrides: [mindUpdateProvider.overrideWith(() => fake)],
    child: MaterialApp(
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
      locale: const Locale('en'),
      home: home,
    ),
  );
}

Widget _opener() {
  return Scaffold(
    body: Builder(
      builder: (context) => TextButton(
        onPressed: () => showMindUpdateDialog(context),
        child: const Text('OPEN'),
      ),
    ),
  );
}

Future<void> _open(WidgetTester tester, _Fake fake) async {
  await tester.pumpWidget(_app(fake, _opener()));
  await tester.tap(find.text('OPEN'));
  await tester.pump();
  await tester.pump(const Duration(milliseconds: 400));
}

void main() {
  test('mindUpdateMb rounds to one decimal', () {
    expect(mindUpdateMb(10485760), '10.0');
    expect(mindUpdateMb(5767168), '5.5');
  });

  testWidgets('available: title, size, notes, Update and Later', (
    tester,
  ) async {
    final fake = _Fake(_available);
    await _open(tester, fake);
    expect(find.text('Version Mind 1.12.0 (1002) is available'), findsOneWidget);
    expect(find.text('Download size: 10.0 MB'), findsOneWidget);
    expect(find.text('Fixed things'), findsOneWidget);
    await tester.tap(find.text('Update'));
    await tester.pump();
    expect(fake.calls, ['download']);
    await tester.tap(find.text('Later'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    expect(fake.calls, ['download', 'dismiss']);
    expect(find.text('Later'), findsNothing);
  });

  testWidgets('downloading: progress and Cancel', (tester) async {
    final fake = _Fake(
      const MindUpdateState(
        status: MindUpdateStatus.downloading,
        release: _release,
        received: 5242880,
      ),
    );
    await _open(tester, fake);
    expect(find.text('Downloading…'), findsOneWidget);
    expect(find.text('5.0 of 10.0 MB'), findsOneWidget);
    expect(find.byType(LinearProgressIndicator), findsOneWidget);
    await tester.tap(find.text('Cancel'));
    await tester.pump();
    expect(fake.calls, ['cancel']);
  });

  testWidgets('error with a release: text and Try again', (tester) async {
    final fake = _Fake(
      const MindUpdateState(
        status: MindUpdateStatus.error,
        release: _release,
        error: MindUpdateError.badFile,
      ),
    );
    await _open(tester, fake);
    expect(
      find.text('The downloaded file is damaged. It was deleted.'),
      findsOneWidget,
    );
    await tester.tap(find.text('Try again'));
    await tester.pump();
    expect(fake.calls, ['download']);
  });

  testWidgets('upToDate: message and Close only', (tester) async {
    final fake = _Fake(const MindUpdateState(status: MindUpdateStatus.upToDate));
    await _open(tester, fake);
    expect(find.text('You have the latest version.'), findsOneWidget);
    expect(find.text('Update'), findsNothing);
    expect(find.text('Close'), findsOneWidget);
  });

  testWidgets('host: checks after the delay and opens the dialog', (
    tester,
  ) async {
    final fake = _Fake(const MindUpdateState());
    await tester.pumpWidget(
      _app(
        fake,
        const MindUpdateHost(
          delay: Duration(milliseconds: 10),
          child: Scaffold(body: Text('HOME')),
        ),
      ),
    );
    expect(find.text('Later'), findsNothing);
    await tester.pump(const Duration(milliseconds: 20));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    expect(fake.calls, ['checkOnStart']);
    expect(find.text('Later'), findsOneWidget);
    expect(find.text('HOME'), findsOneWidget);
  });
}
