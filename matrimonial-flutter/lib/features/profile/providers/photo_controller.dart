import 'dart:async';

import 'package:riverpod_annotation/riverpod_annotation.dart';

import '../data/photo_repository.dart';
import 'my_profile_provider.dart';

part 'photo_controller.g.dart';

@riverpod
class PhotoUploadController extends _$PhotoUploadController {
  @override
  AsyncValue<void> build() => const AsyncData(null);

  Future<bool> upload(List<int> bytes, String filename) async {
    state = const AsyncLoading();
    try {
      await ref
          .read(photoRepositoryProvider)
          .uploadPhoto(bytes: bytes, filename: filename);
      ref.invalidate(myProfileControllerProvider);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> makePrimary(String photoId) async {
    state = const AsyncLoading();
    try {
      await ref.read(photoRepositoryProvider).makePrimary(photoId);
      ref.invalidate(myProfileControllerProvider);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }

  Future<bool> delete(String photoId) async {
    state = const AsyncLoading();
    try {
      await ref.read(photoRepositoryProvider).deletePhoto(photoId);
      ref.invalidate(myProfileControllerProvider);
      state = const AsyncData(null);
      return true;
    } catch (e, stackTrace) {
      state = AsyncError(e, stackTrace);
      return false;
    }
  }
}
