// Mind: GitHub Releases update check (T16a2a): one anonymous request, the
// 24-hour timestamp in SharedPreferences. Pure logic lives in
// mind_update_release.dart. No download and no install here (T16a2c, T16b).

import 'package:dio/dio.dart';
import 'package:shared_preferences/shared_preferences.dart';

import 'mind_update_release.dart';

/// SharedPreferences key: `millisecondsSinceEpoch` of the last attempt.
const mindUpdateLastCheckKey = 'mind_update_last_check';

/// Why a check failed.
enum MindUpdateError {
  network,
  rateLimited,
  http,
  badResponse,
  unknown,

  /// Download: size or SHA-256 differs from the release, file deleted.
  badFile,

  /// Download: the cache folder or file could not be written.
  storage,

  /// Download stopped by the user (not shown as an error).
  cancelled,

  /// Install answer `missing`.
  installMissing,

  /// Install answers `badPath`, `badSize`, `badPackage`.
  installRejected,

  /// Install answer `noHandler`.
  noHandler,

  /// No Kotlin side (`MissingPluginException`).
  installUnavailable,

  /// Install answer `error` or an unknown one.
  installError,
}

/// A failed check. [statusCode] is set for [MindUpdateError.http].
class MindUpdateException implements Exception {
  const MindUpdateException(this.error, [this.statusCode]);

  final MindUpdateError error;
  final int? statusCode;

  @override
  String toString() => 'MindUpdateException($error, $statusCode)';
}

class MindUpdateService {
  MindUpdateService({
    required Dio dio,
    required SharedPreferences prefs,
    DateTime Function()? now,
  }) : // ignore: prefer_initializing_formals
       _dio = dio,
       // ignore: prefer_initializing_formals
       _prefs = prefs,
       _now = now ?? DateTime.now;

  final Dio _dio;
  final SharedPreferences _prefs;
  final DateTime Function() _now;

  /// True when an automatic check is due (see [mindUpdateDue]).
  bool isDue() => mindUpdateDue(
    now: _now(),
    lastCheckMs: _prefs.getInt(mindUpdateLastCheckKey),
  );

  /// Asks GitHub for the release list and returns the release to offer, or
  /// null when nothing is newer than [installedBuildNumber]. The time of the
  /// attempt is stored before the request, so a failure also counts.
  /// Throws [MindUpdateException].
  Future<MindUpdateRelease?> check(String installedBuildNumber) async {
    await _prefs.setInt(mindUpdateLastCheckKey, _now().millisecondsSinceEpoch);
    final Response<String> response;
    try {
      response = await _dio.get<String>(
        mindUpdateApiUrl,
        options: Options(
          headers: const {
            'Accept': 'application/vnd.github+json',
            'X-GitHub-Api-Version': '2022-11-28',
            'User-Agent': 'Mind-Android',
          },
          responseType: ResponseType.plain,
          receiveTimeout: const Duration(seconds: 20),
          validateStatus: (_) => true,
        ),
      );
    } on DioException {
      throw const MindUpdateException(MindUpdateError.network);
    }
    final status = response.statusCode ?? 0;
    if (status == 403 || status == 429) {
      throw const MindUpdateException(MindUpdateError.rateLimited);
    }
    if (status != 200) {
      throw MindUpdateException(MindUpdateError.http, status);
    }
    final body = response.data;
    if (body == null || body.isEmpty) {
      throw const MindUpdateException(MindUpdateError.badResponse);
    }
    return mindUpdateFind(body, installedBuildNumber);
  }
}
