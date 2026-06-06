import 'package:flutter_test/flutter_test.dart';
import 'package:provider/provider.dart';

import 'package:auto_scroll_app/app.dart';
import 'package:auto_scroll_app/providers/app_state_provider.dart';

void main() {
  testWidgets('AutoScroll renders home screen with title and START button', (
    WidgetTester tester,
  ) async {
    await tester.pumpWidget(
      ChangeNotifierProvider<AppStateProvider>(
        create: (_) => AppStateProvider(),
        child: const AutoScrollApp(),
      ),
    );
    await tester.pump();

    expect(find.text('AutoScroll'), findsOneWidget);
    expect(find.text('START'), findsOneWidget);
  });
}
