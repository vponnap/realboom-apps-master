import 'dart:typed_data';

import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:http_parser/http_parser.dart';
import '../../../core/api/api_endpoints.dart';
import '../../../core/constants/app_constants.dart';
import '../../../core/network/dio_client.dart';
import '../../../core/storage/secure_storage.dart';

final authRepositoryProvider = Provider<AuthRepository>((ref) {
  return AuthRepository(
    uamDio: ref.watch(uamDioProvider),
    customerServiceDio: ref.watch(customerServiceDioProvider),
    savedPhoneLoader: () => ref.read(secureStorageProvider).getPhone(),
  );
});

/// Talks to Rider_UAM (identity/auth: register, OTP, Google login) and
/// Rider_CustomerService (the customer profile: payment method, addresses,
/// privacy preferences, account deletion — none of which UAM knows about).
///
/// UAM wraps every request/response in a generic envelope
/// (`{requestObject: {...}}` in, `{success, message, responseObject}` out —
/// see CommonRequestObject/CommonResponseObject) unlike Rider_CustomerService,
/// which returns its DTOs directly with no envelope.
class AuthRepository {
  AuthRepository({
    required Dio uamDio,
    required Dio customerServiceDio,
    Future<String?> Function()? savedPhoneLoader,
  })  : _uamDio = uamDio,
        _customerServiceDio = customerServiceDio,
        _savedPhoneLoader = savedPhoneLoader;

  final Dio _uamDio;
  final Dio _customerServiceDio;
  final Future<String?> Function()? _savedPhoneLoader;

  static const String _userType = ActorRoles.customer;

  Map<String, dynamic> _uamResponseData(Response<dynamic> response) {
    final body = Map<String, dynamic>.from(response.data as Map);
    final responseObject = body['responseObject'];
    return responseObject is Map ? Map<String, dynamic>.from(responseObject) : <String, dynamic>{};
  }

  Never _throwAuthError(Object error) {
    if (error is DioException) {
      final responseData = error.response?.data;
      if (responseData is Map) {
        final data = Map<String, dynamic>.from(responseData);
        final message = data['message'] ?? data['errorMsg'] ?? data['error'];
        if (message != null && message.toString().trim().isNotEmpty) {
          throw Exception(message.toString());
        }
      }
      throw Exception(error.message ?? 'Unable to reach authentication server.');
    }
    throw Exception(error.toString());
  }

  Future<Response<dynamic>> _uamPost(String path, Map<String, dynamic> requestObject) {
    return _uamDio.post(path, data: {'requestObject': requestObject});
  }

  Future<String?> sendOtp(String phone) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.sendPhoneOtp(), {
        'phone': phone,
        'userType': _userType,
      });
      final data = _uamResponseData(response);
      return data['maskedEmail']?.toString();
    } catch (e) {
      _throwAuthError(e);
    }
  }

  Future<Map<String, dynamic>> verifyOtp(String phone, String otp) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.verifyPhoneOtp(), {
        'phone': phone,
        'otp': otp,
        'userType': _userType,
      });
      return _uamResponseData(response);
    } catch (e) {
      _throwAuthError(e);
    }
  }

  Future<Map<String, dynamic>> signInWithGoogle(String idToken) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.login(), {
        'idToken': idToken,
        'userType': _userType,
      });
      return _uamResponseData(response);
    } catch (e) {
      _throwAuthError(e);
    }
  }

  /// Two-step signup: Rider_UAM creates the identity (name/mobile/email/city —
  /// it has no notion of payment method/addresses/emergency contact), then
  /// Rider_CustomerService creates the profile row using UAM's userId as
  /// customerId — the two ids must match for the JWT-based ownership checks
  /// every other service performs to work (see OwnershipGuard on
  /// CustomerController). A profile-creation failure after the identity
  /// already exists is surfaced as-is; it does not roll back the UAM account
  /// (matches this service's read/write style elsewhere — no distributed
  /// transaction across services).
  Future<Map<String, dynamic>> registerUser({
    required String name,
    required String mobile,
    required String email,
    String city = '',
    String preferredPaymentMethod = 'Cash',
    String emergencyContactName = '',
    String emergencyContactPhone = '',
    String homeAddress = '',
    String workAddress = '',
    String stationAddress = '',
    bool notificationsEnabled = true,
  }) async {
    Map<String, dynamic> identity;
    try {
      final response = await _uamPost(UamServiceEndpoints.register(), {
        'name': name,
        'mobile': mobile,
        'email': email,
        'city': city,
        'userType': _userType,
      });
      identity = _uamResponseData(response);
    } catch (e) {
      _throwAuthError(e);
    }

    final customerId = (identity['customerId'] ?? identity['userId'] ?? identity['id'])?.toString();
    if (customerId == null || customerId.isEmpty) {
      throw Exception('Registration succeeded but no account id was returned.');
    }

    try {
      final profileResponse = await _customerServiceDio.post(CustomerServiceEndpoints.customers(), data: {
        'customerId': customerId,
        'name': name,
        'phoneNumber': mobile,
        'email': email,
        'city': city,
      });
      final profile = Map<String, dynamic>.from(profileResponse.data as Map);

      if (preferredPaymentMethod != 'Cash' ||
          emergencyContactName.isNotEmpty ||
          emergencyContactPhone.isNotEmpty ||
          !notificationsEnabled) {
        final updated = await updateUserProfile(
          userId: customerId,
          name: name,
          phoneNumber: mobile,
          email: email,
          preferredPaymentMethod: preferredPaymentMethod,
          emergencyContactName: emergencyContactName.isEmpty ? null : emergencyContactName,
          emergencyContactPhone: emergencyContactPhone.isEmpty ? null : emergencyContactPhone,
          notificationsEnabled: notificationsEnabled,
        );
        return {...identity, ...updated};
      }
      return {...identity, ...profile};
    } on DioException catch (e) {
      _throwAuthError(e);
    }
  }

  Future<Map<String, dynamic>> getUserProfile(String userId) async {
    try {
      final response = await _customerServiceDio.get(CustomerServiceEndpoints.customer(userId));
      return Map<String, dynamic>.from(response.data as Map);
    } on DioException catch (e) {
      // 404 = a valid UAM login with no Rider_CustomerService profile row. That happens when the
      // profile-creation step after account creation (onboarding approval, or the old two-call
      // signup) failed after the UAM identity already existed -- the identity is real, so create
      // the missing row for it rather than leaving every profile-dependent screen failing.
      if (e.response?.statusCode != 404) rethrow;
      return _createMissingProfile(userId);
    }
  }

  Future<Map<String, dynamic>> _createMissingProfile(String userId) async {
    final phone = (await _savedPhoneLoader?.call())?.trim();
    try {
      await _customerServiceDio.post(CustomerServiceEndpoints.customers(), data: {
        'customerId': userId,
        if (phone != null && phone.isNotEmpty) 'phoneNumber': phone,
      });
    } on DioException {
      // Most likely a concurrent caller just created it ("already exists") -- fall through and
      // read it back; if the row truly still doesn't exist the GET below surfaces the real error.
    }
    final response = await _customerServiceDio.get(CustomerServiceEndpoints.customer(userId));
    return Map<String, dynamic>.from(response.data as Map);
  }

  Future<Map<String, dynamic>> uploadProfileImage({
    required String userId,
    required Uint8List bytes,
    required String fileName,
  }) async {
    final extension = fileName.split('.').last.toLowerCase();
    final mediaType = switch (extension) {
      'png' => MediaType('image', 'png'),
      'webp' => MediaType('image', 'webp'),
      _ => MediaType('image', 'jpeg'),
    };
    final formData = FormData.fromMap({
      'file': MultipartFile.fromBytes(
        bytes,
        filename: fileName,
        contentType: mediaType,
      ),
    });
    try {
      final response = await _customerServiceDio.post(
        CustomerServiceEndpoints.profileImage(userId),
        data: formData,
      );
      return Map<String, dynamic>.from(response.data as Map);
    } catch (e) {
      _throwAuthError(e);
    }
  }

  Future<Map<String, dynamic>> updateUserProfile({
    required String userId,
    required String name,
    required String phoneNumber,
    required String email,
    String? preferredPaymentMethod,
    String? emergencyContactName,
    String? emergencyContactPhone,
    bool? notificationsEnabled,
    String? alternatePhone,
    String? gender,
    String? dateOfBirth,
  }) async {
    final payload = <String, dynamic>{
      'name': name,
      'phoneNumber': phoneNumber,
      'email': email,
    };
    if (preferredPaymentMethod != null) {
      payload['preferredPaymentMethod'] = preferredPaymentMethod;
    }
    if (emergencyContactName != null) {
      payload['emergencyContactName'] = emergencyContactName;
    }
    if (emergencyContactPhone != null) {
      payload['emergencyContactPhone'] = emergencyContactPhone;
    }
    if (notificationsEnabled != null) {
      payload['notificationsEnabled'] = notificationsEnabled;
    }
    if (alternatePhone != null) payload['alternatePhone'] = alternatePhone;
    if (gender != null) payload['gender'] = gender;
    if (dateOfBirth != null) payload['dateOfBirth'] = dateOfBirth;
    final response = await _customerServiceDio.put(CustomerServiceEndpoints.customer(userId), data: payload);
    return Map<String, dynamic>.from(response.data as Map);
  }

  Future<String?> sendEmailOtp(String email) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.sendEmailOtp(), {
        'email': email,
        'userType': _userType,
      });
      final data = _uamResponseData(response);
      return data['maskedEmail']?.toString();
    } catch (e) {
      _throwAuthError(e);
    }
  }

  Future<Map<String, dynamic>> verifyEmailOtp(
    String email,
    String otp,
  ) async {
    try {
      final response = await _uamPost(UamServiceEndpoints.verifyEmailOtp(), {
        'email': email,
        'otp': otp,
        'userType': _userType,
      });
      return _uamResponseData(response);
    } catch (e) {
      _throwAuthError(e);
    }
  }

  Future<void> deleteAccount({
    required String userId,
    required String phoneNumber,
    String? reason,
  }) async {
    await _customerServiceDio.delete(
      CustomerServiceEndpoints.customer(userId),
      data: {
        'phoneNumber': phoneNumber,
        if (reason != null && reason.trim().isNotEmpty)
          'reason': reason.trim(),
      },
    );
  }

  Future<Map<String, dynamic>> updatePrivacyPreferences({
    required String userId,
    required bool loginAlerts,
    required bool personalizedOffers,
    required bool usageAnalytics,
    required bool locationHistory,
  }) async {
    final response = await _customerServiceDio.put(
      CustomerServiceEndpoints.privacyPreferences(userId),
      data: {
        'loginAlerts': loginAlerts,
        'personalizedOffers': personalizedOffers,
        'usageAnalytics': usageAnalytics,
        'locationHistory': locationHistory,
      },
    );
    return Map<String, dynamic>.from(response.data as Map);
  }
}
