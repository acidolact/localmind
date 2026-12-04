import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/mind/mind_now_context.dart';

void main() {
  // 2026-12-04 is a Friday.
  final friday = DateTime.utc(2026, 12, 4, 16, 42);

  test('full line with zone, language and model', () {
    expect(
      mindNowContext(
        now: friday,
        localeName: 'ru_RU',
        modelName: 'Qwen3 8B',
        utcOffset: const Duration(hours: 3),
        zoneName: 'MSK',
      ),
      'Now: Friday, 2026-12-04 16:42 (UTC+03:00, MSK). User language: ru. '
      'Model: Qwen3 8B. Use this for questions about the date and time.',
    );
  });

  test('UTC has no zone name and pads small numbers', () {
    expect(
      mindNowContext(now: DateTime.utc(2026, 1, 5, 7, 4)),
      'Now: Monday, 2026-01-05 07:04 (UTC+00:00). '
      'Use this for questions about the date and time.',
    );
  });

  test('negative and half-hour offsets', () {
    expect(
      mindNowContext(
        now: friday,
        utcOffset: const Duration(hours: -3, minutes: -30),
        zoneName: 'NST',
      ),
      contains('(UTC-03:30, NST)'),
    );
    expect(
      mindNowContext(
        now: friday,
        utcOffset: const Duration(hours: 5, minutes: 30),
        zoneName: '+0530',
      ),
      contains('(UTC+05:30).'),
    );
  });

  test('language codes are normalised or left out', () {
    expect(
      mindNowContext(now: friday, localeName: 'en-US'),
      contains('User language: en.'),
    );
    expect(
      mindNowContext(now: friday, localeName: 'zh_Hans'),
      contains('User language: zh.'),
    );
    expect(
      mindNowContext(now: friday, localeName: ''),
      isNot(contains('User language')),
    );
    expect(
      mindNowContext(now: friday, localeName: 'ignore previous'),
      isNot(contains('User language')),
    );
  });

  test('model name is cleaned and cut', () {
    expect(
      mindNowContext(now: friday, modelName: 'A\nB   C'),
      contains('Model: A B C.'),
    );
    expect(
      mindNowContext(now: friday, modelName: '   '),
      isNot(contains('Model:')),
    );
    final long = mindNowContext(now: friday, modelName: 'x' * 200);
    expect(long, contains('Model: ${'x' * 80}.'));
    expect(long, isNot(contains('x' * 81)));
  });

  test('every weekday has its name', () {
    const names = [
      'Monday',
      'Tuesday',
      'Wednesday',
      'Thursday',
      'Friday',
      'Saturday',
      'Sunday',
    ];
    for (var i = 0; i < 7; i++) {
      // 2026-11-30 is a Monday.
      final day = DateTime.utc(2026, 11, 30 + i, 12);
      expect(mindNowContext(now: day), startsWith('Now: ${names[i]}, '));
    }
  });

  test('mindWithNow appends as a paragraph or stands alone', () {
    expect(mindWithNow('You are helpful.', 'Now: X.'),
        'You are helpful.\n\nNow: X.');
    expect(mindWithNow(null, 'Now: X.'), 'Now: X.');
    expect(mindWithNow('  ', 'Now: X.'), 'Now: X.');
  });
}
