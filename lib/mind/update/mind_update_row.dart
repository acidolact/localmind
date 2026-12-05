// Mind: "Check for updates" row of the settings "About" section (T16a2d). It
// starts a manual check and opens the update dialog; all work is done by
// [MindUpdateNotifier].

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:hugeicons/hugeicons.dart';
import 'package:localmind/l10n/app_localizations.dart';

import 'mind_update_dialogs.dart';
import 'mind_update_notifier.dart';

/// False off Android: the row is not shown there.
bool mindUpdateRowVisible(WidgetRef ref) {
  return ref.watch(mindUpdateSupportedProvider);
}

class MindUpdateRow extends ConsumerWidget {
  const MindUpdateRow({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final muted = theme.colorScheme.onSurfaceVariant;
    return InkWell(
      onTap: () {
        // checkNow() sets the "checking" state before its first await, so
        // the dialog opens already showing it.
        unawaited(ref.read(mindUpdateProvider.notifier).checkNow());
        unawaited(showMindUpdateDialog(context));
      },
      child: ConstrainedBox(
        constraints: const BoxConstraints(minHeight: 52),
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
          child: Row(
            children: [
              HugeIcon(
                icon: HugeIcons.strokeRoundedRefresh,
                size: 20,
                color: theme.colorScheme.onSurface,
              ),
              const SizedBox(width: 12),
              Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(l10n.mind_update_check, style: theme.textTheme.bodyLarge),
                    Text(
                      l10n.mind_update_check_hint,
                      style: theme.textTheme.bodySmall?.copyWith(color: muted),
                    ),
                  ],
                ),
              ),
              HugeIcon(
                icon: HugeIcons.strokeRoundedArrowRight01,
                size: 16,
                color: muted,
              ),
            ],
          ),
        ),
      ),
    );
  }
}
