import 'package:flutter/material.dart';
import 'package:phosphoricons_flutter/phosphoricons_flutter.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../l10n/generated/app_localizations.dart';

/// Bottom sheet to pick any number of [options], with a search box. Returns the
/// chosen values when Done is tapped, or null when the sheet is dismissed.
Future<List<String>?> showMultiOptionPicker(
  BuildContext context, {
  required String label,
  required List<String> options,
  required List<String> selected,
}) {
  return showModalBottomSheet<List<String>>(
    context: context,
    isScrollControlled: true,
    builder: (_) =>
        _MultiOptionSheet(label: label, options: options, selected: selected),
  );
}

/// The values to hand back: the picked options in list order, then any value
/// that was chosen earlier but is not in [options] (typed by hand).
List<String> pickedInListOrder(List<String> options, Set<String> chosen) => [
  for (final option in options)
    if (chosen.contains(option)) option,
  for (final value in chosen)
    if (!options.contains(value)) value,
];

class _MultiOptionSheet extends StatefulWidget {
  const _MultiOptionSheet({
    required this.label,
    required this.options,
    required this.selected,
  });

  final String label;
  final List<String> options;
  final List<String> selected;

  @override
  State<_MultiOptionSheet> createState() => _MultiOptionSheetState();
}

class _MultiOptionSheetState extends State<_MultiOptionSheet> {
  late final Set<String> _chosen = {...widget.selected};
  String _query = '';

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final l10n = AppLocalizations.of(context);
    final needle = _query.trim().toLowerCase();
    final visible = needle.isEmpty
        ? widget.options
        : widget.options
              .where((o) => o.toLowerCase().contains(needle))
              .toList();

    return DraggableScrollableSheet(
      initialChildSize: 0.7,
      expand: false,
      builder: (context, scrollController) => Padding(
        padding: const EdgeInsets.fromLTRB(20, 16, 20, 12),
        child: Column(
          crossAxisAlignment: CrossAxisAlignment.stretch,
          children: [
            Text(
              l10n.platformConfigSelectLabel(widget.label),
              style: Theme.of(context).textTheme.titleMedium,
            ),
            const SizedBox(height: 12),
            TextField(
              onChanged: (v) => setState(() => _query = v),
              decoration: InputDecoration(
                prefixIcon: const Icon(PhosphorIconsBold.magnifyingGlass),
                hintText: l10n.platformConfigSearchHint,
              ),
            ),
            const SizedBox(height: 8),
            Expanded(
              child: visible.isEmpty
                  ? Center(
                      child: Text(
                        l10n.platformConfigNoSuggestions,
                        style: TextStyle(color: palette.textMuted),
                      ),
                    )
                  : ListView.builder(
                      controller: scrollController,
                      itemCount: visible.length,
                      itemBuilder: (context, index) {
                        final value = visible[index];
                        return CheckboxListTile(
                          value: _chosen.contains(value),
                          title: Text(value),
                          controlAffinity: ListTileControlAffinity.leading,
                          onChanged: (on) => setState(() {
                            if (on == true) {
                              _chosen.add(value);
                            } else {
                              _chosen.remove(value);
                            }
                          }),
                        );
                      },
                    ),
            ),
            const SizedBox(height: 8),
            FilledButton(
              onPressed: () => Navigator.pop(
                context,
                pickedInListOrder(widget.options, _chosen),
              ),
              child: Text(l10n.commonDone),
            ),
          ],
        ),
      ),
    );
  }
}
