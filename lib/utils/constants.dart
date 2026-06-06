import 'package:flutter/material.dart';

/// Central design-system constants for AutoScroll.
class AppColors {
  AppColors._();

  // Base surfaces — layered for depth (darkest -> lightest).
  static const Color background = Color(0xFF0B0B10);
  static const Color surface = Color(0xFF15151C);
  static const Color card = Color(0xFF1A1A22);
  static const Color cardHigh = Color(0xFF22222C);

  // Brand accent (aligned with the launcher icon's purple -> blue gradient).
  static const Color accent = Color(0xFF6C7BFF);
  static const Color accentPurple = Color(0xFF7C4DFF);
  static const Color accentBlue = Color(0xFF2979FF);

  static const Color text = Color(0xFFF4F5FA);
  static const Color subtext = Color(0xFF8A8A99);
  static const Color success = Color(0xFF4CD07D);
  static const Color error = Color(0xFFF45B5B);
  static const Color border = Color(0xFF27272F);
}

/// Reusable gradients for the brand surfaces (logo tile, primary button, ...).
class AppGradients {
  AppGradients._();

  /// Diagonal purple -> blue, matching the app launcher icon.
  static const LinearGradient brand = LinearGradient(
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
    colors: [AppColors.accentPurple, AppColors.accentBlue],
  );

  /// Subtle top-to-bottom sheen used on cards for a layered feel.
  static const LinearGradient cardSheen = LinearGradient(
    begin: Alignment.topLeft,
    end: Alignment.bottomRight,
    colors: [Color(0xFF20202A), Color(0xFF17171E)],
  );
}

/// Reusable shadows for elevation and accent glow.
class AppShadows {
  AppShadows._();

  static const List<BoxShadow> card = [
    BoxShadow(color: Color(0x40000000), blurRadius: 18, offset: Offset(0, 8)),
  ];

  /// Soft coloured glow under the active primary button.
  static List<BoxShadow> glow(Color color) => [
    BoxShadow(
      color: color.withValues(alpha: 0.45),
      blurRadius: 24,
      spreadRadius: -2,
      offset: const Offset(0, 8),
    ),
  ];
}

class AppRadius {
  AppRadius._();

  static const double card = 18.0;
  static const BorderRadius cardRadius = BorderRadius.all(Radius.circular(18));
}

/// MethodChannel name shared with the native Android side.
class AppChannels {
  AppChannels._();

  static const String autoScroll = 'com.autoscrollapp/autoscroll';
}

/// Target app package identifiers.
class TargetApps {
  TargetApps._();

  static const String youtube = 'com.google.android.youtube';
  static const String instagram = 'com.instagram.android';
  static const String facebook = 'com.facebook.katana';
}

/// SharedPreferences keys (kept in sync with the native side).
class PrefKeys {
  PrefKeys._();

  static const String youtubeEnabled = 'youtubeEnabled';
  static const String instagramEnabled = 'instagramEnabled';
  static const String facebookEnabled = 'facebookEnabled';
  static const String floatingButtonEnabled = 'floatingButtonEnabled';
  static const String autoTimestampEnabled = 'autoTimestampEnabled';
  static const String scrollSpeed = 'scrollSpeed';
  static const String triggerPoint = 'triggerPoint';
  static const String scrollDelay = 'scrollDelay';
  static const String youtubeWatchSeconds = 'youtubeWatchSeconds';
  static const String isRunning = 'isRunning';
}

/// Available speed options.
class SpeedOptions {
  SpeedOptions._();

  static const List<String> values = ['0.5x', '1x', '2x', '3x'];
}

/// Available trigger-point options (percentage).
class TriggerOptions {
  TriggerOptions._();

  static const List<int> values = [90, 95, 100];
}

/// Available scroll delay options (seconds).
class DelayOptions {
  DelayOptions._();

  static const List<int> values = [0, 1, 2, 3];
}

/// Available YouTube watch-time options (seconds). YouTube Shorts expose no
/// readable progress, so each Short is shown for this long before scrolling.
class YoutubeWatchOptions {
  YoutubeWatchOptions._();

  static const List<int> values = [10, 15, 20, 30, 45, 60];
}

/// Scroll mode options.
enum ScrollMode { floatingOnly, autoOnly, both }
