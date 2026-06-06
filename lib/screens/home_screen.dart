import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../providers/app_state_provider.dart';
import '../utils/constants.dart';
import '../widgets/animated_entrance.dart';
import '../widgets/live_status_panel.dart';
import '../widgets/spring_scale.dart';
import '../widgets/toggle_card.dart';
import 'settings_screen.dart';

/// Main dashboard: title + status badge, the two function cards, active app
/// icons, and the big START / STOP button.
class HomeScreen extends StatelessWidget {
  const HomeScreen({super.key});

  @override
  Widget build(BuildContext context) {
    final AppStateProvider state = context.watch<AppStateProvider>();

    return SafeArea(
      child: SingleChildScrollView(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 24),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            _Header(isRunning: state.isRunning),
            const SizedBox(height: 24),

            // Function cards.
            const AnimatedEntrance(
              delay: Duration(milliseconds: 60),
              child: _FloatingButtonCardSlot(),
            ),
            const SizedBox(height: 14),
            const AnimatedEntrance(
              delay: Duration(milliseconds: 120),
              child: _AutoTimestampCardSlot(),
            ),

            const SizedBox(height: 28),
            const AnimatedEntrance(
              delay: Duration(milliseconds: 180),
              child: Text(
                'Active Apps',
                style: TextStyle(
                  color: AppColors.text,
                  fontSize: 16,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ),
            const SizedBox(height: 14),
            AnimatedEntrance(
              delay: const Duration(milliseconds: 240),
              child: _ActiveAppsRow(state: state),
            ),

            const SizedBox(height: 32),
            AnimatedEntrance(
              delay: const Duration(milliseconds: 300),
              child: _StartStopButton(state: state),
            ),
          ],
        ),
      ),
    );
  }
}

/// Reads the provider itself so it can sit inside a `const` AnimatedEntrance.
class _FloatingButtonCardSlot extends StatelessWidget {
  const _FloatingButtonCardSlot();

  @override
  Widget build(BuildContext context) {
    final state = context.watch<AppStateProvider>();
    return ToggleCard(
      icon: Icons.touch_app_rounded,
      title: 'Floating Button',
      description:
          'Draggable bubble on top of every app. Tap to scroll next, '
          'double-tap for previous, long-press for speed.',
      value: state.floatingButtonEnabled,
      onChanged: (_) => state.toggleFloatingButton(),
    );
  }
}

class _AutoTimestampCardSlot extends StatelessWidget {
  const _AutoTimestampCardSlot();

  @override
  Widget build(BuildContext context) {
    final state = context.watch<AppStateProvider>();
    return ToggleCard(
      icon: Icons.timer_rounded,
      title: 'Auto Timestamp',
      description:
          'Tracks real playback progress and scrolls to the next reel '
          'only after the current one genuinely finishes.',
      value: state.autoTimestampEnabled,
      onChanged: (_) => state.toggleAutoTimestamp(),
    );
  }
}

class _Header extends StatelessWidget {
  const _Header({required this.isRunning});

  final bool isRunning;

  @override
  Widget build(BuildContext context) {
    return Row(
      mainAxisAlignment: MainAxisAlignment.spaceBetween,
      children: [
        Row(
          children: [
            Container(
              width: 46,
              height: 46,
              decoration: BoxDecoration(
                gradient: AppGradients.brand,
                borderRadius: BorderRadius.circular(14),
                boxShadow: AppShadows.glow(AppColors.accentPurple),
              ),
              child: const Icon(
                Icons.keyboard_double_arrow_up_rounded,
                color: Colors.white,
                size: 26,
              ),
            ),
            const SizedBox(width: 13),
            Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              mainAxisSize: MainAxisSize.min,
              children: const [
                Text(
                  'AutoScroll',
                  style: TextStyle(
                    color: AppColors.text,
                    fontSize: 24,
                    fontWeight: FontWeight.w800,
                    letterSpacing: -0.5,
                    height: 1.05,
                  ),
                ),
                Text(
                  'Reels & Shorts on autopilot',
                  style: TextStyle(
                    color: AppColors.subtext,
                    fontSize: 12,
                    fontWeight: FontWeight.w500,
                  ),
                ),
              ],
            ),
          ],
        ),
        Row(
          children: [
            _SettingsButton(),
            const SizedBox(width: 6),
            _StatusBadge(isRunning: isRunning),
          ],
        ),
      ],
    );
  }
}

/// Opens settings as a modal bottom sheet (Task 1).
class _SettingsButton extends StatelessWidget {
  @override
  Widget build(BuildContext context) {
    return IconButton(
      onPressed: () => SettingsScreen.showSheet(context),
      icon: const Icon(Icons.tune_rounded, color: AppColors.subtext),
      tooltip: 'Settings',
    );
  }
}

class _StatusBadge extends StatelessWidget {
  const _StatusBadge({required this.isRunning});

  final bool isRunning;

  @override
  Widget build(BuildContext context) {
    final Color color = isRunning ? AppColors.success : AppColors.subtext;
    return AnimatedContainer(
      duration: const Duration(milliseconds: 250),
      padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 7),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: color.withValues(alpha: 0.5)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 8,
            height: 8,
            decoration: BoxDecoration(color: color, shape: BoxShape.circle),
          ),
          const SizedBox(width: 7),
          Text(
            isRunning ? 'Running' : 'Idle',
            style: TextStyle(
              color: color,
              fontSize: 13,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}

class _ActiveAppsRow extends StatelessWidget {
  const _ActiveAppsRow({required this.state});

  final AppStateProvider state;

  @override
  Widget build(BuildContext context) {
    return Row(
      children: [
        _AppIcon(
          icon: Icons.play_arrow_rounded,
          color: const Color(0xFFFF0000),
          label: 'YouTube',
          active: state.youtubeEnabled,
        ),
        const SizedBox(width: 14),
        _AppIcon(
          icon: Icons.camera_alt_rounded,
          color: const Color(0xFFE1306C),
          label: 'Instagram',
          active: state.instagramEnabled,
        ),
        const SizedBox(width: 14),
        _AppIcon(
          icon: Icons.facebook_rounded,
          color: const Color(0xFF1877F2),
          label: 'Facebook',
          active: state.facebookEnabled,
        ),
      ],
    );
  }
}

class _AppIcon extends StatelessWidget {
  const _AppIcon({
    required this.icon,
    required this.color,
    required this.label,
    required this.active,
  });

  final IconData icon;
  final Color color;
  final String label;
  final bool active;

  @override
  Widget build(BuildContext context) {
    return Expanded(
      child: AnimatedOpacity(
        duration: const Duration(milliseconds: 250),
        opacity: active ? 1.0 : 0.45,
        child: AnimatedContainer(
          duration: const Duration(milliseconds: 250),
          padding: const EdgeInsets.symmetric(vertical: 16),
          decoration: BoxDecoration(
            color: AppColors.card,
            borderRadius: AppRadius.cardRadius,
            border: Border.all(
              color: active ? color : AppColors.border,
              width: active ? 1.6 : 1,
            ),
            boxShadow: active
                ? [
                    BoxShadow(
                      color: color.withValues(alpha: 0.25),
                      blurRadius: 16,
                      spreadRadius: -4,
                      offset: const Offset(0, 6),
                    ),
                  ]
                : null,
          ),
          child: Column(
            children: [
              Container(
                width: 46,
                height: 46,
                decoration: BoxDecoration(
                  color: color.withValues(alpha: active ? 0.18 : 0.10),
                  shape: BoxShape.circle,
                ),
                child: Icon(icon, color: color, size: 26),
              ),
              const SizedBox(height: 10),
              Text(
                label,
                style: TextStyle(
                  color: active ? AppColors.text : AppColors.subtext,
                  fontSize: 12,
                  fontWeight: FontWeight.w600,
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}

class _StartStopButton extends StatelessWidget {
  const _StartStopButton({required this.state});

  final AppStateProvider state;

  @override
  Widget build(BuildContext context) {
    final bool running = state.isRunning;
    final bool enabled = running || state.canStart;

    return Column(
      children: [
        SizedBox(
          width: double.infinity,
          height: 64,
          child: SpringScale(
            onTap: () async {
              // Always responsive: if requirements aren't met, explain why
              // instead of being a dead button.
              if (!enabled) {
                ScaffoldMessenger.of(context).showSnackBar(
                  SnackBar(
                    content: Text(_hintText(state)),
                    backgroundColor: AppColors.card,
                    behavior: SnackBarBehavior.floating,
                  ),
                );
                return;
              }
              await state.toggleRunning();
              if (!context.mounted) return;
              ScaffoldMessenger.of(context).showSnackBar(
                SnackBar(
                  content: Text(
                    state.isRunning
                        ? 'AutoScroll started'
                        : 'AutoScroll stopped',
                  ),
                  backgroundColor: AppColors.card,
                  behavior: SnackBarBehavior.floating,
                ),
              );
            },
            // IgnorePointer: SpringScale owns the tap + spring; the button is
            // purely visual but still renders its enabled/disabled styling.
            child: IgnorePointer(
              child: AnimatedContainer(
                duration: const Duration(milliseconds: 250),
                curve: Curves.easeInOut,
                decoration: BoxDecoration(
                  gradient: !enabled
                      ? null
                      : (running
                            ? const LinearGradient(
                                begin: Alignment.topLeft,
                                end: Alignment.bottomRight,
                                colors: [Color(0xFFF45B5B), Color(0xFFD13A6A)],
                              )
                            : AppGradients.brand),
                  color: enabled ? null : AppColors.border,
                  borderRadius: BorderRadius.circular(18),
                  boxShadow: !enabled
                      ? null
                      : AppShadows.glow(
                          running ? AppColors.error : AppColors.accentPurple,
                        ),
                ),
                child: Row(
                  mainAxisAlignment: MainAxisAlignment.center,
                  children: [
                    Icon(
                      running ? Icons.stop_rounded : Icons.play_arrow_rounded,
                      size: 28,
                      color: enabled ? Colors.white : AppColors.subtext,
                    ),
                    const SizedBox(width: 10),
                    Text(
                      running ? 'STOP' : 'START',
                      style: TextStyle(
                        fontSize: 20,
                        fontWeight: FontWeight.w800,
                        letterSpacing: 1,
                        color: enabled ? Colors.white : AppColors.subtext,
                      ),
                    ),
                  ],
                ),
              ),
            ),
          ),
        ),
        if (!enabled) ...[
          const SizedBox(height: 12),
          Text(
            _hintText(state),
            textAlign: TextAlign.center,
            style: const TextStyle(color: AppColors.subtext, fontSize: 13),
          ),
        ],
        if (running) ...[
          const SizedBox(height: 16),
          LiveStatusPanel(paused: state.isPaused, apps: _monitoredApps(state)),
        ],
        if (running && state.autoTimestampEnabled) ...[
          const SizedBox(height: 14),
          SizedBox(
            width: double.infinity,
            height: 52,
            child: OutlinedButton(
              onPressed: () => state.togglePause(),
              style: OutlinedButton.styleFrom(
                foregroundColor: AppColors.text,
                side: const BorderSide(color: AppColors.border),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(16),
                ),
              ),
              child: Row(
                mainAxisAlignment: MainAxisAlignment.center,
                children: [
                  Icon(
                    state.isPaused
                        ? Icons.play_arrow_rounded
                        : Icons.pause_rounded,
                    size: 22,
                  ),
                  const SizedBox(width: 8),
                  Text(
                    state.isPaused ? 'RESUME' : 'PAUSE',
                    style: const TextStyle(
                      fontSize: 15,
                      fontWeight: FontWeight.w700,
                      letterSpacing: 0.5,
                    ),
                  ),
                ],
              ),
            ),
          ),
        ],
      ],
    );
  }

  String _hintText(AppStateProvider state) {
    if (!state.anyFunctionEnabled) {
      return 'Enable a function above to get started.';
    }
    if (!state.anyAppEnabled) {
      return 'Select at least one target app in the Apps tab.';
    }
    if (!state.permissionsSatisfied) {
      return 'Grant the required permissions in the Permissions tab.';
    }
    return '';
  }

  /// Builds the list of currently-enabled target apps for the live panel.
  List<LiveApp> _monitoredApps(AppStateProvider state) {
    return [
      if (state.youtubeEnabled)
        const LiveApp(
          icon: Icons.play_arrow_rounded,
          color: Color(0xFFFF0000),
          label: 'YouTube',
        ),
      if (state.instagramEnabled)
        const LiveApp(
          icon: Icons.camera_alt_rounded,
          color: Color(0xFFE1306C),
          label: 'Instagram',
        ),
      if (state.facebookEnabled)
        const LiveApp(
          icon: Icons.facebook_rounded,
          color: Color(0xFF1877F2),
          label: 'Facebook',
        ),
    ];
  }
}
