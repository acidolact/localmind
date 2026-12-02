import 'dart:convert';

import '../../../core/models/enums.dart';
import 'chat_service.dart' show ToolCallData;
import 'models/mcp_integration.dart';
import 'tools/tool_definition.dart';
import 'tools/tool_event.dart';
import 'tools/web/web_tool_provider.dart';

/// Whether the web tools may be offered although MCP is off in the chat: only
/// to LM Studio models that were trained for tool use.
bool mindMayOfferWebTools({
  required ServerType serverType,
  required bool modelSupportsToolUse,
}) => serverType == ServerType.lmStudio && modelSupportsToolUse;

/// The tools one chat turn offers, picked from everything the registry lists.
List<ToolDefinition> mindSelectTools(
  List<ToolDefinition> all, {
  required bool mcpEnabled,
  required ServerType serverType,
  required bool modelSupportsToolUse,
  List<McpIntegration> integrations = const [],
}) {
  if (!mcpEnabled) {
    final offer = mindMayOfferWebTools(
      serverType: serverType,
      modelSupportsToolUse: modelSupportsToolUse,
    );
    return offer ? all.where(_isOwnWebTool).toList() : const [];
  }
  // Other servers keep getting every tool.
  if (serverType != ServerType.lmStudio) return all;
  return _withoutDisallowedMcpTools(all, integrations);
}

/// The built-in web tools. An MCP server may use the same names, so the
/// provider type is checked too.
bool _isOwnWebTool(ToolDefinition tool) =>
    tool.providerType == ToolProviderType.builtIn &&
    (tool.name == WebToolProvider.searchTool ||
        tool.name == WebToolProvider.fetchTool);

/// Applies `allowed_tools` of temporary MCP integrations, which LM Studio
/// itself only enforces on its native endpoint.
List<ToolDefinition> _withoutDisallowedMcpTools(
  List<ToolDefinition> all,
  List<McpIntegration> integrations,
) {
  bool isAllowed(ToolDefinition tool) => integrations
      .where(
        (i) =>
            i.enabled &&
            i.type == McpIntegrationType.ephemeralMcp &&
            i.serverLabel == tool.providerRef,
      )
      .every((i) => i.allowedTools?.contains(tool.name) ?? true);

  // A call by name runs on the first MCP server that lists it, so that server
  // decides for every MCP tool of the same name.
  final decisions = <String, bool>{};
  return [
    for (final tool in all)
      if (tool.providerType != ToolProviderType.mcp ||
          decisions.putIfAbsent(tool.name, () => isAllowed(tool)))
        tool,
  ];
}

/// Whether the app acts on a tool call from the reply. With MCP off, a turn
/// that offered nothing ignores every call. On LM Studio a call left for the
/// app to run must name an offered tool; a call LM Studio ran itself is kept.
bool mindKeepsToolCall(
  ToolCallData call, {
  required ServerType serverType,
  required bool mcpEnabled,
  required List<ToolDefinition> offered,
}) {
  if (!mcpEnabled && offered.isEmpty) return false;
  if (serverType != ServerType.lmStudio || call.output != null) return true;
  return offered.any((tool) => tool.name == call.tool);
}

/// How many rounds of tool calls one reply may use. After the last round the
/// model is offered no tools, so it has to answer in text.
const mindMaxToolRounds = 4;

/// Whether a request that follows [toolRound] finished rounds still offers
/// tools.
bool mindOffersTools(int toolRound) => toolRound < mindMaxToolRounds;

/// The calls of one reply the app acts on, without repeats. A call without a
/// result runs once per name and arguments, so two searches with different
/// queries both run. Calls that carry a result (LM Studio ran them itself and
/// may report one call more than once) collapse by name, the last report wins,
/// and a call without a result of the same name is the same call and dropped.
List<ToolCallData> mindUniqueToolCalls(List<ToolCallData> calls) {
  final reported = <String, ToolCallData>{
    for (final call in calls)
      if (call.output != null) call.tool: call,
  };
  final own = <String, ToolCallData>{};
  for (final call in calls) {
    if (call.output != null || reported.containsKey(call.tool)) continue;
    own.putIfAbsent('${call.tool}\n${jsonEncode(call.arguments)}', () => call);
  }
  return [...reported.values, ...own.values];
}

/// Whether [event] ends a call in a way the model is told about: a result, an
/// error, or a refusal.
bool mindIsToolAnswer(ToolEvent event) =>
    event.status == ToolEventStatus.completed ||
    event.status == ToolEventStatus.failed ||
    event.status == ToolEventStatus.rejected;
