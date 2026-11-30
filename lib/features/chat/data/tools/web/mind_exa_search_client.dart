part of 'web_search_client.dart';

/// Exa's REST search API (`POST /search`).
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
