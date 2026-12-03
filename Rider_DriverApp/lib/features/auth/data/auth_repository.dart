import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/api/api_endpoints.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/network/dio_client.dart';

const bool kMockAuth = false;

final authRepositoryProvider = Provider<AuthRepository>((ref) {
  return AuthRepository(
    uamDio: ref.watch(uamDioProvider),
    dispatchServiceDio: ref.watch(dispatchServiceDioProvider),
  );
});

/// Talks to Rider_UAM (identity/auth: register, OTP, email/password, Google
/// login) and Rider_DispatchService (the driver profile: vehicle/license/KYC
/// data, which UAM knows nothing about).
///
/// UAM wraps every request/response in a generic envelope
/// (`{requestObject: {...}}` in, `{success, message, responseObject}` out —
/// see CommonRequestObject/CommonResponseObject) unlike Rider_DispatchService,
/// which returns `ResponseObject{status, object, errorMsg}` — the same shape
/// the monolith used, kept for that service's own reasons.
class AuthRepository {
  AuthRepository({required Dio uamDio, required Dio dispatchServiceDio})
      : _uamDio = uamDio,
        _dispatchServiceDio = dispatchServiceDio;

  final Dio _uamDio;
  final Dio _dispatchServiceDio;

  static const String _userType = ActorRoles.driver;

  Map<String, dynamic> _uamResponseData(Response<dynamic> response) {
    final body = Map<String, dynamic>.from(response.data as Map);
    final responseObject = body['responseObject'];
    return responseObject is Map ? Map<String, dynamic>.from(responseObject) : <String, dynamic>{};
  }

  Map<String, dynamic> _dispatchResponseData(Response<dynamic> response) {
    final data = response.data;
    if (data is Map) {
      final body = Map<String, dynamic>.from(data);
      if (body['status'] == false) {
        throw Exception(_bodyMessage(body));
      }
      final object = body['object'];
      return object is Map ? Map<String, dynamic>.from(object) : <String, dynamic>{};
    }
    throw Exception('Unexpected response from rider server.');
  }

  String _bodyMessage(Map<String, dynamic> body) {
    return (body['errorMsg'] ??
            body['message'] ??
            body['error'] ??
            'BEST RIDE server rejected the request.')
        .toString();
  }

  Exception _authException(DioException error) {
    final data = error.response?.data;
    if (data is Map) {
      final body = Map<String, dynamic>.from(data);
      final message = body['message'] ?? body['errorMsg'] ?? body['error'];
      if (message != null && message.toString().trim().isNotEmpty) {
        return Exception(message.toString());
      }
    }
    if (error.type == DioExceptionType.connectionTimeout ||
        error.type == DioExceptionType.receiveTimeout ||
        error.type == DioExceptionType.connectionError) {
      return Exception('Unable to reach rider server.');
    }
    return Exception('Login failed. Please try again.');
  }

  Future<Response<dynamic>> _uamPost(String path, Map<String, dynamic> requestObject) {
    return _uamDio.post(path, data: {'requestObject': requestObject});
  }

  Future<({String? maskedEmail, String? otp})> sendOtp(String mobile) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 600));
      return (maskedEmail: null, otp: null);
    }
    try {
      final response = await _uamPost(UamServiceEndpoints.sendPhoneOtp(), {
        'phone': mobile,
        'userType': _userType,
      });
      final data = _uamResponseData(response);
      return (
        maskedEmail: data['maskedEmail']?.toString(),
        otp: data['otp']?.toString(),
      );
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  Future<Map<String, dynamic>> verifyOtp(String mobile, String otp) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 600));
      return {
        'access_token': 'mock_token_$mobile',
        'driver_id': 'mock_driver_$mobile',
      };
    }
    try {
      final response = await _uamPost(UamServiceEndpoints.verifyPhoneOtp(), {
        'phone': mobile,
        'otp': otp,
        'userType': _userType,
      });
      return _uamResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  Future<void> sendEmailOtp(String email) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 600));
      return;
    }
    try {
      await _uamPost(UamServiceEndpoints.sendEmailOtp(), {
        'email': email,
        'userType': _userType,
      });
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  Future<Map<String, dynamic>> verifyEmailOtp(
      String email, String otp) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 600));
      return {
        'access_token': 'mock_token_$email',
        'driver_id': 'mock_driver_$email',
      };
    }
    try {
      final response = await _uamPost(UamServiceEndpoints.verifyEmailOtp(), {
        'email': email,
        'otp': otp,
        'userType': _userType,
      });
      return _uamResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  /// Local username/password login. UAM's /login is the single entry point
  /// for every mechanism (local/Google/external IdP) — passing neither
  /// idToken nor providerType selects local username/password.
  Future<Map<String, dynamic>> signInWithEmail(
      String email, String password) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.login(), {
        'username': email,
        'password': password,
      });
      return _uamResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  Future<Map<String, dynamic>> signInWithGoogle(String idToken) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.login(), {
        'idToken': idToken,
        'userType': _userType,
      });
      return _uamResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  Future<Map<String, dynamic>> fetchProfile(String driverId) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 300));
      return {
        'id': driverId,
        'name': 'Demo Driver',
        'mobile': driverId.replaceAll('mock_driver_', ''),
        'profile_image_url': null,
      };
    }
    final response = await _dispatchServiceDio.get(DispatchServiceEndpoints.driver(driverId));
    final data = _dispatchResponseData(response);
    // `mobile` alias for screens ported from the monolith's field name —
    // DispatchService's DriverResponse itself calls this phoneNumber.
    if (data['phoneNumber'] != null && data['mobile'] == null) {
      data['mobile'] = data['phoneNumber'];
    }
    return data;
  }

  /// Lists every KYC document on file (license/RC/insurance/profile-photo) —
  /// see DriverDocumentType. `documentType` in each returned map is one of
  /// those 4 enum names.
  Future<List<Map<String, dynamic>>> fetchDocuments(String driverId) async {
    final response = await _dispatchServiceDio.get(DispatchServiceEndpoints.driverDocuments(driverId));
    final data = response.data;
    if (data is Map) {
      final body = Map<String, dynamic>.from(data);
      final list = body['object'] as List? ?? const [];
      return list.whereType<Map>().map((e) => Map<String, dynamic>.from(e)).toList();
    }
    return const [];
  }

  Future<Map<String, dynamic>> uploadDocument({
    required String driverId,
    required String documentType,
    required String fileName,
    required Uint8List bytes,
  }) async {
    final ext = fileName.split('.').last.toLowerCase();
    final mediaType = switch (ext) {
      'png' => DioMediaType('image', 'png'),
      'webp' => DioMediaType('image', 'webp'),
      _ => DioMediaType('image', 'jpeg'),
    };
    final formData = FormData.fromMap({
      'documentType': documentType,
      'file': MultipartFile.fromBytes(bytes, filename: fileName, contentType: mediaType),
    });
    try {
      final response = await _dispatchServiceDio.post(
        DispatchServiceEndpoints.driverDocuments(driverId),
        data: formData,
      );
      return _dispatchResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  Future<void> updateProfile(String driverId, Map<String, dynamic> data) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 400));
      return;
    }
    // DispatchService's PUT /drivers/{id} is a full-record upsert (UpsertDriverRequest, most
    // fields @NotBlank) — merge onto the current profile rather than sending only the changed
    // fields, matching UpsertDriverRequest's shape (phoneNumber, not mobile).
    final current = await fetchProfile(driverId);
    final payload = <String, dynamic>{
      'name': data['name'] ?? current['name'],
      'phoneNumber': data['mobile'] ?? data['phoneNumber'] ?? current['phoneNumber'],
      'email': current['email'],
      'city': current['city'],
      'profileImageUrl': current['profileImageUrl'],
      'vehicleType': current['vehicleType'],
      'vehicleNumber': current['vehicleNumber'],
      'vehicleModel': current['vehicleModel'],
      'licenseNumber': current['licenseNumber'],
      if ((data['dateOfBirth'] ?? current['dateOfBirth']) != null) 'dateOfBirth': data['dateOfBirth'] ?? current['dateOfBirth'],
    };
    await _dispatchServiceDio.put(DispatchServiceEndpoints.driver(driverId), data: payload);
  }

  Future<Map<String, dynamic>> uploadProfileImage({
    required String driverId,
    required Uint8List bytes,
    required String fileName,
  }) async {
    final ext = fileName.split('.').last.toLowerCase();
    final mediaType = switch (ext) {
      'png' => DioMediaType('image', 'png'),
      'webp' => DioMediaType('image', 'webp'),
      _ => DioMediaType('image', 'jpeg'),
    };
    final formData = FormData.fromMap({
      'documentType': 'PROFILE_PHOTO',
      'file': MultipartFile.fromBytes(
        bytes,
        filename: fileName,
        contentType: mediaType,
      ),
    });
    try {
      final response = await _dispatchServiceDio.post(
        DispatchServiceEndpoints.driverDocuments(driverId),
        data: formData,
      );
      return _dispatchResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }
  }

  /// Two-step signup: Rider_UAM creates the identity (name/mobile/email/city —
  /// it has no notion of vehicle/license data), then Rider_DispatchService
  /// creates the driver profile using UAM's userId as driverId — the two ids
  /// must match for the JWT-based ownership checks every other service
  /// performs to work. A profile-creation failure after the identity already
  /// exists is surfaced as-is; it does not roll back the UAM account.
  ///
  /// Unlike the monolith's single-call registration, this never returns a
  /// session token (UAM's /register creates the account only — no OTP/
  /// password has been verified yet) — the caller must still log in
  /// afterwards via sendOtp/verifyOtp, same as AuthNotifier.register's
  /// existing "no token -> stay unauthenticated" handling already expects.
  Future<Map<String, dynamic>> registerDriver(Map<String, dynamic> data) async {
    if (kMockAuth) {
      await Future.delayed(const Duration(milliseconds: 600));
      return {
        'driver_id': 'mock_driver_${data['mobile']}',
        'onboardingStatus': 'READY_TO_DRIVE',
        'isDriverOnline': false,
      };
    }
    Map<String, dynamic> identity;
    try {
      final response = await _uamPost(UamServiceEndpoints.register(), {
        'name': data['name'],
        'mobile': data['mobile'],
        'email': data['email'],
        'city': data['city'] ?? '',
        'userType': _userType,
      });
      identity = _uamResponseData(response);
    } on DioException catch (error) {
      throw _authException(error);
    }

    final driverId = (identity['driverId'] ?? identity['userId'])?.toString();
    if (driverId == null || driverId.isEmpty) {
      throw Exception('Registration succeeded but no account id was returned.');
    }

    try {
      final profileResponse = await _dispatchServiceDio.post(DispatchServiceEndpoints.drivers(), data: {
        'driverId': driverId,
        'name': data['name'],
        'phoneNumber': data['mobile'],
        'email': data['email'],
        'city': data['city'] ?? '',
        'vehicleType': data['vehicle_type'],
        'vehicleNumber': data['vehicle_number'],
        'vehicleModel': data['vehicle_model'],
        'licenseNumber': data['license_number'],
      });
      final profile = _dispatchResponseData(profileResponse);
      return {...identity, ...profile, 'driverId': driverId, 'driver_id': driverId};
    } on DioException catch (error) {
      throw _authException(error);
    }
  }
}
