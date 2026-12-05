import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:hugeicons/hugeicons.dart';

import '../../../core/services/android_assistant_service.dart';
import '../../../l10n/app_localizations.dart';
import '../../chat/providers/tooling_providers.dart';
import 'mind_messages_setting.dart';

/// Mind (T49b): channel to the Kotlin side that checks the microphone and the
/// speech model (`state`, `requestMic`, `openAppSettings`).
const mindSpeechCheckChannel = 'dev.ustno.mind/speech_check';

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
/// access and web search. The rest is shown without a tick. Texts come from the
/// ARB files. Nothing is stored or logged here.
class MindReadinessSetting extends ConsumerStatefulWidget {
  const MindReadinessSetting({super.key, this.channel, this.speechChannel});

  /// For tests; the app uses [mindMessagesChannel].
  final MethodChannel? channel;

  /// For tests; the app uses [mindSpeechCheckChannel].
  final MethodChannel? speechChannel;

  @override
  ConsumerState<MindReadinessSetting> createState() =>
      _MindReadinessSettingState();
}

class _MindReadinessSettingState extends ConsumerState<MindReadinessSetting>
    with WidgetsBindingObserver {
  late final MethodChannel _channel =
      widget.channel ?? const MethodChannel(mindMessagesChannel);
  late final MethodChannel _speech =
      widget.speechChannel ?? const MethodChannel(mindSpeechCheckChannel);
  AndroidAssistantStatus? _role;
  bool? _notifications;
  bool? _mic;
  bool? _model;
  bool _micAsked = false;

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
    bool? mic;
    bool? model;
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
    try {
      final raw = await _speech.invokeMethod<Object?>('state');
      if (raw is Map) {
        mic = raw['mic'] == true;
        model = raw['model'] == true;
      }
    } catch (_) {
      mic = null;
      model = null;
    }
    if (!mounted) return;
    setState(() {
      _role = role;
      _notifications = notifications;
      _mic = mic;
      _model = model;
    });
  }

  /// First tap asks for the microphone; if the answer is no, the next tap
  /// opens the app page in the phone settings.
  Future<void> _micAction() async {
    try {
      if (_micAsked) {
        await _speech.invokeMethod<Object?>('openAppSettings');
      } else {
        final granted = await _speech.invokeMethod<Object?>('requestMic');
        _micAsked = granted != true;
      }
    } catch (_) {
      // The list refreshes when the app returns; nothing to show here.
    }
    await _refresh();
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final undefined = l10n.mind_ready_undefined;
    final roleReady = switch (_role) {
      AndroidAssistantStatus.active => true,
      AndroidAssistantStatus.available => false,
      AndroidAssistantStatus.manual => false,
      _ => null,
    };
    final searchReady = ref.watch(webSearchReadyProvider).value;
    final list = MindReadinessList(
      title: l10n.mind_ready_title,
      items: [
        MindReadinessItem(
          label: l10n.mind_ready_role,
          ready: roleReady,
          hint: roleReady == null
              ? undefined
              : roleReady
              ? l10n.mind_ready_role_set
              : l10n.mind_ready_role_not_set,
        ),
        MindReadinessItem(
          label: l10n.mind_ready_mic,
          ready: _mic,
          hint: _mic == null
              ? undefined
              : _mic!
              ? l10n.mind_ready_mic_allowed
              : l10n.mind_ready_mic_not_allowed,
        ),
        MindReadinessItem(
          label: l10n.mind_ready_model,
          ready: _model,
          hint: _model == null
              ? undefined
              : _model!
              ? l10n.mind_ready_model_downloaded
              : l10n.mind_ready_model_not_downloaded,
        ),
        MindReadinessItem(
          label: l10n.mind_ready_notifications,
          ready: _notifications,
          hint: _notifications == null
              ? undefined
              : _notifications!
              ? l10n.mind_ready_notifications_on
              : l10n.mind_ready_notifications_off,
        ),
        MindReadinessItem(
          label: l10n.mind_ready_map,
          ready: null,
          hint: undefined,
        ),
        MindReadinessItem(
          label: l10n.mind_ready_search,
          ready: searchReady,
          hint: searchReady == null
              ? undefined
              : searchReady
              ? l10n.mind_ready_search_ready
              : l10n.mind_ready_search_off,
        ),
        MindReadinessItem(
          label: l10n.mind_ready_speech_output,
          ready: null,
          hint: undefined,
        ),
      ],
    );
    if (_mic != false) return list;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        list,
        Padding(
          padding: const EdgeInsets.symmetric(horizontal: 16),
          child: TextButton(
            onPressed: _micAction,
            child: Text(
              _micAsked
                  ? l10n.mind_ready_open_settings
                  : l10n.mind_ready_allow_mic,
            ),
          ),
        ),
      ],
    );
  }
}
