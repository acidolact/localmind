import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_forced_search.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/data/tools/web/web_page_fetcher.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_service.dart';

class _NoKeys extends WebSearchKeyStore {
  @override
  Future<String?> read(WebSearchProviderKind kind) async => null;
}

class _Client implements WebSearchClient {
  _Client(this.results, {this.fail = false});

  final List<WebSearchResult> results;
  final bool fail;
  final queries = <String>[];

  @override
  Future<List<WebSearchResult>> search(String query, {int count = 5}) async {
    queries.add(query);
    if (fail) throw const WebSearchException('down');
    return results;
  }
}

class _Fetcher extends WebPageFetcher {
  @override
  Future<WebPage> fetch(String rawUrl, {int maxChars = 6000}) async =>
      WebPage(url: rawUrl, title: 'Page', text: 'Body');
}

WebSearchService _service(_Client client) => WebSearchService(
  kind: WebSearchProviderKind.brave,
  searxngUrl: '',
  keyStore: _NoKeys(),
  client: client,
  fetcher: _Fetcher(),
);

const _hit = WebSearchResult(title: 'Cats', url: 'https://a.example/cats');

void main() {
  test('searches with the written query and reports a completed call', () async {
    final client = _Client(const [_hit]);
    final out = await mindRunForcedSearch(
      service: _service(client),
      eventId: 'e1',
      fallbackQuery: 'raw',
      confirm: false,
      makeQuery: () async => 'cats news',
      approve: (_) async => fail('must not ask'),
    );
    expect(client.queries, ['cats news']);
    expect(out.context, contains('https://a.example/cats'));
    expect(out.event.status, ToolEventStatus.completed);
    expect(out.event.toolName, 'web.search');
    expect(out.event.providerType, ToolProviderType.builtIn);
    expect(out.event.arguments, {'query': 'cats news'});
    expect(out.event.result, contains('"url": "https://a.example/cats"'));
  });

  test('a failing or empty query writer gives the original text', () async {
    final client = _Client(const [_hit]);
    await mindRunForcedSearch(
      service: _service(client),
      eventId: 'e1',
      fallbackQuery: 'raw',
      confirm: false,
      makeQuery: () async => throw StateError('x'),
      approve: (_) async => true,
    );
    await mindRunForcedSearch(
      service: _service(client),
      eventId: 'e2',
      fallbackQuery: 'raw',
      confirm: false,
      makeQuery: () async => '  ',
      approve: (_) async => true,
    );
    expect(client.queries, ['raw', 'raw']);
  });

  test('with confirm the user sees the query and a refusal skips the search',
      () async {
    final client = _Client(const [_hit]);
    String? asked;
    final out = await mindRunForcedSearch(
      service: _service(client),
      eventId: 'e1',
      fallbackQuery: 'raw',
      confirm: true,
      makeQuery: () async => 'cats news',
      approve: (query) async {
        asked = query;
        return false;
      },
    );
    expect(asked, 'cats news');
    expect(client.queries, isEmpty);
    expect(out.context, isNull);
    expect(out.event.status, ToolEventStatus.rejected);
    expect(out.event.arguments, {'query': 'cats news'});
  });

  test('with confirm an approval runs the search', () async {
    final client = _Client(const [_hit]);
    final out = await mindRunForcedSearch(
      service: _service(client),
      eventId: 'e1',
      fallbackQuery: 'raw',
      confirm: true,
      makeQuery: () async => 'cats news',
      approve: (_) async => true,
    );
    expect(client.queries, ['cats news']);
    expect(out.event.status, ToolEventStatus.completed);
  });

  test('a failed search gives a failed event and a note', () async {
    final out = await mindRunForcedSearch(
      service: _service(_Client(const [], fail: true)),
      eventId: 'e1',
      fallbackQuery: 'raw',
      confirm: false,
      makeQuery: () async => 'cats',
      approve: (_) async => true,
    );
    expect(out.event.status, ToolEventStatus.failed);
    expect(out.context, contains('did not work'));
  });

  test('no results give a completed call with the plain note', () async {
    final out = await mindRunForcedSearch(
      service: _service(_Client(const [])),
      eventId: 'e1',
      fallbackQuery: 'raw',
      confirm: false,
      makeQuery: () async => 'cats',
      approve: (_) async => true,
    );
    expect(out.event.status, ToolEventStatus.completed);
    expect(out.event.result, 'No results found.');
  });
}
