import 'tools/tool_definition.dart';

/// The settings tool of the phone (T34f): open the Wi-Fi or Bluetooth settings
/// screen. Kotlin runs it (`dev/ustno/mind/tools/MindSettingsTools.kt`); this
/// file only checks and cleans the arguments and lists the tool for the
/// model. The app cannot switch Wi-Fi or Bluetooth itself (Android 10+), the
/// user does it on the screen.
const mindOpenSettingsTool = 'open_settings';

const mindSettingsToolNames = {mindOpenSettingsTool};

/// The settings screens the model may open.
const mindSettingsScreens = ['wifi', 'bluetooth'];

/// The arguments of one settings call after checking: [args] when [error] is
/// null, else [error] is a sentence for the model.
class MindSettingsArgs {
  const MindSettingsArgs.ok(this.args) : error = null;
  const MindSettingsArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `screen`.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool].
MindSettingsArgs mindParseSettingsArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindOpenSettingsTool) {
    return const MindSettingsArgs.bad('Unknown tool.');
  }
  final raw = args['screen'];
  final screen = raw is String ? raw.trim().toLowerCase() : '';
  if (!mindSettingsScreens.contains(screen)) {
    return const MindSettingsArgs.bad(
      'screen must be wifi or bluetooth. '
      'Ask the user which settings to open.',
    );
  }
  return MindSettingsArgs.ok({'screen': screen});
}

/// The settings tool as the model sees it.
const mindSettingsToolDefinitions = [
  ToolDefinition(
    name: mindOpenSettingsTool,
    description:
        'Open the Wi-Fi or the Bluetooth settings screen of the phone. The '
        'app cannot switch Wi-Fi or Bluetooth on or off itself (Android 10 '
        'and newer forbid it): after the call tell the user to use the '
        'switch on the screen that opened. Never say that it was switched. '
        'Call it as soon as it is clear which one the user wants. Do not ask '
        'for confirmation: the app asks the user itself.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'screen': {
          'type': 'string',
          'enum': ['wifi', 'bluetooth'],
          'description': 'Which settings screen to open.',
        },
      },
      'required': ['screen'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
