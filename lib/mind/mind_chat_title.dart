import 'package:localmind/l10n/app_localizations.dart';

/// Mind: the database keeps the default title as the literal 'New Chat'.
/// Show it in the app language; any other title is returned unchanged.
String mindChatTitle(String title, AppLocalizations l10n) {
  if (title.trim() == 'New Chat') return l10n.nav_new_chat;
  return title;
}
