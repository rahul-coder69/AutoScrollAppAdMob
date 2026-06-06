import 'dart:async';

import 'package:flutter/material.dart';

import '../utils/constants.dart';

/// One monitored app shown as a chip inside the live panel.
class LiveApp {
  const LiveApp({required this.icon, required this.color, required this.label});

  final IconData icon;
  final Color color;
  final String label;
}

/// A live "session" panel shown beneath the START button while AutoScroll is
/// running. It conveys real-time activity with:
///  - a pulsing status dot (green = live, amber = paused),
///  - a real session timer that counts up from when monitoring began,
///  - an animated equalizer that "scans" while live and freezes when paused,
///  - chips for the apps currently being watched.
class LiveStatusPanel extends StatefulWidget {
  const LiveStatusPanel({super.key, required this.apps, required this.paused});

  final List<LiveApp> apps;
  final bool paused;

  @override
  State<LiveStatusPanel> createState() => _LiveStatusPanelState();
}

class _LiveStatusPanelState extends State<LiveStatusPanel>
    with SingleTickerProviderStateMixin {
  late final AnimationController _anim;
  Timer? _timer;
  int _seconds = 0;

  @override
  void initState() {
    super.initState();
    _anim = AnimationController(
      vsync: this,
      duration: const Duration(milliseconds: 1100),
    )..repeat(reverse: true);
    _startTimer();
  }

  void _startTimer() {
    _timer = Timer.periodic(const Duration(seconds: 1), (_) {
      if (!mounted) return;
      // Session time keeps counting while running; it does not advance while
      // paused so it reflects genuine active monitoring time.
      if (!widget.paused) setState(() => _seconds++);
    });
  }

  @override
  void didUpdateWidget(covariant LiveStatusPanel oldWidget) {
    super.didUpdateWidget(oldWidget);
    if (widget.paused && _anim.isAnimating) {
      _anim.stop();
    } else if (!widget.paused && !_anim.isAnimating) {
      _anim.repeat(reverse: true);
    }
  }

  @override
  void dispose() {
    _timer?.cancel();
    _anim.dispose();
    super.dispose();
  }

  String get _formatted {
    final int h = _seconds ~/ 3600;
    final int m = (_seconds % 3600) ~/ 60;
    final int s = _seconds % 60;
    final String mm = m.toString().padLeft(2, '0');
    final String ss = s.toString().padLeft(2, '0');
    return h > 0 ? '$h:$mm:$ss' : '$mm:$ss';
  }

  @override
  Widget build(BuildContext context) {
    final bool paused = widget.paused;
    final Color statusColor = paused
        ? const Color(0xFFFFB020)
        : AppColors.success;

    return Container(
      padding: const EdgeInsets.fromLTRB(16, 14, 16, 16),
      decoration: BoxDecoration(
        gradient: AppGradients.cardSheen,
        borderRadius: AppRadius.cardRadius,
        border: Border.all(color: statusColor.withValues(alpha: 0.45)),
        boxShadow: [
          BoxShadow(
            color: statusColor.withValues(alpha: 0.18),
            blurRadius: 20,
            spreadRadius: -6,
            offset: const Offset(0, 8),
          ),
        ],
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              _PulsingDot(color: statusColor, anim: _anim),
              const SizedBox(width: 8),
              Text(
                paused ? 'PAUSED' : 'LIVE',
                style: TextStyle(
                  color: statusColor,
                  fontSize: 13,
                  fontWeight: FontWeight.w800,
                  letterSpacing: 1.2,
                ),
              ),
              const SizedBox(width: 8),
              Text(
                paused ? '· monitoring held' : '· watching playback',
                style: const TextStyle(
                  color: AppColors.subtext,
                  fontSize: 12,
                  fontWeight: FontWeight.w500,
                ),
              ),
              const Spacer(),
              Icon(Icons.schedule_rounded, size: 14, color: AppColors.subtext),
              const SizedBox(width: 5),
              Text(
                _formatted,
                style: const TextStyle(
                  color: AppColors.text,
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                  fontFeatures: [FontFeature.tabularFigures()],
                ),
              ),
            ],
          ),
          const SizedBox(height: 14),
          Row(
            children: [
              _Equalizer(anim: _anim, color: statusColor, paused: paused),
              const SizedBox(width: 14),
              Expanded(
                child: Wrap(
                  spacing: 8,
                  runSpacing: 8,
                  children: [
                    if (widget.apps.isEmpty)
                      const Text(
                        'No apps selected',
                        style: TextStyle(
                          color: AppColors.subtext,
                          fontSize: 12,
                        ),
                      )
                    else
                      for (final app in widget.apps) _AppChip(app: app),
                  ],
                ),
              ),
            ],
          ),
        ],
      ),
    );
  }
}

class _PulsingDot extends StatelessWidget {
  const _PulsingDot({required this.color, required this.anim});

  final Color color;
  final Animation<double> anim;

  @override
  Widget build(BuildContext context) {
    return AnimatedBuilder(
      animation: anim,
      builder: (context, _) {
        final double t = anim.value;
        return SizedBox(
          width: 14,
          height: 14,
          child: Stack(
            alignment: Alignment.center,
            children: [
              // Expanding halo.
              Container(
                width: 6 + t * 8,
                height: 6 + t * 8,
                decoration: BoxDecoration(
                  color: color.withValues(alpha: (1 - t) * 0.5),
                  shape: BoxShape.circle,
                ),
              ),
              Container(
                width: 8,
                height: 8,
                decoration: BoxDecoration(color: color, shape: BoxShape.circle),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _Equalizer extends StatelessWidget {
  const _Equalizer({
    required this.anim,
    required this.color,
    required this.paused,
  });

  final Animation<double> anim;
  final Color color;
  final bool paused;

  @override
  Widget build(BuildContext context) {
    // Phase offsets give each bar an independent rhythm.
    const List<double> phases = [0.0, 0.35, 0.7, 0.15, 0.5];
    return SizedBox(
      width: 46,
      height: 26,
      child: AnimatedBuilder(
        animation: anim,
        builder: (context, _) {
          return Row(
            crossAxisAlignment: CrossAxisAlignment.end,
            mainAxisAlignment: MainAxisAlignment.spaceBetween,
            children: [for (final phase in phases) _bar(_heightFor(phase))],
          );
        },
      ),
    );
  }

  double _heightFor(double phase) {
    if (paused) return 6;
    final double v = (anim.value + phase) % 1.0;
    // Triangle wave 0->1->0 for a bouncing feel.
    final double tri = v < 0.5 ? v * 2 : (1 - v) * 2;
    return 6 + tri * 18;
  }

  Widget _bar(double height) {
    return Container(
      width: 5,
      height: height,
      decoration: BoxDecoration(
        color: color.withValues(alpha: paused ? 0.4 : 0.9),
        borderRadius: BorderRadius.circular(3),
      ),
    );
  }
}

class _AppChip extends StatelessWidget {
  const _AppChip({required this.app});

  final LiveApp app;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 6),
      decoration: BoxDecoration(
        color: app.color.withValues(alpha: 0.14),
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: app.color.withValues(alpha: 0.4)),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(app.icon, color: app.color, size: 14),
          const SizedBox(width: 6),
          Text(
            app.label,
            style: const TextStyle(
              color: AppColors.text,
              fontSize: 12,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}
