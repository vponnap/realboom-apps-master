import 'package:flutter/material.dart';

import '../../../../core/theme/app_theme.dart';
import '../../cab_booking_constants.dart';
import '../../domain/cancellation_reason.dart';

/// Asks why the customer cancels (9.8): the reasons come from [loadReasons] (the ride service's catalog, "Other" last),
/// "Other" needs the customer's own words, and [feeMayApply] warns that the driver is already on the way. Completes
/// with the value to send as `cancellationReason`, or null when the customer keeps the ride.
Future<String?> showCancellationReasonsSheet(
  BuildContext context, {
  required Future<List<CancellationReason>> Function() loadReasons,
  bool feeMayApply = false,
}) {
  return showModalBottomSheet<String>(
    context: context,
    isScrollControlled: true,
    backgroundColor: AppColors.transparent,
    builder: (_) => CancellationReasonsSheet(loadReasons: loadReasons, feeMayApply: feeMayApply),
  );
}

/// The sheet behind [showCancellationReasonsSheet]; pops with the reason value.
class CancellationReasonsSheet extends StatefulWidget {
  const CancellationReasonsSheet({super.key, required this.loadReasons, this.feeMayApply = false});

  final Future<List<CancellationReason>> Function() loadReasons;
  final bool feeMayApply;

  @override
  State<CancellationReasonsSheet> createState() => _CancellationReasonsSheetState();
}

class _CancellationReasonsSheetState extends State<CancellationReasonsSheet> {
  List<CancellationReason>? _reasons;
  CancellationReason? _selected;
  final TextEditingController _otherController = TextEditingController();

  @override
  void initState() {
    super.initState();
    _load();
  }

  @override
  void dispose() {
    _otherController.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    List<CancellationReason> reasons;
    try {
      reasons = await widget.loadReasons();
    } catch (_) {
      reasons = const [];
    }
    if (reasons.isEmpty || !reasons.any((r) => r.isOther)) {
      reasons = customerCancellationReasons(reasons);
    }
    if (mounted) setState(() => _reasons = reasons);
  }

  bool get _otherMissing => _selected?.isOther == true && _otherController.text.trim().isEmpty;

  bool get _canConfirm => _selected != null && !_otherMissing;

  void _confirm() {
    final selected = _selected;
    if (selected == null || _otherMissing) return;
    Navigator.of(context).pop(CancellationReason.reasonValue(selected, _otherController.text));
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final reasons = _reasons;
    return Padding(
      padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(context).bottom),
      child: ConstrainedBox(
        constraints: BoxConstraints(maxHeight: MediaQuery.sizeOf(context).height * 0.85),
        // A Material (not a decorated box) so the reason tiles' ink and selection show.
        child: Material(
          color: palette.card,
          shape: const RoundedRectangleBorder(borderRadius: BorderRadius.vertical(top: Radius.circular(20))),
          clipBehavior: Clip.antiAlias,
          child: SafeArea(
            top: false,
            child: Column(
              mainAxisSize: MainAxisSize.min,
              crossAxisAlignment: CrossAxisAlignment.stretch,
              children: [
                Padding(
                  padding: const EdgeInsets.fromLTRB(20, 18, 20, 8),
                  child: Text(
                    CancelRideStrings.title,
                    style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800, color: palette.textPrimary),
                  ),
                ),
                if (widget.feeMayApply)
                  Container(
                    key: const ValueKey('cancel-fee-warning'),
                    margin: const EdgeInsets.fromLTRB(20, 4, 20, 8),
                    padding: const EdgeInsets.all(12),
                    decoration: BoxDecoration(
                      color: palette.warning.withValues(alpha: 0.10),
                      borderRadius: BorderRadius.circular(12),
                    ),
                    child: Row(
                      children: [
                        Icon(Icons.info_outline_rounded, color: palette.warning, size: 20),
                        const SizedBox(width: 10),
                        Expanded(
                          child: Text(
                            CancelRideStrings.feeWarning,
                            style: TextStyle(fontSize: 13, color: palette.textPrimary, fontWeight: FontWeight.w600),
                          ),
                        ),
                      ],
                    ),
                  ),
                Divider(color: palette.border, height: 1),
                Flexible(
                  child: reasons == null
                      ? const Padding(
                          padding: EdgeInsets.all(32),
                          child: Center(child: CircularProgressIndicator()),
                        )
                      : ListView(
                          shrinkWrap: true,
                          padding: const EdgeInsets.symmetric(vertical: 8, horizontal: 4),
                          children: [
                            RadioGroup<String>(
                              groupValue: _selected?.code,
                              onChanged: (code) =>
                                  setState(() => _selected = reasons.where((r) => r.code == code).firstOrNull),
                              child: Column(
                                children: [
                                  for (final reason in reasons)
                                    RadioListTile<String>(
                                      key: ValueKey('cancel-reason-${reason.code}'),
                                      value: reason.code,
                                      title: Text(
                                        reason.label,
                                        style: TextStyle(
                                          fontSize: 14,
                                          fontWeight: FontWeight.w600,
                                          color: palette.textPrimary,
                                        ),
                                      ),
                                      activeColor: AppColors.primary,
                                      dense: true,
                                    ),
                                ],
                              ),
                            ),
                            if (_selected?.isOther == true)
                              Padding(
                                padding: const EdgeInsets.symmetric(horizontal: 16, vertical: 8),
                                child: TextField(
                                  key: const ValueKey('cancel-reason-other-text'),
                                  controller: _otherController,
                                  maxLines: 3,
                                  maxLength: CancelRideConfig.maxOtherLength,
                                  onChanged: (_) => setState(() {}),
                                  decoration: InputDecoration(
                                    hintText: CancelRideStrings.otherHint,
                                    errorText: _otherMissing ? CancelRideStrings.otherRequired : null,
                                  ),
                                ),
                              ),
                          ],
                        ),
                ),
                Padding(
                  padding: const EdgeInsets.fromLTRB(16, 8, 16, 16),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.stretch,
                    children: [
                      ElevatedButton(
                        key: const ValueKey('cancel-reason-confirm'),
                        onPressed: _canConfirm ? _confirm : null,
                        style: ElevatedButton.styleFrom(
                          backgroundColor: AppColors.error,
                          foregroundColor: AppColors.white,
                          disabledBackgroundColor: AppColors.error.withValues(alpha: 0.4),
                          minimumSize: const Size.fromHeight(50),
                          shape: RoundedRectangleBorder(borderRadius: BorderRadius.circular(12)),
                          elevation: 0,
                        ),
                        child: const Text(
                          CancelRideStrings.confirm,
                          style: TextStyle(fontSize: 15, fontWeight: FontWeight.w800),
                        ),
                      ),
                      const SizedBox(height: 8),
                      TextButton(
                        onPressed: () => Navigator.of(context).pop(),
                        style: TextButton.styleFrom(minimumSize: const Size.fromHeight(44)),
                        child: Text(
                          CancelRideStrings.keep,
                          style: TextStyle(fontSize: 14, fontWeight: FontWeight.w700, color: palette.textSecondary),
                        ),
                      ),
                    ],
                  ),
                ),
              ],
            ),
          ),
        ),
      ),
    );
  }
}
