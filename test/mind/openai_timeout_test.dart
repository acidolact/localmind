import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart';
import 'package:localmind/features/chat/data/mind_lm_studio_service.dart';
import 'package:localmind/features/chat/data/models/chat_parameters.dart';
import 'package:localmind/features/chat/data/models/message.dart'
    show Message;
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/servers/data/models/server.dart';

const _limit = Duration(seconds: 45);

const _tool = ToolDefinition(
  name: 'web.search',
  description: 'Search the web',
  inputSchema: {'type': 'object'},
  providerType: ToolProviderType.builtIn,
);

const _toolCallDelta = <String, Object?>{
  'tool_calls': [
    {
      'index': 0,
      'id': 'call_1',
      'function': {'name': 'web.search', 'arguments': '{"query":"news"}'},
    },
  ],
};

Uint8List _chunk(Map<String, Object?> delta) {
  final data = jsonEncode({
    'choices': [
      {'delta': delta},
    ],
  });
  return Uint8List.fromList(utf8.encode('data: $data\n\n'));
}

final _done = Uint8List.fromList(utf8.encode('data: [DONE]\n\n'));

/// Runs one request, sends the [before] chunks, fires the 45 second timer by
/// hand and then sends the [after] chunks.
Future<List<ChatResponse>> _reply(
  ChatService Function(Dio) build, {
  List<Uint8List> before = const [],
  required List<Uint8List> after,
}) {
  final timer = Completer<void Function()>();
  return runZoned(
    () async {
      final body = StreamController<Uint8List>();
      final dio = Dio()
        ..interceptors.add(
          InterceptorsWrapper(
            onRequest: (options, handler) => handler.resolve(
              Response(
                requestOptions: options,
                statusCode: 200,
                data: ResponseBody(body.stream, 200),
              ),
            ),
          ),
        );
      final replies = build(dio)
          .sendMessage(
            server: Server(
              id: 'server',
              name: 'Server',
              type: ServerType.openAICompatible,
              host: 'localhost',
              port: 1234,
              createdAt: DateTime(2026),
              lastConnectedAt: DateTime(2026),
            ),
            modelId: 'test-model',
            messages: [
              Message(
                id: 'user',
                conversationId: 'c1',
                role: MessageRole.user,
                content: 'hi',
                createdAt: DateTime(2026),
              ),
            ],
            params: ChatParameters.defaults(),
            tools: const [_tool],
          )
          .toList();

      final fire = await timer.future;
      before.forEach(body.add);
      await Future<void>.delayed(const Duration(milliseconds: 20));
      fire();
      after.forEach(body.add);
      unawaited(body.close());
      return replies;
    },
    zoneSpecification: ZoneSpecification(
      createTimer: (self, parent, zone, duration, callback) {
        if (duration == _limit && !timer.isCompleted) {
          timer.complete(callback);
        }
        return parent.createTimer(zone, duration, callback);
      },
    ),
  );
}

List<ChatResponseType> _types(List<ChatResponse> replies) => [
  for (final reply in replies) reply.type,
];

void main() {
  ChatService openAi(Dio dio) => OpenAICompatibleChatService(dio);

  test('a late first chunk with only a tool call is a reply', () async {
    final replies = await _reply(
      openAi,
      after: [_chunk(_toolCallDelta), _done],
    );

    expect(_types(replies), isNot(contains(ChatResponseType.timeoutError)));
    final call = replies.singleWhere(
      (r) => r.type == ChatResponseType.toolCall,
    );
    expect(call.toolCall!.tool, 'web.search');
    expect(call.toolCall!.arguments, {'query': 'news'});
  });

  test('a tool call before the limit keeps later empty chunks', () async {
    final replies = await _reply(
      openAi,
      before: [_chunk(_toolCallDelta)],
      after: [_chunk(const {}), _done],
    );

    expect(_types(replies), isNot(contains(ChatResponseType.timeoutError)));
    expect(_types(replies), contains(ChatResponseType.toolCall));
  });

  test('a late first chunk with text is a reply', () async {
    final replies = await _reply(
      openAi,
      after: [
        _chunk(const {'content': 'Hello'}),
        _done,
      ],
    );

    expect(_types(replies), isNot(contains(ChatResponseType.timeoutError)));
    expect(_types(replies), contains(ChatResponseType.message));
  });

  test('late empty chunks still time out', () async {
    final replies = await _reply(
      openAi,
      after: [
        _chunk(const {'role': 'assistant'}),
        _done,
      ],
    );

    expect(_types(replies), [ChatResponseType.timeoutError]);
  });

  test('LM Studio has no timeout', () async {
    final replies = await _reply(
      (dio) => MindLmStudioChatService(dio),
      after: [
        _chunk(const {'role': 'assistant'}),
        _chunk(const {'content': 'Hello'}),
        _done,
      ],
    );

    expect(_types(replies), isNot(contains(ChatResponseType.timeoutError)));
    expect(_types(replies), contains(ChatResponseType.message));
  });
}
