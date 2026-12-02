import 'dart:async';
import 'dart:io';

import 'package:dio/dio.dart';
import 'package:dio/io.dart';

import 'mind_public_address.dart';

/// Opens a TCP connection to [address]; replaced in tests.
typedef MindSocketOpener =
    Future<Socket> Function(InternetAddress address, int port);

/// Makes the TLS handshake over [socket] for [host]; replaced in tests.
typedef MindTlsUpgrader = Future<Socket> Function(Socket socket, String host);

const Duration _connectTimeout = Duration(seconds: 10);

Future<Socket> _openSocket(InternetAddress address, int port) =>
    Socket.connect(address, port, timeout: _connectTimeout);

Future<Socket> _secureSocket(Socket socket, String host) =>
    SecureSocket.secure(socket, host: host);

/// A Dio whose connections go only to public addresses, resolved once and
/// used for the connection itself (see [mindPinnedHttpClient]).
Dio mindPinnedDio({MindHostLookup? lookup, MindSocketOpener? opener}) =>
    Dio(BaseOptions(connectTimeout: _connectTimeout))
      ..httpClientAdapter = IOHttpClientAdapter(
        createHttpClient: () =>
            mindPinnedHttpClient(lookup: lookup, opener: opener),
      );

/// An HttpClient that resolves the host name itself, refuses every host that
/// has a non-public address, and connects to exactly the addresses it checked.
/// So a name cannot answer "public" for the check and "private" for the
/// connection (DNS rebinding). For https the TLS handshake is made over that
/// socket with the original host name, so SNI and the certificate check use
/// the name from the address, not the IP. The handshake is limited to
/// [tlsTimeout]; cancelling the connection closes its sockets.
HttpClient mindPinnedHttpClient({
  MindHostLookup? lookup,
  MindSocketOpener? opener,
  MindTlsUpgrader? secure,
  Duration tlsTimeout = _connectTimeout,
}) {
  final client = HttpClient()
    ..idleTimeout = const Duration(seconds: 3)
    ..findProxy = (uri) => 'DIRECT';
  client.connectionFactory = (uri, proxyHost, proxyPort) async {
    if (proxyHost != null) {
      throw const SocketException('Page reading does not use a proxy.');
    }
    final addresses = await mindPublicAddresses(uri, lookup: lookup);
    if (addresses.isEmpty) {
      throw const SocketException(
        'Only pages on the public internet can be read.',
      );
    }
    final attempt = _Attempt();
    return ConnectionTask.fromSocket(
      _connect(
        uri,
        addresses,
        opener ?? _openSocket,
        secure ?? _secureSocket,
        tlsTimeout,
        attempt,
      ),
      attempt.cancel,
    );
  };
  return client;
}

/// Sockets opened for one connection, so that cancelling can close them.
class _Attempt {
  final List<Socket> sockets = [];
  bool cancelled = false;

  void cancel() {
    cancelled = true;
    for (final socket in sockets) {
      socket.destroy();
    }
  }
}

Future<Socket> _connect(
  Uri uri,
  List<InternetAddress> addresses,
  MindSocketOpener open,
  MindTlsUpgrader secure,
  Duration tlsTimeout,
  _Attempt attempt,
) async {
  Object? lastError;
  for (final address in addresses) {
    if (attempt.cancelled) break;
    final Socket socket;
    try {
      socket = await open(address, uri.port);
    } on SocketException catch (e) {
      lastError = e;
      continue;
    }
    attempt.sockets.add(socket);
    if (attempt.cancelled) {
      socket.destroy();
      throw const SocketException('The connection was cancelled.');
    }
    if (uri.scheme != 'https') return socket;
    try {
      return await secure(socket, uri.host).timeout(tlsTimeout);
    } catch (_) {
      socket.destroy();
      rethrow;
    }
  }
  throw lastError ?? const SocketException('Could not connect to the page.');
}
