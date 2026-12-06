import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/highlighter_provider.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/features/chat/views/components/chat_bubble/markdown/themed_gpt_markdown.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'markdown_audit_sample.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();
  late HighlighterThemes themes;

  // Load assets outside the widget test's fake-async zone (see
  // markdown_code_block_test.dart).
  setUpAll(() async {
    await initializeHighlighter();
    themes = await HighlighterThemes.load();
  });

  Future<String> pumpAndRead(
    WidgetTester tester,
    String content, {
    bool streaming = false,
  }) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sharedPreferencesProvider.overrideWithValue(prefs),
          highlighterThemesProvider.overrideWith((ref) async => themes),
        ],
        child: MaterialApp(
          locale: const Locale('en'),
          localizationsDelegates: AppLocalizations.localizationsDelegates,
          supportedLocales: AppLocalizations.supportedLocales,
          home: Scaffold(
            body: SingleChildScrollView(
              child: ThemedGptMarkdown(
                content: content,
                isDark: false,
                style: const TextStyle(fontSize: 15),
                streaming: streaming,
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump();
    return tester
        .widgetList<RichText>(find.byType(RichText))
        .map((r) => r.text.toPlainText())
        .join('\n');
  }

  testWidgets('audit sample renders without errors and without raw markers', (
    tester,
  ) async {
    final text = await pumpAndRead(tester, markdownAuditSample);

    expect(tester.takeException(), isNull);
    expect(text, contains('Heading 6'));
    expect(text, isNot(contains('# Heading')));
    expect(text, isNot(contains('**')));
    expect(text, isNot(contains('~~')));
    expect(text, isNot(contains('_italic too_')));
    expect(text, isNot(contains('__bold too__')));
    expect(text, isNot(contains('[ ] todo')));
    expect(text, isNot(contains(r'\*')));
    expect(text, contains('∗not italic∗'));
    expect(text, contains('https://example.com/auto'));
    expect(text, isNot(contains('[https://')));
    expect(text, contains('Last line.'));
  });

  testWidgets('streaming hides an unclosed bold marker', (tester) async {
    final text = await pumpAndRead(tester, 'Start **bold', streaming: true);

    expect(tester.takeException(), isNull);
    expect(text, contains('bold'));
    expect(text, isNot(contains('**')));
  });

  testWidgets('streaming hides a lone table header row', (tester) async {
    final text = await pumpAndRead(
      tester,
      'Intro\n\n| a | b |',
      streaming: true,
    );

    expect(tester.takeException(), isNull);
    expect(text, contains('Intro'));
    expect(text, isNot(contains('|')));
  });
}
