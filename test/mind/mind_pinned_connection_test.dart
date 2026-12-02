import 'dart:async';
import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/tools/web/mind_pinned_connection.dart';
import 'package:localmind/features/chat/data/tools/web/mind_public_address.dart';

Future<List<InternetAddress>> _dns(String host) async => switch (host) {
  'evil.test' => [InternetAddress('192.168.1.5')],
  'mixed.test' => [
    InternetAddress('93.184.216.34'),
    InternetAddress('10.0.0.5'),
  ],
  'two.test' => [
    InternetAddress('93.184.216.35'),
    InternetAddress('93.184.216.34'),
  ],
  _ => [InternetAddress('93.184.216.34')],
};

void main() {
  group('mindPublicAddresses', () {
    test('returns the checked addresses of a public name', () async {
      final addresses = await mindPublicAddresses(
        Uri.parse('https://good.test/a'),
        lookup: _dns,
      );
      expect(addresses.map((a) => a.address), ['93.184.216.34']);
    });

    test('returns a public literal address', () async {
      final addresses = await mindPublicAddresses(
        Uri.parse('http://93.184.216.34/'),
      );
      expect(addresses.map((a) => a.address), ['93.184.216.34']);
    });

    for (final url in [
      'https://evil.test/',
      'https://mixed.test/',
      'http://127.0.0.1/',
      'http://localhost/',
      'http://user:password@good.test/',
    ]) {
      test('returns nothing for $url', () async {
        expect(
          await mindPublicAddresses(Uri.parse(url), lookup: _dns),
          isEmpty,
        );
      });
    }
  });

  group('pinned connection', () {
    late HttpServer server;
    late List<String?> hosts;
    late List<InternetAddress> opened;
    late List<String> lookups;
    late HttpClient client;

    setUp(() async {
      server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
      hosts = [];
      opened = [];
      lookups = [];
      server.listen((request) {
        hosts.add(request.headers.host);
        request.response
          ..write('ok')
          ..close();
      });
      client = mindPinnedHttpClient(
        lookup: (host) {
          lookups.add(host);
          return _dns(host);
        },
        opener: (address, port) {
          opened.add(address);
          if (address.address == '93.184.216.35') {
            throw const SocketException('refused');
          }
          return Socket.connect(InternetAddress.loopbackIPv4, server.port);
        },
      );
    });

    tearDown(() async {
      client.close(force: true);
      await server.close(force: true);
    });

    Future<void> read(String url) async {
      final request = await client.getUrl(Uri.parse(url));
      final response = await request.close();
      await response.drain<void>();
    }

    test('connects to the checked address, Host is the name', () async {
      await read('http://good.test/a');
      expect(opened.map((a) => a.address), ['93.184.216.34']);
      expect(lookups, ['good.test']);
      expect(hosts, ['good.test']);
    });

    test('tries the next checked address when one fails', () async {
      await read('http://two.test/a');
      expect(opened.map((a) => a.address), ['93.184.216.35', '93.184.216.34']);
      expect(hosts, ['two.test']);
    });

    for (final url in [
      'http://evil.test/',
      'http://mixed.test/',
      'http://127.0.0.1/',
      'http://localhost/',
    ]) {
      test('does not connect to $url', () async {
        await expectLater(read(url), throwsException);
        expect(opened, isEmpty);
        expect(hosts, isEmpty);
      });
    }
  });

  test('the default Dio for page reading uses the pinned client', () {
    expect(mindPinnedDio().httpClientAdapter, isA<IOHttpClientAdapter>());
  });

  test('the default Dio for page reading has a 10 s connect timeout', () {
    expect(
      mindPinnedDio().options.connectTimeout,
      const Duration(seconds: 10),
    );
  });

  test('a TLS handshake that never ends fails after the timeout', () async {
    final server = await HttpServer.bind(InternetAddress.loopbackIPv4, 0);
    server.listen((request) => request.response.close());
    final client = mindPinnedHttpClient(
      lookup: _dns,
      opener: (address, port) =>
          Socket.connect(InternetAddress.loopbackIPv4, server.port),
      secure: (socket, host) => Completer<Socket>().future,
      tlsTimeout: const Duration(milliseconds: 200),
    );
    try {
      await expectLater(
        client
            .getUrl(Uri.parse('https://good.test/a'))
            .then((request) => request.close())
            .timeout(const Duration(seconds: 5)),
        throwsA(
          isNot(
            isA<TimeoutException>().having(
              (e) => e.duration,
              'duration',
              const Duration(seconds: 5),
            ),
          ),
        ),
      );
    } finally {
      client.close(force: true);
      await server.close(force: true);
    }
  });
}
