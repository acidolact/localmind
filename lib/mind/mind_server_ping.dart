import 'dart:async';

import 'package:dio/dio.dart';

import '../core/models/enums.dart';
import '../features/servers/data/models/server.dart';

/// How long the ping waits for the server before it counts as unreachable.
/// The only place to change it (T63).
const Duration mindServerPingTimeout = Duration(seconds: 2);

/// Result of [mindPingServer].
enum MindPingResult {
  /// The server answered with any HTTP status.
  ok,

  /// No answer in time, connection refused, DNS failure, or no usable address.
  unreachable,

  /// Not an LM Studio server: nothing was sent and nothing is known.
  skipped,
}

/// Quick check that the LM Studio [server] answers, before a question is sent.
///
/// Sends one GET to the model list of the server (no body, no query, so the
/// question never leaves the phone here). Any HTTP answer, even 401 or 404,
/// means the machine is reachable. A timeout, a refused connection or any other
/// error gives [MindPingResult.unreachable]. A server of another type gives
/// [MindPingResult.skipped]. Nothing is written to logs.
///
/// [dio] is for tests; when it is null a short-lived client is made and closed.
Future<MindPingResult> mindPingServer(
  Server server, {
  Duration timeout = mindServerPingTimeout,
  Dio? dio,
}) async {
  if (server.type != ServerType.lmStudio) return MindPingResult.skipped;
  if (server.baseUrl.isEmpty) return MindPingResult.unreachable;
  final client =
      dio ??
      Dio(
        BaseOptions(
          connectTimeout: timeout,
          sendTimeout: timeout,
          receiveTimeout: timeout,
        ),
      );
  final cancel = CancelToken();
  try {
    await client
        .get<Object?>(
          server.modelsEndpoint,
          cancelToken: cancel,
          options: Options(
            headers: server.authHeaders,
            followRedirects: false,
            validateStatus: (_) => true,
            sendTimeout: timeout,
            receiveTimeout: timeout,
          ),
        )
        .timeout(timeout);
    return MindPingResult.ok;
  } catch (_) {
    cancel.cancel();
    return MindPingResult.unreachable;
  } finally {
    if (dio == null) client.close(force: true);
  }
}
