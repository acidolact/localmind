import 'dart:async';

import 'package:flutter/services.dart'
    show MethodCall, MethodChannel, MissingPluginException;
import 'package:flutter_riverpod/flutter_riverpod.dart'
    show ProviderContainer;

import '../features/chat/providers/model_selection_providers.dart'
    show selectedModelProvider;
import '../features/servers/providers/server_providers.dart'
    show activeServerProvider;
// Mind: server checks of the self-check (T62d).
import 'mind_server_checks.dart' show mindServerChecksFor;
import 'quick_ask_controller.dart' show QuickAskController;

/// Channel between the Flutter engine and the Kotlin quick-ask panel.
/// Probe: `ping` (Kotlin to Dart) and `ready` (Dart to Kotlin). Quick ask:
/// `ask`, `stop`, `approve`, `openInChat`, `speak`, `stopSpeaking`,
/// `panelClosed` (Kotlin to Dart) and
/// `state` (Dart to Kotlin); the work is done by [QuickAskController].
/// Channel calls must run on the platform main thread; Dart handlers
/// already do.
class MindBridge {
  MindBridge._();

  static const channelName = 'dev.ustno.mind/quick_ask';
  static const MethodChannel _channel = MethodChannel(channelName);

  static ProviderContainer? _container;
  static QuickAskController? _quickAsk;

  /// Installs the `ping` handler and tells Kotlin that Dart is ready.
  /// Safe to call again: the handler is replaced and `ready` is re-sent.
  static void attach(ProviderContainer container) {
    _container = container;
    _quickAsk?.dispose();
    _quickAsk = QuickAskController(container, _sendState);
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

  static void _sendState(Map<String, Object?> state) {
    unawaited(_invokeState(state));
  }

  static Future<void> _invokeState(Map<String, Object?> state) async {
    try {
      await _channel.invokeMethod<void>('state', state);
    } catch (_) {
      // Kotlin may be gone; the next question starts a new exchange.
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
      case 'ask':
        final controller = _quickAsk;
        final askArgs = call.arguments;
        if (controller == null || askArgs is! Map) {
          return <String, Object?>{'accepted': false};
        }
        unawaited(controller.ask(askArgs));
        return <String, Object?>{'accepted': true};
      case 'searchInfo':
        return await _quickAsk?.searchInfo() ??
            <String, Object?>{'ready': false, 'byTools': false};
      // Mind: server checks for the self-check (T62d); an empty list when
      // Dart is not attached.
      case 'serverChecks':
        final checksContainer = _container;
        if (checksContainer == null) return <Object?>[];
        return await mindServerChecksFor(checksContainer);
      case 'stop':
        await _quickAsk?.stop();
        return null;
      case 'approve':
        final approveArgs = call.arguments;
        // Mind: `text` is the reply the person wrote; a non-string counts as
        // an empty text, so the request is refused.
        final editedRaw = approveArgs is Map ? approveArgs['text'] : null;
        _quickAsk?.approve(
          approveArgs is Map && approveArgs['ok'] == true,
          text: editedRaw == null
              ? null
              : (editedRaw is String ? editedRaw : ''),
        );
        return null;
      case 'openInChat':
        return await _quickAsk?.openInChat() ?? false;
      case 'speak':
        unawaited(_quickAsk?.speak());
        return null;
      case 'stopSpeaking':
        _quickAsk?.stopSpeaking();
        return null;
      case 'panelClosed':
        _quickAsk?.panelClosed();
        return null;
      default:
        throw MissingPluginException('Unknown method ${call.method}');
    }
  }
}
