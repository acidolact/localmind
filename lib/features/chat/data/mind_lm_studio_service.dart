import 'package:dio/dio.dart';

import '../../../core/logger/app_logger.dart';
import '../../../core/models/enums.dart';
import '../../servers/data/models/server.dart';
import '../providers/chat_reasoning_providers.dart';
import '../utils/image_upload_utils.dart';
import 'chat_service.dart';
import 'models/chat_parameters.dart';
import 'models/mcp_integration.dart';
import 'models/message.dart';
import 'tools/tool_definition.dart';

/// LM Studio chat that picks the endpoint for every request.
///
/// The native `/api/v1/chat` does not accept client `tools`, and LM Studio
/// plugins work nowhere else. A request that offers tools, or whose history
/// holds calls the app ran or their results, goes to `/v1/chat/completions`
/// unless a plugin integration is enabled. Everything else stays on the native
/// endpoint.
class MindLmStudioChatService implements ChatService {
  MindLmStudioChatService(
    Dio dio, {
    bool imageCompressionEnabled = true,
    ImageCompressionLevel imageCompressionLevel = ImageCompressionLevel.medium,
  }) : _native = LMStudioChatService(
         dio,
         imageCompressionEnabled: imageCompressionEnabled,
         imageCompressionLevel: imageCompressionLevel,
       ),
       _openAi = OpenAICompatibleChatService(
         dio,
         imageCompressionEnabled: imageCompressionEnabled,
         imageCompressionLevel: imageCompressionLevel,
         mindAdjustBody: mindApplyLmStudioReasoning,
       );

  final LMStudioChatService _native;
  final OpenAICompatibleChatService _openAi;
  ChatService? _active;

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
    final useOpenAi = mindUsesOpenAiRoute(
      messages: messages,
      integrations: integrations,
      tools: tools,
    );
    if (!useOpenAi && tools != null && tools.isNotEmpty) {
      Log.warning(
        'LM Studio plugin integration is enabled: using /api/v1/chat, '
        '${tools.length} client tools are not available in this turn.',
      );
    }
    final ChatService delegate = useOpenAi ? _openAi : _native;
    _active = delegate;
    return delegate.sendMessage(
      server: useOpenAi ? mindLmStudioOpenAiServer(server) : server,
      modelId: modelId,
      messages: useOpenAi
          ? mindWithSystemPrompt(messages, params.systemPrompt)
          : messages,
      params: params,
      // On the OpenAI-compatible route the app runs MCP servers itself and
      // offers them as ordinary tools.
      integrations: useOpenAi ? null : integrations,
      tools: tools,
      continueGeneration: continueGeneration,
    );
  }

  @override
  void cancelStream() {
    _active?.cancelStream();
  }
}

/// Whether an LM Studio request has to use `/v1/chat/completions`.
bool mindUsesOpenAiRoute({
  required List<Message> messages,
  List<McpIntegration>? integrations,
  List<ToolDefinition>? tools,
}) {
  final hasPlugin =
      integrations?.any((i) => i.type == McpIntegrationType.plugin) ?? false;
  if (hasPlugin) return false;
  if (tools != null && tools.isNotEmpty) return true;
  // Calls LM Studio ran itself (a plugin, a server-side MCP) are no reason to
  // leave the native route, so the follow-up of such a turn stays there.
  final serverRunIds = <String?>{
    for (final m in messages)
      if (_ranByLmStudio(m))
        for (final call in m.toolCalls ?? const []) call.id,
  };
  return messages.any(
    (m) =>
        (m.role == MessageRole.tool && !serverRunIds.contains(m.toolCallId)) ||
        (m.role == MessageRole.assistant &&
            (m.toolCalls?.isNotEmpty ?? false) &&
            !_ranByLmStudio(m)),
  );
}

/// Whether every tool event of [message] comes from LM Studio itself.
bool _ranByLmStudio(Message message) {
  final events = message.toolEvents ?? const [];
  return events.isNotEmpty &&
      events.every((e) => e.providerType == ToolProviderType.lmStudioServer);
}

/// [server] addressed through its OpenAI-compatible API, under the same root
/// as the native API. A non-empty path prefix gets an explicit `/v1`, so a
/// prefix that already ends in `/v1` is still treated as the root.
Server mindLmStudioOpenAiServer(Server server) {
  final prefix = server.apiPathPrefix;
  return server.copyWith(
    type: ServerType.openAICompatible,
    pathPrefix: prefix.isEmpty ? null : '$prefix/v1',
  );
}

/// The native route sends [ChatParameters.systemPrompt] when the history has no
/// system message. The OpenAI-compatible route needs it as a message.
List<Message> mindWithSystemPrompt(
  List<Message> messages,
  String? systemPrompt,
) {
  if (systemPrompt == null || systemPrompt.isEmpty) return messages;
  if (messages.any((m) => m.role == MessageRole.system)) return messages;
  return [
    Message(
      id: 'mind-system-prompt',
      conversationId: '',
      role: MessageRole.system,
      content: systemPrompt,
      createdAt: DateTime.now(),
    ),
    ...messages,
  ];
}

/// Rewrites `reasoning_effort` with the values LM Studio advertises: `off`
/// becomes `none`, a granular effort is sent as is, and anything else (`on`,
/// unsupported) omits the key so the server default applies.
void mindApplyLmStudioReasoning(
  Map<String, dynamic> body,
  ChatParameters params,
) {
  body.remove('reasoning_effort');
  final value = resolveLmStudioReasoningValue(
    enabled: params.reasoningEnabled,
    effort: params.reasoningEffort,
    allowedOptions: params.reasoningAllowedOptions,
    defaultOption: params.reasoningDefaultOption,
  );
  switch (value) {
    case 'off':
      body['reasoning_effort'] = 'none';
    case 'low' || 'medium' || 'high' || 'xhigh':
      body['reasoning_effort'] = value;
  }
}

/// Sends a request through [post]. When [body] is given, carries
/// `reasoning_effort` and the server answers HTTP 400, removes the key and
/// sends the request once more.
Future<Response<ResponseBody>> mindPostWithReasoningFallback(
  Future<Response<ResponseBody>> Function() post, {
  Map<String, dynamic>? body,
}) async {
  try {
    return await post();
  } on DioException catch (e) {
    if (e.response?.statusCode != 400 ||
        body == null ||
        !body.containsKey('reasoning_effort')) {
      rethrow;
    }
    Log.warning(
      'LM Studio answered HTTP 400 to a request with reasoning_effort; '
      'retrying without it.',
    );
    body.remove('reasoning_effort');
    return post();
  }
}
