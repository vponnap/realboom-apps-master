import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/storage/bank_details_store.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_card.dart';
import '../../../trips/domain/upi_payment_constants.dart';
import '../../../trips/domain/upi_payment_link.dart';
import '../../data/payout_account_repository.dart';
import '../../data/upi_payee_provider.dart';
import '../upi_id_constants.dart';

/// Validator of the UPI ID field: empty is allowed (clears it), anything else must look like `name@bank`.
String? validateUpiIdInput(String? value) {
  if (normalizeUpiId(value) == null) return null;
  return isValidUpiId(value) ? null : UpiIdStrings.invalid;
}

/// The driver's own UPI ID on the payout details screen, saved to the payout account. A cash ride's trip summary
/// shows it as a QR code so the customer can pay the fare straight to the driver.
class UpiIdCard extends ConsumerStatefulWidget {
  const UpiIdCard({super.key, required this.driverId});

  final String driverId;

  @override
  ConsumerState<UpiIdCard> createState() => _UpiIdCardState();
}

class _UpiIdCardState extends ConsumerState<UpiIdCard> {
  PayoutAccount? _account;
  bool _loading = true;
  bool _saving = false;

  @override
  void initState() {
    super.initState();
    _load();
  }

  Future<void> _load() async {
    PayoutAccount? account;
    try {
      account = await ref.read(payoutAccountRepositoryProvider).fetch(widget.driverId);
    } catch (_) {
      account = null;
    }
    if (mounted) {
      setState(() {
        _account = account;
        _loading = false;
      });
    }
  }

  Future<void> _edit() async {
    final result = await showDialog<String>(
      context: context,
      builder: (_) => _UpiIdDialog(initial: _account?.upiId ?? ''),
    );
    if (result == null || !mounted) return;
    await _save(normalizeUpiId(result));
  }

  Future<void> _save(String? upiId) async {
    setState(() => _saving = true);
    final messenger = ScaffoldMessenger.of(context);
    try {
      final device = _account == null ? await ref.read(bankDetailsStoreProvider).load() : null;
      final saved = await ref
          .read(payoutAccountRepositoryProvider)
          .saveUpiId(widget.driverId, upiId: upiId, current: _account, device: device);
      ref.invalidate(upiPayeeProvider);
      if (mounted) setState(() => _account = saved ?? _account);
      messenger.showSnackBar(const SnackBar(content: Text(UpiIdStrings.saved)));
    } on StateError {
      messenger.showSnackBar(const SnackBar(content: Text(UpiIdStrings.needsBankAccount)));
    } catch (_) {
      messenger.showSnackBar(const SnackBar(content: Text(UpiIdStrings.saveFailed)));
    } finally {
      if (mounted) setState(() => _saving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final upiId = _account?.upiId;
    return AppCard(
      key: const ValueKey(UpiIdKeys.card),
      child: Row(
        children: [
          Icon(Icons.qr_code_2_rounded, color: palette.primary),
          const SizedBox(width: 12),
          Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(UpiIdStrings.label,
                    style: TextStyle(color: palette.textPrimary, fontWeight: FontWeight.w800, fontSize: 15)),
                const SizedBox(height: 4),
                Text(
                  _loading ? UpiIdStrings.loading : (upiId ?? UpiIdStrings.notSet),
                  key: const ValueKey(UpiIdKeys.value),
                  style: TextStyle(color: palette.textSecondary, fontSize: 13),
                ),
                const SizedBox(height: 4),
                Text(UpiIdStrings.explain, style: TextStyle(color: palette.textMuted, fontSize: 11, height: 1.4)),
              ],
            ),
          ),
          TextButton(
            key: const ValueKey(UpiIdKeys.edit),
            onPressed: _loading || _saving ? null : _edit,
            child: Text(upiId == null ? UpiIdStrings.add : UpiIdStrings.edit),
          ),
        ],
      ),
    );
  }
}

/// The UPI ID edit dialog. Owns its text controller so it is disposed only after the dialog's closing animation.
class _UpiIdDialog extends StatefulWidget {
  const _UpiIdDialog({required this.initial});

  final String initial;

  @override
  State<_UpiIdDialog> createState() => _UpiIdDialogState();
}

class _UpiIdDialogState extends State<_UpiIdDialog> {
  late final TextEditingController _controller = TextEditingController(text: widget.initial);
  final _formKey = GlobalKey<FormState>();

  @override
  void dispose() {
    _controller.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    return AlertDialog(
      title: const Text(UpiIdStrings.dialogTitle),
      content: Form(
        key: _formKey,
        child: TextFormField(
          key: const ValueKey(UpiIdKeys.field),
          controller: _controller,
          autofocus: true,
          keyboardType: TextInputType.emailAddress,
          autocorrect: false,
          maxLength: UpiPaymentConstants.upiIdMaxLength,
          decoration: const InputDecoration(labelText: UpiIdStrings.label, hintText: UpiIdStrings.hint),
          validator: validateUpiIdInput,
        ),
      ),
      actions: [
        TextButton(onPressed: () => Navigator.of(context).pop(), child: const Text(UpiIdStrings.cancel)),
        FilledButton(
          key: const ValueKey(UpiIdKeys.save),
          onPressed: () {
            if (_formKey.currentState?.validate() ?? false) {
              Navigator.of(context).pop(_controller.text);
            }
          },
          child: const Text(UpiIdStrings.save),
        ),
      ],
    );
  }
}
