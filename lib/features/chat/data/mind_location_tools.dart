import 'tools/tool_definition.dart';

/// The location tool of the phone (T34g1): the address of the place where the
/// user is. Kotlin runs it (`dev/ustno/mind/tools/MindLocationTools.kt`) and
/// gives the model the address text only, never coordinates; this file only
/// lists the tool for the model. The person is asked before every call.
const mindWhereAmITool = 'where_am_i';

const mindLocationToolNames = {mindWhereAmITool};

/// The arguments of one location tool call after checking: [args] when
/// [error] is null, else [error] is a sentence for the model.
class MindLocationArgs {
  const MindLocationArgs.ok(this.args) : error = null;
  const MindLocationArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: nothing, the tool has no arguments.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks the call of [tool]. `where_am_i` takes no arguments, so anything the
/// model sends is dropped.
MindLocationArgs mindParseLocationArgs(String tool, Map<String, dynamic> args) {
  if (tool == mindWhereAmITool) return const MindLocationArgs.ok({});
  return const MindLocationArgs.bad('Unknown tool.');
}

/// The location tools as the model sees them.
const mindLocationToolDefinitions = [
  ToolDefinition(
    name: mindWhereAmITool,
    description:
        'Tell the address or district where the user is now, from the '
        'phone location. Call it only when the user asks where they are or '
        'needs their place to answer. Do not ask for confirmation: the app '
        'asks the user itself. The answer is private: do not use it in web '
        'searches unless the user asks.',
    inputSchema: {'type': 'object', 'properties': {}},
    providerType: ToolProviderType.builtIn,
  ),
];
