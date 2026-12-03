/// Fixed vocabulary of the customer help desk
/// (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.5 and 7.6): routes,
/// backend codes, limits and the user-facing copy.
///
/// This app has no localization framework yet (all copy is English, see
/// ServiceAreaStrings and WalletCreditsStrings for the same pattern), so every
/// string lives here in one place, ready to move into translation files when
/// localization is introduced. Backend codes (ticket category and status) are
/// never translated: they are shown through the label maps below, falling back
/// to the code itself.
library;

/// Named routes of the help-desk screens (also the audit screen keys' route templates).
class SupportRoutes {
  const SupportRoutes._();

  static const String myTickets = '/support/tickets';
  static const String ticketThreadTemplate = '/support/tickets/:ticketId';
  static const String ticketIdParam = 'ticketId';

  static String ticketThread(String ticketId) => '/support/tickets/${Uri.encodeComponent(ticketId)}';
}

/// Ticket categories accepted by POST /helpdesk/tickets.
class TicketCategories {
  const TicketCategories._();

  static const String ride = 'RIDE';
  static const String payment = 'PAYMENT';
  static const String account = 'ACCOUNT';
  static const String safety = 'SAFETY';
  static const String other = 'OTHER';

  static const List<String> values = [ride, payment, account, safety, other];

  /// Label of each category code; an unknown code is shown as it came.
  static const Map<String, String> labels = {
    ride: 'Ride',
    payment: 'Payment',
    account: 'Account',
    safety: 'Safety',
    other: 'Other',
  };

  static String label(String? code) => labels[code] ?? code ?? '';
}

/// Ticket statuses (OPEN|IN_PROGRESS|RESOLVED|CLOSED).
class TicketStatuses {
  const TicketStatuses._();

  static const String open = 'OPEN';
  static const String inProgress = 'IN_PROGRESS';
  static const String resolved = 'RESOLVED';
  static const String closed = 'CLOSED';

  static const Map<String, String> labels = {
    open: 'Open',
    inProgress: 'In progress',
    resolved: 'Resolved',
    closed: 'Closed',
  };

  static String label(String? code) => labels[code] ?? code ?? '';
}

/// Senders of a ticket message.
class TicketSenders {
  const TicketSenders._();

  static const String requester = 'REQUESTER';
  static const String support = 'SUPPORT';
}

/// Help-desk error codes and limits.
class SupportCodes {
  const SupportCodes._();

  /// POST /messages on a closed ticket (HTTP 409).
  static const String ticketClosed = 'TICKET_CLOSED';
  static const int ticketClosedHttpStatus = 409;

  /// GET /tickets page size (the server caps it at 50).
  static const int pageSize = 20;

  /// A message body is 1..2000 characters.
  static const int maxMessageLength = 2000;
  static const int maxSubjectLength = 120;

  /// Characters of a ride id shown on a ticket about it.
  static const int shortRideIdLength = 8;

  /// The open ticket thread is re-read this often.
  static const Duration threadPollInterval = Duration(seconds: 10);
}

/// User-facing copy of the help desk.
class SupportStrings {
  const SupportStrings._();

  // Support tab
  static const String raiseTicket = 'Raise Ticket';
  static const String raiseTicketSubtitle = 'Report an issue';
  static const String trackTicket = 'Track Ticket';
  static const String trackTicketSubtitle = 'Check status';

  // Raise ticket form
  static const String raiseTicketTitle = 'Raise a Ticket';
  static const String subject = 'Subject';
  static const String subjectHint = 'e.g. Booking cancellation issue';
  static const String category = 'Category';
  static const String description = 'Description';
  static const String descriptionHint = 'Describe your issue...';
  static const String rideIdOptional = 'Ride ID (optional)';

  /// Read-only line on a ticket opened from a ride (9.10); [shortId] is the start of the ride id.
  static String aboutRide(String shortId) => 'About ride $shortId';
  static const String submit = 'Submit Ticket';
  static const String submitting = 'Submitting...';
  static const String subjectRequired = 'Enter a subject';
  static const String messageRequired = 'Describe your issue';
  static String tooLong(int max) => 'Keep it under $max characters';
  static const String created = 'Ticket created. Our support team will reply here.';
  static const String createFailed = 'Could not create the ticket. Please try again.';
  static const String view = 'View';

  // My tickets
  static const String myTicketsTitle = 'My tickets';
  static const String myTicketsSubtitle = 'Your conversations with support';
  static const String newTicket = 'New ticket';
  static const String noTickets = 'No tickets yet';
  static const String noTicketsBody = 'Raise a ticket and our support team will reply here.';
  static const String loadFailed = 'Could not load your tickets.';
  static const String retry = 'Retry';
  static const String loadMore = 'Load more';
  static const String unread = 'New reply';

  // Ticket thread
  static const String threadTitle = 'Support ticket';
  static const String you = 'You';
  static const String supportTeam = 'Support';
  static const String noMessages = 'No messages yet';
  static const String messageHint = 'Write a message';
  static const String send = 'Send';
  static const String sendFailed = 'Could not send your message. Please try again.';
  static const String threadLoadFailed = 'Could not load this ticket.';
  static const String closedNotice = 'This ticket is closed. Raise a new ticket if you still need help.';

  // Contacts
  static const String callSupport = 'Call Support';
  static const String emailUs = 'Email Us';
  static const String whatsapp = 'WhatsApp';
  static const String launchFailed = 'Could not open this contact option';
  static const String safetySupport = 'Safety support';
  static const String safetySupportSubtitle = 'Call rider assistance';
}

/// Copy of the contact options' load states (B5).
class SupportContactStrings {
  const SupportContactStrings._();

  static const String unavailable = 'Support contacts are unavailable.';
  static const String retry = 'Retry';
  static const String notConfigured =
      'Support contacts are not set up yet. Raise a ticket and our support team will reply here.';
}
