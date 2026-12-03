/// User-visible text of the notifications screen (the driver app has no localization yet).
class NotificationStrings {
  const NotificationStrings._();

  static const String title = 'Notifications';
  static const String subtitle = 'Ride events and account alerts';
  static const String clearLive = 'Clear live notifications';
  static const String emptyTitle = 'No notifications yet';
  static const String emptySubtitle = 'Ride, payout and account updates will appear here.';
  static const String loadFailed = 'Could not load your notifications.';
  static const String retry = 'Retry';
  static const String timePattern = 'dd MMM, hh:mm a';

  static const String emptyStateKey = 'notifications-empty';
  static const String loadFailedKey = 'notifications-load-failed';
}
