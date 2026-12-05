import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

/// Mind (T49b2): channel to the Kotlin side of the trial dictation. Dart calls
/// `start`, `stop`, `cancel`; Kotlin calls `text` and `error`.
const mindSpeechTrialChannel = 'dev.ustno.mind/speech_trial';

enum _TrialPhase { idle, recording, stopping }

/// Mind (T49b2): trial dictation block of the onboarding step. One button
/// starts and stops the recording; the recognized text shows while the person
/// speaks. The text lives only in this widget; nothing is stored or logged.
/// Texts are in code, not in ARB, like the other Mind rows.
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

  String _problemText(String code, bool ru) {
    switch (code) {
      case 'mic_denied':
        return ru
            ? 'Микрофон не разрешен. Разрешите его в списке выше.'
            : 'The microphone is not allowed. Allow it in the list above.';
      case 'model_missing':
        return ru
            ? 'Модель речи не скачана. Ее можно скачать в панели быстрого '
                  'вопроса или на экране диагностики.'
            : 'The speech model is not downloaded. You can download it in the '
                  'quick question panel or on the diagnostics screen.';
      case 'mic_unavailable':
        return ru
            ? 'Микрофон занят или недоступен.'
            : 'The microphone is busy or unavailable.';
      case 'empty':
        return ru
            ? 'Ничего не распознано. Попробуйте еще раз.'
            : 'Nothing was recognized. Try again.';
      default:
        return ru
            ? 'Не удалось распознать речь.'
            : 'Speech recognition failed.';
    }
  }

  @override
  Widget build(BuildContext context) {
    final ru = Localizations.localeOf(context).languageCode == 'ru';
    final theme = Theme.of(context);
    final muted = theme.colorScheme.onSurfaceVariant;
    final recording = _phase == _TrialPhase.recording;
    final problem = _problem;
    final shown = _text.isNotEmpty
        ? _text
        : (ru
              ? 'Нажмите кнопку и скажите пару слов. Текст появится здесь и '
                    'нигде не сохраняется.'
              : 'Press the button and say a few words. The text appears here '
                    'and is not saved anywhere.');
    return Padding(
      padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 12),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            ru ? 'Пробная диктовка' : 'Trial dictation',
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
              _problemText(problem, ru),
              style: theme.textTheme.bodySmall?.copyWith(
                color: theme.colorScheme.error,
              ),
            ),
          ],
          const SizedBox(height: 8),
          OutlinedButton(
            onPressed: _phase == _TrialPhase.stopping ? null : _toggle,
            child: Text(
              recording
                  ? (ru ? 'Остановить' : 'Stop')
                  : (ru ? 'Начать диктовку' : 'Start dictation'),
            ),
          ),
        ],
      ),
    );
  }
}
