import 'dart:async';

import '../../../core/models/enums.dart';
import '../../servers/data/models/server.dart';
import 'chat_service.dart';
import 'models/chat_parameters.dart';
import 'models/message.dart';

/// System prompt of the request that writes the search query.
const mindSearchQuerySystem =
    'Write one web search query for the user\'s last message. Describe the '
    'pages wanted in plain language, include names, dates and the language of '
    'the likely sources. Reply with the query only.';

final _thinkBlock = RegExp(r'<think>.*?</think>', dotAll: true);
final _edgeQuotes = RegExp(r'''^["'`“”«»]+|["'`“”«»]+$''');
final _spaces = RegExp(r'\s+');

/// A model's reply as one line of query text: no `<think>` part, no quotes
/// around it, no line breaks. An empty result gives [fallback].
String mindCleanSearchQuery(String raw, String fallback) {
  var text = raw.replaceAll(_thinkBlock, '');
  final close = text.lastIndexOf('</think>');
  if (close != -1) text = text.substring(close + '</think>'.length);
  final open = text.indexOf('<think>');
  if (open != -1) text = text.substring(0, open);
  text = text.replaceAll(_spaces, ' ').trim();
  text = text.replaceAll(_edgeQuotes, '').trim();
  return text.isEmpty ? fallback : text;
}

String _shorten(String text) =>
    text.length > 1500 ? text.substring(0, 1500) : text;

/// Up to 5 last messages of [history] (the current one included) that the
/// query request may see. Only the last one keeps its attachments.
List<Message> mindSearchQueryMessages(List<Message> history) {
  final usable = [
    for (final m in history)
      if ((m.role == MessageRole.user || m.role == MessageRole.assistant) &&
          m.status != MessageStatus.error &&
          (m.content.trim().isNotEmpty ||
              (m.attachmentPaths?.isNotEmpty ?? false)))
        m,
  ];
  var from = usable.length > 5 ? usable.length - 5 : 0;
  while (from < usable.length && usable[from].role == MessageRole.assistant) {
    from++;
  }
  final last = usable.sublist(from);
  return [
    for (var i = 0; i < last.length; i++)
      Message(
        id: 'search-query-$i',
        conversationId: last[i].conversationId,
        role: last[i].role,
        content: _shorten(last[i].content),
        createdAt: last[i].createdAt,
        attachmentPaths: i == last.length - 1 ? last[i].attachmentPaths : null,
      ),
  ];
}

/// Asks the model for one web search query for the last message of
/// [history]. No tools, no reasoning, 200 tokens, [timeout]. Any failure, an
/// empty reply, the timeout or [isCancelled] gives [fallback]. Never throws.
Future<String> mindSearchQuery({
  required ChatService chatService,
  required Server server,
  required String modelId,
  required List<Message> history,
  required ChatParameters params,
  required String fallback,
  required bool Function() isCancelled,
  DateTime? now,
  Duration timeout = const Duration(seconds: 20),
}) async {
  if (isCancelled()) return fallback;
  final date = (now ?? DateTime.now()).toIso8601String().split('T').first;
  final queryParams = params.copyWith(
    maxTokens: 200,
    temperature: 0.2,
    systemPrompt: '$mindSearchQuerySystem Today is $date.',
    reasoningEnabled: params.reasoningEnabled == null ? null : false,
  );
  final buffer = StringBuffer();
  final done = Completer<void>();
  var failed = false;
  void finish() {
    if (!done.isCompleted) done.complete();
  }

  StreamSubscription<ChatResponse>? subscription;
  Timer? watch;
  try {
    subscription = chatService
        .sendMessage(
          server: server,
          modelId: modelId,
          messages: mindSearchQueryMessages(history),
          params: queryParams,
          tools: const [],
        )
        .listen(
          (response) {
            if (response.type == ChatResponseType.message) {
              buffer.write(response.content ?? '');
            } else if (response.type == ChatResponseType.done) {
              finish();
            } else if (response.type == ChatResponseType.error ||
                response.type == ChatResponseType.timeoutError) {
              failed = true;
              finish();
            }
          },
          onError: (Object _) {
            failed = true;
            finish();
          },
          onDone: finish,
          cancelOnError: true,
        );
    watch = Timer.periodic(const Duration(milliseconds: 200), (_) {
      if (isCancelled()) {
        failed = true;
        finish();
      }
    });
    await done.future.timeout(
      timeout,
      onTimeout: () {
        failed = true;
      },
    );
  } catch (_) {
    failed = true;
  }
  watch?.cancel();
  // Not awaited: a stream stuck in a request ends only after the abort below.
  unawaited(subscription?.cancel());
  if (failed) chatService.cancelStream();
  return failed ? fallback : mindCleanSearchQuery(buffer.toString(), fallback);
}
