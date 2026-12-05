import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:hugeicons/hugeicons.dart';

import '../../../core/services/android_assistant_service.dart';
import '../../chat/providers/tooling_providers.dart';
import 'mind_messages_setting.dart';

/// Mind (T48a): one row of the readiness list. [ready] is true (tick), false
/// (cross) or null (not determined, shown without a tick).
class MindReadinessItem {
  const MindReadinessItem({
    required this.label,
    required this.ready,
    required this.hint,
  });

  final String label;
  final bool? ready;
  final String hint;
}

/// Mind (T48a): the checklist itself, with no state of its own.
class MindReadinessList extends StatelessWidget {
  const MindReadinessList({super.key, required this.title, required this.items});

  final String title;
  final List<MindReadinessItem> items;

  @override
  Widget build(BuildContext context) {
    final theme = Theme.of(context);
    final muted = theme.colorScheme.onSurfaceVariant;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: theme.textTheme.titleSmall?.copyWith(
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 8),
          for (final item in items)
            Padding(
              padding: const EdgeInsets.symmetric(vertical: 4),
              child: Row(
                children: [
                  HugeIcon(
                    icon: item.ready == true
                        ? HugeIcons.strokeRoundedCheckmarkCircle01
                        : item.ready == false
                        ? HugeIcons.strokeRoundedCancelCircle
                        : HugeIcons.strokeRoundedHelpCircle,
                    size: 20,
                    color: item.ready == true
                        ? theme.colorScheme.primary
                        : item.ready == false
                        ? theme.colorScheme.error
                        : muted,
                  ),
                  const SizedBox(width: 12),
                  Expanded(child: Text(item.label)),
                  Text(
                    item.hint,
                    style: theme.textTheme.labelSmall?.copyWith(color: muted),
                  ),
                ],
              ),
            ),
        ],
      ),
    );
  }
}

/// Mind (T48a): the readiness list at the top of the assistant section. It
/// reads only states the app can already read: the assistant role, notification
/// access and web search. The rest is shown without a tick. Texts are in code,
/// not in ARB, like the other Mind rows. Nothing is stored or logged here.
class MindReadinessSetting extends ConsumerStatefulWidget {
  const MindReadinessSetting({super.key, this.channel});

  /// For tests; the app uses [mindMessagesChannel].
  final MethodChannel? channel;

  @override
  ConsumerState<MindReadinessSetting> createState() =>
      _MindReadinessSettingState();
}

class _MindReadinessSettingState extends ConsumerState<MindReadinessSetting>
    with WidgetsBindingObserver {
  late final MethodChannel _channel =
      widget.channel ?? const MethodChannel(mindMessagesChannel);
  AndroidAssistantStatus? _role;
  bool? _notifications;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _refresh();
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.resumed) _refresh();
  }

  Future<void> _refresh() async {
    AndroidAssistantStatus? role;
    bool? notifications;
    try {
      role = await ref.read(androidAssistantServiceProvider).getStatus();
    } catch (_) {
      role = null;
    }
    try {
      final raw = await _channel.invokeMethod<Object?>('state');
      if (raw is Map) notifications = raw['allowed'] == true;
    } catch (_) {
      notifications = null;
    }
    if (!mounted) return;
    setState(() {
      _role = role;
      _notifications = notifications;
    });
  }

  @override
  Widget build(BuildContext context) {
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final undefined = ru ? 'Не определено' : 'Not determined';
    final roleReady = switch (_role) {
      AndroidAssistantStatus.active => true,
      AndroidAssistantStatus.available => false,
      AndroidAssistantStatus.manual => false,
      _ => null,
    };
    final searchReady = ref.watch(webSearchReadyProvider).value;
    return MindReadinessList(
      title: ru ? 'Готовность' : 'Readiness',
      items: [
        MindReadinessItem(
          label: ru ? 'Роль ассистента' : 'Assistant role',
          ready: roleReady,
          hint: roleReady == null
              ? undefined
              : roleReady
              ? (ru ? 'Назначена' : 'Set')
              : (ru ? 'Не назначена' : 'Not set'),
        ),
        MindReadinessItem(
          label: ru ? 'Микрофон' : 'Microphone',
          ready: null,
          hint: undefined,
        ),
        MindReadinessItem(
          label: ru ? 'Модель речи' : 'Speech model',
          ready: null,
          hint: undefined,
        ),
        MindReadinessItem(
          label: ru ? 'Доступ к уведомлениям' : 'Notification access',
          ready: _notifications,
          hint: _notifications == null
              ? undefined
              : _notifications!
              ? (ru ? 'Включен' : 'On')
              : (ru ? 'Выключен' : 'Off'),
        ),
        MindReadinessItem(
          label: ru ? 'Карта' : 'Map',
          ready: null,
          hint: undefined,
        ),
        MindReadinessItem(
          label: ru ? 'Поиск' : 'Search',
          ready: searchReady,
          hint: searchReady == null
              ? undefined
              : searchReady
              ? (ru ? 'Готов' : 'Ready')
              : (ru ? 'Выключен или не настроен' : 'Off or not set up'),
        ),
        MindReadinessItem(
          label: ru ? 'Озвучивание' : 'Speech output',
          ready: null,
          hint: undefined,
        ),
      ],
    );
  }
}
