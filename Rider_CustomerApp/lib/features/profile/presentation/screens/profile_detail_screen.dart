import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/screenshot_ui.dart';
import '../../../auth/data/auth_repository.dart';

class ProfileDetailScreen extends ConsumerStatefulWidget {
  const ProfileDetailScreen({super.key});

  @override
  ConsumerState<ProfileDetailScreen> createState() =>
      _ProfileDetailScreenState();
}

class _ProfileDetailScreenState extends ConsumerState<ProfileDetailScreen> {
  final ImagePicker _picker = ImagePicker();
  late Future<Map<String, dynamic>> _profileFuture;
  bool _uploading = false;

  @override
  void initState() {
    super.initState();
    _profileFuture = _load();
  }

  Future<Map<String, dynamic>> _load() async {
    final id = await ref.read(secureStorageProvider).getUserId();
    if (id == null) return {};
    return ref.read(authRepositoryProvider).getUserProfile(id);
  }

  Future<void> _choosePhoto() async {
    final source = await showModalBottomSheet<ImageSource>(
      context: context,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(24, 18, 24, 28),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            crossAxisAlignment: CrossAxisAlignment.start,
            children: [
              Text(
                'Choose profile photo',
                style: TextStyle(fontSize: 20, fontWeight: FontWeight.w800),
              ),
              const SizedBox(height: 16),
              ListTile(
                leading: Icon(
                  Icons.camera_alt_rounded,
                  color: AppColors.accent,
                ),
                title: Text('Take a photo'),
                onTap: () => Navigator.pop(context, ImageSource.camera),
              ),
              ListTile(
                leading: Icon(
                  Icons.photo_library_rounded,
                  color: AppColors.accent,
                ),
                title: Text('Choose from gallery'),
                onTap: () => Navigator.pop(context, ImageSource.gallery),
              ),
            ],
          ),
        ),
      ),
    );
    if (source == null) return;

    final image = await _picker.pickImage(
      source: source,
      imageQuality: 85,
      maxWidth: 1200,
      maxHeight: 1200,
    );
    if (image == null) return;

    final userId = await ref.read(secureStorageProvider).getUserId();
    if (userId == null || userId.isEmpty) return;
    setState(() => _uploading = true);
    try {
      await ref.read(authRepositoryProvider).uploadProfileImage(
            userId: userId,
            bytes: await image.readAsBytes(),
            fileName: image.name,
          );
      if (!mounted) return;
      setState(() {
        _uploading = false;
        _profileFuture = _load();
      });
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Profile photo updated successfully.')),
      );
    } catch (error) {
      if (!mounted) return;
      setState(() => _uploading = false);
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text(
            error.toString().replaceFirst(RegExp(r'^Exception: '), ''),
          ),
          backgroundColor: AppColors.error,
        ),
      );
    }
  }

  @override
  Widget build(BuildContext context) {
    return FutureBuilder<Map<String, dynamic>>(
      future: _profileFuture,
      builder: (context, snapshot) {
        if (!snapshot.hasData) {
          return const Scaffold(
            body: AppLoadingState(label: 'Loading your profile...'),
          );
        }
        final data = snapshot.data!;
        final name = data['name']?.toString() ?? 'BEST RIDE Customer';
        final email = data['email']?.toString() ?? 'Email';
        final phone = data['phoneNumber']?.toString() ?? 'Phone number';
        final profileImage = data['profileImage'];
        final imagePath = profileImage is Map
            ? profileImage['filePath']?.toString()
            : null;
        final imageUrl = AppConfig.resolveBookingUrl(imagePath ?? '');
        return Scaffold(
          backgroundColor: AppColors.white,
          body: SafeArea(
            child: Padding(
              padding: const EdgeInsets.symmetric(horizontal: 44),
              child: Column(
                children: [
                  const ScreenshotPageHeader(title: 'My Profile'),
                  const SizedBox(height: 34),
                  Stack(
                    clipBehavior: Clip.none,
                    children: [
                      CircleAvatar(
                        radius: 74,
                        backgroundColor: AppColors.uiFFFFC477,
                        backgroundImage: imageUrl.isEmpty
                            ? null
                            : NetworkImage(imageUrl),
                        child: imageUrl.isEmpty
                            ? Icon(
                                Icons.person_rounded,
                                size: 72,
                                color: AppColors.accent,
                              )
                            : null,
                      ),
                      Positioned(
                        right: -4,
                        bottom: 2,
                        child: IconButton.filled(
                          onPressed: _uploading ? null : _choosePhoto,
                          style: IconButton.styleFrom(
                            backgroundColor: AppColors.uiFFB000B5,
                            foregroundColor: AppColors.white,
                          ),
                          icon: _uploading
                              ? const SizedBox(
                                  width: 18,
                                  height: 18,
                                  child: CircularProgressIndicator(
                                    strokeWidth: 2,
                                    color: AppColors.white,
                                  ),
                                )
                              : Icon(Icons.camera_alt_outlined),
                        ),
                      ),
                    ],
                  ),
                  const SizedBox(height: 28),
                  Text(
                    name,
                    textAlign: TextAlign.center,
                    style: TextStyle(
                      fontSize: 23,
                      fontWeight: FontWeight.w700,
                    ),
                  ),
                  const SizedBox(height: 52),
                  _DetailRow(Icons.account_circle_outlined, 'Full Name', name),
                  const SizedBox(height: 38),
                  _DetailRow(Icons.mail_outline_rounded, 'Email', email),
                  const SizedBox(height: 38),
                  _DetailRow(Icons.phone_android_rounded, 'Phone No', phone),
                  const Spacer(),
                  Padding(
                    padding: const EdgeInsets.only(bottom: 26),
                    child: ScreenshotPrimaryButton(
                      label: 'Update Profile',
                      onPressed: () => context.push('/edit-profile'),
                    ),
                  ),
                ],
              ),
            ),
          ),
        );
      },
    );
  }
}

class _DetailRow extends StatelessWidget {
  const _DetailRow(this.icon, this.label, this.value);
  final IconData icon;
  final String label;
  final String value;
  @override
  Widget build(BuildContext context) => Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Text(label,
              style:
                  TextStyle(fontSize: 16, fontWeight: FontWeight.w600)),
          const SizedBox(height: 18),
          Row(
            children: [
              Icon(icon, size: 30, color: AppColors.black),
              const SizedBox(width: 22),
              Expanded(
                child: Text(
                  value,
                  style: TextStyle(
                    fontSize: 18,
                    color: AppColors.uiFF747474,
                    fontWeight: FontWeight.w600,
                  ),
                ),
              ),
            ],
          ),
        ],
      );
}
