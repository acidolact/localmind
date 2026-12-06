import 'tools/tool_definition.dart';

/// The state tool of the phone (T56a): battery, free storage and memory, the
/// network, and whether Wi-Fi and Bluetooth are on. Kotlin reads them
/// (`dev/ustno/mind/tools/MindStateTools.kt`); this file only checks the
/// arguments, lists the tool for the model and tells which tool is private.
/// The answer is private (D21): only LM Studio and the phone's own model get
/// the tool, see `mind_tool_policy.dart`.
const mindDeviceStateTool = 'device_state';

const mindStateToolNames = {mindDeviceStateTool};

/// What the model may ask for. `all` is the default.
const mindStateKinds = [
  'all',
  'battery',
  'storage',
  'ram',
  'network',
  'wifi',
  'bluetooth',
];

bool mindIsStateTool(String name) => mindStateToolNames.contains(name);

/// [tools] without the built-in state tool (an MCP tool of the same name
/// stays).
List<ToolDefinition> mindWithoutStateTools(List<ToolDefinition> tools) => [
  for (final tool in tools)
    if (!(tool.providerType == ToolProviderType.builtIn &&
        mindIsStateTool(tool.name)))
      tool,
];

/// The arguments of one state call after checking: [args] when [error] is
/// null, else [error] is a sentence for the model.
class MindStateArgs {
  const MindStateArgs.ok(this.args) : error = null;
  const MindStateArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `what`.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool]. A missing or
/// blank `what` means `all`. The rules are those of `MindStatePlans.plan`.
MindStateArgs mindParseStateArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindDeviceStateTool) {
    return const MindStateArgs.bad('Unknown tool.');
  }
  final raw = args['what'];
  if (raw == null) return const MindStateArgs.ok({'what': 'all'});
  final what = raw is String ? raw.trim().toLowerCase() : null;
  if (what == null) {
    return const MindStateArgs.bad(
      'what must be one of: all, battery, storage, ram, network, wifi, '
      'bluetooth.',
    );
  }
  if (what.isEmpty) return const MindStateArgs.ok({'what': 'all'});
  if (!mindStateKinds.contains(what)) {
    return const MindStateArgs.bad(
      'what must be one of: all, battery, storage, ram, network, wifi, '
      'bluetooth.',
    );
  }
  return MindStateArgs.ok({'what': what});
}

/// The state tool as the model sees it.
const mindStateToolDefinitions = [
  ToolDefinition(
    name: mindDeviceStateTool,
    description:
        'Read the state of the phone: the battery level and whether it is '
        'charging, the free storage, the free memory (RAM), the network '
        '(connected or not, Wi-Fi or mobile data), and whether Wi-Fi and '
        'Bluetooth are on. It only reads: it cannot switch anything. Call '
        'it when the user asks about the phone state or needs it to answer. '
        'Do not ask for confirmation. The answer is private: do not use it '
        'in web searches unless the user asks.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'what': {
          'type': 'string',
          'enum': [
            'all',
            'battery',
            'storage',
            'ram',
            'network',
            'wifi',
            'bluetooth',
          ],
          'description':
              'What to read. Leave out or use all for everything. storage is '
              'the free space for files, ram is the working memory.',
        },
      },
    },
    providerType: ToolProviderType.builtIn,
  ),
];
