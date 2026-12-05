import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/theme/app_theme.dart';
import 'package:localmind/features/chat/data/tools/adapters/tool_transport_adapter.dart';
import 'package:localmind/features/chat/providers/chat_providers.dart';
import 'package:localmind/features/chat/views/components/mind_tool_approval_host.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shadcn_ui/shadcn_ui.dart';

class _Answer {
  _Answer(this.approved, this.approval);
  final bool approved;
  final PendingToolApproval? approval;
}

class _StubChatNotifier extends ChatNotifier {
  final List<_Answer> answers = [];

  @override
  ChatState build() => const ChatState();

  void setApproval(PendingToolApproval? approval) {
    state = approval == null
        ? state.copyWith(clearPendingApproval: true)
        : state.copyWith(pendingToolApproval: approval);
  }

  @override
  void approveTool(bool approved, [PendingToolApproval? approval]) {
    answers.add(_Answer(approved, approval));
  }
}

PendingToolApproval _approval(String name) => PendingToolApproval(
  toolCall: ParsedToolCall(id: name, name: name, arguments: const {'q': 'x'}),
  completer: Completer<bool>(),
);

PendingToolApproval _alarmApproval() => PendingToolApproval(
  toolCall: const ParsedToolCall(
    id: 'alarm',
    name: 'set_alarm',
    arguments: {'hour': 7, 'minute': 30, 'label': 'Gym'},
  ),
  completer: Completer<bool>(),
);

void main() {
  late ProviderContainer container;

  _StubChatNotifier notifier() =>
      container.read(chatProvider.notifier) as _StubChatNotifier;

  Future<void> pumpHost(WidgetTester tester) async {
    container = ProviderContainer(
      overrides: [chatProvider.overrideWith(_StubChatNotifier.new)],
    );
    addTearDown(container.dispose);
    await tester.pumpWidget(
      UncontrolledProviderScope(
        container: container,
        child: ShadTheme(
          data: AppTheme.lightShadTheme,
          child: MaterialApp(
            locale: const Locale('en'),
            localizationsDelegates: AppLocalizations.localizationsDelegates,
            supportedLocales: AppLocalizations.supportedLocales,
            home: const Scaffold(
              body: MindToolApprovalHost(child: Text('body')),
            ),
          ),
        ),
      ),
    );
    await tester.pumpAndSettle();
  }

  testWidgets('Approve answers true to its own request', (tester) async {
    await pumpHost(tester);
    final a = _approval('tool_a');
    notifier().setApproval(a);
    await tester.pumpAndSettle();
    expect(find.text('Allow the tool tool_a?'), findsOneWidget);

    await tester.tap(find.text('Allow'));
    await tester.pumpAndSettle();

    expect(find.text('Allow the tool tool_a?'), findsNothing);
    expect(notifier().answers.length, 1);
    expect(notifier().answers.single.approved, isTrue);
    expect(identical(notifier().answers.single.approval, a), isTrue);
  });

  testWidgets('Reject answers false to its own request', (tester) async {
    await pumpHost(tester);
    final a = _approval('tool_a');
    notifier().setApproval(a);
    await tester.pumpAndSettle();

    await tester.tap(find.text('Deny'));
    await tester.pumpAndSettle();

    expect(find.text('Allow the tool tool_a?'), findsNothing);
    expect(notifier().answers.length, 1);
    expect(notifier().answers.single.approved, isFalse);
    expect(identical(notifier().answers.single.approval, a), isTrue);
  });

  testWidgets('Request end closes only its dialog, not a route above it', (
    tester,
  ) async {
    await pumpHost(tester);
    final a = _approval('tool_a');
    notifier().setApproval(a);
    await tester.pumpAndSettle();

    showDialog<void>(
      context: tester.element(find.text('body')),
      builder: (_) => const AlertDialog(title: Text('OTHER')),
    );
    await tester.pumpAndSettle();
    expect(find.text('OTHER'), findsOneWidget);

    notifier().setApproval(null);
    await tester.pumpAndSettle();

    expect(find.text('Allow the tool tool_a?'), findsNothing);
    expect(find.text('OTHER'), findsOneWidget);
    expect(notifier().answers.length, 1);
    expect(notifier().answers.single.approved, isFalse);
    expect(identical(notifier().answers.single.approval, a), isTrue);
  });

  testWidgets('Chat change: the old dialog never answers the next request', (
    tester,
  ) async {
    await pumpHost(tester);
    final a = _approval('tool_a');
    final b = _approval('tool_b');
    notifier().setApproval(a);
    await tester.pumpAndSettle();

    notifier().setApproval(null);
    await tester.pumpAndSettle();
    notifier().setApproval(b);
    await tester.pumpAndSettle();

    expect(find.text('Allow the tool tool_a?'), findsNothing);
    expect(find.text('Allow the tool tool_b?'), findsOneWidget);

    await tester.tap(find.text('Allow'));
    await tester.pumpAndSettle();

    expect(notifier().answers.length, 2);
    expect(notifier().answers[0].approved, isFalse);
    expect(identical(notifier().answers[0].approval, a), isTrue);
    expect(notifier().answers[1].approved, isTrue);
    expect(identical(notifier().answers[1].approval, b), isTrue);
  });

  testWidgets('Request ended before the first build leaves no dialog', (
    tester,
  ) async {
    await pumpHost(tester);
    notifier().setApproval(_approval('tool_a'));
    // Runs the post-frame callback that opens the dialog route.
    await tester.pump();
    notifier().setApproval(null);
    await tester.pumpAndSettle();

    expect(find.text('Allow the tool tool_a?'), findsNothing);
    expect(find.text('body'), findsOneWidget);
  });

  testWidgets('Phone request reads like the panel, JSON is under a toggle', (
    tester,
  ) async {
    await pumpHost(tester);
    notifier().setApproval(_alarmApproval());
    await tester.pumpAndSettle();

    expect(find.text('Set an alarm for 07:30?'), findsOneWidget);
    expect(find.textContaining('Gym'), findsOneWidget);
    expect(find.textContaining('"hour"'), findsNothing);

    await tester.tap(find.text('Technical details'));
    await tester.pumpAndSettle();
    expect(find.textContaining('"hour": 7'), findsOneWidget);
  });
}
