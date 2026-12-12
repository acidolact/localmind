import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/app_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/features/conversations/data/models/conversation_folder.dart';
import 'package:localmind/features/conversations/providers/conversation_providers.dart'
    as conv;
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:localmind/mind/mind_quick_ask_folder.dart';
import 'package:shared_preferences/shared_preferences.dart';

var _made = 0;
final _names = <String>[];

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  setUp(() {
    _made = 0;
    _names.clear();
  });

  Future<ProviderContainer> open({String? localeCode}) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();
    final container = ProviderContainer(
      overrides: [
        sharedPreferencesProvider.overrideWithValue(prefs),
        settingsProvider.overrideWith(() => _Settings(localeCode)),
        conv.conversationFoldersProvider.overrideWith(_Folders.new),
      ],
    );
    addTearDown(container.dispose);
    return container;
  }

  test('the folder name follows the app or the system language', () {
    expect(mindQuickAskFolderName('ru', 'en'), 'Быстрый ввод');
    expect(mindQuickAskFolderName('ru_RU', 'en'), 'Быстрый ввод');
    expect(mindQuickAskFolderName('en', 'ru'), 'Quick ask');
    expect(mindQuickAskFolderName(null, 'ru'), 'Быстрый ввод');
    expect(mindQuickAskFolderName('', 'de'), 'Quick ask');
  });

  test('the folder is created once and then found by its saved id', () async {
    final container = await open(localeCode: 'en');
    final first = await mindQuickAskFolderId(container);
    final second = await mindQuickAskFolderId(container);
    expect(first, 'folder-1');
    expect(second, 'folder-1');
    expect(_made, 1);
    expect(_names, ['Quick ask']);
    expect(
      container.read(sharedPreferencesProvider).getString(mindQuickAskFolderKey),
      'folder-1',
    );
  });

  test('a Russian app language names the folder in Russian', () async {
    final container = await open(localeCode: 'ru');
    await mindQuickAskFolderId(container);
    expect(_names, ['Быстрый ввод']);
  });

  test('a renamed folder is still the same folder', () async {
    final container = await open(localeCode: 'en');
    await mindQuickAskFolderId(container);
    (container.read(conv.conversationFoldersProvider.notifier) as _Folders)
        .rename('folder-1', 'Mine');
    expect(await mindQuickAskFolderId(container), 'folder-1');
    expect(_made, 1);
  });

  test('a deleted folder is created again', () async {
    final container = await open(localeCode: 'en');
    await mindQuickAskFolderId(container);
    (container.read(conv.conversationFoldersProvider.notifier) as _Folders)
        .drop('folder-1');
    expect(await mindQuickAskFolderId(container), 'folder-2');
    expect(_made, 2);
    expect(
      container.read(sharedPreferencesProvider).getString(mindQuickAskFolderKey),
      'folder-2',
    );
  });
}

class _Settings extends SettingsNotifier {
  _Settings(this.localeCode);

  final String? localeCode;

  @override
  AppSettings build() => AppSettings(localeCode: localeCode);
}

class _Folders extends conv.ConversationFoldersNotifier {
  @override
  Future<List<ConversationFolder>> build() async => [];

  @override
  Future<ConversationFolder> createFolder(String name) async {
    _made++;
    _names.add(name);
    final folder = ConversationFolder(
      id: 'folder-$_made',
      name: name,
      createdAt: DateTime.utc(2026),
    );
    state = AsyncData([...?state.value, folder]);
    return folder;
  }

  void rename(String id, String name) {
    state = AsyncData([
      for (final f in state.value ?? <ConversationFolder>[])
        if (f.id == id) f.copyWith(name: name) else f,
    ]);
  }

  void drop(String id) {
    state = AsyncData([
      for (final f in state.value ?? <ConversationFolder>[])
        if (f.id != id) f,
    ]);
  }
}
