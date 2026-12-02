import 'dart:async';

import 'package:flutter/services.dart'
    show MethodCall, MethodChannel, MissingPluginException;
import 'package:flutter_riverpod/flutter_riverpod.dart'
    show ProviderContainer;

import '../features/chat/providers/model_selection_providers.dart'
    show selectedModelProvider;
import '../features/servers/providers/server_providers.dart'
    show activeServerProvider;

/// Channel between the Flutter engine and the Kotlin quick-ask panel.
/// Only the probe part lives here: `ping` (Kotlin to Dart) and `ready`
/// (Dart to Kotlin). Channel calls must run on the platform main thread;
/// Dart handlers already do.
class MindBridge {
  MindBridge._();

  static const channelName = 'dev.ustno.mind/quick_ask';
  static const MethodChannel _channel = MethodChannel(channelName);

  static ProviderContainer? _container;

  /// Installs the `ping` handler and tells Kotlin that Dart is ready.
  /// Safe to call again: the handler is replaced and `ready` is re-sent.
  static void attach(ProviderContainer container) {
    _container = container;
    _channel.setMethodCallHandler(_onCall);
    unawaited(_sendReady());
  }

  static Future<void> _sendReady() async {
    try {
      await _channel.invokeMethod<void>('ready');
    } catch (_) {
      // Kotlin may not listen yet (or at all); its `ping` finds out later.
    }
  }

  static Future<Object?> _onCall(MethodCall call) async {
    switch (call.method) {
      case 'ping':
        final container = _container;
        return <String, Object?>{
          'ready': true,
          'hasServer':
              container != null && container.read(activeServerProvider) != null,
          'hasModel':
              container != null && container.read(selectedModelProvider) != null,
        };
      default:
        throw MissingPluginException('Unknown method ${call.method}');
    }
  }
}
