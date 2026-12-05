// Mind: download, check and hand-over of the update APK (T16a2c).
// Android only. The file goes to `<temporary dir>/mind_update/Mind-<N>.apk`
// (the Kotlin installer accepts only that folder, see T16b). Pure checks of
// size and SHA-256 are in mind_update_release.dart (`mindUpdateFileOk`).

import 'dart:io';

import 'package:crypto/crypto.dart';
import 'package:dio/dio.dart';
import 'package:flutter/services.dart';
import 'package:path_provider/path_provider.dart';

import 'mind_update_release.dart';
import 'mind_update_service.dart';

/// Method channel of the Kotlin installer (T16b).
const mindUpdateChannelName = 'dev.ustno.mind/update';

/// Folder name inside the temporary (cache) directory.
const mindUpdateFolder = 'mind_update';

/// Answer of the `install` method of the channel.
enum MindUpdateInstallResult {
  started,
  needPermission,
  missing,
  badPath,
  badSize,
  badPackage,
  noHandler,
  error,

  /// No Kotlin side (`MissingPluginException`).
  unavailable,
}

/// Turns the string answer of the channel into a result; anything unknown
/// (including null) is [MindUpdateInstallResult.error].
MindUpdateInstallResult mindUpdateInstallResultFrom(String? code) {
  switch (code) {
    case 'started':
      return MindUpdateInstallResult.started;
    case 'needPermission':
      return MindUpdateInstallResult.needPermission;
    case 'missing':
      return MindUpdateInstallResult.missing;
    case 'badPath':
      return MindUpdateInstallResult.badPath;
    case 'badSize':
      return MindUpdateInstallResult.badSize;
    case 'badPackage':
      return MindUpdateInstallResult.badPackage;
    case 'noHandler':
      return MindUpdateInstallResult.noHandler;
    default:
      return MindUpdateInstallResult.error;
  }
}

/// Keeps the one digest that a chunked SHA-256 conversion produces.
class _DigestSink implements Sink<Digest> {
  Digest? value;

  @override
  void add(Digest data) {
    value = data;
  }

  @override
  void close() {}
}

class MindUpdateDownloader {
  MindUpdateDownloader({
    required Dio dio,
    Future<Directory> Function()? tempDir,
    MethodChannel? channel,
  }) : // ignore: prefer_initializing_formals
       _dio = dio,
       _tempDir = tempDir ?? getTemporaryDirectory,
       _channel = channel ?? const MethodChannel(mindUpdateChannelName);

  final Dio _dio;
  final Future<Directory> Function() _tempDir;
  final MethodChannel _channel;

  /// Downloads [release] (or reuses a finished file that passes the size and
  /// SHA-256 check) and returns the path of `Mind-<N>.apk`. Everything else in
  /// the folder is deleted first. [onProgress] gets the bytes received so far.
  /// A file that fails the check is deleted. Throws [MindUpdateException]:
  /// `cancelled`, `network`, `http`, `badResponse`, `badFile`, `storage`,
  /// `unknown`.
  Future<String> download(
    MindUpdateRelease release, {
    CancelToken? cancelToken,
    void Function(int received)? onProgress,
  }) async {
    if (!release.url.startsWith(mindUpdateDownloadPrefix)) {
      throw const MindUpdateException(MindUpdateError.badResponse);
    }
    final token = cancelToken ?? CancelToken();
    final File target;
    final File part;
    try {
      final temp = await _tempDir();
      final dir = Directory('${temp.path}/$mindUpdateFolder');
      await dir.create(recursive: true);
      target = File('${dir.path}/Mind-${release.build}.apk');
      part = File('${target.path}.part');
      final reusable = await _fileOk(target, release);
      final entries = await dir.list().toList();
      for (final entry in entries) {
        if (reusable && entry.path == target.path) continue;
        await entry.delete(recursive: true);
      }
      if (reusable) {
        onProgress?.call(release.size);
        return target.path;
      }
    } on FileSystemException {
      throw const MindUpdateException(MindUpdateError.storage);
    }
    IOSink? sink;
    try {
      final response = await _dio.get<ResponseBody>(
        release.url,
        cancelToken: token,
        options: Options(
          headers: const {
            'Accept': 'application/octet-stream',
            'User-Agent': 'Mind-Android',
          },
          responseType: ResponseType.stream,
          receiveTimeout: const Duration(seconds: 60),
          validateStatus: (_) => true,
        ),
      );
      final status = response.statusCode ?? 0;
      if (status != 200) {
        throw MindUpdateException(MindUpdateError.http, status);
      }
      final body = response.data;
      if (body == null) {
        throw const MindUpdateException(MindUpdateError.badResponse);
      }
      final digest = _DigestSink();
      final hasher = sha256.startChunkedConversion(digest);
      sink = part.openWrite();
      var received = 0;
      await for (final chunk in body.stream) {
        if (token.isCancelled) {
          throw const MindUpdateException(MindUpdateError.cancelled);
        }
        received += chunk.length;
        if (received > release.size) {
          throw const MindUpdateException(MindUpdateError.badFile);
        }
        sink.add(chunk);
        hasher.add(chunk);
        onProgress?.call(received);
      }
      if (token.isCancelled) {
        throw const MindUpdateException(MindUpdateError.cancelled);
      }
      hasher.close();
      await sink.flush();
      await sink.close();
      sink = null;
      final ok = mindUpdateFileOk(
        release,
        actualSize: received,
        actualSha256: digest.value?.toString(),
      );
      if (!ok) throw const MindUpdateException(MindUpdateError.badFile);
      await part.rename(target.path);
      return target.path;
    } on MindUpdateException {
      await _discard(sink, part);
      rethrow;
    } on DioException {
      await _discard(sink, part);
      throw MindUpdateException(
        token.isCancelled ? MindUpdateError.cancelled : MindUpdateError.network,
      );
    } on FileSystemException {
      await _discard(sink, part);
      throw const MindUpdateException(MindUpdateError.storage);
    } catch (_) {
      await _discard(sink, part);
      throw MindUpdateException(
        token.isCancelled ? MindUpdateError.cancelled : MindUpdateError.unknown,
      );
    }
  }

  /// Asks the Kotlin installer to install the file at [path] (T16b).
  Future<MindUpdateInstallResult> install(String path, int size) async {
    try {
      final code = await _channel.invokeMethod<String>('install', {
        'path': path,
        'size': size,
      });
      return mindUpdateInstallResultFrom(code);
    } on MissingPluginException {
      return MindUpdateInstallResult.unavailable;
    } on PlatformException {
      return MindUpdateInstallResult.error;
    }
  }

  /// True when [file] exists and passes the size and SHA-256 check.
  Future<bool> _fileOk(File file, MindUpdateRelease release) async {
    if (!await file.exists()) return false;
    final size = await file.length();
    if (size != release.size) return false;
    if (release.sha256 == null) return true;
    final digest = _DigestSink();
    final hasher = sha256.startChunkedConversion(digest);
    await for (final chunk in file.openRead()) {
      hasher.add(chunk);
    }
    hasher.close();
    return mindUpdateFileOk(
      release,
      actualSize: size,
      actualSha256: digest.value?.toString(),
    );
  }

  /// Closes the sink and deletes the `.part` file; never throws.
  Future<void> _discard(IOSink? sink, File part) async {
    try {
      await sink?.close();
    } catch (_) {}
    try {
      if (await part.exists()) await part.delete();
    } catch (_) {}
  }
}
