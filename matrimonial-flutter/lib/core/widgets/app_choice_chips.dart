import 'package:flutter/material.dart';

/// Tap-to-pick control for a short, fixed list (marital status, diet, ...):
/// every option is visible at once and one tap picks it, where a dropdown needs
/// two taps and hides the choices. Use [AppDropdown] once a list is long enough
/// that scanning or searching it is needed.
///
/// With [allowClear] a tap on the selected chip clears it, for optional fields
/// where "no answer" is a valid state; without it a selection can only change.
class AppChoiceChips<T> extends StatelessWidget {
  const AppChoiceChips({
    super.key,
    required this.items,
    required this.itemLabel,
    required this.onChanged,
    this.value,
    this.labelText,
    this.allowClear = false,
    this.validator,
  });

  final List<T> items;
  final String Function(T item) itemLabel;
  final ValueChanged<T?> onChanged;
  final T? value;
  final String? labelText;
  final bool allowClear;
  final String? Function(T?)? validator;

  /// Chip height: a comfortable touch target (Material asks for 48 logical px).
  static const double chipHeight = 44;

  @override
  Widget build(BuildContext context) {
    return FormField<T>(
      initialValue: value,
      validator: validator,
      // The parent owns the value; rebuild the field when it changes.
      key: ValueKey<Object?>(value),
      builder: (field) {
        final theme = Theme.of(context);
        final scheme = theme.colorScheme;
        return Column(
          crossAxisAlignment: CrossAxisAlignment.start,
          children: [
            if (labelText != null)
              Padding(
                padding: const EdgeInsets.only(bottom: 8),
                child: Text(
                  labelText!,
                  style: theme.textTheme.bodyMedium?.copyWith(
                    color: scheme.onSurfaceVariant,
                  ),
                ),
              ),
            Wrap(
              spacing: 8,
              runSpacing: 8,
              children: [
                for (final item in items)
                  ConstrainedBox(
                    constraints: const BoxConstraints(minHeight: chipHeight),
                    child: ChoiceChip(
                      label: Text(itemLabel(item)),
                      selected: item == value,
                      showCheckmark: false,
                      materialTapTargetSize: MaterialTapTargetSize.padded,
                      onSelected: (_) {
                        final next = item == value && allowClear ? null : item;
                        field.didChange(next);
                        onChanged(next);
                      },
                    ),
                  ),
              ],
            ),
            if (field.hasError)
              Padding(
                padding: const EdgeInsets.only(top: 6),
                child: Text(
                  field.errorText!,
                  style: theme.textTheme.bodySmall?.copyWith(
                    color: scheme.error,
                  ),
                ),
              ),
          ],
        );
      },
    );
  }
}
