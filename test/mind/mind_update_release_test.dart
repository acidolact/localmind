import 'dart:convert';

import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/mind/update/mind_update_release.dart';

const _hex =
    '0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef';

Map<String, Object?> _asset(
  int build, {
  String? name,
  String state = 'uploaded',
  Object? size = 1000,
  String? url,
  Object? digest,
}) {
  return {
    'name': name ?? 'Mind-$build.apk',
    'state': state,
    'size': size,
    'browser_download_url':
        url ?? '${mindUpdateDownloadPrefix}build-$build/Mind-$build.apk',
    'digest': ?digest,
  };
}

Map<String, Object?> _release(
  int build, {
  String? tag,
  bool draft = false,
  bool prerelease = false,
  String? title,
  String? body = 'Notes',
  List<Object?>? assets,
}) {
  return {
    'tag_name': tag ?? 'build-$build',
    'name': title ?? 'Mind 1.12.0 ($build)',
    'body': body,
    'draft': draft,
    'prerelease': prerelease,
    'assets': assets ?? [_asset(build)],
  };
}

String _json(Object? value) => jsonEncode(value);

void main() {
  group('parse', () {
    test('empty body, invalid JSON and non-list give no releases', () {
      expect(mindUpdateParseReleases(''), isEmpty);
      expect(mindUpdateParseReleases('not json'), isEmpty);
      expect(mindUpdateParseReleases('{"a":1}'), isEmpty);
      expect(mindUpdateParseReleases('[]'), isEmpty);
    });

    test('a good release is read', () {
      final list = mindUpdateParseReleases(
        _json([
          _release(1123, title: ' Mind 1.12.0 (1123) '),
        ]),
      );
      expect(list, hasLength(1));
      final r = list.single;
      expect(r.build, 1123);
      expect(r.tag, 'build-1123');
      expect(r.name, 'Mind 1.12.0 (1123)');
      expect(r.notes, 'Notes');
      expect(r.size, 1000);
      expect(r.url, '${mindUpdateDownloadPrefix}build-1123/Mind-1123.apk');
      expect(r.sha256, isNull);
    });

    test('empty title falls back to the tag, null body to empty notes', () {
      final r = mindUpdateParseRelease(_release(1123, title: ' ', body: null))!;
      expect(r.name, 'build-1123');
      expect(r.notes, '');
    });

    test('a pre-release is accepted', () {
      expect(mindUpdateParseRelease(_release(1200, prerelease: true)), isNotNull);
    });

    test('draft is ignored', () {
      expect(mindUpdateParseRelease(_release(1200, draft: true)), isNull);
    });

    test('foreign tags are ignored', () {
      expect(mindUpdateParseRelease(_release(1, tag: 'test-49ea3e0')), isNull);
      expect(mindUpdateParseRelease(_release(1, tag: 'build-12a')), isNull);
      expect(mindUpdateParseRelease(_release(1, tag: 'build-')), isNull);
      expect(mindUpdateParseRelease(_release(1, tag: 'v1123')), isNull);
      expect(mindUpdateParseRelease(_release(1, tag: 'build-1123\n')), isNull);
    });

    test('an element that is not an object is ignored', () {
      expect(mindUpdateParseRelease(null), isNull);
      expect(mindUpdateParseRelease('x'), isNull);
      expect(mindUpdateParseRelease(5), isNull);
      expect(mindUpdateParseReleases(_json([1, 'a', null])), isEmpty);
    });

    test('no assets or no matching APK', () {
      expect(mindUpdateParseRelease(_release(1100, assets: [])), isNull);
      expect(
        mindUpdateParseRelease(_release(1100, assets: [_asset(1100, name: 'Mind-1101.apk')])),
        isNull,
      );
      expect(
        mindUpdateParseRelease(_release(1100, assets: [_asset(1100, name: 'app.apk')])),
        isNull,
      );
      final noAssets = _release(1100)..remove('assets');
      expect(mindUpdateParseRelease(noAssets), isNull);
    });

    test('asset that is not uploaded, empty or with a wrong address is skipped', () {
      expect(
        mindUpdateParseRelease(_release(1100, assets: [_asset(1100, state: 'open')])),
        isNull,
      );
      expect(mindUpdateParseRelease(_release(1100, assets: [_asset(1100, size: 0)])), isNull);
      expect(
        mindUpdateParseRelease(_release(1100, assets: [_asset(1100, size: '5')])),
        isNull,
      );
      expect(
        mindUpdateParseRelease(
          _release(1100, assets: [_asset(1100, url: 'https://evil.example/Mind-1100.apk')]),
        ),
        isNull,
      );
      expect(
        mindUpdateParseRelease(
          _release(1100, assets: [
            _asset(1100, url: 'http://github.com/acidolact/localmind/releases/download/x'),
          ]),
        ),
        isNull,
      );
    });

    test('the second asset is used when the first is unusable', () {
      final r = mindUpdateParseRelease(
        _release(1100, assets: ['x', _asset(1100, state: 'open'), _asset(1100, size: 7)]),
      )!;
      expect(r.size, 7);
    });

    test('digest is read when valid, ignored otherwise', () {
      final good = mindUpdateParseRelease(
        _release(1100, assets: [_asset(1100, digest: 'sha256:${_hex.toUpperCase()}')]),
      )!;
      expect(good.sha256, _hex);
      for (final bad in ['sha1:abc', 'sha256:abc', _hex, 'sha256:${_hex}0', 5]) {
        final r = mindUpdateParseRelease(_release(1100, assets: [_asset(1100, digest: bad)]))!;
        expect(r.sha256, isNull, reason: '$bad');
      }
      expect(mindUpdateDigestHex(null), isNull);
    });
  });

  group('choice', () {
    test('largest build wins whatever the order', () {
      final a = _release(1105);
      final b = _release(1130);
      final c = _release(1120);
      for (final order in [
        [a, b, c],
        [c, b, a],
        [b, a, c],
      ]) {
        final r = mindUpdateNewest(mindUpdateParseReleases(_json(order)));
        expect(r!.build, 1130);
      }
    });

    test('numbers are compared as numbers, not as text', () {
      final r = mindUpdateNewest(
        mindUpdateParseReleases(_json([_release(1999), _release(10000)])),
      );
      expect(r!.build, 10000);
    });

    test('empty list has no newest', () {
      expect(mindUpdateNewest(const []), isNull);
    });

    test('unusable releases do not win', () {
      final body = _json([
        _release(1500, draft: true),
        _release(1400, tag: 'test-1400'),
        _release(1300, assets: []),
        _release(1200),
      ]);
      expect(mindUpdateFind(body, '1100')!.build, 1200);
    });
  });

  group('compare with the installed build', () {
    final body = _json([_release(1123), _release(1110)]);

    test('newer is offered', () {
      expect(mindUpdateFind(body, '1122')!.build, 1123);
      expect(mindUpdateFind(body, '100')!.build, 1123);
      expect(mindUpdateFind(body, ' 1122 ')!.build, 1123);
    });

    test('equal and older give nothing', () {
      expect(mindUpdateFind(body, '1123'), isNull);
      expect(mindUpdateFind(body, '1124'), isNull);
    });

    test('a non-numeric installed build gives nothing', () {
      for (final text in ['', 'abc', '12a', '-5', '+5', '1.5']) {
        expect(mindUpdateFind(body, text), isNull, reason: text);
      }
      expect(mindUpdateInstalledBuild('1123'), 1123);
      expect(mindUpdateInstalledBuild('x'), isNull);
    });

    test('empty answer gives nothing', () {
      expect(mindUpdateFind('', '100'), isNull);
      expect(mindUpdateFind('[]', '100'), isNull);
    });
  });

  group('notes', () {
    test('short text is trimmed, long text is cut to 2000 characters', () {
      expect(mindUpdateNotes('  hi \n'), 'hi');
      expect(mindUpdateNotes(''), '');
      expect(mindUpdateNotes('a' * 2000), 'a' * 2000);
      expect(mindUpdateNotes('a' * 2500), 'a' * 2000);
    });

    test('a surrogate pair is not split', () {
      final text = '😀' * 2100;
      final cut = mindUpdateNotes(text);
      expect(cut.runes.length, 2000);
      expect(cut, '😀' * 2000);
    });
  });

  group('due', () {
    final now = DateTime.utc(2026, 12, 5, 12);
    final hour = const Duration(hours: 1).inMilliseconds;

    test('never checked is due', () {
      expect(mindUpdateDue(now: now), isTrue);
    });

    test('less than 24 hours is not due', () {
      final last = now.millisecondsSinceEpoch - 24 * hour + 1;
      expect(mindUpdateDue(now: now, lastCheckMs: last), isFalse);
    });

    test('exactly 24 hours and more is due', () {
      final last = now.millisecondsSinceEpoch - 24 * hour;
      expect(mindUpdateDue(now: now, lastCheckMs: last), isTrue);
      expect(mindUpdateDue(now: now, lastCheckMs: last - hour), isTrue);
    });

    test('a last check in the future is due', () {
      expect(mindUpdateDue(now: now, lastCheckMs: now.millisecondsSinceEpoch + hour), isTrue);
    });
  });

  group('file check', () {
    MindUpdateRelease release({String? digest}) => mindUpdateParseRelease(
          _release(1100, assets: [_asset(1100, size: 500, digest: digest)]),
        )!;

    test('size must be equal', () {
      expect(mindUpdateFileOk(release(), actualSize: 500), isTrue);
      expect(mindUpdateFileOk(release(), actualSize: 499), isFalse);
      expect(mindUpdateFileOk(release(), actualSize: 501), isFalse);
    });

    test('without digest the hash is not needed', () {
      expect(mindUpdateFileOk(release(), actualSize: 500, actualSha256: 'zzz'), isTrue);
    });

    test('with digest the hash must match (case does not matter)', () {
      final r = release(digest: 'sha256:$_hex');
      expect(mindUpdateFileOk(r, actualSize: 500, actualSha256: _hex), isTrue);
      expect(mindUpdateFileOk(r, actualSize: 500, actualSha256: _hex.toUpperCase()), isTrue);
      expect(mindUpdateFileOk(r, actualSize: 500, actualSha256: '1' * 64), isFalse);
      expect(mindUpdateFileOk(r, actualSize: 500), isFalse);
      expect(mindUpdateFileOk(r, actualSize: 499, actualSha256: _hex), isFalse);
    });
  });
}
