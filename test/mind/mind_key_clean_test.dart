import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_service.dart';

/// Records the request and answers with an empty result list, or fails the
/// connection with a message that quotes [leak].
class _Adapter implements HttpClientAdapter {
  _Adapter({this.leak});

  final String? leak;
  RequestOptions? last;

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    last = options;
    if (leak != null) {
      throw DioException(
        requestOptions: options,
        type: DioExceptionType.connectionError,
        message: 'Invalid header value: "$leak"',
      );
    }
    return ResponseBody.fromString(
      '{}',
      200,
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

Future<String> _messageOf(Future<Object?> call) async {
  try {
    await call;
  } on WebSearchException catch (e) {
    return e.message;
  }
  fail('WebSearchException was not thrown');
}

void main() {
  group('key with control characters', () {
    test('Brave refuses it and does not quote it', () async {
      final adapter = _Adapter();
      final message = await _messageOf(
        BraveSearchClient(
          'secret-a\nsecret-b',
          dio: Dio()..httpClientAdapter = adapter,
        ).search('q'),
      );
      expect(message, isNot(contains('secret')));
      expect(adapter.last, isNull);
    });

    test('Tavily refuses it and does not quote it', () async {
      final adapter = _Adapter();
      final message = await _messageOf(
        TavilySearchClient(
          'secret-a\rsecret-b',
          dio: Dio()..httpClientAdapter = adapter,
        ).search('q'),
      );
      expect(message, isNot(contains('secret')));
      expect(adapter.last, isNull);
    });

    test('Brave hides the key in a connection error', () async {
      final message = await _messageOf(
        BraveSearchClient(
          'secret-key',
          dio: Dio()..httpClientAdapter = _Adapter(leak: 'secret-key'),
        ).search('q'),
      );
      expect(message, isNot(contains('secret-key')));
    });

    test('Tavily hides the key in a connection error', () async {
      final message = await _messageOf(
        TavilySearchClient(
          'secret-key',
          dio: Dio()..httpClientAdapter = _Adapter(leak: 'secret-key'),
        ).search('q'),
      );
      expect(message, isNot(contains('secret-key')));
    });
  });

  group('service reads the key', () {
    WebSearchService service(String? key, {Dio? dio}) => WebSearchService(
      kind: WebSearchProviderKind.brave,
      searxngUrl: '',
      keyStore: _Keys(key),
      dio: dio,
    );

    test('a key of only spaces and newlines is not ready', () async {
      expect(await service(' \n\t ').isConfigured(), isFalse);
      expect(await service('').isConfigured(), isFalse);
      expect(await service(null).isConfigured(), isFalse);
    });

    test('a key of only spaces and newlines gives the no-key error', () async {
      final message = await _messageOf(service(' \n ').search('q'));
      expect(message, contains('No API key'));
    });

    test('a key with a trailing newline is sent trimmed', () async {
      final adapter = _Adapter();
      final dio = Dio()..httpClientAdapter = adapter;
      await service('key-1\n', dio: dio).search('q');
      expect(adapter.last!.headers['X-Subscription-Token'], 'key-1');
    });
  });
}
