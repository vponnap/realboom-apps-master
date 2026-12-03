import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/util/error_message.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../platform_config/domain/platform_config_option.dart';
import '../../../platform_config/domain/platform_config_option.helpers.dart';
import '../../../platform_config/providers/platform_config_provider.dart';
import 'platform_config_multi_picker.dart';

/// A labeled text field that turns each submitted entry into a removable
/// chip — used for the multi-value partner-preference fields (preferred
/// communities/locations/education/professions), which are plain
/// `List<String>` on the API. Anything typed is accepted; with [categories] the
/// field also opens the ops-managed lists (the same ones the sign-up form and
/// search use) in a searchable multi-select.
class TagInputField extends ConsumerStatefulWidget {
  const TagInputField({
    super.key,
    required this.label,
    required this.values,
    required this.onChanged,
    this.categories = const [],
  });

  final String label;
  final List<String> values;
  final ValueChanged<List<String>> onChanged;

  /// Reference lists to pick from, merged in this order (a "location" field
  /// offers states then cities). Empty keeps it a typing-only field.
  final List<PlatformConfigCategory> categories;

  @override
  ConsumerState<TagInputField> createState() => _TagInputFieldState();
}

class _TagInputFieldState extends ConsumerState<TagInputField> {
  final _controller = TextEditingController();

  void _add(String value) {
    final trimmed = value.trim();
    _controller.clear();
    if (trimmed.isEmpty || widget.values.contains(trimmed)) return;
    widget.onChanged([...widget.values, trimmed]);
  }

  Future<void> _openPicker() async {
    try {
      final lists = [
        for (final category in widget.categories)
          await ref.read(platformConfigOptionsProvider(category).future),
      ];
      if (!mounted) return;
      final picked = await showMultiOptionPicker(
        context,
        label: widget.label,
        options: mergedValues(lists),
        selected: widget.values,
      );
      if (picked != null) widget.onChanged(picked);
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context)
          .showSnackBar(SnackBar(content: Text(friendlyErrorMessage(e))));
    }
  }

  void _remove(String value) {
    widget.onChanged(widget.values.where((v) => v != value).toList());
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        TextField(
          controller: _controller,
          decoration: InputDecoration(
            labelText: widget.label,
            hintText: AppLocalizations.of(context).tagInputHint,
            suffixIcon: widget.categories.isEmpty
                ? null
                : IconButton(
                    icon: const Icon(PhosphorIconsBold.caretDown),
                    onPressed: _openPicker,
                  ),
          ),
          onSubmitted: _add,
        ),
        if (widget.values.isNotEmpty) ...[
          const SizedBox(height: 10),
          Wrap(
            spacing: 8,
            runSpacing: 8,
            children: [
              for (final value in widget.values)
                Chip(
                  label: Text(value),
                  backgroundColor: palette.pasupuSoft,
                  labelStyle: TextStyle(color: palette.kumkum),
                  deleteIcon: const Icon(PhosphorIconsBold.x, size: 16),
                  onDeleted: () => _remove(value),
                ),
            ],
          ),
        ],
      ],
    );
  }
}
