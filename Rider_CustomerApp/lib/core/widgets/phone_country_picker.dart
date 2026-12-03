import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../phone_constants.dart';
import '../phone_numbers.dart';
import '../theme/app_theme.dart';

export '../phone_numbers.dart' show PhoneCountry, PhoneNumbers, PhoneParts;

/// Holds the state behind a [PhoneNumberField]: the chosen country and the
/// national digits typed, and exposes the value as E.164.
///
/// Use [setValue] to prefill from an API value (bare 10-digit Indian number,
/// `+91...`, or `91...`), and [e164] to read the value to send.
class PhoneFieldController extends ChangeNotifier {
  PhoneFieldController({String? initialValue, PhoneCountry? country})
      : _country = country ?? PhoneNumbers.defaultCountry {
    if (initialValue != null && initialValue.trim().isNotEmpty) {
      setValue(initialValue);
    }
  }

  /// The national-digits text controller bound to the input.
  final TextEditingController text = TextEditingController();

  PhoneCountry _country;

  PhoneCountry get country => _country;

  set country(PhoneCountry value) {
    if (value == _country) return;
    _country = value;
    notifyListeners();
  }

  /// Replaces the value with [raw] (E.164, `91...` or bare national digits).
  void setValue(String? raw) {
    final parts = PhoneNumbers.split(raw);
    if (parts == null) {
      text.clear();
    } else {
      _country = parts.country;
      text.text = parts.national;
    }
    notifyListeners();
  }

  bool get isEmpty => text.text.trim().isEmpty;

  bool get isValid => PhoneNumbers.isValidNational(_country, text.text);

  /// The canonical E.164 value (`+919876543210`), or an empty string when
  /// nothing was typed. For an invalid entry this is a best-effort value, so
  /// check [isValid] first.
  String get e164 => isEmpty ? '' : PhoneNumbers.compose(_country, text.text);

  @override
  void dispose() {
    text.dispose();
    super.dispose();
  }
}

/// Shows the searchable country sheet and returns the chosen country.
Future<PhoneCountry?> showPhoneCountryPicker(
  BuildContext context,
  PhoneCountry selected,
) {
  return showModalBottomSheet<PhoneCountry>(
    context: context,
    isScrollControlled: true,
    backgroundColor: Colors.transparent,
    barrierColor: Colors.black.withValues(alpha: 0.45),
    builder: (context) => PhoneCountryPicker(selected: selected),
  );
}

/// A phone input with a country selector prefix. The value lives in
/// [controller]; read it as E.164 via [PhoneFieldController.e164].
class PhoneNumberField extends StatelessWidget {
  const PhoneNumberField({
    super.key,
    required this.controller,
    this.decoration = const InputDecoration(),
    this.style,
    this.required = true,
    this.enabled = true,
    this.textInputAction,
    this.onFieldSubmitted,
    this.onChanged,
  });

  final PhoneFieldController controller;

  /// Label / hint / border; the prefix and counter are set by this widget.
  final InputDecoration decoration;
  final TextStyle? style;

  /// When false an empty field is valid (optional numbers).
  final bool required;
  final bool enabled;
  final TextInputAction? textInputAction;
  final ValueChanged<String>? onFieldSubmitted;
  final ValueChanged<String>? onChanged;

  String? _validate(String? value) {
    if (value == null || value.trim().isEmpty) {
      return required ? kPhoneRequiredError : null;
    }
    if (!controller.isValid) {
      return 'Enter a valid ${controller.country.name} mobile number';
    }
    return null;
  }

  @override
  Widget build(BuildContext context) {
    final p = context.palette;
    return ListenableBuilder(
      listenable: controller,
      builder: (context, _) {
        final country = controller.country;
        return TextFormField(
          controller: controller.text,
          enabled: enabled,
          keyboardType: TextInputType.phone,
          inputFormatters: [
            FilteringTextInputFormatter.digitsOnly,
            LengthLimitingTextInputFormatter(kPhoneMaxDigits),
          ],
          textInputAction: textInputAction,
          onFieldSubmitted: onFieldSubmitted,
          onChanged: onChanged,
          style: style,
          validator: _validate,
          decoration: decoration.copyWith(
            hintText: decoration.hintText ?? kPhoneFieldHint,
            counterText: '',
            prefixIconConstraints: const BoxConstraints(minWidth: 100),
            prefixIcon: InkWell(
              onTap: enabled
                  ? () async {
                      final picked =
                          await showPhoneCountryPicker(context, country);
                      if (picked != null) controller.country = picked;
                    }
                  : null,
              borderRadius:
                  const BorderRadius.horizontal(left: Radius.circular(28)),
              child: Container(
                padding: const EdgeInsets.symmetric(horizontal: 14),
                decoration: BoxDecoration(
                  border: Border(right: BorderSide(color: p.border)),
                ),
                child: Row(
                  mainAxisSize: MainAxisSize.min,
                  children: [
                    Text(country.flagEmoji,
                        style: const TextStyle(fontSize: 20)),
                    const SizedBox(width: 6),
                    Text(
                      country.code,
                      style: TextStyle(
                        color: p.textPrimary,
                        fontSize: 14,
                        fontWeight: FontWeight.w700,
                      ),
                    ),
                    const SizedBox(width: 2),
                    Icon(Icons.arrow_drop_down_rounded,
                        color: p.textSecondary, size: 20),
                  ],
                ),
              ),
            ),
          ),
        );
      },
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
    final countries = PhoneNumbers.search(_query);

    return SafeArea(
      top: false,
      child: FractionallySizedBox(
        heightFactor: 0.82,
        child: Container(
          decoration: BoxDecoration(
            color: palette.background,
            borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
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
                // Own Material so list-tile ink is not hidden by the sheet's
                // decorated background.
                child: Material(
                  type: MaterialType.transparency,
                  child: countries.isEmpty
                      ? Center(
                          child: Text(
                            kPhoneNoCountryFound,
                            style: TextStyle(color: palette.textSecondary),
                          ),
                        )
                      : ListView.separated(
                          padding: const EdgeInsets.fromLTRB(16, 0, 16, 24),
                          itemCount: countries.length,
                          separatorBuilder: (_, __) => Divider(
                              height: 1, indent: 68, color: palette.border),
                          itemBuilder: (context, index) {
                            final c = countries[index];
                            final sel = c.isoCode == widget.selected.isoCode;
                            return Container(
                              margin: const EdgeInsets.symmetric(vertical: 4),
                              decoration: BoxDecoration(
                                color: sel
                                    ? palette.primarySoft
                                    : Colors.transparent,
                                borderRadius: BorderRadius.circular(16),
                                border: sel
                                    ? Border.all(
                                        color: palette.primary
                                            .withValues(alpha: 0.35))
                                    : null,
                              ),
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
                                      c.code,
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
                            );
                          },
                        ),
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
