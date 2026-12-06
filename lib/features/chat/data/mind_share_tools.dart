import 'tools/tool_definition.dart';

/// The share tool of the phone (T54): hand a text to the system share sheet,
/// with one Yes/No question. Kotlin runs it (`dev/ustno/mind/tools`); this
/// file only checks and cleans the arguments and lists the tool for the model.
const mindShareTool = 'share';

const mindShareToolNames = {mindShareTool};

/// Limits in characters. A longer text or title is an error, it is never cut.
const mindMaxShareText = 4000;
const mindMaxShareTitle = 100;

/// The arguments of one share call after checking: [args] when [error] is
/// null, else [error] is a sentence for the model.
class MindShareArgs {
  const MindShareArgs.ok(this.args) : error = null;
  const MindShareArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `text` (1 to 4000 characters, line breaks kept) and,
  /// when given, `title` (up to 100 characters, one line).
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool]. The text itself
/// is never put into an error text.
MindShareArgs mindParseShareArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindShareTool) return const MindShareArgs.bad('Unknown tool.');
  final rawText = args['text'];
  final text = rawText is String ? rawText.trim() : '';
  if (text.isEmpty) {
    return const MindShareArgs.bad(
      'text is required: the words to share. '
      'Ask the user what to share.',
    );
  }
  if (text.runes.length > mindMaxShareText) {
    return const MindShareArgs.bad(
      'text is too long: at most 4000 characters. Make it shorter.',
    );
  }
  final rawTitle = args['title'];
  String? title;
  if (rawTitle != null) {
    if (rawTitle is! String) {
      return const MindShareArgs.bad('title must be a string.');
    }
    final clean = rawTitle.trim().replaceAll(RegExp(r'\s+'), ' ');
    if (clean.runes.length > mindMaxShareTitle) {
      return const MindShareArgs.bad(
        'title is too long: at most 100 characters. Make it shorter.',
      );
    }
    if (clean.isNotEmpty) title = clean;
  }
  return MindShareArgs.ok({'text': text, 'title': ?title});
}

/// The share tool as the model sees it.
const mindShareToolDefinitions = [
  ToolDefinition(
    name: mindShareTool,
    description:
        'Share a text with another app, for example when the user says '
        '"send this to a friend" or "share this link". The phone shows its '
        'share sheet and the user picks the app. Call it as soon as it is '
        'clear what to share and put the whole text into text, for example '
        'your last answer or a web address. Do not ask for confirmation: '
        'the app asks the user itself and shows the text first. Ask the '
        'user only when it is not clear what to share.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'text': {
          'type': 'string',
          'description': 'The text to share, 1 to 4000 characters.',
        },
        'title': {
          'type': 'string',
          'description':
              'Optional short subject for apps that have one, up to 100 '
              'characters.',
        },
      },
      'required': ['text'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
