import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;

/// Mind: the screen text the quick-ask panel attaches, for the next message
/// only. The send that uses it puts the text into that one request (like the
/// library passages), never into the saved message. Cleared by that send and
/// when switching chats. Never logged.
final mindScreenNextProvider =
    NotifierProvider<MindScreenNextNotifier, String?>(
      MindScreenNextNotifier.new,
    );

class MindScreenNextNotifier extends Notifier<String?> {
  @override
  String? build() {
    ref.watch(conv.activeConversationIdProvider);
    return null;
  }

  void set(String? value) {
    final text = value?.trim();
    state = (text == null || text.isEmpty) ? null : text;
  }

  /// Returns the text and clears it, for the send that uses it.
  String? take() {
    final value = state;
    state = null;
    return value;
  }
}

/// [first] and [second] one after the other; either may be missing.
String? mindJoinContext(String? first, String? second) {
  final a = first?.trim() ?? '';
  final b = second?.trim() ?? '';
  if (a.isEmpty && b.isEmpty) return null;
  if (a.isEmpty) return b;
  if (b.isEmpty) return a;
  return '$a\n\n$b';
}
