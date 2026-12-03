import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';

ToolDefinition _tool(String name, ToolProviderType type) => ToolDefinition(
  name: name,
  description: '',
  inputSchema: const {'type': 'object'},
  providerType: type,
);

void main() {
  test('mindWithoutOwnWebTools drops only the built-in web tools', () {
    final all = [
      _tool('calc.add', ToolProviderType.builtIn),
      _tool('web.search', ToolProviderType.builtIn),
      _tool('web.fetch', ToolProviderType.builtIn),
      _tool('web.search', ToolProviderType.mcp),
      _tool('lookup', ToolProviderType.mcp),
    ];
    final left = mindWithoutOwnWebTools(all);
    expect([for (final t in left) '${t.providerType.name}:${t.name}'], [
      'builtIn:calc.add',
      'mcp:web.search',
      'mcp:lookup',
    ]);
  });

  test('the search hint is the sentence of the decision', () {
    expect(
      mindSearchHint,
      'Search the web before answering if the answer depends on current facts.',
    );
  });
}
