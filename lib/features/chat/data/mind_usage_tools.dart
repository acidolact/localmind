import 'tools/tool_definition.dart';

/// The usage tool of the phone (T56a2): which apps were in the foreground the
/// longest today or over the last week. Android gives an app no battery
/// numbers per app, so this is screen time, not battery use. Kotlin reads it
/// (`dev/ustno/mind/tools/MindUsageTools.kt`) and needs the special access
/// "Usage access"; this file only checks the arguments, lists the tool for the
/// model and tells which tool is private. The answer is private (D21): only
/// LM Studio and the phone's own model get the tool, see
/// `mind_tool_policy.dart`.
const mindAppUsageTool = 'app_usage';

const mindUsageToolNames = {mindAppUsageTool};

/// The periods the model may ask for. `today` is the default.
const mindUsagePeriods = ['today', 'week'];

const mindUsageDefaultLimit = 5;
const mindUsageMaxLimit = 10;

bool mindIsUsageTool(String name) => mindUsageToolNames.contains(name);

/// [tools] without the built-in usage tool (an MCP tool of the same name
/// stays).
List<ToolDefinition> mindWithoutUsageTools(List<ToolDefinition> tools) => [
  for (final tool in tools)
    if (!(tool.providerType == ToolProviderType.builtIn &&
        mindIsUsageTool(tool.name)))
      tool,
];

/// The arguments of one usage call after checking: [args] when [error] is
/// null, else [error] is a sentence for the model.
class MindUsageArgs {
  const MindUsageArgs.ok(this.args) : error = null;
  const MindUsageArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `period` and `limit`.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool]. A missing or
/// blank `period` means `today`, a missing `limit` means 5. The rules are
/// those of `MindUsagePlans.plan`.
MindUsageArgs mindParseUsageArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindAppUsageTool) {
    return const MindUsageArgs.bad('Unknown tool.');
  }
  final rawPeriod = args['period'];
  final period = rawPeriod == null
      ? 'today'
      : (rawPeriod is String ? rawPeriod.trim().toLowerCase() : null);
  if (period == null || !(period.isEmpty || mindUsagePeriods.contains(period))) {
    return const MindUsageArgs.bad('period must be today or week.');
  }
  final rawLimit = args['limit'];
  final limit = rawLimit == null ? mindUsageDefaultLimit : _whole(rawLimit);
  if (limit == null || limit < 1 || limit > mindUsageMaxLimit) {
    return const MindUsageArgs.bad(
      'limit must be a whole number from 1 to 10.',
    );
  }
  return MindUsageArgs.ok({
    'period': period.isEmpty ? 'today' : period,
    'limit': limit,
  });
}

/// A whole number from an int or a whole double; null for anything else.
int? _whole(Object? value) {
  if (value is int) return value;
  if (value is double) {
    return value.isFinite && value == value.truncateToDouble()
        ? value.toInt()
        : null;
  }
  return null;
}

/// The usage tool as the model sees it.
const mindUsageToolDefinitions = [
  ToolDefinition(
    name: mindAppUsageTool,
    description:
        'List the apps that were on the screen the longest today or over the '
        'last 7 days (foreground time). This is NOT battery use: Android does '
        'not give apps the battery drain per app. When the user asks what '
        'drains the battery, call it and say that this is the closest data '
        'the phone gives. It needs the special access "Usage access": if it '
        'is missing, the phone opens the screen for it and the call says so; '
        'tell the user to allow it and ask again. It only reads. Do not ask '
        'for confirmation. The answer is private: do not use it in web '
        'searches unless the user asks.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'period': {
          'type': 'string',
          'enum': ['today', 'week'],
          'description':
              'today (since midnight, the default) or week (about the last 7 '
              'days).',
        },
        'limit': {
          'type': 'integer',
          'description': 'How many apps to list, 1 to 10. Defaults to 5.',
        },
      },
    },
    providerType: ToolProviderType.builtIn,
  ),
];
