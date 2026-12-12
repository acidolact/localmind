import 'dart:ui' show PlatformDispatcher;

import 'package:flutter_riverpod/flutter_riverpod.dart' show ProviderContainer;

import '../core/providers/app_providers.dart' show settingsProvider;
import '../core/providers/storage_providers.dart'
    show sharedPreferencesProvider;
import '../features/conversations/providers/conversation_providers.dart'
    as conv;

/// SharedPreferences key: id of the folder that holds the chats of the quick
/// ask panel (D23).
const mindQuickAskFolderKey = 'mind_quick_ask_folder_id';

/// Name of a newly created panel folder: Russian when the app language (or,
/// when it follows the system, the system language) is Russian, else English.
String mindQuickAskFolderName(String? localeCode, String systemLanguage) {
  final code = (localeCode == null || localeCode.isEmpty)
      ? systemLanguage
      : localeCode;
  return code.toLowerCase().startsWith('ru') ? 'Быстрый ввод' : 'Quick ask';
}

/// Id of the panel folder. The saved id is looked up among the existing
/// folders (a renamed folder is still found); when it is missing, a folder is
/// created and its id saved. Returns null on any failure: the chat is then
/// created without a folder and the question is never blocked.
Future<String?> mindQuickAskFolderId(ProviderContainer container) async {
  try {
    final prefs = container.read(sharedPreferencesProvider);
    final folders = await container.read(conv.conversationFoldersProvider.future);
    final saved = prefs.getString(mindQuickAskFolderKey);
    if (saved != null && folders.any((f) => f.id == saved)) return saved;
    final name = mindQuickAskFolderName(
      container.read(settingsProvider).localeCode,
      PlatformDispatcher.instance.locale.languageCode,
    );
    final folder = await container
        .read(conv.conversationFoldersProvider.notifier)
        .createFolder(name);
    await prefs.setString(mindQuickAskFolderKey, folder.id);
    return folder.id;
  } catch (_) {
    return null;
  }
}
