import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/providers/app_providers.dart';
import '../../../core/providers/storage_providers.dart';
import '../../../core/utils/mind_mcp_auto.dart';
import '../../chat/data/models/mcp_integration.dart';

/// Mind (T36): the block of the assistant section that lets MCP tools run
/// without asking, for all servers or for each saved server. Texts are in
/// code, not in ARB, like the map app row.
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
    final ru = Localizations.localeOf(context).languageCode == 'ru';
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
          title: Text(
            ru ? 'Вызывать MCP без вопроса' : 'Call MCP without asking',
          ),
          subtitle: Text(
            ru
                ? 'Для всех серверов: инструменты запускаются сразу, без '
                      'вашего подтверждения. Сообщения и инструменты '
                      'телефона всегда спрашивают.'
                : 'For all servers: tools run right away, without your '
                      'confirmation. Messages and phone tools always ask.',
          ),
          value: _value.all,
          onChanged: (v) => _save(_value.copyWith(all: v)),
        ),
        if (!_value.all)
          for (final label in labels)
            SwitchListTile(
              title: Text(label),
              subtitle: Text(
                ru
                    ? 'Без вопроса для этого сервера'
                    : 'Without asking for this server',
              ),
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
