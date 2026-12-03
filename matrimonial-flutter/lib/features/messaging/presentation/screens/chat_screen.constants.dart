import 'package:flutter/painting.dart' show Color;

/// The reactions offered on a message; same set as the customer web app.
const List<String> kQuickReactions = ['👍', '❤️', '😂', '😮', '😢', '🙏'];

/// How often the open chat re-reads its newest page (read receipts, reactions).
/// Same cadence as the customer web app.
const Duration kChatRefreshInterval = Duration(seconds: 8);

/// Colour of the double tick once the other member has read a message.
const Color kChatReadTickColor = Color(0xFF7FD8FF);
