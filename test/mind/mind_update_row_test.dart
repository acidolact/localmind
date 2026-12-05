import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:localmind/mind/update/mind_update_notifier.dart';
import 'package:localmind/mind/update/mind_update_row.dart';

class _Fake extends MindUpdateNotifier {
  final calls = <String>[];

  @override
  MindUpdateState build() => const MindUpdateState();

  @override
  Future<void> checkNow() async {
    calls.add('checkNow');
    state = const MindUpdateState(status: MindUpdateStatus.upToDate);
  }
}

void main() {
  testWidgets('row: tap starts the check and opens the dialog', (tester) async {
    final fake = _Fake();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [mindUpdateProvider.overrideWith(() => fake)],
        child: const MaterialApp(
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          locale: Locale('en'),
          home: Scaffold(body: MindUpdateRow()),
        ),
      ),
    );
    expect(find.text('Check for updates'), findsOneWidget);
    await tester.tap(find.text('Check for updates'));
    await tester.pump();
    await tester.pump(const Duration(milliseconds: 400));
    expect(fake.calls, ['checkNow']);
    expect(find.text('You have the latest version.'), findsOneWidget);
    expect(find.text('Close'), findsOneWidget);
  });
}
