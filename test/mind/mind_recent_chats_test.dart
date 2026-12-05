import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/conversations/data/models/conversation.dart';
import 'package:localmind/features/sidebar/components/mind_recent_chats.dart';

Conversation _c(
  String id,
  int day, {
  bool temporary = false,
  bool archived = false,
  bool pinned = false,
}) => Conversation(
  id: id,
  title: id,
  createdAt: DateTime.utc(2026, 12, day),
  updatedAt: DateTime.utc(2026, 12, day),
  isTemporary: temporary,
  isArchived: archived,
  isPinned: pinned,
);

void main() {
  test('skips temporary and archived chats', () {
    final result = mindRecentConversations([
      _c('a', 1),
      _c('b', 2, temporary: true),
      _c('c', 3, archived: true),
    ]);
    expect(result.map((c) => c.id), ['a']);
  });

  test('newest first, pin does not move a chat up', () {
    final result = mindRecentConversations([
      _c('old', 1, pinned: true),
      _c('new', 5),
      _c('mid', 3),
    ]);
    expect(result.map((c) => c.id), ['new', 'mid', 'old']);
  });

  test('keeps at most the limit', () {
    final all = [for (var i = 1; i <= 9; i++) _c('c$i', i)];
    expect(mindRecentConversations(all).length, kMindRecentChatsLimit);
    expect(mindRecentConversations(all).first.id, 'c9');
    expect(mindRecentConversations(all, limit: 2).length, 2);
  });

  test('empty list gives empty result', () {
    expect(mindRecentConversations(const []), isEmpty);
  });
}
