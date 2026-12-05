import 'tools/tool_definition.dart';

/// The device tools of the phone (T34a): the flashlight and the volume. Kotlin
/// runs them (`dev/ustno/mind/tools/MindDeviceTools.kt`); this file only
/// checks and cleans the arguments and lists the tools for the model.
const mindFlashlightTool = 'flashlight';
const mindSetVolumeTool = 'set_volume';

const mindDeviceToolNames = {mindFlashlightTool, mindSetVolumeTool};

/// The volumes the model may set; the first is the default.
const mindVolumeStreams = ['media', 'ring', 'alarm'];

/// The arguments of one device tool call after checking: [args] when [error]
/// is null, else [error] is a sentence for the model.
class MindDeviceArgs {
  const MindDeviceArgs.ok(this.args) : error = null;
  const MindDeviceArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `on` for the flashlight; `stream` and either `level`
  /// or `direction` for the volume.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool].
MindDeviceArgs mindParseDeviceArgs(String tool, Map<String, dynamic> args) {
  switch (tool) {
    case mindFlashlightTool:
      final on = args['on'];
      if (on is! bool) {
        return const MindDeviceArgs.bad(
          'on must be true or false. '
          'Ask the user whether to turn the flashlight on or off.',
        );
      }
      return MindDeviceArgs.ok({'on': on});
    case mindSetVolumeTool:
      return _volume(args);
    default:
      return const MindDeviceArgs.bad('Unknown tool.');
  }
}

MindDeviceArgs _volume(Map<String, dynamic> args) {
  final rawStream = args['stream'];
  var stream = mindVolumeStreams.first;
  if (rawStream != null) {
    final text = rawStream is String ? rawStream.trim().toLowerCase() : '';
    if (text.isNotEmpty) {
      if (!mindVolumeStreams.contains(text)) {
        return const MindDeviceArgs.bad(
          'stream must be media, ring or alarm.',
        );
      }
      stream = text;
    }
  }
  if (args['level'] != null) {
    final level = _whole(args['level']);
    if (level == null || level < 0 || level > 100) {
      return const MindDeviceArgs.bad(
        'level must be a whole number from 0 to 100 (percent).',
      );
    }
    return MindDeviceArgs.ok({'stream': stream, 'level': level});
  }
  final rawDirection = args['direction'];
  final direction = rawDirection is String
      ? rawDirection.trim().toLowerCase()
      : '';
  if (direction == 'up' || direction == 'down') {
    return MindDeviceArgs.ok({'stream': stream, 'direction': direction});
  }
  return const MindDeviceArgs.bad(
    'Pass level (0 to 100) or direction (up or down). '
    'Ask the user how loud it should be.',
  );
}

/// A whole number from a number or a numeric string; null for anything else.
int? _whole(Object? value) {
  if (value is int) return value;
  if (value is double) {
    return value.isFinite && value == value.truncateToDouble()
        ? value.toInt()
        : null;
  }
  if (value is String) return int.tryParse(value.trim());
  return null;
}

/// The device tools as the model sees them.
const mindDeviceToolDefinitions = [
  ToolDefinition(
    name: mindFlashlightTool,
    description:
        'Turn the phone flashlight on or off. Call it as soon as it is clear '
        'what the user wants. Do not ask for confirmation: the app asks the '
        'user itself.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'on': {
          'type': 'boolean',
          'description': 'True to turn it on, false to turn it off.',
        },
      },
      'required': ['on'],
    },
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindSetVolumeTool,
    description:
        'Change the phone volume: set it to a percent, or make it one step '
        'louder or quieter. Call it as soon as it is clear what the user '
        'wants. Do not ask for confirmation: the app asks the user itself. '
        'Use the media volume unless the user speaks about the ringtone or '
        'the alarm.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'level': {
          'type': 'integer',
          'description':
              'Volume in percent, 0 to 100. Leave out when using direction.',
        },
        'direction': {
          'type': 'string',
          'enum': ['up', 'down'],
          'description':
              'One step louder (up) or quieter (down). Only without level.',
        },
        'stream': {
          'type': 'string',
          'enum': ['media', 'ring', 'alarm'],
          'description':
              'Which volume: media (music, video, default), ring '
              '(ringtone) or alarm.',
        },
      },
    },
    providerType: ToolProviderType.builtIn,
  ),
];
