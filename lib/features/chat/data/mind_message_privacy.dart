import 'mind_message_tools.dart';
import 'models/message.dart';
import 'tools/tool_event.dart';

/// The ids (as [callIdFor] makes them) of the `read_messages` calls among
/// [events]. The tool messages with these ids are not written to the history.
Set<String> mindReadMessageCallIds(
  Iterable<ToolEvent> events,
  String Function(ToolEvent event) callIdFor,
) => {
  for (final event in events)
    if (event.toolName == mindReadMessagesTool) callIdFor(event),
};

/// Whether a message goes without web tools: the person switched search off
/// for it ([switchedOff]) or the chat [chat] has had message texts read in it.
bool mindSendSearchOff({
  required bool switchedOff,
  required Iterable<Message> chat,
}) => switchedOff || mindChatReadMessages(chat);
