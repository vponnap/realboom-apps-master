/// Onboarding/KYC lifecycle statuses a driver record can be in, mirroring the
/// AdminWeb driver-onboarding pipeline (Rider_AdminWeb drivers.ts STATUS_BADGE).
class DriverOnboardingStatus {
  DriverOnboardingStatus._();

  static const registered = 'REGISTERED';
  static const docsUploaded = 'DOCS_UPLOADED';
  static const underReview = 'UNDER_REVIEW';
  static const docsVerified = 'DOCS_VERIFIED';
  static const bgvInProgress = 'BGV_IN_PROGRESS';
  static const docsRejected = 'DOCS_REJECTED';
  static const rejected = 'REJECTED';
  static const active = 'ACTIVE';
  static const suspended = 'SUSPENDED';
  static const inactive = 'INACTIVE';

  /// Statuses where the driver has submitted (some) documents and is waiting
  /// on an admin decision — dashboard/ride access should be gated.
  static const pendingReview = {
    registered,
    docsUploaded,
    underReview,
    docsVerified,
    bgvInProgress,
  };

  /// Statuses where the application was declined and needs re-submission.
  static const declined = {docsRejected, rejected};

  static bool isPending(String? status) =>
      status != null && pendingReview.contains(status.toUpperCase());

  static bool isRejected(String? status) =>
      status != null && declined.contains(status.toUpperCase());
}

class DriverUser {
  const DriverUser({
    this.id,
    this.name,
    this.mobile,
    this.profileImageUrl,
    this.status,
    this.rejectionReason,
    this.email,
    this.dateOfBirth,
  });

  final String? id;
  final String? name;
  final String? mobile;
  final String? profileImageUrl;
  final String? status;
  final String? rejectionReason;

  /// From the Dispatch driver profile, whatever way the driver signed in (phone, email or Google).
  final String? email;

  /// yyyy-MM-dd as the Dispatch profile stores it; null when not given.
  final String? dateOfBirth;

  factory DriverUser.fromJson(Map<String, dynamic> json) {
    final url = json['profile_image_url']?.toString();
    return DriverUser(
      id: (json['driver_id'] ?? json['id'] ?? json['_id'])?.toString(),
      name: json['name']?.toString(),
      mobile: _nonBlank(json['mobile'] ?? json['phoneNumber'] ?? json['phone']),
      profileImageUrl: url,
      status: (json['status'] ?? json['onboardingStatus'])?.toString(),
      rejectionReason:
          (json['rejectionReason'] ?? json['rejection_reason'])?.toString(),
      email: _nonBlank(json['email']),
      dateOfBirth: _nonBlank(json['dateOfBirth']),
    );
  }

  DriverUser copyWith({
    String? id,
    String? name,
    String? mobile,
    String? profileImageUrl,
    String? email,
    String? dateOfBirth,
  }) =>
      DriverUser(
        id: id ?? this.id,
        name: name ?? this.name,
        mobile: mobile ?? this.mobile,
        profileImageUrl: profileImageUrl ?? this.profileImageUrl,
        status: status,
        rejectionReason: rejectionReason,
        email: email ?? this.email,
        dateOfBirth: dateOfBirth ?? this.dateOfBirth,
      );

  static String? _nonBlank(Object? value) {
    final text = value?.toString().trim();
    return text == null || text.isEmpty ? null : text;
  }
}

class AuthState {
  const AuthState({
    this.isAuthenticated = false,
    this.isLoading = false,
    this.driverId,
    this.phone,
    this.maskedEmail,
    this.otpFromServer,
    this.user,
    this.token,
    this.error,
  });

  const AuthState.initial() : this();

  final bool isAuthenticated;
  final bool isLoading;
  final String? driverId;
  final String? phone;
  final String? maskedEmail;
  final String? otpFromServer;
  final DriverUser? user;
  final String? token;
  final String? error;

  /// The driver's mobile number for display: the profile's, else the one typed at a phone sign-in. An email or Google
  /// sign-in leaves [phone] empty, so the profile is the only source then.
  String? get displayPhone {
    final fromProfile = user?.mobile?.trim();
    if (fromProfile != null && fromProfile.isNotEmpty) return fromProfile;
    final typed = phone?.trim();
    return typed == null || typed.isEmpty ? null : typed;
  }

  Map<String, String> get authHeaders =>
      token != null ? {'Authorization': 'Bearer $token'} : {};

  /// Raw onboarding/KYC lifecycle status from the driver's profile record.
  /// Null means unknown (e.g. profile not loaded yet, or an older account
  /// whose backend response doesn't include the field) — callers should
  /// treat that as "no gating" rather than blocking access.
  String? get onboardingStatus => user?.status;

  bool get isOnboardingPending =>
      DriverOnboardingStatus.isPending(onboardingStatus);

  bool get isOnboardingRejected =>
      DriverOnboardingStatus.isRejected(onboardingStatus);

  AuthState copyWith({
    bool? isAuthenticated,
    bool? isLoading,
    String? driverId,
    String? phone,
    String? maskedEmail,
    String? otpFromServer,
    DriverUser? user,
    String? token,
    String? error,
    bool clearError = false,
    bool clearToken = false,
  }) {
    return AuthState(
      isAuthenticated: isAuthenticated ?? this.isAuthenticated,
      isLoading: isLoading ?? this.isLoading,
      driverId: driverId ?? this.driverId,
      phone: phone ?? this.phone,
      maskedEmail: maskedEmail ?? this.maskedEmail,
      otpFromServer: otpFromServer ?? this.otpFromServer,
      user: user ?? this.user,
      token: clearToken ? null : token ?? this.token,
      error: clearError ? null : error ?? this.error,
    );
  }
}
