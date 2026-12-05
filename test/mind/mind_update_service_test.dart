import 'dart:convert';
import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/service_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/mind/update/mind_update_notifier.dart';
import 'package:localmind/mind/update/mind_update_release.dart';
import 'package:localmind/mind/update/mind_update_service.dart';
import 'package:shared_preferences/shared_preferences.dart';

class _Adapter implements HttpClientAdapter {
  _Adapter(this.handler);

  final ResponseBody Function(RequestOptions options) handler;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    return handler(options);
  }

  @override
  void close({bool force = false}) {}
}

Map<String, Object?> _release(int build) => {
  'tag_name': 'build-$build',
  'name': 'Mind 1.12.0 ($build)',
  'body': 'notes',
  'draft': false,
  'assets': [
    {
      'name': 'Mind-$build.apk',
      'state': 'uploaded',
      'size': 1000,
      'browser_download_url':
          '${mindUpdateDownloadPrefix}build-$build/Mind-$build.apk',
    },
  ],
};

String _list(List<int> builds) => jsonEncode([for (final b in builds) _release(b)]);

_Adapter _ok(List<int> builds) =>
    _Adapter((options) => ResponseBody.fromString(_list(builds), 200));

_Adapter _status(int code) =>
    _Adapter((options) => ResponseBody.fromString('{}', code));

_Adapter _offline() => _Adapter((options) {
  throw DioException(
    requestOptions: options,
    type: DioExceptionType.connectionError,
  );
});

Future<MindUpdateService> _service(
  _Adapter adapter, {
  Map<String, Object> prefsValues = const {},
  DateTime Function()? now,
}) async {
  SharedPreferences.setMockInitialValues(prefsValues);
  final prefs = await SharedPreferences.getInstance();
  final dio = Dio()..httpClientAdapter = adapter;
  return MindUpdateService(dio: dio, prefs: prefs, now: now);
}

Future<ProviderContainer> _container(
  _Adapter adapter, {
  Map<String, Object> prefsValues = const {},
  bool supported = true,
  String installed = '1100',
}) async {
  SharedPreferences.setMockInitialValues(prefsValues);
  final prefs = await SharedPreferences.getInstance();
  final dio = Dio()..httpClientAdapter = adapter;
  final container = ProviderContainer(
    overrides: [
      sharedPreferencesProvider.overrideWithValue(prefs),
      dioProvider.overrideWithValue(dio),
      mindUpdateSupportedProvider.overrideWithValue(supported),
      mindUpdateInstalledBuildProvider.overrideWith((ref) => installed),
    ],
  );
  addTearDown(container.dispose);
  return container;
}

void main() {
  group('MindUpdateService', () {
    test('returns the newest release and sends the GitHub headers', () async {
      final adapter = _ok([1101, 1105, 1103]);
      final service = await _service(adapter);
      final release = await service.check('1100');
      expect(release?.build, 1105);
      expect(adapter.requests.length, 1);
      final request = adapter.requests.single;
      expect(request.uri.toString(), mindUpdateApiUrl);
      expect(request.headers['Accept'], 'application/vnd.github+json');
      expect(request.headers['X-GitHub-Api-Version'], '2022-11-28');
      expect(request.headers['User-Agent'], 'Mind-Android');
    });

    test('returns null when nothing is newer', () async {
      final service = await _service(_ok([1100, 1099]));
      expect(await service.check('1100'), isNull);
    });

    test('returns null for a non-numeric installed build', () async {
      final service = await _service(_ok([1105]));
      expect(await service.check('abc'), isNull);
    });

    test('403 and 429 are rateLimited, the attempt is still stored', () async {
      for (final code in [403, 429]) {
        final service = await _service(_status(code));
        await expectLater(
          service.check('1100'),
          throwsA(
            isA<MindUpdateException>().having(
              (e) => e.error,
              'error',
              MindUpdateError.rateLimited,
            ),
          ),
        );
        expect(service.isDue(), isFalse);
      }
    });

    test('other status is http with the code', () async {
      final service = await _service(_status(500));
      await expectLater(
        service.check('1100'),
        throwsA(
          isA<MindUpdateException>()
              .having((e) => e.error, 'error', MindUpdateError.http)
              .having((e) => e.statusCode, 'statusCode', 500),
        ),
      );
    });

    test('connection failure is network', () async {
      final service = await _service(_offline());
      await expectLater(
        service.check('1100'),
        throwsA(
          isA<MindUpdateException>().having(
            (e) => e.error,
            'error',
            MindUpdateError.network,
          ),
        ),
      );
    });

    test('empty body is badResponse', () async {
      final service = await _service(
        _Adapter((options) => ResponseBody.fromString('', 200)),
      );
      await expectLater(
        service.check('1100'),
        throwsA(
          isA<MindUpdateException>().having(
            (e) => e.error,
            'error',
            MindUpdateError.badResponse,
          ),
        ),
      );
    });

    test('isDue: never checked, just checked, 25 hours later', () async {
      var now = DateTime.utc(2026, 12, 5, 12);
      final service = await _service(_ok([1100]), now: () => now);
      expect(service.isDue(), isTrue);
      await service.check('1100');
      expect(service.isDue(), isFalse);
      now = now.add(const Duration(hours: 25));
      expect(service.isDue(), isTrue);
    });
  });

  group('MindUpdateNotifier', () {
    test('checkNow finds a newer release', () async {
      final container = await _container(_ok([1105]));
      await container.read(mindUpdateProvider.notifier).checkNow();
      final state = container.read(mindUpdateProvider);
      expect(state.status, MindUpdateStatus.available);
      expect(state.release?.build, 1105);
    });

    test('checkNow without a newer release is upToDate', () async {
      final container = await _container(_ok([1100]));
      await container.read(mindUpdateProvider.notifier).checkNow();
      expect(
        container.read(mindUpdateProvider).status,
        MindUpdateStatus.upToDate,
      );
    });

    test('checkNow reports an error', () async {
      final container = await _container(_status(403));
      await container.read(mindUpdateProvider.notifier).checkNow();
      final state = container.read(mindUpdateProvider);
      expect(state.status, MindUpdateStatus.error);
      expect(state.error, MindUpdateError.rateLimited);
    });

    test('checkNow ignores the 24-hour term', () async {
      final adapter = _ok([1105]);
      final container = await _container(
        adapter,
        prefsValues: {
          mindUpdateLastCheckKey: DateTime.now().millisecondsSinceEpoch,
        },
      );
      await container.read(mindUpdateProvider.notifier).checkNow();
      expect(adapter.requests.length, 1);
    });

    test('checkOnStart does nothing when not due', () async {
      final adapter = _ok([1105]);
      final container = await _container(
        adapter,
        prefsValues: {
          mindUpdateLastCheckKey: DateTime.now().millisecondsSinceEpoch,
        },
      );
      await container.read(mindUpdateProvider.notifier).checkOnStart();
      expect(adapter.requests, isEmpty);
      expect(container.read(mindUpdateProvider).status, MindUpdateStatus.idle);
    });

    test('checkOnStart offers a release when due', () async {
      final container = await _container(_ok([1105]));
      await container.read(mindUpdateProvider.notifier).checkOnStart();
      expect(
        container.read(mindUpdateProvider).status,
        MindUpdateStatus.available,
      );
    });

    test('checkOnStart is silent on error and on up to date', () async {
      final failed = await _container(_offline());
      await failed.read(mindUpdateProvider.notifier).checkOnStart();
      expect(failed.read(mindUpdateProvider).status, MindUpdateStatus.idle);
      final same = await _container(_ok([1100]));
      await same.read(mindUpdateProvider.notifier).checkOnStart();
      expect(same.read(mindUpdateProvider).status, MindUpdateStatus.idle);
    });

    test('unsupported platform: no request, state idle', () async {
      final adapter = _ok([1105]);
      final container = await _container(adapter, supported: false);
      await container.read(mindUpdateProvider.notifier).checkNow();
      await container.read(mindUpdateProvider.notifier).checkOnStart();
      expect(adapter.requests, isEmpty);
      expect(container.read(mindUpdateProvider).status, MindUpdateStatus.idle);
    });

    test('dismiss returns to idle', () async {
      final container = await _container(_ok([1105]));
      final notifier = container.read(mindUpdateProvider.notifier);
      await notifier.checkNow();
      notifier.dismiss();
      expect(container.read(mindUpdateProvider).status, MindUpdateStatus.idle);
      expect(container.read(mindUpdateProvider).release, isNull);
    });
  });
}
