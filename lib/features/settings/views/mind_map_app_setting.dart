import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/providers/storage_providers.dart';
import '../../../core/utils/mind_map_app.dart';
import '../../../l10n/app_localizations.dart';

String _mapAppLabel(AppLocalizations l10n, String id) {
  switch (id) {
    case mindMapAppAuto:
      return l10n.mind_map_app_auto;
    case mindMapAppYandex:
      return l10n.mind_map_app_yandex;
    case mindMapApp2gis:
      return l10n.mind_map_app_2gis;
    case mindMapAppOther:
      return l10n.mind_map_app_other;
    default:
      return id;
  }
}

/// Mind (T33): the row of the assistant section that picks the map app for
/// "show on the map" and "build a route". Texts come from the ARB files.
class MindMapAppSetting extends ConsumerStatefulWidget {
  const MindMapAppSetting({super.key});

  @override
  ConsumerState<MindMapAppSetting> createState() => _MindMapAppSettingState();
}

class _MindMapAppSettingState extends ConsumerState<MindMapAppSetting> {
  late String _value = mindMapAppFrom(
    ref.read(sharedPreferencesProvider).getString(mindMapAppKey),
  );

  Future<void> _change(String? next) async {
    if (next == null) return;
    final prefs = ref.read(sharedPreferencesProvider);
    setState(() => _value = next);
    await mindWriteMapApp(prefs, next);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Row(
        children: [
          Expanded(
            flex: 5,
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(l10n.mind_map_app_title, style: theme.textTheme.bodyLarge),
                const SizedBox(height: 2),
                Text(l10n.mind_map_app_hint, style: theme.textTheme.bodySmall),
              ],
            ),
          ),
          const SizedBox(width: 12),
          Flexible(
            flex: 4,
            child: DropdownButtonHideUnderline(
              child: DropdownButton<String>(
                value: _value,
                isExpanded: true,
                onChanged: _change,
                items: [
                  for (final id in mindMapApps)
                    DropdownMenuItem<String>(
                      value: id,
                      child: Text(
                        _mapAppLabel(l10n, id),
                        overflow: TextOverflow.ellipsis,
                      ),
                    ),
                ],
              ),
            ),
          ),
        ],
      ),
    );
  }
}
