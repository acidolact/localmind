import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../../../l10n/app_localizations.dart';

/// Mind (T49b2): channel to the Kotlin side of the trial dictation. Dart calls
/// `start`, `stop`, `cancel`; Kotlin calls `text` and `error`.
const mindSpeechTrialChannel = 'dev.ustno.mind/speech_trial';

enum _TrialPhase { idle, recording, stopping }

/// Mind (T49b2): trial dictation block of the onboarding step. One button
/// starts and stops the recording; the recognized text shows while the person
/// speaks. The text lives only in this widget; nothing is stored or logged.
/// Texts come from the ARB files.
class MindTrialDictation extends StatefulWidget {
  const MindTrialDictation({super.key, this.channel});

  /// For tests; the app uses [mindSpeechTrialChannel].
  final MethodChannel? channel;

  @override
  State<MindTrialDictation> createState() => _MindTrialDictationState();
}

class _MindTrialDictationState extends State<MindTrialDictation>
    with WidgetsBindingObserver {
  late final MethodChannel _channel =
      widget.channel ?? const MethodChannel(mindSpeechTrialChannel);
  _TrialPhase _phase = _TrialPhase.idle;
  String _text = '';
  String? _problem;

  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addObserver(this);
    _channel.setMethodCallHandler(_onNative);
  }

  @override
  void dispose() {
    WidgetsBinding.instance.removeObserver(this);
    _channel.setMethodCallHandler(null);
    if (_phase != _TrialPhase.idle) unawaited(_cancelNative());
    super.dispose();
  }

  @override
  void didChangeAppLifecycleState(AppLifecycleState state) {
    if (state == AppLifecycleState.paused && _phase != _TrialPhase.idle) {
      unawaited(_cancelNative());
      setState(() => _phase = _TrialPhase.idle);
    }
  }

  Future<void> _cancelNative() async {
    try {
      await _channel.invokeMethod<Object?>('cancel');
    } catch (_) {
      // Nothing to show: the session is dropped on the next start anyway.
    }
  }

  Future<Object?> _onNative(MethodCall call) async {
    if (!mounted) return null;
    final value = call.arguments;
    if (call.method == 'text') {
      if (_phase != _TrialPhase.idle && value is String) {
        setState(() => _text = value);
      }
    } else if (call.method == 'error') {
      final code = value is String ? value : 'failed';
      if (code == 'limit_reached') {
        if (_phase == _TrialPhase.recording) await _stop();
      } else {
        setState(() {
          _phase = _TrialPhase.idle;
          _problem = code;
        });
      }
    }
    return null;
  }

  Future<void> _toggle() async {
    if (_phase == _TrialPhase.stopping) return;
    if (_phase == _TrialPhase.recording) {
      await _stop();
      return;
    }
    setState(() {
      _text = '';
      _problem = null;
      _phase = _TrialPhase.recording;
    });
    String? answer;
    try {
      answer = await _channel.invokeMethod<String>('start');
    } catch (_) {
      answer = 'failed';
    }
    if (!mounted) return;
    if (answer != 'ok') {
      setState(() {
        _phase = _TrialPhase.idle;
        _problem = answer ?? 'failed';
      });
    }
  }

  Future<void> _stop() async {
    setState(() => _phase = _TrialPhase.stopping);
    String? finalText;
    try {
      finalText = await _channel.invokeMethod<String>('stop');
    } catch (_) {
      finalText = null;
    }
    if (!mounted) return;
    setState(() {
      _phase = _TrialPhase.idle;
      if (finalText == null) {
        _problem = 'failed';
      } else if (finalText.trim().isEmpty) {
        _problem = 'empty';
      } else {
        _text = finalText;
      }
    });
  }

  String _problemText(String code, AppLocalizations l10n) {
    switch (code) {
      case 'mic_denied':
        return l10n.mind_trial_mic_denied;
      case 'model_missing':
        return l10n.mind_trial_model_missing;
      case 'mic_unavailable':
        return l10n.mind_trial_mic_unavailable;
      // Mind (T58e): why the microphone gave nothing.
      case 'mic_busy':
        return l10n.mind_trial_mic_busy;
      case 'mic_silenced':
        return l10n.mind_trial_mic_silenced;
      case 'empty':
        return l10n.mind_trial_empty;
      default:
        return l10n.mind_trial_failed;
    }
  }

  @override
  Widget build(BuildContext context) {
    final l10n = AppLocalizations.of(context)!;
    final theme = Theme.of(context);
    final muted = theme.colorScheme.onSurfaceVariant;
    final recording = _phase == _TrialPhase.recording;
    final problem = _problem;
    final shown = _text.isNotEmpty ? _text : l10n.mind_trial_hint;
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            l10n.mind_trial_title,
            style: theme.textTheme.titleSmall?.copyWith(
              fontWeight: FontWeight.w700,
            ),
          ),
          const SizedBox(height: 8),
          Text(
            shown,
            style: theme.textTheme.bodyMedium?.copyWith(
              color: _text.isEmpty ? muted : null,
            ),
          ),
          if (problem != null) ...[
            const SizedBox(height: 8),
            Text(
              _problemText(problem, l10n),
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.error,
              ),
            ),
          ],
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: _phase == _TrialPhase.stopping ? null : _toggle,
            child: Text(
              recording ? l10n.mind_trial_stop : l10n.mind_trial_start,
            ),
          ),
        ],
      ),
    );
  }
}
