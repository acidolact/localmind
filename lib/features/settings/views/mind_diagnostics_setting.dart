import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/services/android_assistant_service.dart';

/// Mind (T48b): the single "Diagnostics" row at the bottom of the assistant
/// section. It holds the assistant log (dialog) and the panel diagnostics
/// screen. Texts are in code, not in ARB, like the other Mind rows.
class MindDiagnosticsSetting extends ConsumerWidget {
  const MindDiagnosticsSetting({super.key});

  Future<void> _showLog(BuildContext context, WidgetRef ref, bool ru) async {
    final log = await ref.read(androidAssistantServiceProvider).getLog();
    if (!context.mounted) return;
    await showDialog<void>(
      context: context,
      builder: (dialogContext) => AlertDialog(
        title: Text(ru ? 'Лог помощника' : 'Assistant log'),
        content: SizedBox(
          width: double.maxFinite,
          height: 360,
          child: SingleChildScrollView(
            child: SelectableText(
              log.isEmpty ? (ru ? 'Записей пока нет.' : 'No entries yet.') : log,
              style: const TextStyle(fontFamily: 'monospace', fontSize: 12),
            ),
          ),
        ),
        actions: [
          TextButton(
            onPressed: () => Clipboard.setData(ClipboardData(text: log)),
            child: Text(ru ? 'Копировать' : 'Copy'),
          ),
          TextButton(
            onPressed: () => Navigator.of(dialogContext).pop(),
            child: Text(ru ? 'Закрыть' : 'Close'),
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
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            ru ? 'Диагностика' : 'Diagnostics',
            style: theme.textTheme.bodyLarge,
          ),
          const SizedBox(height: 2),
          Text(
            ru
                ? 'Если помощник или панель работают не так'
                : 'If the assistant or the panel misbehave',
            style: theme.textTheme.bodySmall,
          ),
          const SizedBox(height: 8),
          Wrap(
            spacing: 8,
            runSpacing: 4,
            children: [
              OutlinedButton(
                onPressed: () => _showLog(context, ref, ru),
                child: Text(ru ? 'Лог помощника' : 'Assistant log'),
              ),
              OutlinedButton(
                onPressed: () => _openPanelDiagnostics(ref),
                child: Text(ru ? 'Диагностика панели' : 'Panel diagnostics'),
              ),
            ],
          ),
        ],
      ),
    );
  }
}
