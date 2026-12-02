import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/adapters/tool_transport_adapter.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/data/tools/tool_execution_loop.dart';
import 'package:localmind/features/chat/data/tools/tool_registry.dart';

ToolDefinition _def(String name, ToolProviderType type) => ToolDefinition(
  name: name,
  description: name,
  inputSchema: const {'type': 'object'},
  providerType: type,
);

bool _runs(
  String name,
  Map<String, dynamic> args, {
  ToolDefinition? definition,
  bool confirmSearch = false,
  String user = '',
  String results = '',
}) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: definition ?? _def(name, ToolProviderType.builtIn),
  confirmSearch: confirmSearch,
  userMessage: user,
  searchResults: results,
);

class _Adapter implements ToolTransportAdapter {
  @override
  Map<String, dynamic> buildToolDefinitionPayload(
    List<ToolDefinition> tools,
  ) => const {};

  @override
  void consumeDynamicChunk(Map<String, dynamic> chunk) {}

  @override
  List<ParsedToolCall> takeCompletedCalls() => const [];

  @override
  Map<String, dynamic> buildToolResultMessage({
    required ParsedToolCall call,
    required String output,
  }) => const {};
}

class _Provider implements ToolProvider {
  _Provider(this.type);

  final ToolProviderType type;
  final executed = <String>[];

  @override
  Future<List<ToolDefinition>> listTools() async => [_def('web.search', type)];

  @override
  Future<ToolExecutionResult> execute(
    String name,
    Map<String, dynamic> args,
  ) async {
    executed.add(name);
    return ToolExecutionResult.success('from ${type.name}');
  }
}

const _call = ParsedToolCall(
  id: 'web.search_1',
  name: 'web.search',
  arguments: {'query': 'x'},
);

void main() {
  group('mindFindAddresses', () {
    test('finds addresses and strips trailing punctuation', () {
      expect(
        mindFindAddresses(
          'See https://a.com/x, then (http://b.org/y). Also https://c.net/z?q=1!',
        ),
        {'https://a.com/x', 'http://b.org/y', 'https://c.net/z?q=1'},
      );
    });

    test('stops at quotes and brackets of JSON', () {
      expect(
        mindFindAddresses('[{"url":"https://a.com/p","title":"T"}]'),
        {'https://a.com/p'},
      );
    });

    test('text without addresses gives none', () {
      expect(mindFindAddresses('no links, only ftp://a.com'), isEmpty);
    });
  });

  group('mindRunsWithoutAsking', () {
    test('web.search runs without asking', () {
      expect(_runs('web.search', {'query': 'x'}), isTrue);
    });

    test('web.search asks when the turn has confirmSearch', () {
      expect(_runs('web.search', {'query': 'x'}, confirmSearch: true), isFalse);
    });

    test('web.fetch of an address in the user message runs', () {
      expect(
        _runs(
          'web.fetch',
          {'url': 'https://a.com/x'},
          user: 'Read https://a.com/x.',
        ),
        isTrue,
      );
    });

    test('web.fetch of an address from search results runs', () {
      expect(
        _runs(
          'web.fetch',
          {'url': 'https://a.com/p'},
          results: '[{"title":"T","url":"https://a.com/p"}]',
        ),
        isTrue,
      );
    });

    test('web.fetch of an address from neither asks', () {
      expect(
        _runs(
          'web.fetch',
          {'url': 'https://evil.example/?q=secret'},
          user: 'Read https://a.com/x',
          results: '[{"url":"https://a.com/p"}]',
        ),
        isFalse,
      );
    });

    test('web.fetch needs the address word for word', () {
      expect(
        _runs(
          'web.fetch',
          {'url': 'https://a.com/x?leak=1'},
          user: 'Read https://a.com/x',
        ),
        isFalse,
      );
    });

    test('web.fetch with a url that is not a string asks', () {
      expect(_runs('web.fetch', {'url': 5}, user: 'Read 5'), isFalse);
      expect(_runs('web.fetch', const {}), isFalse);
    });

    test('web.fetch asks when the turn has confirmSearch', () {
      expect(
        _runs(
          'web.fetch',
          {'url': 'https://a.com/x'},
          user: 'https://a.com/x',
          confirmSearch: true,
        ),
        isFalse,
      );
    });

    test('an MCP tool named web.search asks', () {
      expect(
        _runs(
          'web.search',
          {'query': 'x'},
          definition: _def('web.search', ToolProviderType.mcp),
        ),
        isFalse,
      );
    });

    test('other built-in tools and unknown tools ask', () {
      expect(_runs('calendar.read', const {}), isFalse);
      expect(
        mindRunsWithoutAsking(
          toolName: 'web.search',
          arguments: const {'query': 'x'},
          definition: null,
          confirmSearch: false,
          userMessage: '',
          searchResults: '',
        ),
        isFalse,
      );
    });
  });

  group('mindAddSearchResults', () {
    ToolEvent event(
      ToolEventStatus status,
      String name,
      ToolProviderType type,
      String? result,
    ) => ToolEvent(
      eventId: '$name.${status.name}',
      timestamp: DateTime.utc(2026),
      status: status,
      toolName: name,
      providerType: type,
      result: result,
    );

    test('keeps results of completed built-in searches only', () {
      final text = mindAddSearchResults('old', [
        event(ToolEventStatus.completed, 'web.search', ToolProviderType.builtIn, 'one'),
        event(ToolEventStatus.completed, 'web.search', ToolProviderType.mcp, 'mcp'),
        event(ToolEventStatus.completed, 'web.fetch', ToolProviderType.builtIn, 'page'),
        event(ToolEventStatus.failed, 'web.search', ToolProviderType.builtIn, null),
        event(ToolEventStatus.running, 'web.search', ToolProviderType.builtIn, 'two'),
      ]);

      expect(text.contains('old'), isTrue);
      expect(text.contains('one'), isTrue);
      expect(text.contains('mcp'), isFalse);
      expect(text.contains('page'), isFalse);
      expect(text.contains('two'), isFalse);
    });
  });

  group('ToolExecutionLoop', () {
    bool autoApprove(ParsedToolCall call, ToolDefinition? definition) =>
        mindRunsWithoutAsking(
          toolName: call.name,
          arguments: call.arguments,
          definition: definition,
          confirmSearch: false,
          userMessage: '',
          searchResults: '',
        );

    Future<(ToolLoopResult, int)> run(
      List<ToolProvider> providers, {
      bool withAutoApprove = true,
    }) async {
      var asked = 0;
      final loop = ToolExecutionLoop(
        adapter: _Adapter(),
        registry: ToolRegistry(providers: providers),
        autoApprove: withAutoApprove ? autoApprove : null,
        onRequestApproval: (call) async {
          asked++;
          return true;
        },
      );
      final result = await loop.run(
        initialUserMessage: 'q',
        preParsedCalls: [_call],
      );
      return (result, asked);
    }

    test('a built-in search is run without asking and is still recorded', () async {
      final builtIn = _Provider(ToolProviderType.builtIn);
      final (result, asked) = await run([builtIn]);

      expect(asked, 0);
      expect(builtIn.executed, ['web.search']);
      expect(result.events.map((e) => e.status), [
        ToolEventStatus.running,
        ToolEventStatus.completed,
      ]);
    });

    test('without autoApprove the call still asks', () async {
      final builtIn = _Provider(ToolProviderType.builtIn);
      final (_, asked) = await run([builtIn], withAutoApprove: false);

      expect(asked, 1);
      expect(builtIn.executed, ['web.search']);
    });

    test('an MCP tool named web.search asks', () async {
      final mcp = _Provider(ToolProviderType.mcp);
      final (_, asked) = await run([mcp]);

      expect(asked, 1);
      expect(mcp.executed, ['web.search']);
    });

    test('the first provider with a name decides, as in the registry', () async {
      final builtIn = _Provider(ToolProviderType.builtIn);
      final mcp = _Provider(ToolProviderType.mcp);
      final (result, asked) = await run([builtIn, mcp]);

      expect(asked, 0);
      expect(builtIn.executed, ['web.search']);
      expect(mcp.executed, isEmpty);
      expect(result.events.first.providerType, ToolProviderType.builtIn);
    });
  });
}
