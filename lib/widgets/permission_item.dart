import 'package:flutter/material.dart';

import '../utils/constants.dart';

/// A card describing a single permission, its current status, and an optional
/// action button to open the relevant system settings screen.
class PermissionItem extends StatelessWidget {
  const PermissionItem({
    super.key,
    required this.icon,
    required this.title,
    required this.description,
    required this.granted,
    this.buttonLabel,
    this.onPressed,
    this.autoGranted = false,
  });

  final IconData icon;
  final String title;
  final String description;
  final bool granted;
  final String? buttonLabel;
  final VoidCallback? onPressed;

  /// When true, shows an "auto granted" style with no action button.
  final bool autoGranted;

  @override
  Widget build(BuildContext context) {
    final Color statusColor = granted ? AppColors.success : AppColors.error;
    final String statusText = granted
        ? (autoGranted ? 'Auto granted' : 'Granted')
        : 'Not granted';

    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        gradient: AppGradients.cardSheen,
        borderRadius: AppRadius.cardRadius,
        border: Border.all(
          color: granted ? AppColors.success : AppColors.border,
          width: granted ? 1.6 : 1,
        ),
        boxShadow: AppShadows.card,
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Row(
            children: [
              Container(
                width: 46,
                height: 46,
                decoration: BoxDecoration(
                  color: statusColor.withValues(alpha: 0.15),
                  borderRadius: BorderRadius.circular(12),
                ),
                child: Icon(icon, color: statusColor, size: 24),
              ),
              const SizedBox(width: 14),
              Expanded(
                child: Text(
                  title,
                  style: const TextStyle(
                    color: AppColors.text,
                    fontSize: 16,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
              _StatusBadge(text: statusText, color: statusColor),
            ],
          ),
          const SizedBox(height: 12),
          Text(
            description,
            style: const TextStyle(
              color: AppColors.subtext,
              fontSize: 13,
              height: 1.35,
            ),
          ),
          if (!autoGranted && buttonLabel != null) ...[
            const SizedBox(height: 14),
            SizedBox(
              width: double.infinity,
              child: ElevatedButton(
                onPressed: onPressed,
                style: ElevatedButton.styleFrom(
                  backgroundColor: granted
                      ? AppColors.border
                      : AppColors.accent,
                  foregroundColor: AppColors.text,
                  elevation: 0,
                  padding: const EdgeInsets.symmetric(vertical: 14),
                  shape: RoundedRectangleBorder(
                    borderRadius: BorderRadius.circular(12),
                  ),
                ),
                child: Text(
                  granted ? 'Open settings' : buttonLabel!,
                  style: const TextStyle(
                    fontSize: 14,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ),
          ],
        ],
      ),
    );
  }
}

class _StatusBadge extends StatelessWidget {
  const _StatusBadge({required this.text, required this.color});

  final String text;
  final Color color;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 10, vertical: 5),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(20),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Container(
            width: 8,
            height: 8,
            decoration: BoxDecoration(color: color, shape: BoxShape.circle),
          ),
          const SizedBox(width: 6),
          Text(
            text,
            style: TextStyle(
              color: color,
              fontSize: 12,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}
