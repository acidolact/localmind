import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/models/enums.dart';
import 'package:localmind/core/utils/mind_visible_servers.dart';
import 'package:localmind/features/servers/data/models/server.dart';

Server _server(String id, ServerType type) => Server(
  id: id,
  name: id,
  type: type,
  host: 'localhost',
  port: 1234,
  createdAt: DateTime(2026),
  lastConnectedAt: DateTime(2026),
);

void main() {
  final device = _server('on-device', ServerType.onDevice);
  final lm = _server('lm', ServerType.lmStudio);
  final all = [device, lm];

  test('on-device server is hidden when local models are off', () {
    expect(mindVisibleServers(all, false).map((s) => s.id), ['lm']);
  });

  test('everything is shown when local models are on', () {
    expect(mindVisibleServers(all, true).map((s) => s.id), [
      'on-device',
      'lm',
    ]);
  });

  test('the kept id stays visible', () {
    expect(
      mindVisibleServers(all, false, keepIds: ['on-device']).map((s) => s.id),
      ['on-device', 'lm'],
    );
  });

  test('null and unknown kept ids change nothing', () {
    expect(
      mindVisibleServers(all, false, keepIds: [null, 'x']).map((s) => s.id),
      ['lm'],
    );
  });

  test('a server with the on-device id counts as on-device', () {
    final odd = _server('on-device', ServerType.lmStudio);
    expect(mindVisibleServers([odd, lm], false).map((s) => s.id), ['lm']);
  });

  test('the input list is not changed', () {
    mindVisibleServers(all, false);
    expect(all.length, 2);
  });
}
