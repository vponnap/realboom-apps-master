import 'package:flutter/material.dart';
import 'package:flutter_riverpod/flutter_riverpod.dart';
import 'package:go_router/go_router.dart';

import '../../../../core/api/api_endpoints.dart';
import '../../../../core/network/dio_client.dart';
import '../../../../core/storage/secure_storage.dart';
import '../../../../core/theme/app_theme.dart';
import '../../../../core/widgets/app_loading.dart';
import '../../../../core/widgets/app_screen_header.dart';
import '../../../../core/widgets/phone_country_picker.dart';

class TrustedContactsScreen extends ConsumerStatefulWidget {
  const TrustedContactsScreen({super.key});

  @override
  ConsumerState<TrustedContactsScreen> createState() =>
      _TrustedContactsScreenState();
}

class _TrustedContactsScreenState extends ConsumerState<TrustedContactsScreen> {
  final _nameController = TextEditingController();
  final _phone = PhoneFieldController();

  bool _notifyOnStart = true;
  bool _notifyOnEnd = true;
  bool _isLoading = false;
  bool _isSaving = false;

  @override
  void initState() {
    super.initState();
    Future.microtask(_load);
  }

  @override
  void dispose() {
    _nameController.dispose();
    _phone.dispose();
    super.dispose();
  }

  Future<void> _load() async {
    setState(() => _isLoading = true);
    try {
      final storage = ref.read(secureStorageProvider);
      final userId = await storage.getUserId();
      if (userId == null || userId.isEmpty) {
        setState(() => _isLoading = false);
        return;
      }
      // Rider_CustomerService has no dedicated GET emergency-contact endpoint —
      // the emergencyContactName/emergencyContactPhone/notifyOnRideStart/
      // notifyOnRideEnd fields live on the full customer profile response.
      final response = await ref
          .read(customerServiceDioProvider)
          .get(CustomerServiceEndpoints.customer(userId));
      if (!mounted) return;
      final data = response.data;
      if (data is Map) {
        _nameController.text = data['emergencyContactName']?.toString() ?? '';
        _phone.setValue(data['emergencyContactPhone']?.toString());
        _notifyOnStart = data['notifyOnRideStart'] != false;
        _notifyOnEnd = data['notifyOnRideEnd'] != false;
      }
    } catch (_) {
      // First-time users will have no existing contact — silently ignore 404.
    } finally {
      if (mounted) setState(() => _isLoading = false);
    }
  }

  Future<void> _save() async {
    final name = _nameController.text.trim();
    final phone = _phone.e164;

    if (name.isEmpty || !_phone.isValid) {
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Please enter a valid name and phone number.'),
          behavior: SnackBarBehavior.floating,
        ),
      );
      return;
    }

    setState(() => _isSaving = true);
    try {
      final storage = ref.read(secureStorageProvider);
      final userId = await storage.getUserId();
      if (userId == null || userId.isEmpty) {
        if (mounted) {
          ScaffoldMessenger.of(context).showSnackBar(
            const SnackBar(
              content: Text('User session expired. Please log in again.'),
              behavior: SnackBarBehavior.floating,
            ),
          );
        }
        return;
      }

      await ref.read(customerServiceDioProvider).put(
        CustomerServiceEndpoints.emergencyContact(userId),
        data: {
          'name': name,
          'phone': phone,
          'notifyOnRideStart': _notifyOnStart,
          'notifyOnRideEnd': _notifyOnEnd,
        },
      );

      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        const SnackBar(
          content: Text('Contact saved!'),
          behavior: SnackBarBehavior.floating,
        ),
      );
    } catch (e) {
      if (!mounted) return;
      ScaffoldMessenger.of(context).showSnackBar(
        SnackBar(
          content: Text('Failed to save contact: ${e.toString()}'),
          backgroundColor: AppColors.error,
          behavior: SnackBarBehavior.floating,
        ),
      );
    } finally {
      if (mounted) setState(() => _isSaving = false);
    }
  }

  @override
  Widget build(BuildContext context) {
    final palette = context.palette;

    if (_isLoading) {
      return Scaffold(
        backgroundColor: palette.background,
        body: const AppLoadingState(label: 'Loading trusted contacts...'),
      );
    }

    return Scaffold(
      backgroundColor: palette.background,
      body: Column(
        children: [
          const AppScreenHeader(
            title: 'Trusted Contacts',
            subtitle: 'People who can follow your ride',
          ),
          Expanded(
            child: ListView(
              keyboardDismissBehavior: ScrollViewKeyboardDismissBehavior.onDrag,
              physics: const AlwaysScrollableScrollPhysics(),
              padding: EdgeInsets.fromLTRB(
                16,
                16,
                16,
                40 + MediaQuery.of(context).padding.bottom,
              ),
              children: [
                // ── Subtitle ──────────────────────────────────────────────
                Container(
                  padding: const EdgeInsets.all(14),
                  decoration: BoxDecoration(
                    color: palette.primarySoft,
                    borderRadius: BorderRadius.circular(12),
                    border: Border.all(
                        color: palette.primary.withValues(alpha: 0.15)),
                  ),
                  child: Row(
                    children: [
                      Icon(Icons.shield_outlined,
                          color: palette.primary, size: 20),
                      const SizedBox(width: 10),
                      Expanded(
                        child: Text(
                          'Your emergency contact gets notified when your ride starts and ends.',
                          style: TextStyle(
                            color: palette.textSecondary,
                            fontSize: 13,
                            fontWeight: FontWeight.w500,
                            height: 1.45,
                          ),
                        ),
                      ),
                    ],
                  ),
                ),

                const SizedBox(height: 20),

                // ── Form card ─────────────────────────────────────────────
                Container(
                  padding: const EdgeInsets.all(16),
                  decoration: BoxDecoration(
                    color: palette.card,
                    borderRadius: BorderRadius.circular(16),
                    border: Border.all(color: palette.border),
                    boxShadow: [
                      BoxShadow(
                        color: AppColors.black.withValues(alpha: 0.04),
                        blurRadius: 10,
                        offset: const Offset(0, 3),
                      ),
                    ],
                  ),
                  child: Column(
                    crossAxisAlignment: CrossAxisAlignment.start,
                    children: [
                      // Name field
                      Text(
                        'FULL NAME',
                        style: TextStyle(
                          color: palette.textMuted,
                          fontSize: 10,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 0.5,
                        ),
                      ),
                      const SizedBox(height: 8),
                      TextField(
                        controller: _nameController,
                        textCapitalization: TextCapitalization.words,
                        style: TextStyle(
                          color: palette.textPrimary,
                          fontSize: 15,
                          fontWeight: FontWeight.w600,
                        ),
                        decoration: InputDecoration(
                          hintText: 'Contact name',
                          hintStyle:
                              TextStyle(color: palette.textMuted, fontSize: 14),
                          prefixIcon: Icon(Icons.person_outline_rounded,
                              color: palette.textSecondary, size: 20),
                          filled: true,
                          fillColor: palette.background,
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
                            borderSide:
                                BorderSide(color: palette.primary, width: 1.5),
                          ),
                          contentPadding: const EdgeInsets.symmetric(
                              horizontal: 14, vertical: 14),
                        ),
                      ),

                      const SizedBox(height: 16),

                      // Phone field
                      Text(
                        'PHONE NUMBER',
                        style: TextStyle(
                          color: palette.textMuted,
                          fontSize: 10,
                          fontWeight: FontWeight.w700,
                          letterSpacing: 0.5,
                        ),
                      ),
                      const SizedBox(height: 8),
                      PhoneNumberField(
                        controller: _phone,
                        style: TextStyle(
                          color: palette.textPrimary,
                          fontSize: 15,
                          fontWeight: FontWeight.w600,
                          letterSpacing: 1,
                        ),
                        decoration: InputDecoration(
                          hintText: 'Enter mobile number',
                          hintStyle:
                              TextStyle(color: palette.textMuted, fontSize: 14),
                          filled: true,
                          fillColor: palette.background,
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
                            borderSide:
                                BorderSide(color: palette.primary, width: 1.5),
                          ),
                          contentPadding: const EdgeInsets.symmetric(
                              horizontal: 14, vertical: 14),
                        ),
                      ),

                      const SizedBox(height: 8),

                      // Notify on start
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text(
                          'Notify when ride starts',
                          style: TextStyle(
                            color: palette.textPrimary,
                            fontSize: 14,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        subtitle: Text(
                          'Send SMS when your trip begins',
                          style: TextStyle(
                              color: palette.textMuted, fontSize: 12),
                        ),
                        value: _notifyOnStart,
                        activeThumbColor: palette.primary,
                        onChanged: (v) => setState(() => _notifyOnStart = v),
                      ),

                      Divider(height: 1, color: palette.border),

                      // Notify on end
                      SwitchListTile(
                        contentPadding: EdgeInsets.zero,
                        title: Text(
                          'Notify when ride ends',
                          style: TextStyle(
                            color: palette.textPrimary,
                            fontSize: 14,
                            fontWeight: FontWeight.w700,
                          ),
                        ),
                        subtitle: Text(
                          'Send SMS when you reach your destination',
                          style: TextStyle(
                              color: palette.textMuted, fontSize: 12),
                        ),
                        value: _notifyOnEnd,
                        activeThumbColor: palette.primary,
                        onChanged: (v) => setState(() => _notifyOnEnd = v),
                      ),
                    ],
                  ),
                ),

                const SizedBox(height: 24),

                // ── Save button ───────────────────────────────────────────
                FilledButton.icon(
                  onPressed: _isSaving ? null : _save,
                  style: FilledButton.styleFrom(
                    minimumSize: const Size.fromHeight(54),
                    shape: RoundedRectangleBorder(
                      borderRadius: BorderRadius.circular(14),
                    ),
                  ),
                  icon: _isSaving
                      ? const SizedBox(
                          width: 18,
                          height: 18,
                          child: CircularProgressIndicator(
                            strokeWidth: 2.5,
                            color: AppColors.white,
                          ),
                        )
                      : Icon(Icons.save_outlined),
                  label: Text(
                    _isSaving ? 'Saving…' : 'Save Contact',
                    style: TextStyle(
                        fontSize: 16, fontWeight: FontWeight.w800),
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
// Header
// ─────────────────────────────────────────────────────────────────────────────

class _TrustedContactsHeader extends StatelessWidget {
  const _TrustedContactsHeader({required this.onBack});

  final VoidCallback onBack;

  @override
  Widget build(BuildContext context) {
    return Container(
      decoration: BoxDecoration(
        gradient: LinearGradient(
          colors: [AppColors.primaryDark, AppColors.primary],
          begin: Alignment.topLeft,
          end: Alignment.bottomRight,
        ),
      ),
      child: SafeArea(
        bottom: false,
        child: Padding(
          padding: const EdgeInsets.fromLTRB(16, 12, 16, 20),
          child: Row(
            children: [
              Container(
                width: 38,
                height: 38,
                decoration: BoxDecoration(
                  color: AppColors.white.withValues(alpha: 0.15),
                  shape: BoxShape.circle,
                ),
                child: IconButton(
                  padding: EdgeInsets.zero,
                  icon: Icon(Icons.arrow_back_rounded,
                      color: AppColors.white, size: 18),
                  onPressed: onBack,
                ),
              ),
              const SizedBox(width: 12),
              Container(
                width: 36,
                height: 36,
                decoration: BoxDecoration(
                  color: AppColors.white.withValues(alpha: 0.15),
                  borderRadius: BorderRadius.circular(10),
                ),
                child: Icon(Icons.people_outline_rounded,
                    color: AppColors.white, size: 20),
              ),
              const SizedBox(width: 10),
              const Expanded(
                child: Column(
                  crossAxisAlignment: CrossAxisAlignment.start,
                  children: [
                    Text(
                      'Trusted Contacts',
                      style: TextStyle(
                        color: AppColors.white,
                        fontSize: 16,
                        fontWeight: FontWeight.w800,
                      ),
                    ),
                    Text(
                      'Manage emergency contact alerts',
                      style: TextStyle(
                        color: AppColors.uiAAFFFFFF,
                        fontSize: 11,
                        fontWeight: FontWeight.w500,
                      ),
                    ),
                  ],
                ),
              ),
            ],
          ),
        ),
      ),
    );
  }
}
