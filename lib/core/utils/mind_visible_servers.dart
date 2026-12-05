import '../../features/servers/data/models/server.dart';

/// Mind: the server list without the "On-Device" server while local models
/// are off (T40a2). A server whose id is in [keepIds] (the active one and the
/// default one) always stays, so nothing the user relies on disappears.
/// Nothing is deleted; this only filters what the lists show.
List<Server> mindVisibleServers(
  List<Server> all,
  bool localModelsEnabled, {
  Iterable<String?> keepIds = const <String?>[],
}) {
  if (localModelsEnabled) return all;
  final keep = keepIds.whereType<String>().toSet();
  return all
      .where((server) => !server.isOnDevice || keep.contains(server.id))
      .toList();
}
