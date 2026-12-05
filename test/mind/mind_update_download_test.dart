import 'dart:async';
import 'dart:convert';
import 'dart:io';
import 'dart:typed_data';

import 'package:crypto/crypto.dart';
import 'package:dio/dio.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/core/providers/service_providers.dart';
import 'package:localmind/core/providers/storage_providers.dart';
import 'package:localmind/mind/update/mind_update_download.dart';
import 'package:localmind/mind/update/mind_update_notifier.dart';
import 'package:localmind/mind/update/mind_update_release.dart';
import 'package:localmind/mind/update/mind_update_service.dart';
import 'package:shared_preferences/shared_preferences.dart';

class _Adapter implements HttpClientAdapter {
  _Adapter(this.handler, {this.gate});

  final ResponseBody Function(RequestOptions options) handler;
  final Completer<void>? gate;
  final List<RequestOptions> requests = [];

  @override
  Future<ResponseBody> fetch(
    RequestOptions options,
    Stream<Uint8List>? requestStream,
    Future<void>? cancelFuture,
  ) async {
    requests.add(options);
    final g = gate;
    if (g != null) await g.future;
    return handler(options);
  }

  @override
  void close({bool force = false}) {}
}

Uint8List _bytes(int length) =>
    Uint8List.fromList(List<int>.generate(length, (i) => i % 251));

String _hash(List<int> bytes) => sha256.convert(bytes).toString();

MindUpdateRelease _rel(Uint8List bytes, {String? sha, int build = 1105}) =>
    MindUpdateRelease(
      build: build,
      tag: 'build-$build',
      name: 'Mind 1.12.0 ($build)',
      notes: '',
      size: bytes.length,
      url: '${mindUpdateDownloadPrefix}build-$build/Mind-$build.apk',
      sha256: sha,
    );

_Adapter _stream(List<Uint8List> chunks, {int status = 200}) => _Adapter(
  (options) => ResponseBody(Stream<Uint8List>.fromIterable(chunks), status),
);

_Adapter _offline() => _Adapter((options) {
  throw DioException(
    requestOptions: options,
    type: DioExceptionType.connectionError,
  );
});

Future<(MindUpdateDownloader, Directory)> _downloader(_Adapter adapter) async {
  final root = Directory.systemTemp.createTempSync('mind_update_test');
  addTearDown(() {
    if (root.existsSync()) root.deleteSync(recursive: true);
  });
  final dio = Dio()..httpClientAdapter = adapter;
  final downloader = MindUpdateDownloader(dio: dio, tempDir: () async => root);
  return (downloader, Directory('${root.path}/$mindUpdateFolder'));
}

List<String> _names(Directory dir) => dir.existsSync()
    ? (dir.listSync().map((e) => e.path.split('/').last).toList()..sort())
    : <String>[];

Matcher _fails(MindUpdateError error) => throwsA(
  isA<MindUpdateException>().having((e) => e.error, 'error', error),
);

class _FakeDownloader extends MindUpdateDownloader {
  _FakeDownloader({
    this.downloadError,
    this.installResult = MindUpdateInstallResult.started,
    this.gate,
  }) : super(dio: Dio());

  final MindUpdateException? downloadError;
  final MindUpdateInstallResult installResult;
  final Completer<void>? gate;
  int downloads = 0;
  final List<String> installs = [];

  @override
  Future<String> download(
    MindUpdateRelease release, {
    CancelToken? cancelToken,
    void Function(int received)? onProgress,
  }) async {
    downloads++;
    onProgress?.call(release.size ~/ 2);
    final g = gate;
    if (g != null) await g.future;
    if (cancelToken?.isCancelled ?? false) {
      throw const MindUpdateException(MindUpdateError.cancelled);
    }
    final error = downloadError;
    if (error != null) throw error;
    onProgress?.call(release.size);
    return '/cache/mind_update/Mind-${release.build}.apk';
  }

  @override
  Future<MindUpdateInstallResult> install(String path, int size) async {
    installs.add('$path:$size');
    return installResult;
  }
}

String _list(int build, int size) => jsonEncode([
  {
    'tag_name': 'build-$build',
    'name': 'Mind 1.12.0 ($build)',
    'body': 'notes',
    'draft': false,
    'assets': [
      {
        'name': 'Mind-$build.apk',
        'state': 'uploaded',
        'size': size,
        'browser_download_url':
            '${mindUpdateDownloadPrefix}build-$build/Mind-$build.apk',
      },
    ],
  },
]);

Future<ProviderContainer> _container(
  _FakeDownloader downloader, {
  int size = 1000000,
  Completer<void>? apiGate,
  bool autoDispose = true,
}) async {
  SharedPreferences.setMockInitialValues({});
  final prefs = await SharedPreferences.getInstance();
  final dio = Dio()
    ..httpClientAdapter = _Adapter(
      (options) => ResponseBody.fromString(_list(1105, size), 200),
      gate: apiGate,
    );
  final container = ProviderContainer(
    overrides: [
      sharedPreferencesProvider.overrideWithValue(prefs),
      dioProvider.overrideWithValue(dio),
      mindUpdateSupportedProvider.overrideWithValue(true),
      mindUpdateInstalledBuildProvider.overrideWith((ref) => '1100'),
      mindUpdateDownloaderProvider.overrideWithValue(downloader),
    ],
  );
  if (autoDispose) addTearDown(container.dispose);
  return container;
}

void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  group('MindUpdateDownloader.download', () {
    test('downloads, checks size and sha256, renames', () async {
      final bytes = _bytes(300);
      final adapter = _stream([
        Uint8List.sublistView(bytes, 0, 100),
        Uint8List.sublistView(bytes, 100),
      ]);
      final (downloader, dir) = await _downloader(adapter);
      final progress = <int>[];
      final path = await downloader.download(
        _rel(bytes, sha: _hash(bytes)),
        onProgress: progress.add,
      );
      expect(path, '${dir.path}/Mind-1105.apk');
      expect(File(path).readAsBytesSync(), bytes);
      expect(_names(dir), ['Mind-1105.apk']);
      expect(progress, [100, 300]);
      expect(adapter.requests.single.uri.toString(), _rel(bytes).url);
      expect(adapter.requests.single.headers['User-Agent'], 'Mind-Android');
    });

    test('no digest: the size alone decides', () async {
      final bytes = _bytes(50);
      final (downloader, dir) = await _downloader(_stream([bytes]));
      await downloader.download(_rel(bytes));
      expect(_names(dir), ['Mind-1105.apk']);
    });

    test('wrong sha256 is badFile and nothing stays', () async {
      final bytes = _bytes(50);
      final (downloader, dir) = await _downloader(_stream([bytes]));
      await expectLater(
        downloader.download(_rel(bytes, sha: _hash(_bytes(51)))),
        _fails(MindUpdateError.badFile),
      );
      expect(_names(dir), isEmpty);
    });

    test('too few bytes is badFile', () async {
      final bytes = _bytes(50);
      final (downloader, dir) = await _downloader(
        _stream([Uint8List.sublistView(bytes, 0, 40)]),
      );
      await expectLater(
        downloader.download(_rel(bytes)),
        _fails(MindUpdateError.badFile),
      );
      expect(_names(dir), isEmpty);
    });

    test('too many bytes is badFile', () async {
      final bytes = _bytes(50);
      final (downloader, dir) = await _downloader(
        _stream([bytes, Uint8List.fromList([1])]),
      );
      await expectLater(
        downloader.download(_rel(bytes)),
        _fails(MindUpdateError.badFile),
      );
      expect(_names(dir), isEmpty);
    });

    test('status other than 200 is http with the code', () async {
      final bytes = _bytes(50);
      final (downloader, dir) = await _downloader(
        _stream([Uint8List(0)], status: 404),
      );
      await expectLater(
        downloader.download(_rel(bytes)),
        throwsA(
          isA<MindUpdateException>()
              .having((e) => e.error, 'error', MindUpdateError.http)
              .having((e) => e.statusCode, 'statusCode', 404),
        ),
      );
      expect(_names(dir), isEmpty);
    });

    test('connection failure is network', () async {
      final (downloader, dir) = await _downloader(_offline());
      await expectLater(
        downloader.download(_rel(_bytes(50))),
        _fails(MindUpdateError.network),
      );
      expect(_names(dir), isEmpty);
    });

    test('cancel stops the download and deletes the part file', () async {
      final bytes = _bytes(300);
      final adapter = _stream([
        Uint8List.sublistView(bytes, 0, 100),
        Uint8List.sublistView(bytes, 100, 200),
        Uint8List.sublistView(bytes, 200),
      ]);
      final (downloader, dir) = await _downloader(adapter);
      final token = CancelToken();
      await expectLater(
        downloader.download(
          _rel(bytes),
          cancelToken: token,
          onProgress: (_) => token.cancel(),
        ),
        _fails(MindUpdateError.cancelled),
      );
      expect(_names(dir), isEmpty);
    });

    test('an address outside the releases folder is refused', () async {
      final bytes = _bytes(50);
      final adapter = _stream([bytes]);
      final (downloader, _) = await _downloader(adapter);
      final bad = MindUpdateRelease(
        build: 1105,
        tag: 'build-1105',
        name: 'x',
        notes: '',
        size: 50,
        url: 'https://example.com/Mind-1105.apk',
      );
      await expectLater(
        downloader.download(bad),
        _fails(MindUpdateError.badResponse),
      );
      expect(adapter.requests, isEmpty);
    });

    test('a finished correct file is reused, other files are deleted', () async {
      final bytes = _bytes(50);
      final adapter = _stream([bytes]);
      final (downloader, dir) = await _downloader(adapter);
      dir.createSync(recursive: true);
      File('${dir.path}/Mind-1105.apk').writeAsBytesSync(bytes);
      File('${dir.path}/Mind-1104.apk').writeAsBytesSync(_bytes(5));
      File('${dir.path}/Mind-1106.apk.part').writeAsBytesSync(_bytes(5));
      final path = await downloader.download(_rel(bytes, sha: _hash(bytes)));
      expect(path, '${dir.path}/Mind-1105.apk');
      expect(adapter.requests, isEmpty);
      expect(_names(dir), ['Mind-1105.apk']);
    });

    test('a finished file with a wrong hash is downloaded again', () async {
      final bytes = _bytes(50);
      final wrong = Uint8List.fromList(List<int>.filled(50, 7));
      final adapter = _stream([bytes]);
      final (downloader, dir) = await _downloader(adapter);
      dir.createSync(recursive: true);
      File('${dir.path}/Mind-1105.apk').writeAsBytesSync(wrong);
      final path = await downloader.download(_rel(bytes, sha: _hash(bytes)));
      expect(adapter.requests.length, 1);
      expect(File(path).readAsBytesSync(), bytes);
    });
  });

  group('MindUpdateDownloader.install', () {
    const channel = MethodChannel(mindUpdateChannelName);

    void mock(Future<Object?> Function(MethodCall call)? handler) {
      final messenger =
          TestDefaultBinaryMessengerBinding.instance.defaultBinaryMessenger;
      messenger.setMockMethodCallHandler(channel, handler);
      addTearDown(() => messenger.setMockMethodCallHandler(channel, null));
    }

    test('sends path and size, maps the answer', () async {
      final calls = <MethodCall>[];
      mock((call) async {
        calls.add(call);
        return 'needPermission';
      });
      final result = await MindUpdateDownloader(
        dio: Dio(),
      ).install('/c/mind_update/Mind-1.apk', 5);
      expect(result, MindUpdateInstallResult.needPermission);
      expect(calls.single.method, 'install');
      expect(calls.single.arguments, {
        'path': '/c/mind_update/Mind-1.apk',
        'size': 5,
      });
    });

    test('no Kotlin side is unavailable', () async {
      mock(null);
      final result = await MindUpdateDownloader(dio: Dio()).install('/a', 1);
      expect(result, MindUpdateInstallResult.unavailable);
    });

    test('PlatformException is error', () async {
      mock((call) async => throw PlatformException(code: 'x'));
      final result = await MindUpdateDownloader(dio: Dio()).install('/a', 1);
      expect(result, MindUpdateInstallResult.error);
    });

    test('every known code and an unknown one', () {
      expect(mindUpdateInstallResultFrom('started'), MindUpdateInstallResult.started);
      expect(mindUpdateInstallResultFrom('missing'), MindUpdateInstallResult.missing);
      expect(mindUpdateInstallResultFrom('badPath'), MindUpdateInstallResult.badPath);
      expect(mindUpdateInstallResultFrom('badSize'), MindUpdateInstallResult.badSize);
      expect(
        mindUpdateInstallResultFrom('badPackage'),
        MindUpdateInstallResult.badPackage,
      );
      expect(
        mindUpdateInstallResultFrom('noHandler'),
        MindUpdateInstallResult.noHandler,
      );
      expect(mindUpdateInstallResultFrom('error'), MindUpdateInstallResult.error);
      expect(mindUpdateInstallResultFrom('weird'), MindUpdateInstallResult.error);
      expect(mindUpdateInstallResultFrom(null), MindUpdateInstallResult.error);
    });
  });

  group('MindUpdateNotifier.download', () {
    test('downloads, installs, ends in started', () async {
      final fake = _FakeDownloader();
      final container = await _container(fake);
      final notifier = container.read(mindUpdateProvider.notifier);
      await notifier.checkNow();
      await notifier.download();
      final state = container.read(mindUpdateProvider);
      expect(state.status, MindUpdateStatus.started);
      expect(state.release?.build, 1105);
      expect(fake.installs, ['/cache/mind_update/Mind-1105.apk:1000000']);
    });

    test('needPermission keeps the release and a second call goes on', () async {
      final fake = _FakeDownloader(
        installResult: MindUpdateInstallResult.needPermission,
      );
      final container = await _container(fake);
      final notifier = container.read(mindUpdateProvider.notifier);
      await notifier.checkNow();
      await notifier.download();
      expect(
        container.read(mindUpdateProvider).status,
        MindUpdateStatus.needPermission,
      );
      await notifier.download();
      expect(fake.downloads, 2);
      expect(
        container.read(mindUpdateProvider).status,
        MindUpdateStatus.needPermission,
      );
    });

    test('install answers map to errors', () async {
      final expected = {
        MindUpdateInstallResult.missing: MindUpdateError.installMissing,
        MindUpdateInstallResult.badPath: MindUpdateError.installRejected,
        MindUpdateInstallResult.badSize: MindUpdateError.installRejected,
        MindUpdateInstallResult.badPackage: MindUpdateError.installRejected,
        MindUpdateInstallResult.noHandler: MindUpdateError.noHandler,
        MindUpdateInstallResult.unavailable: MindUpdateError.installUnavailable,
        MindUpdateInstallResult.error: MindUpdateError.installError,
      };
      for (final entry in expected.entries) {
        final container = await _container(
          _FakeDownloader(installResult: entry.key),
        );
        final notifier = container.read(mindUpdateProvider.notifier);
        await notifier.checkNow();
        await notifier.download();
        final state = container.read(mindUpdateProvider);
        expect(state.status, MindUpdateStatus.error, reason: '${entry.key}');
        expect(state.error, entry.value, reason: '${entry.key}');
        expect(state.release?.build, 1105);
      }
    });

    test('a failed download is an error that keeps the release', () async {
      final fake = _FakeDownloader(
        downloadError: const MindUpdateException(MindUpdateError.badFile),
      );
      final container = await _container(fake);
      final notifier = container.read(mindUpdateProvider.notifier);
      await notifier.checkNow();
      await notifier.download();
      final state = container.read(mindUpdateProvider);
      expect(state.status, MindUpdateStatus.error);
      expect(state.error, MindUpdateError.badFile);
      expect(state.release?.build, 1105);
      expect(fake.installs, isEmpty);
    });

    test('progress is reported, cancel returns to available', () async {
      final gate = Completer<void>();
      final fake = _FakeDownloader(gate: gate);
      final container = await _container(fake);
      final notifier = container.read(mindUpdateProvider.notifier);
      await notifier.checkNow();
      final running = notifier.download();
      await Future<void>.delayed(Duration.zero);
      var state = container.read(mindUpdateProvider);
      expect(state.status, MindUpdateStatus.downloading);
      expect(state.received, 500000);
      notifier.dismiss();
      expect(container.read(mindUpdateProvider).status, MindUpdateStatus.downloading);
      notifier.cancel();
      gate.complete();
      await running;
      state = container.read(mindUpdateProvider);
      expect(state.status, MindUpdateStatus.available);
      expect(state.release?.build, 1105);
      expect(fake.installs, isEmpty);
    });

    test('download without an offered release does nothing', () async {
      final fake = _FakeDownloader();
      final container = await _container(fake);
      await container.read(mindUpdateProvider.notifier).download();
      expect(fake.downloads, 0);
      expect(container.read(mindUpdateProvider).status, MindUpdateStatus.idle);
    });

    test('a container disposed during the check does not throw', () async {
      final gate = Completer<void>();
      final container = await _container(
        _FakeDownloader(),
        apiGate: gate,
        autoDispose: false,
      );
      final running = container.read(mindUpdateProvider.notifier).checkNow();
      await Future<void>.delayed(Duration.zero);
      container.dispose();
      gate.complete();
      await running;
    });

    test('a container disposed during the download does not throw', () async {
      final gate = Completer<void>();
      final fake = _FakeDownloader(gate: gate);
      final container = await _container(fake, autoDispose: false);
      final notifier = container.read(mindUpdateProvider.notifier);
      await notifier.checkNow();
      final running = notifier.download();
      await Future<void>.delayed(Duration.zero);
      container.dispose();
      gate.complete();
      await running;
      expect(fake.installs, isEmpty);
    });
  });
}
