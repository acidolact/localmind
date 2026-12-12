import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/mind/mind_server_checks.dart';
import 'package:localmind/mind/mind_server_ping.dart';

Server _server() => Server(
  id: 's1',
  name: 'LM Studio',
  type: ServerType.lmStudio,
  host: 'secret-host.example',
  port: 1234,
  apiKey: 'secret-token',
  createdAt: DateTime(2026),
  lastConnectedAt: DateTime(2026),
);

const _mcpJson =
    '{"url":"https://secret-mcp.example/mcp",'
    '"headers":{"Authorization":"Bearer secret-token"}}';

Future<List<MindServerCheck>> _run({
  Server? server,
  bool searchEnabled = true,
  WebSearchProviderKind kind = WebSearchProviderKind.exa,
  String searxngUrl = '',
  String? key,
  MindPingResult pingResult = MindPingResult.ok,
  bool reachable = true,
  List<String>? reached,
}) => mindServerChecks(
  server: server,
  searchEnabled: searchEnabled,
  kind: kind,
  searxngUrl: searxngUrl,
  readKey: (_) async => key,
  ping: (_) async => pingResult,
  reach: (url) async {
    reached?.add(url);
    return reachable;
  },
);

void main() {
  test('no server is a warning', () async {
    final r = await _run(server: null, key: 'k');
    expect(r[0].id, 'lm_studio');
    expect(r[0].status, MindServerCheckStatus.warn);
  });

  test('ping ok, unreachable and skipped', () async {
    final ok = await _run(server: _server(), key: 'k');
    expect(ok[0].status, MindServerCheckStatus.ok);
    expect(ok[0].reason, '');
    final bad = await _run(
      server: _server(),
      key: 'k',
      pingResult: MindPingResult.unreachable,
    );
    expect(bad[0].status, MindServerCheckStatus.fail);
    final skipped = await _run(
      server: _server(),
      key: 'k',
      pingResult: MindPingResult.skipped,
    );
    expect(skipped[0].status, MindServerCheckStatus.ok);
    expect(skipped[0].reason, 'not LM Studio, not checked');
  });

  test('a throwing ping fails only lm_studio', () async {
    final r = await mindServerChecks(
      server: _server(),
      searchEnabled: true,
      kind: WebSearchProviderKind.exa,
      searxngUrl: '',
      readKey: (_) async => 'k',
      ping: (_) async => throw StateError('boom secret-host.example'),
    );
    expect(r[0].status, MindServerCheckStatus.fail);
    expect(r[0].reason, 'check failed');
    expect(r[1].id, 'web_search');
    expect(r[1].status, MindServerCheckStatus.ok);
  });

  test('search off is a warning', () async {
    final r = await _run(server: _server(), searchEnabled: false, key: 'k');
    expect(r[1].id, 'web_search');
    expect(r[1].status, MindServerCheckStatus.warn);
    expect(r[1].reason, 'web search is off');
  });

  test('Exa with a key is ok and nothing is sent', () async {
    final reached = <String>[];
    final r = await _run(server: _server(), key: ' k ', reached: reached);
    expect(r[1].id, 'web_search');
    expect(r[1].status, MindServerCheckStatus.ok);
    expect(reached, isEmpty);
  });

  test('Exa without a key or with a blank key is a warning', () async {
    final none = await _run(server: _server(), key: null);
    expect(none[1].status, MindServerCheckStatus.warn);
    expect(none[1].reason, 'no search key');
    final blank = await _run(server: _server(), key: '   ');
    expect(blank[1].status, MindServerCheckStatus.warn);
  });

  test('SearXNG: empty address warns, reachable ok, unreachable fails', () async {
    final empty = await _run(
      server: _server(),
      kind: WebSearchProviderKind.searxng,
    );
    expect(empty[1].status, MindServerCheckStatus.warn);
    final reached = <String>[];
    final ok = await _run(
      server: _server(),
      kind: WebSearchProviderKind.searxng,
      searxngUrl: ' https://searx.example/ ',
      reached: reached,
    );
    expect(ok[1].status, MindServerCheckStatus.ok);
    expect(reached, ['https://searx.example/']);
    final bad = await _run(
      server: _server(),
      kind: WebSearchProviderKind.searxng,
      searxngUrl: 'https://searx.example/',
      reachable: false,
    );
    expect(bad[1].status, MindServerCheckStatus.fail);
  });

  test('own MCP search: id, reach by the url from the settings', () async {
    final reached = <String>[];
    final ok = await _run(
      server: _server(),
      kind: WebSearchProviderKind.custom,
      key: _mcpJson,
      reached: reached,
    );
    expect(ok[1].id, 'mcp_search');
    expect(ok[1].status, MindServerCheckStatus.ok);
    expect(reached, ['https://secret-mcp.example/mcp']);
    final bad = await _run(
      server: _server(),
      kind: WebSearchProviderKind.custom,
      key: _mcpJson,
      reachable: false,
    );
    expect(bad[1].status, MindServerCheckStatus.fail);
    expect(bad[1].reason, 'MCP server not reachable');
  });

  test('own MCP search: no settings warns, bad settings fail', () async {
    final none = await _run(
      server: _server(),
      kind: WebSearchProviderKind.custom,
    );
    expect(none[1].status, MindServerCheckStatus.warn);
    final bad = await _run(
      server: _server(),
      kind: WebSearchProviderKind.custom,
      key: 'not json',
    );
    expect(bad[1].status, MindServerCheckStatus.fail);
    expect(bad[1].reason, 'MCP settings are not valid');
  });

  test('results hold no address or key, and toMap has three fields', () async {
    final all = <MindServerCheck>[
      ...await _run(
        server: _server(),
        kind: WebSearchProviderKind.custom,
        key: _mcpJson,
        reachable: false,
        pingResult: MindPingResult.unreachable,
      ),
      ...await _run(
        server: _server(),
        kind: WebSearchProviderKind.custom,
        key: 'not json secret-token',
      ),
    ];
    for (final check in all) {
      final map = check.toMap();
      expect(map.keys, ['id', 'status', 'reason']);
      expect(['ok', 'warn', 'fail'], contains(map['status']));
      final text = map.values.join(' ');
      expect(text, isNot(contains('secret')));
      expect(text, isNot(contains('http')));
    }
  });
}
