import 'dart:async';
import 'dart:convert';

import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';

/// System-tray push notification handling — separate from
/// [InAppNotifications] (the in-memory feed behind the notification inbox
/// screen), which `main.dart` populates independently from its own
/// `FirebaseMessaging.onMessage` listener. Both listeners fire for every
/// message; this one only owns showing an actual OS notification.
///
/// Every method here is a safe no-op until a real Firebase project is wired
/// up (see PasupuKunkumaApp's `Firebase.initializeApp` try/catch in
/// main.dart) — `initialize()`/`setupFirebaseMessaging()` are only ever
/// called after that succeeds.
@pragma('vm:entry-point')
Future<void> firebaseMessagingBackgroundHandler(RemoteMessage message) async {
  await NotificationService.initialize();
  final title = message.notification?.title ?? '';
  final body = message.notification?.body ?? '';
  if (title.isEmpty) return;
  await NotificationService._show(data: message.data, title: title, body: body);
}

class NotificationService {
  static final _plugin = FlutterLocalNotificationsPlugin();

  /// Taps on notifications this class showed itself (the foreground path).
  /// A tap on an FCM-rendered tray notification does NOT come through here —
  /// that one arrives via `FirebaseMessaging.onMessageOpenedApp` — so the app
  /// listens to both.
  static final _taps = StreamController<Map<String, dynamic>>.broadcast();

  static Stream<Map<String, dynamic>> get taps => _taps.stream;

  /// New interest, mutual match, interest accepted — the events a user is
  /// most likely to want to know about immediately.
  static const _interestsChannelId = 'matrimony_interests';

  /// New chat message from a mutual match.
  static const _messagesChannelId = 'matrimony_messages';

  static Future<void> initialize() async {
    const androidSettings = AndroidInitializationSettings(
      '@mipmap/ic_launcher',
    );
    const iosSettings = DarwinInitializationSettings(
      requestAlertPermission: true,
      requestBadgePermission: true,
      requestSoundPermission: true,
    );

    await _plugin.initialize(
      settings: const InitializationSettings(
        android: androidSettings,
        iOS: iosSettings,
      ),
      onDidReceiveNotificationResponse: _onTap,
    );

    final android = _plugin
        .resolvePlatformSpecificImplementation<
          AndroidFlutterLocalNotificationsPlugin
        >();

    await android?.createNotificationChannel(
      const AndroidNotificationChannel(
        _interestsChannelId,
        'Interests & Matches',
        description: 'New interests, mutual matches, and interest responses',
        importance: Importance.high,
        playSound: true,
      ),
    );
    await android?.createNotificationChannel(
      const AndroidNotificationChannel(
        _messagesChannelId,
        'Messages',
        description: 'New messages from your matches',
        importance: Importance.high,
        playSound: true,
      ),
    );

    await _plugin
        .resolvePlatformSpecificImplementation<
          IOSFlutterLocalNotificationsPlugin
        >()
        ?.requestPermissions(alert: true, badge: true, sound: true);
  }

  static Future<void> setupFirebaseMessaging() async {
    await FirebaseMessaging.instance.requestPermission(
      alert: true,
      badge: true,
      sound: true,
    );
    FirebaseMessaging.onMessage.listen((RemoteMessage message) async {
      final title = message.notification?.title ?? '';
      final body = message.notification?.body ?? '';
      if (title.isEmpty) return;
      await _show(data: message.data, title: title, body: body);
    });
  }

  /// NEW_MESSAGE goes on the messages channel; everything else (NEW_INTEREST,
  /// INTEREST_ACCEPTED, NEW_MATCH, or an unrecognized/missing type) goes on
  /// the interests channel — the safer default since it's higher-visibility.
  ///
  /// The whole `data` map is carried through as the notification payload, not
  /// just the channel-picking `type`: without it a tap has nothing to route
  /// on, which is why tapping a notification used to just open the app on
  /// whatever screen it was last on.
  static Future<void> _show({
    required Map<String, dynamic> data,
    required String title,
    required String body,
  }) async {
    final onMessagesChannel = data['type'] == 'NEW_MESSAGE';
    final channelId = onMessagesChannel
        ? _messagesChannelId
        : _interestsChannelId;
    final channelName = onMessagesChannel ? 'Messages' : 'Interests & Matches';

    await _plugin.show(
      id: DateTime.now().millisecondsSinceEpoch ~/ 1000,
      title: title,
      body: body,
      notificationDetails: NotificationDetails(
        android: AndroidNotificationDetails(
          channelId,
          channelName,
          importance: Importance.high,
          priority: Priority.high,
          playSound: true,
        ),
        iOS: const DarwinNotificationDetails(
          presentSound: true,
          presentAlert: true,
        ),
      ),
      payload: jsonEncode(data),
    );
  }

  static void _onTap(NotificationResponse response) {
    final data = _decodePayload(response.payload);
    if (data != null) _taps.add(data);
  }

  /// The tap that cold-started the app: `_onTap` isn't registered yet when it
  /// happens, so the launch details have to be asked for once at startup.
  static Future<Map<String, dynamic>?> initialTapData() async {
    try {
      final details = await _plugin.getNotificationAppLaunchDetails();
      if (details == null || !details.didNotificationLaunchApp) return null;
      return _decodePayload(details.notificationResponse?.payload);
    } catch (_) {
      return null;
    }
  }

  static Map<String, dynamic>? _decodePayload(String? payload) {
    if (payload == null || payload.isEmpty) return null;
    try {
      final decoded = jsonDecode(payload);
      return decoded is Map ? Map<String, dynamic>.from(decoded) : null;
    } catch (_) {
      return null;
    }
  }
}
