import 'dart:convert';
import 'dart:typed_data';

import 'package:flutter/material.dart';
import 'package:provider/provider.dart';

import '../providers/app_state_provider.dart';
import '../services/native_bridge.dart';
import '../utils/constants.dart';

/// Smart App Selector (Task 3).
///
/// Presented as a modal bottom sheet. Scans installed apps on the native side
/// (coroutine-backed), shows a searchable list split into a "Verified
/// compatible" section and an "Unknown" section with status badges, and lets
/// the user pick which apps AutoScroll should act on.
class SmartAppSelectorSheet extends StatefulWidget {
  const SmartAppSelectorSheet({super.key});

  /// Opens the selector as a draggable modal bottom sheet.
  static Future<void> show(BuildContext context) {
    return showModalBottomSheet<void>(
      context: context,
      isScrollControlled: true,
      backgroundColor: AppColors.background,
      shape: const RoundedRectangleBorder(
        borderRadius: BorderRadius.vertical(top: Radius.circular(24)),
      ),
      builder: (_) => const SmartAppSelectorSheet(),
    );
  }

  @override
  State<SmartAppSelectorSheet> createState() => _SmartAppSelectorSheetState();
}

class _SmartAppSelectorSheetState extends State<SmartAppSelectorSheet> {
  late Future<List<CompatibleApp>> _appsFuture;
  String _query = '';

  @override
  void initState() {
    super.initState();
    _appsFuture = NativeBridge.getCompatibleApps();
  }

  void _refresh() {
    setState(() => _appsFuture = NativeBridge.getCompatibleApps());
  }

  @override
  Widget build(BuildContext context) {
    return DraggableScrollableSheet(
      initialChildSize: 0.85,
      minChildSize: 0.5,
      maxChildSize: 0.95,
      expand: false,
      builder: (context, scrollController) {
        return Column(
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
            _Header(onRefresh: _refresh),
            _SearchBar(onChanged: (v) => setState(() => _query = v.trim())),
            Expanded(
              child: FutureBuilder<List<CompatibleApp>>(
                future: _appsFuture,
                builder: (context, snapshot) {
                  if (snapshot.connectionState != ConnectionState.done) {
                    return const Center(
                      child: CircularProgressIndicator(color: AppColors.accent),
                    );
                  }
                  final apps = _filtered(snapshot.data ?? const []);
                  if (apps.isEmpty) {
                    return const _EmptyState();
                  }
                  return _AppList(
                    apps: apps,
                    scrollController: scrollController,
                  );
                },
              ),
            ),
          ],
        );
      },
    );
  }

  List<CompatibleApp> _filtered(List<CompatibleApp> apps) {
    if (_query.isEmpty) return apps;
    final q = _query.toLowerCase();
    return apps
        .where(
          (a) =>
              a.label.toLowerCase().contains(q) ||
              a.packageName.toLowerCase().contains(q),
        )
        .toList();
  }
}

class _Header extends StatelessWidget {
  const _Header({required this.onRefresh});

  final VoidCallback onRefresh;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 14, 8, 6),
      child: Row(
        children: [
          const Expanded(
            child: Text(
              'Select App',
              style: TextStyle(
                color: AppColors.text,
                fontSize: 22,
                fontWeight: FontWeight.w800,
                letterSpacing: -0.5,
              ),
            ),
          ),
          IconButton(
            onPressed: onRefresh,
            icon: const Icon(Icons.refresh_rounded, color: AppColors.subtext),
            tooltip: 'Rescan apps',
          ),
        ],
      ),
    );
  }
}

class _SearchBar extends StatelessWidget {
  const _SearchBar({required this.onChanged});

  final ValueChanged<String> onChanged;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 4, 20, 12),
      child: TextField(
        onChanged: onChanged,
        style: const TextStyle(color: AppColors.text),
        decoration: InputDecoration(
          hintText: 'Search apps',
          hintStyle: const TextStyle(color: AppColors.subtext),
          prefixIcon: const Icon(
            Icons.search_rounded,
            color: AppColors.subtext,
          ),
          filled: true,
          fillColor: AppColors.card,
          contentPadding: const EdgeInsets.symmetric(vertical: 0),
          border: OutlineInputBorder(
            borderRadius: BorderRadius.circular(14),
            borderSide: const BorderSide(color: AppColors.border),
          ),
          enabledBorder: OutlineInputBorder(
            borderRadius: BorderRadius.circular(14),
            borderSide: const BorderSide(color: AppColors.border),
          ),
          focusedBorder: OutlineInputBorder(
            borderRadius: BorderRadius.circular(14),
            borderSide: const BorderSide(color: AppColors.accent),
          ),
        ),
      ),
    );
  }
}

/// Renders verified and unknown apps under sticky section headers.
class _AppList extends StatelessWidget {
  const _AppList({required this.apps, required this.scrollController});

  final List<CompatibleApp> apps;
  final ScrollController scrollController;

  @override
  Widget build(BuildContext context) {
    final verified = apps.where((a) => a.verified).toList();
    final unknown = apps.where((a) => !a.verified).toList();

    return CustomScrollView(
      controller: scrollController,
      slivers: [
        if (verified.isNotEmpty) ...[
          _StickyHeader(title: 'Verified compatible (${verified.length})'),
          _AppSliver(apps: verified),
        ],
        if (unknown.isNotEmpty) ...[
          _StickyHeader(title: 'Unknown (${unknown.length})'),
          _AppSliver(apps: unknown),
        ],
        const SliverToBoxAdapter(child: SizedBox(height: 24)),
      ],
    );
  }
}

class _AppSliver extends StatelessWidget {
  const _AppSliver({required this.apps});

  final List<CompatibleApp> apps;

  @override
  Widget build(BuildContext context) {
    return SliverList(
      delegate: SliverChildBuilderDelegate(
        (context, index) => _AppTile(app: apps[index]),
        childCount: apps.length,
      ),
    );
  }
}

class _StickyHeader extends StatelessWidget {
  const _StickyHeader({required this.title});

  final String title;

  @override
  Widget build(BuildContext context) {
    return SliverPersistentHeader(
      pinned: true,
      delegate: _HeaderDelegate(title),
    );
  }
}

class _HeaderDelegate extends SliverPersistentHeaderDelegate {
  _HeaderDelegate(this.title);

  final String title;

  @override
  double get minExtent => 40;
  @override
  double get maxExtent => 40;

  @override
  Widget build(
    BuildContext context,
    double shrinkOffset,
    bool overlapsContent,
  ) {
    return Container(
      color: AppColors.background,
      padding: const EdgeInsets.fromLTRB(20, 8, 20, 8),
      alignment: Alignment.centerLeft,
      child: Text(
        title.toUpperCase(),
        style: const TextStyle(
          color: AppColors.subtext,
          fontSize: 12,
          fontWeight: FontWeight.w700,
          letterSpacing: 0.8,
        ),
      ),
    );
  }

  @override
  bool shouldRebuild(covariant _HeaderDelegate oldDelegate) =>
      oldDelegate.title != title;
}

class _AppTile extends StatelessWidget {
  const _AppTile({required this.app});

  final CompatibleApp app;

  @override
  Widget build(BuildContext context) {
    final state = context.watch<AppStateProvider>();
    final bool selected = state.isAppSelected(app.packageName);

    return Padding(
      padding: const EdgeInsets.fromLTRB(20, 0, 20, 10),
      child: Material(
        color: AppColors.card,
        borderRadius: AppRadius.cardRadius,
        child: InkWell(
          borderRadius: AppRadius.cardRadius,
          onTap: () => state.toggleSelectedApp(app.packageName),
          child: Container(
            padding: const EdgeInsets.all(12),
            decoration: BoxDecoration(
              borderRadius: AppRadius.cardRadius,
              border: Border.all(
                color: selected ? AppColors.success : AppColors.border,
                width: selected ? 1.6 : 1,
              ),
            ),
            child: Row(
              children: [
                _AppIconImage(base64Icon: app.iconBase64),
                const SizedBox(width: 12),
                Expanded(
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        app.label,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: AppColors.text,
                          fontSize: 15,
                          fontWeight: FontWeight.w600,
                        ),
                      ),
                      const SizedBox(height: 2),
                      Text(
                        app.packageName,
                        maxLines: 1,
                        overflow: TextOverflow.ellipsis,
                        style: const TextStyle(
                          color: AppColors.subtext,
                          fontSize: 12,
                        ),
                      ),
                    ],
                  ),
                ),
                const SizedBox(width: 8),
                _CompatibilityBadge(verified: app.verified),
                const SizedBox(width: 8),
                Icon(
                  selected
                      ? Icons.check_circle_rounded
                      : Icons.radio_button_unchecked_rounded,
                  color: selected ? AppColors.success : AppColors.subtext,
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}

class _AppIconImage extends StatelessWidget {
  const _AppIconImage({required this.base64Icon});

  final String? base64Icon;

  @override
  Widget build(BuildContext context) {
    Uint8List? bytes;
    if (base64Icon != null && base64Icon!.isNotEmpty) {
      try {
        bytes = base64Decode(base64Icon!);
      } catch (_) {
        bytes = null;
      }
    }
    return Container(
      width: 44,
      height: 44,
      decoration: BoxDecoration(
        color: AppColors.background,
        borderRadius: BorderRadius.circular(10),
      ),
      clipBehavior: Clip.antiAlias,
      child: bytes != null
          ? Image.memory(bytes, fit: BoxFit.cover, gaplessPlayback: true)
          : const Icon(Icons.android_rounded, color: AppColors.subtext),
    );
  }
}

class _CompatibilityBadge extends StatelessWidget {
  const _CompatibilityBadge({required this.verified});

  final bool verified;

  @override
  Widget build(BuildContext context) {
    final Color color = verified ? AppColors.success : AppColors.subtext;
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 8, vertical: 4),
      decoration: BoxDecoration(
        color: color.withValues(alpha: 0.15),
        borderRadius: BorderRadius.circular(20),
      ),
      child: Row(
        mainAxisSize: MainAxisSize.min,
        children: [
          Icon(
            verified ? Icons.verified_rounded : Icons.help_outline_rounded,
            color: color,
            size: 14,
          ),
          const SizedBox(width: 4),
          Text(
            verified ? 'Verified' : 'Unknown',
            style: TextStyle(
              color: color,
              fontSize: 11,
              fontWeight: FontWeight.w600,
            ),
          ),
        ],
      ),
    );
  }
}

class _EmptyState extends StatelessWidget {
  const _EmptyState();

  @override
  Widget build(BuildContext context) {
    return const Center(
      child: Padding(
        padding: EdgeInsets.all(32),
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            Icon(Icons.search_off_rounded, color: AppColors.subtext, size: 48),
            SizedBox(height: 12),
            Text(
              'No compatible apps found.',
              style: TextStyle(color: AppColors.subtext, fontSize: 14),
            ),
          ],
        ),
      ),
    );
  }
}
