import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_message_tools.dart';

void main() {
  test('an edited reply is cleaned like the model text', () {
    expect(
      mindEditedReply(mindReplyMessageTool, '  Hi \t there\r\n\r\n\r\n\r\nbye  '),
      'Hi there\n\nbye',
    );
  });

  test('an empty or blank edited reply is refused', () {
    expect(mindEditedReply(mindReplyMessageTool, ''), isNull);
    expect(mindEditedReply(mindReplyMessageTool, ' \n\t '), isNull);
  });

  test('an edited reply is cut to 1000 characters', () {
    final cut = mindEditedReply(mindReplyMessageTool, 'a' * 1500);
    expect(cut, 'a' * 1000);
  });

  test('only reply_message takes an edited text', () {
    expect(mindEditedReply(mindReadMessagesTool, 'Hi'), isNull);
    expect(mindEditedReply('web_search', 'Hi'), isNull);
  });
}
