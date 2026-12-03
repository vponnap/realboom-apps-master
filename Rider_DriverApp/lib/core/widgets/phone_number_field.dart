import 'package:flutter/material.dart';
import 'package:flutter/services.dart';

import '../phone/phone_constants.dart';
import 'phone_country_picker.dart';

/// Country-code picker + national number input whose value is E.164.
///
/// [initialValue] may be an E.164 string, an old bare national number or a
/// `{countryCode, number}` map. [onChanged] receives the E.164 number when it
/// is valid, the loosely joined `+<dial><digits>` while it is not (so the
/// caller's validation reports it), or '' when the input is empty.
class PhoneNumberFormField extends StatefulWidget {
  const PhoneNumberFormField({
    super.key,
    required this.label,
    required this.onChanged,
    this.initialValue,
    this.errorText,
    this.hintText = kPhoneInputHint,
  });

  final String label;
  final Object? initialValue;
  final String? errorText;
  final String hintText;
  final ValueChanged<String> onChanged;

  @override
  State<PhoneNumberFormField> createState() => _PhoneNumberFormFieldState();
}

class _PhoneNumberFormFieldState extends State<PhoneNumberFormField> {
  late final TextEditingController _controller;
  late PhoneCountry _country;

  @override
  void initState() {
    super.initState();
    final split = PhoneNumbers.splitValue(widget.initialValue);
    _country = split?.country ?? PhoneNumbers.defaultCountry;
    _controller = TextEditingController(text: split?.national ?? '');
  }

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  void _emit() {
    final r = PhoneNumbers.resolveCountry(_country, _controller.text);
    if (r != _country) setState(() => _country = r);
    widget.onChanged(
      PhoneNumbers.nationalToE164(_country, _controller.text) ?? PhoneNumbers.joinLoose(_country, _controller.text),
    );
  }

  @override
  Widget build(BuildContext context) {
    return TextField(
      controller: _controller,
      keyboardType: TextInputType.phone,
      maxLength: kPhoneMaxInputDigits,
      inputFormatters: [FilteringTextInputFormatter.digitsOnly],
      onChanged: (_) => _emit(),
      decoration: InputDecoration(
        labelText: widget.label,
        hintText: widget.hintText,
        errorText: widget.errorText,
        counterText: '',
        prefixIconConstraints: const BoxConstraints(minWidth: 100),
        prefixIcon: PhoneCountryPrefix(
          country: _country,
          onChanged: (c) {
            setState(() => _country = c);
            _emit();
          },
        ),
      ),
    );
  }
}
