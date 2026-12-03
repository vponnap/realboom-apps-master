import 'dart:convert';
import 'dart:typed_data';

import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter/foundation.dart' show kIsWeb;
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../constants/app_constants.dart';
import '../models/money.dart';
import '../../features/subscription/subscription_constants.dart';


class NotificationService {
  static final _plugin = FlutterLocalNotificationsPlugin();

  static const _rideRequestsChannelId = 'driver_ride_requests';
  static const _rideEventsChannelId = 'driver_ride_events';
  static const _chatChannelId = 'driver_chat';

  /// Channel id NMS puts on ride pushes; a wire value shared with the customer app, never rename it.
  static const String rideUpdatesChannelId = 'ride_updates';
  static const _callChannelId = 'driver_incoming_call';
  static const _callNotificationId = 0;

  static void Function(String rideId, String callerRole)? onCallInviteTapped;

  /// Fired when the driver taps any notification other than a call invite
  /// (new ride request, ride event, chat message) — lets the app navigate
  /// to the screen the notification is actually about, instead of just
  /// opening to whatever screen the app happened to be on.
  static void Function(Map<String, dynamic> data)? onNotificationTapped;

  static String? _pendingCallRideId;
  static String? _pendingCallCallerRole;
  static Map<String, dynamic>? _pendingNotificationData;

  static Future<void> initialize() async {
    const androidSettings =
        AndroidInitializationSettings('@mipmap/ic_launcher');
    const iosSettings = DarwinInitializationSettings(
      requestAlertPermission: true,
      requestBadgePermission: true,
      requestSoundPermission: true,
    );

    await _plugin.initialize(
      const InitializationSettings(android: androidSettings, iOS: iosSettings),
      onDidReceiveNotificationResponse: (response) {
        final payload = response.payload;
        if (payload == null) return;
        try {
          final data = jsonDecode(payload) as Map<String, dynamic>;
          if (data['type'] == 'CALL_INVITE') {
            onCallInviteTapped?.call(
              data['rideId'] as String? ?? '',
              data['callerRole'] as String? ?? '',
            );
          } else {
            onNotificationTapped?.call(data);
          }
        } catch (_) {}
      },
    );

    // Check if the app was cold-launched by tapping a notification.
    final launchDetails = await _plugin.getNotificationAppLaunchDetails();
    if (launchDetails?.didNotificationLaunchApp == true) {
      final payload = launchDetails?.notificationResponse?.payload;
      if (payload != null) {
        try {
          final data = jsonDecode(payload) as Map<String, dynamic>;
          if (data['type'] == 'CALL_INVITE') {
            _pendingCallRideId = data['rideId'] as String? ?? '';
            _pendingCallCallerRole = data['callerRole'] as String? ?? '';
          } else {
            _pendingNotificationData = data;
          }
        } catch (_) {}
      }
    }

    final android = _plugin.resolvePlatformSpecificImplementation<
        AndroidFlutterLocalNotificationsPlugin>();

    await android?.createNotificationChannel(AndroidNotificationChannel(
      _callChannelId,
      'Incoming Calls',
      description: 'Voice call alerts',
      importance: Importance.max,
      playSound: false,
      enableVibration: true,
      vibrationPattern: Int64List.fromList([0, 500, 500, 500]),
    ));

    // MAX importance channel for ride requests — overrides DND and plays sound
    await android?.createNotificationChannel(AndroidNotificationChannel(
      _rideRequestsChannelId,
      'New Ride Requests',
      description: 'Alerts for incoming ride requests',
      importance: Importance.max,
      playSound: true,
      enableVibration: true,
      vibrationPattern: Int64List.fromList([0, 500, 200, 500, 200, 500]),
    ));

    // HIGH importance channel for status events (cancellations, etc.)
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      _rideEventsChannelId,
      'Ride Events',
      description: 'Ride status updates and events',
      importance: Importance.high,
      playSound: true,
    ));

    // Pushes NMS sends for a ride (entityType RIDE) name this channel (docs/RIDE_FLOW_FIXES_2026-11.md, section 2).
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      rideUpdatesChannelId,
      'Ride Updates',
      description: 'Live updates about your current ride',
      importance: Importance.high,
      playSound: true,
    ));

    // Chat message notifications
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      _chatChannelId,
      'Chat Messages',
      description: 'Messages from your customer',
      importance: Importance.high,
      playSound: true,
    ));

    await _plugin
        .resolvePlatformSpecificImplementation<
            IOSFlutterLocalNotificationsPlugin>()
        ?.requestPermissions(alert: true, badge: true, sound: true);
  }

  static Future<void> showRideRequestNotification({
    required String rideId,
    required String pickup,
    required String drop,
    Money? amount,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    final androidDetails = AndroidNotificationDetails(
      _rideRequestsChannelId,
      'New Ride Requests',
      importance: Importance.max,
      priority: Priority.max,
      fullScreenIntent: true,
      playSound: true,
      enableVibration: true,
      vibrationPattern: Int64List.fromList([0, 500, 200, 500, 200, 500]),
      category: AndroidNotificationCategory.call,
      autoCancel: false,
    );
    await _plugin.show(
      rideId.hashCode,
      'New Ride Request',
      '${Money.formatOrZero(amount, decimalDigits: 0)} · $pickup → $drop',
      NotificationDetails(
        android: androidDetails,
        iOS: const DarwinNotificationDetails(
          presentSound: true,
          presentAlert: true,
          interruptionLevel: InterruptionLevel.timeSensitive,
        ),
      ),
      payload: jsonEncode({'type': 'NEW_RIDE_REQUEST', 'rideId': rideId}),
    );
  }

  /// The day-before reminder of a driver subscription renewal; tapping it opens "My subscription".
  static Future<void> showSubscriptionReminder({required String title, required String body}) async {
    if (kIsWeb) return;
    const details = AndroidNotificationDetails(
      _rideEventsChannelId,
      'Ride Events',
      importance: Importance.high,
      priority: Priority.high,
    );
    await _plugin.show(
      DateTime.now().millisecondsSinceEpoch ~/ 1000,
      title,
      body,
      const NotificationDetails(
        android: details,
        iOS: DarwinNotificationDetails(presentAlert: true),
      ),
      payload: jsonEncode({'type': SubscriptionCodes.reminderEvent}),
    );
  }

  static Future<void> showRideEventNotification({
    required String title,
    required String body,
    String? rideId,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    const details = AndroidNotificationDetails(
      _rideEventsChannelId,
      'Ride Events',
      importance: Importance.high,
      priority: Priority.high,
      playSound: true,
    );
    await _plugin.show(
      DateTime.now().millisecondsSinceEpoch ~/ 1000,
      title,
      body,
      const NotificationDetails(
        android: details,
        iOS: DarwinNotificationDetails(presentSound: true, presentAlert: true),
      ),
      payload: jsonEncode({'type': 'RIDE_EVENT', 'rideId': rideId ?? ''}),
    );
  }

  static Future<void> cancelRideRequestNotification(String rideId) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _plugin.cancel(rideId.hashCode);
  }

  static Future<void> showChatMessageNotification({
    required String title,
    required String body,
    String? rideId,
    String? senderName,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    const details = AndroidNotificationDetails(
      _chatChannelId,
      'Chat Messages',
      importance: Importance.high,
      priority: Priority.high,
      playSound: true,
    );
    await _plugin.show(
      DateTime.now().millisecondsSinceEpoch ~/ 1000,
      title,
      body,
      const NotificationDetails(
        android: details,
        iOS: DarwinNotificationDetails(presentSound: true, presentAlert: true),
      ),
      payload: jsonEncode({
        'type': 'CHAT_MESSAGE',
        'rideId': rideId ?? '',
        'senderName': senderName ?? 'Customer',
      }),
    );
  }

  static Future<void> showCallInviteNotification({
    required String rideId,
    required String callerRole,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    final label = callerRole == ActorRoles.customer ? 'Customer' : 'Passenger';
    await _plugin.show(
      _callNotificationId,
      'Incoming Call',
      '$label is calling — tap to answer',
      NotificationDetails(
        android: AndroidNotificationDetails(
          _callChannelId,
          'Incoming Calls',
          importance: Importance.max,
          priority: Priority.max,
          fullScreenIntent: true,
          category: AndroidNotificationCategory.call,
          playSound: false,
          enableVibration: true,
          vibrationPattern: Int64List.fromList([0, 500, 500, 500]),
          autoCancel: true,
        ),
        iOS: const DarwinNotificationDetails(
          presentAlert: true,
          presentSound: false,
          interruptionLevel: InterruptionLevel.critical,
        ),
      ),
      payload: jsonEncode({'type': 'CALL_INVITE', 'rideId': rideId, 'callerRole': callerRole}),
    );
  }

  static Future<void> cancelCallInviteNotification() async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _plugin.cancel(_callNotificationId);
  }

  static void drainPendingCallInvite() {
    if (_pendingCallRideId != null && _pendingCallCallerRole != null) {
      onCallInviteTapped?.call(_pendingCallRideId!, _pendingCallCallerRole!);
      _pendingCallRideId = null;
      _pendingCallCallerRole = null;
    }
  }

  /// Delivers a cold-start notification tap (app was killed, driver tapped
  /// a ride/event/chat notification to launch it) once the router/navigator
  /// is actually mounted — call this after the first frame, not before
  /// runApp like [drainPendingCallInvite], since this path pushes a route
  /// rather than just setting reactive provider state.
  static void drainPendingNotificationTap() {
    if (_pendingNotificationData != null) {
      onNotificationTapped?.call(_pendingNotificationData!);
      _pendingNotificationData = null;
    }
  }

  // ---------------------------------------------------------------------------
  // Firebase Cloud Messaging
  // ---------------------------------------------------------------------------

  static Future<void> requestFcmPermission() async {
    await FirebaseMessaging.instance.requestPermission(
      alert: true,
      badge: true,
      sound: true,
    );
  }

  static Future<void> storeNotification({
    required String title,
    required String body,
    required String type,
    Map<String, dynamic> data = const {},
  }) async {
    final prefs = await SharedPreferences.getInstance();
    final List<String> stored =
        prefs.getStringList('notification_inbox') ?? [];
    final entry = jsonEncode({
      'title': title,
      'body': body,
      'type': type,
      'rideId': data['rideId'] ?? '',
      'timestamp': DateTime.now().toIso8601String(),
      'read': false,
    });
    stored.insert(0, entry);
    if (stored.length > 50) stored.removeRange(50, stored.length);
    await prefs.setStringList('notification_inbox', stored);
  }

  static Future<List<Map<String, dynamic>>> getStoredNotifications() async {
    final prefs = await SharedPreferences.getInstance();
    final List<String> stored =
        prefs.getStringList('notification_inbox') ?? [];
    return stored
        .map((s) => Map<String, dynamic>.from(jsonDecode(s) as Map))
        .toList();
  }

  static Future<void> markAllRead() async {
    final prefs = await SharedPreferences.getInstance();
    final List<String> stored =
        prefs.getStringList('notification_inbox') ?? [];
    final updated = stored.map((s) {
      final m = Map<String, dynamic>.from(jsonDecode(s) as Map);
      m['read'] = true;
      return jsonEncode(m);
    }).toList();
    await prefs.setStringList('notification_inbox', updated);
  }

  static Future<int> getUnreadCount() async {
    final prefs = await SharedPreferences.getInstance();
    final List<String> stored =
        prefs.getStringList('notification_inbox') ?? [];
    return stored.where((s) {
      final m = Map<String, dynamic>.from(jsonDecode(s) as Map);
      return m['read'] == false;
    }).length;
  }
}
