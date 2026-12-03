import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../core/api/app_providers.dart';
import '../../../core/theme/app_colors.dart';
import '../../../core/theme/app_spacing.dart';
import '../../../shared/widgets/app_button.dart';
import '../../../shared/widgets/food_image.dart';

class EditProfileScreen extends ConsumerStatefulWidget {
  const EditProfileScreen({required this.profile, super.key});
  final Map<String, dynamic> profile;

  @override
  ConsumerState<EditProfileScreen> createState() => _EditProfileScreenState();
}

class _EditProfileScreenState extends ConsumerState<EditProfileScreen> {
  late final first = TextEditingController(
    text: widget.profile['firstName']?.toString(),
  );
  late final last = TextEditingController(
    text: widget.profile['lastName']?.toString(),
  );
  late final gender = TextEditingController(
    text: widget.profile['gender']?.toString(),
  );
  bool saving = false;
  late String imageUrl = widget.profile['profileImage']?.toString() ?? '';

  Future<void> image() async {
    final picked = await ImagePicker().pickImage(
      source: ImageSource.gallery,
      imageQuality: 85,
    );
    if (picked == null) return;
    try {
      final result = await ref
          .read(appRepositoryProvider)
          .uploadProfileImage(await picked.readAsBytes(), picked.name);
      ref.invalidate(profileProvider);
      if (mounted)
        setState(() => imageUrl = result['profileImage']?.toString() ?? '');
    } catch (e) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$e')));
    }
  }

  Future<void> save() async {
    setState(() => saving = true);
    try {
      await ref.read(appRepositoryProvider).updateProfile({
        'firstName': first.text.trim(),
        'lastName': last.text.trim(),
        'dateOfBirth': widget.profile['dateOfBirth'],
        'gender': gender.text.trim(),
        'profileImage': imageUrl,
      });
      ref.invalidate(profileProvider);
      if (mounted) Navigator.pop(context, true);
    } catch (e) {
      if (mounted)
        ScaffoldMessenger.of(
          context,
        ).showSnackBar(SnackBar(content: Text('$e')));
    } finally {
      if (mounted) setState(() => saving = false);
    }
  }

  @override
  void dispose() {
    first.dispose();
    last.dispose();
    gender.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) => Scaffold(
    appBar: AppBar(title: const Text('Edit profile')),
    body: ListView(
      padding: const EdgeInsets.all(AppSpacing.xxl),
      children: [
        Center(
          child: Stack(
            clipBehavior: Clip.none,
            children: [
              ClipOval(child: FoodImage(imageUrl, width: 96, height: 96)),
              Positioned(
                right: 0,
                bottom: 0,
                child: GestureDetector(
                  onTap: image,
                  child: Container(
                    width: 32,
                    height: 32,
                    decoration: const BoxDecoration(
                      color: AppColors.primary,
                      shape: BoxShape.circle,
                      border: Border.fromBorderSide(
                        BorderSide(color: Colors.white, width: 2),
                      ),
                    ),
                    child: const Icon(
                      Icons.camera_alt_rounded,
                      color: Colors.white,
                      size: 16,
                    ),
                  ),
                ),
              ),
            ],
          ),
        ),
        const SizedBox(height: AppSpacing.xxl),
        TextField(
          controller: first,
          decoration: const InputDecoration(labelText: 'First name'),
        ),
        const SizedBox(height: AppSpacing.md),
        TextField(
          controller: last,
          decoration: const InputDecoration(labelText: 'Last name'),
        ),
        const SizedBox(height: AppSpacing.md),
        TextField(
          controller: gender,
          decoration: const InputDecoration(labelText: 'Gender'),
        ),
        const SizedBox(height: AppSpacing.xl),
        AppButton(label: 'Save changes', onPressed: save, loading: saving),
      ],
    ),
  );
}
