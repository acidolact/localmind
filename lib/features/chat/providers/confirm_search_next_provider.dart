import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;

/// Mind: "ask before searching" for the next message only. Set by the
/// features that attach a photo or the screen to a message. Cleared by the
/// send that uses it and when switching chats.
final confirmSearchNextProvider =
    NotifierProvider<ConfirmSearchNextNotifier, bool>(
      ConfirmSearchNextNotifier.new,
    );

class ConfirmSearchNextNotifier extends Notifier<bool> {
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
