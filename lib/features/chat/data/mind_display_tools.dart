import 'tools/tool_definition.dart';

/// The display tools of the phone (T56b): the screen brightness and the theme
/// of Mind. Kotlin runs them (`dev/ustno/mind/tools/MindDisplayTools.kt`);
/// this file only checks and cleans the arguments and lists the tools for the
/// model. The theme is the theme of Mind only: an app cannot change the
/// system theme.
const mindSetBrightnessTool = 'set_brightness';
const mindSetThemeTool = 'set_theme';

const mindDisplayToolNames = {mindSetBrightnessTool, mindSetThemeTool};

/// The themes the model may ask for.
const mindThemeModes = ['light', 'dark'];

/// The arguments of one display tool call after checking: [args] when [error]
/// is null, else [error] is a sentence for the model.
class MindDisplayArgs {
  const MindDisplayArgs.ok(this.args) : error = null;
  const MindDisplayArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `level` or `auto` for the brightness, `mode` for the
  /// theme.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool]. The rules are
/// those of `MindDisplayPlans.plan`.
MindDisplayArgs mindParseDisplayArgs(String tool, Map<String, dynamic> args) {
  switch (tool) {
    case mindSetBrightnessTool:
      return _brightness(args);
    case mindSetThemeTool:
      return _theme(args);
    default:
      return const MindDisplayArgs.bad('Unknown tool.');
  }
}

MindDisplayArgs _brightness(Map<String, dynamic> args) {
  final rawAuto = args['auto'];
  if (rawAuto != null && rawAuto is! bool) {
    return const MindDisplayArgs.bad('auto must be true or false.');
  }
  final rawLevel = args['level'];
  if (rawAuto == true) {
    if (rawLevel != null) {
      return const MindDisplayArgs.bad('Pass level or auto, not both.');
    }
    return const MindDisplayArgs.ok({'auto': true});
  }
  if (rawLevel == null) {
    return const MindDisplayArgs.bad(
      'Pass level (0 to 100) or auto true. '
      'Ask the user how bright the screen should be.',
    );
  }
  final level = _whole(rawLevel);
  if (level == null || level < 0 || level > 100) {
    return const MindDisplayArgs.bad(
      'level must be a whole number from 0 to 100 (percent).',
    );
  }
  return MindDisplayArgs.ok({'level': level});
}

MindDisplayArgs _theme(Map<String, dynamic> args) {
  final raw = args['mode'];
  final mode = raw is String ? raw.trim().toLowerCase() : '';
  if (!mindThemeModes.contains(mode)) {
    return const MindDisplayArgs.bad(
      'mode must be light or dark. Ask the user which theme they want.',
    );
  }
  return MindDisplayArgs.ok({'mode': mode});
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

/// The display tools as the model sees them.
const mindDisplayToolDefinitions = [
  ToolDefinition(
    name: mindSetBrightnessTool,
    description:
        'Set the screen brightness of the phone to a percent, or turn '
        'automatic brightness on. Call it as soon as it is clear what the '
        'user wants. Do not ask for confirmation: the app asks the user '
        'itself. The first time, the phone may open a settings screen where '
        'the user must allow the app to change the brightness: then tell '
        'the user to allow it and ask again.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'level': {
          'type': 'integer',
          'description':
              'Brightness in percent, 0 to 100. Leave out when using auto.',
        },
        'auto': {
          'type': 'boolean',
          'description':
              'True to turn automatic brightness on. Do not pass level then.',
        },
      },
    },
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindSetThemeTool,
    description:
        'Switch the theme of the Mind app between light and dark. It does '
        'not change the theme of the whole phone: Android does not let an '
        'app do that, so if the user asks for the dark mode of the phone, '
        'say so and tell them to use the quick settings. Call it as soon as '
        'it is clear what the user wants. Do not ask for confirmation: the '
        'app asks the user itself.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'mode': {
          'type': 'string',
          'enum': ['light', 'dark'],
          'description': 'The theme of Mind: light or dark.',
        },
      },
      'required': ['mode'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
