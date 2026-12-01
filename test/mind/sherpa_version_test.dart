import 'dart:io';

import 'package:flutter_test/flutter_test.dart';

void main() {
  test('sherpa_onnx pin, lock file and AAR version are equal', () {
    final lock = File('pubspec.lock').readAsStringSync();
    final lockMatch = RegExp(
      r'\n  sherpa_onnx:\n(?:    .*\n)*?    version: "([^"]+)"',
    ).firstMatch(lock);
    expect(lockMatch, isNotNull);
    final lockVersion = lockMatch!.group(1);

    final yaml = File('pubspec.yaml').readAsStringSync();
    final yamlMatch = RegExp(
      r'^  sherpa_onnx: (\S+)',
      multiLine: true,
    ).firstMatch(yaml);
    expect(yamlMatch, isNotNull);
    expect(yamlMatch!.group(1), lockVersion);

    final gradle = File('android/app/build.gradle.kts').readAsStringSync();
    final gradleMatch = RegExp(
      r'val sherpaOnnxVersion = "([^"]+)"',
    ).firstMatch(gradle);
    expect(gradleMatch, isNotNull);
    expect(gradleMatch!.group(1), lockVersion);
  });
}
