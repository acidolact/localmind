import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:hugeicons/hugeicons.dart';

import '../../../core/providers/app_providers.dart';
import '../../chat/providers/tooling_providers.dart';
import 'mind_messages_setting.dart';

/// Mind (T48c1): the "Phone skills" block of the assistant section. Calendar
/// and location have a switch (the same settings the MCP screen shows) and the
/// state of the system permission. Alarm, contacts, messages and map have no
/// setting of their own, so they have no switch; a row shows a tick or a cross
/// only where the app can read the state (calendar, location, notification
/// access). Texts are in code, not in ARB, like the other Mind rows. Nothing
/// is stored or logged here.
class MindPhoneSkillsSetting extends ConsumerStatefulWidget {
  const MindPhoneSkillsSetting({
    super.key,
    this.channel,
    this.calendarHasAccess,
    this.calendarRequest,
    this.locationHasAccess,
    this.locationRequest,
  });

  /// For tests; the app uses [mindMessagesChannel].
  final MethodChannel? channel;

  /// For tests; the app uses the calendar service.
  final Future<bool> Function()? calendarHasAccess;
  final Future<bool> Function()? calendarRequest;

  /// For tests; the app uses the location service.
  final Future<bool> Function()? locationHasAccess;
  final Future<bool> Function()? locationRequest;

  @override
  ConsumerState<MindPhoneSkillsSetting> createState() =>
      _MindPhoneSkillsSettingState();
}

class _MindPhoneSkillsSettingState extends ConsumerState<MindPhoneSkillsSetting>
    with WidgetsBindingObserver {
  late final MethodChannel _channel =
      widget.channel ?? const MethodChannel(mindMessagesChannel);
  bool? _calendarAllowed;
  bool? _locationAllowed;
  bool? _notificationsAllowed;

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

  Future<bool?> _check(Future<bool> Function() call) async {
    try {
      return await call();
    } catch (_) {
      return null;
    }
  }

  Future<void> _refresh() async {
    // The services are created inside _check: a platform plugin that is
    // missing (as in widget tests) then shows as "unknown", not as a crash.
    final calendar = await _check(
      widget.calendarHasAccess ??
          () => ref.read(calendarServiceProvider).hasAccess(),
    );
    final location = await _check(
      widget.locationHasAccess ??
          () => ref.read(locationServiceProvider).hasAccess(),
    );
    bool? notifications;
    try {
      final raw = await _channel.invokeMethod<Object?>('state');
      if (raw is Map) notifications = raw['allowed'] == true;
    } catch (_) {
      notifications = null;
    }
    if (!mounted) return;
    setState(() {
      _calendarAllowed = calendar;
      _locationAllowed = location;
      _notificationsAllowed = notifications;
    });
  }

  void _say(String text) {
    if (!mounted) return;
    ScaffoldMessenger.maybeOf(
      context,
    )?.showSnackBar(SnackBar(content: Text(text)));
  }

  /// Switching on asks the system for access first and saves only when it is
  /// granted, as the MCP screen does. Switching off just saves.
  Future<void> _toggle({
    required bool value,
    required Future<bool> Function() request,
    required void Function(bool) save,
    required String denied,
  }) async {
    if (!value) {
      save(false);
      return;
    }
    var granted = false;
    try {
      granted = await request();
    } catch (_) {
      granted = false;
    }
    if (granted) {
      save(true);
    } else {
      _say(denied);
    }
    await _refresh();
  }

  Widget _icon(ThemeData theme, bool? ready) {
    return HugeIcon(
      icon: ready == true
          ? HugeIcons.strokeRoundedCheckmarkCircle01
          : ready == false
          ? HugeIcons.strokeRoundedCancelCircle
          : HugeIcons.strokeRoundedHelpCircle,
      size: 20,
      color: ready == true
          ? theme.colorScheme.primary
          : ready == false
          ? theme.colorScheme.error
          : theme.colorScheme.onSurfaceVariant,
    );
  }

  String _permission(bool ru, bool? allowed) => allowed == null
      ? (ru ? 'Разрешение не определено' : 'Permission not determined')
      : allowed
      ? (ru ? 'Разрешение есть' : 'Permission granted')
      : (ru ? 'Нет разрешения' : 'No permission');

  Widget _switchRow({
    required ThemeData theme,
    required bool ru,
    required String title,
    required String description,
    required bool? allowed,
    required bool value,
    required ValueChanged<bool> onChanged,
  }) {
    return SwitchListTile(
      secondary: _icon(theme, allowed),
      title: Text(title),
      subtitle: Text('$description\n${_permission(ru, allowed)}'),
      value: value,
      onChanged: onChanged,
    );
  }

  Widget _plainRow({
    required ThemeData theme,
    required String title,
    required String description,
    bool? ready,
  }) {
    return ListTile(
      leading: _icon(theme, ready),
      title: Text(title),
      subtitle: Text(description),
    );
  }

  @override
  Widget build(BuildContext context) {
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final theme = Theme.of(context);
    final calendarOn = ref.watch(
      settingsProvider.select((s) => s.calendarToolsEnabled),
    );
    final locationOn = ref.watch(
      settingsProvider.select((s) => s.locationToolsEnabled),
    );
    final notifier = ref.read(settingsProvider.notifier);
    final calendarRequest =
        widget.calendarRequest ??
        () => ref.read(calendarServiceProvider).requestAccess();
    final locationRequest =
        widget.locationRequest ??
        () => ref.read(locationServiceProvider).requestAccess();
    final noSwitch = ru
        ? 'Без переключателя, разрешение не проверяется'
        : 'No switch, permission is not checked';
    return Padding(
      padding: const EdgeInsets.symmetric(vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Padding(
            padding: const EdgeInsets.symmetric(horizontal: 16),
            child: Text(
              ru ? 'Умения телефона' : 'Phone skills',
              style: theme.textTheme.titleSmall?.copyWith(
                fontWeight: FontWeight.w700,
              ),
            ),
          ),
          _switchRow(
            theme: theme,
            ru: ru,
            title: ru ? 'Календарь' : 'Calendar',
            description: ru
                ? 'Читать календарь и создавать события'
                : 'Read the calendar and create events',
            allowed: _calendarAllowed,
            value: calendarOn,
            onChanged: (v) => _toggle(
              value: v,
              request: calendarRequest,
              save: notifier.setCalendarToolsEnabled,
              denied: ru
                  ? 'Нет разрешения на доступ к календарю. Разрешите доступ в настройках телефона.'
                  : 'Calendar permission denied. Allow calendar access in the phone settings.',
            ),
          ),
          _switchRow(
            theme: theme,
            ru: ru,
            title: ru ? 'Место' : 'Location',
            description: ru
                ? 'Узнать, где вы сейчас, и название места'
                : 'Find where you are now and the place name',
            allowed: _locationAllowed,
            value: locationOn,
            onChanged: (v) => _toggle(
              value: v,
              request: locationRequest,
              save: notifier.setLocationToolsEnabled,
              denied: ru
                  ? 'Нет разрешения на доступ к местоположению. Разрешите доступ в настройках телефона.'
                  : 'Location permission denied. Allow location access in the phone settings.',
            ),
          ),
          _plainRow(
            theme: theme,
            title: ru ? 'Будильник и таймер' : 'Alarm and timer',
            description: noSwitch,
          ),
          _plainRow(
            theme: theme,
            title: ru ? 'Контакты' : 'Contacts',
            description: noSwitch,
          ),
          _plainRow(
            theme: theme,
            title: ru ? 'Сообщения' : 'Messages',
            ready: _notificationsAllowed,
            description: _notificationsAllowed == null
                ? (ru
                      ? 'Доступ к уведомлениям не определен, настройка ниже'
                      : 'Notification access not determined, set up below')
                : _notificationsAllowed!
                ? (ru
                      ? 'Доступ к уведомлениям включен, настройка ниже'
                      : 'Notification access is on, set up below')
                : (ru
                      ? 'Доступ к уведомлениям выключен, настройка ниже'
                      : 'Notification access is off, set up below'),
          ),
          _plainRow(
            theme: theme,
            title: ru ? 'Карта' : 'Map',
            description: ru
                ? 'Без переключателя, приложение выбирается ниже'
                : 'No switch, the app is chosen below',
          ),
        ],
      ),
    );
  }
}
