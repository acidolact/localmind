import 'dart:io' show Platform;

import 'package:flutter/services.dart'
    show MethodChannel, MissingPluginException, PlatformException;

import '../mind_android_tools.dart';
import 'tool_definition.dart';
import 'tool_registry.dart';

/// The phone tools (alarm, timer, map). Offered on Android only. The action is
/// done by Kotlin over the channel [channelName] (`dev/ustno/mind/tools`).
class MindAndroidToolProvider implements ToolProvider {
  MindAndroidToolProvider({MethodChannel? channel, bool? available})
    : _channel = channel ?? const MethodChannel(channelName),
      _available = available ?? Platform.isAndroid;

  static const channelName = 'dev.ustno.mind/android_tools';

  final MethodChannel _channel;
  final bool _available;

  @override
  Future<List<ToolDefinition>> listTools() async =>
      _available ? mindAndroidToolDefinitions : const [];

  @override
  Future<ToolExecutionResult> execute(
    String name,
    Map<String, dynamic> args,
  ) async {
    if (!mindIsAndroidToolName(name)) {
      return const ToolExecutionResult.failure('Unknown phone tool.');
    }
    final parsed = mindParseAndroidArgs(name, args);
    final error = parsed.error;
    if (error != null) return ToolExecutionResult.failure(error);
    try {
      final reply = await _channel.invokeMethod<Object?>('run', {
        'tool': name,
        'args': parsed.args,
      });
      if (reply is! Map) {
        return const ToolExecutionResult.failure('The phone gave no answer.');
      }
      final text = reply['text'];
      final message = text is String ? text.trim() : '';
      if (reply['ok'] == true) {
        return ToolExecutionResult.success(message.isEmpty ? 'Done.' : message);
      }
      return ToolExecutionResult.failure(
        message.isEmpty ? 'The action failed.' : message,
      );
    } on MissingPluginException {
      return const ToolExecutionResult.failure(
        'This phone cannot run phone tools.',
      );
    } on PlatformException {
      return const ToolExecutionResult.failure('The action failed.');
    }
  }
}
