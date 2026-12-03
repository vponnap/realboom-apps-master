import 'package:dio/dio.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';

import '../../../core/config/app_config.dart';
import '../../../core/network/api_call.dart';
import '../../../core/network/dio_client.dart';

final photoRepositoryProvider = Provider<PhotoRepository>((ref) {
  return PhotoRepository(ref.watch(dioProvider));
});

class PhotoRepository {
  PhotoRepository(this._dio);

  final Dio _dio;

  /// jpeg/png/webp only, 5MB max, 6 photos max per profile — enforced
  /// server-side; surfaces as ApiErrorCodes.invalidPhoto / maxPhotosExceeded.
  Future<String> uploadPhoto({
    required List<int> bytes,
    required String filename,
  }) {
    return guardApi(() async {
      final formData = FormData.fromMap({
        'file': MultipartFile.fromBytes(bytes, filename: filename),
      });
      final response = await _dio.post(
        '/profiles/me/photos',
        data: formData,
      );
      return (response.data as Map<String, dynamic>)['photoId'] as String;
    });
  }

  /// Moves [photoId] to the front of the profile's photo list — the one shown
  /// as the profile picture everywhere else.
  Future<void> makePrimary(String photoId) {
    return guardApi(() => _dio.put('/profiles/me/photos/$photoId/primary'));
  }

  Future<void> deletePhoto(String photoId) {
    return guardApi(() => _dio.delete('/profiles/me/photos/$photoId'));
  }

  /// The server decides blur-vs-full-res per viewer per request — always
  /// fetch through this URL rather than caching indefinitely, since the
  /// same photoId transitions from blurred to full-res the instant a
  /// mutual Interest is accepted.
  String photoUrl(String profileId, String photoId) =>
      '${AppConfig.baseUrl}/profiles/$profileId/photos/$photoId';
}
