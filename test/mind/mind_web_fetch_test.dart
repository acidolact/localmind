import 'dart:io';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/tools/web/mind_public_address.dart';
import 'package:localmind/features/chat/data/tools/web/web_page_fetcher.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';

/// Redirects some addresses, answers every other one with a page, and
/// records every request.
class _Site implements HttpClientAdapter {
  _Site(this.redirects);

  /// Address to the address it redirects to.
  final Map<String, String> redirects;
  final requests = <Uri>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options.uri);
    final target = redirects[options.uri.toString()];
    if (target != null) {
      return ResponseBody.fromString(
        '',
        302,
        headers: {
          'location': [target],
        },
      );
    }
    return ResponseBody.fromString(
      '<html><head><title>Page</title></head><body><p>Hello</p></body></html>',
      200,
      headers: {
        Headers.contentTypeHeader: ['text/html'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

Future<List<InternetAddress>> _dns(String host) async => switch (host) {
  'evil.test' => [InternetAddress('192.168.1.5')],
  'mixed.test' => [
    InternetAddress('93.184.216.34'),
    InternetAddress('10.0.0.5'),
  ],
  _ => [InternetAddress('93.184.216.34')],
};

WebPageFetcher _fetcher(_Site site, {MindHostLookup lookup = _dns}) =>
    WebPageFetcher(dio: Dio()..httpClientAdapter = site, hostLookup: lookup);

void main() {
  group('page reading is limited to the public internet', () {
    test('reads a public page', () async {
      final site = _Site({});
      final page = await _fetcher(site).fetch('https://good.test/a');
      expect(page.text, contains('Hello'));
      expect(site.requests, hasLength(1));
    });

    for (final url in [
      'http://localhost:1234/v1/models',
      'http://printer.local/',
      'http://nas.lan/',
      'http://svc.internal/',
      'http://router/',
      'http://0.0.0.0/',
      'http://10.0.0.5/',
      'http://100.64.0.1/',
      'http://127.0.0.1/',
      'http://169.254.169.254/latest',
      'http://172.16.0.1/',
      'http://192.168.0.1/',
      'http://224.0.0.1/',
      'http://198.18.0.1/',
      'http://192.0.0.8/',
      'http://192.0.2.1/',
      'http://198.51.100.7/',
      'http://203.0.113.9/',
      'http://[::]/',
      'http://[::1]/',
      'http://[fc00::1]/',
      'http://[fe80::1]/',
      'http://[::ffff:192.168.0.1]/',
      'http://[2001:db8::1]/',
      'http://user:password@good.test/',
      'file:///etc/passwd',
    ]) {
      test('does not open $url', () async {
        final site = _Site({});
        await expectLater(
          _fetcher(site).fetch(url),
          throwsA(isA<WebSearchException>()),
        );
        expect(site.requests, isEmpty);
      });
    }

    for (final (name, lookup) in <(String, MindHostLookup)>[
      ('one private address', _dns),
      ('nothing', (host) async => <InternetAddress>[]),
      (
        'an error',
        (host) async => throw const SocketException('no such host'),
      ),
      ('a thrown Error', (host) async => throw StateError('no resolver')),
    ]) {
      test('does not open a name that resolves to $name', () async {
        final site = _Site({});
        final url = name == 'one private address'
            ? 'https://mixed.test/a'
            : 'https://good.test/a';
        await expectLater(
          _fetcher(site, lookup: lookup).fetch(url),
          throwsA(isA<WebSearchException>()),
        );
        expect(site.requests, isEmpty);
      });
    }
  });

  group('redirects', () {
    test('follows a redirect to another public page', () async {
      final site = _Site({'https://good.test/a': 'https://other.test/b'});
      final page = await _fetcher(site).fetch('https://good.test/a');
      expect(page.url, 'https://other.test/b');
      expect(site.requests.map((uri) => uri.toString()), [
        'https://good.test/a',
        'https://other.test/b',
      ]);
    });

    test('follows a relative redirect', () async {
      final site = _Site({'https://good.test/a': '/b'});
      final page = await _fetcher(site).fetch('https://good.test/a');
      expect(page.url, 'https://good.test/b');
    });

    for (final target in [
      'http://192.168.0.1/',
      'http://localhost/',
      'http://[::1]/',
      'https://evil.test/x',
      'file:///etc/passwd',
    ]) {
      test('does not follow a redirect to $target', () async {
        final site = _Site({'https://good.test/a': target});
        await expectLater(
          _fetcher(site).fetch('https://good.test/a'),
          throwsA(isA<WebSearchException>()),
        );
        expect(site.requests, hasLength(1));
      });
    }

    Map<String, String> chain(int length) => {
      for (var i = 0; i < length; i++)
        'https://good.test/r$i': 'https://good.test/r${i + 1}',
    };

    test('follows five redirects', () async {
      final site = _Site(chain(5));
      final page = await _fetcher(site).fetch('https://good.test/r0');
      expect(page.url, 'https://good.test/r5');
      expect(site.requests, hasLength(6));
    });

    test('gives up after the sixth redirect', () async {
      final site = _Site(chain(6));
      await expectLater(
        _fetcher(site).fetch('https://good.test/r0'),
        throwsA(isA<WebSearchException>()),
      );
      expect(site.requests, hasLength(6));
    });
  });

  group('reserved ranges', () {
    for (final url in [
      'http://198.18.0.1/',
      'http://198.19.255.255/',
      'http://192.0.0.8/',
      'http://192.0.2.1/',
      'http://198.51.100.7/',
      'http://203.0.113.9/',
      'http://[2001:db8::1]/',
      'http://[::ffff:198.18.0.1]/',
    ]) {
      test('$url is not public', () async {
        expect(await mindIsPublicWebUri(Uri.parse(url)), isFalse);
      });
    }

    for (final url in [
      'http://198.20.0.1/',
      'http://192.0.1.1/',
      'http://203.0.114.1/',
      'http://[2001:4860:4860::8888]/',
    ]) {
      test('$url is public', () async {
        expect(await mindIsPublicWebUri(Uri.parse(url)), isTrue);
      });
    }

    test('an Error from the lookup means not public', () async {
      expect(
        await mindIsPublicWebUri(
          Uri.parse('https://x.example.com/'),
          lookup: (host) async => throw StateError('no resolver'),
        ),
        isFalse,
      );
    });
  });
}
