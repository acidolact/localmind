import 'dart:async';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart'
    show ProviderContainer;

import '../core/providers/app_providers.dart' show settingsProvider;
import '../features/chat/data/tools/web/web_search_client.dart'
    show MindCustomSearchConfig, WebSearchProviderKind;
import '../features/chat/providers/tooling_providers.dart'
    show webSearchKeyStoreProvider;
import '../features/servers/data/models/server.dart' show Server;
import '../features/servers/providers/server_providers.dart'
    show activeServerProvider;
import 'mind_server_ping.dart' show MindPingResult, mindPingServer;

/// Status of one server check. Same three values as Kotlin `MindCheckStatus`.
enum MindServerCheckStatus { ok, warn, fail }

/// One server check result, shaped like Kotlin `MindCheckResult`.
/// [reason] is short, fixed text: never an address, a key or a server answer.
class MindServerCheck {
  const MindServerCheck(this.id, this.status, [this.reason = '']);

  /// `lm_studio`, `web_search` or `mcp_search`.
  final String id;
  final MindServerCheckStatus status;
  final String reason;

  /// The shape sent over the channel: `id`, `status` (`ok`, `warn`, `fail`)
  /// and `reason`.
  Map<String, String> toMap() => {
    'id': id,
    'status': status.name,
    'reason': reason,
  };
}

/// How long the reach check of an address waits.
const Duration mindServerCheckTimeout = Duration(seconds: 2);

/// Whether anything answers at [url]: one GET without body, query or headers.
/// Any HTTP status counts as reachable. Nothing is written to logs.
Future<bool> mindReachUrl(
  String url, {
  Duration timeout = mindServerCheckTimeout,
  Dio? dio,
}) async {
  final client =
      dio ??
      Dio(
        BaseOptions(
          connectTimeout: timeout,
          sendTimeout: timeout,
          receiveTimeout: timeout,
        ),
      );
  final cancel = CancelToken();
  try {
    await client
        .get<Object?>(
          url,
          cancelToken: cancel,
          options: Options(
            followRedirects: false,
            validateStatus: (_) => true,
            sendTimeout: timeout,
            receiveTimeout: timeout,
          ),
        )
        .timeout(timeout);
    return true;
  } catch (_) {
    cancel.cancel();
    return false;
  } finally {
    if (dio == null) client.close(force: true);
  }
}

/// Runs [body]; any exception becomes a failure of check [id].
Future<MindServerCheck> _guard(
  String id,
  Future<MindServerCheck> Function() body,
) async {
  try {
    return await body();
  } catch (_) {
    return MindServerCheck(id, MindServerCheckStatus.fail, 'check failed');
  }
}

/// Checks the servers: LM Studio (the ping of T63a), the chosen web search and
/// the own MCP search. No user data is sent: the only traffic is the model
/// list request of the ping and one plain GET to an address the person set.
///
/// Result ids: `lm_studio`; `web_search` for Exa, Brave, Tavily and SearXNG;
/// `mcp_search` instead of `web_search` when the own MCP search is chosen.
/// For Exa, Brave and Tavily only the presence of the key is checked, nothing
/// is sent to the provider.
///
/// [readKey], [ping] and [reach] are replaced in tests.
Future<List<MindServerCheck>> mindServerChecks({
  required Server? server,
  required bool searchEnabled,
  required WebSearchProviderKind kind,
  required String searxngUrl,
  required Future<String?> Function(WebSearchProviderKind kind) readKey,
  Future<MindPingResult> Function(Server server) ping = mindPingServer,
  Future<bool> Function(String url) reach = mindReachUrl,
}) async {
  final results = <MindServerCheck>[];

  results.add(
    await _guard('lm_studio', () async {
      if (server == null) {
        return const MindServerCheck(
          'lm_studio',
          MindServerCheckStatus.warn,
          'no server selected',
        );
      }
      switch (await ping(server)) {
        case MindPingResult.ok:
          return const MindServerCheck(
            'lm_studio',
            MindServerCheckStatus.ok,
          );
        case MindPingResult.unreachable:
          return const MindServerCheck(
            'lm_studio',
            MindServerCheckStatus.fail,
            'server not reachable',
          );
        case MindPingResult.skipped:
          return const MindServerCheck(
            'lm_studio',
            MindServerCheckStatus.ok,
            'not LM Studio, not checked',
          );
      }
    }),
  );

  final id = kind == WebSearchProviderKind.custom ? 'mcp_search' : 'web_search';
  results.add(
    await _guard(id, () async {
      if (!searchEnabled) {
        return MindServerCheck(
          id,
          MindServerCheckStatus.warn,
          'web search is off',
        );
      }
      if (kind == WebSearchProviderKind.searxng) {
        final uri = Uri.tryParse(searxngUrl.trim());
        if (uri == null ||
            !(uri.scheme == 'http' || uri.scheme == 'https') ||
            uri.host.isEmpty) {
          return MindServerCheck(
            id,
            MindServerCheckStatus.warn,
            'search address not set',
          );
        }
        return await reach(uri.toString())
            ? MindServerCheck(id, MindServerCheckStatus.ok)
            : MindServerCheck(
                id,
                MindServerCheckStatus.fail,
                'search server not reachable',
              );
      }
      final key = (await readKey(kind))?.trim();
      if (key == null || key.isEmpty) {
        return MindServerCheck(
          id,
          MindServerCheckStatus.warn,
          kind == WebSearchProviderKind.custom
              ? 'MCP settings not set'
              : 'no search key',
        );
      }
      if (kind != WebSearchProviderKind.custom) {
        return MindServerCheck(id, MindServerCheckStatus.ok, 'key is set');
      }
      final MindCustomSearchConfig config;
      try {
        config = MindCustomSearchConfig.parse(key);
      } catch (_) {
        return MindServerCheck(
          id,
          MindServerCheckStatus.fail,
          'MCP settings are not valid',
        );
      }
      return await reach(config.url)
          ? MindServerCheck(id, MindServerCheckStatus.ok)
          : MindServerCheck(
              id,
              MindServerCheckStatus.fail,
              'MCP server not reachable',
            );
    }),
  );

  return results;
}

/// The checks for the running app, as the maps sent over the channel.
/// Reads the active server, the web search settings and the key store.
Future<List<Map<String, String>>> mindServerChecksFor(
  ProviderContainer container,
) async {
  final settings = container.read(settingsProvider);
  final keyStore = container.read(webSearchKeyStoreProvider);
  final checks = await mindServerChecks(
    server: container.read(activeServerProvider),
    searchEnabled: settings.webSearchEnabled,
    kind: WebSearchProviderKind.parse(settings.webSearchProvider),
    searxngUrl: settings.webSearchSearxngUrl,
    readKey: keyStore.read,
  );
  return [for (final check in checks) check.toMap()];
}
