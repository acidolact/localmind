// Mind: one line that tells the assistant the current date and time.
// Pure functions: the time is passed in, so tests do not depend on the clock.

const _weekdays = [
  'Monday',
  'Tuesday',
  'Wednesday',
  'Thursday',
  'Friday',
  'Saturday',
  'Sunday',
];

String _two(int value) => value.toString().padLeft(2, '0');

/// One line: weekday, date, time, UTC offset, zone name, language, model.
///
/// [now] is the local time. [utcOffset] and [zoneName] override the values
/// taken from [now] (used by tests). [localeName] is a code such as `ru`,
/// `ru_RU` or `en-US`; anything that is not a 2-3 letter language is left
/// out. [modelName] is cleaned of line breaks and cut to 80 characters.
String mindNowContext({
  required DateTime now,
  String? localeName,
  String? modelName,
  Duration? utcOffset,
  String? zoneName,
}) {
  final offset = utcOffset ?? now.timeZoneOffset;
  final name = (zoneName ?? now.timeZoneName).trim();
  final minutes = offset.inMinutes.abs();
  final sign = offset.isNegative ? '-' : '+';
  var zone = 'UTC$sign${_two(minutes ~/ 60)}:${_two(minutes % 60)}';
  if (name.isNotEmpty &&
      name != 'UTC' &&
      !name.startsWith('+') &&
      !name.startsWith('-')) {
    zone = '$zone, $name';
  }

  final date =
      '${now.year.toString().padLeft(4, '0')}-${_two(now.month)}-${_two(now.day)}';
  final time = '${_two(now.hour)}:${_two(now.minute)}';
  final text = StringBuffer(
    'Now: ${_weekdays[now.weekday - 1]}, $date $time ($zone).',
  );

  final language = (localeName ?? '')
      .trim()
      .split(RegExp(r'[_.\-]'))
      .first
      .toLowerCase();
  if (RegExp(r'^[a-z]{2,3}$').hasMatch(language)) {
    text.write(' User language: $language.');
  }

  var model = (modelName ?? '').replaceAll(RegExp(r'\s+'), ' ').trim();
  if (model.length > 80) model = model.substring(0, 80).trim();
  if (model.isNotEmpty) text.write(' Model: $model.');

  text.write(' Use this for questions about the date and time.');
  return text.toString();
}

/// Appends [line] to [systemContent] as its own paragraph.
String mindWithNow(String? systemContent, String line) {
  if (systemContent == null || systemContent.trim().isEmpty) return line;
  return '$systemContent\n\n$line';
}
