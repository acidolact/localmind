import 'package:flutter/widgets.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/views/components/chat_auto_scroll_controller.dart';
import 'package:localmind/features/chat/views/components/mind_answer_anchor.dart';

// Pure logic tests: no widgets, no pumping, no post-frame callbacks.
void main() {
  TestWidgetsFlutterBinding.ensureInitialized();

  test('checkAndUpdate reports every change that needs a scroll', () {
    final auto = ChatAutoScrollController();

    // Nothing changed from the initial state.
    expect(
      auto.checkAndUpdate(
        messageCount: 0,
        streamingLength: 0,
        isStreaming: false,
      ),
      isFalse,
    );
    // New message.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 0,
        isStreaming: false,
      ),
      isTrue,
    );
    // Same state again.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 0,
        isStreaming: false,
      ),
      isFalse,
    );
    // Stream starts.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 0,
        isStreaming: true,
      ),
      isTrue,
    );
    // Same state while streaming.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 0,
        isStreaming: true,
      ),
      isFalse,
    );
    // Streamed text grows.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 5,
        isStreaming: true,
      ),
      isTrue,
    );
    // Same length while streaming.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 5,
        isStreaming: true,
      ),
      isFalse,
    );
    // Stream ends.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 5,
        isStreaming: false,
      ),
      isTrue,
    );
    // Length changes while not streaming: no progress.
    expect(
      auto.checkAndUpdate(
        messageCount: 1,
        streamingLength: 9,
        isStreaming: false,
      ),
      isFalse,
    );
    // Another new message.
    expect(
      auto.checkAndUpdate(
        messageCount: 2,
        streamingLength: 9,
        isStreaming: false,
      ),
      isTrue,
    );
  });

  test('a second stream start is reported again', () {
    final auto = ChatAutoScrollController();
    bool step(bool streaming, int length) => auto.checkAndUpdate(
      messageCount: 3,
      streamingLength: length,
      isStreaming: streaming,
    );

    step(false, 0);
    expect(step(true, 0), isTrue);
    expect(step(false, 0), isTrue);
    expect(step(true, 0), isTrue);
  });

  test('mindAnswerTopOffset is null when the controller has no list', () {
    final controller = ScrollController();
    addTearDown(controller.dispose);
    expect(mindAnswerTopOffset(controller), isNull);
  });

  test('detached controller is handled without errors', () {
    final controller = ScrollController();
    addTearDown(controller.dispose);
    final auto = ChatAutoScrollController();

    // No clients: both calls return without touching the controller.
    auto.onScrollChanged(controller);
    auto.checkAndUpdate(messageCount: 1, streamingLength: 0, isStreaming: true);
    auto.scheduleAutoScroll(controller: controller, streaming: true);
    auto.scheduleAutoScroll(controller: controller, streaming: false);
  });
}
