import '../../cab_booking/domain/json_readers.dart';
import '../support_constants.dart';

DateTime? _date(Object? value) {
  final text = readString(value);
  return text == null ? null : DateTime.tryParse(text);
}

/// A support ticket of the signed-in customer (7.5).
class SupportTicket {
  const SupportTicket({
    required this.id,
    required this.subject,
    this.category,
    this.status,
    this.rideId,
    this.createdAt,
    this.updatedAt,
    this.lastMessageAt,
    this.unreadForRequester = false,
  });

  final String id;
  final String subject;

  /// Backend code (RIDE, PAYMENT, ...), shown through [TicketCategories.label].
  final String? category;

  /// Backend code (OPEN, IN_PROGRESS, RESOLVED, CLOSED), shown through [TicketStatuses.label].
  final String? status;
  final String? rideId;
  final DateTime? createdAt;
  final DateTime? updatedAt;
  final DateTime? lastMessageAt;

  /// Support replied and the customer has not seen it yet.
  final bool unreadForRequester;

  /// No more messages can be added.
  bool get isClosed => status?.toUpperCase() == TicketStatuses.closed;

  factory SupportTicket.fromJson(Map<String, dynamic> json) => SupportTicket(
        id: readString(json['id']) ?? '',
        subject: readString(json['subject']) ?? '',
        category: readString(json['category']),
        status: readString(json['status']),
        rideId: readString(json['rideId']),
        createdAt: _date(json['createdAt']),
        updatedAt: _date(json['updatedAt']),
        lastMessageAt: _date(json['lastMessageAt']),
        unreadForRequester: readBool(json['unreadForRequester']) ?? false,
      );

  SupportTicket copyWith({String? status}) => SupportTicket(
        id: id,
        subject: subject,
        category: category,
        status: status ?? this.status,
        rideId: rideId,
        createdAt: createdAt,
        updatedAt: updatedAt,
        lastMessageAt: lastMessageAt,
        unreadForRequester: unreadForRequester,
      );
}

/// One message of a ticket thread; internal staff notes are never returned.
class TicketMessage {
  const TicketMessage({
    required this.id,
    required this.sender,
    required this.body,
    this.senderName,
    this.createdAt,
  });

  final String id;

  /// REQUESTER or SUPPORT.
  final String sender;
  final String? senderName;
  final String body;
  final DateTime? createdAt;

  bool get fromRequester => sender.toUpperCase() == TicketSenders.requester;

  factory TicketMessage.fromJson(Map<String, dynamic> json) => TicketMessage(
        id: readString(json['id']) ?? '',
        sender: readString(json['sender']) ?? TicketSenders.support,
        senderName: readString(json['senderName']),
        body: readString(json['body']) ?? '',
        createdAt: _date(json['createdAt']),
      );
}

/// One page of the customer's tickets, newest first.
class TicketPage {
  const TicketPage({required this.items, required this.page, required this.size, required this.total});

  final List<SupportTicket> items;
  final int page;
  final int size;
  final int total;

  bool get hasMore => (page + 1) * size < total;

  factory TicketPage.fromJson(Map<String, dynamic> json, {required int requestedPage, required int requestedSize}) {
    final items = (json['items'] as List? ?? const [])
        .whereType<Map>()
        .map((e) => SupportTicket.fromJson(Map<String, dynamic>.from(e)))
        .toList();
    return TicketPage(
      items: items,
      page: (readDouble(json['page']) ?? requestedPage).toInt(),
      size: (readDouble(json['size']) ?? requestedSize).toInt(),
      total: (readDouble(json['total']) ?? items.length).toInt(),
    );
  }
}

/// The organization's helpline (7.6); each value is optional and its button is
/// hidden when it is missing.
class SupportContacts {
  const SupportContacts({this.phone, this.email, this.whatsapp});

  static const SupportContacts none = SupportContacts();

  final String? phone;
  final String? email;
  final String? whatsapp;

  bool get isEmpty => phone == null && email == null && whatsapp == null;

  factory SupportContacts.fromJson(Map<String, dynamic> json) => SupportContacts(
        phone: readString(json['supportPhone']),
        email: readString(json['supportEmail']),
        whatsapp: readString(json['supportWhatsapp']),
      );
}

/// Kinds of contact option.
enum SupportContactKind { phone, email, whatsapp }

/// A contact button: what it shows and the URI it opens.
class SupportContactAction {
  const SupportContactAction({required this.kind, required this.value, required this.uri});

  final SupportContactKind kind;

  /// The phone number / address as configured, shown under the label.
  final String value;
  final Uri uri;
}

/// The contact buttons to show for [contacts], in the order call, email,
/// WhatsApp; a missing value has no button.
List<SupportContactAction> supportContactActions(SupportContacts contacts) {
  final phone = contacts.phone;
  final email = contacts.email;
  final whatsapp = contacts.whatsapp;
  final whatsappDigits = whatsapp?.replaceAll(RegExp(r'[^0-9]'), '');
  return [
    if (phone != null)
      SupportContactAction(
        kind: SupportContactKind.phone,
        value: phone,
        uri: Uri(scheme: 'tel', path: phone.replaceAll(RegExp(r'[\s\-()]'), '')),
      ),
    if (email != null)
      SupportContactAction(kind: SupportContactKind.email, value: email, uri: Uri(scheme: 'mailto', path: email)),
    if (whatsapp != null && whatsappDigits!.isNotEmpty)
      SupportContactAction(
        kind: SupportContactKind.whatsapp,
        value: whatsapp,
        uri: Uri.https('wa.me', '/$whatsappDigits'),
      ),
  ];
}
