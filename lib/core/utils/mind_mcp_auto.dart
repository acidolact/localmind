import 'package:shared_preferences/shared_preferences.dart';

/// Mind (T36): which MCP tool calls run without asking the person. Stored by
/// the settings row (`MindMcpAutoSetting`), read by the chat when a tool call
/// needs approval. Off by default.
const mindMcpAutoAllKey = 'mindMcpAutoAll';
const mindMcpAutoServersKey = 'mindMcpAutoServers';

/// The saved choice: every MCP server, or only the listed server labels.
class MindMcpAuto {
  const MindMcpAuto({this.all = false, this.servers = const {}});

  final bool all;
  final Set<String> servers;

  static const none = MindMcpAuto();

  /// Whether a call to a tool of the MCP server [label] runs without asking.
  bool allows(String? label) =>
      all || (label != null && servers.contains(label));

  MindMcpAuto copyWith({bool? all, Set<String>? servers}) =>
      MindMcpAuto(all: all ?? this.all, servers: servers ?? this.servers);
}

/// The saved choice from [prefs] as they are in memory; any failure gives
/// [MindMcpAuto.none].
MindMcpAuto mindReadMcpAuto(SharedPreferences prefs) {
  try {
    return MindMcpAuto(
      all: prefs.getBool(mindMcpAutoAllKey) ?? false,
      servers: (prefs.getStringList(mindMcpAutoServersKey) ?? const <String>[])
          .toSet(),
    );
  } catch (_) {
    return MindMcpAuto.none;
  }
}

/// Like [mindReadMcpAuto], but reloads the stored values first: the panel may
/// run in another engine than the settings screen. Any failure gives
/// [MindMcpAuto.none].
Future<MindMcpAuto> mindLoadMcpAuto(SharedPreferences prefs) async {
  try {
    await prefs.reload();
  } catch (_) {
    return MindMcpAuto.none;
  }
  return mindReadMcpAuto(prefs);
}

/// Saves [value].
Future<void> mindWriteMcpAuto(
  SharedPreferences prefs,
  MindMcpAuto value,
) async {
  await prefs.setBool(mindMcpAutoAllKey, value.all);
  await prefs.setStringList(
    mindMcpAutoServersKey,
    value.servers.toList()..sort(),
  );
}
