import 'package:flutter/material.dart';
import '../phone/phone_constants.dart';
import '../phone/phone_numbers.dart';
import '../theme/app_theme.dart';

export '../phone/phone_numbers.dart' show PhoneCountry, SplitPhone, PhoneNumbers;

/// Every country (sorted by name), from the phone library's metadata.
/// Kept for call sites written against the old hand-written list.
List<PhoneCountry> get phoneCountries => PhoneNumbers.countries;

/// Opens the country picker sheet and returns the chosen country (or null).
Future<PhoneCountry?> showPhoneCountryPicker(BuildContext context, PhoneCountry selected) {
  return showModalBottomSheet<PhoneCountry>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    barrierColor: Colors.black.withValues(alpha: 0.45),
    builder: (context) => PhoneCountryPicker(selected: selected),
  );
}

/// Flag + dial code + arrow badge used as the prefix of every phone input.
class PhoneCountryPrefix extends StatelessWidget {
  const PhoneCountryPrefix({super.key, required this.country, required this.onChanged});

  final PhoneCountry country;
  final ValueChanged<PhoneCountry> onChanged;

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return InkWell(
      onTap: () async {
        final selected = await showPhoneCountryPicker(context, country);
        if (selected != null) onChanged(selected);
      },
      borderRadius: const BorderRadius.horizontal(left: Radius.circular(28)),
      child: Container(
        padding: const EdgeInsets.symmetric(horizontal: 14),
        decoration: BoxDecoration(border: Border(right: BorderSide(color: p.border))),
        child: Row(
          mainAxisSize: MainAxisSize.min,
          children: [
            Text(country.flagEmoji, style: const TextStyle(fontSize: 20)),
            const SizedBox(width: 6),
            Text(
              country.dialCode,
              style: TextStyle(color: p.textPrimary, fontSize: 14, fontWeight: FontWeight.w700),
            ),
            const SizedBox(width: 2),
            Icon(Icons.arrow_drop_down_rounded, color: p.textSecondary, size: 20),
          ],
        ),
      ),
    );
  }
}

class PhoneCountryPicker extends StatefulWidget {
  const PhoneCountryPicker({super.key, required this.selected});

  final PhoneCountry selected;

  @override
  State<PhoneCountryPicker> createState() => _PhoneCountryPickerState();
}

class _PhoneCountryPickerState extends State<PhoneCountryPicker> {
  final _search = TextEditingController();
  String _query = '';

  @override
  void dispose() {
    _search.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final query = _query.trim().toLowerCase();
    final digitsQuery = query.replaceAll('+', '');
    final countries = phoneCountries.where((c) {
      return query.isEmpty ||
          c.name.toLowerCase().contains(query) ||
          c.isoCode.toLowerCase() == query ||
          (digitsQuery.isNotEmpty && c.dialCode.substring(1).startsWith(digitsQuery));
    }).toList();
    if (query.isEmpty) {
      // Default country first, the rest alphabetical.
      countries.sort((a, b) {
        if (a == PhoneNumbers.defaultCountry) return -1;
        if (b == PhoneNumbers.defaultCountry) return 1;
        return a.name.compareTo(b.name);
      });
    }

    return SafeArea(
      top: false,
      child: FractionallySizedBox(
        heightFactor: 0.82,
        child: Container(
          decoration: BoxDecoration(
            color: palette.background,
            borderRadius:
                const BorderRadius.vertical(top: Radius.circular(28)),
          ),
          child: Column(
            children: [
              const SizedBox(height: 10),
              Container(
                width: 42,
                height: 4,
                decoration: BoxDecoration(
                  color: palette.border,
                  borderRadius: BorderRadius.circular(4),
                ),
              ),
              Padding(
                padding: const EdgeInsets.fromLTRB(24, 18, 16, 16),
                child: Row(
                  children: [
                    Expanded(
                      child: Text(
                        kPhonePickerTitle,
                        style: Theme.of(context).textTheme.titleLarge,
                      ),
                    ),
                    IconButton(
                      onPressed: () => Navigator.pop(context),
                      icon: const Icon(Icons.close_rounded),
                    ),
                  ],
                ),
              ),
              Padding(
                padding: const EdgeInsets.symmetric(horizontal: 24),
                child: TextField(
                  controller: _search,
                  autofocus: true,
                  onChanged: (v) => setState(() => _query = v),
                  decoration: const InputDecoration(
                    hintText: kPhonePickerSearchHint,
                    prefixIcon: Icon(Icons.search_rounded),
                  ),
                ),
              ),
              const SizedBox(height: 12),
              Expanded(
                child: ListView.separated(
                  padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
                  itemCount: countries.length,
                  separatorBuilder: (_, __) =>
                      Divider(height: 1, indent: 68, color: palette.border),
                  itemBuilder: (context, index) {
                    final c = countries[index];
                    final sel = c.isoCode == widget.selected.isoCode;
                    return Container(
                      margin: const EdgeInsets.symmetric(vertical: 4),
                      decoration: BoxDecoration(
                        color: sel ? palette.primarySoft : Colors.transparent,
                        borderRadius: BorderRadius.circular(16),
                        border: sel
                            ? Border.all(
                                color: palette.primary.withValues(alpha: 0.35))
                            : null,
                      ),
                      // ListTile paints its ink splashes/background on the
                      // nearest Material ancestor — the decorated Container
                      // above isn't one, so it silently swallows them. A
                      // transparent Material here (clipped to match the
                      // rounded selection highlight) gives ListTile a real
                      // surface to paint on without covering that highlight.
                      child: Material(
                        type: MaterialType.transparency,
                        clipBehavior: Clip.antiAlias,
                        borderRadius: BorderRadius.circular(16),
                        child: ListTile(
                          onTap: () => Navigator.pop(context, c),
                          leading: CircleAvatar(
                            backgroundColor: palette.card,
                            child: Text(c.flagEmoji,
                                style: const TextStyle(fontSize: 22)),
                          ),
                          title: Text(c.name),
                          trailing: Row(
                            mainAxisSize: MainAxisSize.min,
                            children: [
                              Text(
                                c.dialCode,
                                style: Theme.of(context)
                                    .textTheme
                                    .bodyMedium
                                    ?.copyWith(
                                      color: sel
                                          ? palette.primary
                                          : palette.textSecondary,
                                      fontWeight: FontWeight.w600,
                                    ),
                              ),
                              if (sel) ...[
                                const SizedBox(width: 8),
                                Icon(Icons.check_circle_rounded,
                                    color: palette.primary, size: 20),
                              ],
                            ],
                          ),
                        ),
                      ),
                    );
                  },
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
