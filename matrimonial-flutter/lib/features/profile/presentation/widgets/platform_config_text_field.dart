import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';
import '../../../platform_config/domain/platform_config_option.dart';
import '../../../platform_config/domain/platform_config_option.helpers.dart';
import '../../../platform_config/providers/platform_config_provider.dart';

/// A free-text field backed by ops-managed suggestions (community, religion,
/// education, profession, mother tongue). The suggestion list is advisory
/// only — matrimonial-api never validates these fields against it, so
/// typing anything not in the list is always accepted.
class PlatformConfigTextField extends ConsumerWidget {
  const PlatformConfigTextField({
    super.key,
    required this.controller,
    required this.category,
    required this.label,
    this.parentController,
    this.validator,
    this.prefixIcon,
    this.autovalidateMode,
  });

  final TextEditingController controller;
  final PlatformConfigCategory category;
  final String label;

  /// When set, only the options under what this field holds are offered: the
  /// state field for a city picker. Empty or unmatched shows every option.
  final TextEditingController? parentController;

  /// Validation of what the field holds, as on the plain text field it replaces.
  final String? Function(String?)? validator;
  final IconData? prefixIcon;
  final AutovalidateMode? autovalidateMode;

  Future<void> _openPicker(BuildContext context, WidgetRef ref) async {
    final options = await ref.read(
      platformConfigOptionsProvider(category).future,
    );
    if (!context.mounted) return;
    final selected = await showModalBottomSheet<String>(
      context: context,
      isScrollControlled: true,
      builder: (context) => _OptionPickerSheet(
        label: label,
        options: optionsUnder(options, parentController?.text),
      ),
    );
    if (selected != null) controller.text = selected;
  }

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    return TextFormField(
      controller: controller,
      validator: validator,
      autovalidateMode: autovalidateMode,
      decoration: InputDecoration(
        labelText: label,
        prefixIcon: prefixIcon == null ? null : Icon(prefixIcon),
        suffixIcon: IconButton(
          icon: const Icon(PhosphorIconsBold.caretDown),
          onPressed: () => _openPicker(context, ref),
        ),
      ),
    );
  }
}

class _OptionPickerSheet extends StatefulWidget {
  const _OptionPickerSheet({required this.label, required this.options});

  final String label;
  final List<PlatformConfigOption> options;

  @override
  State<_OptionPickerSheet> createState() => _OptionPickerSheetState();
}

class _OptionPickerSheetState extends State<_OptionPickerSheet> {
  final _searchController = TextEditingController();
  late List<PlatformConfigOption> _filtered = widget.options;

  void _filter(String query) {
    setState(() {
      _filtered = query.isEmpty
          ? widget.options
          : widget.options
                .where(
                  (o) => o.value.toLowerCase().contains(query.toLowerCase()),
                )
                .toList();
    });
  }

  @override
  void dispose() {
    _searchController.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    return DraggableScrollableSheet(
      initialChildSize: 0.6,
      expand: false,
      builder: (context, scrollController) {
        return Padding(
          padding: const EdgeInsets.fromLTRB(20, 16, 20, 20),
          child: Column(
            crossAxisAlignment: CrossAxisAlignment.stretch,
            children: [
              Text(
                l10n.platformConfigSelectLabel(widget.label),
                style: Theme.of(context).textTheme.titleMedium,
              ),
              const SizedBox(height: 12),
              TextField(
                controller: _searchController,
                onChanged: _filter,
                decoration: InputDecoration(
                  prefixIcon: const Icon(PhosphorIconsBold.magnifyingGlass),
                  hintText: l10n.platformConfigSearchHint,
                ),
              ),
              const SizedBox(height: 8),
              Expanded(
                child: _filtered.isEmpty
                    ? Center(
                        child: Text(
                          l10n.platformConfigNoSuggestions,
                          style: TextStyle(color: palette.textMuted),
                        ),
                      )
                    : ListView.builder(
                        controller: scrollController,
                        itemCount: _filtered.length,
                        itemBuilder: (context, index) {
                          final option = _filtered[index];
                          return ListTile(
                            title: Text(option.value),
                            onTap: () => Navigator.pop(context, option.value),
                          );
                        },
                      ),
              ),
              if (_searchController.text.trim().isNotEmpty)
                PrimaryButtonUseOwnValue(value: _searchController.text.trim()),
            ],
          ),
        );
      },
    );
  }
}

class PrimaryButtonUseOwnValue extends StatelessWidget {
  const PrimaryButtonUseOwnValue({super.key, required this.value});

  final String value;

  @override
  Widget build(BuildContext context) {
    return Padding(
      padding: const EdgeInsets.only(top: 8),
      child: OutlinedButton(
        onPressed: () => Navigator.pop(context, value),
        child: Text(AppLocalizations.of(context).platformConfigUseValue(value)),
      ),
    );
  }
}
