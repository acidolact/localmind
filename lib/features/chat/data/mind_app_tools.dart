import 'tools/tool_definition.dart';

/// The app tools of the phone (T34b): open an app by its name and switch Do
/// Not Disturb. Kotlin runs them (`dev/ustno/mind/tools/MindAppTools.kt`);
/// this file only checks and cleans the arguments and lists the tools for the
/// model.
const mindLaunchAppTool = 'launch_app';
const mindDoNotDisturbTool = 'do_not_disturb';

const mindAppToolNames = {mindLaunchAppTool, mindDoNotDisturbTool};

/// The longest app name the model may send.
const mindMaxAppName = 80;

/// The Do Not Disturb modes the model may set.
const mindDndModes = ['off', 'priority', 'alarms', 'total_silence'];

/// The arguments of one app tool call after checking: [args] when [error] is
/// null, else [error] is a sentence for the model.
class MindAppArgs {
  const MindAppArgs.ok(this.args) : error = null;
  const MindAppArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `name` for `launch_app`, `mode` for `do_not_disturb`.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool].
MindAppArgs mindParseAppArgs(String tool, Map<String, dynamic> args) {
  switch (tool) {
    case mindLaunchAppTool:
      final raw = args['name'];
      final name = raw is String ? raw.trim() : '';
      if (name.isEmpty || name.length > mindMaxAppName) {
        return const MindAppArgs.bad(
          'name must be the app name, 1 to 80 characters. '
          'Ask the user which app to open.',
        );
      }
      return MindAppArgs.ok({'name': name});
    case mindDoNotDisturbTool:
      final raw = args['mode'];
      final mode = raw is String ? raw.trim().toLowerCase() : '';
      if (!mindDndModes.contains(mode)) {
        return const MindAppArgs.bad(
          'mode must be off, priority, alarms or total_silence. '
          'Ask the user what they want.',
        );
      }
      return MindAppArgs.ok({'mode': mode});
    default:
      return const MindAppArgs.bad('Unknown tool.');
  }
}

/// The app tools as the model sees them.
const mindAppToolDefinitions = [
  ToolDefinition(
    name: mindLaunchAppTool,
    description:
        'Open an app installed on the phone by its name, for example Chrome '
        'or Camera. Call it as soon as it is clear which app the user wants. '
        'Do not ask for confirmation: the app asks the user itself. If '
        'several apps fit, the answer lists them: ask the user which one.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'name': {
          'type': 'string',
          'description': 'The name of the app as it is shown under its icon.',
        },
      },
      'required': ['name'],
    },
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindDoNotDisturbTool,
    description:
        'Switch the phone Do Not Disturb mode. Call it as soon as it is '
        'clear what the user wants. Do not ask for confirmation: the app '
        'asks the user itself. Use priority for "do not disturb" without '
        'details.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'mode': {
          'type': 'string',
          'enum': ['off', 'priority', 'alarms', 'total_silence'],
          'description':
              'off: back to normal. priority: only priority interruptions '
              '(starred contacts, alarms). alarms: only alarms. '
              'total_silence: nothing at all.',
        },
      },
      'required': ['mode'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
