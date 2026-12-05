import 'package:flutter/material.dart';
import 'package:flutter_test/flutter_test.dart';
import 'package:localmind/features/settings/views/mind_readiness_setting.dart';

void main() {
  testWidgets('readiness list shows every row and its hint', (tester) async {
    await tester.pumpWidget(
      const MaterialApp(
        home: Scaffold(
          body: MindReadinessList(
            title: 'Readiness',
            items: [
              MindReadinessItem(label: 'A', ready: true, hint: 'Set'),
              MindReadinessItem(label: 'B', ready: false, hint: 'Off'),
              MindReadinessItem(label: 'C', ready: null, hint: 'Unknown'),
            ],
          ),
        ),
      ),
    );
    expect(find.text('Readiness'), findsOneWidget);
    expect(find.text('A'), findsOneWidget);
    expect(find.text('B'), findsOneWidget);
    expect(find.text('C'), findsOneWidget);
    expect(find.text('Set'), findsOneWidget);
    expect(find.text('Off'), findsOneWidget);
    expect(find.text('Unknown'), findsOneWidget);
  });
}
