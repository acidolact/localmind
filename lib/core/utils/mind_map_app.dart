import 'package:shared_preferences/shared_preferences.dart';

/// Mind (T33): which map app the assistant opens. Stored by the settings row
/// and read by the phone tool provider, so both sit on this one file.
const mindMapAppKey = 'mindMapApp';
const mindMapAppAuto = 'auto';
const mindMapAppYandex = 'yandex';
const mindMapApp2gis = '2gis';
const mindMapAppOther = 'other';

/// Every value the setting can have, in the order the settings row shows them.
const mindMapApps = [
  mindMapAppAuto,
  mindMapAppYandex,
  mindMapApp2gis,
  mindMapAppOther,
];

/// [raw] when it is a known value, else `auto`.
String mindMapAppFrom(Object? raw) =>
    raw is String && mindMapApps.contains(raw) ? raw : mindMapAppAuto;

/// The saved choice. Without [prefs] it reloads the stored values first: the
/// panel may run in another engine than the settings screen. Any failure gives
/// `auto`.
Future<String> mindReadMapApp({SharedPreferences? prefs}) async {
  try {
    final store = prefs ?? await SharedPreferences.getInstance();
    if (prefs == null) await store.reload();
    return mindMapAppFrom(store.getString(mindMapAppKey));
  } catch (_) {
    return mindMapAppAuto;
  }
}

/// Saves [value]; an unknown value is saved as `auto`.
Future<void> mindWriteMapApp(SharedPreferences prefs, String value) =>
    prefs.setString(mindMapAppKey, mindMapAppFrom(value));
