import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:hugeicons/hugeicons.dart';

import '../core/routes/app_routes.dart';
import '../core/services/android_assistant_service.dart';
import '../features/settings/views/mind_readiness_setting.dart';
import '../features/settings/views/mind_trial_dictation.dart';
import 'mind_example_phrases.dart';

/// Mind (T49a): onboarding step "Mind as an assistant". It sits in the
/// assembly layer because it reuses the readiness list from the settings
/// feature (features must not import each other). Texts are in code, not in
/// ARB, like the other Mind screens. Nothing is stored or logged here.
class MindOnboardingAssistantScreen extends ConsumerStatefulWidget {
  const MindOnboardingAssistantScreen({super.key});

  @override
  ConsumerState<MindOnboardingAssistantScreen> createState() =>
      _MindOnboardingAssistantScreenState();
}

class _MindOnboardingAssistantScreenState
    extends ConsumerState<MindOnboardingAssistantScreen> {
  bool _skipped = false;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (!mounted) return;
      final service = ref.read(androidAssistantServiceProvider);
      if (!service.isSupportedPlatform) {
        setState(() => _skipped = true);
        context.pushReplacement(AppRoutes.onboardingNotifications);
      }
    });
  }

  Future<void> _setRole() async {
    final service = ref.read(androidAssistantServiceProvider);
    try {
      final status = await service.getStatus();
      if (status == AndroidAssistantStatus.available) {
        await service.requestRole();
      } else {
        await service.openSettings();
      }
    } catch (_) {
      // The list refreshes when the app returns; nothing to show here.
    }
  }

  void _next() {
    context.push(AppRoutes.onboardingNotifications);
  }

  @override
  Widget build(BuildContext context) {
    if (_skipped) return const Scaffold();
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final theme = Theme.of(context);
    return Scaffold(
      appBar: AppBar(
        title: Text(ru ? 'Mind как ассистент' : 'Mind as an assistant'),
        leading: IconButton(
          icon: const HugeIcon(icon: HugeIcons.strokeRoundedArrowLeft01),
          onPressed: () => context.pop(),
        ),
      ),
      body: SafeArea(
        child: Padding(
          padding: const EdgeInsets.symmetric(horizontal: 24, vertical: 16),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                ru
                    ? 'Долгое нажатие на кнопку «Домой» открывает быстрый '
                          'вопрос. Для этого Mind должен быть ассистентом по '
                          'умолчанию. Это можно сделать позже в настройках.'
                    : 'A long press on the Home button opens the quick '
                          'question. For that Mind must be the default '
                          'assistant. You can do it later in settings.',
                style: theme.textTheme.bodyLarge,
              ),
              const SizedBox(height: 16),
              const Expanded(
                child: SingleChildScrollView(
                  child: Column(
                    children: [
                      MindExamplePhrases(),
                      MindReadinessSetting(),
                      MindTrialDictation(),
                    ],
                  ),
                ),
              ),
              const SizedBox(height: 16),
              FilledButton(
                onPressed: _setRole,
                child: Text(
                  ru ? 'Назначить ассистентом' : 'Set as assistant',
                ),
              ),
              const SizedBox(height: 8),
              TextButton(
                onPressed: _next,
                child: Text(ru ? 'Далее' : 'Next'),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
