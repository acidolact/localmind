import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:go_router/go_router.dart';
import 'package:localmind/core/routes/app_routes.dart';
import 'package:localmind/core/services/android_assistant_service.dart';
import 'package:localmind/features/chat/providers/tooling_providers.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:localmind/mind/mind_onboarding_assistant_screen.dart';

Widget _app(bool supported) {
  final router = GoRouter(
    initialLocation: '/start',
    routes: [
      GoRoute(
        path: '/start',
        builder: (_, _) => const MindOnboardingAssistantScreen(),
      ),
      GoRoute(
        path: AppRoutes.onboardingNotifications,
        builder: (_, _) => const Scaffold(body: Text('NEXT-STEP')),
      ),
    ],
  );
  return ProviderScope(
    overrides: [
      androidAssistantServiceProvider.overrideWithValue(
        AndroidAssistantService(supportedPlatform: supported),
      ),
      webSearchReadyProvider.overrideWith((ref) async => false),
    ],
    child: MaterialApp.router(
      routerConfig: router,
      locale: const Locale('en'),
      localizationsDelegates: AppLocalizations.localizationsDelegates,
      supportedLocales: AppLocalizations.supportedLocales,
    ),
  );
}

void main() {
  testWidgets('shows the readiness list and goes to the next step', (
    tester,
  ) async {
    await tester.pumpWidget(_app(true));
    await tester.pumpAndSettle();
    expect(find.text('Mind as an assistant'), findsOneWidget);
    expect(find.text('Assistant role'), findsOneWidget);
    expect(find.text('Set as assistant'), findsOneWidget);
    expect(find.text('Try saying'), findsOneWidget);
    await tester.tap(find.text('Next'));
    await tester.pumpAndSettle();
    expect(find.text('NEXT-STEP'), findsOneWidget);
  });

  testWidgets('is skipped when the platform has no assistant', (tester) async {
    await tester.pumpWidget(_app(false));
    await tester.pumpAndSettle();
    expect(find.text('NEXT-STEP'), findsOneWidget);
    expect(find.text('Assistant role'), findsNothing);
  });
}
