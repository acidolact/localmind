import 'package:flutter/widgets.dart';

// Mind: position of the streaming answer's first line.
import 'mind_answer_anchor.dart';

class ChatAutoScrollController {
  ChatAutoScrollController();

  bool _autoScrollEnabled = true;
  bool _scheduledAutoScroll = false;
  int _lastMessageCount = 0;
  int _lastStreamingLength = 0;
  bool _lastIsStreaming = false;
  // Mind: pin the answer's first line to the top once, then stop scrolling.
  bool _anchorPending = false;
  bool _anchored = false;

  bool _isNearBottom(ScrollController controller) {
    if (!controller.hasClients) return true;
    final position = controller.position;
    return (position.maxScrollExtent - position.pixels) <= 120;
  }

  void onScrollChanged(ScrollController controller) {
    if (!controller.hasClients) return;
    _autoScrollEnabled = _isNearBottom(controller);
  }

  void scheduleAutoScroll({
    required ScrollController controller,
    required bool streaming,
  }) {
    // Mind: after the answer is pinned, do not move until the stream ends.
    if (_anchored) {
      if (!streaming) _anchored = false;
      return;
    }
    if (!_autoScrollEnabled || _scheduledAutoScroll) return;

    _scheduledAutoScroll = true;
    WidgetsBinding.instance.addPostFrameCallback((_) {
      _scheduledAutoScroll = false;
      if (!controller.hasClients || !_autoScrollEnabled) return;

      // Mind: once the answer's first line can reach the top, jump there.
      if (_anchorPending && streaming) {
        final top = mindAnswerTopOffset(controller);
        if (top != null && top <= controller.position.maxScrollExtent) {
          _anchorPending = false;
          _anchored = true;
          controller.jumpTo(
            top < controller.position.minScrollExtent
                ? controller.position.minScrollExtent
                : top,
          );
          return;
        }
      }

      final target = controller.position.maxScrollExtent;
      controller.animateTo(
        target,
        duration: streaming
            ? const Duration(milliseconds: 120)
            : const Duration(milliseconds: 200),
        curve: Curves.easeOutCubic,
      );
    });
  }

  bool checkAndUpdate({
    required int messageCount,
    required int streamingLength,
    required bool isStreaming,
  }) {
    final hasNewMessage = messageCount != _lastMessageCount;
    final streamingProgressed =
        isStreaming && streamingLength != _lastStreamingLength;
    final streamStarted = isStreaming && !_lastIsStreaming;
    final streamEnded = !isStreaming && _lastIsStreaming;

    _lastMessageCount = messageCount;
    _lastStreamingLength = streamingLength;
    _lastIsStreaming = isStreaming;

    // Mind: a new answer starts pinning; an ended one stops it.
    if (streamStarted) {
      _anchorPending = true;
      _anchored = false;
      _autoScrollEnabled = true;
    }
    if (streamEnded) _anchorPending = false;

    return hasNewMessage || streamingProgressed || streamStarted || streamEnded;
  }
}
