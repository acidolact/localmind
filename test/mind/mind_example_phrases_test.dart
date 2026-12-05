import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:localmind/mind/mind_example_phrases.dart';

Widget _app(Locale locale) {
  return MaterialApp(
    locale: locale,
    localizationsDelegates: AppLocalizations.localizationsDelegates,
    supportedLocales: AppLocalizations.supportedLocales,
    home: const Scaffold(body: MindExamplePhrases()),
  );
}

void main() {
  testWidgets('shows the title and three phrases in English', (tester) async {
    await tester.pumpWidget(_app(const Locale('en')));
    await tester.pumpAndSettle();
    final l10n = lookupAppLocalizations(const Locale('en'));
    expect(find.text(l10n.mind_example_phrases_title), findsOneWidget);
    expect(find.text('“${l10n.mind_example_phrase_1}”'), findsOneWidget);
    expect(find.text('“${l10n.mind_example_phrase_2}”'), findsOneWidget);
    expect(find.text('“${l10n.mind_example_phrase_3}”'), findsOneWidget);
    expect(find.text('Try saying'), findsOneWidget);
  });

  testWidgets('shows the Russian texts', (tester) async {
    await tester.pumpWidget(_app(const Locale('ru')));
    await tester.pumpAndSettle();
    expect(find.text('Можно сказать'), findsOneWidget);
  });
}
