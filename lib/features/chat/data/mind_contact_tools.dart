import 'tools/tool_definition.dart';

/// The contact tools of the phone (T30): open the dialer for a person or a
/// number, and look a contact up. Kotlin runs them
/// (`dev/ustno/mind/tools/MindContactTools.kt`); this file only checks and
/// cleans the arguments and lists the tools for the model.
const mindDialTool = 'dial';
const mindFindContactTool = 'find_contact';

const mindContactToolNames = {mindDialTool, mindFindContactTool};

/// The arguments of one contact tool call after checking: [args] when [error]
/// is null, else [error] is a sentence for the model.
class MindContactArgs {
  const MindContactArgs.ok(this.args) : error = null;
  const MindContactArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `name` and `number`, each only when valid.
  final Map<String, Object?> args;
  final String? error;
}

const _maxName = 80;

/// Checks and cleans the arguments the model sent for [tool].
MindContactArgs mindParseContactArgs(String tool, Map<String, dynamic> args) {
  final name = _name(args['name']);
  switch (tool) {
    case mindDialTool:
      final number = _number(args['number']);
      if (number == null && name == null) {
        return const MindContactArgs.bad(
          'name or number is required: who to call. Ask the user who.',
        );
      }
      return MindContactArgs.ok({'name': ?name, 'number': ?number});
    case mindFindContactTool:
      if (name == null) {
        return const MindContactArgs.bad(
          'name is required: whom to look for. Ask the user whom.',
        );
      }
      return MindContactArgs.ok({'name': name});
    default:
      return const MindContactArgs.bad('Unknown tool.');
  }
}

/// Trimmed text on one line, at most [_maxName] characters; null when empty.
String? _name(Object? value) {
  if (value is! String) return null;
  final clean = value.trim().replaceAll(RegExp(r'\s+'), ' ');
  if (clean.isEmpty) return null;
  final runes = clean.runes;
  return runes.length <= _maxName
      ? clean
      : String.fromCharCodes(runes.take(_maxName));
}

/// A phone number as digits with an optional leading plus, 3 to 15 digits;
/// null for anything else. `*` and `#` are refused on purpose: they make
/// service codes.
String? _number(Object? value) {
  final raw = value is int
      ? value.toString()
      : value is String
      ? value.trim()
      : null;
  if (raw == null || raw.isEmpty) return null;
  if (!RegExp(r'^[0-9\s().+\-]+$').hasMatch(raw)) return null;
  if (raw.lastIndexOf('+') > 0) return null;
  final digits = raw.replaceAll(RegExp(r'[^0-9]'), '');
  if (digits.length < 3 || digits.length > 15) return null;
  return raw.startsWith('+') ? '+$digits' : digits;
}

/// The contact tools as the model sees them.
const mindContactToolDefinitions = [
  ToolDefinition(
    name: mindDialTool,
    description:
        'Open the phone dialer with a number filled in; the user presses Call '
        'themselves. Call it as soon as it is clear whom to call. Do not ask '
        'for confirmation: the app asks the user itself. Pass name as the '
        'person is written in the contact list, in the nominative case (for '
        '"позвони маме" pass "мама"); the app finds the number. Pass number '
        'only when the user said digits. Ask the user only when neither is '
        'clear.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'name': {
          'type': 'string',
          'description': 'Contact name, nominative case.',
        },
        'number': {
          'type': 'string',
          'description': 'Phone number, digits with an optional leading plus.',
        },
      },
    },
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindFindContactTool,
    description:
        'Look a person up in the contacts and answer with their phone '
        'numbers. Use it only when the user asks for a number or you must '
        'choose between several numbers; to call someone use dial. Pass name '
        'in the nominative case.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'name': {
          'type': 'string',
          'description': 'Contact name, nominative case.',
        },
      },
      'required': ['name'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
