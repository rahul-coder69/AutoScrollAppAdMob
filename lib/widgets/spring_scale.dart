import 'package:flutter/material.dart';
import 'package:flutter/physics.dart';

/// Wraps a child with a spring-physics press effect (Task 1).
///
/// On press the child scales down; on release it springs back using a
/// [SpringSimulation] — the Flutter-native counterpart of AndroidX
/// DynamicAnimation's SpringAnimation. Use it around buttons and tappable
/// cards for a tactile, physical feel.
class SpringScale extends StatefulWidget {
  const SpringScale({
    super.key,
    required this.child,
    this.onTap,
    this.pressedScale = 0.94,
  });

  final Widget child;
  final VoidCallback? onTap;
  final double pressedScale;

  @override
  State<SpringScale> createState() => _SpringScaleState();
}

class _SpringScaleState extends State<SpringScale>
    with SingleTickerProviderStateMixin {
  late final AnimationController _controller;

  // Spring tuned for a snappy, slightly bouncy release.
  static const SpringDescription _spring = SpringDescription(
    mass: 1,
    stiffness: 520,
    damping: 20,
  );

  @override
  void initState() {
    super.initState();
    _controller = AnimationController.unbounded(vsync: this, value: 1.0);
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _press() {
    _controller.animateTo(
      widget.pressedScale,
      duration: const Duration(milliseconds: 90),
      curve: Curves.easeOut,
    );
  }

  void _release() {
    // Spring back to rest scale from the current velocity.
    final sim = SpringSimulation(_spring, _controller.value, 1.0, 0);
    _controller.animateWith(sim);
  }

  @override
  Widget build(BuildContext context) {
    return GestureDetector(
      // Opaque so the whole area is tappable, even over transparent regions.
      behavior: HitTestBehavior.opaque,
      onTapDown: widget.onTap == null ? null : (_) => _press(),
      onTapUp: widget.onTap == null ? null : (_) => _release(),
      onTapCancel: widget.onTap == null ? null : _release,
      onTap: widget.onTap,
      child: AnimatedBuilder(
        animation: _controller,
        builder: (context, child) =>
            Transform.scale(scale: _controller.value, child: child),
        child: widget.child,
      ),
    );
  }
}
