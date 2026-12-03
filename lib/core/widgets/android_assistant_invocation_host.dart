import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../services/android_assistant_service.dart';

class AndroidAssistantInvocationHost extends ConsumerStatefulWidget {
  const AndroidAssistantInvocationHost({required this.child, super.key});

  final Widget child;

  @override
  ConsumerState<AndroidAssistantInvocationHost> createState() =>
      _AndroidAssistantInvocationHostState();
}

class _AndroidAssistantInvocationHostState
    extends ConsumerState<AndroidAssistantInvocationHost> {
  StreamSubscription<void>? _subscription;

  @override
  void initState() {
    super.initState();
    final service = ref.read(androidAssistantServiceProvider);
    if (!service.isSupportedPlatform) return;

    // Mind: voice mode removed; the assistant gesture opens the quick-ask
    // panel natively, so there is nothing to show from Dart.
    _subscription = service.invocations.listen((_) {});
    WidgetsBinding.instance.addPostFrameCallback((_) {
      unawaited(service.initialize());
    });
  }

  @override
  void dispose() {
    unawaited(_subscription?.cancel());
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
