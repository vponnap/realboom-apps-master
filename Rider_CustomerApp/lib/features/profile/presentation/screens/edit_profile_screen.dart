import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';
import 'package:image_picker/image_picker.dart';
import 'package:intl/intl.dart';
import '../../../../core/timezone/app_date_time.dart';

import '../../../../core/config/app_config.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../../auth/data/auth_repository.dart';

// ─────────────────────────────────────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────────────────────────────────────

class EditProfileScreen extends ConsumerStatefulWidget {
  const EditProfileScreen({super.key});

  @override
  ConsumerState<EditProfileScreen> createState() => _EditProfileScreenState();
}

class _EditProfileScreenState extends ConsumerState<EditProfileScreen> {
  final _firstNameCtrl = TextEditingController();
  final _lastNameCtrl = TextEditingController();
  final _emailCtrl = TextEditingController();
  final _phone = PhoneFieldController();
  final _altPhone = PhoneFieldController();
  final _dobCtrl = TextEditingController();

  DateTime? _dateOfBirth;
  String? _gender;

  // Preserved fields (not shown but kept on save)
  String _preferredPaymentMethod = 'Cash';
  bool _notificationsEnabled = true;
  String _emergencyContactName = '';
  String _emergencyContactPhone = '';

  bool _loading = true;
  bool _saving = false;
  bool _uploadingImage = false;
  String? _userId;
  String? _error;
  String _profileImageUrl = '';

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _firstNameCtrl.dispose();
    _lastNameCtrl.dispose();
    _emailCtrl.dispose();
    _phone.dispose();
    _altPhone.dispose();
    _dobCtrl.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    final userId = await ref.read(secureStorageProvider).getUserId();
    final phone = await ref.read(secureStorageProvider).getPhone();
    if (userId == null || userId.isEmpty) {
      setState(() {
        _loading = false;
        _error = 'Sign in to edit your profile.';
      });
      return;
    }
    try {
      final profile = await ref.read(authRepositoryProvider).getUserProfile(userId);
      if (!mounted) return;
      _userId = userId;
      final fullName = profile['name']?.toString().trim() ?? '';
      final parts = fullName.split(' ').where((p) => p.isNotEmpty).toList();
      _firstNameCtrl.text = parts.isNotEmpty ? parts.first : '';
      _lastNameCtrl.text = parts.length > 1 ? parts.sublist(1).join(' ') : '';
      _emailCtrl.text = profile['email']?.toString() ?? '';
      // Accepts a bare 10-digit Indian number, +91..., or any E.164 value.
      _phone.setValue(profile['phoneNumber']?.toString() ?? phone);
      _altPhone.setValue(profile['alternatePhone']?.toString());
      _preferredPaymentMethod =
          profile['preferredPaymentMethod']?.toString() ?? 'Cash';
      _notificationsEnabled = profile['notificationsEnabled'] != false;
      _emergencyContactName =
          profile['emergencyContactName']?.toString() ?? '';
      _emergencyContactPhone =
          profile['emergencyContactPhone']?.toString() ?? '';
      final profileImage = profile['profileImage'];
      final imagePath = profileImage is Map
          ? profileImage['filePath']?.toString() ?? ''
          : profileImage?.toString() ?? '';
      _profileImageUrl = AppConfig.resolveBookingUrl(imagePath);

      final dobStr = profile['dateOfBirth']?.toString();
      if (dobStr != null && dobStr.isNotEmpty) {
        try {
          _dateOfBirth = DateTime.parse(dobStr);
          _dobCtrl.text = formatInZone(_dateOfBirth, 'dd-MM-yyyy');
        } catch (_) {}
      }
      _gender = profile['gender']?.toString();

      setState(() => _loading = false);
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _loading = false;
        _error = 'Unable to load profile data.';
      });
    }
  }

  Future<void> _pickDate() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      initialDate: _dateOfBirth ?? DateTime(now.year - 25, now.month, now.day),
      firstDate: DateTime(1940),
      lastDate: DateTime(now.year - 10),
    );
    if (picked != null) {
      setState(() {
        _dateOfBirth = picked;
        _dobCtrl.text = formatInZone(picked, 'dd-MM-yyyy');
      });
    }
  }

  Future<void> _pickAndUpload() async {
    final userId = _userId;
    if (userId == null || _uploadingImage) return;

    final source = await showModalBottomSheet<ImageSource>(
      context: context,
      backgroundColor: Colors.transparent,
      builder: (ctx) {
        final palette = ctx.palette;
        return Container(
          margin: const EdgeInsets.fromLTRB(16, 0, 16, 24),
          decoration: BoxDecoration(
            color: palette.card,
            borderRadius: BorderRadius.circular(20),
          ),
          child: Column(
            mainAxisSize: MainAxisSize.min,
            children: [
              const SizedBox(height: 8),
              Container(
                width: 40, height: 4,
                decoration: BoxDecoration(
                  color: palette.border,
                  borderRadius: BorderRadius.circular(4),
                ),
              ),
              const SizedBox(height: 16),
              Text(
                'Change Profile Photo',
                style: TextStyle(
                  color: palette.textPrimary,
                  fontSize: 16,
                  fontWeight: FontWeight.w800,
                ),
              ),
              const SizedBox(height: 8),
              ListTile(
                leading: Container(
                  width: 40, height: 40,
                  decoration: BoxDecoration(
                    color: AppColors.primary.withValues(alpha: 0.10),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Icon(Icons.camera_alt_rounded, color: AppColors.primary, size: 20),
                ),
                title: Text('Take a photo', style: TextStyle(fontWeight: FontWeight.w600, color: palette.textPrimary)),
                onTap: () => Navigator.pop(ctx, ImageSource.camera),
              ),
              ListTile(
                leading: Container(
                  width: 40, height: 40,
                  decoration: BoxDecoration(
                    color: AppColors.primary.withValues(alpha: 0.10),
                    borderRadius: BorderRadius.circular(10),
                  ),
                  child: Icon(Icons.photo_library_rounded, color: AppColors.primary, size: 20),
                ),
                title: Text('Choose from gallery', style: TextStyle(fontWeight: FontWeight.w600, color: palette.textPrimary)),
                onTap: () => Navigator.pop(ctx, ImageSource.gallery),
              ),
              const SizedBox(height: 8),
            ],
          ),
        );
      },
    );

    if (source == null || !mounted) return;

    final picked = await ImagePicker().pickImage(
      source: source,
      imageQuality: 85,
      maxWidth: 1200,
      maxHeight: 1200,
    );
    if (picked == null || !mounted) return;

    setState(() => _uploadingImage = true);
    try {
      final bytes = await picked.readAsBytes();
      final result = await ref.read(authRepositoryProvider).uploadProfileImage(
            userId: userId,
            bytes: bytes,
            fileName: picked.name,
          );
      if (!mounted) return;
      final filePath = result['filePath']?.toString() ?? '';
      setState(() {
        _profileImageUrl = AppConfig.resolveBookingUrl(filePath);
        _uploadingImage = false;
      });
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Profile photo updated!')),
      );
    } catch (_) {
      if (!mounted) return;
      setState(() => _uploadingImage = false);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Failed to upload photo. Please try again.')),
      );
    }
  }

  Future<void> _save() async {
    final userId = _userId;
    if (userId == null || _saving) return;

    final firstName = _firstNameCtrl.text.trim();
    final lastName = _lastNameCtrl.text.trim();
    final email = _emailCtrl.text.trim();
    final phone = _phone.e164;
    final altPhone = _altPhone.e164;

    if (firstName.isEmpty) {
      setState(() => _error = 'First name is required.');
      return;
    }
    if (email.isNotEmpty &&
        !RegExp(r'^[\w.+\-]+@[\w\-]+\.[a-zA-Z]{2,}$').hasMatch(email)) {
      setState(() => _error = 'Enter a valid email address.');
      return;
    }
    if (phone.isNotEmpty && !_phone.isValid) {
      setState(() => _error = 'Enter a valid mobile number.');
      return;
    }
    if (altPhone.isNotEmpty && !_altPhone.isValid) {
      setState(() => _error = 'Enter a valid alternate phone number.');
      return;
    }

    setState(() {
      _saving = true;
      _error = null;
    });

    try {
      final name = lastName.isEmpty ? firstName : '$firstName $lastName';
      await ref.read(authRepositoryProvider).updateUserProfile(
            userId: userId,
            name: name,
            phoneNumber: phone,
            email: _emailCtrl.text.trim(),
            preferredPaymentMethod: _preferredPaymentMethod,
            emergencyContactName: _emergencyContactName,
            emergencyContactPhone: _emergencyContactPhone,
            notificationsEnabled: _notificationsEnabled,
            alternatePhone: altPhone,
            gender: _gender,
            dateOfBirth: _dateOfBirth != null
                ? DateFormat('yyyy-MM-dd').format(_dateOfBirth!)
                : null,
          );
      if (!mounted) return;
      setState(() => _saving = false);
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(content: Text('Profile updated successfully!')),
      );
      Navigator.of(context).pop();
    } catch (_) {
      if (!mounted) return;
      setState(() {
        _saving = false;
        _error = 'Unable to save changes. Please try again.';
      });
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    if (_loading) {
      return const Scaffold(
        body: AppLoadingState(label: 'Loading your profile...'),
      );
    }

    final initials = [
      _firstNameCtrl.text.trim(),
      _lastNameCtrl.text.trim(),
    ].where((s) => s.isNotEmpty).map((s) => s[0].toUpperCase()).join();

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          AppScreenHeader(
            title: 'Edit Profile',
            subtitle: 'Update your personal information',
            actions: [
              AppNotificationButton(
                onPressed: () => context.push('/notifications'),
              ),
            ],
          ),
          Expanded(
            child: ListView(
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              physics: const AlwaysScrollableScrollPhysics(),
              padding: const EdgeInsets.fromLTRB(20, 20, 20, 32),
              children: [
                // ── Avatar ──────────────────────────────────────────────
                _AvatarPicker(
                  initials: initials.isEmpty ? 'RC' : initials,
                  imageUrl: _profileImageUrl,
                  isUploading: _uploadingImage,
                  onTap: _pickAndUpload,
                ),

                const SizedBox(height: 28),

                if (_error != null) ...[
                  _ErrorBanner(message: _error!),
                  const SizedBox(height: 16),
                ],

                // ── Personal Information ─────────────────────────────────
                _SectionHeader('Personal Information'),
                const SizedBox(height: 12),
                _OutlinedField(
                  controller: _firstNameCtrl,
                  label: 'First Name',
                  hint: 'Enter First Name',
                  icon: Icons.person_outline_rounded,
                  textInputAction: TextInputAction.next,
                ),
                const SizedBox(height: 12),
                _OutlinedField(
                  controller: _lastNameCtrl,
                  label: 'Last Name',
                  hint: 'Enter Last Name',
                  icon: Icons.person_outline_rounded,
                  textInputAction: TextInputAction.next,
                ),
                const SizedBox(height: 12),
                _DateField(
                  controller: _dobCtrl,
                  label: 'Date of Birth',
                  onTap: _pickDate,
                ),
                const SizedBox(height: 14),
                _GenderRow(
                  selected: _gender,
                  onSelect: (g) => setState(() => _gender = g),
                ),

                const SizedBox(height: 24),

                // ── Contact Information ─────────────────────────────────
                _SectionHeader('Contact Information'),
                const SizedBox(height: 12),
                _OutlinedField(
                  controller: _emailCtrl,
                  label: 'Email Address',
                  hint: 'Enter Email Address',
                  icon: Icons.email_outlined,
                  keyboardType: TextInputType.emailAddress,
                  textInputAction: TextInputAction.next,
                ),
                const SizedBox(height: 12),
                _PhoneField(
                  controller: _phone,
                  label: 'Mobile Number*',
                ),
                const SizedBox(height: 12),
                _PhoneField(
                  controller: _altPhone,
                  label: 'Alternate Phone (Optional)',
                  required: false,
                ),

                const SizedBox(height: 24),

                // ── Info card ────────────────────────────────────────────
                const _InfoCard(),

                const SizedBox(height: 24),
              ],
            ),
          ),

          // ── Save button (pinned) ────────────────────────────────────────
          Container(
            padding: EdgeInsets.fromLTRB(
              20,
              12,
              20,
              12 + MediaQuery.of(context).padding.bottom,
            ),
            decoration: BoxDecoration(
              color: palette.background,
              border: Border(top: BorderSide(color: palette.border)),
            ),
            child: FilledButton(
              onPressed: _saving ? null : _save,
              style: FilledButton.styleFrom(
                backgroundColor: AppColors.primary,
                minimumSize: const Size.fromHeight(54),
                shape: RoundedRectangleBorder(
                  borderRadius: BorderRadius.circular(14),
                ),
                elevation: 0,
              ),
              child: _saving
                  ? const SizedBox(
                      width: 22,
                      height: 22,
                      child: CircularProgressIndicator(
                        strokeWidth: 2.5,
                        color: AppColors.white,
                      ),
                    )
                  : Text(
                      'Save Changes',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                        color: AppColors.white,
                      ),
                    ),
            ),
          ),
        ],
      ),
    );
  }

}

// ─────────────────────────────────────────────────────────────────────────────
// Avatar picker
// ─────────────────────────────────────────────────────────────────────────────

class _AvatarPicker extends StatelessWidget {
  const _AvatarPicker({
    required this.initials,
    required this.imageUrl,
    required this.isUploading,
    required this.onTap,
  });

  final String initials;
  final String imageUrl;
  final bool isUploading;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    return Column(
      children: [
        GestureDetector(
          onTap: isUploading ? null : onTap,
          child: Stack(
            alignment: Alignment.bottomRight,
            children: [
              Container(
                width: 90,
                height: 90,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  border: Border.all(
                    color: context.palette.border,
                    width: 2,
                  ),
                ),
                clipBehavior: Clip.antiAlias,
                alignment: Alignment.center,
                child: isUploading
                    ? CircularProgressIndicator(
                        color: AppColors.primary, strokeWidth: 2.5)
                    : imageUrl.isEmpty
                        ? _AvatarInitials(initials: initials)
                        : Image.network(
                            imageUrl,
                            width: 90,
                            height: 90,
                            fit: BoxFit.cover,
                            errorBuilder: (_, __, ___) =>
                                _AvatarInitials(initials: initials),
                          ),
              ),
              Container(
                width: 30,
                height: 30,
                decoration: BoxDecoration(
                  color: isUploading
                      ? AppColors.primary.withValues(alpha: 0.50)
                      : AppColors.uiFF0A7A42,
                  shape: BoxShape.circle,
                  border: Border.all(color: AppColors.white, width: 2),
                ),
                child: Icon(Icons.camera_alt_rounded,
                    color: AppColors.white, size: 15),
              ),
            ],
          ),
        ),
        const SizedBox(height: 10),
        Text(
          isUploading ? 'Uploading...' : 'Tap to change profile picture',
          style: TextStyle(
            color: context.palette.textMuted,
            fontSize: 12,
            fontWeight: FontWeight.w500,
          ),
        ),
      ],
    );
  }
}

class _AvatarInitials extends StatelessWidget {
  const _AvatarInitials({required this.initials});

  final String initials;

  @override
  Widget build(BuildContext context) {
    return Text(
      initials,
      style: TextStyle(
        color: context.palette.textPrimary,
        fontSize: 28,
        fontWeight: FontWeight.w900,
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Section header
// ─────────────────────────────────────────────────────────────────────────────

class _SectionHeader extends StatelessWidget {
  const _SectionHeader(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Text(
      text,
      style: TextStyle(
        color: context.palette.textPrimary,
        fontSize: 15,
        fontWeight: FontWeight.w800,
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Outlined text field
// ─────────────────────────────────────────────────────────────────────────────

class _OutlinedField extends StatelessWidget {
  const _OutlinedField({
    required this.controller,
    required this.label,
    required this.hint,
    required this.icon,
    this.keyboardType,
    this.textInputAction,
  });

  final TextEditingController controller;
  final String label;
  final String hint;
  final IconData icon;
  final TextInputType? keyboardType;
  final TextInputAction? textInputAction;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return TextField(
      controller: controller,
      keyboardType: keyboardType,
      textInputAction: textInputAction,
      style: TextStyle(
        color: palette.textPrimary,
        fontSize: 14,
        fontWeight: FontWeight.w600,
      ),
      decoration: InputDecoration(
        labelText: label,
        hintText: hint,
        hintStyle: TextStyle(color: palette.textMuted, fontWeight: FontWeight.w400),
        labelStyle: TextStyle(color: palette.textSecondary, fontSize: 13),
        prefixIcon: Icon(icon, color: palette.textMuted, size: 20),
        filled: true,
        fillColor: palette.card,
        contentPadding:
            const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
        border: OutlineInputBorder(
          borderRadius: BorderRadius.circular(28),
          borderSide: BorderSide(color: palette.border),
        ),
        enabledBorder: OutlineInputBorder(
          borderRadius: BorderRadius.circular(28),
          borderSide: BorderSide(color: palette.border),
        ),
        focusedBorder: OutlineInputBorder(
          borderRadius: BorderRadius.all(Radius.circular(28)),
          borderSide: BorderSide(color: AppColors.primary, width: 1.5),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Date field
// ─────────────────────────────────────────────────────────────────────────────

class _DateField extends StatelessWidget {
  const _DateField({
    required this.controller,
    required this.label,
    required this.onTap,
  });

  final TextEditingController controller;
  final String label;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return GestureDetector(
      onTap: onTap,
      child: AbsorbPointer(
        child: TextField(
          controller: controller,
          style: TextStyle(
            color: palette.textPrimary,
            fontSize: 14,
            fontWeight: FontWeight.w600,
          ),
          decoration: InputDecoration(
            labelText: label,
            hintText: 'Select date',
            hintStyle: TextStyle(color: palette.textMuted, fontWeight: FontWeight.w400),
            labelStyle: TextStyle(color: palette.textSecondary, fontSize: 13),
            prefixIcon: Icon(Icons.calendar_today_outlined,
                color: palette.textMuted, size: 20),
            suffixIcon:
                Icon(Icons.keyboard_arrow_down_rounded, color: palette.textMuted),
            filled: true,
            fillColor: palette.card,
            contentPadding:
                const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
            border: OutlineInputBorder(
              borderRadius: BorderRadius.circular(28),
              borderSide: BorderSide(color: palette.border),
            ),
            enabledBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(28),
              borderSide: BorderSide(color: palette.border),
            ),
            focusedBorder: OutlineInputBorder(
              borderRadius: BorderRadius.circular(28),
              borderSide: BorderSide(color: AppColors.primary, width: 1.5),
            ),
          ),
        ),
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Gender row
// ─────────────────────────────────────────────────────────────────────────────

class _GenderRow extends StatelessWidget {
  const _GenderRow({required this.selected, required this.onSelect});

  final String? selected;
  final ValueChanged<String> onSelect;

  static const _options = ['Male', 'Female', 'Other'];

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return Row(
      children: _options.map((g) {
        final isSelected = selected == g;
        return Padding(
          padding: EdgeInsets.only(right: g != _options.last ? 10 : 0),
          child: GestureDetector(
            onTap: () => onSelect(g),
            child: AnimatedContainer(
              duration: const Duration(milliseconds: 200),
              padding:
                  const EdgeInsets.symmetric(horizontal: 22, vertical: 11),
              decoration: BoxDecoration(
                color: isSelected ? AppColors.accent : palette.card,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color: isSelected
                      ? AppColors.accent
                      : palette.border,
                  width: isSelected ? 1.5 : 1,
                ),
              ),
              child: Text(
                g,
                style: TextStyle(
                  color: isSelected ? AppColors.white : palette.textPrimary,
                  fontSize: 14,
                  fontWeight: FontWeight.w700,
                ),
              ),
            ),
          ),
        );
      }).toList(),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Phone field with country code
// ─────────────────────────────────────────────────────────────────────────────

class _PhoneField extends StatelessWidget {
  const _PhoneField({
    required this.controller,
    required this.label,
    this.required = true,
  });

  final PhoneFieldController controller;
  final String label;
  final bool required;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    OutlineInputBorder border(Color color, [double width = 1]) =>
        OutlineInputBorder(
          borderRadius: BorderRadius.circular(28),
          borderSide: BorderSide(color: color, width: width),
        );
    return Column(
      crossAxisAlignment: CrossAxisAlignment.start,
      children: [
        Text(
          label,
          style: TextStyle(
            color: palette.textSecondary,
            fontSize: 12,
            fontWeight: FontWeight.w600,
          ),
        ),
        const SizedBox(height: 8),
        PhoneNumberField(
          controller: controller,
          required: required,
          textInputAction: TextInputAction.next,
          style: TextStyle(
            color: palette.textPrimary,
            fontSize: 14,
            fontWeight: FontWeight.w600,
          ),
          decoration: InputDecoration(
            hintText: 'Enter mobile number',
            hintStyle:
                TextStyle(color: palette.textMuted, fontWeight: FontWeight.w400),
            filled: true,
            fillColor: palette.card,
            contentPadding:
                const EdgeInsets.symmetric(horizontal: 16, vertical: 14),
            border: border(palette.border),
            enabledBorder: border(palette.border),
            focusedBorder: border(AppColors.primary, 1.5),
          ),
        ),
      ],
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Info card
// ─────────────────────────────────────────────────────────────────────────────

class _InfoCard extends StatelessWidget {
  const _InfoCard();

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [AppColors.primaryDark, AppColors.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
        borderRadius: BorderRadius.circular(16),
      ),
      child: Row(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          Container(
            width: 36,
            height: 36,
            decoration: BoxDecoration(
              color: AppColors.white.withValues(alpha: 0.15),
              borderRadius: BorderRadius.circular(10),
            ),
            child: Icon(Icons.info_outline_rounded,
                color: AppColors.white, size: 20),
          ),
          const SizedBox(width: 14),
          const Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Keep Your Profile Updated',
                  style: TextStyle(
                    color: AppColors.white,
                    fontSize: 14,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                SizedBox(height: 4),
                Text(
                  'Accurate information helps security and neighbours verify your identity.',
                  style: TextStyle(
                    color: AppColors.white70,
                    fontSize: 12,
                    fontWeight: FontWeight.w500,
                    height: 1.5,
                  ),
                ),
              ],
            ),
          ),
        ],
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Error banner
// ─────────────────────────────────────────────────────────────────────────────

class _ErrorBanner extends StatelessWidget {
  const _ErrorBanner({required this.message});

  final String message;

  @override
  Widget build(BuildContext context) {
    return Container(
      padding: const EdgeInsets.symmetric(horizontal: 14, vertical: 12),
      decoration: BoxDecoration(
        color: AppColors.error.withValues(alpha: 0.08),
        borderRadius: BorderRadius.circular(12),
      ),
      child: Row(
        children: [
          Icon(Icons.error_outline_rounded,
              color: AppColors.error, size: 18),
          const SizedBox(width: 10),
          Expanded(
            child: Text(
              message,
              style: TextStyle(
                color: AppColors.error,
                fontSize: 13,
                fontWeight: FontWeight.w600,
              ),
            ),
          ),
        ],
      ),
    );
  }
}
