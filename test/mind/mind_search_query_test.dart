import 'dart:async';

import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart';
import 'package:localmind/features/chat/data/mind_search_query.dart';
import 'package:localmind/features/chat/data/models/chat_parameters.dart';
import 'package:localmind/features/chat/data/models/mcp_integration.dart';
import 'package:localmind/features/chat/data/models/message.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/servers/data/models/server.dart';

final _server = Server(
  id: 's',
  name: 'LM Studio',
  type: ServerType.lmStudio,
  host: '127.0.0.1',
  port: 1234,
  createdAt: DateTime.utc(2026),
  lastConnectedAt: DateTime.utc(2026),
);

Message _msg(
  int n,
  MessageRole role,
  String content, {
  List<String>? files,
}) => Message(
  id: 'm$n',
  conversationId: 'c',
  role: role,
  content: content,
  createdAt: DateTime.utc(2026, 1, 1, 0, n),
  attachmentPaths: files,
);

class _Service implements ChatService {
  _Service(this.script);

  /// Called with the stream controller of each request.
  final void Function(StreamController<ChatResponse> out) script;
  List<Message>? messages;
  ChatParameters? params;
  List<ToolDefinition>? tools;
  var cancelled = 0;

  @override
  Stream<ChatResponse> sendMessage({
    required Server server,
    required String modelId,
    required List<Message> messages,
    required ChatParameters params,
    List<McpIntegration>? integrations,
    List<ToolDefinition>? tools,
    bool continueGeneration = false,
  }) {
    this.messages = messages;
    this.params = params;
    this.tools = tools;
    final out = StreamController<ChatResponse>();
    script(out);
    return out.stream;
  }

  @override
  void cancelStream() => cancelled++;
}

Future<String> _ask(
  _Service service, {
  bool Function()? isCancelled,
  Duration timeout = const Duration(seconds: 2),
  List<Message>? history,
}) => mindSearchQuery(
  chatService: service,
  server: _server,
  modelId: 'model',
  history: history ?? [_msg(1, MessageRole.user, 'what now?')],
  params: ChatParameters.defaults(),
  fallback: 'what now?',
  isCancelled: isCancelled ?? () => false,
  now: DateTime.utc(2026, 12, 3),
  timeout: timeout,
);

void main() {
  group('mindCleanSearchQuery', () {
    test('removes the think part, quotes and line breaks', () {
      expect(
        mindCleanSearchQuery(
          '<think>hmm\nmore</think>\n"latest  news\nabout cats"\n',
          'x',
        ),
        'latest news about cats',
      );
    });

    test('keeps the text after a lone closing think tag', () {
      expect(mindCleanSearchQuery('thoughts</think>cats', 'x'), 'cats');
    });

    test('an unfinished think part and empty text give the fallback', () {
      expect(mindCleanSearchQuery('<think>still thinking', 'x'), 'x');
      expect(mindCleanSearchQuery('  "" ', 'x'), 'x');
    });
  });

  group('mindSearchQueryMessages', () {
    test('keeps 5 last messages, last one keeps its files', () {
      final history = [
        _msg(1, MessageRole.user, 'one', files: ['/a.png']),
        _msg(2, MessageRole.assistant, 'two'),
        _msg(3, MessageRole.user, 'three'),
        _msg(4, MessageRole.assistant, 'four'),
        _msg(5, MessageRole.user, 'five'),
        _msg(6, MessageRole.assistant, 'six'),
        _msg(7, MessageRole.user, 'seven', files: ['/b.png']),
        _msg(8, MessageRole.assistant, ''),
      ];
      final out = mindSearchQueryMessages(history);
      expect([for (final m in out) m.content], [
        'three',
        'four',
        'five',
        'six',
        'seven',
      ]);
      expect(out.first.attachmentPaths, isNull);
      expect(out.last.attachmentPaths, ['/b.png']);
    });

    test('drops a leading assistant message', () {
      final history = [
        _msg(1, MessageRole.user, 'one'),
        _msg(2, MessageRole.assistant, 'two'),
        _msg(3, MessageRole.user, 'three'),
        _msg(4, MessageRole.assistant, 'four'),
        _msg(5, MessageRole.user, 'five'),
        _msg(6, MessageRole.assistant, 'six'),
      ];
      final out = mindSearchQueryMessages(history);
      expect([for (final m in out) m.content], [
        'three',
        'four',
        'five',
        'six',
      ]);
      expect(out.first.role, MessageRole.user);
    });
  });

  group('mindSearchQuery', () {
    test('returns the cleaned reply and sends no tools', () async {
      final service = _Service((out) {
        out.add(
          const ChatResponse(
            type: ChatResponseType.message,
            content: '"cats news"',
          ),
        );
        out.add(const ChatResponse(type: ChatResponseType.done));
        out.close();
      });
      expect(await _ask(service), 'cats news');
      expect(service.tools, isEmpty);
      expect(service.params!.maxTokens, 200);
      expect(service.params!.systemPrompt, contains(mindSearchQuerySystem));
      expect(service.params!.systemPrompt, contains('2026-12-03'));
    });

    test('an error gives the original text', () async {
      final service = _Service((out) {
        out.add(const ChatResponse(type: ChatResponseType.error));
        out.close();
      });
      expect(await _ask(service), 'what now?');
    });

    test('a stream that never ends times out and is aborted', () async {
      final service = _Service((out) {});
      expect(
        await _ask(service, timeout: const Duration(milliseconds: 50)),
        'what now?',
      );
      expect(service.cancelled, 1);
    });

    test('a cancelled turn gives the original text', () async {
      var cancelled = false;
      final service = _Service((out) {});
      final result = _ask(service, isCancelled: () => cancelled);
      await Future<void>.delayed(const Duration(milliseconds: 50));
      cancelled = true;
      expect(await result, 'what now?');
      expect(service.cancelled, 1);
    });

    test('an empty reply gives the original text', () async {
      final service = _Service((out) {
        out.add(const ChatResponse(type: ChatResponseType.done));
        out.close();
      });
      expect(await _ask(service), 'what now?');
    });
  });
}
