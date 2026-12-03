/// Files allowed to use raw `DateFormat` / `.toLocal()` outside the timezone facade, with the reason.
const Map<String, String> dateDisplayGuardAllowlist = <String, String>{
  'lib/features/notifications/notification_inbox_screen.dart':
      '`.toLocal()` only feeds a "5m ago" elapsed-time label (zone independent); no calendar text.',
};
