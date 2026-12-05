import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/data/mind_message_privacy.dart';
import 'package:localmind/features/chat/data/mind_message_tools.dart';
import 'package:localmind/features/chat/data/models/message.dart' as msg;
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';

final _time = DateTime(2026);

ToolEvent _event(String tool) => ToolEvent(
  eventId: 'e_$tool',
  timestamp: _time,
  status: ToolEventStatus.completed,
  toolName: tool,
  providerType: ToolProviderType.builtIn,
  result: 'text',
);

msg.Message _message({List<ToolEvent>? events}) => msg.Message(
  id: 'm',
  conversationId: 'c',
  role: MessageRole.assistant,
  content: '',
  createdAt: _time,
  toolEvents: events,
);

String _idFor(ToolEvent event) => 'call_${event.eventId}';

void main() {
  group('mindReadMessageCallIds', () {
    test('takes only the read_messages calls', () {
      final ids = mindReadMessageCallIds([
        _event(mindReadMessagesTool),
        _event(mindReplyMessageTool),
        _event('web_search'),
      ], _idFor);
      expect(ids, {'call_e_read_messages'});
    });

    test('is empty without read_messages', () {
      expect(mindReadMessageCallIds([_event('web_search')], _idFor), isEmpty);
      expect(mindReadMessageCallIds(const [], _idFor), isEmpty);
    });
  });

  group('mindSendSearchOff', () {
    test('stays on in a chat without read_messages', () {
      expect(
        mindSendSearchOff(
          switchedOff: false,
          chat: [
            _message(),
            _message(events: [_event('web_search')]),
          ],
        ),
        isFalse,
      );
    });

    test('goes off in a chat that read messages', () {
      expect(
        mindSendSearchOff(
          switchedOff: false,
          chat: [
            _message(events: [_event(mindReadMessagesTool)]),
          ],
        ),
        isTrue,
      );
    });

    test('goes off when the person switched search off', () {
      expect(mindSendSearchOff(switchedOff: true, chat: const []), isTrue);
    });
  });
}
