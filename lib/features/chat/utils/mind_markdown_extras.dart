import 'markdown_code_segments.dart';

// Mind: Markdown that gpt_markdown 1.1.x does not understand (see T52a).
// Rewrites it into forms it does understand, and closes half-written
// constructs while an answer is still streaming. Code is never touched.

/// Rewrites [input] for gpt_markdown:
/// - `_x_` becomes `*x*`, `__x__` becomes `**x**`;
/// - bare `https://...` and `<https://...>` become `[url](url)`;
/// - `\*`, `\_`, `\~` lose their backslash (`\*` and `\~` become look-alike
///   characters so they cannot pair up into emphasis);
/// - `***`, `___`, `- - -` lines become `---`;
/// - `- [ ] x` / `- [x] x` become `[ ] x` / `[x] x` (a checkbox row);
/// - `+ item` becomes `- item`.
///
/// With [streaming] true, an unclosed `**`, `~~` or `` ` `` in the last
/// paragraph is closed (or a dangling marker dropped), and a lone table
/// header row is hidden until its delimiter row arrives.
String normalizeMarkdownExtras(String input, {bool streaming = false}) {
  if (input.isEmpty) return input;
  final segments = splitFencedCode(input);
  final out = StringBuffer();
  for (final segment in segments) {
    if (segment.isCode) {
      out.write(segment.text);
    } else {
      out.write(_convertInline(_convertBlocks(segment.text)));
    }
  }
  final result = out.toString();
  if (!streaming || segments.isEmpty || segments.last.isCode) return result;
  return _closeOpenConstructs(result);
}

final _hrLine = RegExp(r'^ {0,3}([-*_])(?: *\1){2,} *$');
final _taskItem = RegExp(r'^(\s*)[-*+] \[([ xX])\] (?=\S)');
final _plusBullet = RegExp(r'^(\s*)\+ (?=\S)');

String _convertBlocks(String text) {
  final lines = text.split('\n');
  for (var i = 0; i < lines.length; i++) {
    final line = lines[i];
    if (_hrLine.hasMatch(line)) {
      lines[i] = '---';
      continue;
    }
    final task = _taskItem.firstMatch(line);
    if (task != null) {
      lines[i] =
          '${task[1]}[${task[2]!.toLowerCase()}] ${line.substring(task.end)}';
      continue;
    }
    lines[i] = line.replaceFirstMapped(_plusBullet, (m) => '${m[1]}- ');
  }
  return lines.join('\n');
}

/// One pass over the text. Alternatives that must stay as they are (code,
/// LaTeX, links, images) come first, so nothing inside them is rewritten.
final _inline = RegExp(
  r'(?<code>``[^\n]*?``|`[^`\n]+`)'
  r'|(?<mathp>\\\([\s\S]*?\\\))'
  r'|(?<mathb>\\\[[\s\S]*?\\\])'
  r'|(?<link>!?\[[^\]\n]*\]\([^)\s]*\))'
  r'|(?<angle><https?://[^\s<>]+>)'
  r'|(?<url>https?://[^\s<>()\[\]]+)'
  r'|(?<esc>\\[*_~])'
  r'|(?<ub>(?<![\p{L}\p{N}_\\*])__(?=[^\s_])[^\n]+?(?<=[^\s_])__(?![\p{L}\p{N}_*]))'
  r'|(?<ui>(?<![\p{L}\p{N}_\\])_(?=[^\s_])[^_\n]+?(?<=[^\s_])_(?![\p{L}\p{N}_]))',
  unicode: true,
);

String _convertInline(String text) {
  if (!text.contains('_') &&
      !text.contains('http') &&
      !text.contains(r'\')) {
    return text;
  }
  return text.replaceAllMapped(_inline, (match) {
    final m = match as RegExpMatch;
    final angle = m.namedGroup('angle');
    if (angle != null) {
      final url = angle.substring(1, angle.length - 1);
      return '[$url]($url)';
    }
    final bare = m.namedGroup('url');
    if (bare != null) {
      var url = bare;
      var tail = '';
      while (url.isNotEmpty && '.,;:!?\'"'.contains(url[url.length - 1])) {
        tail = '${url[url.length - 1]}$tail';
        url = url.substring(0, url.length - 1);
      }
      if (url.endsWith('://')) return m[0]!;
      return '[$url]($url)$tail';
    }
    final esc = m.namedGroup('esc');
    if (esc != null) {
      return switch (esc) {
        r'\*' => '∗',
        r'\~' => '∼',
        _ => '_',
      };
    }
    final ub = m.namedGroup('ub');
    if (ub != null) {
      final inner = ub.substring(2, ub.length - 2);
      return inner.contains('*') ? ub : '**$inner**';
    }
    final ui = m.namedGroup('ui');
    if (ui != null) {
      final inner = ui.substring(1, ui.length - 1);
      return inner.contains('*') ? ui : '*$inner*';
    }
    return m[0]!;
  });
}

final _balancedCode = RegExp(r'`[^`\n]*`');
final _escapedMarker = RegExp(r'\\[*~`]');

String _closeOpenConstructs(String text) {
  final cut = text.lastIndexOf('\n\n');
  final head = cut == -1 ? '' : text.substring(0, cut + 2);
  var para = cut == -1 ? text : text.substring(cut + 2);

  final rows = para.trim().split('\n');
  if (rows.length == 1 && rows.first.trimLeft().startsWith('|')) {
    return head;
  }

  final stripped = para
      .replaceAll(_escapedMarker, '')
      .replaceAll(_balancedCode, '');
  for (final marker in const ['`', '~~', '**']) {
    final count = marker.allMatches(stripped).length;
    if (count.isOdd) {
      para = para.trimRight();
      para = para.endsWith(marker)
          ? para.substring(0, para.length - marker.length)
          : '$para$marker';
    }
  }
  return '$head$para';
}
