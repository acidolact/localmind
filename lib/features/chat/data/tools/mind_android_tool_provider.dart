import 'dart:io' show Platform;

import 'package:flutter/services.dart'
    show MethodChannel, MissingPluginException, PlatformException;

import '../../../../core/utils/mind_map_app.dart';
import '../mind_android_tools.dart';
// Mind: nearby_places (T34g2).
import '../mind_place_tools.dart';
import 'tool_definition.dart';
import 'tool_registry.dart';

/// The phone tools (alarm, timer, map). Offered on Android only. The action is
/// done by Kotlin over the channel [channelName] (`dev/ustno/mind/tools`).
class MindAndroidToolProvider implements ToolProvider {
  MindAndroidToolProvider({
    MethodChannel? channel,
    bool? available,
    Future<String> Function()? mapApp,
  }) : _channel = channel ?? const MethodChannel(channelName),
       _available = available ?? Platform.isAndroid,
       _mapApp = mapApp ?? mindReadMapApp;

  static const channelName = 'dev.ustno.mind/android_tools';

  final MethodChannel _channel;
  final bool _available;
  final Future<String> Function() _mapApp;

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
      // Only the map tool gets the app chosen in the settings; the model
      // cannot set it.
      final callArgs = <String, Object?>{
        ...parsed.args,
        // Mind: nearby_places (T34g2) opens the same map app.
        if (name == mindOpenMapTool || name == mindNearbyPlacesTool)
          'app': await _mapApp(),
      };
      final reply = await _channel.invokeMethod<Object?>('run', {
        'tool': name,
        'args': callArgs,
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
