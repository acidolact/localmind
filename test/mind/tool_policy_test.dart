import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_lm_studio_service.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/models/mcp_integration.dart';
import 'package:localmind/features/chat/data/models/message.dart' as msg;
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';

ToolDefinition _builtIn(String name) => ToolDefinition(
  name: name,
  description: '',
  inputSchema: const {'type': 'object'},
  providerType: ToolProviderType.builtIn,
);

ToolDefinition _mcp(String name, String server) => ToolDefinition(
  name: name,
  description: '',
  inputSchema: const {'type': 'object'},
  providerType: ToolProviderType.mcp,
  providerRef: server,
);

final _all = [
  _builtIn('calc.add'),
  _builtIn('web.search'),
  _builtIn('web.fetch'),
  _mcp('lookup', 'docs'),
  _mcp('delete', 'docs'),
  _mcp('web.search', 'docs'),
];

McpIntegration _docs({List<String>? allowed, bool enabled = true}) =>
    McpIntegration(
      type: McpIntegrationType.ephemeralMcp,
      serverLabel: 'docs',
      serverUrl: 'https://example.com/mcp',
      allowedTools: allowed,
      enabled: enabled,
    );

List<ToolDefinition> _select({
  bool mcpEnabled = false,
  ServerType serverType = ServerType.lmStudio,
  bool toolModel = true,
  List<McpIntegration> integrations = const [],
  List<ToolDefinition>? all,
}) => mindSelectTools(
  all ?? _all,
  mcpEnabled: mcpEnabled,
  serverType: serverType,
  modelSupportsToolUse: toolModel,
  integrations: integrations,
);

List<String> _names(List<ToolDefinition> tools) => [
  for (final tool in tools) tool.name,
];

msg.Message _assistant(ToolProviderType ranBy) => msg.Message(
  id: 'assistant',
  conversationId: 'c1',
  role: MessageRole.assistant,
  content: '',
  createdAt: DateTime(2026),
  toolCalls: [
    msg.ToolCallData(id: 'call_1', toolName: 'browse', arguments: const {}),
  ],
  toolEvents: [
    ToolEvent(
      eventId: 'event',
      timestamp: DateTime(2026),
      status: ToolEventStatus.completed,
      toolName: 'browse',
      providerType: ranBy,
    ),
  ],
);

final _result = msg.Message(
  id: 'result',
  conversationId: 'c1',
  role: MessageRole.tool,
  content: 'page',
  createdAt: DateTime(2026),
  toolCallId: 'call_1',
);

void main() {
  group('mindSelectTools with MCP off', () {
    test('an LM Studio tool model gets only the built-in web tools', () {
      final tools = _select();

      expect(_names(tools), ['web.search', 'web.fetch']);
      expect(
        tools.every((t) => t.providerType == ToolProviderType.builtIn),
        isTrue,
      );
    });

    test('a model without tool use gets nothing', () {
      expect(_select(toolModel: false), isEmpty);
    });

    test('other server types get nothing', () {
      for (final type in ServerType.values) {
        if (type == ServerType.lmStudio) continue;
        expect(_select(serverType: type), isEmpty, reason: type.name);
      }
    });

    test('nothing without built-in web tools, whatever MCP lists', () {
      final tools = _select(
        all: [_builtIn('calc.add'), _mcp('web.search', 'docs')],
      );

      expect(tools, isEmpty);
    });
  });

  group('mindSelectTools with MCP on', () {
    test('other servers get everything, allowed_tools or not', () {
      final tools = _select(
        mcpEnabled: true,
        serverType: ServerType.openAICompatible,
        integrations: [_docs(allowed: const [])],
      );

      expect(tools, _all);
    });

    test('LM Studio without a list of allowed tools gets everything', () {
      expect(_select(mcpEnabled: true, integrations: [_docs()]), _all);
    });

    test('LM Studio gets only the allowed MCP tools', () {
      final tools = _select(
        mcpEnabled: true,
        integrations: [
          _docs(allowed: const ['lookup']),
        ],
      );

      expect(_names(tools), ['calc.add', 'web.search', 'web.fetch', 'lookup']);
    });

    test('an empty list allows no MCP tool', () {
      final tools = _select(
        mcpEnabled: true,
        integrations: [_docs(allowed: const [])],
      );

      expect(_names(tools), ['calc.add', 'web.search', 'web.fetch']);
    });

    test('a disabled integration does not filter', () {
      final tools = _select(
        mcpEnabled: true,
        integrations: [_docs(allowed: const [], enabled: false)],
      );

      expect(tools, _all);
    });

    test('the first server listing a name decides for it', () {
      final tools = _select(
        mcpEnabled: true,
        all: [_mcp('lookup', 'docs'), _mcp('lookup', 'other')],
        integrations: [_docs(allowed: const [])],
      );

      expect(tools, isEmpty);
    });
  });

  group('mindKeepsToolCall', () {
    bool keeps(
      String name, {
      String? output,
      ServerType serverType = ServerType.lmStudio,
      bool mcpEnabled = false,
      List<ToolDefinition> offered = const [],
    }) => mindKeepsToolCall(
      ToolCallData(tool: name, arguments: const {}, output: output),
      serverType: serverType,
      mcpEnabled: mcpEnabled,
      offered: offered,
    );

    test('ignores calls when MCP is off and nothing was offered', () {
      expect(keeps('web.search'), isFalse);
      expect(keeps('web.search', output: 'done'), isFalse);
    });

    test('LM Studio client calls must name an offered tool', () {
      final offered = [_builtIn('web.search')];

      expect(keeps('web.search', offered: offered), isTrue);
      expect(keeps('calc.add', offered: offered), isFalse);
      expect(keeps('lookup', mcpEnabled: true), isFalse);
    });

    test('keeps calls LM Studio ran itself', () {
      expect(keeps('browse', output: 'done', mcpEnabled: true), isTrue);
    });

    test('other servers with MCP on keep every call', () {
      expect(
        keeps('lookup', serverType: ServerType.ollama, mcpEnabled: true),
        isTrue,
      );
    });
  });

  group('LM Studio route and tool history', () {
    test('calls LM Studio ran itself stay on the native route', () {
      final history = [_assistant(ToolProviderType.lmStudioServer), _result];

      expect(mindUsesOpenAiRoute(messages: history), isFalse);
    });

    test('calls the app ran go to the OpenAI route', () {
      for (final ranBy in [ToolProviderType.builtIn, ToolProviderType.mcp]) {
        final history = [_assistant(ranBy), _result];

        expect(mindUsesOpenAiRoute(messages: history), isTrue);
      }
    });

    test('offered tools win over the history', () {
      expect(
        mindUsesOpenAiRoute(
          messages: [_assistant(ToolProviderType.lmStudioServer), _result],
          tools: [_builtIn('web.search')],
        ),
        isTrue,
      );
    });
  });
}
