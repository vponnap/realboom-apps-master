import 'dart:async';

import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../data/home_highlights_repository.dart';
import '../../home_constants.dart';

/// Horizontally scrolling promotion cards (server banners, else the built-in ones). Moves on by itself every
/// [HomeHighlightConfig.autoScrollInterval] while the home page is on top; a touch pauses it until the finger lifts,
/// and it never moves by itself when the system asks for reduced motion.
class HomeHighlightsStrip extends ConsumerStatefulWidget {
  const HomeHighlightsStrip({super.key, required this.onOpen});

  /// Opens a card's in-app route.
  final ValueChanged<String> onOpen;

  @override
  ConsumerState<HomeHighlightsStrip> createState() => _HomeHighlightsStripState();
}

class _HomeHighlightsStripState extends ConsumerState<HomeHighlightsStrip> {
  final _pages = PageController(viewportFraction: HomeLayout.highlightViewport);
  Timer? _timer;
  bool _touching = false;
  int _count = 0;

  @override
  void initState() {
    super.initState();
    _timer = Timer.periodic(HomeHighlightConfig.autoScrollInterval, (_) => _advance());
  }

  @override
  void dispose() {
    _timer?.cancel();
    _pages.dispose();
    super.dispose();
  }

  void _advance() {
    if (!mounted || _touching || _count < 2 || !_pages.hasClients) return;
    if (MediaQuery.maybeDisableAnimationsOf(context) ?? false) return;
    if (!(ModalRoute.of(context)?.isCurrent ?? true)) return;
    final current = (_pages.page ?? 0).round();
    _pages.animateToPage((current + 1) % _count, duration: HomeHighlightConfig.pageAnimation, curve: Curves.easeInOut);
  }

  @override
  Widget build(BuildContext context) {
    final highlights = ref.watch(homeHighlightsProvider).valueOrNull ?? const <HomeHighlight>[];
    _count = highlights.length;
    if (highlights.isEmpty) return const SizedBox.shrink();
    final palette = context.palette;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.stretch,
      children: [
        Text(HomeStrings.highlights,
            style: TextStyle(fontSize: 13, fontWeight: FontWeight.w800, color: palette.textSecondary)),
        const SizedBox(height: 8),
        Listener(
          onPointerDown: (_) => _touching = true,
          onPointerUp: (_) => _touching = false,
          onPointerCancel: (_) => _touching = false,
          child: SizedBox(
            height: HomeLayout.highlightHeight,
            child: PageView.builder(
              key: const ValueKey('home-highlights'),
              controller: _pages,
              padEnds: false,
              itemCount: highlights.length,
              itemBuilder: (context, index) => Padding(
                padding: const EdgeInsets.only(right: 10),
                child: _HighlightCard(
                  index: index,
                  highlight: highlights[index],
                  onTap: highlights[index].route == null ? null : () => widget.onOpen(highlights[index].route!),
                ),
              ),
            ),
          ),
        ),
      ],
    );
  }
}

class _HighlightCard extends StatelessWidget {
  const _HighlightCard({required this.index, required this.highlight, this.onTap});

  final int index;
  final HomeHighlight highlight;
  final VoidCallback? onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final icon = Container(
      width: 52,
      height: 52,
      decoration: BoxDecoration(color: palette.textOnPrimary.withValues(alpha: 0.18), shape: BoxShape.circle),
      child: Icon(highlight.icon, color: palette.textOnPrimary, size: 28),
    );
    return Material(
      key: ValueKey('home-highlight-$index'),
      borderRadius: BorderRadius.circular(18),
      clipBehavior: Clip.antiAlias,
      child: Ink(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            colors: [palette.primary, palette.primaryDark],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
        ),
        child: InkWell(
          onTap: onTap,
          child: Padding(
            padding: const EdgeInsets.all(14),
            child: Row(
              children: [
                Expanded(
                  child: Column(
                    mainAxisAlignment: MainAxisAlignment.center,
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      Text(
                        highlight.title,
                        maxLines: 2,
                        overflow: TextOverflow.ellipsis,
                        style: TextStyle(fontSize: 15, fontWeight: FontWeight.w800, color: palette.textOnPrimary),
                      ),
                      if (highlight.subtitle != null) ...[
                        const SizedBox(height: 4),
                        Text(
                          highlight.subtitle!,
                          maxLines: 1,
                          overflow: TextOverflow.ellipsis,
                          style: TextStyle(fontSize: 12, color: palette.textOnPrimary.withValues(alpha: 0.85)),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(width: 12),
                if (highlight.imageUrl != null)
                  ClipRRect(
                    borderRadius: BorderRadius.circular(12),
                    child: Image.network(
                      highlight.imageUrl!,
                      width: 72,
                      height: 72,
                      fit: BoxFit.cover,
                      errorBuilder: (_, __, ___) => icon,
                    ),
                  )
                else
                  icon,
              ],
            ),
          ),
        ),
      ),
    );
  }
}
