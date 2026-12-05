// Mind: pure logic of the GitHub Releases updater (T16a1): parse the release
// list, pick the newest Mind build, compare it with the installed one, check a
// downloaded file. No I/O and no clock: everything is passed in.

import 'dart:convert';

/// Release list request (anonymous, 60 requests per hour per address).
const mindUpdateApiUrl =
    'https://api.github.com/repos/acidolact/localmind/releases?per_page=30';

/// Every APK address must start with this.
const mindUpdateDownloadPrefix =
    'https://github.com/acidolact/localmind/releases/download/';

/// Longest release notes text shown in the dialog (characters).
const mindUpdateNotesLimit = 2000;

/// Time between automatic checks.
const mindUpdateInterval = Duration(hours: 24);

final _tagPattern = RegExp(r'^build-(\d+)$');
final _digitsPattern = RegExp(r'^\d+$');
final _sha256Pattern = RegExp(r'^[0-9a-fA-F]{64}$');

/// One release that can be installed.
class MindUpdateRelease {
  const MindUpdateRelease({
    required this.build,
    required this.tag,
    required this.name,
    required this.notes,
    required this.size,
    required this.url,
    this.sha256,
  });

  /// Build number `N` (the `versionCode` of the APK).
  final int build;

  /// Release tag, `build-<N>`.
  final String tag;

  /// Release title, or the tag when the title is empty.
  final String name;

  /// Release notes as written (may be empty, see [mindUpdateNotes]).
  final String notes;

  /// Size of `Mind-<N>.apk` in bytes, more than zero.
  final int size;

  /// Download address, starts with [mindUpdateDownloadPrefix].
  final String url;

  /// Lower-case SHA-256 of the APK from the asset `digest`, or null.
  final String? sha256;
}

/// The hex part of a `sha256:<64 hex>` digest, lower case; null for anything else.
String? mindUpdateDigestHex(String? digest) {
  if (digest == null) return null;
  const prefix = 'sha256:';
  if (!digest.startsWith(prefix)) return null;
  final hex = digest.substring(prefix.length);
  if (!_sha256Pattern.hasMatch(hex)) return null;
  return hex.toLowerCase();
}

/// Turns one element of the GitHub release list into a release, or null when
/// it must be ignored: not an object, draft, tag other than `build-<N>`, no
/// uploaded `Mind-<N>.apk` of positive size with an address under
/// [mindUpdateDownloadPrefix]. Pre-releases are accepted.
MindUpdateRelease? mindUpdateParseRelease(Object? json) {
  if (json is! Map) return null;
  if (json['draft'] == true) return null;
  final tag = json['tag_name'];
  if (tag is! String) return null;
  final match = _tagPattern.firstMatch(tag);
  if (match == null) return null;
  final digits = match.group(1)!;
  final build = int.tryParse(digits);
  if (build == null) return null;
  final assets = json['assets'];
  if (assets is! List) return null;
  final apkName = 'Mind-$digits.apk';
  for (final asset in assets) {
    if (asset is! Map) continue;
    if (asset['name'] != apkName) continue;
    if (asset['state'] != 'uploaded') continue;
    final size = asset['size'];
    if (size is! int || size <= 0) continue;
    final url = asset['browser_download_url'];
    if (url is! String || !url.startsWith(mindUpdateDownloadPrefix)) continue;
    final digest = asset['digest'];
    final title = json['name'];
    final body = json['body'];
    return MindUpdateRelease(
      build: build,
      tag: tag,
      name: title is String && title.trim().isNotEmpty ? title.trim() : tag,
      notes: body is String ? body : '',
      size: size,
      url: url,
      sha256: mindUpdateDigestHex(digest is String ? digest : null),
    );
  }
  return null;
}

/// All usable releases of a response body. Empty for an empty body, invalid
/// JSON or JSON that is not a list.
List<MindUpdateRelease> mindUpdateParseReleases(String body) {
  final Object? decoded;
  try {
    decoded = jsonDecode(body);
  } on FormatException {
    return const [];
  }
  if (decoded is! List) return const [];
  final releases = <MindUpdateRelease>[];
  for (final item in decoded) {
    final release = mindUpdateParseRelease(item);
    if (release != null) releases.add(release);
  }
  return releases;
}

/// The release with the largest build number, whatever the list order; null for an empty list.
MindUpdateRelease? mindUpdateNewest(List<MindUpdateRelease> releases) {
  MindUpdateRelease? best;
  for (final release in releases) {
    if (best == null || release.build > best.build) best = release;
  }
  return best;
}

/// The installed build number (`PackageInfo.buildNumber`): digits only, else null.
int? mindUpdateInstalledBuild(String buildNumber) {
  final text = buildNumber.trim();
  if (!_digitsPattern.hasMatch(text)) return null;
  return int.tryParse(text);
}

/// The release to offer: the newest one if its build number is larger than
/// the installed one. Null when nothing is newer, the list is empty or the
/// installed build number is not a number.
MindUpdateRelease? mindUpdateFind(String responseBody, String installedBuildNumber) {
  final installed = mindUpdateInstalledBuild(installedBuildNumber);
  if (installed == null) return null;
  final newest = mindUpdateNewest(mindUpdateParseReleases(responseBody));
  if (newest == null || newest.build <= installed) return null;
  return newest;
}

/// Release notes for the dialog: trimmed and cut to [mindUpdateNotesLimit] characters.
String mindUpdateNotes(String body) {
  final text = body.trim();
  final runes = text.runes;
  if (runes.length <= mindUpdateNotesLimit) return text;
  return String.fromCharCodes(runes.take(mindUpdateNotesLimit));
}

/// True when an automatic check is due: never checked, 24 hours or more since
/// the last attempt, or the last attempt lies in the future (clock changed).
/// [lastCheckMs] is `millisecondsSinceEpoch` of the last attempt.
bool mindUpdateDue({required DateTime now, int? lastCheckMs}) {
  if (lastCheckMs == null) return true;
  final elapsed = now.millisecondsSinceEpoch - lastCheckMs;
  if (elapsed < 0) return true;
  return elapsed >= mindUpdateInterval.inMilliseconds;
}

/// True when a downloaded file matches the release: the size is equal and, if
/// the release has a SHA-256, [actualSha256] equals it (case does not matter).
bool mindUpdateFileOk(
  MindUpdateRelease release, {
  required int actualSize,
  String? actualSha256,
}) {
  if (actualSize != release.size) return false;
  final expected = release.sha256;
  if (expected == null) return true;
  if (actualSha256 == null) return false;
  return actualSha256.toLowerCase() == expected;
}
