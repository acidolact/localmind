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
import 'package:localmind/features/chat/providers/chat_origin_provider.dart';
import 'package:localmind/features/chat/providers/chat_params_providers.dart';
import 'package:localmind/features/chat/providers/chat_service_providers.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/providers/confirm_search_next_provider.dart';
import 'package:localmind/features/chat/providers/mind_screen_next_provider.dart';
import 'package:localmind/features/chat/providers/mind_search_off_next_provider.dart';
import 'package:localmind/features/chat/providers/web_search_next_provider.dart';
import 'package:localmind/features/chat/providers/model_selection_providers.dart';
import 'package:localmind/features/chat/providers/tooling_providers.dart';
import 'package:localmind/features/conversations/data/models/conversation.dart';
import 'package:localmind/features/conversations/data/models/conversation_folder.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;
import 'package:localmind/features/models/data/models/model_info.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/features/servers/providers/server_providers.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:localmind/features/tts/providers/tts_providers.dart';
import 'package:localmind/mind/mind_server_ping.dart';
import 'package:localmind/mind/quick_ask_controller.dart';
import 'package:shared_preferences/shared_preferences.dart';

var _created = 0;
var _folderMade = 0;
final _folderIds = <String?>[];
var _titleNew = false;
final _renamed = <String>[];

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  late _ChatService chat;
  late _Tools tools;

  setUp(() {
    chat = _ChatService();
    tools = _Tools();
    _created = 0;
    _folderMade = 0;
    _folderIds.clear();
    _titleNew = false;
    _renamed.clear();
  });

  Future<_Rig> open({
    bool withServer = true,
    Duration throttle = Duration.zero,
    Future<MindPingResult> Function(Server server)? ping,
  }) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    final server = Server(
      id: 'server',
      name: 'Server',
      type: ServerType.lmStudio,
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
          withServer
              ? ActiveChatTarget(
                  server: server,
                  selectedModel: ModelInfo(
                    id: 'model',
                    name: 'Model',
                    serverType: ServerType.lmStudio,
                    serverId: server.id,
                    supportsToolUse: true,
                  ),
                  effectiveModelId: 'model',
                  modelLabel: 'Model',
                )
              : const ActiveChatTarget(
                  server: null,
                  selectedModel: null,
                  effectiveModelId: null,
                  modelLabel: 'No model',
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
        // The real provider reads the secure storage plugin, which hangs here.
        webSearchReadyProvider.overrideWith((ref) async => false),
        conv.conversationsProvider.overrideWith(_Conversations.new),
        conv.conversationFoldersProvider.overrideWith(_Folders.new),
        ttsProvider.overrideWith(_SpeechTts.new),
      ],
    );
    addTearDown(container.dispose);
    final states = <Map<String, Object?>>[];
    final stamps = <DateTime>[];
    final controller = QuickAskController(
      container,
      (state) {
        states.add(state);
        stamps.add(DateTime.now());
      },
      throttle: throttle,
      doneGrace: const Duration(milliseconds: 20),
      ping: ping ?? (_) async => MindPingResult.ok,
    );
    addTearDown(controller.dispose);
    return _Rig(
      container,
      container.read(chatProvider.notifier) as _Notifier,
      controller,
      states,
      stamps,
    );
  }

  Future<void> answer(String text) async {
    chat.emit(text);
    await chat.finish();
    await _settle();
  }

  test('search off: no web tools and no forced search', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'What is new?',
        'newConversation': true,
        'search': false,
      }),
    );
    await _pump();
    expect(chat.offered.single, isEmpty);
    expect(rig.container.read(mindSearchOffNextProvider), isFalse);
    expect(rig.container.read(webSearchNextProvider), isFalse);
    await answer('From memory.');
  });

  test('search on with a tool model: tools and the hint, no forced search',
      () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'What is new?',
        'newConversation': true,
        'search': true,
      }),
    );
    await _pump();
    expect(chat.offered.single!.map((t) => t.name), [
      'web.search',
      'web.fetch',
    ]);
    expect(chat.requests.single.first.content, contains(mindSearchHint));
    expect(rig.container.read(webSearchNextProvider), isFalse);
    await answer('Found.');
  });

  test('searchInfo tells whether the model searches by itself', () async {
    final rig = await open();
    final info = await rig.controller.searchInfo();
    expect(info['byTools'], isTrue);
    expect(info['ready'], isA<bool>());
  });

  test('speak reads the answer and reports speaking until it ends', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('Hi there');
    expect(rig.states.last['speaking'], false);

    await rig.controller.speak();
    await _settle();
    final tts = rig.container.read(ttsProvider.notifier) as _SpeechTts;
    expect(tts.spoken, ['Hi there']);
    expect(rig.states.last['speaking'], true);

    tts.finish();
    await _settle();
    expect(rig.states.last['speaking'], false);
  });

  test('stopSpeaking stops the engine and a new question drops speech',
      () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('Hi there');
    await rig.controller.speak();
    await _settle();
    final tts = rig.container.read(ttsProvider.notifier) as _SpeechTts;

    rig.controller.stopSpeaking();
    await _settle();
    expect(tts.stops, 1);
    expect(rig.states.last['speaking'], false);

    await rig.controller.speak();
    await _settle();
    unawaited(
      rig.controller.ask({
        'requestId': 'r2',
        'text': 'Again',
        'newConversation': false,
      }),
    );
    await _pump();
    expect(tts.stops, 2);
  });

  test('speak does nothing before the answer is over', () async {
    final rig = await open();
    await rig.controller.speak();
    final tts = rig.container.read(ttsProvider.notifier) as _SpeechTts;
    expect(tts.spoken, isEmpty);
  });

  test('a new question opens a conversation and streams the answer', () async {
    final rig = await open();

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('Hi there');

    expect(rig.states.first['phase'], 'waiting');
    final last = rig.states.last;
    expect(last['requestId'], 'r1');
    expect(last['phase'], 'done');
    expect(last['text'], 'Hi there');
    expect(last['conversationId'], 'new-1');
    expect(last['model'], 'Model');
    expect(_created, 1);
  });

  test('the next question of the same panel continues the conversation',
      () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'First',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('One');

    unawaited(
      rig.controller.ask({
        'requestId': 'r2',
        'text': 'Second',
        'newConversation': false,
      }),
    );
    await _pump();
    await answer('Two');

    expect(_created, 1);
    expect(chat.requests.last.length, greaterThan(chat.requests.first.length));
    final last = rig.states.last;
    expect(last['requestId'], 'r2');
    expect(last['conversationId'], 'new-1');
    expect(last['text'], 'Two');
  });

  test('newConversation starts another conversation', () async {
    final rig = await open();
    for (final id in ['r1', 'r2']) {
      unawaited(
        rig.controller.ask({
          'requestId': id,
          'text': 'Question',
          'newConversation': true,
        }),
      );
      await _pump();
      await answer('Answer');
    }

    expect(_created, 2);
    expect(rig.states.last['conversationId'], 'new-2');
  });

  test('a new panel chat goes to the quick ask folder', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('Hi');

    expect(_folderIds, ['folder-1']);
    expect(_folderMade, 1);
    expect(rig.container.read(pendingNewChatFolderIdProvider), isNull);
  });

  test('a follow-up stays in the chat and makes no folder', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'First',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('One');
    unawaited(
      rig.controller.ask({
        'requestId': 'r2',
        'text': 'Second',
        'newConversation': false,
      }),
    );
    await _pump();
    await answer('Two');

    expect(_created, 1);
    expect(_folderIds, ['folder-1']);
    expect(_folderMade, 1);
    expect(rig.container.read(pendingNewChatFolderIdProvider), isNull);
  });

  test('two new panel chats share one folder', () async {
    final rig = await open();
    for (final id in ['r1', 'r2']) {
      unawaited(
        rig.controller.ask({
          'requestId': id,
          'text': 'Question',
          'newConversation': true,
        }),
      );
      await _pump();
      await answer('Answer');
    }

    expect(_folderIds, ['folder-1', 'folder-1']);
    expect(_folderMade, 1);
    expect(rig.container.read(pendingNewChatFolderIdProvider), isNull);
  });

  test('a panel chat left as New Chat gets the question as its title', () async {
    _titleNew = true;
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': '  How do I\nbake bread?  ',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('Like this.');

    expect(_renamed, ['How do I bake bread?']);
  });

  test('two different questions give two different titles', () async {
    _titleNew = true;
    final rig = await open();
    for (final item in [
      ['r1', 'What is the capital of France and why is it so famous around the world'],
      ['r2', 'How do I bake bread?'],
    ]) {
      unawaited(
        rig.controller.ask({
          'requestId': item[0],
          'text': item[1],
          'newConversation': true,
        }),
      );
      await _pump();
      await answer('Answer');
    }

    expect(_renamed, [
      'What is the capital of France and why is...',
      'How do I bake bread?',
    ]);
  });

  test('the screen note stays out of the fallback title', () async {
    _titleNew = true;
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Summarize this',
        'newConversation': true,
        'screen': {
          'note': 'screen of the app Notes',
          'text': "Text copied from the user's screen.\n--- page ---\nPAGE-TEXT",
        },
      }),
    );
    await _pump();
    await answer('Done.');

    expect(_renamed, ['Summarize this']);
  });

  test('the question waits for the resume of the last chat', () async {
    final rig = await open();
    final resume = Completer<void>();
    rig.notifier.resume = resume.future;

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    expect(chat.controllers, isEmpty);
    expect(_created, 0);
    expect(rig.states.last['phase'], 'waiting');

    resume.complete();
    await _pump();
    expect(chat.controllers, hasLength(1));
    await answer('Hi');
    expect(rig.states.last['phase'], 'done');
  });

  test('an unreachable server ends the question before anything is sent',
      () async {
    final pinged = <String>[];
    final rig = await open(
      ping: (server) async {
        pinged.add(server.id);
        return MindPingResult.unreachable;
      },
    );

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello secret',
        'newConversation': true,
      }),
    );
    await _pump();

    expect(pinged, ['server']);
    final last = rig.states.last;
    expect(last['phase'], 'error');
    final error = last['error'] as Map;
    expect(error['code'], 'server_unreachable');
    expect(error['message'].toString().contains('secret'), isFalse);
    expect(chat.controllers, isEmpty);
    expect(_created, 0);
    expect(rig.states.any((s) => s['phase'] == 'streaming'), isFalse);
  });

  test('retry pings again and sends the same question when the server is back',
      () async {
    var up = false;
    var pings = 0;
    final rig = await open(
      ping: (server) async {
        pings++;
        return up ? MindPingResult.ok : MindPingResult.unreachable;
      },
    );

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    expect((rig.states.last['error'] as Map)['code'], 'server_unreachable');
    expect(chat.controllers, isEmpty);

    up = true;
    unawaited(
      rig.controller.ask({
        'requestId': 'r2',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    expect(pings, 2);
    expect(chat.controllers, hasLength(1));
    await answer('Hi');
    expect(rig.states.last['phase'], 'done');
    expect(rig.states.last['requestId'], 'r2');
  });

  test('a server that is not checked (skipped) does not stop the question',
      () async {
    final rig = await open(ping: (server) async => MindPingResult.skipped);

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    expect(chat.controllers, hasLength(1));
    await answer('Hi');
    expect(rig.states.last['phase'], 'done');
  });

  test('stop during the ping keeps the question from starting', () async {
    final reply = Completer<MindPingResult>();
    final rig = await open(ping: (server) => reply.future);

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    expect(rig.states.last['phase'], 'waiting');

    await rig.controller.stop();
    reply.complete(MindPingResult.ok);
    await _pump();

    expect(rig.states.last['phase'], 'stopped');
    expect(chat.controllers, isEmpty);
    expect(_created, 0);
  });

  test('without a server the error is reported and nothing is sent', () async {
    final rig = await open(withServer: false);

    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();

    final last = rig.states.last;
    expect(last['phase'], 'error');
    expect((last['error'] as Map)['code'], 'no_model');
    expect(chat.controllers, isEmpty);
    expect(_created, 0);
  });

  test('a tool request is shown and approve lets the tool run', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'What is new?',
        'newConversation': true,
        'confirmSearch': true,
      }),
    );
    await _pump();
    chat.callTool('web.search', {'query': 'cats'});
    await chat.finish();
    await _pump();

    final waiting = rig.states.last;
    expect(waiting['phase'], 'approval');
    expect(waiting['approval'], {'name': 'web.search', 'query': 'cats'});
    expect(tools.executed, isEmpty);

    rig.controller.approve(true);
    await _pump();
    expect(tools.executed, ['web.search']);
    await answer('Cats are fine.');
    expect(rig.states.last['phase'], 'done');
    expect(rig.states.last['text'], contains('Cats are fine.'));
  });

  test('a request is rejected when the panel is gone', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'What is new?',
        'newConversation': true,
        'confirmSearch': true,
      }),
    );
    await _pump();
    chat.callTool('web.search', {'query': 'cats'});
    await chat.finish();
    await _pump();
    expect(rig.states.last['phase'], 'approval');

    rig.controller.panelClosed();
    await _pump();
    expect(tools.executed, isEmpty);
    expect(
      rig.container.read(chatProvider).pendingToolApproval,
      isNull,
    );
    await answer('Without search.');
  });

  test('after the answer a closed panel no longer rejects requests', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    await answer('Hi');
    expect(rig.states.last['phase'], 'done');
    rig.controller.panelClosed();

    // The user's own message in the same chat, now in the app.
    rig.container.read(confirmSearchNextProvider.notifier).set(true);
    unawaited(rig.notifier.sendMessage('My own question'));
    await _pump();
    chat.callTool('web.search', {'query': 'dogs'});
    await chat.finish();
    await _pump();
    expect(rig.container.read(chatProvider).pendingToolApproval, isNotNull);

    rig.notifier.approveTool(true);
    await _pump();
    expect(tools.executed, ['web.search']);
    await answer('Dogs.');
  });

  test('screen text rides on this request only, the chat keeps a note', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Summarize this',
        'newConversation': true,
        'screen': {
          'note': 'screen of the app Notes',
          'text': "Text copied from the user's screen.\n--- page ---\nPAGE-TEXT",
        },
      }),
    );
    await _pump();
    final sent = chat.requests.single
        .where((m) => m.role == MessageRole.user)
        .last;
    expect(sent.content, contains('PAGE-TEXT'));
    expect(sent.content, contains('Summarize this'));
    final kept = rig.container
        .read(chatProvider)
        .messages
        .where((m) => m.role == MessageRole.user)
        .single;
    expect(kept.content, 'Summarize this\n\n[screen of the app Notes]');
    expect(kept.content, isNot(contains('PAGE-TEXT')));
    expect(rig.container.read(mindScreenNextProvider), isNull);
    await answer('Done.');
  });

  test('the next question of the panel does not carry the screen text',
      () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Summarize this',
        'newConversation': true,
        'screen': {'note': 'screen of the app Notes', 'text': 'PAGE-TEXT'},
      }),
    );
    await _pump();
    await answer('One');

    unawaited(
      rig.controller.ask({
        'requestId': 'r2',
        'text': 'And then?',
        'newConversation': false,
      }),
    );
    await _pump();
    final users = chat.requests.last
        .where((m) => m.role == MessageRole.user)
        .map((m) => m.content)
        .join('\n');
    expect(users, isNot(contains('PAGE-TEXT')));
    expect(users, contains('[screen of the app Notes]'));
    expect(users, contains('And then?'));
    await answer('Two');
  });

  test('without a screen or with an empty one nothing is added', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    expect(
      chat.requests.single.where((m) => m.role == MessageRole.user).last.content,
      'Hello',
    );
    await answer('Hi');

    unawaited(
      rig.controller.ask({
        'requestId': 'r2',
        'text': 'Again',
        'newConversation': true,
        'screen': {'note': 'screen of the app Notes', 'text': '   '},
      }),
    );
    await _pump();
    expect(
      chat.requests.last.where((m) => m.role == MessageRole.user).last.content,
      'Again',
    );
    await answer('Hi again');
  });

  test('the screen argument is read safely', () {
    expect(mindScreenFrom(null), isNull);
    expect(mindScreenFrom('x'), isNull);
    expect(mindScreenFrom({'note': 'a', 'text': ''}), isNull);
    final part = mindScreenFrom({'note': 'a [b]\nc', 'text': 'T'})!;
    expect(part.note, 'a b c');
    expect(part.text, 'T');
    expect(mindScreenFrom({'text': 'T'})!.note, '');
    expect(mindWithScreenNote('Q', ''), 'Q');
    expect(mindWithScreenNote('Q', 'n'), 'Q\n\n[n]');
  });

  test('stop ends the reply', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    chat.emit('Part');
    await _pump();

    await rig.controller.stop();
    await _settle();

    expect(rig.states.last['phase'], 'stopped');
  });

  test('a chat switched in the app turns the phase into elsewhere', () async {
    final rig = await open();
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    rig.container
        .read(conv.activeConversationIdProvider.notifier)
        .setActiveConversationId('other');
    await answer('Hi');

    expect(rig.states.last['phase'], 'elsewhere');
  });

  test('states are sent no more often than the throttle', () async {
    final rig = await open(throttle: const Duration(milliseconds: 80));
    unawaited(
      rig.controller.ask({
        'requestId': 'r1',
        'text': 'Hello',
        'newConversation': true,
      }),
    );
    await _pump();
    chat.emit('a');
    chat.emit('b');
    await chat.finish();
    await Future<void>.delayed(const Duration(milliseconds: 600));

    expect(rig.states.length, greaterThan(1));
    expect(rig.states.last['phase'], 'done');
    for (var i = 1; i < rig.stamps.length; i++) {
      expect(
        rig.stamps[i].difference(rig.stamps[i - 1]).inMilliseconds,
        greaterThanOrEqualTo(70),
      );
    }
  });

  test('sources come from completed searches, http and https only', () {
    ToolEvent event(
      String name,
      ToolEventStatus status,
      String? result,
    ) => ToolEvent(
      eventId: 'e',
      timestamp: DateTime.utc(2026),
      status: status,
      toolName: name,
      providerType: ToolProviderType.builtIn,
      result: result,
    );

    final sources = mindSourcesFrom([
      event(
        'web.search',
        ToolEventStatus.completed,
        '[{"title":"A","url":"https://a.com/x"},'
            '{"title":"B","url":"javascript:alert(1)"},'
            '{"title":"A again","url":"https://a.com/x"},'
            '{"title":"","url":"https://b.org"}]',
      ),
      event('web.search', ToolEventStatus.failed, '[{"url":"https://c.com"}]'),
      event('web.fetch', ToolEventStatus.completed, '[{"url":"https://d.com"}]'),
      event('web.search', ToolEventStatus.completed, 'No results found.'),
    ]);

    expect(sources, [
      {'title': 'A', 'url': 'https://a.com/x'},
      {'title': 'b.org', 'url': 'https://b.org'},
    ]);
  });
}

Future<void> _pump() async {
  for (var i = 0; i < 40; i++) {
    await Future<void>.delayed(Duration.zero);
  }
}

/// Long enough for the "done" grace period of the controller under test.
Future<void> _settle() => Future<void>.delayed(const Duration(milliseconds: 80));

class _SpeechTts extends TtsNotifier {
  final List<String> spoken = [];
  int stops = 0;

  @override
  TtsState build() => const TtsState();

  @override
  Future<void> speak(
    String text, {
    EngineId? engineId,
    String? voiceId,
    bool isPreview = false,
    String? messageId,
    String? conversationId,
  }) async {
    spoken.add(text);
    state = state.copyWith(isSpeaking: true, playingContent: text);
  }

  @override
  Future<void> stop() async {
    stops++;
    state = const TtsState();
  }

  void finish() => state = const TtsState();
}

class _Rig {
  _Rig(this.container, this.notifier, this.controller, this.states, this.stamps);

  final ProviderContainer container;
  final _Notifier notifier;
  final QuickAskController controller;
  final List<Map<String, Object?>> states;
  final List<DateTime> stamps;
}

class _Notifier extends ChatNotifier {
  final List<Message> saved = [];
  Future<void> resume = Future<void>.value();

  @override
  ChatState build() => const ChatState();

  @override
  Future<void> get mindResumeDone => resume;

  @override
  Future<List<Message>> loadConversationMessages(String conversationId) async {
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
  final executed = <String>[];

  @override
  Future<List<ToolDefinition>> listTools() async => [
    for (final name in ['web.search', 'web.fetch'])
      ToolDefinition(
        name: name,
        description: name,
        inputSchema: const {'type': 'object'},
        providerType: ToolProviderType.builtIn,
      ),
  ];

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
  Future<List<Conversation>> build() async => [];

  @override
  Future<Conversation> createConversation({
    String? title,
    String? personaId,
    String? systemPrompt,
    String? serverId,
    String? modelId,
    bool? mcpEnabled,
    bool isTemporary = false,
    String? folderId,
  }) async {
    _created++;
    _folderIds.add(folderId);
    final made = Conversation(
      id: 'new-$_created',
      title: _titleNew ? 'New Chat' : (title ?? 'New Chat'),
      createdAt: DateTime.utc(2026),
      updatedAt: DateTime.utc(2026),
      serverId: serverId,
      modelId: modelId,
    );
    if (_titleNew) state = AsyncData([...?state.value, made]);
    return made;
  }

  @override
  Future<void> renameConversation(String id, String newTitle) async {
    _renamed.add(newTitle);
    state = AsyncData([
      for (final c in state.value ?? <Conversation>[])
        if (c.id == id) c.copyWith(title: newTitle) else c,
    ]);
  }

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

class _Folders extends conv.ConversationFoldersNotifier {
  @override
  Future<List<ConversationFolder>> build() async => [];

  @override
  Future<ConversationFolder> createFolder(String name) async {
    _folderMade++;
    final folder = ConversationFolder(
      id: 'folder-$_folderMade',
      name: name,
      createdAt: DateTime.utc(2026),
    );
    state = AsyncData([...?state.value, folder]);
    return folder;
  }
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
