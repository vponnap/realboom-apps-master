import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../more/presentation/widgets/driver_detail_scaffold.dart';
import '../../data/support_repository.dart';
import '../../data/ticket_ride_options.dart';
import '../../domain/support_models.dart';
import '../support_strings.dart';

/// "Raise a ticket": subject, category, message and an optional ride. On
/// success it opens the new ticket's thread in place of this form.
class RaiseTicketScreen extends ConsumerStatefulWidget {
  const RaiseTicketScreen({super.key, this.initialRideId});

  /// Preselected ride (e.g. opened from a ride's "Need help?").
  final String? initialRideId;

  @override
  ConsumerState<RaiseTicketScreen> createState() => _RaiseTicketScreenState();
}

class _RaiseTicketScreenState extends ConsumerState<RaiseTicketScreen> {
  final _formKey = GlobalKey<FormState>();
  final _subject = TextEditingController();
  final _message = TextEditingController();
  String _category = TicketCategories.ride;
  String? _rideId;
  bool _submitting = false;
  String? _error;

  @override
  void initState() {
    super.initState();
    _rideId = widget.initialRideId;
  }

  @override
  void dispose() {
    _subject.dispose();
    _message.dispose();
    super.dispose();
  }

  Future<void> _submit() async {
    if (_submitting || !(_formKey.currentState?.validate() ?? false)) return;
    setState(() {
      _submitting = true;
      _error = null;
    });
    try {
      final ticket = await ref.read(supportRepositoryProvider).createTicket(
            subject: _subject.text.trim(),
            category: _category,
            message: _message.text.trim(),
            rideId: _rideId,
          );
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(const SnackBar(content: Text(SupportStrings.created)));
      if (ticket.id.isEmpty) {
        context.pop();
      } else {
        context.pushReplacement(SupportRoutes.ticket(ticket.id), extra: ticket);
      }
    } on HelpdeskException catch (e) {
      if (mounted) {
        setState(() => _error = e.isNetwork ? SupportStrings.network : (e.message ?? SupportStrings.createFailed));
      }
    } catch (_) {
      if (mounted) setState(() => _error = SupportStrings.createFailed);
    } finally {
      if (mounted) setState(() => _submitting = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    final rides = ref.watch(ticketRideOptionsProvider).valueOrNull ?? const <TicketRideOption>[];
    final rideIds = rides.map((r) => r.rideId).toSet();
    return DriverDetailScaffold(
      title: SupportStrings.newTicketTitle,
      subtitle: SupportStrings.newTicketSubtitle,
      icon: Icons.add_comment_outlined,
      accent: palette.primary,
      fallbackRoute: '/support',
      child: Form(
        key: _formKey,
        child: ListView(
          padding: DriverDetailScaffold.listPadding(context),
          children: [
            TextFormField(
              key: const ValueKey('ticket-subject'),
              controller: _subject,
              maxLength: HelpdeskLimits.subjectMaxLength,
              decoration: const InputDecoration(labelText: SupportStrings.subject),
              validator: (v) => (v == null || v.trim().isEmpty) ? SupportStrings.subjectRequired : null,
            ),
            const SizedBox(height: 8),
            DropdownButtonFormField<String>(
              key: const ValueKey('ticket-category'),
              initialValue: _category,
              decoration: const InputDecoration(labelText: SupportStrings.category),
              items: [
                for (final code in TicketCategories.all)
                  DropdownMenuItem(value: code, child: Text(SupportStrings.categoryLabel(code))),
              ],
              onChanged: (v) => setState(() => _category = v ?? TicketCategories.other),
            ),
            const SizedBox(height: 12),
            DropdownButtonFormField<String?>(
              key: const ValueKey('ticket-ride'),
              initialValue: _rideId,
              isExpanded: true,
              decoration: const InputDecoration(labelText: SupportStrings.ride),
              items: [
                const DropdownMenuItem<String?>(value: null, child: Text(SupportStrings.noRide)),
                // A preselected ride that is not among the recent ones stays selectable.
                if (_rideId != null && !rideIds.contains(_rideId))
                  DropdownMenuItem<String?>(value: _rideId, child: Text(SupportStrings.rideLabel(_rideId!))),
                for (final ride in rides)
                  DropdownMenuItem<String?>(
                    value: ride.rideId,
                    child: Text(ride.label, overflow: TextOverflow.ellipsis),
                  ),
              ],
              onChanged: (v) => setState(() => _rideId = v),
            ),
            const SizedBox(height: 12),
            TextFormField(
              key: const ValueKey('ticket-message'),
              controller: _message,
              minLines: 4,
              maxLines: 8,
              maxLength: HelpdeskLimits.messageMaxLength,
              decoration: const InputDecoration(labelText: SupportStrings.message, alignLabelWithHint: true),
              validator: (v) => (v == null || v.trim().isEmpty) ? SupportStrings.messageRequired : null,
            ),
            if (_error != null) ...[
              const SizedBox(height: 8),
              Text(_error!, key: const ValueKey('ticket-error'), style: TextStyle(color: palette.error)),
            ],
            const SizedBox(height: 16),
            FilledButton(
              key: const ValueKey('ticket-submit'),
              onPressed: _submitting ? null : _submit,
              child: Text(_submitting ? SupportStrings.submitting : SupportStrings.submit),
            ),
          ],
        ),
      ),
    );
  }
}
