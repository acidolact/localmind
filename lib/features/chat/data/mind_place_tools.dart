import 'tools/tool_definition.dart';

/// The nearby places tool of the phone (T34g2): open the map app with a search
/// for a kind of place near the user. Kotlin runs it
/// (`dev/ustno/mind/tools/MindPlaceTools.kt`); this file only checks and cleans
/// the arguments and lists the tool for the model. The position is never read
/// by the app: the map app finds it itself, so neither the app nor the model
/// sees coordinates. The person is asked before every call.
const mindNearbyPlacesTool = 'nearby_places';

const mindPlaceToolNames = {mindNearbyPlacesTool};

const _maxPlaceQuery = 200;

/// The arguments of one nearby places call after checking: [args] when
/// [error] is null, else [error] is a sentence for the model.
class MindPlaceArgs {
  const MindPlaceArgs.ok(this.args) : error = null;
  const MindPlaceArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `query` only.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool].
MindPlaceArgs mindParsePlaceArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindNearbyPlacesTool) {
    return const MindPlaceArgs.bad('Unknown tool.');
  }
  final raw = args['query'];
  final clean = raw is String ? raw.trim().replaceAll(RegExp(r'\s+'), ' ') : '';
  if (clean.isEmpty) {
    return const MindPlaceArgs.bad(
      'query is required: the kind of place to find, for example pharmacy. '
      'Ask the user.',
    );
  }
  final runes = clean.runes;
  final query = runes.length <= _maxPlaceQuery
      ? clean
      : String.fromCharCodes(runes.take(_maxPlaceQuery));
  return MindPlaceArgs.ok({'query': query});
}

/// The nearby places tool as the model sees it.
const mindPlaceToolDefinitions = [
  ToolDefinition(
    name: mindNearbyPlacesTool,
    description:
        'Open the map app with a search for a kind of place near the user, '
        'for example a pharmacy or a cafe. The map app finds where the user '
        'is itself: you do not get the position or the list of places, the '
        'user looks at the map. Call it as soon as the kind of place is '
        'clear. Do not ask for confirmation: the app asks the user itself.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'query': {
          'type': 'string',
          'description':
              'The kind of place to find, as the user said it, for example '
              'pharmacy or 24 hour pharmacy.',
        },
      },
      'required': ['query'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
