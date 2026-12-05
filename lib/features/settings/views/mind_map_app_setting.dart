import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/providers/storage_providers.dart';
import '../../../core/utils/mind_map_app.dart';

const _enLabels = {
  mindMapAppAuto: 'Automatic',
  mindMapAppYandex: 'Yandex Maps',
  mindMapApp2gis: '2GIS',
  mindMapAppOther: 'Other (any map app)',
};

const _ruLabels = {
  mindMapAppAuto: 'Автоматически',
  mindMapAppYandex: 'Яндекс Карты',
  mindMapApp2gis: '2ГИС',
  mindMapAppOther: 'Другое (любая карта)',
};

/// Mind (T33): the row of the assistant section that picks the map app for
/// "show on the map" and "build a route". Texts are in code, not in ARB, so
/// no generated localization file has to change.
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
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final labels = ru ? _ruLabels : _enLabels;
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
                Text(
                  ru ? 'Приложение карт' : 'Map app',
                  style: theme.textTheme.bodyLarge,
                ),
                const SizedBox(height: 2),
                Text(
                  ru
                      ? 'Для мест и маршрутов из панели'
                      : 'For places and routes asked in the panel',
                  style: theme.textTheme.bodySmall,
                ),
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
                        labels[id] ?? id,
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
