import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/providers/app_providers.dart';
import '../../../core/providers/storage_providers.dart';
import '../../../core/utils/mind_mcp_auto.dart';
import '../../../l10n/app_localizations.dart';
import '../../chat/data/models/mcp_integration.dart';

/// Mind (T36): the block of the assistant section that lets MCP tools run
/// without asking, for all servers or for each saved server. Texts come from
/// the ARB files.
class MindMcpAutoSetting extends ConsumerStatefulWidget {
  const MindMcpAutoSetting({super.key});

  @override
  ConsumerState<MindMcpAutoSetting> createState() => _MindMcpAutoSettingState();
}

class _MindMcpAutoSettingState extends ConsumerState<MindMcpAutoSetting> {
  late MindMcpAuto _value = mindReadMcpAuto(
    ref.read(sharedPreferencesProvider),
  );

  Future<void> _save(MindMcpAuto next) async {
    final prefs = ref.read(sharedPreferencesProvider);
    setState(() => _value = next);
    await mindWriteMcpAuto(prefs, next);
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final saved = ref.watch(settingsProvider).savedMcpIntegrations;
    final labels = <String>{
      for (final i in saved)
        if (i.type == McpIntegrationType.ephemeralMcp &&
            i.serverLabel != null &&
            i.serverLabel!.isNotEmpty)
          i.serverLabel!,
      ..._value.servers,
    }.toList()..sort();
    return Column(
      children: [
        SwitchListTile(
          title: Text(l10n.mind_mcp_auto_title),
          subtitle: Text(l10n.mind_mcp_auto_hint),
          value: _value.all,
          onChanged: (v) => _save(_value.copyWith(all: v)),
        ),
        if (!_value.all)
          for (final label in labels)
            SwitchListTile(
              title: Text(label),
              subtitle: Text(l10n.mind_mcp_auto_server_hint),
              value: _value.servers.contains(label),
              onChanged: (v) => _save(
                _value.copyWith(
                  servers: {
                    for (final s in _value.servers)
                      if (s != label) s,
                    if (v) label,
                  },
                ),
              ),
            ),
      ],
    );
  }
}
