import 'dart:async';

import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/core/providers/app_providers.dart';
import 'package:localmind/core/providers/chat_background_service_provider.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/core/services/chat_background_service.dart';
import 'package:localmind/features/chat/data/chat_service.dart';
import 'package:localmind/features/chat/data/models/chat_parameters.dart';
import 'package:localmind/features/chat/data/models/message.dart' show Message;
import 'package:localmind/features/chat/data/tools/adapters/tool_transport_adapter.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/data/tools/tool_registry.dart';
import 'package:localmind/features/chat/providers/chat_mcp_providers.dart';
import 'package:localmind/features/chat/providers/chat_notifier.dart';
import 'package:localmind/features/chat/providers/chat_params_providers.dart';
import 'package:localmind/features/chat/providers/chat_service_providers.dart';
import 'package:localmind/features/chat/providers/confirm_search_next_provider.dart';
import 'package:localmind/features/chat/providers/mind_search_off_next_provider.dart';
import 'package:localmind/features/chat/providers/model_selection_providers.dart';
import 'package:localmind/features/chat/providers/tooling_providers.dart';
import 'package:localmind/features/conversations/data/models/conversation.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;
import 'package:localmind/features/models/data/models/model_info.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/features/servers/providers/server_providers.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late _ChatService chat;
  late _Tools tools;

  setUp(() {
    chat = _ChatService();
    tools = _Tools();
  });

  /// A chat with MCP off, open on conversation A.
  Future<(ProviderContainer, _Notifier)> open({
    ServerType serverType = ServerType.lmStudio,
    bool toolModel = true,
    bool confirm = true,
  }) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    final server = Server(
      id: 'server',
      name: 'Server',
      type: serverType,
      host: '127.0.0.1',
      port: 1234,
      createdAt: DateTime.utc(2026),
      lastConnectedAt: DateTime.utc(2026),
      status: ConnectionStatus.connected,
    );
    final container = ProviderContainer(
      overrides: [
        sharedPreferencesProvider.overrideWithValue(prefs),
        activeServerProvider.overrideWith(() => _ActiveServer(server)),
        activeChatTargetProvider.overrideWithValue(
          ActiveChatTarget(
            server: server,
            selectedModel: ModelInfo(
              id: 'model',
              name: 'Model',
              serverType: serverType,
              serverId: server.id,
              supportsToolUse: toolModel,
            ),
            effectiveModelId: 'model',
            modelLabel: 'Model',
          ),
        ),
        chatProvider.overrideWith(_Notifier.new),
        chatServiceProvider.overrideWithValue(chat),
        chatServiceFactoryProvider.overrideWithValue((_) => chat),
        chatParamsProvider.overrideWithValue(ChatParameters.defaults()),
        chatMcpConfigProvider.overrideWith(_McpOff.new),
        toolRegistryProvider.overrideWithValue(
          ToolRegistry(providers: [tools]),
        ),
        chatBackgroundServiceProvider.overrideWithValue(_Background()),
        settingsProvider.overrideWith(_Settings.new),
        conv.conversationsProvider.overrideWith(_Conversations.new),
      ],
    );
    addTearDown(container.dispose);
    await container.read(conv.conversationsProvider.future);
    final notifier = container.read(chatProvider.notifier) as _Notifier;
    await notifier.loadConversation(_conversationA);
    // Mind: old tests below are about the approval dialog.
    if (confirm) container.read(confirmSearchNextProvider.notifier).set(true);
    return (container, notifier);
  }

  test('web tools run after approval although MCP is off', () async {
    final (container, notifier) = await open();

    await notifier.sendMessage('What is new today?');
    await _pump();
    expect(chat.offered.single!.map((t) => t.name), [
      'web.search',
      'web.fetch',
    ]);

    chat.callTool('web.search');
    await chat.finish();
    await _pump();
    final approval = container.read(chatProvider).pendingToolApproval;
    expect(approval?.toolCall.name, 'web.search');
    expect(tools.executed, isEmpty);

    notifier.approveTool(true);
    await _pump();
    expect(tools.executed, ['web.search']);
    expect(chat.requests, hasLength(2));
    expect(chat.offered.last!.map((t) => t.name), [
      'web.search',
      'web.fetch',
    ]);

    chat.emit('The answer.');
    await chat.finish();
    await _pump();
    expect(container.read(chatProvider).messages.last.content, 'The answer.');
  });

  test('search and a read of an address the user named run unasked', () async {
    final (container, notifier) = await open(confirm: false);

    await notifier.sendMessage('Summarize https://example.com/a for me.');
    await _pump();
    chat.callTool('web.search', {'query': 'a'});
    await chat.finish();
    await _pump();
    expect(container.read(chatProvider).pendingToolApproval, isNull);
    expect(tools.executed, ['web.search']);
    expect(chat.requests, hasLength(2));

    chat.callTool('web.fetch', {'url': 'https://example.com/a'});
    await chat.finish();
    await _pump();
    expect(container.read(chatProvider).pendingToolApproval, isNull);
    expect(tools.executed, ['web.search', 'web.fetch']);
    expect(chat.requests, hasLength(3));

    chat.emit('Done.');
    await chat.finish();
    await _pump();
    expect(container.read(chatProvider).messages.last.content, 'Done.');
  });

  test('a page from a search result is read unasked', () async {
    tools.searchOutput = '[{"title":"X","url":"https://example.com/found"}]';
    final (container, notifier) = await open(confirm: false);

    await notifier.sendMessage('What is new today?');
    await _pump();
    chat.callTool('web.search', {'query': 'news'});
    await chat.finish();
    await _pump();
    chat.callTool('web.fetch', {'url': 'https://example.com/found'});
    await chat.finish();
    await _pump();

    expect(container.read(chatProvider).pendingToolApproval, isNull);
    expect(tools.executed, ['web.search', 'web.fetch']);
    chat.emit('Done.');
    await chat.finish();
    await _pump();
  });

  test('with search switched off no web tools are offered', () async {
    final (container, notifier) = await open(confirm: false);
    container.read(mindSearchOffNextProvider.notifier).set(true);

    await notifier.sendMessage('What is new today?');
    await _pump();
    expect(chat.offered.single, isEmpty);
    expect(container.read(mindSearchOffNextProvider), isFalse);
    chat.emit('From memory.');
    await chat.finish();
    await _pump();
    expect(container.read(chatProvider).messages.last.content, 'From memory.');

    await notifier.sendMessage('And now?');
    await _pump();
    expect(chat.offered.last!.map((t) => t.name), ['web.search', 'web.fetch']);
    chat.emit('Done.');
    await chat.finish();
    await _pump();
  });

  test('a page at an unknown address still asks', () async {
    final (container, notifier) = await open(confirm: false);

    await notifier.sendMessage('What is new today?');
    await _pump();
    chat.callTool('web.fetch', {'url': 'https://example.com/other'});
    await chat.finish();
    await _pump();

    final approval = container.read(chatProvider).pendingToolApproval;
    expect(approval?.toolCall.name, 'web.fetch');
    expect(tools.executed, isEmpty);
    notifier.approveTool(false);
    await _pump();
    chat.emit('Understood.');
    await chat.finish();
    await _pump();
  });

  test('a reply left in the background is rejected even unasked', () async {
    final (container, notifier) = await open(confirm: false);

    await notifier.sendMessage('What is new today?');
    await _pump();
    await notifier.loadConversation(_conversationB);
    await _pump();
    chat.callTool('web.search');
    await chat.finish();
    await _pump();

    expect(container.read(chatProvider).pendingToolApproval, isNull);
    expect(tools.executed, isEmpty);
    expect(chat.requests, hasLength(1));
    final saved = notifier.saved.lastWhere((m) => m.toolEvents != null);
    expect(saved.conversationId, _conversationA.id);
    expect(
      saved.toolEvents!.map((e) => e.status),
      contains(ToolEventStatus.rejected),
    );
  });

  test('a call of a tool that was not offered is ignored', () async {
    final (container, notifier) = await open();

    await notifier.sendMessage('Add two numbers.');
    await _pump();
    chat.emit('Done.');
    chat.callTool('calc.add');
    await chat.finish();
    await _pump();

    final state = container.read(chatProvider);
    expect(state.pendingToolApproval, isNull);
    expect(state.messages.last.content, 'Done.');
    expect(state.messages.last.status, MessageStatus.complete);
    expect(tools.executed, isEmpty);
    expect(chat.requests, hasLength(1));
  });

  test('a reply left in the background asks for nothing', () async {
    final (container, notifier) = await open();

    await notifier.sendMessage('What is new today?');
    await _pump();
    await notifier.loadConversation(_conversationB);
    await _pump();
    chat.callTool('web.search');
    await chat.finish();
    await _pump();

    expect(container.read(chatProvider).pendingToolApproval, isNull);
    expect(tools.executed, isEmpty);
    expect(chat.requests, hasLength(1));
    final saved = notifier.saved.lastWhere((m) => m.toolEvents != null);
    expect(saved.conversationId, _conversationA.id);
    expect(
      saved.toolEvents!.map((e) => e.status),
      contains(ToolEventStatus.rejected),
    );
  });

  /// One tool round: the model calls [name], the app is allowed to run it and
  /// the result goes back, which starts a new request.
  Future<void> round(
    _Notifier notifier,
    String name,
    Map<String, dynamic> arguments,
  ) async {
    chat.callTool(name, arguments);
    await chat.finish();
    await _pump();
    notifier.approveTool(true);
    await _pump();
  }

  test('one reply can search, read a page and answer', () async {
    final (container, notifier) = await open();

    await notifier.sendMessage('Find and read about X.');
    await _pump();
    await round(notifier, 'web.search', {'query': 'x'});
    await round(notifier, 'web.fetch', {'url': 'https://example.com/x'});

    expect(chat.requests, hasLength(3));
    for (final offered in chat.offered) {
      expect(offered!.map((t) => t.name), ['web.search', 'web.fetch']);
    }
    expect(tools.executed, ['web.search', 'web.fetch']);

    chat.emit('The answer.');
    await chat.finish();
    await _pump();
    final state = container.read(chatProvider);
    expect(state.messages.last.content, 'The answer.');
    expect(state.isStreaming, isFalse);
  });

  test('after four tool rounds the model gets no tools', () async {
    final (container, notifier) = await open();

    await notifier.sendMessage('Dig deep.');
    await _pump();
    for (var i = 1; i <= 4; i++) {
      await round(notifier, 'web.search', {'query': 'q$i'});
    }

    expect(chat.requests, hasLength(5));
    for (var i = 0; i < 4; i++) {
      expect(chat.offered[i], isNotEmpty, reason: 'request $i');
    }
    expect(chat.offered[4], isEmpty);
    expect(tools.executed, hasLength(4));

    chat.emit('Enough.');
    chat.callTool('web.search', {'query': 'q5'});
    await chat.finish();
    await _pump();
    expect(tools.executed, hasLength(4));
    expect(chat.requests, hasLength(5));
    expect(container.read(chatProvider).messages.last.content, 'Enough.');
  });

  test('two searches with different queries both run', () async {
    final (_, notifier) = await open();

    await notifier.sendMessage('Compare a and b.');
    await _pump();
    chat.callTool('web.search', {'query': 'a'});
    chat.callTool('web.search', {'query': 'b'});
    chat.callTool('web.search', {'query': 'a'});
    await chat.finish();
    await _pump();
    notifier.approveTool(true);
    await _pump();
    notifier.approveTool(true);
    await _pump();

    expect(tools.executedArgs.map((a) => a['query']), ['a', 'b']);
    expect(chat.requests, hasLength(2));
    final results = chat.requests[1]
        .where((m) => m.role == MessageRole.tool)
        .toList();
    expect(results, hasLength(2));
    expect(results.map((m) => m.toolCallId).toSet(), hasLength(2));
  });

  test('a failed call is reported to the model', () async {
    tools.failing = true;
    final (_, notifier) = await open();

    await notifier.sendMessage('Look it up.');
    await _pump();
    await round(notifier, 'web.search', {'query': 'x'});

    expect(chat.requests, hasLength(2));
    final results = chat.requests[1].where((m) => m.role == MessageRole.tool);
    expect(results.map((m) => m.content), ['Tool broke']);
    chat.emit('Sorry.');
    await chat.finish();
    await _pump();
  });

  test('a rejected call is reported to the model', () async {
    final (_, notifier) = await open();

    await notifier.sendMessage('Look it up.');
    await _pump();
    chat.callTool('web.search', {'query': 'x'});
    await chat.finish();
    await _pump();
    notifier.approveTool(false);
    await _pump();

    expect(tools.executed, isEmpty);
    expect(chat.requests, hasLength(2));
    final results = chat.requests[1].where((m) => m.role == MessageRole.tool);
    expect(results.map((m) => m.content), ['Rejected by user']);
    chat.emit('Understood.');
    await chat.finish();
    await _pump();
  });

  test('an answer to another request does not settle the open one', () async {
    final (container, notifier) = await open();

    await notifier.sendMessage('Look it up.');
    await _pump();
    chat.callTool('web.search', {'query': 'x'});
    await chat.finish();
    await _pump();
    final open1 = container.read(chatProvider).pendingToolApproval!;
    final old = PendingToolApproval(
      toolCall: const ParsedToolCall(
        id: 'old',
        name: 'web.search',
        arguments: {},
      ),
      completer: Completer<bool>(),
    );

    notifier.approveTool(true, old);
    await _pump();
    expect(tools.executed, isEmpty);
    expect(container.read(chatProvider).pendingToolApproval, same(open1));

    notifier.approveTool(true, open1);
    await _pump();
    expect(tools.executed, ['web.search']);
    chat.emit('Done.');
    await chat.finish();
    await _pump();
  });

  test('a model without tool use gets no tools', () async {
    final (_, notifier) = await open(toolModel: false);

    await notifier.sendMessage('Hello');
    await _pump();

    expect(chat.offered.single, isEmpty);
    await chat.finish();
    await _pump();
  });

  test('other servers get no tools with MCP off', () async {
    final (_, notifier) = await open(serverType: ServerType.openAICompatible);

    await notifier.sendMessage('Hello');
    await _pump();

    expect(chat.offered.single, isEmpty);
    await chat.finish();
    await _pump();
  });

  test('a failing tool list does not stop the message', () async {
    tools.broken = true;
    final (_, notifier) = await open();

    await notifier.sendMessage('Hello');
    await _pump();

    expect(chat.offered.single, isEmpty);
    await chat.finish();
    await _pump();
  });
}

Future<void> _pump() async {
  for (var i = 0; i < 20; i++) {
    await Future<void>.delayed(Duration.zero);
  }
}

final _conversationA = Conversation(
  id: 'conversation-a',
  title: 'Chat A',
  createdAt: DateTime.utc(2026),
  updatedAt: DateTime.utc(2026),
);

final _conversationB = Conversation(
  id: 'conversation-b',
  title: 'Chat B',
  createdAt: DateTime.utc(2026),
  updatedAt: DateTime.utc(2026),
);

class _Notifier extends ChatNotifier {
  final List<Message> saved = [];

  @override
  ChatState build() => const ChatState();

  @override
  Future<List<Message>> loadConversationMessages(String conversationId) async {
    // Later saves replace earlier copies, like the database would.
    final byId = {
      for (final m in saved)
        if (m.conversationId == conversationId) m.id: m,
    };
    return byId.values.toList();
  }

  @override
  Future<void> persistMessage(Message message) async {
    saved.add(message);
  }
}

class _ChatService implements ChatService {
  final List<StreamController<ChatResponse>> controllers = [];
  final List<List<Message>> requests = [];
  final List<List<ToolDefinition>?> offered = [];

  void emit(String content) {
    controllers.last.add(
      ChatResponse(type: ChatResponseType.message, content: content),
    );
  }

  void callTool(String name, [Map<String, dynamic> arguments = const {}]) {
    controllers.last.add(
      ChatResponse(
        type: ChatResponseType.toolCall,
        toolCall: ToolCallData(tool: name, arguments: arguments),
      ),
    );
  }

  Future<void> finish() async {
    controllers.last.add(const ChatResponse(type: ChatResponseType.done));
    await controllers.last.close();
  }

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
    final controller = StreamController<ChatResponse>();
    controllers.add(controller);
    requests.add(messages);
    offered.add(tools);
    return controller.stream;
  }

  @override
  void cancelStream() {}
}

class _Tools implements ToolProvider {
  bool broken = false;
  bool failing = false;
  final executed = <String>[];
  final executedArgs = <Map<String, dynamic>>[];
  String searchOutput = 'Result';

  @override
  Future<List<ToolDefinition>> listTools() async {
    if (broken) throw StateError('key store');
    return [
      for (final name in ['calc.add', 'web.search', 'web.fetch'])
        ToolDefinition(
          name: name,
          description: name,
          inputSchema: const {'type': 'object'},
          providerType: ToolProviderType.builtIn,
        ),
    ];
  }

  @override
  Future<ToolExecutionResult> execute(
    String name,
    Map<String, dynamic> args,
  ) async {
    executed.add(name);
    executedArgs.add(args);
    if (failing) return const ToolExecutionResult.failure('Tool broke');
    return ToolExecutionResult.success(
      name == 'web.search' ? searchOutput : 'Result',
    );
  }
}

class _Conversations extends conv.ConversationsNotifier {
  @override
  Future<List<Conversation>> build() async => [_conversationA, _conversationB];

  @override
  Future<void> syncConversationStats(
    String id, {
    required int messageCount,
    required int characterCount,
    String? preview,
  }) async {}

  @override
  Future<void> updateTokenCount(String id, int totalTokenCount) async {}

  @override
  Future<void> incrementPromptsProcessed(String id) async {}
}

class _ActiveServer extends ActiveServerNotifier {
  _ActiveServer(this.server);

  final Server server;

  @override
  Server? build() => server;
}

class _McpOff extends ChatMcpConfigNotifier {
  @override
  ChatMcpConfig build() => const ChatMcpConfig(enabled: false);
}

class _Background extends ChatBackgroundService {
  @override
  Future<void> start() async {}

  @override
  Future<void> stop() async {}
}

class _Settings extends SettingsNotifier {
  @override
  AppSettings build() => AppSettings(
    mcpEnabled: false,
    newChatMcpEnabled: false,
    resumeLastChat: false,
    autoGenerateTitle: false,
  );
}
