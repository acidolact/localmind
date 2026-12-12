import 'dart:async';
import 'dart:convert';
import 'dart:io' show File;

import 'package:flutter_riverpod/flutter_riverpod.dart'
    show ProviderContainer, ProviderSubscription;

import '../core/models/enums.dart'
    show MessageRole, MessageStatus, OnDeviceEngineStatus;
import '../core/providers/app_providers.dart' show settingsProvider;
import '../features/chat/data/models/message.dart' show Message;
import '../features/chat/data/mind_android_tools.dart'
    show mindAndroidPanelArgs;
import '../features/chat/data/mind_message_tools.dart' show mindEditedReply;
import '../features/chat/data/mind_tool_policy.dart'
    show mindMayOfferWebTools, mindSearchHint;
import '../features/chat/data/tools/tool_event.dart'
    show ToolEvent, ToolEventStatus;
import '../features/chat/data/tools/web/web_tool_provider.dart'
    show WebToolProvider;
import '../features/chat/providers/chat_notifier.dart' show chatProvider;
// Mind: the folder of the panel chats (T59a).
import '../features/chat/providers/chat_origin_provider.dart'
    show pendingNewChatFolderIdProvider;
// Mind: the fallback title of a panel chat (T59b).
import '../features/chat/providers/chat_service_providers.dart'
    show titleGenerationServiceProvider;
import '../features/chat/providers/confirm_search_next_provider.dart'
    show confirmSearchNextProvider;
import '../features/chat/providers/mind_screen_next_provider.dart'
    show mindScreenNextProvider;
import '../features/chat/providers/mind_search_off_next_provider.dart'
    show mindSearchOffNextProvider;
import '../features/chat/providers/tooling_providers.dart'
    show webSearchReadyProvider;
import '../features/chat/providers/turn_instruction_provider.dart'
    show turnInstructionProvider;
import '../features/chat/providers/model_selection_providers.dart'
    show activeChatTargetProvider, selectedModelProvider;
import '../features/chat/providers/web_search_next_provider.dart'
    show webSearchNextProvider;
import '../features/conversations/providers/conversation_providers.dart'
    as conv;
import '../features/models/data/models/model_info.dart' show ModelInfo;
import '../features/on_device/providers/on_device_providers.dart'
    show onDeviceEngineProvider;
// Mind: the server to ping before a question (T63b).
import '../features/servers/data/models/server.dart' show Server;
import '../features/servers/providers/server_providers.dart'
    show activeServerIdProvider, availableModelsProvider, serversProvider;
import '../features/tts/providers/tts_providers.dart'
    show TtsState, ttsProvider;
import 'mind_quick_ask_folder.dart' show mindQuickAskFolderId;
// Mind: quick check that the server answers (T63b).
import 'mind_server_ping.dart' show MindPingResult, mindPingServer;

/// Sources of the completed `web.search` calls: `{title, url}`, http(s) only,
/// each address once, in the order of the calls.
List<Map<String, String>> mindSourcesFrom(Iterable<ToolEvent> events) {
  final seen = <String>{};
  final out = <Map<String, String>>[];
  for (final event in events) {
    if (event.toolName != WebToolProvider.searchTool ||
        event.status != ToolEventStatus.completed) {
      continue;
    }
    final raw = event.result;
    if (raw == null) continue;
    Object? data;
    try {
      data = jsonDecode(raw);
    } catch (_) {
      continue;
    }
    if (data is! List) continue;
    for (final item in data) {
      if (item is! Map) continue;
      final url = item['url'];
      final title = item['title'];
      if (url is! String) continue;
      final uri = Uri.tryParse(url);
      if (uri == null ||
          uri.host.isEmpty ||
          (uri.scheme != 'http' && uri.scheme != 'https')) {
        continue;
      }
      if (!seen.add(url)) continue;
      out.add({
        'title': title is String && title.trim().isNotEmpty
            ? title.trim()
            : uri.host,
        'url': url,
      });
    }
  }
  return out;
}

/// The screen the panel attached to a question: [note] for the chat history,
/// [text] for this request only. Never logged.
class MindScreenPart {
  const MindScreenPart(this.note, this.text);

  final String note;
  final String text;
}

/// Reads the `screen` argument of `ask`: `{note, text}`. Null when it is
/// missing or has no text. The note is one line without square brackets.
MindScreenPart? mindScreenFrom(Object? raw) {
  if (raw is! Map) return null;
  final text = raw['text'];
  if (text is! String || text.trim().isEmpty) return null;
  final note = raw['note'];
  final clean = note is String
      ? note.replaceAll(RegExp(r'[\[\]]'), ' ').replaceAll(RegExp(r'\s+'), ' ').trim()
      : '';
  return MindScreenPart(clean, text);
}

/// The question with the note of the attached screen at its end.
String mindWithScreenNote(String text, String note) =>
    note.isEmpty ? text : '$text\n\n[$note]';

class _Target {
  const _Target.ok(this.label, this.vision, [this.tools = false])
    : code = null,
      message = null;
  const _Target.fail(this.code, this.message)
    : label = '',
      vision = false,
      tools = false;

  final String label;
  final bool vision;

  /// The model gets the web tools and searches by itself (D15).
  final bool tools;
  final String? code;
  final String? message;
}

/// Runs one quick question through the app's own chat and reports its state
/// as plain maps. Holds no logic of the chat itself: it picks the model,
/// starts the send and watches `chatProvider`. Question and answer text are
/// never logged.
class QuickAskController {
  QuickAskController(
    this._container,
    this._emit, {
    this.throttle = const Duration(milliseconds: 80),
    this.doneGrace = const Duration(milliseconds: 400),
    this.readyTimeout = const Duration(seconds: 15),
    this.speechGrace = const Duration(seconds: 3),
    // Mind: for tests, the real ping is the default (T63b).
    this.ping = mindPingServer,
  });

  final ProviderContainer _container;
  final void Function(Map<String, Object?> state) _emit;

  /// Least time between two states sent to Kotlin.
  final Duration throttle;

  /// How long "done" must hold before it is sent (a tool round briefly looks
  /// like "not streaming").
  final Duration doneGrace;
  final Duration readyTimeout;

  /// How long a started speech may stay silent before it counts as failed.
  final Duration speechGrace;

  // Mind: the check that the server answers, before a question (T63b).
  final Future<MindPingResult> Function(Server server) ping;

  int _epoch = 0;
  ProviderSubscription<dynamic>? _sub;
  Timer? _timer;
  Timer? _doneTimer;
  bool _doneSettled = false;
  String? _lastKey;
  DateTime? _lastEmit;

  String _requestId = '';
  String? _convId;
  String? _lastConvId;
  int _base = 0;
  String _model = '';
  bool _vision = false;
  String _text = '';
  // Mind: the clean question of this request, for the fallback title (T59b).
  String _question = '';
  List<Map<String, String>> _sources = const [];
  bool _sendStarted = false;
  bool _sendFinished = false;
  bool _stopped = false;
  bool _panelOpen = false;

  /// The answer of this question is over (done, stopped, error, elsewhere).
  bool _ended = false;
  Map<String, Object?>? _failed;
  // Mind: the server of the resolved target, for the ping (T63b).
  Server? _pingServer;

  /// The panel started a speech and it has not ended.
  bool _speaking = false;

  /// The speech engine was seen playing since [_speaking] became true.
  bool _speechSeen = false;
  ProviderSubscription<dynamic>? _speechSub;
  Timer? _speechTimer;

  /// Starts a question. Never throws; problems are sent as an `error` state.
  Future<void> ask(Map<Object?, Object?> args) async {
    final epoch = _begin(args);
    try {
      await _run(epoch, args);
    } catch (_) {
      if (epoch == _epoch) _fail('internal', 'Quick ask failed');
    }
  }

  /// Stops the reply (or the question that has not been sent yet).
  Future<void> stop() async {
    _stopped = true;
    if (!_sendStarted) {
      _epoch++;
      _closeSub();
      _publish(_frame('stopped'));
      return;
    }
    await _container.read(chatProvider.notifier).cancelStream();
    _schedule();
  }

  /// What the panel needs for its search switch: `ready` (search is set up
  /// and on) and `byTools` (the model of the app searches by itself, the first
  /// value of the switch). Never throws.
  Future<Map<String, Object?>> searchInfo() async {
    final target = _container.read(activeChatTargetProvider);
    final server = target.server;
    final byTools =
        server != null &&
        mindMayOfferWebTools(
          serverType: server.type,
          modelSupportsToolUse: target.selectedModel?.supportsToolUse ?? false,
        );
    var ready = false;
    try {
      ready = await _container.read(webSearchReadyProvider.future);
    } catch (_) {
      // Search is not ready; the switch stays off.
    }
    return {'ready': ready, 'byTools': byTools};
  }

  /// Answers the open tool request.
  void approve(bool ok, {String? text}) {
    if (!_sendStarted) return;
    final pending = _container.read(chatProvider).pendingToolApproval;
    if (pending == null) return;
    var allowed = ok;
    // Mind: a text the person wrote replaces the model's reply text; a text
    // that is empty after cleaning, or a failed swap, refuses the request.
    if (ok && text != null) {
      final clean = mindEditedReply(pending.toolCall.name, text);
      if (clean == null) {
        allowed = false;
      } else {
        try {
          pending.toolCall.arguments['text'] = clean;
        } on UnsupportedError {
          allowed = false;
        }
      }
    }
    _container.read(chatProvider.notifier).approveTool(allowed, pending);
  }

  /// The panel is gone: a tool request of this question, open now or arriving
  /// while the reply runs, is rejected. The reply itself keeps running. Once
  /// the reply is over nothing is rejected any more and the watch ends.
  void panelClosed() {
    _panelOpen = false;
    _dropSpeech();
    if (!_sendStarted) return;
    if (_ended) {
      _closeSub();
      return;
    }
    _rejectPending();
  }

  /// Rejects the open tool request, only while this question's reply runs and
  /// the app has this question's chat open.
  void _rejectPending() {
    if (!_sendStarted || _ended || _convId == null) return;
    if (_container.read(conv.activeConversationIdProvider) != _convId) return;
    final pending = _container.read(chatProvider).pendingToolApproval;
    if (pending != null) {
      _container.read(chatProvider.notifier).approveTool(false, pending);
    }
  }

  /// Makes the app's open chat the one of this question. True when it is.
  Future<bool> openInChat() async {
    final id = _convId ?? _lastConvId;
    if (id == null) return false;
    if (_container.read(conv.activeConversationIdProvider) == id) return true;
    final all = await _container.read(conv.conversationsProvider.future);
    final target = all.where((c) => c.id == id).firstOrNull;
    if (target == null) return false;
    await _container.read(chatProvider.notifier).loadConversation(target);
    return true;
  }

  /// Reads the answer aloud with the app's speech engine, the same one as the
  /// "read aloud" button of a chat message. Only when the answer is over.
  Future<void> speak() async {
    if (_speaking || !_ended || _text.trim().isEmpty) return;
    final epoch = _epoch;
    final tts = _container.read(ttsProvider.notifier);
    _speaking = true;
    _speechSeen = false;
    _speechSub?.close();
    _speechSub = _container.listen(
      ttsProvider,
      (_, next) => _onSpeech(epoch, next),
    );
    _schedule();
    try {
      if (_speechActive(_container.read(ttsProvider))) await tts.stop();
      await tts.speak(_text, conversationId: _convId);
    } catch (_) {
      // A speech error only ends the speech.
    }
    if (!_speaking || epoch != _epoch) return;
    if (_speechActive(_container.read(ttsProvider)) || _speechSeen) return;
    _speechTimer?.cancel();
    _speechTimer = Timer(speechGrace, () {
      _speechTimer = null;
      if (epoch == _epoch && _speaking && !_speechSeen) _endSpeech();
    });
  }

  /// Stops the speech the panel started.
  void stopSpeaking() {
    if (!_speaking) return;
    _dropSpeech();
    _schedule();
  }

  bool _speechActive(TtsState s) =>
      s.isSpeaking || s.isPaused || s.isInitializing;

  void _onSpeech(int epoch, TtsState next) {
    if (epoch != _epoch || !_speaking) return;
    if (_speechActive(next)) {
      _speechSeen = true;
      return;
    }
    if (_speechSeen) _endSpeech();
  }

  /// The speech is over by itself: tell Kotlin, do not touch the engine.
  void _endSpeech() {
    _speaking = false;
    _speechSeen = false;
    _speechSub?.close();
    _speechSub = null;
    _speechTimer?.cancel();
    _speechTimer = null;
    _schedule();
  }

  /// The speech must stop now (new question, panel closed, dispose).
  void _dropSpeech() {
    if (!_speaking) return;
    _speaking = false;
    _speechSeen = false;
    _speechSub?.close();
    _speechSub = null;
    _speechTimer?.cancel();
    _speechTimer = null;
    unawaited(_stopTts());
  }

  Future<void> _stopTts() async {
    try {
      await _container.read(ttsProvider.notifier).stop();
    } catch (_) {
      // The container may be gone already.
    }
  }

  void dispose() {
    _dropSpeech();
    _epoch++;
    _closeSub();
    _timer?.cancel();
    _timer = null;
    _doneTimer?.cancel();
    _doneTimer = null;
  }

  int _begin(Map<Object?, Object?> args) {
    _epoch++;
    _closeSub();
    _timer?.cancel();
    _timer = null;
    _doneTimer?.cancel();
    _doneTimer = null;
    _dropSpeech();
    _doneSettled = false;
    _lastKey = null;
    _lastEmit = null;
    _requestId = args['requestId']?.toString() ?? '';
    _convId = null;
    _base = 0;
    _model = '';
    _vision = false;
    _text = '';
    _sources = const [];
    _sendStarted = false;
    _sendFinished = false;
    _stopped = false;
    _panelOpen = true;
    _ended = false;
    _failed = null;
    _pingServer = null;
    return _epoch;
  }

  Future<void> _run(int epoch, Map<Object?, Object?> args) async {
    final text = (args['text'] ?? '').toString().trim();
    _question = text;
    final files = _files(args['files']);
    final screen = mindScreenFrom(args['screen']);
    if (text.isEmpty && files.isEmpty) {
      _fail('empty', 'The question is empty');
      return;
    }
    _publish(_frame('waiting'));

    // The resume of the last chat starts with the chat provider and would
    // replace a new conversation if it finished after it.
    try {
      await _container
          .read(conv.conversationsProvider.future)
          .timeout(readyTimeout);
      await _container
          .read(chatProvider.notifier)
          .mindResumeDone
          .timeout(readyTimeout);
    } on TimeoutException {
      if (epoch == _epoch) _fail('not_ready', 'Mind is still starting');
      return;
    }
    if (epoch != _epoch) return;

    final target = await _resolveTarget();
    if (epoch != _epoch) return;
    if (target.code != null) {
      _fail(target.code!, target.message!);
      return;
    }
    _model = target.label;
    _vision = target.vision;

    // Mind: a server that does not answer ends the question now, before a chat
    // is made or anything is sent (T63b). Retry asks again and pings again.
    final pingServer = _pingServer;
    if (pingServer != null) {
      final reached = await ping(pingServer);
      if (epoch != _epoch) return;
      if (reached == MindPingResult.unreachable) {
        _fail('server_unreachable', 'The server does not answer');
        return;
      }
    }

    final notifier = _container.read(chatProvider.notifier);
    final active = _container.read(conv.activeConversationIdProvider);
    final keep =
        args['newConversation'] != true &&
        _lastConvId != null &&
        active == _lastConvId;
    if (!keep) {
      await notifier.startNewConversation();
      if (epoch != _epoch) return;
    }
    // Mind: a new panel chat goes to the "Quick ask" folder (T59a, D23).
    String? folderId;
    if (!keep) {
      folderId = await mindQuickAskFolderId(_container);
      if (epoch != _epoch) return;
    }
    _convId = keep ? _lastConvId : null;
    _base = _container.read(chatProvider).messages.length;

    _sub = _container.listen(chatProvider, (_, _) => _onChat(epoch));
    // Mind: one switch (D15). On: a model with tools searches by itself, any
    // other gets the forced search. Off: no web tools and no forced search.
    final search = args['search'];
    if (search == true && target.tools) {
      _container.read(turnInstructionProvider.notifier).set(mindSearchHint);
    } else if (search == true) {
      _container.read(webSearchNextProvider.notifier).set(true);
    } else if (search == false) {
      _container.read(mindSearchOffNextProvider.notifier).set(true);
    }
    if (args['confirmSearch'] == true) {
      _container.read(confirmSearchNextProvider.notifier).set(true);
    }
    // Mind: the screen text rides on this request only (T13b).
    if (screen != null) {
      _container.read(mindScreenNextProvider.notifier).set(screen.text);
    }
    // Mind: the chat created by this send takes the folder (T59a).
    if (folderId != null) {
      _container.read(pendingNewChatFolderIdProvider.notifier).set(folderId);
    }
    _sendStarted = true;
    // The send takes both flags before its first await; clear what it left.
    final sent = notifier.sendMessage(
      screen == null ? text : mindWithScreenNote(text, screen.note),
      attachments: files.isEmpty ? null : files,
    );
    _container.read(webSearchNextProvider.notifier).set(false);
    _container.read(confirmSearchNextProvider.notifier).set(false);
    _container.read(mindSearchOffNextProvider.notifier).set(false);
    _container.read(turnInstructionProvider.notifier).clear();
    _container.read(mindScreenNextProvider.notifier).set(null);
    _schedule();

    await sent;
    // Mind: an unused folder mark must not reach a later chat (T59a).
    if (folderId != null && epoch == _epoch) {
      _container.read(pendingNewChatFolderIdProvider.notifier).set(null);
    }
    if (epoch != _epoch) return;
    _sendFinished = true;
    _onChat(epoch);
  }

  /// The server and model the app itself would use: the default model of the
  /// settings, else the chat's current pair. No model is loaded here.
  Future<_Target> _resolveTarget() async {
    final settings = _container.read(settingsProvider);
    final modelId = settings.defaultModelId;
    final serverId = settings.defaultModelServerId;
    if (modelId != null &&
        modelId.isNotEmpty &&
        serverId != null &&
        serverId.isNotEmpty) {
      final servers = await _container.read(serversProvider.future);
      final server = servers.where((s) => s.id == serverId).firstOrNull;
      if (server == null) {
        return const _Target.fail(
          'server_not_found',
          'The server of the default model is no longer available',
        );
      }
      var model = ModelInfo(
        id: modelId,
        name: modelId,
        serverId: server.id,
        serverType: server.type,
      );
      try {
        final available = await _container.read(
          availableModelsProvider(server.id).future,
        );
        final found = available
            .whereType<ModelInfo>()
            .where((m) => m.id == modelId && !m.isImageGeneration)
            .firstOrNull;
        if (found != null) model = found;
      } catch (_) {
        // The model list is optional; the id alone is enough to send.
      }
      if (server.isOnDevice) {
        final engine = _container.read(onDeviceEngineProvider);
        if (engine.status != OnDeviceEngineStatus.loaded ||
            engine.loadedModelId != modelId) {
          return const _Target.fail(
            'model_not_loaded',
            'The on-device model is not loaded. Open Mind and load it.',
          );
        }
      }
      _pingServer = server; // Mind: T63b
      _container.read(activeServerIdProvider.notifier).setActiveServer(server);
      _container.read(selectedModelProvider.notifier).setModel(model);
      return _Target.ok(
        model.displayName,
        model.supportsVision,
        mindMayOfferWebTools(
          serverType: server.type,
          modelSupportsToolUse: model.supportsToolUse,
        ),
      );
    }
    final current = _container.read(activeChatTargetProvider);
    if (!current.isReady) {
      return const _Target.fail(
        'no_model',
        'No server or model is set up in Mind',
      );
    }
    final currentServer = current.server;
    _pingServer = currentServer; // Mind: T63b
    return _Target.ok(
      current.modelLabel,
      current.selectedModel?.supportsVision ?? false,
      currentServer != null &&
          mindMayOfferWebTools(
            serverType: currentServer.type,
            modelSupportsToolUse: current.selectedModel?.supportsToolUse ?? false,
          ),
    );
  }

  List<File> _files(Object? raw) {
    if (raw is! List) return const [];
    final out = <File>[];
    for (final item in raw) {
      if (item is! Map) continue;
      final path = item['path'];
      if (path is String && path.isNotEmpty) out.add(File(path));
    }
    return out;
  }

  void _onChat(int epoch) {
    if (epoch != _epoch) return;
    if (!_panelOpen) _rejectPending();
    _schedule();
  }

  void _closeSub() {
    _sub?.close();
    _sub = null;
  }

  void _fail(String code, String message) {
    _failed = {'code': code, 'message': message};
    _publish(_frame('error', error: _failed));
  }

  void _schedule() {
    final last = _lastEmit;
    final wait = last == null
        ? Duration.zero
        : throttle - DateTime.now().difference(last);
    if (wait <= Duration.zero) {
      _flush();
    } else {
      _timer ??= Timer(wait, _flush);
    }
  }

  void _flush() {
    _timer?.cancel();
    _timer = null;
    final frame = _snapshot();
    if (frame['phase'] == 'done' && !_doneSettled) {
      final doneEpoch = _epoch;
      _doneTimer ??= Timer(doneGrace, () {
        _doneTimer = null;
        _doneSettled = true;
        // Mind: a panel chat must not stay "New Chat" (T59b).
        unawaited(_retitle(doneEpoch));
        _schedule();
      });
      return;
    }
    if (frame['phase'] != 'done') {
      _doneSettled = false;
      _doneTimer?.cancel();
      _doneTimer = null;
    }
    _publish(frame);
  }

  /// Mind: the app titles a chat only after exactly one assistant message; a
  /// tool round gives two and the chat stays "New Chat". Then the clean
  /// question becomes the title (T59b).
  Future<void> _retitle(int epoch) async {
    try {
      final id = _convId;
      final question = _question.replaceAll(RegExp(r'\s+'), ' ').trim();
      if (epoch != _epoch || id == null || question.isEmpty) return;
      final notifier = _container.read(chatProvider.notifier);
      if (notifier.isTitleGenerationInFlight(id)) return;
      final chat = _container
          .read(conv.conversationsProvider)
          .value
          ?.where((c) => c.id == id)
          .firstOrNull;
      if (chat == null || chat.isTemporary || chat.title != 'New Chat') return;
      final title = _container
          .read(titleGenerationServiceProvider)
          .truncateFirstMessageTitle(question, maxLength: 40);
      await _container
          .read(conv.conversationsProvider.notifier)
          .renameConversation(id, title);
    } catch (_) {
      // A missing title must not break the panel.
    }
  }

  void _publish(Map<String, Object?> frame) {
    final key = jsonEncode(frame);
    if (key == _lastKey) return;
    _lastKey = key;
    _lastEmit = DateTime.now();
    final phase = frame['phase'];
    _ended =
        phase == 'done' ||
        phase == 'stopped' ||
        phase == 'error' ||
        phase == 'elsewhere';
    _emit(frame);
    if (_ended && !_panelOpen) {
      _closeSub();
      _timer?.cancel();
      _timer = null;
      _doneTimer?.cancel();
      _doneTimer = null;
    }
  }

  Map<String, Object?> _frame(
    String phase, {
    Map<String, Object?>? tool,
    Map<String, Object?>? approval,
    Map<String, Object?>? error,
  }) => {
    'requestId': _requestId,
    'conversationId': _convId,
    'phase': phase,
    'text': _text,
    'model': _model,
    'vision': _vision,
    'sources': _sources,
    'speaking': _speaking,
    'tool': ?tool,
    'approval': ?approval,
    'error': ?error,
  };

  Map<String, Object?> _snapshot() {
    final failed = _failed;
    if (failed != null) return _frame('error', error: failed);

    final chat = _container.read(chatProvider);
    final active = _container.read(conv.activeConversationIdProvider);

    final turn = <Message>[
      if (chat.messages.length > _base) ...chat.messages.skip(_base),
    ];
    final live = chat.streamingMessage;
    if (live != null &&
        (_convId == null || live.conversationId == _convId) &&
        !chat.messages.take(_base).any((m) => m.id == live.id)) {
      final index = turn.indexWhere((m) => m.id == live.id);
      if (index >= 0) {
        turn[index] = live;
      } else {
        turn.add(live);
      }
    }
    if (_convId == null && turn.isNotEmpty) {
      _convId = turn.first.conversationId;
      _lastConvId = _convId;
    }
    if (_convId != null && active != _convId) return _frame('elsewhere');

    final assistants = turn
        .where((m) => m.role == MessageRole.assistant)
        .toList();
    _text = assistants
        .map((m) => m.content.trim())
        .where((t) => t.isNotEmpty)
        .join('\n\n');
    final events = [for (final m in assistants) ...?m.toolEvents];
    _sources = mindSourcesFrom(events);

    final pending = chat.pendingToolApproval;
    if (pending != null) {
      return _frame(
        'approval',
        approval: _callMap(pending.toolCall.name, pending.toolCall.arguments),
      );
    }
    final tool = events.isEmpty
        ? null
        : {
            ..._callMap(events.last.toolName, events.last.arguments),
            'status': _status(events.last.status),
          };

    if (turn.isEmpty) {
      if (!_sendFinished) return _frame('waiting');
      return _frame(
        'error',
        error: {
          'code': 'not_sent',
          'message': chat.errorMessage ?? 'The question was not sent',
        },
      );
    }
    if (chat.isStreaming || chat.isLoading) {
      return _frame('streaming', tool: tool);
    }
    if (_stopped) return _frame('stopped', tool: tool);
    final last = assistants.lastOrNull;
    if (chat.errorMessage != null || last?.status == MessageStatus.error) {
      return _frame(
        'error',
        tool: tool,
        error: {
          'code': 'chat',
          'message': chat.errorMessage ?? last?.errorMessage ?? 'Error',
        },
      );
    }
    return _frame('done', tool: tool);
  }

  Map<String, Object?> _callMap(String name, Map<String, dynamic>? arguments) {
    final query = arguments?['query'];
    final url = arguments?['url'];
    return {
      'name': name,
      if (query is String && query.trim().isNotEmpty) 'query': query,
      if (url is String && url.trim().isNotEmpty) 'url': url,
      // The checked arguments of a phone tool (T28), for the request line.
      'args': ?mindAndroidPanelArgs(name, arguments),
    };
  }

  String _status(ToolEventStatus status) {
    switch (status) {
      case ToolEventStatus.completed:
        return 'done';
      case ToolEventStatus.failed:
      case ToolEventStatus.rejected:
        return 'failed';
      case ToolEventStatus.requested:
      case ToolEventStatus.approved:
      case ToolEventStatus.running:
        return 'running';
    }
  }
}
