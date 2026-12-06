import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/utils/mind_markdown_extras.dart';

void main() {
  group('normalizeMarkdownExtras', () {
    test('underscore italic and bold become star forms', () {
      expect(normalizeMarkdownExtras('a _it_ b'), 'a *it* b');
      expect(normalizeMarkdownExtras('__b__ x'), '**b** x');
      expect(normalizeMarkdownExtras('Привет _мир_ ок'), 'Привет *мир* ок');
    });

    test('snake_case and code are left alone', () {
      expect(normalizeMarkdownExtras('snake_case_name'), 'snake_case_name');
      expect(normalizeMarkdownExtras('`_x_` and _y_'), '`_x_` and *y*');
      const fenced = '```\n_x_ https://a.com\n```';
      expect(normalizeMarkdownExtras(fenced), fenced);
    });

    test('LaTeX and existing links are left alone', () {
      const math = r'\(a _b_ c\)';
      expect(normalizeMarkdownExtras(math), math);
      const link = '[t](https://a.com/_x_)';
      expect(normalizeMarkdownExtras(link), link);
    });

    test('bare and angle URLs become links', () {
      expect(
        normalizeMarkdownExtras('see https://a.com/x.'),
        'see [https://a.com/x](https://a.com/x).',
      );
      expect(
        normalizeMarkdownExtras('<https://a.com>'),
        '[https://a.com](https://a.com)',
      );
    });

    test('escaped markers lose the backslash', () {
      expect(normalizeMarkdownExtras(r'\*a\*'), '∗a∗');
      expect(normalizeMarkdownExtras(r'a\_b'), 'a_b');
    });

    test('horizontal rules are normalized', () {
      expect(normalizeMarkdownExtras('***'), '---');
      expect(normalizeMarkdownExtras('___'), '---');
      expect(normalizeMarkdownExtras('- - -'), '---');
      expect(normalizeMarkdownExtras('a\n\n***\n\nb'), 'a\n\n---\n\nb');
    });

    test('task list items become checkbox rows', () {
      expect(normalizeMarkdownExtras('- [ ] a\n- [X] b'), '[ ] a\n[x] b');
      expect(normalizeMarkdownExtras('  - [x] c'), '  [x] c');
    });

    test('plus bullets become dash bullets', () {
      expect(normalizeMarkdownExtras('+ a'), '- a');
    });

    test('streaming closes unfinished constructs', () {
      String s(String v) => normalizeMarkdownExtras(v, streaming: true);
      expect(s('**bold'), '**bold**');
      expect(s('~~a'), '~~a~~');
      expect(s('a `b'), 'a `b`');
      expect(s('x **'), 'x ');
      expect(s('**a** b'), '**a** b');
      expect(s('```\n**a'), '```\n**a');
    });

    test('streaming hides a lone table header row', () {
      expect(
        normalizeMarkdownExtras('| a | b |', streaming: true),
        '',
      );
      expect(
        normalizeMarkdownExtras('para\n\n| a | b |', streaming: true),
        'para\n\n',
      );
    });

    test('non-streaming text is not closed', () {
      expect(normalizeMarkdownExtras('**bold'), '**bold');
    });
  });
}
