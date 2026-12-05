import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/services/android_assistant_service.dart';
import '../../../l10n/app_localizations.dart';

/// Mind (T48b): the single "Diagnostics" row at the bottom of the assistant
/// section. It holds the assistant log (dialog) and the panel diagnostics
/// screen. Texts come from the ARB files.
class MindDiagnosticsSetting extends ConsumerWidget {
  const MindDiagnosticsSetting({super.key});

  Future<void> _showLog(
    BuildContext context,
    WidgetRef ref,
    AppLocalizations l10n,
  ) async {
    final log = await ref.read(androidAssistantServiceProvider).getLog();
    if (!context.mounted) return;
    await showDialog<void>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: Text(l10n.mind_diag_log),
        content: SizedBox(
          width: double.maxFinite,
          height: 360,
          child: SingleChildScrollView(
            child: SelectableText(
              log.isEmpty ? l10n.mind_diag_log_empty : log,
              style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Clipboard.setData(ClipboardData(text: log)),
            child: Text(l10n.mind_diag_copy),
          ),
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(),
            child: Text(l10n.mind_diag_close),
          ),
        ],
      ),
    );
  }

  Future<void> _openPanelDiagnostics(WidgetRef ref) async {
    try {
      await ref.read(androidAssistantServiceProvider).openDiagnostics();
    } on PlatformException {
      // The screen is not available: nothing to show, nothing to log.
    }
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(l10n.mind_diag_title, style: theme.textTheme.bodyLarge),
          const SizedBox(height: 2),
          Text(l10n.mind_diag_hint, style: theme.textTheme.bodySmall),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 4,
            children: [
              OutlinedButton(
                onPressed: () => _showLog(context, ref, l10n),
                child: Text(l10n.mind_diag_log),
              ),
              OutlinedButton(
                onPressed: () => _openPanelDiagnostics(ref),
                child: Text(l10n.mind_diag_panel),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
