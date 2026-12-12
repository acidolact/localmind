import 'dart:async';
import 'dart:io';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/mind/mind_server_ping.dart';

class _Adapter implements HttpClientAdapter {
  _Adapter(this.handler);

  final Future<ResponseBody> Function(RequestOptions options) handler;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    return handler(options);
  }

  @override
  void close({bool force = false}) {}
}

Server _server({
  ServerType type = ServerType.lmStudio,
  String? apiKey = 'test-token',
  String? pathPrefix,
}) => Server(
  id: 's1',
  name: 'LM Studio',
  type: type,
  host: 'localhost',
  port: 1234,
  apiKey: apiKey,
  pathPrefix: pathPrefix,
  createdAt: DateTime(2026),
  lastConnectedAt: DateTime(2026),
);

Dio _dio(_Adapter adapter) => Dio()..httpClientAdapter = adapter;

void main() {
  test('answer 200 is ok, one GET without body and with the key', () async {
    final adapter = _Adapter(
      (o) async => ResponseBody.fromString('{"data":[]}', 200),
    );
    final result = await mindPingServer(_server(), dio: _dio(adapter));
    expect(result, MindPingResult.ok);
    expect(adapter.requests, hasLength(1));
    final request = adapter.requests.single;
    expect(request.method, 'GET');
    expect(request.uri.toString(), 'http://localhost:1234/api/v1/models');
    expect(request.data, isNull);
    expect(request.headers['Authorization'], 'Bearer test-token');
  });

  test('path prefix is kept', () async {
    final adapter = _Adapter(
      (o) async => ResponseBody.fromString('{}', 200),
    );
    await mindPingServer(_server(pathPrefix: '/lms'), dio: _dio(adapter));
    expect(
      adapter.requests.single.uri.toString(),
      'http://localhost:1234/lms/api/v1/models',
    );
  });

  test('no key: no Authorization header', () async {
    final adapter = _Adapter(
      (o) async => ResponseBody.fromString('{}', 200),
    );
    await mindPingServer(_server(apiKey: null), dio: _dio(adapter));
    expect(adapter.requests.single.headers['Authorization'], isNull);
  });

  test('401 and 404 still mean the server is reachable', () async {
    for (final code in [401, 404, 500]) {
      final adapter = _Adapter(
        (o) async => ResponseBody.fromString('{}', code),
      );
      expect(
        await mindPingServer(_server(), dio: _dio(adapter)),
        MindPingResult.ok,
        reason: 'status $code',
      );
    }
  });

  test('refused connection is unreachable', () async {
    final adapter = _Adapter(
      (o) async => throw DioException(
        requestOptions: o,
        type: DioExceptionType.connectionError,
        error: const SocketException('refused'),
      ),
    );
    expect(
      await mindPingServer(_server(), dio: _dio(adapter)),
      MindPingResult.unreachable,
    );
  });

  test('no answer within the timeout is unreachable', () async {
    final adapter = _Adapter((o) => Completer<ResponseBody>().future);
    final watch = Stopwatch()..start();
    final result = await mindPingServer(
      _server(),
      timeout: const Duration(milliseconds: 100),
      dio: _dio(adapter),
    );
    expect(result, MindPingResult.unreachable);
    expect(watch.elapsed, lessThan(const Duration(seconds: 2)));
  });

  test('other server types are skipped without any request', () async {
    final adapter = _Adapter(
      (o) async => ResponseBody.fromString('{}', 200),
    );
    final result = await mindPingServer(
      _server(type: ServerType.ollama),
      dio: _dio(adapter),
    );
    expect(result, MindPingResult.skipped);
    expect(adapter.requests, isEmpty);
  });

  test('default timeout is two seconds', () {
    expect(mindServerPingTimeout, const Duration(seconds: 2));
  });
}
