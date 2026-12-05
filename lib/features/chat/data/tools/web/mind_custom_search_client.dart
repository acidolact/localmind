part of 'web_search_client.dart';

/// Mind: shown as the hint of the JSON field.
const mindCustomSearchExample =
    '{\n'
    '  "url": "https://host/mcp",\n'
    '  "headers": {"Authorization": "Bearer TOKEN"},\n'
    '  "tool": "search",\n'
    '  "arguments": {"query": "{query}", "count": "{count}"}\n'
    '}';

/// Mind: the settings of the custom search, written by the person as JSON in
/// the shape of an MCP server entry. An `mcpServers` wrapper (as in other MCP
/// clients) is accepted too; its first entry is used.
class MindCustomSearchConfig {
  const MindCustomSearchConfig({
    required this.url,
    this.headers = const {},
    this.tool,
    this.arguments = const {'query': '{query}'},
  });

  final String url;
  final Map<String, String> headers;

  /// The tool to call; null means the first tool the server lists.
  final String? tool;

  /// Values may hold `{query}` and `{count}`.
  final Map<String, dynamic> arguments;

  /// Reads [raw]; any mistake becomes a [WebSearchException] that says what
  /// is wrong. Header values are never quoted in a message.
  static MindCustomSearchConfig parse(String raw) {
    final Object? data;
    try {
      data = jsonDecode(raw);
    } catch (_) {
      throw const WebSearchException('The custom search settings are not JSON.');
    }
    if (data is! Map) {
      throw const WebSearchException(
        'The custom search settings must be a JSON object.',
      );
    }
    Map<dynamic, dynamic> map = data;
    final servers = map['mcpServers'];
    if (servers is Map && servers.isNotEmpty && servers.values.first is Map) {
      map = servers.values.first as Map<dynamic, dynamic>;
    }
    final url = map['url'] ?? map['serverUrl'];
    final uri = url is String ? Uri.tryParse(url.trim()) : null;
    if (uri == null ||
        !(uri.scheme == 'http' || uri.scheme == 'https') ||
        uri.host.isEmpty) {
      throw const WebSearchException(
        'The custom search needs "url" with an http or https address.',
      );
    }
    final headers = map['headers'];
    if (headers != null && headers is! Map) {
      throw const WebSearchException('"headers" must be a JSON object.');
    }
    final tool = map['tool'];
    if (tool != null && (tool is! String || tool.trim().isEmpty)) {
      throw const WebSearchException('"tool" must be a tool name.');
    }
    final args = map['arguments'];
    if (args != null && args is! Map) {
      throw const WebSearchException('"arguments" must be a JSON object.');
    }
    return MindCustomSearchConfig(
      url: uri.toString(),
      headers: {
        if (headers is Map)
          for (final e in headers.entries) '${e.key}': '${e.value}',
      },
      tool: tool is String ? tool.trim() : null,
      arguments: args is Map
          ? {for (final e in args.entries) '${e.key}': e.value}
          : const {'query': '{query}'},
    );
  }

  /// The arguments for one search: `{query}` and `{count}` filled in. A value
  /// that is exactly `{count}` becomes a number.
  Map<String, dynamic> argumentsFor(String query, int count) {
    Object? fill(Object? v) {
      if (v is String) {
        if (v == '{count}') return count;
        return v.replaceAll('{query}', query).replaceAll('{count}', '$count');
      }
      if (v is Map) {
        return {for (final e in v.entries) '${e.key}': fill(e.value)};
      }
      if (v is List) return [for (final e in v) fill(e)];
      return v;
    }

    return {for (final e in arguments.entries) e.key: fill(e.value)};
  }
}

final _customAddress = RegExp(r'https?://[^\s<>"\)\]]+');
final _customAddressEnd = RegExp(r'[.,;]+$');
final _customTitleEdges = RegExp(r'^[\s\-*\d.:()\[\]]+|[\s\-:]+$');
final _customLabelOnly = RegExp(r'^(url|link|source)$', caseSensitive: false);
final _customTitleLabel = RegExp(r'^(title|name)\s*:\s*', caseSensitive: false);

/// Mind: search through any MCP server the person describes in JSON. The
/// server's answer may be JSON (a list, or an object with a list under
/// `results`, `items`, `data` or `organic`) or plain text with addresses.
class MindCustomSearchClient implements WebSearchClient {
  /// [clientFactory] is for tests. Each search uses a fresh client, because
  /// a closed one cannot be used again.
  MindCustomSearchClient(this.config, {McpClient Function()? clientFactory})
    : _make = clientFactory ?? (() => _defaultClient(config));

  final MindCustomSearchConfig config;
  final McpClient Function() _make;

  // A redirect must not carry the headers to another address.
  static McpClient _defaultClient(MindCustomSearchConfig config) => McpClient(
    serverUrl: config.url,
    headers: config.headers.isEmpty ? null : config.headers,
    dio: Dio(
      BaseOptions(
        connectTimeout: const Duration(seconds: 10),
        followRedirects: false,
      ),
    ),
  );

  @override
  Future<List<WebSearchResult>> search(String query, {int count = 5}) async {
    final String text;
    try {
      text = await _callOnce(query, count);
    } on WebSearchException {
      rethrow;
    } catch (e) {
      throw WebSearchException(
        'The custom search failed: ${_redact(e is McpException ? e.toString() : 'request failed')}',
      );
    }
    return parseCustomSearchText(text, count);
  }

  Future<String> _callOnce(String query, int count) async {
    final client = _make();
    try {
      var tool = config.tool;
      if (tool == null) {
        final tools = await client.listTools();
        if (tools.isEmpty) {
          throw const WebSearchException('The MCP server lists no tools.');
        }
        tool = tools.first.name;
      }
      return await client.callTool(tool, config.argumentsFor(query, count));
    } finally {
      unawaited(client.close().catchError((_) {}));
    }
  }

  /// Header values, the address, its query and its host may sit in an error
  /// text (the address can carry a token): none of them is shown. A host of
  /// three characters or fewer is hidden only as a whole word, so other words
  /// are not damaged.
  String _redact(String text) {
    var result = text;
    final secrets = <String>[...config.headers.values, config.url];
    final uri = Uri.tryParse(config.url);
    if (uri != null) {
      if (uri.query.isNotEmpty) secrets.add(uri.query);
      if (uri.hasPort && uri.host.isNotEmpty) {
        secrets.add('${uri.host}:${uri.port}');
      }
      if (uri.host.length > 3) secrets.add(uri.host);
    }
    for (final secret in secrets) {
      if (secret.isNotEmpty) result = result.replaceAll(secret, '***');
    }
    if (uri != null && uri.host.isNotEmpty && uri.host.length <= 3) {
      result = result.replaceAll(
        RegExp('\\b${RegExp.escape(uri.host)}\\b'),
        '***',
      );
    }
    return result;
  }
}

/// Results from the text a custom search tool returned.
List<WebSearchResult> parseCustomSearchText(String text, int count) {
  Object? decoded;
  try {
    decoded = jsonDecode(text);
  } catch (_) {
    decoded = null;
  }
  Object? list = decoded;
  if (decoded is Map) {
    for (final key in const ['results', 'items', 'data', 'organic']) {
      if (decoded[key] is List) {
        list = decoded[key];
        break;
      }
    }
  }
  final results = <WebSearchResult>[];
  if (list is List) {
    for (final item in list) {
      if (item is! Map) continue;
      final url = (item['url'] ?? item['link'] ?? item['href'])?.toString();
      if (url == null || !url.startsWith('http')) continue;
      final title = _plain(item['title'] ?? item['name']);
      results.add(
        WebSearchResult(
          title: title.isEmpty ? url : title,
          url: url,
          snippet: _plain(
            item['snippet'] ??
                item['content'] ??
                item['description'] ??
                item['text'] ??
                item['body'],
          ),
        ),
      );
      if (results.length >= count) break;
    }
    return results;
  }
  // Plain text: every address is a result. The rest of its line is the title;
  // when that is only a label such as "URL", the line before is used.
  final seen = <String>{};
  var previous = '';
  for (final line in text.split('\n')) {
    final match = _customAddress.firstMatch(line);
    if (match == null) {
      final plain = _plain(line);
      if (plain.isNotEmpty) previous = plain;
      continue;
    }
    final url = match.group(0)!.replaceAll(_customAddressEnd, '');
    if (!seen.add(url)) continue;
    var title = _plain(
      line.replaceFirst(match.group(0)!, ''),
    ).replaceAll(_customTitleEdges, '');
    if (title.isEmpty || _customLabelOnly.hasMatch(title)) {
      title = previous.replaceFirst(_customTitleLabel, '');
    }
    previous = '';
    results.add(WebSearchResult(title: title.isEmpty ? url : title, url: url));
    if (results.length >= count) break;
  }
  return results;
}
