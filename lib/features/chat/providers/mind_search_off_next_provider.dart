import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;

/// Mind: "web search is off" for the next message only. Set by the quick-ask
/// panel when its search switch is off. The send that uses it offers no web
/// tools and runs no forced search. Cleared by that send and when switching
/// chats. The global search setting is not touched.
final mindSearchOffNextProvider =
    NotifierProvider<MindSearchOffNextNotifier, bool>(
      MindSearchOffNextNotifier.new,
    );

class MindSearchOffNextNotifier extends Notifier<bool> {
  @override
  bool build() {
    ref.watch(conv.activeConversationIdProvider);
    return false;
  }

  void set(bool value) => state = value;

  bool take() {
    final value = state;
    state = false;
    return value;
  }
}
