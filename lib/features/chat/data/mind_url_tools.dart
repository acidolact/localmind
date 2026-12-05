import 'tools/tool_definition.dart';

/// The link tool of the phone (T51): open several web addresses in the
/// browser, with one Yes/No question for the whole set. Kotlin runs it
/// (`dev/ustno/mind/tools`); this file only checks and cleans the arguments
/// and lists the tool for the model.
const mindOpenUrlTool = 'open_url';

const mindUrlToolNames = {mindOpenUrlTool};

/// The most addresses one call may carry. A longer list is an error, it is
/// never cut.
const mindMaxUrls = 5;
const _maxUrlLength = 2000;

/// The arguments of one link tool call after checking: [args] when [error] is
/// null, else [error] is a sentence for the model.
class MindUrlArgs {
  const MindUrlArgs.ok(this.args) : error = null;
  const MindUrlArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `urls`, a list of 1 to 5 distinct address strings.
  final Map<String, Object?> args;
  final String? error;
}

/// Checks and cleans the arguments the model sent for [tool]. The address
/// itself is never put into an error text.
MindUrlArgs mindParseUrlArgs(String tool, Map<String, dynamic> args) {
  if (tool != mindOpenUrlTool) return const MindUrlArgs.bad('Unknown tool.');
  final raw = args['urls'];
  if (raw is! List || raw.isEmpty) {
    return const MindUrlArgs.bad(
      'urls is required: a list of 1 to 5 web addresses. '
      'Ask the user which pages to open.',
    );
  }
  if (raw.length > mindMaxUrls) {
    return MindUrlArgs.bad(
      'urls may hold at most 5 addresses, got ${raw.length}. '
      'Ask the user which of them to open.',
    );
  }
  final seen = <String>{};
  final urls = <String>[];
  for (var i = 0; i < raw.length; i++) {
    final item = raw[i];
    final url = item is String ? item.trim() : '';
    if (!_isOpenableUrl(url)) {
      return MindUrlArgs.bad(
        'urls item ${i + 1} is not a valid address: each one must be a full '
        'http or https link without spaces, up to 2000 characters, with a '
        'host and without a login in it.',
      );
    }
    if (seen.add(url)) urls.add(url);
  }
  return MindUrlArgs.ok({'urls': urls});
}

/// Whether [url] (already trimmed) is a plain http or https address.
bool _isOpenableUrl(String url) {
  if (url.isEmpty || url.length > _maxUrlLength) return false;
  if (RegExp(r'\s').hasMatch(url)) return false;
  final uri = Uri.tryParse(url);
  if (uri == null) return false;
  if (uri.scheme != 'http' && uri.scheme != 'https') return false;
  return uri.host.isNotEmpty && uri.userInfo.isEmpty;
}

/// The link tool as the model sees it.
const mindUrlToolDefinitions = [
  ToolDefinition(
    name: mindOpenUrlTool,
    description:
        'Open one or several web pages in the phone browser, for example '
        'when the user says "open these options". Call it as soon as it is '
        'clear which addresses to open, with all of them in one call, at '
        'most 5. Do not ask for confirmation: the app asks the user itself, '
        'once for the whole set. Use only full http or https addresses that '
        'the user gave or that you got from a search; never invent an '
        'address. Ask the user only when it is not clear which pages to '
        'open.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'urls': {
          'type': 'array',
          'items': {'type': 'string'},
          'description':
              'Full web addresses starting with http:// or https://, from 1 '
              'to 5 of them.',
        },
      },
      'required': ['urls'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
