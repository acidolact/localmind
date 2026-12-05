import 'dart:ui';

import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:localmind/mind/mind_chat_title.dart';

void main() {
  final ru = lookupAppLocalizations(const Locale('ru'));
  final en = lookupAppLocalizations(const Locale('en'));

  test('default title is localized', () {
    expect(mindChatTitle('New Chat', ru), 'Новый чат');
    expect(mindChatTitle(' New Chat ', ru), 'Новый чат');
    expect(mindChatTitle('New Chat', en), 'New Chat');
  });

  test('other titles are unchanged', () {
    expect(mindChatTitle('Погода в Москве', ru), 'Погода в Москве');
    expect(mindChatTitle('new chat', ru), 'new chat');
    expect(mindChatTitle('', ru), '');
  });
}
