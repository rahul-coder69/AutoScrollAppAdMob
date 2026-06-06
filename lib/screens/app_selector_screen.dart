import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../providers/app_state_provider.dart';
import '../utils/constants.dart';
import '../widgets/animated_entrance.dart';
import '../widgets/app_card.dart';

/// Lets the user choose which target apps AutoScroll should act on. Selections
/// are persisted to SharedPreferences by the provider.
class AppSelectorScreen extends StatelessWidget {
  const AppSelectorScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final AppStateProvider state = context.watch<AppStateProvider>();

    return SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            const Text(
              'Select Target Apps',
              style: TextStyle(
                color: AppColors.text,
                fontSize: 24,
                fontWeight: FontWeight.w800,
                letterSpacing: -0.5,
              ),
            ),
            const SizedBox(height: 6),
            const Text(
              'Choose where AutoScroll should work. Tap a card to toggle it.',
              style: TextStyle(color: AppColors.subtext, fontSize: 14),
            ),
            const SizedBox(height: 24),
            AnimatedEntrance(
              delay: const Duration(milliseconds: 60),
              child: AppCard(
                icon: Icons.play_arrow_rounded,
                iconColor: const Color(0xFFFF0000),
                name: 'YouTube Shorts',
                subtitle: 'com.google.android.youtube',
                enabled: state.youtubeEnabled,
                onChanged: (_) => state.toggleYoutube(),
              ),
            ),
            const SizedBox(height: 14),
            AnimatedEntrance(
              delay: const Duration(milliseconds: 120),
              child: AppCard(
                icon: Icons.camera_alt_rounded,
                iconColor: const Color(0xFFE1306C),
                name: 'Instagram Reels',
                subtitle: 'com.instagram.android',
                enabled: state.instagramEnabled,
                onChanged: (_) => state.toggleInstagram(),
              ),
            ),
            const SizedBox(height: 14),
            AnimatedEntrance(
              delay: const Duration(milliseconds: 180),
              child: AppCard(
                icon: Icons.facebook_rounded,
                iconColor: const Color(0xFF1877F2),
                name: 'Facebook Reels',
                subtitle: 'com.facebook.katana',
                enabled: state.facebookEnabled,
                onChanged: (_) => state.toggleFacebook(),
              ),
            ),
            const SizedBox(height: 24),
            _SelectionSummary(count: state.enabledPackages.length),
          ],
        ),
      ),
    );
  }
}

class _SelectionSummary extends StatelessWidget {
  const _SelectionSummary({required this.count});

  final int count;

  @override
  Widget build(BuildContext context) {
    final bool any = count > 0;
    return Container(
      width: double.infinity,
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        color: AppColors.card,
        borderRadius: AppRadius.cardRadius,
        border: Border.all(color: AppColors.border),
      ),
      child: Row(
        children: [
          Icon(
            any ? Icons.check_circle_rounded : Icons.info_outline_rounded,
            color: any ? AppColors.success : AppColors.subtext,
          ),
          const SizedBox(width: 12),
          Expanded(
            child: Text(
              any
                  ? '$count app${count == 1 ? '' : 's'} selected and saved.'
                  : 'No apps selected yet.',
              style: const TextStyle(color: AppColors.subtext, fontSize: 14),
            ),
          ),
        ],
      ),
    );
  }
}
