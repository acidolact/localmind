import 'dart:convert';

import 'tools/tool_definition.dart';
import 'tools/tool_event.dart';
import 'tools/web/web_search_client.dart';
import 'tools/web/web_search_service.dart';
import 'tools/web/web_tool_provider.dart';

/// The outcome of the search the app runs itself for a message: [context] for
/// the system prompt (null when nothing was searched) and [event], the
/// `web.search` call as chat and panel show it.
class MindForcedSearch {
  const MindForcedSearch({required this.context, required this.event});

  final String? context;
  final ToolEvent event;
}

/// Runs the search of one message. [makeQuery] writes the query. With
/// [confirm] the user is asked through [approve] first; a refusal means no
/// search. Never throws: a failure becomes a failed event and a note for the
/// model.
Future<MindForcedSearch> mindRunForcedSearch({
  required WebSearchService service,
  required String eventId,
  required String fallbackQuery,
  required bool confirm,
  required Future<String> Function() makeQuery,
  required Future<bool> Function(String query) approve,
}) async {
  ToolEvent event(
    ToolEventStatus status,
    String query, {
    String? result,
    String? error,
  }) => ToolEvent(
    eventId: eventId,
    timestamp: DateTime.now(),
    status: status,
    toolName: WebToolProvider.searchTool,
    providerType: ToolProviderType.builtIn,
    arguments: {'query': query},
    result: result,
    error: error,
  );

  var query = fallbackQuery;
  try {
    query = await makeQuery();
  } catch (_) {
    query = fallbackQuery;
  }
  if (query.trim().isEmpty) query = fallbackQuery;

  if (confirm) {
    var approved = false;
    try {
      approved = await approve(query);
    } catch (_) {
      approved = false;
    }
    if (!approved) {
      return MindForcedSearch(
        context: null,
        event: event(
          ToolEventStatus.rejected,
          query,
          error: 'Rejected by user',
        ),
      );
    }
  }

  List<WebSearchResult>? found;
  String context;
  try {
    context = await service.buildContext(
      query,
      onResults: (results) => found = results,
    );
  } catch (_) {
    context =
        'A web search was requested but failed. Tell the user the search '
        'did not work.';
  }
  final results = found;
  if (results == null) {
    return MindForcedSearch(
      context: context,
      event: event(
        ToolEventStatus.failed,
        query,
        error: 'The search did not work.',
      ),
    );
  }
  return MindForcedSearch(
    context: context,
    event: event(
      ToolEventStatus.completed,
      query,
      result: results.isEmpty
          ? 'No results found.'
          : const JsonEncoder.withIndent(
              '  ',
            ).convert([for (final r in results) r.toJson()]),
    ),
  );
}
