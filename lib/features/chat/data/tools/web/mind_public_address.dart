import 'dart:io';

/// Resolves a host name; replaced in tests.
typedef MindHostLookup = Future<List<InternetAddress>> Function(String host);

final _hostName = RegExp(r'^[a-z0-9_-]+(\.[a-z0-9_-]+)+$');
final _numberLabel = RegExp(r'^(\d+|0x[0-9a-f]*)$');
final _plainIPv4 = RegExp(
  r'^((25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)\.){3}'
  r'(25[0-5]|2[0-4]\d|1\d\d|[1-9]?\d)$',
);
const _localSuffixes = [
  '.localhost',
  '.local',
  '.lan',
  '.internal',
  '.home.arpa',
];

/// Whether [uri] points to a host on the public internet, so that its address
/// may be shown to an outside service. Anything doubtful counts as not public,
/// and so does an address that carries a user name or password.
Future<bool> mindIsPublicWebUri(Uri uri, {MindHostLookup? lookup}) async =>
    (await mindPublicAddresses(uri, lookup: lookup)).isNotEmpty;

/// Mind: the checked public addresses of [uri]'s host, resolved once; empty
/// when the host is not public or doubtful. The connection must go to exactly
/// these addresses, so the name is not resolved a second time.
Future<List<InternetAddress>> mindPublicAddresses(
  Uri uri, {
  MindHostLookup? lookup,
}) async {
  if (uri.userInfo.isNotEmpty) return const <InternetAddress>[];
  var host = uri.host.toLowerCase();
  if (host.endsWith('.')) host = host.substring(0, host.length - 1);

  final isIPv6 = host.contains(':');
  if (isIPv6 || _numberLabel.hasMatch(host.split('.').last)) {
    // IPv4 only in the plain four-part form: no octal, hex or short forms.
    if (!isIPv6 && !_plainIPv4.hasMatch(host)) return const <InternetAddress>[];
    final literal = InternetAddress.tryParse(host);
    return literal != null && mindIsPublicAddress(literal)
        ? <InternetAddress>[literal]
        : const <InternetAddress>[];
  }

  if (!_hostName.hasMatch(host) || _localSuffixes.any(host.endsWith)) {
    return const <InternetAddress>[];
  }
  final MindHostLookup resolve = lookup ?? InternetAddress.lookup;
  try {
    final addresses = await resolve(host).timeout(const Duration(seconds: 5));
    return addresses.isNotEmpty && addresses.every(mindIsPublicAddress)
        ? addresses
        : const <InternetAddress>[];
  } catch (_) {
    // Mind: an Error from the resolver must not skip the fallback either.
    return const <InternetAddress>[];
  }
}

/// False for loopback, private, link-local, multicast and reserved addresses.
bool mindIsPublicAddress(InternetAddress address) {
  final bytes = address.rawAddress;
  if (bytes.length == 4) return _isPublicIPv4(bytes[0], bytes[1], bytes[2]);
  if (bytes.length != 16) return false;
  // IPv4 inside IPv6: mapped (::ffff:0:0/96) and NAT64 (64:ff9b::/96).
  final prefix = bytes.sublist(0, 12).join('.');
  if (prefix == '0.0.0.0.0.0.0.0.0.0.255.255' ||
      prefix == '0.100.255.155.0.0.0.0.0.0.0.0') {
    return _isPublicIPv4(bytes[12], bytes[13], bytes[14]);
  }
  // 6to4 (2002::/16) carries IPv4 in the next four bytes.
  if (bytes[0] == 0x20 && bytes[1] == 0x02) {
    return _isPublicIPv4(bytes[2], bytes[3], bytes[4]);
  }
  // Mind: 2001:db8::/32 is reserved for documentation.
  if (bytes[0] == 0x20 &&
      bytes[1] == 0x01 &&
      bytes[2] == 0x0d &&
      bytes[3] == 0xb8) {
    return false;
  }
  // Otherwise only global unicast (2000::/3).
  return (bytes[0] & 0xe0) == 0x20;
}

bool _isPublicIPv4(int a, int b, int c) =>
    !(a == 0 ||
        a == 10 ||
        a == 127 ||
        a >= 224 ||
        (a == 100 && b >= 64 && b <= 127) ||
        (a == 169 && b == 254) ||
        (a == 172 && b >= 16 && b <= 31) ||
        (a == 192 && b == 168) ||
        // Mind: protocol assignments, benchmarking and documentation ranges.
        (a == 192 && b == 0 && c == 0) ||
        (a == 192 && b == 0 && c == 2) ||
        (a == 198 && (b == 18 || b == 19)) ||
        (a == 198 && b == 51 && c == 100) ||
        (a == 203 && b == 0 && c == 113));
