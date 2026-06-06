import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import 'app.dart';
import 'providers/app_state_provider.dart';
import 'services/native_bridge.dart';

Future<void> main() async {
  WidgetsFlutterBinding.ensureInitialized();

  // Register the native -> Dart channel handler (Task 3 auto-detection).
  NativeBridge.initCallHandler();

  final AppStateProvider appState = AppStateProvider();
  await appState.loadFromPrefs();
  await appState.refreshPermissions();

  runApp(
    ChangeNotifierProvider<AppStateProvider>.value(
      value: appState,
      child: const AutoScrollApp(),
    ),
  );
}
