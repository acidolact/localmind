import 'dart:async';
import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    hide ToolCallData;
import 'package:localmind/features/chat/data/mind_lm_studio_service.dart';
import 'package:localmind/features/chat/data/models/chat_parameters.dart';
import 'package:localmind/features/chat/data/models/mcp_integration.dart';
import 'package:localmind/features/chat/data/models/message.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/providers/chat_reasoning_providers.dart';
import 'package:localmind/features/servers/data/models/server.dart';

const _nativeUrl = 'http://localhost:1234/api/v1/chat';
const _openAiUrl = 'http://localhost:1234/v1/chat/completions';

const _tool = ToolDefinition(
  name: 'web.search',
  description: 'Search the web',
  inputSchema: {'type': 'object'},
  providerType: ToolProviderType.builtIn,
);

const _plugin = McpIntegration(
  type: McpIntegrationType.plugin,
  pluginId: 'mcp/playwright',
);

const _ephemeral = McpIntegration(
  type: McpIntegrationType.ephemeralMcp,
  serverLabel: 'huggingface',
  serverUrl: 'https://huggingface.co/mcp',
);

Server _server({String? pathPrefix}) => Server(
  id: 'lms',
  name: 'LM Studio',
  type: ServerType.lmStudio,
  host: 'localhost',
  port: 1234,
  apiKey: 'test-token',
  pathPrefix: pathPrefix,
  createdAt: DateTime(2026),
  lastConnectedAt: DateTime(2026),
);

Message _message(
  MessageRole role,
  String content, {
  List<ToolCallData>? toolCalls,
  String? toolCallId,
}) => Message(
  id: '${role.name}-$content',
  conversationId: 'c1',
  role: role,
  content: content,
  createdAt: DateTime(2026),
  toolCalls: toolCalls,
  toolCallId: toolCallId,
);

final _user = _message(MessageRole.user, 'hi');

List<Message> _toolHistory() => [
  _user,
  _message(
    MessageRole.assistant,
    '',
    toolCalls: [
      ToolCallData(
        id: 'call_1',
        toolName: 'web.search',
        arguments: const {'query': 'news'},
      ),
    ],
  ),
  _message(MessageRole.tool, 'result', toolCallId: 'call_1'),
];

Future<List<ChatResponse>> _send(
  ChatService service, {
  Server? server,
  List<Message>? messages,
  ChatParameters? params,
  List<McpIntegration>? integrations,
  List<ToolDefinition>? tools,
}) => service
    .sendMessage(
      server: server ?? _server(),
      modelId: 'test-model',
      messages: messages ?? [_user],
      params: params ?? ChatParameters.defaults(),
      integrations: integrations,
      tools: tools,
    )
    .toList();

String _text(List<ChatResponse> responses) => responses
    .where((r) => r.type == ChatResponseType.message)
    .map((r) => r.content)
    .join();

/// Answers both LM Studio routes and records what was sent. The first
/// [rejections] requests fail with HTTP [status].
class _FakeServer extends Interceptor {
  _FakeServer({this.rejections = 0, this.status = 400});

  int rejections;
  final int status;
  final urls = <String>[];
  final bodies = <Map<String, dynamic>>[];
  final authorization = <Object?>[];

  @override
  void onRequest(RequestOptions options, RequestInterceptorHandler handler) {
    urls.add(options.path);
    authorization.add(options.headers['Authorization']);
    bodies.add(Map<String, dynamic>.of(options.data as Map<String, dynamic>));
    if (rejections > 0) {
      rejections--;
      handler.reject(
        DioException(
          requestOptions: options,
          type: DioExceptionType.badResponse,
          response: Response(
            requestOptions: options,
            statusCode: status,
            data: {'error': 'rejected'},
          ),
        ),
      );
      return;
    }
    final lines = options.path.endsWith('/api/v1/chat')
        ? const [
            'event: message.delta',
            'data: {"type":"message.delta","content":"Hi"}',
            '',
            'event: chat.end',
            'data: {"type":"chat.end","result":{}}',
            '',
          ]
        : const [
            'data: {"choices":[{"delta":{"content":"Hi"}}]}',
            'data: [DONE]',
          ];
    handler.resolve(
      Response(
        requestOptions: options,
        statusCode: 200,
        data: ResponseBody(
          Stream.value(
            Uint8List.fromList(utf8.encode('${lines.join('\n')}\n')),
          ),
          200,
        ),
      ),
    );
  }
}

/// Never answers, so a request stays open until it is cancelled.
class _SilentServer extends Interceptor {
  final started = Completer<RequestOptions>();

  @override
  void onRequest(RequestOptions options, RequestInterceptorHandler handler) {
    started.complete(options);
  }
}

MindLmStudioChatService _mind(Interceptor interceptor) =>
    MindLmStudioChatService(Dio()..interceptors.add(interceptor));

void main() {
  group('mindUsesOpenAiRoute', () {
    test('plain text history stays native', () {
      expect(mindUsesOpenAiRoute(messages: [_user]), isFalse);
      expect(
        mindUsesOpenAiRoute(messages: [_user], tools: const []),
        isFalse,
      );
      expect(
        mindUsesOpenAiRoute(
          messages: [
            _user,
            _message(MessageRole.assistant, 'ok', toolCalls: const []),
          ],
          integrations: const [_ephemeral],
        ),
        isFalse,
      );
    });

    test('client tools switch to the OpenAI route', () {
      expect(
        mindUsesOpenAiRoute(messages: [_user], tools: const [_tool]),
        isTrue,
      );
      expect(
        mindUsesOpenAiRoute(
          messages: [_user],
          integrations: const [_ephemeral],
          tools: const [_tool],
        ),
        isTrue,
      );
    });

    test('tool traces in history switch to the OpenAI route', () {
      expect(mindUsesOpenAiRoute(messages: _toolHistory()), isTrue);
      expect(
        mindUsesOpenAiRoute(messages: _toolHistory().sublist(0, 2)),
        isTrue,
      );
      expect(
        mindUsesOpenAiRoute(
          messages: [_message(MessageRole.tool, 'result')],
        ),
        isTrue,
      );
    });

    test('a plugin integration always keeps the native route', () {
      expect(
        mindUsesOpenAiRoute(
          messages: _toolHistory(),
          integrations: const [_ephemeral, _plugin],
          tools: const [_tool],
        ),
        isFalse,
      );
    });
  });

  group('mindLmStudioOpenAiServer', () {
    test('keeps the server root with and without a path prefix', () {
      for (final (prefix, root) in [
        (null, 'http://localhost:1234'),
        ('/', 'http://localhost:1234'),
        ('/proxy', 'http://localhost:1234/proxy'),
        ('proxy/', 'http://localhost:1234/proxy'),
        ('/proxy/v1', 'http://localhost:1234/proxy/v1'),
      ]) {
        final native = _server(pathPrefix: prefix);
        final openAi = mindLmStudioOpenAiServer(native);

        expect(native.chatEndpoint, '$root/api/v1/chat');
        expect(openAi.chatEndpoint, '$root/v1/chat/completions');
        expect(openAi.apiKey, 'test-token');
      }
    });
  });

  group('MindLmStudioChatService', () {
    test('is what the factory builds for LM Studio only', () {
      expect(
        ChatService.forServer(ServerType.lmStudio, Dio()),
        isA<MindLmStudioChatService>(),
      );
      expect(
        ChatService.forServer(ServerType.openAICompatible, Dio()),
        isA<OpenAICompatibleChatService>(),
      );
    });

    test('without tools sends exactly the native request', () async {
      final params = ChatParameters.defaults().copyWith(
        systemPrompt: 'Be brief',
        topK: 40,
        reasoningEnabled: true,
        reasoningEffort: ReasoningEffort.medium,
      );
      for (final integrations in [
        null,
        const [_ephemeral],
      ]) {
        final before = _FakeServer();
        final after = _FakeServer();
        await _send(
          LMStudioChatService(Dio()..interceptors.add(before)),
          params: params,
          integrations: integrations,
        );
        final responses = await _send(
          _mind(after),
          params: params,
          integrations: integrations,
          tools: const [],
        );

        expect(after.urls, [_nativeUrl]);
        expect(after.authorization, before.authorization);
        expect(
          jsonEncode(after.bodies.single),
          jsonEncode(before.bodies.single),
        );
        expect(_text(responses), 'Hi');
      }
    });

    test('with tools posts them to /v1/chat/completions', () async {
      final fake = _FakeServer();
      final responses = await _send(
        _mind(fake),
        integrations: const [_ephemeral],
        tools: const [_tool],
      );

      expect(fake.urls, [_openAiUrl]);
      expect(fake.authorization, ['Bearer test-token']);
      final body = fake.bodies.single;
      expect(body['messages'], [
        {'role': 'user', 'content': 'hi'},
      ]);
      expect(body['tools'], [
        {
          'type': 'function',
          'function': {
            'name': 'web.search',
            'description': 'Search the web',
            'parameters': {'type': 'object'},
          },
        },
      ]);
      expect(body.containsKey('integrations'), isFalse);
      expect(body.containsKey('input'), isFalse);
      expect(_text(responses), 'Hi');
    });

    test('sends tool history as OpenAI messages', () async {
      final fake = _FakeServer();
      await _send(_mind(fake), messages: _toolHistory());

      expect(fake.urls, [_openAiUrl]);
      final sent = fake.bodies.single['messages'] as List;
      expect(sent, hasLength(3));
      expect((sent[1] as Map)['tool_calls'], hasLength(1));
      expect((sent[2] as Map)['tool_call_id'], 'call_1');
      expect(fake.bodies.single.containsKey('tools'), isFalse);
    });

    test('adds the system prompt only when history has none', () async {
      final params = ChatParameters.defaults().copyWith(
        systemPrompt: 'Be brief',
      );
      final added = _FakeServer();
      await _send(_mind(added), params: params, tools: const [_tool]);
      final kept = _FakeServer();
      await _send(
        _mind(kept),
        messages: [_message(MessageRole.system, 'Own prompt'), _user],
        params: params,
        tools: const [_tool],
      );

      expect(added.bodies.single['messages'], [
        {'role': 'system', 'content': 'Be brief'},
        {'role': 'user', 'content': 'hi'},
      ]);
      expect(kept.bodies.single['messages'], [
        {'role': 'system', 'content': 'Own prompt'},
        {'role': 'user', 'content': 'hi'},
      ]);
    });

    test('a plugin keeps the native route and its integrations', () async {
      final fake = _FakeServer();
      await _send(
        _mind(fake),
        integrations: const [_plugin],
        tools: const [_tool],
      );

      expect(fake.urls, [_nativeUrl]);
      expect(fake.bodies.single['integrations'], [
        {'type': 'plugin', 'id': 'mcp/playwright'},
      ]);
      expect(fake.bodies.single.containsKey('tools'), isFalse);
    });

    test('uses the path prefix on both routes', () async {
      final fake = _FakeServer();
      final service = _mind(fake);
      final server = _server(pathPrefix: '/proxy');
      await _send(service, server: server);
      await _send(service, server: server, tools: const [_tool]);

      expect(fake.urls, [
        'http://localhost:1234/proxy/api/v1/chat',
        'http://localhost:1234/proxy/v1/chat/completions',
      ]);
    });

    test('cancelStream cancels the route that is answering', () async {
      for (final tools in [
        null,
        const [_tool],
      ]) {
        final silent = _SilentServer();
        final service = _mind(silent);
        final reply = _send(service, tools: tools);
        final request = await silent.started.future;

        service.cancelStream();

        expect(request.cancelToken!.isCancelled, isTrue);
        final responses = await reply;
        expect(responses.single.type, ChatResponseType.error);
      }
    });
  });

  group('reasoning on the OpenAI route', () {
    Future<Map<String, dynamic>> sentBody(ChatParameters params) async {
      final fake = _FakeServer();
      await _send(_mind(fake), params: params, tools: const [_tool]);
      return fake.bodies.single;
    }

    final base = ChatParameters.defaults();

    test('off is sent as none', () async {
      final body = await sentBody(base.copyWith(reasoningEnabled: false));
      expect(body['reasoning_effort'], 'none');
    });

    test('a granular effort is sent as is', () async {
      final body = await sentBody(
        base.copyWith(
          reasoningEnabled: true,
          reasoningEffort: ReasoningEffort.low,
        ),
      );
      expect(body['reasoning_effort'], 'low');
    });

    test('on omits the key', () async {
      final body = await sentBody(
        base.copyWith(
          reasoningEnabled: true,
          reasoningAllowedOptions: const ['off', 'on'],
        ),
      );
      expect(body.containsKey('reasoning_effort'), isFalse);
    });

    test('an unsupported model or unsupported off omits the key', () async {
      final unsupported = await sentBody(base);
      expect(unsupported.containsKey('reasoning_effort'), isFalse);

      final noOff = await sentBody(
        base.copyWith(
          reasoningEnabled: false,
          reasoningAllowedOptions: const ['low', 'medium', 'high'],
        ),
      );
      expect(noOff.containsKey('reasoning_effort'), isFalse);
    });
  });

  group('retry after HTTP 400', () {
    final thinking = ChatParameters.defaults().copyWith(
      reasoningEnabled: true,
      reasoningEffort: ReasoningEffort.low,
    );

    test('repeats once without reasoning_effort', () async {
      final fake = _FakeServer(rejections: 1);
      final responses = await _send(
        _mind(fake),
        params: thinking,
        tools: const [_tool],
      );

      expect(fake.bodies, hasLength(2));
      expect(fake.bodies.first['reasoning_effort'], 'low');
      expect(fake.bodies.last.containsKey('reasoning_effort'), isFalse);
      expect(fake.bodies.last['tools'], hasLength(1));
      expect(responses.where((r) => r.type == ChatResponseType.error), isEmpty);
      expect(_text(responses), 'Hi');
    });

    test('does not repeat a second time', () async {
      final fake = _FakeServer(rejections: 2);
      final responses = await _send(
        _mind(fake),
        params: thinking,
        tools: const [_tool],
      );

      expect(fake.bodies, hasLength(2));
      expect(responses.single.type, ChatResponseType.error);
    });

    test('does not repeat without the key', () async {
      final fake = _FakeServer(rejections: 1);
      final responses = await _send(_mind(fake), tools: const [_tool]);

      expect(fake.bodies, hasLength(1));
      expect(responses.single.type, ChatResponseType.error);
    });

    test('does not repeat on another status', () async {
      final fake = _FakeServer(rejections: 1, status: 500);
      final responses = await _send(
        _mind(fake),
        params: thinking,
        tools: const [_tool],
      );

      expect(fake.bodies, hasLength(1));
      expect(responses.single.type, ChatResponseType.error);
    });

    test('other OpenAI-compatible servers are unchanged', () async {
      final fake = _FakeServer(rejections: 1);
      final responses = await _send(
        OpenAICompatibleChatService(Dio()..interceptors.add(fake)),
        server: _server().copyWith(type: ServerType.openAICompatible),
        params: ChatParameters.defaults().copyWith(reasoningEnabled: false),
      );

      expect(fake.bodies, hasLength(1));
      expect(fake.bodies.single['reasoning_effort'], 'none');
      expect(responses.single.type, ChatResponseType.error);
    });
  });
}
