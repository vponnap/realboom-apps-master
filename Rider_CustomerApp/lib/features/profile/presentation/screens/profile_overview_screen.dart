import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../auth/data/auth_repository.dart';

class ProfileOverviewScreen extends ConsumerStatefulWidget {
  const ProfileOverviewScreen({super.key});

  @override
  ConsumerState<ProfileOverviewScreen> createState() =>
      _ProfileOverviewScreenState();
}

class _ProfileOverviewScreenState extends ConsumerState<ProfileOverviewScreen> {
  final ImagePicker _picker = ImagePicker();
  late Future<Map<String, dynamic>> _profileFuture;
  bool _uploading = false;

  @override
  void initState() {
    super.initState();
    _profileFuture = _load();
  }

  Future<Map<String, dynamic>> _load() async {
    final userId = await ref.read(secureStorageProvider).getUserId();
    if (userId == null) return {};
    return ref.read(authRepositoryProvider).getUserProfile(userId);
  }

  Future<void> _pickImage() async {
    final source = await showModalBottomSheet<ImageSource>(
      context: context,
      builder: (context) => SafeArea(
        child: Padding(
          padding: const EdgeInsets.fromLTRB(20, 14, 20, 24),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const ListTile(
                title: Text(
                  'Update profile photo',
                  style: TextStyle(fontSize: 18, fontWeight: FontWeight.w800),
                ),
              ),
              ListTile(
                leading: Icon(Icons.camera_alt_rounded),
                title: Text('Take a photo'),
                onTap: () => Navigator.pop(context, ImageSource.camera),
              ),
              ListTile(
                leading: Icon(Icons.photo_library_rounded),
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
    if (userId == null) return;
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
        final rawName = data['name']?.toString().trim() ?? '';
        final name = rawName.isNotEmpty
            ? rawName
                .split(' ')
                .map((w) => w.isEmpty
                    ? w
                    : '${w[0].toUpperCase()}${w.substring(1).toLowerCase()}')
                .join(' ')
            : 'BEST RIDE Customer';
        final email = data['email']?.toString() ?? '';
        final phone = data['phoneNumber']?.toString() ?? '';
        final city = data['city']?.toString() ?? '';
        final image = data['profileImage'];
        final imagePath = image is Map ? image['filePath']?.toString() : null;
        final imageUrl = AppConfig.resolveBookingUrl(imagePath ?? '');

        return Scaffold(
          backgroundColor: context.palette.background,
          body: Column(
            children: [
              AppScreenHeader(
                title: 'Profile Details',
                subtitle: 'Your personal and contact information',
                actions: [
                  Material(
                    color: AppColors.white,
                    shape: const CircleBorder(),
                    child: IconButton(
                      tooltip: 'Edit profile',
                      onPressed: () => context.push('/edit-profile'),
                      color: context.palette.primary,
                      icon: const Icon(Icons.edit_rounded),
                    ),
                  ),
                  const SizedBox(width: 8),
                  AppNotificationButton(
                    onPressed: () => context.push('/notifications'),
                  ),
                ],
              ),
              Expanded(
                child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 12, 20, 30),
              children: [
                Container(
                  padding: const EdgeInsets.all(22),
                  decoration: BoxDecoration(
                    gradient: LinearGradient(
                      colors: [AppColors.uiFF172D49, AppColors.uiFF2C669C],
                      begin: Alignment.topLeft,
                      end: Alignment.bottomRight,
                    ),
                    borderRadius: BorderRadius.circular(26),
                  ),
                  child: Column(
                    children: [
                      Stack(
                        clipBehavior: Clip.none,
                        children: [
                          CircleAvatar(
                            radius: 54,
                            backgroundColor: AppColors.uiFFFFD49A,
                            backgroundImage: imageUrl.isEmpty
                                ? null
                                : NetworkImage(imageUrl),
                            child: imageUrl.isEmpty
                                ? Text(
                                    name[0].toUpperCase(),
                                    style: TextStyle(
                                      color: AppColors.accent,
                                      fontSize: 36,
                                      fontWeight: FontWeight.w900,
                                    ),
                                  )
                                : null,
                          ),
                          Positioned(
                            right: -4,
                            bottom: -2,
                            child: IconButton.filled(
                              onPressed: _uploading ? null : _pickImage,
                              style: IconButton.styleFrom(
                                backgroundColor: AppColors.primary,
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
                                  : Icon(
                                      Icons.camera_alt_rounded,
                                      size: 19,
                                    ),
                            ),
                          ),
                        ],
                      ),
                      const SizedBox(height: 18),
                      Text(
                        name,
                        textAlign: TextAlign.center,
                        style: TextStyle(
                          color: AppColors.white,
                          fontSize: 22,
                          fontWeight: FontWeight.w900,
                        ),
                      ),
                      if (email.isNotEmpty) ...[
                        const SizedBox(height: 5),
                        Text(
                          email,
                          style: TextStyle(
                            color: AppColors.white70,
                            fontSize: 13,
                          ),
                        ),
                      ],
                    ],
                  ),
                ),
                const SizedBox(height: 24),
                Text(
                  'Personal information',
                  style: TextStyle(
                    color: AppColors.black,
                    fontSize: 17,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                const SizedBox(height: 12),
                Container(
                  decoration: BoxDecoration(
                    color: AppColors.white,
                    borderRadius: BorderRadius.circular(22),
                    border: Border.all(color: AppColors.uiFFE8ECF1),
                  ),
                  child: Column(
                    children: [
                      _InfoTile(
                        icon: Icons.person_outline_rounded,
                        label: 'Full name',
                        value: name,
                      ),
                      const Divider(height: 1, indent: 68),
                      _InfoTile(
                        icon: Icons.mail_outline_rounded,
                        label: 'Email address',
                        value: email.isEmpty ? 'Not added' : email,
                      ),
                      const Divider(height: 1, indent: 68),
                      _InfoTile(
                        icon: Icons.phone_android_rounded,
                        label: 'Mobile number',
                        value: phone.isEmpty ? 'Not added' : phone,
                      ),
                      const Divider(height: 1, indent: 68),
                      _InfoTile(
                        icon: Icons.location_city_rounded,
                        label: 'City',
                        value: city.isEmpty ? 'Not added' : city,
                      ),
                    ],
                  ),
                ),
                const SizedBox(height: 20),
                FilledButton.icon(
                  onPressed: () => context.push('/edit-profile'),
                  style: FilledButton.styleFrom(
                    backgroundColor: AppColors.primary,
                    minimumSize: const Size.fromHeight(54),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(16),
                    ),
                  ),
                  icon: Icon(Icons.edit_rounded),
                  label: Text(
                    'Edit Profile',
                    style: TextStyle(fontWeight: FontWeight.w800),
                  ),
                ),
              ],
                ),
              ),
            ],
          ),
        );
      },
    );
  }
}

class _InfoTile extends StatelessWidget {
  const _InfoTile({
    required this.icon,
    required this.label,
    required this.value,
  });

  final IconData icon;
  final String label;
  final String value;

  @override
  Widget build(BuildContext context) {
    return ListTile(
      contentPadding: const EdgeInsets.symmetric(horizontal: 16, vertical: 5),
      leading: Container(
        width: 42,
        height: 42,
        decoration: BoxDecoration(
          color: AppColors.accent.withValues(alpha: 0.09),
          borderRadius: BorderRadius.circular(13),
        ),
        child: Icon(icon, color: AppColors.accent, size: 21),
      ),
      title: Text(
        label,
        style: TextStyle(
          color: AppColors.uiFF7A828E,
          fontSize: 12,
          fontWeight: FontWeight.w600,
        ),
      ),
      subtitle: Text(
        value,
        maxLines: 2,
        overflow: TextOverflow.ellipsis,
        style: TextStyle(
          color: AppColors.black,
          fontSize: 15,
          fontWeight: FontWeight.w700,
        ),
      ),
    );
  }
}
