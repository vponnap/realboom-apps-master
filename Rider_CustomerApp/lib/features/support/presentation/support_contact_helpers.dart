import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/platform/external_actions.dart';
import '../domain/support_models.dart';
import '../providers/support_providers.dart';
import '../support_constants.dart';

/// Label of a contact button.
String supportContactLabel(SupportContactKind kind) => switch (kind) {
      SupportContactKind.phone => SupportStrings.callSupport,
      SupportContactKind.email => SupportStrings.emailUs,
      SupportContactKind.whatsapp => SupportStrings.whatsapp,
    };

IconData supportContactIcon(SupportContactKind kind) => switch (kind) {
      SupportContactKind.phone => Icons.phone_rounded,
      SupportContactKind.email => Icons.mail_rounded,
      SupportContactKind.whatsapp => Icons.chat_rounded,
    };

/// The contact buttons the organization has configured (none while loading
/// or when the read failed).
List<SupportContactAction> watchSupportContactActions(WidgetRef ref) =>
    supportContactActions(ref.watch(supportContactsProvider).valueOrNull ?? SupportContacts.none);

/// Opens a contact option; a snackbar says so when it cannot be opened.
Future<bool> openSupportContact(BuildContext context, WidgetRef ref, SupportContactAction action) =>
    openExternalOrNotify(context, ref, action.uri, failureMessage: SupportStrings.launchFailed);

/// Load state of the contact options: [SupportContactsState.unavailable] when
/// the read failed (Retry), [SupportContactsState.notConfigured] when nothing
/// is set up, [SupportContactsState.ready] when there are buttons to show.
enum SupportContactsState { loading, unavailable, notConfigured, ready }

SupportContactsState supportContactsStateOf(AsyncValue<SupportContacts> value) {
  if (value.hasError && !value.isLoading) return SupportContactsState.unavailable;
  final contacts = value.valueOrNull;
  if (contacts == null) return value.hasError ? SupportContactsState.unavailable : SupportContactsState.loading;
  return supportContactActions(contacts).isEmpty ? SupportContactsState.notConfigured : SupportContactsState.ready;
}

/// Says why there are no contact buttons: "unavailable" with a Retry, or "not
/// set up yet" pointing to tickets. Shows nothing while loading or when there
/// are buttons.
class SupportContactsNotice extends ConsumerWidget {
  const SupportContactsNotice({super.key});

  @override
  Widget build(BuildContext context, WidgetRef ref) {
    final state = supportContactsStateOf(ref.watch(supportContactsProvider));
    final theme = Theme.of(context);
    return switch (state) {
      SupportContactsState.unavailable => Row(
          key: const ValueKey('support-contacts-unavailable'),
          children: [
            Icon(Icons.cloud_off_rounded, color: theme.colorScheme.error),
            const SizedBox(width: 10),
            const Expanded(child: Text(SupportContactStrings.unavailable)),
            TextButton(
              onPressed: () => ref.invalidate(supportContactsProvider),
              child: const Text(SupportContactStrings.retry),
            ),
          ],
        ),
      SupportContactsState.notConfigured => Row(
          key: const ValueKey('support-contacts-not-configured'),
          children: [
            Icon(Icons.info_outline_rounded, color: theme.colorScheme.primary),
            const SizedBox(width: 10),
            const Expanded(child: Text(SupportContactStrings.notConfigured)),
          ],
        ),
      _ => const SizedBox.shrink(),
    };
  }
}
