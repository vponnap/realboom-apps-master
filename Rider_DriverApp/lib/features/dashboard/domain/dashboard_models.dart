import '../../../core/models/money.dart';
import '../../subscription/domain/subscription_models.dart';

class DriverPaymentRecord {
  const DriverPaymentRecord({
    required this.id,
    this.rideId,
    this.amount,
    this.createdAt,
  });

  final String id;
  final String? rideId;
  final Money? amount;
  final DateTime? createdAt;

  factory DriverPaymentRecord.fromJson(Map<String, dynamic> json) {
    return DriverPaymentRecord(
      id: json['id']?.toString() ?? '',
      rideId: json['rideId']?.toString(),
      amount: Money.fromJson(json['amount']),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}

class DriverFeedbackItem {
  const DriverFeedbackItem({
    required this.id,
    this.rideId,
    this.userId,
    this.rating = 0,
    this.content,
    this.createdAt,
  });

  final String id;
  final String? rideId;
  final String? userId;
  final int rating;
  final String? content;
  final DateTime? createdAt;

  factory DriverFeedbackItem.fromJson(Map<String, dynamic> json) {
    return DriverFeedbackItem(
      id: json['id']?.toString() ?? '',
      rideId: json['rideId']?.toString(),
      userId: json['userId']?.toString(),
      rating: (json['rating'] as num?)?.toInt() ?? 0,
      content: json['content']?.toString(),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}

class DriverRequestEventItem {
  const DriverRequestEventItem({
    required this.id,
    required this.rideId,
    required this.eventType,
    this.reason,
    this.pickupLocation,
    this.dropLocation,
    this.distanceKm,
    this.totalAmount,
    this.createdAt,
  });

  final String id;
  final String rideId;
  final String eventType;
  final String? reason;
  final String? pickupLocation;
  final String? dropLocation;
  final double? distanceKm;
  final Money? totalAmount;
  final DateTime? createdAt;

  factory DriverRequestEventItem.fromJson(Map<String, dynamic> json) {
    return DriverRequestEventItem(
      id: json['id']?.toString() ?? '',
      rideId: json['rideId']?.toString() ?? '',
      eventType: json['eventType']?.toString() ?? 'MISSED',
      reason: json['reason']?.toString(),
      pickupLocation: json['pickupLocation']?.toString(),
      dropLocation: json['dropLocation']?.toString(),
      distanceKm: (json['distanceKm'] as num?)?.toDouble(),
      totalAmount: Money.fromJson(json['totalAmount']),
      createdAt: json['createdAt'] != null
          ? DateTime.tryParse(json['createdAt'].toString())
          : null,
    );
  }
}

class DriverPerformanceData {
  const DriverPerformanceData({
    this.averageRating = 0,
    this.feedbackCount = 0,
    this.completedTrips = 0,
    this.cancelledTrips = 0,
    this.missedRides = 0,
    this.declinedRides = 0,
    this.acceptanceRate = 0,
    this.recentFeedback = const [],
    this.recentRequestEvents = const [],
  });

  final double averageRating;
  final int feedbackCount;
  final int completedTrips;
  final int cancelledTrips;
  final int missedRides;
  final int declinedRides;
  final double acceptanceRate;
  final List<DriverFeedbackItem> recentFeedback;
  final List<DriverRequestEventItem> recentRequestEvents;

  factory DriverPerformanceData.fromJson(Map<String, dynamic> json) {
    int count(String key) => (json[key] as num?)?.toInt() ?? 0;
    double number(String key) => (json[key] as num?)?.toDouble() ?? 0;
    List<dynamic> list(String key) => json[key] is List ? json[key] as List : const [];
    return DriverPerformanceData(
      averageRating: number('averageRating'),
      feedbackCount: count('feedbackCount'),
      completedTrips: count('completedTrips'),
      cancelledTrips: count('cancelledTrips'),
      missedRides: count('missedRides'),
      declinedRides: count('declinedRides'),
      acceptanceRate: number('acceptanceRate'),
      recentFeedback: list('recentFeedback')
          .whereType<Map>()
          .map((item) => DriverFeedbackItem.fromJson(Map<String, dynamic>.from(item)))
          .toList(),
      recentRequestEvents: list('recentRequestEvents')
          .whereType<Map>()
          .map((item) => DriverRequestEventItem.fromJson(Map<String, dynamic>.from(item)))
          .toList(),
    );
  }
}

class EarningsSummary {
  const EarningsSummary({
    this.daily,
    this.weekly,
    this.monthly,
    this.netDaily,
    this.netWeekly,
    this.netMonthly,
    this.platformFeeMonthly,
    this.availableForPayout,
  });

  final Money? daily;
  final Money? weekly;
  final Money? monthly;
  final Money? netDaily;
  final Money? netWeekly;
  final Money? netMonthly;
  final Money? platformFeeMonthly;
  final Money? availableForPayout;

  factory EarningsSummary.fromJson(Map<String, dynamic> json) {
    Money? number(String key) => Money.fromJson(json[key]);
    return EarningsSummary(
      daily: number('daily_earnings'),
      weekly: number('weekly_earnings'),
      monthly: number('monthly_earnings'),
      netDaily: number('net_daily_earnings'),
      netWeekly: number('net_weekly_earnings'),
      netMonthly: number('net_monthly_earnings'),
      platformFeeMonthly: number('platform_fee_monthly'),
      availableForPayout: number('available_for_payout'),
    );
  }
}

class DriverPayoutRecord {
  const DriverPayoutRecord({
    required this.id,
    required this.driverId,
    this.requestedAmount,
    required this.status,
    this.accountNumber,
    this.bankName,
    this.utrNumber,
    this.adminNotes,
    this.requestedAt,
    this.processedAt,
  });

  final String id;
  final String driverId;
  final Money? requestedAmount;

  /// PENDING | PROCESSING | COMPLETED | FAILED
  final String status;
  final String? accountNumber;
  final String? bankName;
  final String? utrNumber;
  final String? adminNotes;
  final String? requestedAt;
  final String? processedAt;

  bool get isPending => status == 'PENDING';
  bool get isProcessing => status == 'PROCESSING';
  bool get isCompleted => status == 'COMPLETED';
  bool get isFailed => status == 'FAILED';

  factory DriverPayoutRecord.fromJson(Map<String, dynamic> json) {
    return DriverPayoutRecord(
      id: json['id']?.toString() ?? '',
      driverId: json['driverId']?.toString() ?? '',
      requestedAmount: Money.fromJson(json['requestedAmount']),
      status: json['status']?.toString() ?? 'PENDING',
      accountNumber: json['accountNumber']?.toString(),
      bankName: json['bankName']?.toString(),
      utrNumber: json['utrNumber']?.toString(),
      adminNotes: json['adminNotes']?.toString(),
      requestedAt: json['requestedAt']?.toString(),
      processedAt: json['processedAt']?.toString(),
    );
  }
}

class DriverDashboardData {
  const DriverDashboardData({
    this.isOnline = false,
    this.onlineHours = 0,
    this.todayTrips = 0,
    this.earnings = const EarningsSummary(),
    this.performance = const DriverPerformanceData(),
  });

  final bool isOnline;
  final double onlineHours;
  final int todayTrips;
  final EarningsSummary earnings;
  final DriverPerformanceData performance;

  DriverDashboardData copyWith({
    bool? isOnline,
    double? onlineHours,
    int? todayTrips,
    EarningsSummary? earnings,
    DriverPerformanceData? performance,
  }) {
    return DriverDashboardData(
      isOnline: isOnline ?? this.isOnline,
      onlineHours: onlineHours ?? this.onlineHours,
      todayTrips: todayTrips ?? this.todayTrips,
      earnings: earnings ?? this.earnings,
      performance: performance ?? this.performance,
    );
  }
}

class DashboardState {
  const DashboardState({
    this.isLoading = false,
    this.data = const DriverDashboardData(),
    this.error,
    this.subscriptionRefusal,
  });

  final bool isLoading;
  final DriverDashboardData data;
  final String? error;

  /// Why the last attempt to go online was refused because of the driver subscription; null otherwise.
  final GoOnlineRefusal? subscriptionRefusal;

  DashboardState copyWith({
    bool? isLoading,
    DriverDashboardData? data,
    String? error,
    bool clearError = false,
    GoOnlineRefusal? subscriptionRefusal,
    bool clearSubscriptionRefusal = false,
  }) {
    return DashboardState(
      isLoading: isLoading ?? this.isLoading,
      data: data ?? this.data,
      error: clearError ? null : error ?? this.error,
      subscriptionRefusal:
          clearSubscriptionRefusal ? null : subscriptionRefusal ?? this.subscriptionRefusal,
    );
  }
}
