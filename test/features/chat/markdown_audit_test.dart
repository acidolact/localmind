import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/views/components/chat_bubble/markdown/themed_gpt_markdown.dart';

import 'markdown_audit_sample.dart';

void main() {
  Future<String> pumpAndRead(
    WidgetTester tester,
    String content, {
    bool streaming = false,
  }) async {
    await tester.pumpWidget(
      MaterialApp(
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
