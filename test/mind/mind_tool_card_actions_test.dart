import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/features/chat/data/models/message.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';
import 'package:localmind/features/chat/views/components/chat_bubble/assistant_bubble.dart';
import 'package:localmind/features/chat/views/components/chat_bubble/tool_bubble/tool_bubble.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shared_preferences/shared_preferences.dart';

Message _call() => Message(
  id: 'a1',
  conversationId: 'c',
  role: MessageRole.assistant,
  content: '',
  createdAt: DateTime(2026, 12, 5),
  toolEvents: [
    ToolEvent(
      eventId: 'e1.1',
      timestamp: DateTime(2026, 12, 5),
      status: ToolEventStatus.completed,
      toolName: 'calendar_events',
      providerType: ToolProviderType.builtIn,
    ),
  ],
);

Message _result() => Message(
  id: 't1',
  conversationId: 'c',
  role: MessageRole.tool,
  content: 'Events',
  createdAt: DateTime(2026, 12, 5),
  parentMessageId: 'a1',
);

Future<void> _pump(WidgetTester tester, Widget body) async {
  SharedPreferences.setMockInitialValues({});
  final prefs = await SharedPreferences.getInstance();
  await tester.pumpWidget(
    ProviderScope(
      overrides: [sharedPreferencesProvider.overrideWithValue(prefs)],
      child: MaterialApp(
        locale: const Locale('ru'),
        localizationsDelegates: AppLocalizations.localizationsDelegates,
        supportedLocales: AppLocalizations.supportedLocales,
        home: Scaffold(body: SingleChildScrollView(child: body)),
      ),
    ),
  );
  await tester.pump();
}

void main() {
  testWidgets('a tool call answered by a result has no action row', (
    tester,
  ) async {
    await _pump(
      tester,
      AssistantBubble(message: _call(), allMessages: [_call(), _result()]),
    );
    expect(find.byKey(const ValueKey('message_action_more')), findsNothing);
    expect(find.text('ДЕЙСТВИЯ СИСТЕМЫ'), findsOneWidget);
    expect(find.text('1 действие'), findsOneWidget);
  });

  testWidgets('a tool call without a result keeps its action row', (
    tester,
  ) async {
    await _pump(tester, AssistantBubble(message: _call(), allMessages: [_call()]));
    expect(find.byKey(const ValueKey('message_action_more')), findsOneWidget);
  });

  testWidgets('the old tool bubble wraps a long id without overflow', (
    tester,
  ) async {
    final message = Message(
      id: 't2',
      conversationId: 'c',
      role: MessageRole.tool,
      content: 'x' * 300,
      toolCallId: 'call_1796476501481_1_calendar_events_1.completed_${'y' * 80}',
      createdAt: DateTime(2026, 12, 5),
    );
    await _pump(tester, ToolBubble(message: message));
    expect(tester.takeException(), isNull);
  });
}
