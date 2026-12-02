import 'dart:io';

import 'package:dio/dio.dart';

import 'mind_public_address.dart';

/// Opens a TCP connection to [address]; replaced in tests.
typedef MindSocketOpener =
    Future<Socket> Function(InternetAddress address, int port);

Future<Socket> _openSocket(InternetAddress address, int port) =>
    Socket.connect(address, port, timeout: const Duration(seconds: 10));

/// A Dio whose connections go only to public addresses, resolved once and
/// used for the connection itself (see [mindPinnedHttpClient]).
Dio mindPinnedDio({MindHostLookup? lookup, MindSocketOpener? opener}) =>
    Dio()
      ..httpClientAdapter = IOHttpClientAdapter(
        createHttpClient: () =>
            mindPinnedHttpClient(lookup: lookup, opener: opener),
      );

/// An HttpClient that resolves the host name itself, refuses every host that
/// has a non-public address, and connects to exactly the addresses it checked.
/// So a name cannot answer "public" for the check and "private" for the
/// connection (DNS rebinding). For https the TLS handshake is made over that
/// socket with the original host name, so SNI and the certificate check use
/// the name from the address, not the IP.
HttpClient mindPinnedHttpClient({
  MindHostLookup? lookup,
  MindSocketOpener? opener,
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
    return ConnectionTask.fromSocket(
      _connect(uri, addresses, opener ?? _openSocket),
      () {},
    );
  };
  return client;
}

Future<Socket> _connect(
  Uri uri,
  List<InternetAddress> addresses,
  MindSocketOpener open,
) async {
  Object? lastError;
  for (final address in addresses) {
    final Socket socket;
    try {
      socket = await open(address, uri.port);
    } on SocketException catch (e) {
      lastError = e;
      continue;
    }
    if (uri.scheme != 'https') return socket;
    try {
      return await SecureSocket.secure(socket, host: uri.host);
    } catch (_) {
      socket.destroy();
      rethrow;
    }
  }
  throw lastError ?? const SocketException('Could not connect to the page.');
}
