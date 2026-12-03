import 'package:dio/dio.dart';

/// Wire values of the help desk (docs/RIDE_COMPLETION_SHARING_SUPPORT_CASH.md 7.5).
/// Never translate them: screens show a label through [SupportStrings].
class TicketCategories {
  const TicketCategories._();

  static const String ride = 'RIDE';
  static const String payment = 'PAYMENT';
  static const String account = 'ACCOUNT';
  static const String safety = 'SAFETY';
  static const String other = 'OTHER';

  static const List<String> all = [ride, payment, account, safety, other];
}

class TicketStatuses {
  const TicketStatuses._();

  static const String open = 'OPEN';
  static const String inProgress = 'IN_PROGRESS';
  static const String resolved = 'RESOLVED';
  static const String closed = 'CLOSED';
}

class TicketSenders {
  const TicketSenders._();

  static const String requester = 'REQUESTER';
  static const String support = 'SUPPORT';
}

class HelpdeskErrorCodes {
  const HelpdeskErrorCodes._();

  static const String ticketClosed = 'TICKET_CLOSED';
}

/// Limits of the help desk API.
class HelpdeskLimits {
  const HelpdeskLimits._();

  /// The server caps a page at 50; the app asks for 20.
  static const int pageSize = 20;
  static const int messageMaxLength = 2000;
  static const int subjectMaxLength = 120;

  /// The ticket thread re-reads its messages this often while open.
  static const Duration threadPollInterval = Duration(seconds: 10);

  /// How many recent rides the "related ride" picker offers.
  static const int rideOptions = 20;
}

/// The organization's helpline (Config `GET /api/v1/config/public/support-contacts`).
class SupportContacts {
  const SupportContacts({this.phone, this.email, this.whatsapp});

  final String? phone;
  final String? email;
  final String? whatsapp;

  bool get isEmpty => phone == null && email == null && whatsapp == null;

  factory SupportContacts.fromJson(Map<String, dynamic> json) => SupportContacts(
        phone: _text(json['supportPhone']),
        email: _text(json['supportEmail']),
        whatsapp: _text(json['supportWhatsapp']),
      );

  Uri? get phoneUri => phone == null ? null : Uri(scheme: 'tel', path: phone!.replaceAll(' ', ''));
  Uri? get emailUri => email == null ? null : Uri(scheme: 'mailto', path: email);

  /// WhatsApp click-to-chat link (digits only, as wa.me expects).
  Uri? get whatsappUri {
    final digits = whatsapp?.replaceAll(RegExp(r'[^0-9]'), '');
    return digits == null || digits.isEmpty ? null : Uri.https('wa.me', '/$digits');
  }
}

class SupportTicket {
  const SupportTicket({
    required this.id,
    required this.subject,
    required this.category,
    required this.status,
    this.rideId,
    this.createdAt,
    this.updatedAt,
    this.lastMessageAt,
    this.unreadForRequester = false,
  });

  final String id;
  final String subject;
  final String category;
  final String status;
  final String? rideId;
  final DateTime? createdAt;
  final DateTime? updatedAt;
  final DateTime? lastMessageAt;
  final bool unreadForRequester;

  bool get isClosed => status == TicketStatuses.closed;

  factory SupportTicket.fromJson(Map<String, dynamic> json) => SupportTicket(
        id: (json['id'] ?? '').toString(),
        subject: (json['subject'] ?? '').toString(),
        category: (json['category'] ?? TicketCategories.other).toString(),
        status: (json['status'] ?? TicketStatuses.open).toString(),
        rideId: _text(json['rideId']),
        createdAt: _time(json['createdAt']),
        updatedAt: _time(json['updatedAt']),
        lastMessageAt: _time(json['lastMessageAt']),
        unreadForRequester: json['unreadForRequester'] == true,
      );

  SupportTicket withStatus(String newStatus) => SupportTicket(
        id: id,
        subject: subject,
        category: category,
        status: newStatus,
        rideId: rideId,
        createdAt: createdAt,
        updatedAt: updatedAt,
        lastMessageAt: lastMessageAt,
        unreadForRequester: unreadForRequester,
      );
}

class TicketMessage {
  const TicketMessage({
    required this.id,
    required this.sender,
    required this.body,
    this.senderName,
    this.createdAt,
  });

  final String id;
  final String sender;
  final String body;
  final String? senderName;
  final DateTime? createdAt;

  bool get fromMe => sender == TicketSenders.requester;

  factory TicketMessage.fromJson(Map<String, dynamic> json) => TicketMessage(
        id: (json['id'] ?? '').toString(),
        sender: (json['sender'] ?? TicketSenders.support).toString(),
        body: (json['body'] ?? '').toString(),
        senderName: _text(json['senderName']),
        createdAt: _time(json['createdAt']),
      );
}

class TicketPage {
  const TicketPage({required this.items, required this.page, required this.size, required this.total});

  final List<SupportTicket> items;
  final int page;
  final int size;
  final int total;

  factory TicketPage.fromJson(Map<String, dynamic> json) {
    final raw = json['items'];
    final items = raw is List
        ? raw.whereType<Map>().map((e) => SupportTicket.fromJson(Map<String, dynamic>.from(e))).toList()
        : <SupportTicket>[];
    return TicketPage(
      items: items,
      page: (json['page'] as num?)?.toInt() ?? 0,
      size: (json['size'] as num?)?.toInt() ?? items.length,
      total: (json['total'] as num?)?.toInt() ?? items.length,
    );
  }
}

/// A failed help desk call: the envelope's `errorCode` / `message`.
class HelpdeskException implements Exception {
  const HelpdeskException({this.code, this.statusCode, this.message, this.isNetwork = false});

  final String? code;
  final int? statusCode;
  final String? message;
  final bool isNetwork;

  bool get isTicketClosed => code == HelpdeskErrorCodes.ticketClosed;

  factory HelpdeskException.fromDio(DioException error) {
    final response = error.response;
    if (response == null) return const HelpdeskException(isNetwork: true);
    final data = response.data;
    if (data is! Map) return HelpdeskException(statusCode: response.statusCode);
    final message = _text(data['message']) ?? _text(data['errorMsg']);
    var code = _text(data['errorCode']) ?? _text(data['code']);
    if (code == null && message != null && message.contains(HelpdeskErrorCodes.ticketClosed)) {
      code = HelpdeskErrorCodes.ticketClosed;
    }
    return HelpdeskException(code: code, statusCode: response.statusCode, message: message);
  }

  @override
  String toString() => 'HelpdeskException(code: $code, status: $statusCode, message: $message)';
}

String? _text(Object? value) {
  final text = value?.toString().trim();
  return text == null || text.isEmpty ? null : text;
}

DateTime? _time(Object? value) => value == null ? null : DateTime.tryParse(value.toString());
