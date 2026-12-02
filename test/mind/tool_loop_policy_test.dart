import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/chat_service.dart'
    show ToolCallData;
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/chat/data/tools/tool_event.dart';

ToolCallData _call(
  String tool,
  Map<String, dynamic> arguments, {
  String? output,
}) => ToolCallData(tool: tool, arguments: arguments, output: output);

ToolEvent _event(ToolEventStatus status) => ToolEvent(
  eventId: status.name,
  timestamp: DateTime.utc(2026),
  status: status,
  toolName: 'web.search',
  providerType: ToolProviderType.builtIn,
);

void main() {
  group('mindOffersTools', () {
    test('offers tools in the first four rounds only', () {
      expect(mindMaxToolRounds, 4);
      for (final round in [0, 1, 2, 3]) {
        expect(mindOffersTools(round), isTrue, reason: 'round $round');
      }
      expect(mindOffersTools(4), isFalse);
      expect(mindOffersTools(9), isFalse);
    });
  });

  group('mindUniqueToolCalls', () {
    test('keeps two calls of one tool with different arguments', () {
      final a = _call('web.search', {'query': 'a'});
      final b = _call('web.search', {'query': 'b'});

      expect(mindUniqueToolCalls([a, b]), [a, b]);
    });

    test('runs a repeated pair of name and arguments once', () {
      final first = _call('web.search', {'query': 'a'});
      final again = _call('web.search', {'query': 'a'});
      final other = _call('web.fetch', {'query': 'a'});

      expect(mindUniqueToolCalls([first, again, other]), [first, other]);
    });

    test('collapses calls with a result by name, the last one wins', () {
      final started = _call('browse', {'q': '1'});
      final early = _call('browse', {'q': '1'}, output: 'one');
      final late = _call('browse', {'q': '1'}, output: 'two');

      expect(mindUniqueToolCalls([started, early, late]), [late]);
    });

    test('keeps calls with a result before the calls the app runs', () {
      final own = _call('web.search', {'query': 'a'});
      final reported = _call('browse', {}, output: 'done');

      expect(mindUniqueToolCalls([own, reported]), [reported, own]);
    });

    test('nothing in, nothing out', () {
      expect(mindUniqueToolCalls(const []), isEmpty);
    });
  });

  group('mindIsToolAnswer', () {
    test('completed, failed and rejected calls are answered', () {
      expect(mindIsToolAnswer(_event(ToolEventStatus.completed)), isTrue);
      expect(mindIsToolAnswer(_event(ToolEventStatus.failed)), isTrue);
      expect(mindIsToolAnswer(_event(ToolEventStatus.rejected)), isTrue);
    });

    test('calls still on their way are not', () {
      expect(mindIsToolAnswer(_event(ToolEventStatus.requested)), isFalse);
      expect(mindIsToolAnswer(_event(ToolEventStatus.approved)), isFalse);
      expect(mindIsToolAnswer(_event(ToolEventStatus.running)), isFalse);
    });
  });
}
