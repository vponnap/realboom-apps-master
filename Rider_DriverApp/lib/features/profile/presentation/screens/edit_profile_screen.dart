import 'package:cached_network_image/cached_network_image.dart';
import 'package:flutter/material.dart';
import 'package:flutter/services.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:image_picker/image_picker.dart';

import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/animated_focus_glow.dart';
import '../../../../core/phone/phone_constants.dart';
import '../../../../core/widgets/phone_country_picker.dart';
import '../../../../core/validation/person_name.dart';
import '../../../auth/providers/auth_provider.dart';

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
  final _phoneCtrl = TextEditingController();
  final _altPhoneCtrl = TextEditingController();
  final _dobCtrl = TextEditingController();

  DateTime? _dateOfBirth;
  String? _gender;
  PhoneCountry _country = PhoneNumbers.defaultCountry;
  PhoneCountry _altCountry = PhoneNumbers.defaultCountry;
  String? _phoneError;
  String? _altPhoneError;
  bool _saving = false;
  bool _uploadingImage = false;
  String? _profileImageUrl;
  String? _error;

  @override
  void initState() {
    super.initState();
    final auth = ref.read(authStateProvider);
    final fullName = auth.user?.name?.trim() ?? '';
    final parts = fullName.split(' ').where((p) => p.isNotEmpty).toList();
    _firstNameCtrl.text = parts.isNotEmpty ? parts.first : '';
    _lastNameCtrl.text = parts.length > 1 ? parts.sublist(1).join(' ') : '';
    // The stored phone is usually E.164 ("+916281298823") but may be an old
    // bare 10-digit Indian number: split it so the field shows the national
    // digits with the country code in its own prefix badge.
    final split = PhoneNumbers.splitValue(auth.displayPhone);
    if (split != null) {
      _country = split.country;
      _phoneCtrl.text = split.national;
    }
    _profileImageUrl = auth.user?.profileImageUrl;
    _dateOfBirth = DriverAgeRule.parse(auth.user?.dateOfBirth);
    _dobCtrl.text = DriverAgeRule.display(auth.user?.dateOfBirth) ?? '';
  }

  @override
  void dispose() {
    _firstNameCtrl.dispose();
    _lastNameCtrl.dispose();
    _phoneCtrl.dispose();
    _altPhoneCtrl.dispose();
    _dobCtrl.dispose();
    super.dispose();
  }

  Future<void> _pickAndUpload() async {
    final source = await showModalBottomSheet<ImageSource>(
      context: context,
      builder: (_) => SafeArea(
        child: Column(
          mainAxisSize: MainAxisSize.min,
          children: [
            ListTile(
              leading: const Icon(Icons.camera_alt_outlined),
              title: const Text('Take Photo'),
              onTap: () => Navigator.pop(context, ImageSource.camera),
            ),
            ListTile(
              leading: const Icon(Icons.photo_library_outlined),
              title: const Text('Choose from Gallery'),
              onTap: () => Navigator.pop(context, ImageSource.gallery),
            ),
          ],
        ),
      ),
    );
    if (source == null || !mounted) return;
    final picker = ImagePicker();
    final picked = await picker.pickImage(
      source: source,
      imageQuality: 85,
      maxWidth: 1200,
      maxHeight: 1200,
    );
    if (picked == null || !mounted) return;
    final Uint8List bytes = await picked.readAsBytes();
    setState(() => _uploadingImage = true);
    try {
      final url = await ref
          .read(authStateProvider.notifier)
          .uploadProfileImage(bytes: bytes, fileName: picked.name);
      if (mounted && url != null) {
        setState(() => _profileImageUrl = url);
      }
    } catch (_) {
      if (mounted) {
        ScaffoldMessenger.of(context).showSnackBar(
          const SnackBar(content: Text('Failed to upload photo. Please try again.')),
        );
      }
    } finally {
      if (mounted) setState(() => _uploadingImage = false);
    }
  }

  Future<void> _pickDate() async {
    final now = DateTime.now();
    final picked = await showDatePicker(
      context: context,
      // Drivers must be at least DriverAgeRule.minAgeYears old: later dates cannot be picked (the server checks too).
      initialDate: _dateOfBirth != null && !_dateOfBirth!.isAfter(DriverAgeRule.latestBirthDate(now))
          ? _dateOfBirth!
          : DateTime(now.year - 25, now.month, 1),
      firstDate: DateTime(1940),
      lastDate: DriverAgeRule.latestBirthDate(now),
    );
    if (picked != null) {
      setState(() {
        _dateOfBirth = picked;
        _dobCtrl.text = DriverAgeRule.display(DriverAgeRule.toIso(picked)) ?? '';
      });
    }
  }

  Future<void> _save() async {
    final firstName = _firstNameCtrl.text.trim();
    if (firstName.isEmpty) {
      setState(() => _error = 'First name is required.');
      return;
    }
    final fullName = _lastNameCtrl.text.trim().isEmpty ? firstName : '$firstName ${_lastNameCtrl.text.trim()}';
    final nameError = PersonNameRule.validate(fullName);
    if (nameError != null) {
      setState(() => _error = nameError);
      return;
    }
    final phoneText = _phoneCtrl.text.trim();
    final phoneE164 = phoneText.isEmpty ? null : PhoneNumbers.nationalToE164(_country, phoneText);
    if (phoneText.isNotEmpty && phoneE164 == null) {
      setState(() => _phoneError = kPhoneInvalidMessage);
      return;
    }
    final altText = _altPhoneCtrl.text.trim();
    if (altText.isNotEmpty && !PhoneNumbers.isValidNational(_altCountry, altText)) {
      setState(() => _altPhoneError = kPhoneInvalidMessage);
      return;
    }
    setState(() {
      _saving = true;
      _error = null;
      _phoneError = null;
      _altPhoneError = null;
    });
    try {
      final name = _lastNameCtrl.text.trim().isEmpty
          ? firstName
          : '$firstName ${_lastNameCtrl.text.trim()}';
      await ref.read(authStateProvider.notifier).updateProfile(
            name: name,
            phone: phoneE164,
            dateOfBirth: _dateOfBirth == null ? null : DriverAgeRule.toIso(_dateOfBirth!),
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
    final authHeaders = ref.watch(authStateProvider).authHeaders;
    final initials = [
      _firstNameCtrl.text.trim(),
      _lastNameCtrl.text.trim(),
    ].where((s) => s.isNotEmpty).map((s) => s[0].toUpperCase()).join();

    return Scaffold(
      // See login_screen.dart's resizeToAvoidBottomInset comment — avoids
      // a Flutter-web engine assertion on keyboard-driven resize.
      resizeToAvoidBottomInset: false,
      backgroundColor: palette.background,
      appBar: _buildAppBar(context, palette),
      body: Column(
        children: [
          Expanded(
            child: ListView(
              padding: const EdgeInsets.fromLTRB(20, 20, 20, 24),
              children: [
                // ── Avatar ─────────────────────────────────────────────
                _AvatarPicker(
                  initials: initials.isEmpty ? 'RD' : initials,
                  imageUrl: _profileImageUrl,
                  authHeaders: authHeaders,
                  isUploading: _uploadingImage,
                  onTap: _pickAndUpload,
                ),

                const SizedBox(height: 28),

                if (_error != null) ...[
                  _ErrorBanner(message: _error!),
                  const SizedBox(height: 16),
                ],

                // ── Personal Information ────────────────────────────────
                const _SectionHeader('Personal Information'),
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
                const _SectionHeader('Contact Information'),
                const SizedBox(height: 12),
                _PhoneField(
                  controller: _phoneCtrl,
                  label: 'Mobile Number*',
                  country: _country,
                  error: _phoneError,
                  onCountryChanged: (c) => setState(() => _country = c),
                ),
                const SizedBox(height: 12),
                _PhoneField(
                  controller: _altPhoneCtrl,
                  label: 'Alternate Phone (Optional)',
                  country: _altCountry,
                  error: _altPhoneError,
                  onCountryChanged: (c) => setState(() => _altCountry = c),
                ),

                const SizedBox(height: 24),

                // ── Info card ───────────────────────────────────────────
                const _InfoCard(),

                const SizedBox(height: 24),
              ],
            ),
          ),

          // ── Save button ─────────────────────────────────────────────────
          Container(
            padding: EdgeInsets.fromLTRB(
              20, 12, 20, 12 + MediaQuery.of(context).padding.bottom,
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
                        color: Colors.white,
                      ),
                    )
                  : const Text(
                      'Save Changes',
                      style: TextStyle(
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                        color: Colors.white,
                      ),
                    ),
            ),
          ),
        ],
      ),
    );
  }

  PreferredSizeWidget _buildAppBar(BuildContext context, AppPalette palette) {
    return AppBar(
      backgroundColor: Colors.transparent,
      flexibleSpace: Container(
        decoration: BoxDecoration(
          gradient: LinearGradient(
            colors: [palette.primaryDark, palette.primary],
            begin: Alignment.topLeft,
            end: Alignment.bottomRight,
          ),
        ),
      ),
      elevation: 0,
      scrolledUnderElevation: 0,
      foregroundColor: Colors.white,
      leading: IconButton(
        icon: Container(
          width: 36,
          height: 36,
          decoration: BoxDecoration(
            color: Colors.white.withValues(alpha: 0.18),
            shape: BoxShape.circle,
          ),
          child: const Icon(Icons.arrow_back_rounded, color: Colors.white, size: 18),
        ),
        onPressed: () => Navigator.of(context).pop(),
      ),
      title: Column(
        crossAxisAlignment: CrossAxisAlignment.start,
        children: [
          const Text(
            'Edit Profile',
            style: TextStyle(
              color: Colors.white,
              fontSize: 18,
              fontWeight: FontWeight.w900,
            ),
          ),
          Text(
            'Update your personal information',
            style: TextStyle(
              color: Colors.white.withValues(alpha: 0.72),
              fontSize: 12,
              fontWeight: FontWeight.w500,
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
    required this.onTap,
    this.imageUrl,
    this.authHeaders = const {},
    this.isUploading = false,
  });

  final String initials;
  final String? imageUrl;
  final Map<String, String> authHeaders;
  final bool isUploading;
  final VoidCallback onTap;

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return GestureDetector(
      onTap: isUploading ? null : onTap,
      child: Column(
        children: [
          Stack(
            alignment: Alignment.bottomRight,
            children: [
              Container(
                width: 90,
                height: 90,
                decoration: BoxDecoration(
                  shape: BoxShape.circle,
                  gradient: imageUrl == null
                      ? LinearGradient(
                          colors: [palette.primary, palette.primaryDark],
                          begin: Alignment.topLeft,
                          end: Alignment.bottomRight,
                        )
                      : null,
                  color: imageUrl != null ? palette.card : null,
                  border: Border.all(color: Colors.white, width: 3),
                  boxShadow: [
                    BoxShadow(
                      color: palette.primary.withValues(alpha: 0.25),
                      blurRadius: 16,
                      offset: const Offset(0, 6),
                    ),
                  ],
                ),
                alignment: Alignment.center,
                child: isUploading
                    ? const SizedBox(
                        width: 28,
                        height: 28,
                        child: CircularProgressIndicator(
                          strokeWidth: 2.5,
                          color: Colors.white,
                        ),
                      )
                    : imageUrl != null
                        ? ClipOval(
                            child: CachedNetworkImage(
                              imageUrl: imageUrl!,
                              httpHeaders: authHeaders,
                              fit: BoxFit.cover,
                              width: 90,
                              height: 90,
                              errorWidget: (_, __, ___) => _InitialsText(initials),
                              placeholder: (_, __) => _InitialsText(initials),
                            ),
                          )
                        : _InitialsText(initials),
              ),
              if (!isUploading)
                Container(
                  width: 30,
                  height: 30,
                  decoration: BoxDecoration(
                    color: palette.statusGreen,
                    shape: BoxShape.circle,
                    border: Border.all(color: Colors.white, width: 2),
                  ),
                  child: const Icon(Icons.camera_alt_rounded,
                      color: Colors.white, size: 15),
                ),
            ],
          ),
          const SizedBox(height: 10),
          Text(
            isUploading ? 'Uploading...' : 'Tap to change profile picture',
            style: TextStyle(
              color: palette.textMuted,
              fontSize: 12,
              fontWeight: FontWeight.w500,
            ),
          ),
        ],
      ),
    );
  }
}

class _InitialsText extends StatelessWidget {
  const _InitialsText(this.text);

  final String text;

  @override
  Widget build(BuildContext context) {
    return Center(
      child: Text(
        text,
        style: const TextStyle(
          color: Colors.white,
          fontSize: 28,
          fontWeight: FontWeight.w900,
        ),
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
      style:  TextStyle(
        color: AppColors.textPrimary,
        fontSize: 15,
        fontWeight: FontWeight.w800,
      ),
    );
  }
}

// ─────────────────────────────────────────────────────────────────────────────
// Outlined text field
// ─────────────────────────────────────────────────────────────────────────────

class _OutlinedField extends StatefulWidget {
  const _OutlinedField({
    required this.controller,
    required this.label,
    required this.hint,
    required this.icon,
    this.textInputAction,
  });

  final TextEditingController controller;
  final String label;
  final String hint;
  final IconData icon;
  final TextInputAction? textInputAction;

  @override
  State<_OutlinedField> createState() => _OutlinedFieldState();
}

class _OutlinedFieldState extends State<_OutlinedField> {
  final _focusNode = FocusNode();

  @override
  void dispose() {
    _focusNode.dispose();
    super.dispose();
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;
    return AnimatedFocusGlow(
      focusNode: _focusNode,
      child: TextField(
        controller: widget.controller,
        focusNode: _focusNode,
        textInputAction: widget.textInputAction,
        style: TextStyle(
          color: palette.textPrimary,
          fontSize: 14,
          fontWeight: FontWeight.w600,
        ),
        decoration: InputDecoration(
          labelText: widget.label,
          hintText: widget.hint,
          hintStyle: TextStyle(color: palette.textMuted, fontWeight: FontWeight.w400),
          labelStyle: TextStyle(color: palette.textSecondary, fontSize: 13),
          prefixIcon: Icon(widget.icon, color: palette.textMuted, size: 20),
          filled: true,
          fillColor: palette.card,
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
            prefixIcon: Icon(Icons.calendar_today_outlined, color: palette.textMuted, size: 20),
            suffixIcon: Icon(Icons.keyboard_arrow_down_rounded, color: palette.textMuted),
            filled: true,
            fillColor: palette.card,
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
                color:
                    isSelected ? palette.secondary : palette.card,
                borderRadius: BorderRadius.circular(24),
                border: Border.all(
                  color: isSelected ? palette.secondary : palette.border,
                  width: isSelected ? 1.5 : 1,
                ),
              ),
              child: Text(
                g,
                style: TextStyle(
                  color: isSelected ? palette.textOnPrimary : palette.textPrimary,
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

class _PhoneField extends StatefulWidget {
  const _PhoneField({
    required this.controller,
    required this.label,
    required this.country,
    required this.onCountryChanged,
    this.error,
  });

  final TextEditingController controller;
  final String label;
  final PhoneCountry country;
  final ValueChanged<PhoneCountry> onCountryChanged;
  final String? error;

  @override
  State<_PhoneField> createState() => _PhoneFieldState();
}

class _PhoneFieldState extends State<_PhoneField> {
  final _focusNode = FocusNode();

  @override
  void initState() {
    super.initState();
    widget.controller.addListener(_syncCountry);
  }

  @override
  void dispose() {
    widget.controller.removeListener(_syncCountry);
    _focusNode.dispose();
    super.dispose();
  }

  // Follow the parsed number's own country when the dial code is shared.
  void _syncCountry() {
    final r = PhoneNumbers.resolveCountry(widget.country, widget.controller.text);
    if (r != widget.country) widget.onCountryChanged(r);
  }

  @override
  Widget build(BuildContext context) {
    final controller = widget.controller;
    final label = widget.label;
    final country = widget.country;
    final palette = context.palette;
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
        AnimatedFocusGlow(
          focusNode: _focusNode,
          child: TextField(
            controller: controller,
            focusNode: _focusNode,
            keyboardType: TextInputType.number,
            maxLength: kPhoneMaxInputDigits,
            inputFormatters: [FilteringTextInputFormatter.digitsOnly],
            textInputAction: TextInputAction.next,
            style: TextStyle(color: palette.textPrimary, fontSize: 15, fontWeight: FontWeight.w600),
            decoration: InputDecoration(
              hintText: kPhoneInputHint,
              errorText: widget.error,
              hintStyle: TextStyle(color: palette.textMuted, fontWeight: FontWeight.w500),
              counterText: '',
              filled: true,
              fillColor: palette.card,
              prefixIconConstraints: const BoxConstraints(minWidth: 100),
              prefixIcon: PhoneCountryPrefix(country: country, onChanged: widget.onCountryChanged),
            ),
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
    final palette = context.palette;
    return Container(
      padding: const EdgeInsets.all(16),
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [palette.primary, palette.primaryDark],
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
              color: Colors.white.withValues(alpha: 0.15),
              borderRadius: BorderRadius.circular(10),
            ),
            child: const Icon(Icons.info_outline_rounded,
                color: Colors.white, size: 20),
          ),
          const SizedBox(width: 14),
          const Expanded(
            child: Column(
              crossAxisAlignment: CrossAxisAlignment.start,
              children: [
                Text(
                  'Keep Your Profile Updated',
                  style: TextStyle(
                    color: Colors.white,
                    fontSize: 14,
                    fontWeight: FontWeight.w800,
                  ),
                ),
                SizedBox(height: 4),
                Text(
                  'Accurate information helps security verify your identity and ensures timely payouts.',
                  style: TextStyle(
                    color: Colors.white70,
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
              style:  TextStyle(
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
