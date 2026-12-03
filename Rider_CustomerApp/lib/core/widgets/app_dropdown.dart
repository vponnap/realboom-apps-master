import 'package:animated_custom_dropdown/custom_dropdown.dart';
import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../theme/app_theme.dart';

/// Branded wrapper around [CustomDropdown] so every option picker in the
/// app shares one premium, theme-aware look instead of each screen relying
/// on the plain platform [DropdownButtonFormField] — matches the same
/// widget introduced in the MatriMoni app, adapted to this app's palette
/// and pill-rounded [AppRadius.input].
class AppDropdown<T> extends StatelessWidget {
  const AppDropdown({
    super.key,
    required this.items,
    required this.itemLabel,
    required this.onChanged,
    this.value,
    this.labelText,
    this.hintText,
    this.prefixIcon,
    this.validator,
    this.enableSearch = false,
    this.canClearSelection = false,
  });

  final List<T> items;
  final String Function(T item) itemLabel;
  final ValueChanged<T?> onChanged;
  final T? value;
  final String? labelText;
  final String? hintText;
  final IconData? prefixIcon;
  final String? Function(T?)? validator;

  /// Adds a filter field above the list — worth enabling once a list gets
  /// long enough that scanning it beats scrolling, off by default for
  /// short fixed lists.
  final bool enableSearch;

  /// Shows a clear (x) affordance once a value is picked, resetting back to
  /// no selection.
  final bool canClearSelection;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final textTheme = Theme.of(context).textTheme;

    Widget itemText(T item) => Text(
          itemLabel(item),
          style: textTheme.bodyMedium?.copyWith(color: palette.textPrimary),
        );

    final decoration = CustomDropdownDecoration(
      closedFillColor: palette.card,
      expandedFillColor: palette.card,
      closedBorder: Border.all(color: palette.border),
      closedBorderRadius: AppRadius.input,
      expandedBorder: Border.all(color: palette.primary),
      expandedBorderRadius: AppRadius.input,
      closedErrorBorder: Border.all(color: palette.error),
      closedErrorBorderRadius: AppRadius.input,
      hintStyle: textTheme.bodyMedium?.copyWith(color: palette.textMuted),
      labelStyle: textTheme.bodyMedium?.copyWith(color: palette.textSecondary),
      floatingLabelStyle: textTheme.bodyMedium?.copyWith(color: palette.primary),
      headerStyle: textTheme.bodyMedium?.copyWith(color: palette.textPrimary),
      listItemStyle: textTheme.bodyMedium,
      errorStyle: textTheme.bodySmall?.copyWith(color: palette.error),
      prefixIcon: prefixIcon == null
          ? null
          : Icon(prefixIcon, color: palette.textSecondary, size: 20),
      closedSuffixIcon: Icon(
        PhosphorIconsBold.caretDown,
        size: 18,
        color: palette.textSecondary,
      ),
      expandedSuffixIcon: Icon(
        PhosphorIconsBold.caretUp,
        size: 18,
        color: palette.primary,
      ),
    );

    return enableSearch
        ? CustomDropdown<T>.search(
            items: items,
            initialItem: value,
            hintText: hintText ?? labelText,
            labelText: labelText,
            decoration: decoration,
            validator: validator,
            onChanged: onChanged,
            headerBuilder: (context, item, enabled) => itemText(item),
            listItemBuilder: (context, item, isSelected, onItemSelect) =>
                itemText(item),
          )
        : CustomDropdown<T>(
            items: items,
            initialItem: value,
            hintText: hintText ?? labelText,
            labelText: labelText,
            decoration: decoration,
            validator: validator,
            canClearSelection: canClearSelection,
            onChanged: onChanged,
            headerBuilder: (context, item, enabled) => itemText(item),
            listItemBuilder: (context, item, isSelected, onItemSelect) =>
                itemText(item),
          );
  }
}
