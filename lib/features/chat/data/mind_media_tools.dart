import 'tools/tool_definition.dart';

/// The music tool of the phone (T34c): play, pause, next and previous track.
/// Kotlin runs it (`dev/ustno/mind/tools/MindMediaTools.kt`); this file only
/// checks and cleans the arguments and lists the tool for the model.
const mindMediaControlTool = 'media_control';

const mindMediaToolNames = {mindMediaControlTool};

/// The actions the model may ask for.
const mindMediaActions = ['play', 'pause', 'next', 'previous'];

/// The arguments of one media tool call after checking: [args] when [error]
/// is null, else [error] is a sentence for the model.
class MindMediaArgs {
  const MindMediaArgs.ok(this.args) : error = null;
  const MindMediaArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `action`.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool].
MindMediaArgs mindParseMediaArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindMediaControlTool) {
    return const MindMediaArgs.bad('Unknown tool.');
  }
  final raw = args['action'];
  final action = raw is String ? raw.trim().toLowerCase() : '';
  if (!mindMediaActions.contains(action)) {
    return const MindMediaArgs.bad(
      'action must be play, pause, next or previous. '
      'Ask the user what to do with the music.',
    );
  }
  return MindMediaArgs.ok({'action': action});
}

/// The media tool as the model sees it.
const mindMediaToolDefinitions = [
  ToolDefinition(
    name: mindMediaControlTool,
    description:
        'Control the music or video that plays on the phone: start it, '
        'pause it, or skip to the next or the previous track. Call it as '
        'soon as it is clear what the user wants. Do not ask for '
        'confirmation: the app asks the user itself. The phone does not '
        'say whether a player reacted; if the answer says so, tell the '
        'user.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'action': {
          'type': 'string',
          'enum': ['play', 'pause', 'next', 'previous'],
          'description':
              'play: resume playing. pause: stop for now. next: next track. '
              'previous: previous track.',
        },
      },
      'required': ['action'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
