import '../domain/support_models.dart';

/// Routes of the support screens (top level, outside the bottom-nav shell).
/// Their screen keys are registered in core/analytics/screen_keys.dart.
class SupportRoutes {
  const SupportRoutes._();

  static const String tickets = '/support/tickets';
  static const String newTicket = '/support/tickets/new';
  static const String ticketTemplate = '/support/tickets/:ticketId';
  static const String ticketIdParam = 'ticketId';
  static const String rideIdQuery = 'rideId';

  static String ticket(String ticketId) => '$tickets/${Uri.encodeComponent(ticketId)}';
  static String newTicketForRide(String rideId) =>
      Uri(path: newTicket, queryParameters: {rideIdQuery: rideId}).toString();
}

/// User-visible text of the support screens. The driver app has no
/// localization setup yet, so these stay English here (same pattern as
/// TripSummaryStrings) until one exists.
class SupportStrings {
  const SupportStrings._();

  static const String title = 'Help & Support';
  static const String subtitle = 'Trip help, payouts and app support';
  static const String headerTitle = 'Driver Support';
  static const String headerBody = 'Call, write or raise a ticket. We reply in My tickets.';

  static const String call = 'Call Us';
  static const String email = 'Email Us';
  static const String whatsapp = 'WhatsApp';
  static const String contactsLoading = 'Loading support contacts...';
  static const String contactsUnavailable = 'Support contacts could not be loaded.';
  static const String contactsNone = 'No helpline is set up yet. Raise a ticket instead.';
  static const String retry = 'Retry';
  static const String launchFailed = 'Could not open this on your phone. Please try another way.';

  static const String raiseTicket = 'Raise a ticket';
  static const String myTickets = 'My tickets';
  static const String faqTitle = 'Frequently Asked Questions';

  // Raise a ticket
  static const String newTicketTitle = 'Raise a ticket';
  static const String newTicketSubtitle = 'Tell us what went wrong';
  static const String subject = 'Subject';
  static const String category = 'Category';
  static const String message = 'Message';
  static const String ride = 'Related ride (optional)';
  static const String noRide = 'No ride';
  static const String subjectRequired = 'Enter a subject.';
  static const String messageRequired = 'Describe the problem.';
  static const String submit = 'Submit ticket';
  static const String submitting = 'Submitting...';
  static const String createFailed = 'Could not raise the ticket. Please try again.';
  static const String created = 'Ticket raised. Support will reply here.';

  // My tickets
  static const String ticketsTitle = 'My tickets';
  static const String ticketsSubtitle = 'Your requests to support';
  static const String ticketsEmpty = 'You have not raised any tickets yet.';
  static const String ticketsFailed = 'Could not load your tickets.';
  static const String loadMore = 'Load more';
  static const String unread = 'New reply';
  static String rideLabel(String rideId) => 'Ride $rideId';

  // Thread
  static const String threadSubtitle = 'Conversation with support';
  static const String threadFailed = 'Could not load this ticket.';
  static const String threadEmpty = 'No messages yet.';
  static const String replyHint = 'Write a message';
  static const String send = 'Send';
  static const String sendFailed = 'Could not send the message. Please try again.';
  static const String ticketClosed = 'This ticket is closed. Raise a new ticket if you still need help.';
  static const String you = 'You';
  static const String supportTeam = 'Support';
  static const String network = 'Could not reach the server. Check your connection and try again.';

  /// Date pattern of ticket and message times (formatted through formatInZone).
  static const String dateTimePattern = 'd MMM, HH:mm';

  static const Map<String, String> categoryLabels = {
    TicketCategories.ride: 'Ride',
    TicketCategories.payment: 'Payment',
    TicketCategories.account: 'Account',
    TicketCategories.safety: 'Safety',
    TicketCategories.other: 'Other',
  };

  static const Map<String, String> statusLabels = {
    TicketStatuses.open: 'Open',
    TicketStatuses.inProgress: 'In progress',
    TicketStatuses.resolved: 'Resolved',
    TicketStatuses.closed: 'Closed',
  };

  /// Label of a wire code, falling back to the code itself.
  static String categoryLabel(String code) => categoryLabels[code] ?? code;
  static String statusLabel(String code) => statusLabels[code] ?? code;

  static const List<(String, String)> faqs = [
    (
      'How do I go online to receive rides?',
      'Open the dashboard and toggle the "Current Status" switch to Online. You will start receiving ride requests immediately.',
    ),
    (
      'Why am I not receiving ride requests?',
      'Make sure you are set to Online on the dashboard. If you have an active or stuck ride, go to My Rides and resume or cancel it first.',
    ),
    (
      'How do I accept a ride?',
      'When a new ride request arrives, a popup will appear with 30 seconds to decide. Tap Accept to take the ride or Decline to skip it.',
    ),
    (
      'What is the OTP for?',
      'After accepting a ride, show the 4-digit OTP to your passenger. They will confirm it before the trip starts. This ensures the right passenger boards.',
    ),
    (
      'How do I complete a trip?',
      'At the drop, tap "Complete Trip" on the Live Trip screen. If the customer wants to get down before the drop, tap "Customer wants to get down here" and wait for them to confirm.',
    ),
    (
      'What if my GPS is not working at the pickup or drop?',
      'The app asks you why it cannot read your position. Pick the reason and continue; support may review it later.',
    ),
    (
      'What if I accidentally navigate away during a trip?',
      'Your active trip is always accessible. Return to the dashboard and tap the banner showing your active ride, or go to My Rides and tap Resume.',
    ),
    (
      'How are my earnings calculated?',
      'Earnings are based on the estimated fare shown when the ride was booked. Tips are added on top. View your full breakdown in the Earnings screen.',
    ),
    (
      'How do I withdraw my earnings?',
      'Withdrawals are processed through the admin team. Raise a ticket in the Payment category with your requested amount.',
    ),
    (
      'How do I update my bank or KYC details?',
      'Raise a ticket in the Account category. Document updates and bank detail changes are handled by the admin team for security purposes.',
    ),
    (
      'What if the app crashes or freezes?',
      'Force-close and reopen the app. Your active trip state is preserved. If issues persist, raise a ticket.',
    ),
  ];
}
