import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../providers/app_state_provider.dart';
import '../utils/constants.dart';
import '../widgets/speed_selector.dart';

/// Configuration screen: scroll mode, speed, trigger point and scroll delay.
/// Every change is auto-saved through the provider.
class SettingsScreen extends StatelessWidget {
  const SettingsScreen({super.key});

  /// Presents the settings as a modal bottom sheet (Task 1) — an alternative
  /// to the Settings tab, so settings can be reached without leaving Home.
  static Future<void> showSheet(BuildContext context) {
    return showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.background,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (_) => FractionallySizedBox(
        heightFactor: 0.88,
        child: Column(
          children: [
            const SizedBox(height: 12),
            Container(
              width: 40,
              height: 4,
              decoration: BoxDecoration(
                color: AppColors.border,
                borderRadius: BorderRadius.circular(2),
              ),
            ),
            const Expanded(child: SettingsScreen()),
          ],
        ),
      ),
    );
  }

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
              'Settings',
              style: TextStyle(
                color: AppColors.text,
                fontSize: 24,
                fontWeight: FontWeight.w800,
                letterSpacing: -0.5,
              ),
            ),
            const SizedBox(height: 24),

            _Section(
              title: 'Scroll Mode',
              child: SegmentedSelector<ScrollMode>(
                options: const [
                  ScrollMode.floatingOnly,
                  ScrollMode.autoOnly,
                  ScrollMode.both,
                ],
                selected: state.scrollMode,
                onSelected: state.setScrollMode,
                labelBuilder: (mode) {
                  switch (mode) {
                    case ScrollMode.floatingOnly:
                      return 'Floating';
                    case ScrollMode.autoOnly:
                      return 'Auto';
                    case ScrollMode.both:
                      return 'Both';
                  }
                },
              ),
            ),

            _Section(
              title: 'Speed',
              subtitle: 'Swipe gesture speed used while scrolling.',
              child: SpeedSelector(
                selected: state.scrollSpeed,
                onSelected: state.setScrollSpeed,
              ),
            ),

            _Section(
              title: 'Completion Point',
              subtitle:
                  'Scroll once real playback reaches this point. 100% waits '
                  'for the reel to genuinely finish.',
              child: SegmentedSelector<int>(
                options: TriggerOptions.values,
                selected: state.triggerPoint,
                onSelected: state.setTriggerPoint,
                labelBuilder: (value) => '$value%',
              ),
            ),

            _Section(
              title: 'Scroll Delay',
              subtitle: 'Optional pause after completion before the next reel.',
              child: SegmentedSelector<int>(
                options: DelayOptions.values,
                selected: state.scrollDelay,
                onSelected: state.setScrollDelay,
                labelBuilder: (value) => '${value}s',
              ),
            ),

            const SizedBox(height: 8),
            Row(
              children: const [
                Icon(Icons.save_rounded, color: AppColors.success, size: 18),
                SizedBox(width: 8),
                Text(
                  'All changes are saved automatically.',
                  style: TextStyle(color: AppColors.subtext, fontSize: 13),
                ),
              ],
            ),
          ],
        ),
      ),
    );
  }
}

class _Section extends StatelessWidget {
  const _Section({required this.title, required this.child, this.subtitle});

  final String title;
  final String? subtitle;
  final Widget child;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(bottom: 24),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(
            title,
            style: const TextStyle(
              color: AppColors.text,
              fontSize: 16,
              fontWeight: FontWeight.w700,
            ),
          ),
          if (subtitle != null) ...[
            const SizedBox(height: 4),
            Text(
              subtitle!,
              style: const TextStyle(color: AppColors.subtext, fontSize: 13),
            ),
          ],
          const SizedBox(height: 12),
          Container(
            width: double.infinity,
            padding: const EdgeInsets.all(14),
            decoration: BoxDecoration(
              color: AppColors.card,
              borderRadius: AppRadius.cardRadius,
              border: Border.all(color: AppColors.border),
            ),
            child: child,
          ),
        ],
      ),
    );
  }
}
