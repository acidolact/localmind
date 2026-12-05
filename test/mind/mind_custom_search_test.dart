import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mcp_client.dart';
import 'package:localmind/features/chat/data/tools/web/web_search_client.dart';

class _FakeMcp extends McpClient {
  _FakeMcp({this.tools = const [], this.reply = '', this.failure})
    : super(serverUrl: 'https://h/mcp');

  final List<McpTool> tools;
  final String reply;
  final Object? failure;
  int listed = 0;
  String? calledTool;
  Map<String, dynamic>? calledArgs;
  bool closed = false;

  @override
  Future<List<McpTool>> listTools() async {
    listed++;
    return tools;
  }

  @override
  Future<String> callTool(String name, Map<String, dynamic> arguments) async {
    calledTool = name;
    calledArgs = arguments;
    final error = failure;
    if (error != null) throw error;
    return reply;
  }

  @override
  Future<void> close() async {
    closed = true;
  }
}

void main() {
  group('config', () {
    test('plain config with defaults', () {
      final c = MindCustomSearchConfig.parse('{"url":"https://h/mcp"}');
      expect(c.url, 'https://h/mcp');
      expect(c.tool, isNull);
      expect(c.argumentsFor('cats', 3), {'query': 'cats'});
    });

    test('mcpServers wrapper and placeholders', () {
      final c = MindCustomSearchConfig.parse(
        '{"mcpServers":{"s":{"url":"http://h/x","headers":{"A":"b"},'
        '"tool":"find","arguments":{"q":"{query}!","n":"{count}"}}}}',
      );
      expect(c.url, 'http://h/x');
      expect(c.tool, 'find');
      expect(c.headers, {'A': 'b'});
      expect(c.argumentsFor('cats', 4), {'q': 'cats!', 'n': 4});
    });

    test('bad settings give a readable error', () {
      for (final bad in [
        'nope',
        '[]',
        '{}',
        '{"url":"ftp://h"}',
        '{"url":"https://h","headers":[]}',
        '{"url":"https://h","tool":3}',
        '{"url":"https://h","arguments":"x"}',
      ]) {
        expect(
          () => MindCustomSearchConfig.parse(bad),
          throwsA(isA<WebSearchException>()),
          reason: bad,
        );
      }
    });
  });

  group('results', () {
    test('JSON list under a known key', () {
      final r = parseCustomSearchText(
        '{"results":[{"title":"A","url":"https://a","content":"x"},'
        '{"name":"B","link":"https://b"},{"url":"bad"}]}',
        5,
      );
      expect(r.map((e) => e.url), ['https://a', 'https://b']);
      expect(r.first.snippet, 'x');
      expect(r.last.title, 'B');
    });

    test('plain text lines, count respected', () {
      final r = parseCustomSearchText(
        '1. Cats - https://a.example/x.\n2) Dogs https://b.example\nnone',
        1,
      );
      expect(r, hasLength(1));
      expect(r.first.url, 'https://a.example/x');
      expect(r.first.title, 'Cats');
    });

    test('plain text with Title and URL lines', () {
      final r = parseCustomSearchText(
        'Title: Cats\nURL: https://a.example/c\n\nTitle: Dogs\nURL: https://b.example/d',
        5,
      );
      expect(r.map((e) => e.title), ['Cats', 'Dogs']);
      expect(r.map((e) => e.url), ['https://a.example/c', 'https://b.example/d']);
    });

    test('text without addresses gives nothing', () {
      expect(parseCustomSearchText('no links here', 5), isEmpty);
    });
  });

  group('client', () {
    test('uses the configured tool and fills the arguments', () async {
      final fake = _FakeMcp(reply: '{"results":[{"title":"A","url":"https://a"}]}');
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse(
          '{"url":"https://h/mcp","tool":"find","arguments":{"q":"{query}","n":"{count}"}}',
        ),
        clientFactory: () => fake,
      );
      final r = await client.search('cats', count: 2);
      expect(r.single.url, 'https://a');
      expect(fake.listed, 0);
      expect(fake.calledTool, 'find');
      expect(fake.calledArgs, {'q': 'cats', 'n': 2});
      expect(fake.closed, isTrue);
    });

    test('takes the first listed tool when none is configured', () async {
      final fake = _FakeMcp(tools: [const McpTool(name: 'first')], reply: 'x');
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse('{"url":"https://h/mcp"}'),
        clientFactory: () => fake,
      );
      await client.search('cats');
      expect(fake.calledTool, 'first');
      expect(fake.calledArgs, {'query': 'cats'});
    });

    test('a server without tools is an error', () async {
      final fake = _FakeMcp();
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse('{"url":"https://h/mcp"}'),
        clientFactory: () => fake,
      );
      await expectLater(
        client.search('cats'),
        throwsA(isA<WebSearchException>()),
      );
      expect(fake.closed, isTrue);
    });

    test('an error text never shows header values or the address', () async {
      final fake = _FakeMcp(
        failure: McpException('bad Bearer SECRET at https://h/mcp?k=TOKEN'),
      );
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse(
          '{"url":"https://h/mcp?k=TOKEN","headers":{"Authorization":"Bearer SECRET"},"tool":"t"}',
        ),
        clientFactory: () => fake,
      );
      try {
        await client.search('cats');
        fail('expected an exception');
      } on WebSearchException catch (e) {
        expect(e.message, isNot(contains('SECRET')));
        expect(e.message, isNot(contains('TOKEN')));
        expect(e.message, contains('The custom search failed'));
      }
      expect(fake.closed, isTrue);
    });

    test('an error text never shows the host', () async {
      final fake = _FakeMcp(
        failure: McpException(
          "Failed host lookup: 'myhost.example' at myhost.example:8443",
        ),
      );
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse(
          '{"url":"https://myhost.example:8443/mcp","tool":"t"}',
        ),
        clientFactory: () => fake,
      );
      try {
        await client.search('cats');
        fail('expected an exception');
      } on WebSearchException catch (e) {
        expect(e.message, isNot(contains('myhost.example')));
        expect(e.message, contains('The custom search failed'));
      }
    });

    test('a short host is hidden as a whole word only', () async {
      final fake = _FakeMcp(
        failure: McpException("Failed host lookup: 'nas' for nas:8443, canvas"),
      );
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse(
          '{"url":"https://nas:8443/mcp","tool":"t"}',
        ),
        clientFactory: () => fake,
      );
      try {
        await client.search('cats');
        fail('expected an exception');
      } on WebSearchException catch (e) {
        expect(e.message, isNot(contains('nas')));
        expect(e.message, isNot(contains('8443')));
        expect(e.message, contains('canvas'));
        expect(e.message, contains('The custom search failed'));
      }
    });

    test('an unknown error shows no details', () async {
      final fake = _FakeMcp(failure: StateError('Bearer SECRET'));
      final client = MindCustomSearchClient(
        MindCustomSearchConfig.parse('{"url":"https://h/mcp","tool":"t"}'),
        clientFactory: () => fake,
      );
      try {
        await client.search('cats');
        fail('expected an exception');
      } on WebSearchException catch (e) {
        expect(e.message, isNot(contains('SECRET')));
      }
    });
  });
}
