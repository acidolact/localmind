// Mind (T52e): Markdown to plain speech text, run before the author's own
// `_stripMarkdown` in `TtsTextProcessor`. Pure Dart, no Flutter imports.

final RegExp _fenceStart = RegExp(r'^(```|~~~)');
final RegExp _rule = RegExp(r'^(?:(?:-\s*){3,}|(?:\*\s*){3,}|(?:_\s*){3,})$');
final RegExp _setext = RegExp(r'^\s*={2,}\s*$');
final RegExp _refDef = RegExp(r'^\s*\[[^\]]+\]:\s*\S+.*$');
final RegExp _quote = RegExp(r'^(?:\s*>\s?)+');
final RegExp _heading = RegExp(r'^\s{0,3}#{1,6}\s+');
final RegExp _headingTail = RegExp(r'\s+#+\s*$');
final RegExp _listItem = RegExp(
  r'^\s*(?:[-*+]|\d{1,9}[.)])\s+(?:\[[ xX]\]\s+)?',
);
final RegExp _image = RegExp(r'!\[([^\]]*)\]\((?:[^()]|\([^()]*\))*\)');
final RegExp _link = RegExp(r'\[([^\]]*)\]\((?:[^()]|\([^()]*\))*\)');
final RegExp _refLink = RegExp(r'\[([^\]]+)\]\[[^\]]*\]');
final RegExp _autolink = RegExp(r'<(?:https?://|mailto:)[^>\s]*>');
final RegExp _bareUrl = RegExp(r'https?://[^\s)>\]]*[^\s)>\].,;:!?]');
final RegExp _htmlTag = RegExp(
  r'</?(?:br|p|div|span|b|i|u|em|strong|code|pre|ul|ol|li|a|img|table|tr|td|th|thead|tbody|h[1-6]|details|summary|sup|sub|hr)(?:\s[^<>]*)?/?>',
  caseSensitive: false,
);
final RegExp _strike = RegExp(r'~~(.+?)~~');
final RegExp _escaped = RegExp(r'\\([\\`*_{}\[\]()#+\-.!|>~<])');
final RegExp _sentenceEnd = RegExp(r'[.!?:;]$');
final RegExp _separatorChars = RegExp(r'^[\s|:\-]+$');

/// Turns Markdown into text that reads well aloud: fenced code is dropped,
/// table rows become "cell, cell." lines, links keep only their text, bare
/// addresses and HTML tags are dropped, markers of headings, quotes, lists and
/// checkboxes are removed. Emphasis marks are left to the author's rules.
String mindSpeechMarkdown(String text) {
  if (text.isEmpty) return text;
  final lines = text.replaceAll('\r\n', '\n').split('\n');
  final out = <String>[];
  var fence = '';
  var inTable = false;
  for (var i = 0; i < lines.length; i++) {
    final line = lines[i];
    final trimmed = line.trim();
    if (fence.isNotEmpty) {
      if (trimmed.startsWith(fence)) fence = '';
      continue;
    }
    final open = _fenceStart.firstMatch(trimmed);
    if (open != null) {
      fence = open.group(1)!;
      inTable = false;
      out.add('');
      continue;
    }
    final next = i + 1 < lines.length ? lines[i + 1].trim() : '';
    if (_isSeparator(trimmed)) {
      inTable = true;
      continue;
    }
    if (trimmed.contains('|') && _isSeparator(next)) {
      inTable = true;
      out.add(_inline(_tableRow(trimmed)));
      continue;
    }
    if ((inTable && trimmed.contains('|')) || trimmed.startsWith('|')) {
      out.add(_inline(_tableRow(trimmed)));
      continue;
    }
    inTable = false;
    if (_rule.hasMatch(trimmed)) {
      out.add('');
      continue;
    }
    if (_setext.hasMatch(line) || _refDef.hasMatch(line)) continue;
    var s = line.replaceFirst(_quote, '');
    if (_heading.hasMatch(s)) {
      s = s.replaceFirst(_heading, '').replaceFirst(_headingTail, '');
    }
    s = s.replaceFirst(_listItem, '');
    out.add(_inline(s));
  }
  return out.join('\n');
}

bool _isSeparator(String trimmed) =>
    trimmed.contains('|') &&
    trimmed.contains('-') &&
    _separatorChars.hasMatch(trimmed);

String _tableRow(String trimmed) {
  var s = trimmed;
  if (s.startsWith('|')) s = s.substring(1);
  if (s.endsWith('|')) s = s.substring(0, s.length - 1);
  final cells = s
      .split('|')
      .map((cell) => cell.trim())
      .where((cell) => cell.isNotEmpty)
      .toList();
  if (cells.isEmpty) return '';
  final joined = cells.join(', ');
  return _sentenceEnd.hasMatch(joined) ? joined : '$joined.';
}

String _inline(String line) {
  var s = line;
  s = s.replaceAllMapped(_image, (m) => m.group(1)!);
  s = s.replaceAllMapped(_link, (m) => m.group(1)!);
  s = s.replaceAllMapped(_refLink, (m) => m.group(1)!);
  s = s.replaceAll(_autolink, ' ');
  s = s.replaceAll(_bareUrl, ' ');
  s = s.replaceAll(_htmlTag, ' ');
  s = s.replaceAllMapped(_strike, (m) => m.group(1)!);
  s = s.replaceAllMapped(_escaped, (m) => m.group(1)!);
  return s;
}
