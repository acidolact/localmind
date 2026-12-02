import 'package:flutter/services.dart'
    show MethodCall, MethodChannel, StandardMethodCodec;
import 'package:flutter_riverpod/flutter_riverpod.dart'
    show ProviderContainer;
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/mind/mind_bridge.dart';

Future<Object?> _call(
  TestWidgetsFlutterBinding binding,
  String method, [
  Object? arguments,
]) async {
  const codec = StandardMethodCodec();
  Object? result;
  await binding.defaultBinaryMessenger.handlePlatformMessage(
    MindBridge.channelName,
    codec.encodeMethodCall(MethodCall(method, arguments)),
    (data) => result = codec.decodeEnvelope(data!),
  );
  return result;
}

void main() {
  final binding = TestWidgetsFlutterBinding.ensureInitialized();
  const channel = MethodChannel(MindBridge.channelName);
  late List<MethodCall> sent;

  setUp(() {
    sent = [];
    binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, (
      call,
    ) async {
      sent.add(call);
      return null;
    });
    final container = ProviderContainer();
    addTearDown(container.dispose);
    MindBridge.attach(container);
  });

  tearDown(() {
    binding.defaultBinaryMessenger.setMockMethodCallHandler(channel, null);
  });

  test('ask with an empty question is accepted and answered with an error',
      () async {
    final result = await _call(binding, 'ask', <String, Object?>{
      'requestId': 'r1',
      'text': '   ',
      'files': <Object?>[],
    });
    await _tick();

    expect(result, {'accepted': true});
    final state = sent.where((c) => c.method == 'state').single.arguments
        as Map<Object?, Object?>;
    expect(state['requestId'], 'r1');
    expect(state['phase'], 'error');
    expect((state['error'] as Map)['code'], 'empty');
  });

  test('ask without a map is not accepted', () async {
    expect(await _call(binding, 'ask', 'text'), {'accepted': false});
    expect(sent.where((c) => c.method == 'state'), isEmpty);
  });

  test('stop before the question was sent reports stopped', () async {
    await _call(binding, 'ask', <String, Object?>{
      'requestId': 'r2',
      'text': '',
    });
    await _call(binding, 'stop');
    await _tick();

    final phases = sent
        .where((c) => c.method == 'state')
        .map((c) => (c.arguments as Map)['phase'])
        .toList();
    expect(phases, ['error', 'stopped']);
  });

  test('openInChat without a question is false', () async {
    expect(await _call(binding, 'openInChat'), false);
  });

  test('approve and panelClosed without a question do nothing', () async {
    expect(await _call(binding, 'approve', <String, Object?>{'ok': true}),
        isNull);
    expect(await _call(binding, 'panelClosed'), isNull);
    expect(sent.where((c) => c.method == 'state'), isEmpty);
  });
}

Future<void> _tick() async {
  for (var i = 0; i < 10; i++) {
    await Future<void>.delayed(Duration.zero);
  }
}
