// Mind: dialog of the GitHub update (T16a2b). It only shows the state of
// [mindUpdateProvider]; all work is done by [MindUpdateNotifier].

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:localmind/l10n/app_localizations.dart';

import 'mind_update_notifier.dart';
import 'mind_update_release.dart';
import 'mind_update_service.dart';

/// Opens the update dialog. It stays open until a button closes it.
Future<void> showMindUpdateDialog(BuildContext context) {
  return showDialog<void>(
    context: context,
    barrierDismissible: false,
    builder: (_) => const MindUpdateDialog(),
  );
}

/// Megabytes with one decimal, for example `10.0`.
String mindUpdateMb(int bytes) => (bytes / 1048576).toStringAsFixed(1);

/// Text for a failed check, download or install.
String mindUpdateErrorText(AppLocalizations l10n, MindUpdateError? error) {
  switch (error) {
    case MindUpdateError.network:
      return l10n.mind_update_err_network;
    case MindUpdateError.rateLimited:
      return l10n.mind_update_err_rate_limited;
    case MindUpdateError.http:
    case MindUpdateError.badResponse:
      return l10n.mind_update_err_server;
    case MindUpdateError.badFile:
      return l10n.mind_update_err_bad_file;
    case MindUpdateError.storage:
      return l10n.mind_update_err_storage;
    case MindUpdateError.installMissing:
      return l10n.mind_update_err_missing;
    case MindUpdateError.installRejected:
      return l10n.mind_update_err_rejected;
    case MindUpdateError.noHandler:
      return l10n.mind_update_err_no_handler;
    case MindUpdateError.installUnavailable:
      return l10n.mind_update_err_unavailable;
    case MindUpdateError.installError:
      return l10n.mind_update_err_install;
    case MindUpdateError.unknown:
    case MindUpdateError.cancelled:
    case null:
      return l10n.mind_update_err_unknown;
  }
}

class MindUpdateDialog extends ConsumerWidget {
  const MindUpdateDialog({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context)!;
    final state = ref.watch(mindUpdateProvider);
    final notifier = ref.read(mindUpdateProvider.notifier);
    ref.listen<MindUpdateState>(mindUpdateProvider, (_, next) {
      if (next.status == MindUpdateStatus.started && context.mounted) {
        Navigator.of(context).pop();
      }
    });
    final release = state.release;
    final title =
        release != null &&
            (state.status == MindUpdateStatus.available ||
                state.status == MindUpdateStatus.downloading ||
                state.status == MindUpdateStatus.needPermission)
        ? l10n.mind_update_title_available(release.name)
        : l10n.mind_update_title;
    void close() {
      notifier.dismiss();
      Navigator.of(context).pop();
    }

    final closeButton = TextButton(
      onPressed: close,
      child: Text(l10n.mind_update_close),
    );
    final updateButton = FilledButton(
      onPressed: () => unawaited(notifier.download()),
      child: Text(l10n.mind_update_update),
    );
    final List<Widget> actions;
    switch (state.status) {
      case MindUpdateStatus.available:
      case MindUpdateStatus.needPermission:
        actions = [
          TextButton(onPressed: close, child: Text(l10n.mind_update_later)),
          updateButton,
        ];
      case MindUpdateStatus.downloading:
        actions = [
          TextButton(
            onPressed: notifier.cancel,
            child: Text(l10n.mind_update_cancel),
          ),
        ];
      case MindUpdateStatus.error:
        actions = [
          closeButton,
          if (release != null)
            FilledButton(
              onPressed: () => unawaited(notifier.download()),
              child: Text(l10n.mind_update_retry),
            ),
        ];
      case MindUpdateStatus.idle:
      case MindUpdateStatus.checking:
      case MindUpdateStatus.upToDate:
      case MindUpdateStatus.started:
        actions = [closeButton];
    }
    return AlertDialog(
      scrollable: true,
      title: Text(title),
      content: _MindUpdateBody(state: state),
      actions: actions,
    );
  }
}

class _MindUpdateBody extends StatelessWidget {
  const _MindUpdateBody({required this.state});

  final MindUpdateState state;

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final style = Theme.of(context).textTheme;
    final release = state.release;
    switch (state.status) {
      case MindUpdateStatus.checking:
        return Row(
          children: [
            const SizedBox(
              width: 20,
              height: 20,
              child: CircularProgressIndicator(strokeWidth: 2),
            ),
            const SizedBox(width: 12),
            Expanded(child: Text(l10n.mind_update_checking)),
          ],
        );
      case MindUpdateStatus.upToDate:
        return Text(l10n.mind_update_up_to_date);
      case MindUpdateStatus.available:
      case MindUpdateStatus.needPermission:
        if (release == null) return const SizedBox.shrink();
        final notes = mindUpdateNotes(release.notes);
        return Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (state.status == MindUpdateStatus.needPermission) ...[
              Text(l10n.mind_update_need_permission),
              const SizedBox(height: 8),
            ],
            Text(l10n.mind_update_size(mindUpdateMb(release.size))),
            if (notes.isNotEmpty) ...[
              const SizedBox(height: 12),
              Text(l10n.mind_update_notes, style: style.titleSmall),
              const SizedBox(height: 4),
              Text(notes),
            ],
          ],
        );
      case MindUpdateStatus.downloading:
        if (release == null) return const SizedBox.shrink();
        final total = release.size;
        return Column(
          mainAxisSize: MainAxisSize.min,
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            Text(l10n.mind_update_downloading),
            const SizedBox(height: 8),
            LinearProgressIndicator(
              value: total > 0 ? (state.received / total).clamp(0.0, 1.0) : null,
            ),
            const SizedBox(height: 4),
            Text(
              l10n.mind_update_progress(
                mindUpdateMb(state.received),
                mindUpdateMb(total),
              ),
              style: style.bodySmall,
            ),
          ],
        );
      case MindUpdateStatus.error:
        return Text(mindUpdateErrorText(l10n, state.error));
      case MindUpdateStatus.idle:
      case MindUpdateStatus.started:
        return const SizedBox.shrink();
    }
  }
}
