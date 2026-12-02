import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/tools/web/mind_public_address.dart';
import 'package:localmind/features/chat/data/tools/web/web_page_fetcher.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_service.dart';

/// Answers by request path and records every request.
class _Adapter implements HttpClientAdapter {
  _Adapter(this.bodies, {this.status = 200});

  final Map<String, Object> bodies;
  final int status;
  final requests = <RequestOptions>[];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    return ResponseBody.fromString(
      jsonEncode(bodies[options.uri.path] ?? <String, Object>{}),
      status,
      headers: {
        Headers.contentTypeHeader: ['application/json'],
      },
    );
  }

  @override
  void close({bool force = false}) {}
}

class _Keys extends WebSearchKeyStore {
  _Keys(this.key);

  final String? key;

  @override
  Future<String?> read(WebSearchProviderKind kind) async => key;
}

class _OwnFetcher extends WebPageFetcher {
  final urls = <String>[];

  @override
  Future<WebPage> fetch(String rawUrl, {int maxChars = 6000}) async {
    urls.add(rawUrl);
    return WebPage(url: rawUrl, title: 'Own', text: 'Own text');
  }
}

Future<List<InternetAddress>> _publicDns(String host) async => [
  InternetAddress('93.184.216.34'),
];

WebSearchService _service(
  _Adapter adapter,
  _OwnFetcher fetcher, {
  WebSearchProviderKind kind = WebSearchProviderKind.exa,
  String? key = 'key-1',
  MindHostLookup lookup = _publicDns,
}) => WebSearchService(
  kind: kind,
  searxngUrl: '',
  keyStore: _Keys(key),
  dio: Dio()..httpClientAdapter = adapter,
  fetcher: fetcher,
  hostLookup: lookup,
);

Map<String, Object> _contents(String text) => {
  'results': [
    {'url': 'https://example.com/a', 'title': 'Exa title', 'text': text},
  ],
  'statuses': [
    {'id': 'https://example.com/a', 'status': 'success'},
  ],
};

void main() {
  group('page reading with Exa', () {
    test('reads the page through /contents', () async {
      final adapter = _Adapter({'/contents': _contents('  Exa text \n')});
      final own = _OwnFetcher();
      final page = await _service(
        adapter,
        own,
      ).fetch('https://example.com/a#token');
      expect(page.title, 'Exa title');
      expect(page.text, 'Exa text');
      expect(page.url, 'https://example.com/a');
      expect(page.truncated, isFalse);
      expect(own.urls, isEmpty);
      final request = adapter.requests.single;
      expect(request.method, 'POST');
      expect(request.uri.toString(), 'https://api.exa.ai/contents');
      expect(request.headers['x-api-key'], 'key-1');
      expect(request.followRedirects, isFalse);
      expect(request.data, {
        'urls': ['https://example.com/a'],
        'text': {'maxCharacters': 6000},
      });
    });

    test('shortens a long text', () async {
      final adapter = _Adapter({'/contents': _contents('abcdefghijKLM')});
      final page = await _service(
        adapter,
        _OwnFetcher(),
      ).fetch('https://example.com/a', maxChars: 10);
      expect(page.text, 'abcdefghij…');
      expect(page.truncated, isTrue);
    });

    for (final (name, body, status) in <(String, Object, int)>[
      (
        'CRAWL_NOT_FOUND',
        {
          'results': <Object>[],
          'statuses': [
            {
              'id': 'https://example.com/a',
              'status': 'error',
              'error': {'tag': 'CRAWL_NOT_FOUND', 'httpStatusCode': 404},
            },
          ],
        },
        200,
      ),
      ('an empty text', _contents('   '), 200),
      ('no results', {'results': <Object>[]}, 200),
      ('an unexpected body', <Object>[], 200),
      ('HTTP 402', <String, Object>{}, 402),
      ('a redirect', _contents('Moved'), 302),
    ]) {
      test('reads the page itself after $name', () async {
        final adapter = _Adapter({'/contents': body}, status: status);
        final own = _OwnFetcher();
        final page = await _service(
          adapter,
          own,
        ).fetch('https://example.com/a');
        expect(page.text, 'Own text');
        expect(own.urls, ['https://example.com/a']);
        expect(adapter.requests, hasLength(1));
      });
    }

    for (final key in <String?>[null, 'bad\nkey']) {
      test('reads the page itself with the key ${jsonEncode(key)}', () async {
        final adapter = _Adapter({'/contents': _contents('Exa text')});
        final own = _OwnFetcher();
        final page = await _service(
          adapter,
          own,
          key: key,
        ).fetch('https://example.com/a');
        expect(page.text, 'Own text');
        expect(adapter.requests, isEmpty);
      });
    }

    test('a page with parameters is read directly, not through Exa', () async {
      final adapter = _Adapter({'/contents': _contents('Exa text')});
      final own = _OwnFetcher();
      final page = await _service(
        adapter,
        own,
      ).fetch('https://example.com/a?token=1');
      expect(page.text, 'Own text');
      expect(own.urls, ['https://example.com/a?token=1']);
      expect(adapter.requests, isEmpty);
    });

    test('other providers never call Exa', () async {
      final adapter = _Adapter({'/contents': _contents('Exa text')});
      final own = _OwnFetcher();
      await _service(
        adapter,
        own,
        kind: WebSearchProviderKind.brave,
      ).fetch('https://example.com/a');
      expect(own.urls, ['https://example.com/a']);
      expect(adapter.requests, isEmpty);
    });

    for (final url in [
      'http://localhost:1234/v1/models',
      'http://localhost./',
      'http://app.localhost/',
      'http://printer.local/',
      'http://nas.lan/',
      'http://svc.internal/',
      'http://box.home.arpa/',
      'http://router/',
      'http://0.0.0.0/',
      'http://10.0.0.5/',
      'http://100.64.0.1/',
      'http://127.0.0.1/',
      'http://169.254.169.254/latest',
      'http://172.16.0.1/',
      'http://172.31.255.255/',
      'http://192.168.0.1/',
      'http://192.168.0.1./',
      'http://224.0.0.1/',
      'http://255.255.255.255/',
      'http://127.1/',
      'http://2130706433/',
      'http://0x7f.0.0.1/',
      'http://0177.0.0.1/',
      'http://[::]/',
      'http://[::1]/',
      'http://[fc00::1]/',
      'http://[fd12:3456::1]/',
      'http://[fe80::1]/',
      'http://[ff02::1]/',
      'http://[::ffff:192.168.0.1]/',
      'http://[64:ff9b::c0a8:1]/',
      'http://[2002:c0a8:1::1]/',
      'https://user:password@example.com/',
      'file:///etc/passwd',
    ]) {
      test('does not send $url to Exa', () async {
        final adapter = _Adapter({'/contents': _contents('Exa text')});
        final own = _OwnFetcher();
        await _service(adapter, own).fetch(url);
        expect(adapter.requests, isEmpty);
        expect(own.urls, [url]);
      });
    }

    for (final (name, lookup) in <(String, MindHostLookup)>[
      (
        'a private address',
        (host) async => [
          InternetAddress('93.184.216.34'),
          InternetAddress('192.168.1.5'),
        ],
      ),
      ('nothing', (host) async => <InternetAddress>[]),
      (
        'an error',
        (host) async => throw const SocketException('no such host'),
      ),
      (
        'a thrown Error',
        (host) async => throw StateError('no resolver'),
      ),
    ]) {
      test('does not send a name that resolves to $name', () async {
        final adapter = _Adapter({'/contents': _contents('Exa text')});
        final own = _OwnFetcher();
        await _service(
          adapter,
          own,
          lookup: lookup,
        ).fetch('https://home.example.com/');
        expect(adapter.requests, isEmpty);
        expect(own.urls, ['https://home.example.com/']);
      });
    }

    test('page excerpts of a forced search come from Exa', () async {
      final adapter = _Adapter({
        '/search': {
          'results': [
            {'title': 'One', 'url': 'https://example.com/a'},
          ],
        },
        '/contents': _contents('Exa excerpt'),
      });
      final own = _OwnFetcher();
      final context = await _service(adapter, own).buildContext('q');
      expect(context, contains('Page excerpt:\nExa excerpt'));
      expect(own.urls, isEmpty);
      expect(adapter.requests.map((r) => r.uri.path), [
        '/search',
        '/contents',
      ]);
      expect((adapter.requests.last.data as Map)['text'], {
        'maxCharacters': 2500,
      });
    });
  });

  group('public address check', () {
    for (final url in [
      'https://93.184.216.34/',
      'http://172.32.0.1/',
      'http://100.128.0.1/',
      'http://[2606:4700:4700::1111]/',
      'http://[::ffff:8.8.8.8]/',
      'http://[64:ff9b::808:808]/',
      'https://Example.COM./path',
      'https://xn--e1afmkfd.xn--p1ai/',
    ]) {
      test('accepts $url', () async {
        expect(
          await mindIsPublicWebUri(Uri.parse(url), lookup: _publicDns),
          isTrue,
        );
      });
    }
  });
}
