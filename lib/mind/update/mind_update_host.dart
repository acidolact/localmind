// Mind: checks for an update once the app shell is on screen (T16a2b).

import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import 'mind_update_dialogs.dart';
import 'mind_update_notifier.dart';

/// Waits [delay], runs the automatic check (silent on any failure, only when
/// 24 hours have passed) and opens the update dialog if a newer build exists.
class MindUpdateHost extends ConsumerStatefulWidget {
  const MindUpdateHost({
    required this.child,
    this.delay = const Duration(seconds: 6),
    super.key,
  });

  final Widget child;
  final Duration delay;

  @override
  ConsumerState<MindUpdateHost> createState() => _MindUpdateHostState();
}

class _MindUpdateHostState extends ConsumerState<MindUpdateHost> {
  Timer? _timer;

  @override
  void initState() {
    super.initState();
    _timer = Timer(widget.delay, () => unawaited(_check()));
  }

  Future<void> _check() async {
    await ref.read(mindUpdateProvider.notifier).checkOnStart();
    if (!mounted) return;
    if (ref.read(mindUpdateProvider).status != MindUpdateStatus.available) {
      return;
    }
    await showMindUpdateDialog(context);
  }

  @override
  void dispose() {
    _timer?.cancel();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => widget.child;
}
