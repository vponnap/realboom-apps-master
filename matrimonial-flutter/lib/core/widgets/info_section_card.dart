import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../theme/app_theme.dart';

/// Rotating accent palette for [InfoTile] icon badges — picked
/// deterministically from the icon itself so every call site gets visual
/// variety "for free" (matching a premium social-app bio grid, e.g.
/// Instagram/LinkedIn's colorful detail icons) without touching every
/// existing `InfoTile(...)` call across My Profile / View Profile.
const _accentPalette = [
  AppColors.kumkum,
  Color(0xFF3F6FA8),
  Color(0xFF3A8A4E),
  AppColors.haldi,
  Color(0xFF8F6FD6),
  Color(0xFFC96A8A),
];

Color _accentFor(IconData icon) =>
    _accentPalette[icon.codePoint % _accentPalette.length];

/// A titled card grouping related profile fields — used on both "My
/// Profile" and "View Profile" so plain label/value text rows don't sit
/// directly on the page background looking like an unstyled form dump.
/// Lays its [InfoTile] children out as a two-column fact grid (a plain
/// widget like [Text] — used for the free-form "About" section — still
/// gets its own full-width row).
class InfoSectionCard extends StatefulWidget {
  const InfoSectionCard({
    super.key,
    required this.title,
    required this.icon,
    required this.children,
    this.collapsible = true,
    this.previewCount = 2,
    this.onEdit,
  });

  final String title;
  final IconData icon;
  final List<Widget> children;

  /// Whether the card opens showing only [previewCount] facts, with the rest
  /// behind a tap. A profile has six sections and thirty-odd facts; showing all
  /// of it at once turns the screen into a wall you scroll past rather than
  /// read. Set false where a section is short enough that hiding anything would
  /// just add a click.
  final bool collapsible;

  /// How many visible facts to show before collapsing the rest.
  final int previewCount;

  /// Shows a pencil in the header. Null on a read-only card (someone else's
  /// profile), which is why this is opt-in rather than always present.
  final VoidCallback? onEdit;

  @override
  State<InfoSectionCard> createState() => _InfoSectionCardState();
}

class _InfoSectionCardState extends State<InfoSectionCard> {
  bool _expanded = false;

  String get title => widget.title;
  IconData get icon => widget.icon;
  List<Widget> get children => widget.children;

  /// Only the children that will actually draw. [InfoTile] renders nothing for
  /// a null value, so counting the raw list would collapse a section whose
  /// "hidden" facts are all empty anyway — and would show a card with a title
  /// and blank space when every fact is unset.
  List<Widget> get _visibleChildren => children
      .where(
        (child) => child is! InfoTile || (child.value?.isNotEmpty ?? false),
      )
      .toList();

  @override
  Widget build(BuildContext context) {
    final visible = _visibleChildren;
    if (visible.isEmpty) return const SizedBox.shrink();

    final canCollapse =
        widget.collapsible && visible.length > widget.previewCount;
    final shown = canCollapse && !_expanded
        ? visible.take(widget.previewCount).toList()
        : visible;
    final hiddenCount = visible.length - shown.length;
    final palette = context.palette;
    return Container(
      margin: const EdgeInsets.only(bottom: 16),
      padding: const EdgeInsets.all(18),
      decoration: BoxDecoration(
        color: palette.card,
        borderRadius: BorderRadius.circular(20),
        border: Border.all(color: palette.border),
        boxShadow: AppElevation.card(palette.textPrimary),
      ),
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          // The whole header is the toggle, not just the chevron — a 16px
          // target at the end of a row is a miss waiting to happen.
          GestureDetector(
            behavior: HitTestBehavior.opaque,
            onTap: canCollapse
                ? () => setState(() => _expanded = !_expanded)
                : null,
            child: Row(
              children: [
                Icon(icon, size: 18, color: palette.kumkum),
                const SizedBox(width: 8),
                Expanded(
                  child: Text(
                    title,
                    style: Theme.of(context).textTheme.titleSmall,
                  ),
                ),
                if (widget.onEdit != null)
                  GestureDetector(
                    onTap: widget.onEdit,
                    behavior: HitTestBehavior.opaque,
                    child: Padding(
                      padding: const EdgeInsets.symmetric(
                        horizontal: 6,
                        vertical: 2,
                      ),
                      child: Icon(
                        PhosphorIconsBold.pencilSimple,
                        size: 15,
                        color: palette.kumkum,
                      ),
                    ),
                  ),
                if (canCollapse) ...[
                  if (!_expanded)
                    Text(
                      '+$hiddenCount',
                      style: TextStyle(
                        fontSize: 12,
                        fontWeight: FontWeight.w700,
                        color: palette.textMuted,
                      ),
                    ),
                  const SizedBox(width: 6),
                  AnimatedRotation(
                    turns: _expanded ? 0.25 : 0,
                    duration: const Duration(milliseconds: 180),
                    child: Icon(
                      PhosphorIconsBold.caretRight,
                      size: 16,
                      color: palette.textMuted,
                    ),
                  ),
                ],
              ],
            ),
          ),
          const SizedBox(height: 16),
          Wrap(
            spacing: 16,
            runSpacing: 16,
            children: [
              for (final child in shown)
                if (child is InfoTile)
                  SizedBox(width: _tileWidth(context), child: child)
                else
                  SizedBox(
                    width: MediaQuery.of(context).size.width,
                    child: child,
                  ),
            ],
          ),
        ],
      ),
    );
  }

  double _tileWidth(BuildContext context) {
    // Card inset (20 padding * 2 outer + 18 padding * 2 inner) roughly
    // accounted for by the caller's own page padding — a fixed two-column
    // split reads cleanly on phone widths without measuring the real
    // constraint via LayoutBuilder for what's a purely cosmetic grid.
    final screenWidth = MediaQuery.of(context).size.width;
    return (screenWidth - 20 * 2 - 18 * 2 - 16) / 2;
  }
}

/// One icon-badged label/value fact inside an [InfoSectionCard]. Returns
/// an empty widget for a null/blank value so callers can list every
/// possible field unconditionally.
class InfoTile extends StatelessWidget {
  const InfoTile({
    super.key,
    required this.icon,
    required this.label,
    this.value,
  });

  final IconData icon;
  final String label;
  final String? value;

  @override
  Widget build(BuildContext context) {
    if (value == null || value!.isEmpty) return const SizedBox.shrink();
    final palette = context.palette;
    final accent = _accentFor(icon);
    return Row(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Container(
          width: 36,
          height: 36,
          decoration: BoxDecoration(
            color: accent.withValues(alpha: 0.12),
            borderRadius: BorderRadius.circular(11),
          ),
          alignment: Alignment.center,
          child: Icon(icon, size: 18, color: accent),
        ),
        const SizedBox(width: 10),
        Expanded(
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                label,
                maxLines: 1,
                overflow: TextOverflow.ellipsis,
                style: TextStyle(
                  fontSize: 11,
                  fontWeight: FontWeight.w600,
                  letterSpacing: AppTypography.eyebrowLetterSpacing,
                  color: palette.textMuted,
                ),
              ),
              const SizedBox(height: 2),
              Text(
                value!,
                maxLines: 2,
                overflow: TextOverflow.ellipsis,
                style: const TextStyle(fontWeight: FontWeight.w700),
              ),
            ],
          ),
        ),
      ],
    );
  }
}
