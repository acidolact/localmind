import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../../../core/providers/storage_providers.dart';
import '../../../l10n/app_localizations.dart';

/// Mind (T64e): the key of the "Close the panel after an action" switch. The
/// Kotlin panel reads the same value from the Flutter preferences file
/// (`FlutterSharedPreferences`, key `flutter.mindPanelAutoClose`).
const mindPanelAutoCloseKey = 'mindPanelAutoClose';

/// The saved switch; on when nothing is saved or reading fails.
bool mindReadPanelAutoClose(SharedPreferences prefs) {
  try {
    return prefs.getBool(mindPanelAutoCloseKey) ?? true;
  } catch (_) {
    return true;
  }
}

/// Mind (T64e): the row of the assistant section that keeps the quick-question
/// panel open or lets it close by itself after a command with no text answer.
class MindAutoCloseSetting extends ConsumerStatefulWidget {
  const MindAutoCloseSetting({super.key});

  @override
  ConsumerState<MindAutoCloseSetting> createState() =>
      _MindAutoCloseSettingState();
}

class _MindAutoCloseSettingState extends ConsumerState<MindAutoCloseSetting> {
  late bool _value = mindReadPanelAutoClose(
    ref.read(sharedPreferencesProvider),
  );

  Future<void> _change(bool next) async {
    final prefs = ref.read(sharedPreferencesProvider);
    setState(() => _value = next);
    await prefs.setBool(mindPanelAutoCloseKey, next);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    return SwitchListTile(
      title: Text(l10n.mind_autoclose_title),
      subtitle: Text(l10n.mind_autoclose_hint),
      value: _value,
      onChanged: _change,
    );
  }
}
