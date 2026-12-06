import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/tts/utils/tts_text_processor.dart';

String speech(String text) =>
    TtsTextProcessor.process(text, stripMarkdown: true);

void main() {
  test('plain text is unchanged', () {
    expect(speech('Привет, как дела?'), 'Привет, как дела?');
  });

  test('fenced code is not read', () {
    expect(
      speech('Вот код:\n```dart\nvar a = 1;\n```\nГотово'),
      'Вот код:\n\nГотово',
    );
  });

  test('unfinished fenced code is not read', () {
    expect(speech('Текст\n```dart\nvar a'), 'Текст');
  });

  test('table is read row by row without separators', () {
    expect(
      speech('| Имя | Возраст |\n|---|:---:|\n| Аня | 5 |\n| Борис | 7 |'),
      'Имя, Возраст.\nАня, 5.\nБорис, 7.',
    );
  });

  test('links keep text, addresses are dropped', () {
    expect(
      speech('Смотри [сайт](https://a.com/x) и ![рис](p.png).'),
      'Смотри сайт и рис.',
    );
    expect(speech('Адрес <https://b.com> тут'), 'Адрес тут');
    expect(speech('Ссылка http://c.com/q здесь'), 'Ссылка здесь');
  });

  test('block markers are removed', () {
    expect(
      speech(
        '# Заголовок\n\n- [x] Готово\n- [ ] Нет\n1. Первый\n> цитата\n'
        '~~старое~~ **жирное** *курсив*',
      ),
      'Заголовок\n\nГотово\nНет\nПервый\nцитата\nстарое жирное курсив',
    );
  });

  test('horizontal rule is silent', () {
    expect(speech('До\n\n---\n\nПосле'), 'До\n\nПосле');
  });

  test('escaped marks are read as text without the mark', () {
    expect(speech(r'Цена \*100\*'), 'Цена 100');
  });
}
