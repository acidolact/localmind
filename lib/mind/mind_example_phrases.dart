import 'package:flutter/material.dart';
import 'package:localmind/l10n/app_localizations.dart';

/// Mind (T49c1): hint with three example phrases on the assistant onboarding
/// step. Pure text from ARB; nothing is stored or sent.
class MindExamplePhrases extends StatelessWidget {
  const MindExamplePhrases({super.key});

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final phrases = [
      l10n.mind_example_phrase_1,
      l10n.mind_example_phrase_2,
      l10n.mind_example_phrase_3,
    ];
    return Padding(
      padding: const EdgeInsets.only(bottom: 16),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.mind_example_phrases_title,
            style: theme.textTheme.titleSmall,
          ),
          const SizedBox(height: 8),
          for (final phrase in phrases)
            Padding(
              padding: const EdgeInsets.only(bottom: 4),
              child: Text('“$phrase”', style: theme.textTheme.bodyMedium),
            ),
        ],
      ),
    );
  }
}
