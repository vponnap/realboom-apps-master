import 'package:flutter/foundation.dart' show kIsWeb;
import 'dart:convert';
import 'dart:typed_data';

import 'package:firebase_messaging/firebase_messaging.dart';
import 'package:flutter_local_notifications/flutter_local_notifications.dart';
import 'package:shared_preferences/shared_preferences.dart';

import '../constants/app_constants.dart';


class NotificationService {
  static final _plugin = FlutterLocalNotificationsPlugin();

  static const _rideAlertsChannelId = 'customer_ride_alerts';
  static const _rideEventsChannelId = 'customer_ride_events';
  static const _chatChannelId = 'customer_chat';
  static const _callChannelId = 'customer_incoming_call';
  static const _callNotificationId = 0;

  /// Channel of ride pushes (entityType RIDE, docs/RIDE_FLOW_FIXES_2026-11.md section 2); NMS names it on Android.
  static const rideUpdatesChannelId = 'ride_updates';
  static const _rideUpdatesChannelName = 'Ride updates';

  /// Set from main() so tapping a ride notification opens the ride (restore + route).
  static void Function(String? rideId)? onRideNotificationTapped;

  // Set from main() so notification taps can update Riverpod state.
  static void Function(String rideId, String callerRole)? onCallInviteTapped;

  // Populated when the app is cold-launched by tapping a call notification.
  static String? _pendingCallRideId;
  static String? _pendingCallCallerRole;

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
          } else if (data['kind'] == 'RIDE') {
            onRideNotificationTapped?.call(data['rideId']?.toString());
          }
        } catch (_) {}
      },
    );

    // Check if the app was cold-launched by tapping a call invite notification.
    final launchDetails = await _plugin.getNotificationAppLaunchDetails();
    if (launchDetails?.didNotificationLaunchApp == true) {
      final payload = launchDetails?.notificationResponse?.payload;
      if (payload != null) {
        try {
          final data = jsonDecode(payload) as Map<String, dynamic>;
          if (data['type'] == 'CALL_INVITE') {
            _pendingCallRideId = data['rideId'] as String? ?? '';
            _pendingCallCallerRole = data['callerRole'] as String? ?? '';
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

    // MAX importance — driver assigned / ride cancelled by driver
    await android?.createNotificationChannel(AndroidNotificationChannel(
      _rideAlertsChannelId,
      'Ride Alerts',
      description: 'Driver assignment and urgent ride updates',
      importance: Importance.max,
      playSound: true,
      enableVibration: true,
      vibrationPattern: Int64List.fromList([0, 400, 200, 400]),
    ));

    // HIGH importance — every ride push NMS sends (entityType RIDE) names this channel.
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      rideUpdatesChannelId,
      _rideUpdatesChannelName,
      description: 'Live updates about your current ride',
      importance: Importance.high,
      playSound: true,
    ));

    // HIGH importance — ride started, completed
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      _rideEventsChannelId,
      'Ride Updates',
      description: 'Ride status updates',
      importance: Importance.high,
      playSound: true,
    ));

    // DEFAULT importance — chat messages
    await android?.createNotificationChannel(const AndroidNotificationChannel(
      _chatChannelId,
      'Chat Messages',
      description: 'Messages from your driver',
      importance: Importance.high,
      playSound: true,
    ));

    await _plugin
        .resolvePlatformSpecificImplementation<
            IOSFlutterLocalNotificationsPlugin>()
        ?.requestPermissions(alert: true, badge: true, sound: true);
  }

  static Future<void> requestFcmPermission() async {
    await FirebaseMessaging.instance
        .requestPermission(alert: true, badge: true, sound: true);
  }

  // Generic alert — used for FCM fallback and background messages
  static Future<void> showRideAlertNotification({
    required String title,
    required String body,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideAlertsChannelId,
      channelName: 'Ride Alerts',
      title: title,
      body: body,
      importance: Importance.max,
      priority: Priority.max,
    );
  }

  /// A ride lifecycle update on the [rideUpdatesChannelId] channel; tapping it opens the ride.
  static Future<void> showRideUpdateNotification({
    required String title,
    required String body,
    String? rideId,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: rideUpdatesChannelId,
      channelName: _rideUpdatesChannelName,
      title: title,
      body: body,
      importance: Importance.high,
      priority: Priority.high,
      payload: jsonEncode({'kind': 'RIDE', 'rideId': rideId}),
    );
  }

  static Future<void> showDriverAssignedNotification({
    required String driverName,
    required String vehicleNumber,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideAlertsChannelId,
      channelName: 'Ride Alerts',
      title: 'Driver On the Way!',
      body: '$driverName ($vehicleNumber) is heading to your pickup',
      importance: Importance.max,
      priority: Priority.max,
    );
  }

  static Future<void> showDriverEnRouteNotification() async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideEventsChannelId,
      channelName: 'Ride Updates',
      title: 'Driver On the Way',
      body: 'Your driver is heading to your pickup location.',
      importance: Importance.high,
      priority: Priority.high,
    );
  }

  static Future<void> showDriverArrivedNotification() async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideAlertsChannelId,
      channelName: 'Ride Alerts',
      title: 'Driver Has Arrived',
      body: 'Your driver is waiting at the pickup location.',
      importance: Importance.max,
      priority: Priority.max,
    );
  }

  static Future<void> showRideStartedNotification() async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideEventsChannelId,
      channelName: 'Ride Updates',
      title: 'Ride Started',
      body: 'Your trip is underway. Have a safe journey!',
      importance: Importance.high,
      priority: Priority.high,
    );
  }

  static Future<void> showRideCompletedNotification({double? fare}) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    final fareText = fare != null ? ' — Rs ${fare.toStringAsFixed(0)}' : '';
    await _showOnChannel(
      channelId: _rideEventsChannelId,
      channelName: 'Ride Updates',
      title: 'Ride Completed',
      body: 'You have arrived at your destination$fareText',
      importance: Importance.high,
      priority: Priority.high,
    );
  }

  static Future<void> showNoDriverFoundNotification() async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideAlertsChannelId,
      channelName: 'Ride Alerts',
      title: 'No Drivers Available',
      body: "We couldn't find a driver for your ride. Please try again.",
      importance: Importance.max,
      priority: Priority.max,
    );
  }

  static Future<void> showRideCancelledByDriverNotification() async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _rideAlertsChannelId,
      channelName: 'Ride Alerts',
      title: 'Driver Cancelled',
      body: 'Your driver has cancelled the ride. We are finding another driver.',
      importance: Importance.max,
      priority: Priority.max,
    );
  }

  static Future<void> showChatMessageNotification({
    required String title,
    required String body,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    await _showOnChannel(
      channelId: _chatChannelId,
      channelName: 'Chat Messages',
      title: title,
      body: body,
      importance: Importance.high,
      priority: Priority.high,
    );
  }

  static Future<void> showCallInviteNotification({
    required String rideId,
    required String callerRole,
  }) async {
    // flutter_local_notifications has no web implementation; calling it there throws an uncaught async error.
    if (kIsWeb) return;
    final label = callerRole == ActorRoles.driver ? 'Driver' : 'Customer';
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

  /// Call after setting [onCallInviteTapped] to fire any invite that arrived
  /// while the app was terminated (cold-launch via notification tap).
  static void drainPendingCallInvite() {
    if (_pendingCallRideId != null && _pendingCallCallerRole != null) {
      onCallInviteTapped?.call(_pendingCallRideId!, _pendingCallCallerRole!);
      _pendingCallRideId = null;
      _pendingCallCallerRole = null;
    }
  }

  static Future<void> _showOnChannel({
    required String channelId,
    required String channelName,
    required String title,
    required String body,
    required Importance importance,
    required Priority priority,
    String? payload,
  }) async {
    final androidDetails = AndroidNotificationDetails(
      channelId,
      channelName,
      importance: importance,
      priority: priority,
      playSound: true,
      enableVibration: true,
    );
    await _plugin.show(
      DateTime.now().millisecondsSinceEpoch ~/ 1000,
      title,
      body,
      NotificationDetails(
        android: androidDetails,
        iOS: const DarwinNotificationDetails(
          presentSound: true,
          presentAlert: true,
          interruptionLevel: InterruptionLevel.timeSensitive,
        ),
      ),
      payload: payload,
    );
  }

  static Future<void> storeNotification({
    required String title,
    required String body,
    required String type,
    Map<String, dynamic> data = const {},
  }) async {
    if (title.isEmpty) return;
    final prefs = await SharedPreferences.getInstance();
    final stored = prefs.getStringList('notification_inbox') ?? [];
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
    final stored = prefs.getStringList('notification_inbox') ?? [];
    return stored.map((s) => Map<String, dynamic>.from(jsonDecode(s) as Map)).toList();
  }

  static Future<void> markAllRead() async {
    final prefs = await SharedPreferences.getInstance();
    final stored = prefs.getStringList('notification_inbox') ?? [];
    final updated = stored.map((s) {
      final m = Map<String, dynamic>.from(jsonDecode(s) as Map);
      m['read'] = true;
      return jsonEncode(m);
    }).toList();
    await prefs.setStringList('notification_inbox', updated);
  }

  static Future<int> getUnreadCount() async {
    final prefs = await SharedPreferences.getInstance();
    final stored = prefs.getStringList('notification_inbox') ?? [];
    return stored.where((s) {
      final m = Map<String, dynamic>.from(jsonDecode(s) as Map);
      return m['read'] == false;
    }).length;
  }
}
