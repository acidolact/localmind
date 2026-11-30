part of 'web_search_client.dart';

/// Exa's REST API (`POST /search` and `POST /contents`).
class ExaSearchClient implements WebSearchClient {
  ExaSearchClient(this.apiKey, {Dio? dio}) : _dio = dio ?? Dio();

  final String apiKey;
  final Dio _dio;

  static final _headerSafe = RegExp(r'^[\x21-\x7e]+$');
  static final _day = RegExp(r'^\d{4}-\d{2}-\d{2}');

  @override
  Future<List<WebSearchResult>> search(String query, {int count = 5}) async {
    // dart:io quotes a rejected header value in its error, which would put
    // the key on screen and into the model's prompt.
    if (!_headerSafe.hasMatch(apiKey)) {
      throw const WebSearchException(
        'The Exa API key contains characters that cannot be sent.',
      );
    }
    try {
      final response = await _dio.post<Object?>(
        'https://api.exa.ai/search',
        data: {
          'query': query,
          'type': 'auto',
          'numResults': count,
          'contents': {
            'highlights': {'maxCharacters': 1200},
          },
        },
        options: Options(
          headers: {'x-api-key': apiKey},
          // A redirect must not carry the key to another address.
          followRedirects: false,
          responseType: ResponseType.json,
        ),
      );
      final data = response.data;
      return _parse(data is Map ? data['results'] : null, count);
    } on DioException catch (e) {
      if (e.response?.statusCode == 402) {
        throw const WebSearchException('Exa: no credits left.');
      }
      _fail(e, 'Exa');
    }
  }

  /// The text of one page (`POST /contents`), or null when Exa has none: a
  /// failed request, an error status for the address, or empty text.
  Future<WebPage?> contents(Uri url, {required int maxChars}) async {
    if (!_headerSafe.hasMatch(apiKey)) return null;
    try {
      final response = await _dio.post<Object?>(
        'https://api.exa.ai/contents',
        data: {
          'urls': ['$url'],
          'text': {'maxCharacters': maxChars},
        },
        options: Options(
          headers: {'x-api-key': apiKey},
          // A redirect must not carry the key to another address.
          followRedirects: false,
          responseType: ResponseType.json,
        ),
      );
      return _page(response.data, '$url', maxChars);
    } on DioException {
      return null;
    }
  }

  static WebPage? _page(Object? data, String url, int maxChars) {
    if (data is! Map) return null;
    // An address Exa could not read is reported inside a successful answer.
    final statuses = data['statuses'];
    if (statuses is List &&
        statuses.any((s) => s is Map && s['status'] == 'error')) {
      return null;
    }
    final results = data['results'];
    if (results is! List || results.isEmpty) return null;
    final item = results.first;
    if (item is! Map) return null;
    final text = item['text']?.toString().trim() ?? '';
    if (text.isEmpty) return null;
    // Exa does not say whether it cut the text; a full quota means it did.
    final truncated = text.length >= maxChars;
    return WebPage(
      url: url,
      title: _plain(item['title']),
      text: truncated ? '${text.substring(0, maxChars).trimRight()}…' : text,
      truncated: truncated,
    );
  }

  static List<WebSearchResult> _parse(Object? list, int count) {
    if (list is! List) return const [];
    final results = <WebSearchResult>[];
    for (final item in list) {
      if (item is! Map) continue;
      final url = item['url']?.toString() ?? '';
      if (!url.startsWith('http')) continue;
      final title = _plain(item['title']);
      results.add(
        WebSearchResult(
          title: title.isEmpty ? url : title,
          url: url,
          snippet: _snippet(item['publishedDate'], item['highlights']),
        ),
      );
      if (results.length >= count) break;
    }
    return results;
  }

  /// The publication day, if known, then the highlights.
  static String _snippet(Object? published, Object? highlights) {
    final day = _day.firstMatch(published?.toString() ?? '')?.group(0);
    final text = [
      if (highlights is List)
        for (final highlight in highlights)
          if (_plain(highlight).isNotEmpty) _plain(highlight),
    ].join(' … ');
    return [if (day != null) day, if (text.isNotEmpty) text].join(': ');
  }
}
