import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/chat/views/components/chat_auto_scroll_controller.dart';

void main() {
  late ScrollController controller;
  late ChatAutoScrollController auto;
  late ValueNotifier<double> answerHeight;

  Future<void> pumpList(WidgetTester tester) async {
    controller = ScrollController();
    auto = ChatAutoScrollController();
    answerHeight = ValueNotifier<double>(10);
    controller.addListener(() => auto.onScrollChanged(controller));
    addTearDown(controller.dispose);
    addTearDown(answerHeight.dispose);
    await tester.pumpWidget(
      MaterialApp(
        home: Scaffold(
          body: ValueListenableBuilder<double>(
            valueListenable: answerHeight,
            builder: (context, height, _) => ListView.builder(
              controller: controller,
              padding: const EdgeInsets.only(bottom: 120),
              itemCount: 9,
              itemBuilder: (context, index) =>
                  SizedBox(height: index == 8 ? height : 100),
            ),
          ),
        ),
      ),
    );
  }

  Future<void> grow(WidgetTester tester, double height, int length) async {
    answerHeight.value = height;
    await tester.pump();
    auto.checkAndUpdate(
      messageCount: 9,
      streamingLength: length,
      isStreaming: true,
    );
    auto.scheduleAutoScroll(controller: controller, streaming: true);
    tester.binding.scheduleFrame();
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
  }

  testWidgets('answer top is pinned once and then left alone', (tester) async {
    await pumpList(tester);
    auto.checkAndUpdate(messageCount: 9, streamingLength: 0, isStreaming: true);

    await grow(tester, 10, 1);
    expect(controller.offset, controller.position.maxScrollExtent);
    expect(controller.offset, 330);

    await grow(tester, 700, 2);
    expect(controller.offset, 800);

    await grow(tester, 1000, 3);
    expect(controller.offset, 800);
  });

  testWidgets('without streaming the list still sticks to the bottom', (
    tester,
  ) async {
    await pumpList(tester);
    auto.checkAndUpdate(
      messageCount: 9,
      streamingLength: 0,
      isStreaming: false,
    );
    auto.scheduleAutoScroll(controller: controller, streaming: false);
    tester.binding.scheduleFrame();
    await tester.pump();
    await tester.pump(const Duration(seconds: 1));
    expect(controller.offset, controller.position.maxScrollExtent);
  });
}
