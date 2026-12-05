import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';

void main() {
  test('smart replies are off by default in the constructor', () {
    expect(AppSettings().smartReplyEnabled, isFalse);
  });

  test('smart replies are off when the saved map has no value', () {
    final restored = AppSettings.fromMap(const <String, dynamic>{});

    expect(restored.smartReplyEnabled, isFalse);
  });

  test('old saved smartReplyEnabled=true is ignored (Mind)', () {
    final restored = AppSettings.fromMap(const <String, dynamic>{
      'smartReplyEnabled': true,
    });

    expect(restored.smartReplyEnabled, isFalse);
  });

  test('new key smartReplyEnabledMind is written (Mind)', () {
    final saved = AppSettings(smartReplyEnabled: true).toMap();

    expect(saved['smartReplyEnabledMind'], isTrue);
  });

  test('an explicitly saved true value is kept', () {
    final restored = AppSettings.fromMap(
      AppSettings(smartReplyEnabled: true).toMap(),
    );

    expect(restored.smartReplyEnabled, isTrue);
  });

  test('an explicitly saved false value is kept', () {
    final restored = AppSettings.fromMap(
      AppSettings(smartReplyEnabled: false).toMap(),
    );

    expect(restored.smartReplyEnabled, isFalse);
  });
}
