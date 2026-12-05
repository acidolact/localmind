import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_message_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/models/message.dart' as msg;
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';

ToolDefinition _builtIn(String name) => ToolDefinition(
  name: name,
  description: name,
  inputSchema: const {'type': 'object'},
  providerType: ToolProviderType.builtIn,
);

final _all = [
  ...mindMessageToolDefinitions,
  _builtIn('web.search'),
  _builtIn('calc.add'),
];

List<String> _names(Iterable<ToolDefinition> tools) => [
  for (final tool in tools) tool.name,
];

List<ToolDefinition> _select(
  ServerType type, {
  bool mcp = true,
  bool toolModel = true,
  List<ToolDefinition>? all,
}) => mindSelectTools(
  all ?? _all,
  mcpEnabled: mcp,
  serverType: type,
  modelSupportsToolUse: toolModel,
);

bool _keeps(String tool, ServerType type) => mindKeepsToolCall(
  ToolCallData(tool: tool, arguments: const {}),
  serverType: type,
  mcpEnabled: true,
  offered: _all,
);

bool _runs(String name, Map<String, dynamic> args) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: _builtIn(name),
  confirmSearch: false,
  userMessage: '',
  searchResults: '',
);

final _time = DateTime(2026);

ToolEvent _event(String tool, String? result, {ToolEventStatus? status}) =>
    ToolEvent(
      eventId: 'e_$tool',
      timestamp: _time,
      status: status ?? ToolEventStatus.completed,
      toolName: tool,
      providerType: ToolProviderType.builtIn,
      result: result,
    );

msg.Message _assistant() => msg.Message(
  id: 'a',
  conversationId: 'c',
  role: MessageRole.assistant,
  content: '',
  createdAt: _time,
  toolCalls: [
    msg.ToolCallData(
      id: 'call_1',
      toolName: mindReadMessagesTool,
      arguments: const {'name': 'Маша'},
      result: 'secret',
    ),
    msg.ToolCallData(
      id: 'call_2',
      toolName: mindReplyMessageTool,
      arguments: const {},
      result: 'Reply sent',
    ),
  ],
  toolEvents: [
    _event(mindReadMessagesTool, 'secret'),
    _event(mindReplyMessageTool, 'Reply sent'),
  ],
);

msg.Message _toolMessage() => msg.Message(
  id: 't',
  conversationId: 'c',
  role: MessageRole.tool,
  content: 'secret',
  createdAt: _time,
  toolCallId: 'call_1',
);

void main() {
  group('read_messages arguments', () {
    test('name and app are cleaned', () {
      final parsed = mindParseMessageArgs(mindReadMessagesTool, {
        'name': '  Маша  ',
        'app': ' Telegram ',
      });
      expect(parsed.error, isNull);
      expect(parsed.args, {'name': 'Маша', 'app': 'telegram'});
    });

    test('no arguments is fine', () {
      final parsed = mindParseMessageArgs(mindReadMessagesTool, {});
      expect(parsed.error, isNull);
      expect(parsed.args, isEmpty);
    });

    test('an unknown app is an error for the model', () {
      expect(
        mindParseMessageArgs(mindReadMessagesTool, {'app': 'viber'}).error,
        isNotNull,
      );
    });

    test('a long name is cut to 80 characters', () {
      final parsed = mindParseMessageArgs(mindReadMessagesTool, {
        'name': 'я' * 200,
      });
      expect((parsed.args['name'] as String).length, 80);
    });
  });

  group('reply_message arguments', () {
    test('chat, text and phone are cleaned', () {
      final parsed = mindParseMessageArgs(mindReplyMessageTool, {
        'chat': 'Маша',
        'text': 'Буду  в 5\n\n\n\nпока',
        'phone': '+7 (999) 123-45-67',
      });
      expect(parsed.error, isNull);
      expect(parsed.args, {
        'chat': 'Маша',
        'text': 'Буду в 5\n\nпока',
        'phone': '+79991234567',
      });
    });

    test('a phone number is enough without a chat', () {
      final parsed = mindParseMessageArgs(mindReplyMessageTool, {
        'text': 'Ок',
        'phone': '8 999 123 45 67',
      });
      expect(parsed.args, {'text': 'Ок', 'phone': '89991234567'});
    });

    test('the app is kept in lower case', () {
      final parsed = mindParseMessageArgs(mindReplyMessageTool, {
        'chat': 'Маша',
        'app': 'WhatsApp',
        'text': 'Ок',
      });
      expect(parsed.args, {'chat': 'Маша', 'app': 'whatsapp', 'text': 'Ок'});
    });

    test('whom or what to send missing is an error for the model', () {
      expect(
        mindParseMessageArgs(mindReplyMessageTool, {'text': 'Ок'}).error,
        isNotNull,
      );
      expect(
        mindParseMessageArgs(mindReplyMessageTool, {'chat': 'Маша'}).error,
        isNotNull,
      );
      expect(
        mindParseMessageArgs(mindReplyMessageTool, {
          'chat': 'Маша',
          'text': '   ',
        }).error,
        isNotNull,
      );
    });

    test('a bad phone or app is an error even with a chat', () {
      expect(
        mindParseMessageArgs(mindReplyMessageTool, {
          'chat': 'Маша',
          'text': 'Ок',
          'phone': '*21#',
        }).error,
        isNotNull,
      );
      expect(
        mindParseMessageArgs(mindReplyMessageTool, {
          'chat': 'Маша',
          'text': 'Ок',
          'phone': '12',
        }).error,
        isNotNull,
      );
      expect(
        mindParseMessageArgs(mindReplyMessageTool, {
          'chat': 'Маша',
          'text': 'Ок',
          'app': 'viber',
        }).error,
        isNotNull,
      );
    });

    test('a long text is cut to 1000 characters', () {
      final parsed = mindParseMessageArgs(mindReplyMessageTool, {
        'chat': 'Маша',
        'text': 'я' * 1500,
      });
      expect((parsed.args['text'] as String).length, 1000);
    });
  });

  group('wired into the phone tools', () {
    test('names, arguments and panel arguments', () {
      expect(mindIsAndroidToolName(mindReadMessagesTool), isTrue);
      expect(mindIsAndroidToolName(mindReplyMessageTool), isTrue);
      expect(mindIsAndroidToolName(mindMessagesAccessTool), isTrue);
      expect(mindParseAndroidArgs(mindReplyMessageTool, {}).error, isNotNull);
      expect(mindParseAndroidArgs(mindMessagesAccessTool, {}).error, isNull);
      expect(mindAndroidPanelArgs(mindReadMessagesTool, {'name': 'Маша'}), {
        'name': 'Маша',
      });
      expect(mindAndroidPanelArgs(mindReplyMessageTool, {}), isNull);
    });

    test('every message tool has a built-in definition', () {
      expect(
        _names(mindMessageToolDefinitions).toSet(),
        mindMessageToolNames,
      );
      expect(
        mindMessageToolDefinitions.every(
          (t) => t.providerType == ToolProviderType.builtIn,
        ),
        isTrue,
      );
      expect(
        _names(mindAndroidToolDefinitions),
        containsAll(mindMessageToolNames),
      );
    });
  });

  group('which servers get the message tools', () {
    test('cloud and other servers do not, even with MCP on', () {
      for (final type in [
        ServerType.openAICompatible,
        ServerType.openRouter,
        ServerType.ollama,
        ServerType.ollamaCloud,
        ServerType.requesty,
        ServerType.standardCompute,
      ]) {
        expect(
          _names(_select(type)),
          ['web.search', 'calc.add'],
          reason: type.name,
        );
      }
    });

    test('LM Studio and the phone model do with MCP on', () {
      for (final type in [ServerType.lmStudio, ServerType.onDevice]) {
        expect(
          _names(_select(type)),
          [...mindMessageToolNames, 'web.search', 'calc.add'],
          reason: type.name,
        );
      }
    });

    test('LM Studio with a tool model gets them with MCP off', () {
      expect(
        _names(_select(ServerType.lmStudio, mcp: false)),
        [...mindMessageToolNames, 'web.search'],
      );
      expect(
        _select(ServerType.lmStudio, mcp: false, toolModel: false),
        isEmpty,
      );
    });

    test('an MCP tool of the same name is not ours and stays', () {
      const mcpTool = ToolDefinition(
        name: mindReadMessagesTool,
        description: '',
        inputSchema: {'type': 'object'},
        providerType: ToolProviderType.mcp,
        providerRef: 'docs',
      );
      expect(
        _names(_select(ServerType.openRouter, all: [mcpTool])),
        [mindReadMessagesTool],
      );
    });

    test('a message tool call from another server is dropped', () {
      expect(_keeps(mindReadMessagesTool, ServerType.openRouter), isFalse);
      expect(_keeps(mindReplyMessageTool, ServerType.ollamaCloud), isFalse);
      expect(_keeps('calc.add', ServerType.openRouter), isTrue);
      expect(_keeps(mindReadMessagesTool, ServerType.lmStudio), isTrue);
      expect(_keeps(mindReadMessagesTool, ServerType.onDevice), isTrue);
    });
  });

  group('asking', () {
    test('reading runs without asking, answering and settings ask', () {
      expect(_runs(mindReadMessagesTool, {}), isTrue);
      expect(
        _runs(mindReplyMessageTool, {'chat': 'Маша', 'text': 'Ок'}),
        isFalse,
      );
      expect(_runs(mindMessagesAccessTool, {}), isFalse);
    });

    test('a reply with wrong arguments runs at once to tell the model', () {
      expect(_runs(mindReplyMessageTool, {}), isTrue);
    });
  });

  group('what the history keeps', () {
    test('the text of read_messages is hidden, other calls stay', () {
      final out = mindHideMessageResults(_assistant(), {});
      expect(out.toolCalls![0].result, mindMessagesHidden);
      expect(out.toolCalls![0].arguments, {'name': 'Маша'});
      expect(out.toolCalls![1].result, 'Reply sent');
      expect(out.toolEvents![0].result, mindMessagesHidden);
      expect(out.toolEvents![1].result, 'Reply sent');
    });

    test('the tool message of read_messages is hidden by its call id', () {
      expect(
        mindHideMessageResults(_toolMessage(), {'call_1'}).content,
        mindMessagesHidden,
      );
      final other = _toolMessage();
      expect(identical(mindHideMessageResults(other, {}), other), isTrue);
      expect(
        identical(mindHideMessageResults(other, {'call_2'}), other),
        isTrue,
      );
    });

    test('a message without tool results comes back unchanged', () {
      final plain = msg.Message(
        id: 'p',
        conversationId: 'c',
        role: MessageRole.assistant,
        content: 'hi',
        createdAt: _time,
      );
      expect(
        identical(mindHideMessageResults(plain, {'call_1'}), plain),
        isTrue,
      );
    });

    test('a chat that read messages is found', () {
      expect(mindChatReadMessages([_assistant()]), isTrue);
      expect(mindChatReadMessages([_toolMessage()]), isFalse);
      expect(mindChatReadMessages(const []), isFalse);
    });

    test('a turn that read messages is found in its events', () {
      expect(mindReadMessagesIn([_event(mindReadMessagesTool, 'x')]), isTrue);
      expect(
        mindReadMessagesIn([
          _event(mindReadMessagesTool, null, status: ToolEventStatus.requested),
        ]),
        isFalse,
      );
      expect(mindReadMessagesIn([_event(mindReplyMessageTool, 'x')]), isFalse);
    });
  });
}
