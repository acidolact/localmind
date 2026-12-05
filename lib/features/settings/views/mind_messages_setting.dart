import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Mind (T32f): channel to the Kotlin side of the "Messages" settings.
const mindMessagesChannel = 'dev.ustno.mind/messages_settings';

/// Days the notification journal (T32g) keeps records, as the dropdown shows them.
const mindJournalDayChoices = [1, 3, 7, 30];
const mindJournalDefaultDays = 7;

const _daysEn = {1: '1 day', 3: '3 days', 7: '7 days', 30: '30 days'};
const _daysRu = {1: '1 день', 3: '3 дня', 7: '7 дней', 30: '30 дней'};

/// [raw] when it is one of [mindJournalDayChoices], else [mindJournalDefaultDays].
int mindJournalDaysFrom(Object? raw) =>
    raw is int && mindJournalDayChoices.contains(raw)
    ? raw
    : mindJournalDefaultDays;

/// Mind (T32f): the "Messages" block of the assistant section. It shows whether
/// notification access is on, opens the system page for it and keeps the values
/// of the notification journal (the journal itself comes in T32g). Texts are in
/// code, not in ARB, like the map app row. No message text passes through here.
class MindMessagesSetting extends StatefulWidget {
  const MindMessagesSetting({super.key, this.channel});

  /// For tests; the app uses [mindMessagesChannel].
  final MethodChannel? channel;

  @override
  State<MindMessagesSetting> createState() => _MindMessagesSettingState();
}

class _MindMessagesSettingState extends State<MindMessagesSetting>
    with WidgetsBindingObserver {
  late final MethodChannel _channel =
      widget.channel ?? const MethodChannel(mindMessagesChannel);
  bool _loaded = false;
  bool _allowed = false;
  bool _connected = false;
  bool _restricted = false;
  bool _journalOn = false;
  int _days = mindJournalDefaultDays;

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

  Future<Object?> _call(String method, [Object? args]) async {
    try {
      return await _channel.invokeMethod<Object?>(method, args);
    } on PlatformException {
      return null;
    } on MissingPluginException {
      return null;
    }
  }

  Future<void> _refresh() async {
    final raw = await _call('state');
    if (!mounted || raw is! Map) return;
    setState(() {
      _loaded = true;
      _allowed = raw['allowed'] == true;
      _connected = raw['connected'] == true;
      _restricted = raw['restricted'] == true;
      _journalOn = raw['journalOn'] == true;
      _days = mindJournalDaysFrom(raw['journalDays']);
    });
  }

  void _say(String text) {
    if (!mounted) return;
    ScaffoldMessenger.maybeOf(
      context,
    )?.showSnackBar(SnackBar(content: Text(text)));
  }

  Future<void> _openAccess(bool ru) async {
    final opened = await _call('openAccess');
    if (opened != true) {
      _say(
        ru
            ? 'Страница настроек не открылась'
            : 'The settings page did not open',
      );
    }
  }

  Future<void> _setJournal(bool on) async {
    setState(() => _journalOn = on);
    await _call('setJournal', {'on': on});
  }

  Future<void> _setDays(int? days) async {
    if (days == null) return;
    setState(() => _days = days);
    await _call('setDays', {'days': days});
  }

  Future<void> _clear(bool ru) async {
    await _call('clearJournal');
    _say(ru ? 'Журнал очищен' : 'Journal cleared');
  }

  @override
  Widget build(BuildContext context) {
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final theme = Theme.of(context);
    final small = theme.textTheme.bodySmall?.copyWith(
      color: theme.colorScheme.onSurfaceVariant,
    );
    final status = !_loaded
        ? '…'
        : !_allowed
        ? (ru ? 'Доступ выключен' : 'Access off')
        : _connected
        ? (ru ? 'Доступ включен' : 'Access on')
        : (ru ? 'Доступ включен, служба не подключена' : 'Access on, not connected');
    final labels = ru ? _daysRu : _daysEn;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Expanded(
                child: Text(
                  ru ? 'Сообщения' : 'Messages',
                  style: theme.textTheme.titleSmall?.copyWith(
                    fontWeight: FontWeight.w700,
                  ),
                ),
              ),
              Text(status, style: theme.textTheme.labelSmall),
            ],
          ),
          const SizedBox(height: 4),
          Text(
            ru
                ? 'Помощник читает уведомления о сообщениях и отвечает на них. Служба ничего не хранит.'
                : 'The assistant reads message notifications and answers them. The service stores nothing.',
            style: small,
          ),
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: () => _openAccess(ru),
            child: Text(
              ru ? 'Открыть настройки доступа' : 'Open access settings',
            ),
          ),
          if (_restricted && !_allowed)
            Padding(
              padding: const EdgeInsets.only(top: 4),
              child: Text(
                ru
                    ? 'На Android 13 и новее переключатель может быть серым: Настройки, Приложения, Mind, меню с тремя точками, «Разрешить ограниченные настройки».'
                    : 'On Android 13 and newer the switch can be grey: Settings, Apps, Mind, three-dot menu, Allow restricted settings.',
                style: small,
              ),
            ),
          SwitchListTile(
            contentPadding: EdgeInsets.zero,
            title: Text(ru ? 'Журнал уведомлений' : 'Notification journal'),
            subtitle: Text(
              ru
                  ? 'Выключен по умолчанию. Хранится только на телефоне.'
                  : 'Off by default. Kept on the phone only.',
              style: small,
            ),
            value: _journalOn,
            onChanged: _setJournal,
          ),
          if (_journalOn) ...[
            Row(
              children: [
                Expanded(child: Text(ru ? 'Хранить' : 'Keep for')),
                DropdownButton<int>(
                  value: _days,
                  onChanged: _setDays,
                  items: [
                    for (final days in mindJournalDayChoices)
                      DropdownMenuItem<int>(
                        value: days,
                        child: Text(labels[days] ?? '$days'),
                      ),
                  ],
                ),
              ],
            ),
            TextButton(
              onPressed: () => _clear(ru),
              child: Text(ru ? 'Очистить журнал' : 'Clear journal'),
            ),
          ],
        ],
      ),
    );
  }
}
