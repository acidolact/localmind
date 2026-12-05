// Mind: update check and download state (T16a2a, T16a2c). Riverpod without
// code generation. Android only. The UI (T16a2b) watches [mindUpdateProvider].

import 'dart:io';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/providers/app_providers.dart';
import '../../core/providers/service_providers.dart';
import '../../core/providers/storage_providers.dart';
import 'mind_update_download.dart';
import 'mind_update_release.dart';
import 'mind_update_service.dart';

enum MindUpdateStatus {
  idle,
  checking,
  upToDate,
  available,

  /// [MindUpdateState.received] bytes of [MindUpdateState.release] are loaded.
  downloading,

  /// The system asked for the install permission; "Update" again continues.
  needPermission,

  /// The system installer was opened.
  started,
  error,
}

class MindUpdateState {
  const MindUpdateState({
    this.status = MindUpdateStatus.idle,
    this.release,
    this.error,
    this.received = 0,
  });

  final MindUpdateStatus status;

  /// Set when [status] is available, downloading, needPermission or started,
  /// and when a download or install failed ([status] error).
  final MindUpdateRelease? release;

  /// Set when [status] is [MindUpdateStatus.error].
  final MindUpdateError? error;

  /// Bytes received so far while [status] is [MindUpdateStatus.downloading].
  final int received;
}

/// False off Android: nothing is checked and no row is shown.
final mindUpdateSupportedProvider = Provider<bool>((ref) => Platform.isAndroid);

/// `PackageInfo.buildNumber` of the installed app (the `versionCode`).
final mindUpdateInstalledBuildProvider = FutureProvider<String>((ref) async {
  final info = await ref.read(packageInfoProvider.future);
  return info.buildNumber;
});

final mindUpdateServiceProvider = Provider<MindUpdateService>((ref) {
  return MindUpdateService(
    dio: ref.read(dioProvider),
    prefs: ref.read(sharedPreferencesProvider),
  );
});

final mindUpdateDownloaderProvider = Provider<MindUpdateDownloader>((ref) {
  return MindUpdateDownloader(dio: ref.read(dioProvider));
});

final mindUpdateProvider =
    NotifierProvider<MindUpdateNotifier, MindUpdateState>(
      MindUpdateNotifier.new,
    );

/// Smallest step (bytes) between two progress updates of the state.
const _progressStep = 262144;

class MindUpdateNotifier extends Notifier<MindUpdateState> {
  bool _busy = false;
  CancelToken? _token;

  @override
  MindUpdateState build() => const MindUpdateState();

  /// Writes the state unless the container is already gone.
  void _set(MindUpdateState value) {
    if (!ref.mounted) return;
    state = value;
  }

  /// Automatic check at start: only when due, silent on any failure (state
  /// stays idle), never shows "up to date".
  Future<void> checkOnStart() => _run(silent: true);

  /// Check by the button: ignores the 24-hour term, reports every outcome.
  Future<void> checkNow() => _run(silent: false);

  /// "Later" and closing a result: back to idle. Ignored while busy.
  void dismiss() {
    if (_busy) return;
    _set(const MindUpdateState());
  }

  /// "Cancel" during the download: stops it, the partial file is deleted and
  /// the state goes back to available.
  void cancel() {
    _token?.cancel();
  }

  /// "Update": downloads the release of the current state (status available,
  /// needPermission, or error after a failed download), checks the file and
  /// hands it to the system installer. A finished and correct file is not
  /// downloaded again.
  Future<void> download() async {
    if (!ref.read(mindUpdateSupportedProvider)) return;
    if (_busy) return;
    final current = state;
    final release = current.release;
    if (release == null) return;
    if (current.status != MindUpdateStatus.available &&
        current.status != MindUpdateStatus.needPermission &&
        current.status != MindUpdateStatus.error) {
      return;
    }
    final downloader = ref.read(mindUpdateDownloaderProvider);
    final token = CancelToken();
    _token = token;
    _busy = true;
    var reported = 0;
    _set(MindUpdateState(status: MindUpdateStatus.downloading, release: release));
    try {
      final path = await downloader.download(
        release,
        cancelToken: token,
        onProgress: (received) {
          if (received < release.size && received - reported < _progressStep) {
            return;
          }
          reported = received;
          _set(
            MindUpdateState(
              status: MindUpdateStatus.downloading,
              release: release,
              received: received,
            ),
          );
        },
      );
      if (!ref.mounted) return;
      final result = await downloader.install(path, release.size);
      _set(_afterInstall(release, result));
    } on MindUpdateException catch (e) {
      _set(
        e.error == MindUpdateError.cancelled
            ? MindUpdateState(status: MindUpdateStatus.available, release: release)
            : MindUpdateState(
                status: MindUpdateStatus.error,
                release: release,
                error: e.error,
              ),
      );
    } catch (_) {
      _set(
        MindUpdateState(
          status: MindUpdateStatus.error,
          release: release,
          error: MindUpdateError.unknown,
        ),
      );
    } finally {
      _busy = false;
      _token = null;
    }
  }

  MindUpdateState _afterInstall(
    MindUpdateRelease release,
    MindUpdateInstallResult result,
  ) {
    switch (result) {
      case MindUpdateInstallResult.started:
        return MindUpdateState(
          status: MindUpdateStatus.started,
          release: release,
        );
      case MindUpdateInstallResult.needPermission:
        return MindUpdateState(
          status: MindUpdateStatus.needPermission,
          release: release,
        );
      case MindUpdateInstallResult.missing:
        return _installError(release, MindUpdateError.installMissing);
      case MindUpdateInstallResult.badPath:
      case MindUpdateInstallResult.badSize:
      case MindUpdateInstallResult.badPackage:
        return _installError(release, MindUpdateError.installRejected);
      case MindUpdateInstallResult.noHandler:
        return _installError(release, MindUpdateError.noHandler);
      case MindUpdateInstallResult.unavailable:
        return _installError(release, MindUpdateError.installUnavailable);
      case MindUpdateInstallResult.error:
        return _installError(release, MindUpdateError.installError);
    }
  }

  MindUpdateState _installError(MindUpdateRelease release, MindUpdateError error) {
    return MindUpdateState(
      status: MindUpdateStatus.error,
      release: release,
      error: error,
    );
  }

  Future<void> _run({required bool silent}) async {
    if (!ref.read(mindUpdateSupportedProvider)) return;
    if (_busy) return;
    final service = ref.read(mindUpdateServiceProvider);
    if (silent && !service.isDue()) return;
    _busy = true;
    if (!silent) _set(const MindUpdateState(status: MindUpdateStatus.checking));
    try {
      final installed = await ref.read(mindUpdateInstalledBuildProvider.future);
      if (!ref.mounted) return;
      final release = await service.check(installed);
      if (release != null) {
        _set(
          MindUpdateState(status: MindUpdateStatus.available, release: release),
        );
      } else {
        _set(
          silent
              ? const MindUpdateState()
              : const MindUpdateState(status: MindUpdateStatus.upToDate),
        );
      }
    } on MindUpdateException catch (e) {
      _set(
        silent
            ? const MindUpdateState()
            : MindUpdateState(status: MindUpdateStatus.error, error: e.error),
      );
    } catch (_) {
      _set(
        silent
            ? const MindUpdateState()
            : const MindUpdateState(
                status: MindUpdateStatus.error,
                error: MindUpdateError.unknown,
              ),
      );
    } finally {
      _busy = false;
    }
  }
}
