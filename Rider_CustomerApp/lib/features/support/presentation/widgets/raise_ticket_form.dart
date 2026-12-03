import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../../core/theme/app_theme.dart';
import '../../data/helpdesk_repository.dart';
import '../../domain/support_models.dart';
import '../../support_constants.dart';
import '../ticket_helpers.dart';

/// Subject, category, description (and optionally a ride id) for a new
/// help-desk ticket; creates it through POST /helpdesk/tickets. Used by the
/// Support tab's "Raise Ticket" sheet, the Profile "Contact us" screen and
/// "My tickets".
class RaiseTicketForm extends ConsumerStatefulWidget {
  const RaiseTicketForm({
    super.key,
    required this.onCreated,
    this.showRideId = false,
    this.initialRideId,
    this.initialCategory = TicketCategories.ride,
    this.submitLabel = SupportStrings.submit,
  });

  final ValueChanged<SupportTicket> onCreated;
  final bool showRideId;

  /// The ride the ticket is about (sent as `rideId`); shown read-only when [showRideId] is false (9.10).
  final String? initialRideId;
  final String initialCategory;
  final String submitLabel;

  @override
  ConsumerState<RaiseTicketForm> createState() => _RaiseTicketFormState();
}

class _RaiseTicketFormState extends ConsumerState<RaiseTicketForm> {
  final _formKey = GlobalKey<FormState>();
  final _subject = TextEditingController();
  final _message = TextEditingController();
  late final TextEditingController _rideId = TextEditingController(text: widget.initialRideId ?? '');
  late String _category = widget.initialCategory;
  bool _sending = false;
  String? _error;

  @override
  void dispose() {
    _subject.dispose();
    _message.dispose();
    _rideId.dispose();
    super.dispose();
  }

  String? _required(String? value, String message, int max) {
    final text = value?.trim() ?? '';
    if (text.isEmpty) return message;
    if (text.length > max) return SupportStrings.tooLong(max);
    return null;
  }

  Future<void> _submit() async {
    if (_sending || !(_formKey.currentState?.validate() ?? false)) return;
    setState(() {
      _sending = true;
      _error = null;
    });
    try {
      final ticket = await ref.read(helpdeskRepositoryProvider).createTicket(
            subject: _subject.text,
            category: _category,
            message: _message.text,
            rideId: widget.showRideId ? _rideId.text : widget.initialRideId,
          );
      if (!mounted) return;
      _subject.clear();
      _message.clear();
      _rideId.clear();
      setState(() => _sending = false);
      widget.onCreated(ticket);
    } catch (_) {
      if (mounted) {
        setState(() {
          _sending = false;
          _error = SupportStrings.createFailed;
        });
      }
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Form(
      key: _formKey,
      child: Column(
        crossAxisAlignment: CrossAxisAlignment.stretch,
        mainAxisSize: MainAxisSize.min,
        children: [
          if (!widget.showRideId && (widget.initialRideId?.trim().isNotEmpty ?? false)) ...[
            Container(
              key: const ValueKey('ticket-about-ride'),
              padding: const EdgeInsets.symmetric(horizontal: 12, vertical: 10),
              decoration: BoxDecoration(
                color: palette.primary.withValues(alpha: 0.08),
                borderRadius: BorderRadius.circular(12),
              ),
              child: Row(
                children: [
                  Icon(Icons.local_taxi_rounded, size: 18, color: palette.primary),
                  const SizedBox(width: 8),
                  Expanded(
                    child: Text(
                      SupportStrings.aboutRide(shortRideId(widget.initialRideId!.trim())),
                      style: TextStyle(fontWeight: FontWeight.w700, color: palette.textPrimary),
                    ),
                  ),
                ],
              ),
            ),
            const SizedBox(height: 14),
          ],
          TextFormField(
            key: const ValueKey('ticket-subject'),
            controller: _subject,
            textInputAction: TextInputAction.next,
            decoration: const InputDecoration(
              labelText: SupportStrings.subject,
              hintText: SupportStrings.subjectHint,
            ),
            validator: (v) => _required(v, SupportStrings.subjectRequired, SupportCodes.maxSubjectLength),
          ),
          const SizedBox(height: 14),
          DropdownButtonFormField<String>(
            key: const ValueKey('ticket-category'),
            initialValue: _category,
            decoration: const InputDecoration(labelText: SupportStrings.category),
            items: [
              for (final code in TicketCategories.values)
                DropdownMenuItem(value: code, child: Text(TicketCategories.label(code))),
            ],
            onChanged: (value) => setState(() => _category = value ?? TicketCategories.other),
          ),
          if (widget.showRideId) ...[
            const SizedBox(height: 14),
            TextFormField(
              key: const ValueKey('ticket-ride-id'),
              controller: _rideId,
              textInputAction: TextInputAction.next,
              decoration: const InputDecoration(labelText: SupportStrings.rideIdOptional),
            ),
          ],
          const SizedBox(height: 14),
          TextFormField(
            key: const ValueKey('ticket-message'),
            controller: _message,
            minLines: 4,
            maxLines: 7,
            decoration: const InputDecoration(
              labelText: SupportStrings.description,
              hintText: SupportStrings.descriptionHint,
              alignLabelWithHint: true,
            ),
            validator: (v) => _required(v, SupportStrings.messageRequired, SupportCodes.maxMessageLength),
          ),
          if (_error != null) ...[
            const SizedBox(height: 10),
            Text(_error!, style: TextStyle(color: palette.error, fontSize: 13)),
          ],
          const SizedBox(height: 18),
          FilledButton.icon(
            key: const ValueKey('ticket-submit'),
            onPressed: _sending ? null : _submit,
            icon: const Icon(Icons.send_rounded),
            label: Text(_sending ? SupportStrings.submitting : widget.submitLabel),
          ),
        ],
      ),
    );
  }
}

/// Opens [RaiseTicketForm] in a bottom sheet; completes with the created
/// ticket, or null when the sheet was closed without one.
Future<SupportTicket?> showRaiseTicketSheet(
  BuildContext context, {
  String? rideId,
  String category = TicketCategories.ride,
}) {
  return showModalBottomSheet<SupportTicket>(
    context: context,
    isScrollControlled: true,
    barrierColor: AppColors.black.withValues(alpha: 0.5),
    builder: (sheetContext) {
      final palette = sheetContext.palette;
      return Padding(
        padding: EdgeInsets.only(bottom: MediaQuery.viewInsetsOf(sheetContext).bottom),
        child: Container(
          padding: const EdgeInsets.fromLTRB(24, 14, 24, 24),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: const BorderRadius.vertical(top: Radius.circular(28)),
          ),
          child: SingleChildScrollView(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.stretch,
              mainAxisSize: MainAxisSize.min,
              children: [
                Row(
                  children: [
                    const Expanded(
                      child: Text(
                        SupportStrings.raiseTicketTitle,
                        style: TextStyle(fontSize: 20, fontWeight: FontWeight.w700),
                      ),
                    ),
                    IconButton(
                      onPressed: () => Navigator.pop(sheetContext),
                      icon: const Icon(Icons.close_rounded),
                    ),
                  ],
                ),
                const SizedBox(height: 10),
                RaiseTicketForm(
                  initialRideId: rideId,
                  initialCategory: category,
                  onCreated: (ticket) => Navigator.pop(sheetContext, ticket),
                ),
              ],
            ),
          ),
        ),
      );
    },
  );
}
