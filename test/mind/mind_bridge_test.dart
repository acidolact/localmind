import 'package:flutter/services.dart'
    show MethodCall, MethodChannel, StandardMethodCodec;
import 'package:flutter_riverpod/flutter_riverpod.dart'
    show ProviderContainer;
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/features/chat/providers/model_selection_providers.dart';
import 'package:localmind/features/models/data/models/model_info.dart';
import 'package:localmind/features/servers/data/models/server.dart';
import 'package:localmind/features/servers/providers/server_providers.dart';
import 'package:localmind/mind/mind_bridge.dart';

class _StubServer extends ActiveServerNotifier {
  _StubServer(this.server);
  final Server? server;
  @override
  Server? build() => server;
}

class _StubModel extends SelectedModelNotifier {
  _StubModel(this.model);
  final ModelInfo? model;
  @override
  ModelInfo? build() => model;
}

Server _server() {
  final now = DateTime(2026, 1, 1);
  return Server(
    id: 's1',
    name: 'S',
    type: ServerType.lmStudio,
    host: 'localhost',
    port: 1234,
    createdAt: now,
    lastConnectedAt: now,
  );
}

ModelInfo _model() => ModelInfo(
  id: 'm1',
  name: 'M',
  serverType: ServerType.lmStudio,
  serverId: 's1',
);

Future<Object?> _ping(TestWidgetsFlutterBinding binding) async {
  const codec = StandardMethodCodec();
  Object? result;
  await binding.defaultBinaryMessenger.handlePlatformMessage(
    MindBridge.channelName,
    codec.encodeMethodCall(const MethodCall('ping')),
    (data) => result = codec.decodeEnvelope(data!),
  );
  return result;
}

void main() {
  final binding = TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel(MindBridge.channelName);
  late List<String> sent;

  setUp(() {
    sent = [];
    binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      sent.add(call.method);
      return null;
    });
  });

  tearDown(() {
    binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, null);
  });

  ProviderContainer make(Server? server, ModelInfo? model) {
    final container = ProviderContainer(
      overrides: [
        activeServerProvider.overrideWith(() => _StubServer(server)),
        selectedModelProvider.overrideWith(() => _StubModel(model)),
      ],
    );
    addTearDown(container.dispose);
    return container;
  }

  test('attach sends ready and ping answers with server and model flags',
      () async {
    MindBridge.attach(make(_server(), _model()));
    await Future<void>.delayed(Duration.zero);
    expect(sent, ['ready']);
    expect(await _ping(binding), {
      'ready': true,
      'hasServer': true,
      'hasModel': true,
    });
  });

  test('searchInfo answers with both flags', () async {
    MindBridge.attach(make(null, null));
    const codec = StandardMethodCodec();
    Object? result;
    await binding.defaultBinaryMessenger.handlePlatformMessage(
      MindBridge.channelName,
      codec.encodeMethodCall(const MethodCall('searchInfo')),
      (data) => result = codec.decodeEnvelope(data!),
    );
    expect(result, isA<Map<Object?, Object?>>());
    expect((result! as Map).keys, containsAll(['ready', 'byTools']));
  });

  test('ping reports missing server and model', () async {
    MindBridge.attach(make(null, null));
    expect(await _ping(binding), {
      'ready': true,
      'hasServer': false,
      'hasModel': false,
    });
  });

  test('second attach is safe and uses the latest container', () async {
    MindBridge.attach(make(null, null));
    MindBridge.attach(make(_server(), null));
    await Future<void>.delayed(Duration.zero);
    expect(sent, ['ready', 'ready']);
    expect(await _ping(binding), {
      'ready': true,
      'hasServer': true,
      'hasModel': false,
    });
  });
}
