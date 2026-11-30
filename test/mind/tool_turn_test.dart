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
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/data/tools/tool_registry.dart';
import 'package:localmind/features/chat/providers/chat_mcp_providers.dart';
import 'package:localmind/features/chat/providers/chat_notifier.dart';
import 'package:localmind/features/chat/providers/chat_params_providers.dart';
import 'package:localmind/features/chat/providers/chat_service_providers.dart';
import 'package:localmind/features/chat/providers/model_selection_providers.dart';
import 'package:localmind/features/chat/providers/tooling_providers.dart';
import 'package:localmind/features/conversations/data/models/conversation.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;
import 'package:localmind/features/models/data/models/model_info.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/features/servers/providers/server_providers.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:localmind/features/voice_mode/providers/voice_mode_provider.dart';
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
        voiceModeProvider.overrideWith(_VoiceIdle.new),
        conv.conversationsProvider.overrideWith(_Conversations.new),
      ],
    );
    addTearDown(container.dispose);
    await container.read(conv.conversationsProvider.future);
    final notifier = container.read(chatProvider.notifier) as _Notifier;
    await notifier.loadConversation(_conversationA);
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
    expect(chat.offered.last, isEmpty);

    chat.emit('The answer.');
    await chat.finish();
    await _pump();
    expect(container.read(chatProvider).messages.last.content, 'The answer.');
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
  for (var i = 0; i < 5; i++) {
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

  void callTool(String name) {
    controllers.last.add(
      ChatResponse(
        type: ChatResponseType.toolCall,
        toolCall: ToolCallData(tool: name, arguments: const {}),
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
  final executed = <String>[];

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
    return const ToolExecutionResult.success('Result');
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

class _VoiceIdle extends VoiceModeNotifier {
  @override
  VoiceModeState build() => const VoiceModeState();
}
