import 'tools/tool_definition.dart';

/// Names of the phone tools the assistant may call (T28). Alarm, timer and map
/// are run by Kotlin (`dev/ustno/mind/tools`); this file only checks and
/// cleans the arguments and lists the tools for the model.
const mindSetAlarmTool = 'set_alarm';
const mindSetTimerTool = 'set_timer';
const mindShowAlarmsTool = 'show_alarms';
const mindNextAlarmTool = 'next_alarm';
const mindOpenMapTool = 'open_map';

const mindAndroidToolNames = {
  mindSetAlarmTool,
  mindSetTimerTool,
  mindShowAlarmsTool,
  mindNextAlarmTool,
  mindOpenMapTool,
};

bool mindIsAndroidToolName(String name) => mindAndroidToolNames.contains(name);

/// The arguments of one call after checking: [args] when [error] is null,
/// else [error] is a sentence for the model.
class MindAndroidArgs {
  const MindAndroidArgs.ok(this.args) : error = null;
  const MindAndroidArgs.bad(this.error) : args = const {};

  /// What Kotlin gets: `hour`, `minute`, `label`, `days` (Calendar numbers,
  /// Sunday is 1), `seconds`, `query`. Only the keys of the tool are present.
  final Map<String, Object?> args;
  final String? error;
}

const _maxLabel = 80;
const _maxQuery = 200;
const _maxTimerSeconds = 86400;
const _dayNames = ['mon', 'tue', 'wed', 'thu', 'fri', 'sat', 'sun'];

/// Checks and cleans the arguments the model sent for [tool].
MindAndroidArgs mindParseAndroidArgs(String tool, Map<String, dynamic>? raw) {
  final args = raw ?? const <String, dynamic>{};
  switch (tool) {
    case mindSetAlarmTool:
      return _alarm(args);
    case mindSetTimerTool:
      return _timer(args);
    case mindOpenMapTool:
      return _map(args);
    case mindShowAlarmsTool:
    case mindNextAlarmTool:
      return const MindAndroidArgs.ok({});
    default:
      return const MindAndroidArgs.bad('Unknown tool.');
  }
}

/// The checked arguments of [tool] for the panel, or null when [tool] is not
/// a phone tool or the arguments are wrong.
Map<String, Object?>? mindAndroidPanelArgs(
  String tool,
  Map<String, dynamic>? raw,
) {
  if (!mindIsAndroidToolName(tool)) return null;
  final parsed = mindParseAndroidArgs(tool, raw);
  return parsed.error == null ? parsed.args : null;
}

MindAndroidArgs _alarm(Map<String, dynamic> args) {
  final hour = _whole(args['hour']);
  if (hour == null || hour < 0 || hour > 23) {
    return const MindAndroidArgs.bad(
      'hour must be a whole number from 0 to 23. Ask the user for the time.',
    );
  }
  final minute = args['minute'] == null ? 0 : _whole(args['minute']);
  if (minute == null || minute < 0 || minute > 59) {
    return const MindAndroidArgs.bad(
      'minute must be a whole number from 0 to 59.',
    );
  }
  final days = _calendarDays(args['days']);
  if (days == null) {
    return const MindAndroidArgs.bad(
      'days must be weekday numbers from 1 (Monday) to 7 (Sunday).',
    );
  }
  final label = _text(args['label'], _maxLabel);
  return MindAndroidArgs.ok({
    'hour': hour,
    'minute': minute,
    'label': ?label,
    if (days.isNotEmpty) 'days': days,
  });
}

MindAndroidArgs _timer(Map<String, dynamic> args) {
  final seconds = _whole(args['seconds']);
  if (seconds == null || seconds < 1 || seconds > _maxTimerSeconds) {
    return const MindAndroidArgs.bad(
      'seconds must be a whole number from 1 to 86400. '
      'Ask the user for the length.',
    );
  }
  final label = _text(args['label'], _maxLabel);
  return MindAndroidArgs.ok({'seconds': seconds, 'label': ?label});
}

MindAndroidArgs _map(Map<String, dynamic> args) {
  final query = _text(args['query'], _maxQuery);
  if (query == null) {
    return const MindAndroidArgs.bad(
      'query is required: the address or place to show. '
      'Ask the user where.',
    );
  }
  return MindAndroidArgs.ok({'query': query});
}

/// A whole number from a number or a numeric string; null for anything else.
int? _whole(Object? value) {
  if (value is int) return value;
  if (value is double) {
    return value.isFinite && value == value.truncateToDouble()
        ? value.toInt()
        : null;
  }
  if (value is String) return int.tryParse(value.trim());
  return null;
}

/// Trimmed text on one line, at most [max] characters; null when empty.
String? _text(Object? value, int max) {
  if (value is! String) return null;
  final clean = value.trim().replaceAll(RegExp(r'\s+'), ' ');
  if (clean.isEmpty) return null;
  final runes = clean.runes;
  return runes.length <= max ? clean : String.fromCharCodes(runes.take(max));
}

/// The days as Calendar numbers (Sunday 1 ... Saturday 7), sorted, each once.
/// Input: numbers 1 (Monday) to 7 (Sunday) or English day names. Null when
/// any item is not a day; an empty list when there are no days.
List<int>? _calendarDays(Object? raw) {
  if (raw == null) return const [];
  if (raw is! List) return null;
  final out = <int>{};
  for (final item in raw) {
    final iso = _isoDay(item);
    if (iso == null) return null;
    out.add(iso == 7 ? 1 : iso + 1);
  }
  return out.toList()..sort();
}

int? _isoDay(Object? value) {
  if (value is String) {
    final name = value.trim().toLowerCase();
    if (name.length >= 3) {
      final index = _dayNames.indexOf(name.substring(0, 3));
      if (index >= 0) return index + 1;
    }
  }
  final number = _whole(value);
  return number != null && number >= 1 && number <= 7 ? number : null;
}

/// The tools as the model sees them.
const mindAndroidToolDefinitions = [
  ToolDefinition(
    name: mindSetAlarmTool,
    description:
        'Set an alarm on the phone. Call it as soon as the time is clear '
        'from the user\'s words. Do not ask for confirmation: the app asks '
        'the user itself. Ask the user only when the time is missing.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'hour': {
          'type': 'integer',
          'description': 'Hour, 0 to 23 (24-hour clock).',
        },
        'minute': {
          'type': 'integer',
          'description': 'Minute, 0 to 59. Defaults to 0.',
        },
        'label': {'type': 'string', 'description': 'Optional alarm name.'},
        'days': {
          'type': 'array',
          'items': {'type': 'integer'},
          'description':
              'Optional repeat days, 1 (Monday) to 7 (Sunday). '
              'Leave out for a single alarm.',
        },
      },
      'required': ['hour'],
    },
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindSetTimerTool,
    description:
        'Start a countdown timer on the phone. Call it as soon as the length '
        'is clear. Do not ask for confirmation: the app asks the user itself.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'seconds': {
          'type': 'integer',
          'description': 'Length in seconds, 1 to 86400.',
        },
        'label': {'type': 'string', 'description': 'Optional timer name.'},
      },
      'required': ['seconds'],
    },
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindShowAlarmsTool,
    description:
        'Open the list of alarms in the clock app. The phone cannot give the '
        'list to you, the user reads it there.',
    inputSchema: {'type': 'object', 'properties': {}},
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindNextAlarmTool,
    description:
        'Tell when the next alarm will ring. Answers with a date and time, '
        'or says that no alarm is set.',
    inputSchema: {'type': 'object', 'properties': {}},
    providerType: ToolProviderType.builtIn,
  ),
  ToolDefinition(
    name: mindOpenMapTool,
    description:
        'Open the map app and search for an address or a place. Call it as '
        'soon as the place is clear. Do not ask for confirmation: the app '
        'asks the user itself. Ask the user only when the place is missing.',
    inputSchema: {
      'type': 'object',
      'properties': {
        'query': {
          'type': 'string',
          'description': 'Address or place name, as the user said it.',
        },
      },
      'required': ['query'],
    },
    providerType: ToolProviderType.builtIn,
  ),
];
