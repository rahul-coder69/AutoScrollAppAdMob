import 'package:flutter/material.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../services/native_bridge.dart';
import '../utils/constants.dart';

/// Central application state. Holds the user's selections, persists them to
/// [SharedPreferences], and mirrors them to the native layer.
class AppStateProvider extends ChangeNotifier {
  // Target apps.
  bool youtubeEnabled = false;
  bool instagramEnabled = false;
  bool facebookEnabled = false;

  // Functions.
  bool floatingButtonEnabled = false;
  bool autoTimestampEnabled = false;

  // Settings.
  String scrollSpeed = '1x';
  int triggerPoint = 95;
  int scrollDelay = 1;
  int youtubeWatchSeconds = 15;

  // Smart App Selector (Task 3): extra target packages chosen by the user.
  Set<String> selectedApps = <String>{};

  // Permissions.
  bool accessibilityGranted = false;
  bool overlayGranted = false;

  // Runtime.
  bool isRunning = false;
  bool isPaused = false;

  // ---------------------------------------------------------------------------
  // Derived state
  // ---------------------------------------------------------------------------

  bool get anyAppEnabled =>
      youtubeEnabled || instagramEnabled || facebookEnabled;

  bool get anyFunctionEnabled => floatingButtonEnabled || autoTimestampEnabled;

  /// Whether every permission required for the currently-enabled functions has
  /// been granted.
  bool get permissionsSatisfied {
    final bool overlayOk = !floatingButtonEnabled || overlayGranted;
    final bool accessibilityOk = !autoTimestampEnabled || accessibilityGranted;
    return overlayOk && accessibilityOk;
  }

  bool get allPermissionsGranted => accessibilityGranted && overlayGranted;

  /// Whether the START button can be pressed.
  bool get canStart =>
      anyAppEnabled && anyFunctionEnabled && permissionsSatisfied;

  /// The effective scroll mode based on which functions are enabled.
  ScrollMode get scrollMode {
    if (floatingButtonEnabled && autoTimestampEnabled) return ScrollMode.both;
    if (autoTimestampEnabled) return ScrollMode.autoOnly;
    return ScrollMode.floatingOnly;
  }

  /// List of currently enabled target package names.
  List<String> get enabledPackages {
    final List<String> packages = [];
    if (youtubeEnabled) packages.add(TargetApps.youtube);
    if (instagramEnabled) packages.add(TargetApps.instagram);
    if (facebookEnabled) packages.add(TargetApps.facebook);
    return packages;
  }

  // ---------------------------------------------------------------------------
  // Toggles
  // ---------------------------------------------------------------------------

  void toggleYoutube() {
    youtubeEnabled = !youtubeEnabled;
    saveToPrefs();
    notifyListeners();
  }

  void toggleInstagram() {
    instagramEnabled = !instagramEnabled;
    saveToPrefs();
    notifyListeners();
  }

  void toggleFacebook() {
    facebookEnabled = !facebookEnabled;
    saveToPrefs();
    notifyListeners();
  }

  void toggleFloatingButton() {
    floatingButtonEnabled = !floatingButtonEnabled;
    saveToPrefs();
    notifyListeners();
  }

  void toggleAutoTimestamp() {
    autoTimestampEnabled = !autoTimestampEnabled;
    saveToPrefs();
    notifyListeners();
  }

  void setScrollMode(ScrollMode mode) {
    switch (mode) {
      case ScrollMode.floatingOnly:
        floatingButtonEnabled = true;
        autoTimestampEnabled = false;
        break;
      case ScrollMode.autoOnly:
        floatingButtonEnabled = false;
        autoTimestampEnabled = true;
        break;
      case ScrollMode.both:
        floatingButtonEnabled = true;
        autoTimestampEnabled = true;
        break;
    }
    saveToPrefs();
    notifyListeners();
  }

  // ---------------------------------------------------------------------------
  // Setters
  // ---------------------------------------------------------------------------

  void setScrollSpeed(String speed) {
    scrollSpeed = speed;
    saveToPrefs();
    notifyListeners();
  }

  void setTriggerPoint(int point) {
    triggerPoint = point;
    saveToPrefs();
    notifyListeners();
  }

  void setScrollDelay(int delay) {
    scrollDelay = delay;
    saveToPrefs();
    notifyListeners();
  }

  void setYoutubeWatchSeconds(int seconds) {
    youtubeWatchSeconds = seconds;
    saveToPrefs();
    notifyListeners();
  }

  void setIsRunning(bool value) {
    isRunning = value;
    saveToPrefs();
    notifyListeners();
  }

  void setAccessibilityGranted(bool value) {
    if (accessibilityGranted == value) return;
    accessibilityGranted = value;
    notifyListeners();
  }

  void setOverlayGranted(bool value) {
    if (overlayGranted == value) return;
    overlayGranted = value;
    notifyListeners();
  }

  // ---------------------------------------------------------------------------
  // Persistence
  // ---------------------------------------------------------------------------

  Future<void> loadFromPrefs() async {
    final SharedPreferences prefs = await SharedPreferences.getInstance();
    youtubeEnabled = prefs.getBool(PrefKeys.youtubeEnabled) ?? false;
    instagramEnabled = prefs.getBool(PrefKeys.instagramEnabled) ?? false;
    facebookEnabled = prefs.getBool(PrefKeys.facebookEnabled) ?? false;
    floatingButtonEnabled =
        prefs.getBool(PrefKeys.floatingButtonEnabled) ?? false;
    autoTimestampEnabled =
        prefs.getBool(PrefKeys.autoTimestampEnabled) ?? false;
    scrollSpeed = prefs.getString(PrefKeys.scrollSpeed) ?? '1x';
    triggerPoint = prefs.getInt(PrefKeys.triggerPoint) ?? 95;
    scrollDelay = prefs.getInt(PrefKeys.scrollDelay) ?? 1;
    youtubeWatchSeconds = prefs.getInt(PrefKeys.youtubeWatchSeconds) ?? 15;
    isRunning = prefs.getBool(PrefKeys.isRunning) ?? false;
    selectedApps = (await NativeBridge.getSelectedApps()).toSet();
    notifyListeners();
  }

  // ---------------------------------------------------------------------------
  // Smart App Selector (Task 3)
  // ---------------------------------------------------------------------------

  bool isAppSelected(String packageName) => selectedApps.contains(packageName);

  /// Adds or removes a package from the chosen target apps and mirrors the new
  /// set to the native side so the accessibility service picks it up.
  Future<void> toggleSelectedApp(String packageName) async {
    if (selectedApps.contains(packageName)) {
      selectedApps.remove(packageName);
    } else {
      selectedApps.add(packageName);
    }
    await NativeBridge.setSelectedApps(selectedApps.toList());
    notifyListeners();
  }

  Future<void> saveToPrefs() async {
    final SharedPreferences prefs = await SharedPreferences.getInstance();
    await prefs.setBool(PrefKeys.youtubeEnabled, youtubeEnabled);
    await prefs.setBool(PrefKeys.instagramEnabled, instagramEnabled);
    await prefs.setBool(PrefKeys.facebookEnabled, facebookEnabled);
    await prefs.setBool(PrefKeys.floatingButtonEnabled, floatingButtonEnabled);
    await prefs.setBool(PrefKeys.autoTimestampEnabled, autoTimestampEnabled);
    await prefs.setString(PrefKeys.scrollSpeed, scrollSpeed);
    await prefs.setInt(PrefKeys.triggerPoint, triggerPoint);
    await prefs.setInt(PrefKeys.scrollDelay, scrollDelay);
    await prefs.setInt(PrefKeys.youtubeWatchSeconds, youtubeWatchSeconds);
    await prefs.setBool(PrefKeys.isRunning, isRunning);

    // Mirror settings to the native side so services can read them.
    await NativeBridge.saveSettings(toConfigMap());
  }

  /// Builds the configuration map shared with native services.
  Map<String, dynamic> toConfigMap() {
    return <String, dynamic>{
      'youtubeEnabled': youtubeEnabled,
      'instagramEnabled': instagramEnabled,
      'facebookEnabled': facebookEnabled,
      'floatingButtonEnabled': floatingButtonEnabled,
      'autoTimestampEnabled': autoTimestampEnabled,
      'scrollSpeed': scrollSpeed,
      'triggerPoint': triggerPoint,
      'scrollDelay': scrollDelay,
      'youtubeWatchSeconds': youtubeWatchSeconds,
      'isRunning': isRunning,
      'enabledPackages': enabledPackages,
    };
  }

  // ---------------------------------------------------------------------------
  // Permission refresh
  // ---------------------------------------------------------------------------

  /// Re-queries the native layer for the current permission status.
  Future<void> refreshPermissions() async {
    final bool accessibility = await NativeBridge.isAccessibilityEnabled();
    final bool overlay = await NativeBridge.isOverlayPermissionGranted();
    bool changed = false;
    if (accessibility != accessibilityGranted) {
      accessibilityGranted = accessibility;
      changed = true;
    }
    if (overlay != overlayGranted) {
      overlayGranted = overlay;
      changed = true;
    }
    if (changed) notifyListeners();
  }

  // ---------------------------------------------------------------------------
  // Start / Stop orchestration
  // ---------------------------------------------------------------------------

  /// Starts the enabled functions on the native side.
  Future<void> start() async {
    final Map<String, dynamic> config = toConfigMap();

    if (floatingButtonEnabled) {
      await NativeBridge.startFloatingButton(config);
    }
    if (autoTimestampEnabled) {
      await NativeBridge.startAutoTimestamp(config);
    }
    isPaused = false;
    setIsRunning(true);
  }

  /// Stops all running functions on the native side.
  Future<void> stop() async {
    await NativeBridge.stopFloatingButton();
    await NativeBridge.stopAutoTimestamp();
    isPaused = false;
    setIsRunning(false);
  }

  /// Toggles the running state.
  Future<void> toggleRunning() async {
    if (isRunning) {
      await stop();
    } else {
      await start();
    }
  }

  /// Pauses or resumes monitoring without tearing down the services.
  Future<void> togglePause() async {
    if (!isRunning) return;
    if (isPaused) {
      await NativeBridge.resumeAutoScroll();
      isPaused = false;
    } else {
      await NativeBridge.pauseAutoScroll();
      isPaused = true;
    }
    notifyListeners();
  }
}
