import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_message_privacy.dart';
import 'package:localmind/features/chat/data/mind_message_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/models/message.dart' as msg;
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/utils/mind_tool_cards.dart';

final _time = DateTime(2026);

ToolEvent _event(String tool) => ToolEvent(
  eventId: 'e_$tool',
  timestamp: _time,
  status: ToolEventStatus.completed,
  toolName: tool,
  providerType: ToolProviderType.builtIn,
  result: 'text',
);

ToolDefinition _builtIn(String name) => ToolDefinition(
  name: name,
  description: name,
  inputSchema: const {'type': 'object'},
  providerType: ToolProviderType.builtIn,
);

String _idFor(ToolEvent event) => 'call_${event.eventId}';

void main() {
  group('read_sms arguments', () {
    test('is a message tool and a phone tool', () {
      expect(mindIsMessageTool(mindReadSmsTool), isTrue);
      expect(mindIsAndroidToolName(mindReadSmsTool), isTrue);
      expect(mindReadSmsTool, 'read_sms');
    });

    test('keeps a cleaned name and phone', () {
      final parsed = mindParseMessageArgs(mindReadSmsTool, {
        'name': '  Маме \n ',
        'phone': '+7 (999) 000-00-01',
      });
      expect(parsed.error, isNull);
      expect(parsed.args, {'name': 'Маме', 'phone': '+79990000001'});
    });

    test('works without arguments', () {
      final parsed = mindParseMessageArgs(mindReadSmsTool, {});
      expect(parsed.error, isNull);
      expect(parsed.args, isEmpty);
      expect(mindParseAndroidArgs(mindReadSmsTool, {}).error, isNull);
    });

    test('refuses a bad phone', () {
      final parsed = mindParseMessageArgs(mindReadSmsTool, {'phone': '12'});
      expect(parsed.error, isNotNull);
      expect(
        mindParseAndroidArgs(mindReadSmsTool, {'phone': 'abc'}).error,
        isNotNull,
      );
    });

    test('has a built-in definition', () {
      expect(
        mindMessageToolDefinitions.map((t) => t.name),
        contains(mindReadSmsTool),
      );
    });
  });

  group('read_sms privacy', () {
    test('reads message texts, like read_messages', () {
      expect(mindReadsMessageTexts(mindReadSmsTool), isTrue);
      expect(mindReadsMessageTexts(mindReadMessagesTool), isTrue);
      expect(mindReadsMessageTexts(mindReplyMessageTool), isFalse);
      expect(mindReadsMessageTexts(mindMessagesAccessTool), isFalse);
    });

    test('its result is kept out of the history', () {
      expect(
        mindReadMessageCallIds([
          _event(mindReadSmsTool),
          _event('web_search'),
        ], _idFor),
        {'call_e_read_sms'},
      );
      final message = msg.Message(
        id: 'm',
        conversationId: 'c',
        role: MessageRole.assistant,
        content: '',
        createdAt: _time,
        toolEvents: [_event(mindReadSmsTool)],
      );
      final hidden = mindHideMessageResults(message, const {});
      expect(hidden.toolEvents!.single.result, mindMessagesHidden);
    });

    test('a chat that read SMS goes without web tools', () {
      final message = msg.Message(
        id: 'm',
        conversationId: 'c',
        role: MessageRole.assistant,
        content: '',
        createdAt: _time,
        toolEvents: [_event(mindReadSmsTool)],
      );
      expect(mindChatReadMessages([message]), isTrue);
      expect(mindSendSearchOff(switchedOff: false, chat: [message]), isTrue);
      expect(mindReadMessagesIn([_event(mindReadSmsTool)]), isTrue);
    });
  });

  group('read_sms policy', () {
    test('runs without a question, like read_messages', () {
      expect(
        mindRunsWithoutAsking(
          toolName: mindReadSmsTool,
          arguments: const {},
          definition: _builtIn(mindReadSmsTool),
          confirmSearch: false,
          userMessage: '',
          searchResults: '',
        ),
        isTrue,
      );
    });

    test('only LM Studio and the phone model get it', () {
      final all = [...mindMessageToolDefinitions, _builtIn('web.search')];
      List<String> names(ServerType type) => [
        for (final tool in mindSelectTools(
          all,
          mcpEnabled: true,
          serverType: type,
          modelSupportsToolUse: true,
        ))
          tool.name,
      ];
      expect(names(ServerType.lmStudio), contains(mindReadSmsTool));
      expect(names(ServerType.onDevice), contains(mindReadSmsTool));
      expect(names(ServerType.openRouter), isNot(contains(mindReadSmsTool)));
      expect(
        mindKeepsToolCall(
          ToolCallData(tool: mindReadSmsTool, arguments: const {}),
          serverType: ServerType.openRouter,
          mcpEnabled: true,
          offered: all,
        ),
        isFalse,
      );
    });

    test('the card kind is messages', () {
      expect(mindToolKind(mindReadSmsTool), MindToolKind.messages);
    });
  });
}
