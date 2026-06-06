import 'package:flutter/services.dart';

import '../utils/constants.dart';

/// A compatible app returned by the native Smart App Selector scan (Task 3).
class CompatibleApp {
  const CompatibleApp({
    required this.packageName,
    required this.label,
    required this.verified,
    required this.strategy,
    this.iconBase64,
  });

  final String packageName;
  final String label;
  final bool verified;
  final String strategy;
  final String? iconBase64;

  factory CompatibleApp.fromMap(Map<dynamic, dynamic> map) {
    return CompatibleApp(
      packageName: (map['packageName'] as String?) ?? '',
      label: (map['label'] as String?) ?? '',
      verified: (map['verified'] as bool?) ?? false,
      strategy: (map['strategy'] as String?) ?? 'ACCESSIBILITY_ACTION',
      iconBase64: map['icon'] as String?,
    );
  }
}

/// Thin wrapper around the platform [MethodChannel] used to talk to the
/// native Android implementation (Kotlin).
class NativeBridge {
  NativeBridge._();

  static const MethodChannel _channel = MethodChannel(AppChannels.autoScroll);

  /// Invoked from native when the foreground app changes while auto-scroll is
  /// running (Task 3 auto-detection). Args: packageName, verified.
  static void Function(String packageName, bool verified)?
  onForegroundAppChanged;

  static bool _handlerSet = false;

  /// Registers the native -> Dart call handler. Call once at startup.
  static void initCallHandler() {
    if (_handlerSet) return;
    _handlerSet = true;
    _channel.setMethodCallHandler((call) async {
      switch (call.method) {
        case 'onForegroundAppChanged':
          final Map<dynamic, dynamic> args =
              (call.arguments as Map?) ?? <dynamic, dynamic>{};
          onForegroundAppChanged?.call(
            (args['packageName'] as String?) ?? '',
            (args['verified'] as bool?) ?? false,
          );
          break;
      }
      return null;
    });
  }

  /// Returns whether the AutoScroll accessibility service is enabled.
  static Future<bool> isAccessibilityEnabled() async {
    try {
      final bool result =
          await _channel.invokeMethod<bool>('isAccessibilityEnabled') ?? false;
      return result;
    } on PlatformException {
      return false;
    } on MissingPluginException {
      return false;
    }
  }

  /// Opens the system accessibility settings screen.
  static Future<void> openAccessibilitySettings() async {
    try {
      await _channel.invokeMethod('openAccessibilitySettings');
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Returns whether the "draw over other apps" permission is granted.
  static Future<bool> isOverlayPermissionGranted() async {
    try {
      final bool result =
          await _channel.invokeMethod<bool>('isOverlayPermissionGranted') ??
          false;
      return result;
    } on PlatformException {
      return false;
    } on MissingPluginException {
      return false;
    }
  }

  /// Opens the system overlay-permission settings screen.
  static Future<void> openOverlaySettings() async {
    try {
      await _channel.invokeMethod('openOverlaySettings');
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Starts the floating button foreground service.
  static Future<void> startFloatingButton(Map<String, dynamic> config) async {
    try {
      await _channel.invokeMethod('startFloatingButton', config);
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Stops the floating button foreground service.
  static Future<void> stopFloatingButton() async {
    try {
      await _channel.invokeMethod('stopFloatingButton');
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Signals the accessibility service to begin auto-timestamp scrolling.
  static Future<void> startAutoTimestamp(Map<String, dynamic> config) async {
    try {
      await _channel.invokeMethod('startAutoTimestamp', config);
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Signals the accessibility service to stop auto-timestamp scrolling.
  static Future<void> stopAutoTimestamp() async {
    try {
      await _channel.invokeMethod('stopAutoTimestamp');
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Temporarily pauses auto-scroll monitoring without tearing down services.
  static Future<void> pauseAutoScroll() async {
    try {
      await _channel.invokeMethod('pauseAutoScroll');
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Resumes auto-scroll monitoring after a pause.
  static Future<void> resumeAutoScroll() async {
    try {
      await _channel.invokeMethod('resumeAutoScroll');
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Returns whether the native auto-scroll engine is actively monitoring.
  static Future<bool> isAutoScrollRunning() async {
    try {
      return await _channel.invokeMethod<bool>('isAutoScrollRunning') ?? false;
    } on PlatformException {
      return false;
    } on MissingPluginException {
      return false;
    }
  }

  /// Persists the full settings map on the native side (mirrored prefs).
  static Future<void> saveSettings(Map<String, dynamic> settings) async {
    try {
      await _channel.invokeMethod('saveSettings', settings);
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Scans installed apps and returns the ones AutoScroll is compatible with
  /// (Task 3). Heavy work runs on a native coroutine.
  static Future<List<CompatibleApp>> getCompatibleApps({
    bool includeIcons = true,
  }) async {
    try {
      final List<dynamic>? raw = await _channel.invokeMethod<List<dynamic>>(
        'getCompatibleApps',
        <String, dynamic>{'includeIcons': includeIcons},
      );
      if (raw == null) return <CompatibleApp>[];
      return raw
          .whereType<Map<dynamic, dynamic>>()
          .map(CompatibleApp.fromMap)
          .toList();
    } on PlatformException {
      return <CompatibleApp>[];
    } on MissingPluginException {
      return <CompatibleApp>[];
    }
  }

  /// Saves the user's chosen target packages on the native side.
  static Future<void> setSelectedApps(List<String> packages) async {
    try {
      await _channel.invokeMethod('setSelectedApps', packages);
    } on PlatformException catch (_) {
    } on MissingPluginException catch (_) {}
  }

  /// Reads back the chosen target packages.
  static Future<List<String>> getSelectedApps() async {
    try {
      final List<dynamic>? raw = await _channel.invokeMethod<List<dynamic>>(
        'getSelectedApps',
      );
      return raw?.cast<String>() ?? <String>[];
    } on PlatformException {
      return <String>[];
    } on MissingPluginException {
      return <String>[];
    }
  }
}
