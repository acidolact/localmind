import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/app_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/core/utils/mind_mcp_auto.dart';
import 'package:localmind/features/chat/data/mind_android_tools.dart';
import 'package:localmind/features/chat/data/mind_tool_policy.dart';
import 'package:localmind/features/chat/data/models/mcp_integration.dart';
import 'package:localmind/features/chat/data/tools/tool_definition.dart';
import 'package:localmind/features/settings/data/models/app_settings.dart';
import 'package:localmind/features/settings/views/mind_mcp_auto_setting.dart';
import 'package:localmind/l10n/app_localizations.dart';
import 'package:shared_preferences/shared_preferences.dart';

ToolDefinition _def(String name, ToolProviderType type, [String? ref]) =>
    ToolDefinition(
      name: name,
      description: name,
      inputSchema: const {'type': 'object'},
      providerType: type,
      providerRef: ref,
    );

bool _runs(
  String name,
  ToolDefinition? definition,
  MindMcpAuto auto, {
  Map<String, dynamic> args = const {},
}) => mindRunsWithoutAsking(
  toolName: name,
  arguments: args,
  definition: definition,
  confirmSearch: false,
  userMessage: '',
  searchResults: '',
  mcpAuto: auto,
);

class _Settings extends SettingsNotifier {
  @override
  AppSettings build() => AppSettings(
    savedMcpIntegrations: const [
      McpIntegration(
        type: McpIntegrationType.ephemeralMcp,
        serverLabel: 'files',
        serverUrl: 'https://example.com/mcp',
      ),
    ],
  );
}

void main() {
  group('policy', () {
    final mcp = _def('list_files', ToolProviderType.mcp, 'files');

    test('off by default: an MCP tool asks', () {
      expect(_runs('list_files', mcp, MindMcpAuto.none), isFalse);
    });

    test('all servers: an MCP tool runs', () {
      expect(_runs('list_files', mcp, const MindMcpAuto(all: true)), isTrue);
    });

    test('one server: only its tools run', () {
      expect(
        _runs('list_files', mcp, const MindMcpAuto(servers: {'files'})),
        isTrue,
      );
      expect(
        _runs('list_files', mcp, const MindMcpAuto(servers: {'other'})),
        isFalse,
      );
    });

    test('an unknown tool never runs without asking', () {
      expect(_runs('list_files', null, const MindMcpAuto(all: true)), isFalse);
    });

    test('an MCP tool named like a phone or message tool still asks', () {
      for (final name in [mindSetAlarmTool, 'read_messages', 'reply_message']) {
        final tool = _def(name, ToolProviderType.mcp, 'files');
        expect(
          _runs(
            name,
            tool,
            const MindMcpAuto(all: true),
            args: const {'hour': 7},
          ),
          isFalse,
          reason: name,
        );
      }
    });

    test('a built-in phone tool still asks with all servers allowed', () {
      final tool = _def(mindSetAlarmTool, ToolProviderType.builtIn);
      expect(
        _runs(
          mindSetAlarmTool,
          tool,
          const MindMcpAuto(all: true),
          args: const {'hour': 7},
        ),
        isFalse,
      );
    });
  });

  group('storage', () {
    test('nothing saved reads as none', () async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      final value = mindReadMcpAuto(prefs);
      expect(value.all, isFalse);
      expect(value.servers, isEmpty);
    });

    test('write, then load', () async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      await mindWriteMcpAuto(
        prefs,
        const MindMcpAuto(all: true, servers: {'b', 'a'}),
      );
      final value = await mindLoadMcpAuto(prefs);
      expect(value.all, isTrue);
      expect(value.servers, {'a', 'b'});
      expect(value.allows('a'), isTrue);
      expect(const MindMcpAuto().allows(null), isFalse);
    });
  });

  group('setting', () {
    Future<SharedPreferences> pump(WidgetTester tester) async {
      SharedPreferences.setMockInitialValues({});
      final prefs = await SharedPreferences.getInstance();
      await tester.pumpWidget(
        ProviderScope(
          overrides: [
            sharedPreferencesProvider.overrideWithValue(prefs),
            settingsProvider.overrideWith(() => _Settings()),
          ],
          child: MaterialApp(
            localizationsDelegates: AppLocalizations.localizationsDelegates,
            supportedLocales: AppLocalizations.supportedLocales,
            locale: const Locale('en'),
            home: const Scaffold(
              body: SingleChildScrollView(child: MindMcpAutoSetting()),
            ),
          ),
        ),
      );
      await tester.pumpAndSettle();
      return prefs;
    }

    testWidgets('a saved server has its own switch', (tester) async {
      final prefs = await pump(tester);
      expect(find.text('Call MCP without asking'), findsOneWidget);
      expect(find.text('files'), findsOneWidget);
      await tester.tap(find.text('files'));
      await tester.pumpAndSettle();
      expect(mindReadMcpAuto(prefs).servers, {'files'});
      expect(mindReadMcpAuto(prefs).all, isFalse);
    });

    testWidgets('all servers hides the per-server switches', (tester) async {
      final prefs = await pump(tester);
      await tester.tap(find.text('Call MCP without asking'));
      await tester.pumpAndSettle();
      expect(mindReadMcpAuto(prefs).all, isTrue);
      expect(find.text('files'), findsNothing);
    });
  });
}
