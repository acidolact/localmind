import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:hugeicons/hugeicons.dart';

import '../../../core/routes/app_routes.dart';
import '../../../l10n/app_localizations.dart';
import '../../chat/providers/chat_providers.dart';
import '../../conversations/data/models/conversation.dart';
import '../../conversations/providers/conversation_providers.dart';
import 'drawer_nav_item.dart';
import 'package:localmind/mind/mind_chat_title.dart'; // Mind: T38c3b

/// How many recent chats the menu lists (T50).
const int kMindRecentChatsLimit = 5;

/// The newest chats for the menu: no temporary and no archived chats,
/// newest update first, at most [limit].
List<Conversation> mindRecentConversations(
  List<Conversation> all, {
  int limit = kMindRecentChatsLimit,
}) {
  final shown = all.where((c) => !c.isTemporary && !c.isArchived).toList()
    ..sort((a, b) => b.updatedAt.compareTo(a.updatedAt));
  return shown.take(limit).toList();
}

/// The last chats as menu rows, opened with one tap (T50).
class MindRecentChats extends ConsumerWidget {
  const MindRecentChats({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final l10n = AppLocalizations.of(context)!;
    final all =
        ref.watch(conversationsProvider).value ?? const <Conversation>[];
    final activeId = ref.watch(activeConversationIdProvider);
    final recent = mindRecentConversations(all);
    if (recent.isEmpty) return const SizedBox.shrink();

    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        for (final conversation in recent)
          DrawerNavItem(
            key: ValueKey('recent_chat_${conversation.id}'),
            iconData: HugeIcons.strokeRoundedMessage01,
            label: conversation.title.trim().isEmpty
                ? l10n.nav_new_chat
                : mindChatTitle(conversation.title, l10n).trim(), // Mind: T38c3b
            isSelected: conversation.id == activeId,
            onTap: () {
              ref.read(chatProvider.notifier).loadConversation(conversation);
              ref.read(chatOriginProvider.notifier).set(ChatOrigin.history);
              if (Scaffold.maybeOf(context)?.isDrawerOpen ?? false) {
                Navigator.pop(context);
              }
              context.go(AppRoutes.home);
            },
          ),
      ],
    );
  }
}
