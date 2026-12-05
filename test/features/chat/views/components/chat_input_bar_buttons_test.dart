import 'package:flutter/material.dart';
import 'package:flutter_localizations/flutter_localizations.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/core/theme/app_theme.dart';
import 'package:localmind/features/chat/providers/chat_providers.dart';
import 'package:localmind/features/chat/views/components/chat_input_bar.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/features/servers/providers/server_providers.dart';
import 'package:localmind/features/tts/providers/tts_providers.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shadcn_ui/shadcn_ui.dart';
import 'package:shared_preferences/shared_preferences.dart';

void main() {
  testWidgets('input bar buttons are round with 48dp touch areas', (
    tester,
  ) async {
    SharedPreferences.setMockInitialValues({});
    final prefs = await SharedPreferences.getInstance();

    await tester.pumpWidget(
      ProviderScope(
        overrides: [
          sharedPreferencesProvider.overrideWithValue(prefs),
          chatProvider.overrideWith(_StubChatNotifier.new),
          activeServerProvider.overrideWith(_StubActiveServerNotifier.new),
          serversProvider.overrideWith(_StubServersNotifier.new),
          ttsProvider.overrideWith(_StubTtsNotifier.new),
        ],
        child: ShadTheme(
          data: AppTheme.lightShadTheme,
          child: MaterialApp(
            locale: const Locale('en'),
            localizationsDelegates: const [
              AppLocalizations.delegate,
              GlobalMaterialLocalizations.delegate,
              GlobalWidgetsLocalizations.delegate,
              GlobalCupertinoLocalizations.delegate,
            ],
            supportedLocales: AppLocalizations.supportedLocales,
            home: Scaffold(
              body: ChatInputBar(
                onSend: (text, {attachments}) {},
                onStop: () {},
              ),
            ),
          ),
        ),
      ),
    );
    await tester.pump();

    final send = find.byKey(const ValueKey('chat_send_button'));
    expect(send, findsOneWidget);
    expect(tester.getSize(send), const Size(48, 48));

    final addButton = find.byKey(const ValueKey('chat_add_button'));
    expect(addButton, findsOneWidget);
    expect(tester.getSize(addButton), const Size(48, 48));
    expect(
      tester.getSize(find.byKey(const ValueKey('chat_add_circle'))),
      const Size(40, 40),
    );

    final sendCircle = tester.widget<AnimatedContainer>(
      find.descendant(of: send, matching: find.byType(AnimatedContainer)),
    );
    final decoration = sendCircle.decoration! as BoxDecoration;
    expect(decoration.shape, BoxShape.circle);
    expect(tester.takeException(), isNull);
  });
}

class _StubChatNotifier extends ChatNotifier {
  @override
  ChatState build() => const ChatState();
}

class _StubActiveServerNotifier extends ActiveServerNotifier {
  @override
  Server? build() => null;
}

class _StubServersNotifier extends ServersNotifier {
  @override
  Future<List<Server>> build() async => const [];
}

class _StubTtsNotifier extends TtsNotifier {
  @override
  TtsState build() => const TtsState();
}
