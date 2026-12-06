import 'dart:convert';

import '../../../core/models/enums.dart';
// Mind: MCP without asking (T36).
import '../../../core/utils/mind_mcp_auto.dart';
import 'chat_service.dart' show ToolCallData;
import 'mind_android_tools.dart';
// Mind: the message tools (T32d).
import 'mind_message_tools.dart';
// Mind: the reminder and note tools (T53d).
import 'mind_note_tools.dart';
import 'mind_reminder_tools.dart';
// Mind: device_state (T56a).
import 'mind_state_tools.dart';
// Mind: app_usage (T56a2).
import 'mind_usage_tools.dart';
// Mind: clipboard_read and clipboard_write (T56c).
import 'mind_clipboard_tools.dart';
// Mind: find_file (T56d).
import 'mind_file_tools.dart';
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
    // Mind: the phone tools (T28) go with the web tools.
    return offer
        ? all.where((t) => _isOwnWebTool(t) || _isOwnAndroidTool(t)).toList()
        : const [];
  }
  // Other servers keep getting every tool. Mind: except the message tools
  // (T32d), which only LM Studio and the phone's own model may have.
  if (serverType != ServerType.lmStudio) {
    // Mind: the state tool (T56a) is private too: same servers as the message tools.
    return mindMayOfferMessageTools(serverType)
        ? all
        // Mind: the note tools (T53d) are private too.
        : mindWithoutNoteTools(
            // Mind: the file tools (T56d) are private too.
            mindWithoutFileTools(
              mindWithoutClipboardRead(
                // Mind: the usage tool (T56a2) is private too.
                mindWithoutUsageTools(
                  mindWithoutStateTools(mindWithoutMessageTools(all)),
                ),
              ),
            ),
          );
  }
  return _withoutDisallowedMcpTools(all, integrations);
}

/// The built-in web tools. An MCP server may use the same names, so the
/// provider type is checked too.
bool _isOwnWebTool(ToolDefinition tool) =>
    tool.providerType == ToolProviderType.builtIn &&
    (tool.name == WebToolProvider.searchTool ||
        tool.name == WebToolProvider.fetchTool);

/// The built-in phone tools (T28): alarm, timer, map. An MCP tool of the same
/// name is not one of them.
bool _isOwnAndroidTool(ToolDefinition tool) =>
    tool.providerType == ToolProviderType.builtIn &&
    mindIsAndroidToolName(tool.name);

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
  // Mind: a message tool call from a server that may not have them is dropped
  // (T32d), so `read_messages` never runs for it.
  if (mindIsMessageTool(call.tool) && !mindMayOfferMessageTools(serverType)) {
    return false;
  }
  // Mind: the same for the state tool (T56a).
  if (mindIsStateTool(call.tool) && !mindMayOfferMessageTools(serverType)) {
    return false;
  }
  // Mind: and for the usage tool (T56a2).
  if (mindIsUsageTool(call.tool) && !mindMayOfferMessageTools(serverType)) {
    return false;
  }
  // Mind: and for reading the clipboard (T56c).
  if (mindIsClipboardReadTool(call.tool) &&
      !mindMayOfferClipboardRead(serverType)) {
    return false;
  }
  // Mind: and for the file search (T56d).
  if (mindIsFileTool(call.tool) && !mindMayOfferFileTools(serverType)) {
    return false;
  }
  // Mind: and for the note tools (T53d).
  if (mindIsNoteTool(call.tool) && !mindMayOfferMessageTools(serverType)) {
    return false;
  }
  if (serverType != ServerType.lmStudio || call.output != null) return true;
  return offered.any((tool) => tool.name == call.tool);
}

/// How many rounds of tool calls one reply may use. After the last round the
/// model is offered no tools, so it has to answer in text.
const mindMaxToolRounds = 4;

/// [tools] without the built-in web tools (an MCP tool of the same name stays).
/// Used for a turn on which the person switched web search off.
List<ToolDefinition> mindWithoutOwnWebTools(List<ToolDefinition> tools) => [
  for (final tool in tools)
    if (!_isOwnWebTool(tool)) tool,
];

/// The turn instruction of a turn with web search on and a model that calls
/// tools.
const mindSearchHint =
    'Search the web before answering if the answer depends on current facts.';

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

final _addressPattern = RegExp(r'''https?://[^\s<>"'`]+''');
const _addressTail = '.,;:!?)]}';

/// The web addresses in [text], without punctuation at their end.
Set<String> mindFindAddresses(String text) {
  final found = <String>{};
  for (final match in _addressPattern.allMatches(text)) {
    var address = match.group(0)!;
    while (address.isNotEmpty &&
        _addressTail.contains(address[address.length - 1])) {
      address = address.substring(0, address.length - 1);
    }
    if (address.isNotEmpty) found.add(address);
  }
  return found;
}

/// Whether the app runs a call without asking the user. Only the built-in
/// web tools qualify, and only on a turn without `confirmSearch`: a search
/// always, a page read only for an address that is word for word in the
/// user's message or in the results of a search of this reply. [definition]
/// is the tool as the registry lists it, so an MCP tool of the same name
/// does not qualify.
bool mindRunsWithoutAsking({
  required String toolName,
  required Map<String, dynamic> arguments,
  required ToolDefinition? definition,
  required bool confirmSearch,
  required String userMessage,
  required String searchResults,
  MindMcpAuto mcpAuto = MindMcpAuto.none,
}) {
  // Mind: a phone tool (T28) asks the person, except `next_alarm`, which only
  // reads, and a call with wrong arguments: it does nothing and only returns
  // the error to the model, so the person is not asked about it.
  if (definition != null && _isOwnAndroidTool(definition)) {
    // Mind: `read_messages` (T32d) only reads, so it does not ask either.
    return toolName == mindNextAlarmTool ||
        mindReadsMessageTexts(toolName) ||
        // Mind: device_state (T56a) only reads and needs no permission.
        mindIsStateTool(toolName) ||
        // Mind: app_usage (T56a2) only reads; the access screen opens by itself.
        mindIsUsageTool(toolName) ||
        // Mind: list_reminders and list_notes (T53d) only read.
        toolName == mindListRemindersTool ||
        toolName == mindListNotesTool ||
        mindParseAndroidArgs(toolName, arguments).error != null;
  }
  // Mind (T36): an MCP tool runs without asking when the person allowed its
  // server (or all servers) in the settings. A name of a phone or message
  // tool never takes this path, even for an MCP tool.
  if (definition != null &&
      definition.providerType == ToolProviderType.mcp &&
      !mindIsAndroidToolName(toolName) &&
      mcpAuto.allows(definition.providerRef)) {
    return true;
  }
  if (confirmSearch) return false;
  if (definition == null ||
      definition.providerType != ToolProviderType.builtIn) {
    return false;
  }
  if (toolName == WebToolProvider.searchTool) return true;
  if (toolName != WebToolProvider.fetchTool) return false;
  final url = arguments['url'];
  if (url is! String) return false;
  return mindFindAddresses(userMessage).contains(url) ||
      mindFindAddresses(searchResults).contains(url);
}

/// [known] plus the results of the completed built-in searches in [events].
String mindAddSearchResults(String known, List<ToolEvent> events) {
  final buffer = StringBuffer(known);
  for (final event in events) {
    if (event.status == ToolEventStatus.completed &&
        event.toolName == WebToolProvider.searchTool &&
        event.providerType == ToolProviderType.builtIn &&
        event.result != null) {
      buffer
        ..write('\n')
        ..write(event.result);
    }
  }
  return buffer.toString();
}
