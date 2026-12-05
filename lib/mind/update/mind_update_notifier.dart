// Mind: update check state (T16a2a). Riverpod without code generation.
// Android only. The UI (T16a2b) watches [mindUpdateProvider].

import 'dart:io';

import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../core/providers/app_providers.dart';
import '../../core/providers/service_providers.dart';
import '../../core/providers/storage_providers.dart';
import 'mind_update_release.dart';
import 'mind_update_service.dart';

enum MindUpdateStatus { idle, checking, upToDate, available, error }

class MindUpdateState {
  const MindUpdateState({
    this.status = MindUpdateStatus.idle,
    this.release,
    this.error,
  });

  final MindUpdateStatus status;

  /// Set when [status] is [MindUpdateStatus.available].
  final MindUpdateRelease? release;

  /// Set when [status] is [MindUpdateStatus.error].
  final MindUpdateError? error;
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

final mindUpdateProvider =
    NotifierProvider<MindUpdateNotifier, MindUpdateState>(
      MindUpdateNotifier.new,
    );

class MindUpdateNotifier extends Notifier<MindUpdateState> {
  bool _busy = false;

  @override
  MindUpdateState build() => const MindUpdateState();

  /// Automatic check at start: only when due, silent on any failure (state
  /// stays idle), never shows "up to date".
  Future<void> checkOnStart() => _run(silent: true);

  /// Check by the button: ignores the 24-hour term, reports every outcome.
  Future<void> checkNow() => _run(silent: false);

  /// "Later" and closing a result: back to idle.
  void dismiss() {
    if (_busy) return;
    state = const MindUpdateState();
  }

  Future<void> _run({required bool silent}) async {
    if (!ref.read(mindUpdateSupportedProvider)) return;
    if (_busy) return;
    final service = ref.read(mindUpdateServiceProvider);
    if (silent && !service.isDue()) return;
    _busy = true;
    if (!silent) state = const MindUpdateState(status: MindUpdateStatus.checking);
    try {
      final installed = await ref.read(mindUpdateInstalledBuildProvider.future);
      final release = await service.check(installed);
      if (release != null) {
        state = MindUpdateState(
          status: MindUpdateStatus.available,
          release: release,
        );
      } else {
        state = silent
            ? const MindUpdateState()
            : const MindUpdateState(status: MindUpdateStatus.upToDate);
      }
    } on MindUpdateException catch (e) {
      state = silent
          ? const MindUpdateState()
          : MindUpdateState(status: MindUpdateStatus.error, error: e.error);
    } catch (_) {
      state = silent
          ? const MindUpdateState()
          : const MindUpdateState(
              status: MindUpdateStatus.error,
              error: MindUpdateError.unknown,
            );
    } finally {
      _busy = false;
    }
  }
}
