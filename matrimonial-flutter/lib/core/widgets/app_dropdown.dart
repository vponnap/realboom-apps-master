import 'package:animated_custom_dropdown/custom_dropdown.dart';
import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../theme/app_radius.dart';

/// Branded wrapper around [CustomDropdown] so every option picker in the
/// app (marital status, diet, body type, ...) shares one premium,
/// theme-aware look instead of each screen hand-rolling decoration —
/// mirrors [AppInputTheme]'s colors/radius so it sits visually consistent
/// next to ordinary [TextFormField]s on the same form.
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
  /// long enough that scanning it beats scrolling (e.g. profession/education
  /// pickers), off by default for short fixed enum lists.
  final bool enableSearch;

  /// Shows a clear (x) affordance once a value is picked, resetting back to
  /// no selection — for optional "Any" style search filters, where `null`
  /// itself is the meaningful state rather than one of the listed [items].
  final bool canClearSelection;

  @override
  Widget build(BuildContext context) {
    final colorScheme = Theme.of(context).colorScheme;
    final textTheme = Theme.of(context).textTheme;

    Widget itemText(T item) => Text(
      itemLabel(item),
      style: textTheme.bodyMedium?.copyWith(color: colorScheme.onSurface),
    );

    final decoration = CustomDropdownDecoration(
      closedFillColor: colorScheme.surface,
      expandedFillColor: colorScheme.surface,
      closedBorder: Border.all(color: colorScheme.outline),
      closedBorderRadius: AppRadius.input,
      expandedBorder: Border.all(color: colorScheme.primary),
      expandedBorderRadius: AppRadius.input,
      closedErrorBorder: Border.all(color: colorScheme.error),
      closedErrorBorderRadius: AppRadius.input,
      hintStyle: textTheme.bodyMedium?.copyWith(
        color: colorScheme.onSurfaceVariant,
      ),
      labelStyle: textTheme.bodyMedium?.copyWith(
        color: colorScheme.onSurfaceVariant,
      ),
      floatingLabelStyle: textTheme.bodyMedium?.copyWith(
        color: colorScheme.primary,
      ),
      headerStyle: textTheme.bodyMedium?.copyWith(color: colorScheme.onSurface),
      listItemStyle: textTheme.bodyMedium,
      errorStyle: textTheme.bodySmall?.copyWith(color: colorScheme.error),
      prefixIcon: prefixIcon == null
          ? null
          : Icon(prefixIcon, color: colorScheme.onSurfaceVariant, size: 20),
      closedSuffixIcon: Icon(
        PhosphorIconsBold.caretDown,
        size: 18,
        color: colorScheme.onSurfaceVariant,
      ),
      expandedSuffixIcon: Icon(
        PhosphorIconsBold.caretUp,
        size: 18,
        color: colorScheme.primary,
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
