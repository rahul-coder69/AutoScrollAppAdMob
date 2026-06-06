import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../providers/app_state_provider.dart';
import '../services/native_bridge.dart';
import '../utils/constants.dart';
import '../widgets/permission_item.dart';

/// Guides the user through granting the permissions AutoScroll needs.
class PermissionsScreen extends StatefulWidget {
  const PermissionsScreen({super.key});

  @override
  State<PermissionsScreen> createState() => _PermissionsScreenState();
}

class _PermissionsScreenState extends State<PermissionsScreen> {
  @override
  void initState() {
    super.initState();
    WidgetsBinding.instance.addPostFrameCallback((_) {
      if (mounted) context.read<AppStateProvider>().refreshPermissions();
    });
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
            Row(
              mainAxisAlignment: MainAxisAlignment.spaceBetween,
              children: [
                const Text(
                  'Permissions',
                  style: TextStyle(
                    color: AppColors.text,
                    fontSize: 24,
                    fontWeight: FontWeight.w800,
                    letterSpacing: -0.5,
                  ),
                ),
                IconButton(
                  onPressed: () => state.refreshPermissions(),
                  icon: const Icon(
                    Icons.refresh_rounded,
                    color: AppColors.subtext,
                  ),
                  tooltip: 'Refresh status',
                ),
              ],
            ),
            const SizedBox(height: 6),
            const Text(
              'AutoScroll needs these permissions to control reels on top of '
              'other apps.',
              style: TextStyle(color: AppColors.subtext, fontSize: 14),
            ),
            const SizedBox(height: 24),

            PermissionItem(
              icon: Icons.accessibility_new_rounded,
              title: 'Accessibility Service',
              description:
                  'Lets AutoScroll read the video progress bar and perform '
                  'swipe gestures for the Auto Timestamp function.',
              granted: state.accessibilityGranted,
              buttonLabel: 'Open accessibility settings',
              onPressed: () => NativeBridge.openAccessibilitySettings(),
            ),
            const SizedBox(height: 14),

            PermissionItem(
              icon: Icons.layers_rounded,
              title: 'Draw Over Apps',
              description:
                  'Allows the floating button to stay on top of YouTube, '
                  'Instagram and Facebook.',
              granted: state.overlayGranted,
              buttonLabel: 'Open overlay settings',
              onPressed: () => NativeBridge.openOverlaySettings(),
            ),
            const SizedBox(height: 14),

            const PermissionItem(
              icon: Icons.notifications_active_rounded,
              title: 'Foreground Service',
              description:
                  'Keeps AutoScroll alive while it runs in the background. '
                  'Granted automatically with the app install.',
              granted: true,
              autoGranted: true,
            ),

            const SizedBox(height: 28),
            _AllSetButton(state: state),
          ],
        ),
      ),
    );
  }
}

class _AllSetButton extends StatelessWidget {
  const _AllSetButton({required this.state});

  final AppStateProvider state;

  @override
  Widget build(BuildContext context) {
    final bool ready = state.allPermissionsGranted;
    return SizedBox(
      width: double.infinity,
      height: 56,
      child: ElevatedButton(
        onPressed: ready
            ? () {
                ScaffoldMessenger.of(context).showSnackBar(
                  const SnackBar(
                    content: Text('All permissions granted. You are set.'),
                    backgroundColor: AppColors.card,
                    behavior: SnackBarBehavior.floating,
                  ),
                );
              }
            : null,
        style: ElevatedButton.styleFrom(
          backgroundColor: AppColors.success,
          disabledBackgroundColor: AppColors.border,
          foregroundColor: AppColors.text,
          disabledForegroundColor: AppColors.subtext,
          elevation: 0,
          shape: RoundedRectangleBorder(
            borderRadius: BorderRadius.circular(16),
          ),
        ),
        child: Row(
          mainAxisAlignment: MainAxisAlignment.center,
          children: [
            Icon(
              ready ? Icons.check_circle_rounded : Icons.lock_outline_rounded,
            ),
            const SizedBox(width: 10),
            Text(
              ready ? 'All Set' : 'Grant all permissions to continue',
              style: const TextStyle(fontSize: 16, fontWeight: FontWeight.w700),
            ),
          ],
        ),
      ),
    );
  }
}
